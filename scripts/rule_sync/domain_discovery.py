"""Origin rewriting and publish-page domain discovery."""

from __future__ import annotations

import copy
import json
import re
import urllib.parse
from pathlib import Path
from typing import Any

from .http_utils import http_get_text, utc_now_str

def replace_rule_origin(rule: dict[str, Any], new_origin: str) -> dict[str, Any]:
    """Updates mainUrl, searchUrl, and Referer/Origin/Host headers to use [new_origin]."""
    updated = copy.deepcopy(rule)
    parsed_new = urllib.parse.urlparse(new_origin.strip())
    if not parsed_new.scheme or not parsed_new.netloc:
        return updated

    clean_origin = f"{parsed_new.scheme}://{parsed_new.netloc}"
    req = updated.setdefault("request", {})
    req["mainUrl"] = clean_origin

    old_search = req.get("searchUrl", "")
    if old_search:
        parsed_old = urllib.parse.urlparse(old_search)
        if parsed_old.scheme and parsed_old.netloc:
            req["searchUrl"] = urllib.parse.urlunparse(
                parsed_old._replace(scheme=parsed_new.scheme, netloc=parsed_new.netloc)
            )

    old_probe_url = str(updated.get("probeUrl") or "").strip()
    if old_probe_url:
        parsed_probe = urllib.parse.urlparse(old_probe_url)
        if parsed_probe.scheme and parsed_probe.netloc:
            updated["probeUrl"] = urllib.parse.urlunparse(
                parsed_probe._replace(scheme=parsed_new.scheme, netloc=parsed_new.netloc)
            )

    headers = req.get("header")
    if isinstance(headers, dict):
        for key in list(headers.keys()):
            lower = key.lower()
            if lower == "referer":
                headers[key] = f"{clean_origin}/"
            elif lower == "origin":
                headers[key] = clean_origin
            elif lower == "host":
                headers[key] = parsed_new.netloc

    return updated


def apply_domain_sources(
    rules: list[dict[str, Any]],
    domain_sources_path: Path,
    timeout: int = 12,
    http_get: Any = http_get_text,
) -> tuple[list[dict[str, Any]], list[str]]:
    logs: list[str] = []
    out = [copy.deepcopy(r) for r in rules]
    if not domain_sources_path.exists():
        return out, logs

    try:
        raw_cfg = json.loads(domain_sources_path.read_text(encoding="utf-8"))
    except Exception as exc:
        logs.append(f"域名发现配置解析失败: {exc}")
        return out, logs

    entries = raw_cfg.get("entries", []) if isinstance(raw_cfg, dict) else raw_cfg
    if not isinstance(entries, list) or not entries:
        return out, logs

    rules_by_id = {r["id"]: i for i, r in enumerate(out) if "id" in r}

    for entry in entries:
        if not isinstance(entry, dict) or entry.get("enabled") is False:
            continue
        rule_id = entry.get("id")
        pattern = (entry.get("domainRegex") or "").strip()
        candidate_urls: list[str] = []
        primary_url = (entry.get("publishUrl") or "").strip()
        if primary_url:
            candidate_urls.append(primary_url)
        extra_urls = entry.get("publishUrls")
        if isinstance(extra_urls, list):
            for u in extra_urls:
                u_str = str(u or "").strip()
                if u_str and u_str not in candidate_urls:
                    candidate_urls.append(u_str)

        if rule_id not in rules_by_id or not candidate_urls or not pattern:
            continue

        entry_name = entry.get("name", rule_id)
        updated_domain = False
        last_failure_kind = "unmatched"
        last_failure_detail = ""

        for publish_url in candidate_urls:
            try:
                status, _, body = http_get(publish_url, timeout=timeout)
                if status != 200:
                    last_failure_kind = "http"
                    last_failure_detail = f"HTTP {status}"
                    continue
                match = re.search(pattern, body, flags=re.IGNORECASE)
                if not match:
                    last_failure_kind = "unmatched"
                    continue
                found_url = match.group(0).strip().rstrip("/")
                parsed_found = urllib.parse.urlparse(found_url)
                if not parsed_found.scheme or not parsed_found.netloc:
                    last_failure_kind = "unmatched"
                    continue
                idx = rules_by_id[rule_id]
                out[idx] = replace_rule_origin(out[idx], found_url)
                out[idx]["updateTime"] = utc_now_str()
                logs.append(f"域名已更新 [{out[idx]['name']}]: {found_url}")
                updated_domain = True
                break
            except Exception as exc:  # pragma: no cover - network fallback
                last_failure_kind = "error"
                last_failure_detail = str(exc)

        if not updated_domain:
            if last_failure_kind == "http":
                logs.append(f"域名发现失败 [{entry_name}]: {last_failure_detail}")
            elif last_failure_kind == "error":
                logs.append(f"域名发现异常 [{entry_name}]: {last_failure_detail}")
            else:
                logs.append(f"域名发现未匹配 [{entry_name}]")

    return out, logs


