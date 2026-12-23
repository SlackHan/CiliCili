#!/usr/bin/env python3
"""Sync and health-check CiliCili site rules for GitHub Actions and local maintenance."""

from __future__ import annotations

import argparse
import concurrent.futures
import copy
import datetime as dt
import json
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any

try:
    import yaml  # type: ignore
except ImportError:  # pragma: no cover - optional when --no-sync-prowlarr is used
    yaml = None

try:
    from bs4 import BeautifulSoup  # type: ignore
except ImportError:  # pragma: no cover - optional for stdlib-only local runs
    BeautifulSoup = None

try:
    from lxml import html as lxml_html  # type: ignore
except ImportError:  # pragma: no cover - optional for stdlib-only local runs
    lxml_html = None

DEFAULT_USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"
)

PROWLARR_RAW_BASE = (
    "https://raw.githubusercontent.com/Prowlarr/Indexers/master/definitions/v11"
)
PROWLARR_DEFINITIONS_ROOT = (
    "https://raw.githubusercontent.com/Prowlarr/Indexers/master/definitions"
)
PROWLARR_DEFINITION_VERSIONS: tuple[str, ...] = ("v11", "v12", "v10", "v9")
CURATED_PROWLARR_INDEXERS = [
    "uindex",
    "nyaasi",
    "tokyotosho",
    "dmhy",
    "eztv",
    "limetorrents",
    "thepiratebay",
    "1337x",
    "acgrip",
    "0magnet",
    "magnetcat",
]

ZERO_INFO_HASH = "0" * 40
CSS_ATTR_SUFFIX_RE = re.compile(r"^[a-zA-Z0-9_-]+$")
MAGNET_OR_HASH_RE = re.compile(
    r"(?:magnet:\?xt=urn:btih:[a-zA-Z0-9]{32,40}|(?<![a-fA-F0-9])[a-fA-F0-9]{40}(?![a-fA-F0-9]))"
)
FALLBACK_PROBE_KEYWORDS: tuple[str, ...] = ("frieren", "inception")


def _strip_yaml_comment(line: str) -> str:
    in_single = False
    in_double = False
    escaped = False
    for i, ch in enumerate(line):
        if escaped:
            escaped = False
            continue
        if ch == "\\" and in_double:
            escaped = True
            continue
        if ch == "'" and not in_double:
            in_single = not in_single
        elif ch == '"' and not in_single:
            in_double = not in_double
        elif ch == "#" and not in_single and not in_double:
            if i == 0 or line[i - 1].isspace():
                return line[:i].rstrip()
    return line.rstrip()


def _find_unquoted_colon(text: str) -> int:
    in_single = False
    in_double = False
    escaped = False
    for i, ch in enumerate(text):
        if escaped:
            escaped = False
            continue
        if ch == "\\" and in_double:
            escaped = True
            continue
        if ch == "'" and not in_double:
            in_single = not in_single
        elif ch == '"' and not in_single:
            in_double = not in_double
        elif ch == ":" and not in_single and not in_double:
            if i + 1 == len(text) or text[i + 1].isspace():
                return i
    return -1


def _parse_yaml_scalar(val: str) -> Any:
    val = val.strip()
    if not val:
        return ""
    if (val.startswith('"') and val.endswith('"')) or (
        val.startswith("'") and val.endswith("'")
    ):
        inner = val[1:-1]
        if val.startswith('"'):
            inner = inner.replace('\\"', '"').replace("\\\\", "\\")
        return inner
    low = val.lower()
    if low == "true":
        return True
    if low == "false":
        return False
    if low in ("null", "~"):
        return None
    if val.isdigit() or (val.startswith("-") and val[1:].isdigit()):
        return int(val)
    return val


def _parse_yaml_block(
    lines: list[tuple[int, str]],
    idx: int,
    min_indent: int,
) -> tuple[Any, int]:
    if idx >= len(lines) or lines[idx][0] < min_indent:
        return None, idx
    base_indent, first_text = lines[idx]
    if first_text == "-" or first_text.startswith("- "):
        arr: list[Any] = []
        while (
            idx < len(lines)
            and lines[idx][0] == base_indent
            and (lines[idx][1] == "-" or lines[idx][1].startswith("- "))
        ):
            item_text = lines[idx][1][1:].strip()
            idx += 1
            if not item_text:
                val, idx = _parse_yaml_block(lines, idx, base_indent + 1)
                arr.append(val)
            elif (
                not item_text.startswith("{")
                and not item_text.startswith("[")
                and _find_unquoted_colon(item_text) != -1
            ):
                sub_lines: list[tuple[int, str]] = [(base_indent + 2, item_text)]
                while idx < len(lines) and lines[idx][0] > base_indent:
                    sub_lines.append(lines[idx])
                    idx += 1
                val, _ = _parse_yaml_block(sub_lines, 0, base_indent + 2)
                arr.append(val)
            else:
                arr.append(_parse_yaml_scalar(item_text))
                while idx < len(lines) and lines[idx][0] > base_indent:
                    idx += 1
        return arr, idx

    mapping: dict[str, Any] = {}
    while idx < len(lines) and lines[idx][0] >= base_indent:
        cur_indent, text = lines[idx]
        if cur_indent > base_indent:
            idx += 1
            continue
        if text == "-" or text.startswith("- "):
            break
        colon = _find_unquoted_colon(text)
        if colon == -1:
            idx += 1
            continue
        key = str(_parse_yaml_scalar(text[:colon]))
        val_part = text[colon + 1 :].strip()
        idx += 1
        if val_part:
            mapping[key] = _parse_yaml_scalar(val_part)
        else:
            if idx < len(lines) and (
                lines[idx][0] > cur_indent
                or (
                    lines[idx][0] == cur_indent
                    and (lines[idx][1] == "-" or lines[idx][1].startswith("- "))
                )
            ):
                child_indent = lines[idx][0]
                val, idx = _parse_yaml_block(lines, idx, child_indent)
                mapping[key] = val
            else:
                mapping[key] = None
    return mapping, idx


def load_yaml(yaml_text: str) -> Any:
    """Loads YAML using PyYAML if available, falling back to the built-in Cardigann YAML parser."""
    if yaml is not None:
        return yaml.safe_load(yaml_text)
    prepared: list[tuple[int, str]] = []
    for raw in yaml_text.splitlines():
        cleaned = _strip_yaml_comment(raw)
        if not cleaned.strip():
            continue
        indent = len(cleaned) - len(cleaned.lstrip(" "))
        prepared.append((indent, cleaned.strip()))
    if not prepared:
        return None
    res, _ = _parse_yaml_block(prepared, 0, prepared[0][0])
    return res


def utc_now_str() -> str:
    return dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d %H:%M:%S")


MAX_HTTP_RESPONSE_BYTES = 8 * 1024 * 1024


def http_get_text(
    url: str,
    headers: dict[str, str] | None = None,
    timeout: int = 12,
    max_bytes: int = MAX_HTTP_RESPONSE_BYTES,
) -> tuple[int, dict[str, str], str]:
    req_headers = {
        "User-Agent": DEFAULT_USER_AGENT,
        "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
    }
    if headers:
        for k, v in headers.items():
            if k.lower() != "host" and v:
                req_headers[k] = v

    req = urllib.request.Request(url, headers=req_headers, method="GET")
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read(max_bytes + 1)
            if len(raw) > max_bytes:
                raise ValueError(f"响应体超过上限 ({max_bytes // (1024 * 1024)} MB)")
            charset = resp.headers.get_content_charset() or "utf-8"
            text = raw.decode(charset, errors="replace")
            resp_headers = {k.lower(): v for k, v in resp.headers.items()}
            return resp.status, resp_headers, text
    except urllib.error.HTTPError as err:
        raw = err.read(min(max_bytes, 512 * 1024)) if err.fp else b""
        text = raw.decode("utf-8", errors="replace")
        resp_headers = {k.lower(): v for k, v in err.headers.items()} if err.headers else {}
        return err.code, resp_headers, text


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
                status, _, body = http_get_text(publish_url, timeout=timeout)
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


def _extract_config_defaults(data: dict[str, Any]) -> dict[str, str]:
    defaults: dict[str, str] = {}
    settings = data.get("settings")
    if not isinstance(settings, list):
        return defaults
    for item in settings:
        if not isinstance(item, dict):
            continue
        name = str(item.get("name") or "").strip()
        if not name:
            continue
        default_val = item.get("default")
        defaults[name] = "" if default_val is None else str(default_val).strip()
    return defaults


def _eval_cardigann_condition(cond: str, config_defaults: dict[str, str]) -> bool:
    cond_str = cond.strip()
    config_refs = re.findall(r"\.Config\.([a-zA-Z0-9_-]+)", cond_str)
    has_keywords = ".Keywords" in cond_str or ".Query.Keywords" in cond_str
    if config_refs:
        return not has_keywords and any(
            bool(config_defaults.get(k, "").strip())
            and config_defaults.get(k, "").strip().lower() not in ("false", "0")
            for k in config_refs
        )
    return has_keywords


def _expand_cardigann_template(
    template: str,
    config_defaults: dict[str, str] | None = None,
) -> str:
    if not template:
        return ""
    cfg = config_defaults or {}
    expanded = template.strip()

    # Replace simple value placeholders first so conditional branches become plain text
    expanded = re.sub(
        r"\{\{\s*(?:\.Query\.Keywords|\.Keywords)\s*\}\}",
        "[keyword]",
        expanded,
    )
    expanded = re.sub(
        r"\{\{\s*(?:\.Query\.Page|\.Page)\s*\}\}",
        "[page]",
        expanded,
    )
    expanded = re.sub(
        r"\{\{\s*\.Config\.([a-zA-Z0-9_-]+)\s*\}\}",
        lambda m: cfg.get(m.group(1), ""),
        expanded,
    )
    expanded = re.sub(
        r"\{\{\s*join\s+\.Categories\s+[^}]*\}\}",
        "0",
        expanded,
    )
    expanded = re.sub(
        r"\{\{\s*\.Today\.Year\s*\}\}",
        str(dt.datetime.now(dt.timezone.utc).year),
        expanded,
    )

    if_pattern = re.compile(
        r"\{\{\s*if\s+([^{}]+?)\s*\}\}([^{}]*?)(?:\{\{\s*else\s*\}\}([^{}]*?))?\{\{\s*end\s*\}\}"
    )
    for _ in range(6):
        if not if_pattern.search(expanded):
            break
        expanded = if_pattern.sub(
            lambda m: (m.group(2) or "")
            if _eval_cardigann_condition(m.group(1), cfg)
            else (m.group(3) or ""),
            expanded,
        )

    return expanded.strip()


def _field_to_css(
    field_spec: Any,
    config_defaults: dict[str, str] | None = None,
    raw_selector: bool = False,
) -> str:
    prefix = "" if raw_selector else "css:"
    if isinstance(field_spec, str):
        sel = _expand_cardigann_template(field_spec, config_defaults)
        if not sel or "{{" in sel or "}}" in sel:
            return ""
        return f"{prefix}{sel}"
    if not isinstance(field_spec, dict):
        return ""
    sel = _expand_cardigann_template(
        str(field_spec.get("selector") or ""),
        config_defaults,
    )
    if not sel or "{{" in sel or "}}" in sel:
        return ""
    if raw_selector:
        return sel
    attr = str(field_spec.get("attribute") or "").strip()
    # Skip non-standard pseudo attributes handled only by Cardigann filters
    if attr and re.fullmatch(r"[a-zA-Z0-9_-]+", attr):
        return f"css:{sel}@{attr}"
    return f"css:{sel}"


def _convert_cardigann_path(
    path_template: str,
    inputs: dict[str, Any] | None,
    config_defaults: dict[str, str] | None = None,
) -> str | None:
    if not path_template:
        return None
    converted = _expand_cardigann_template(path_template, config_defaults)
    if not converted:
        return None

    if inputs:
        params: list[str] = []
        for key, val in inputs.items():
            if val is None or not isinstance(val, (str, int, float)):
                continue
            raw_val = str(val).strip()
            v = _expand_cardigann_template(raw_val, config_defaults)
            if not v or "{{" in v or "}}" in v:
                continue
            if f"{key}=" in converted:
                continue
            params.append(f"{key}={v}")
        if params:
            sep = "&" if "?" in converted else "?"
            converted = f"{converted}{sep}{'&'.join(params)}"

    if "{{" in converted or "}}" in converted:
        return None
    if "[keyword]" not in converted:
        return None
    return converted


def _extract_top_download_css(
    data: dict[str, Any],
    config_defaults: dict[str, str],
) -> str:
    top_dl = data.get("download")
    if not isinstance(top_dl, dict):
        return ""
    selectors = top_dl.get("selectors")
    if not isinstance(selectors, list):
        return ""
    for item in selectors:
        css = _field_to_css(item, config_defaults)
        if css:
            return css
    return ""


def convert_cardigann_yaml(yaml_text: str, rule_id: int) -> dict[str, Any] | None:
    """Converts a public GET Cardigann YAML definition into a CiliCili rule dict."""
    try:
        data = load_yaml(yaml_text)
    except Exception:
        return None
    if not isinstance(data, dict):
        return None
    if str(data.get("type", "")).strip().lower() != "public":
        return None
    if data.get("login"):
        return None

    links = data.get("links") or []
    if not isinstance(links, list) or not links:
        return None
    normalized_links: list[str] = []
    for raw_link in links:
        candidate_link = str(raw_link or "").strip().rstrip("/")
        if candidate_link.startswith(("http://", "https://")) and candidate_link not in normalized_links:
            normalized_links.append(candidate_link)
    if not normalized_links:
        return None
    main_url = normalized_links[0]

    search = data.get("search")
    if not isinstance(search, dict):
        return None

    config_defaults = _extract_config_defaults(data)
    paths = search.get("paths") or []
    search_inputs = search.get("inputs") if isinstance(search.get("inputs"), dict) else {}
    search_rel: str | None = None
    is_json_response = False

    for entry in paths:
        if not isinstance(entry, dict):
            continue
        method = str(entry.get("method", "get")).strip().lower()
        if method != "get":
            continue
        merged_inputs: dict[str, Any] = {}
        entry_inputs = entry.get("inputs")
        if isinstance(entry_inputs, dict):
            merged_inputs.update(entry_inputs)
        if search_inputs:
            for k, v in search_inputs.items():
                merged_inputs.setdefault(k, v)

        candidate = _convert_cardigann_path(
            str(entry.get("path", "")),
            merged_inputs or None,
            config_defaults,
        )
        if candidate:
            search_rel = candidate
            resp_cfg = entry.get("response")
            if (
                isinstance(resp_cfg, dict)
                and str(resp_cfg.get("type", "")).strip().lower() == "json"
            ):
                is_json_response = True
            break
    if not search_rel:
        return None

    mirror_origins: list[str] = []
    if search_rel.startswith(("http://", "https://")):
        search_url = search_rel
        parsed_search = urllib.parse.urlparse(search_url)
        if parsed_search.scheme and parsed_search.netloc:
            main_url = f"{parsed_search.scheme}://{parsed_search.netloc}"
    else:
        search_url = f"{main_url}/{search_rel.lstrip('/')}"
        mirror_origins = normalized_links[1:]

    rows = search.get("rows")
    fields = search.get("fields")
    if not isinstance(rows, dict) or not isinstance(fields, dict):
        return None

    group_sel = _expand_cardigann_template(
        str(rows.get("selector", "")),
        config_defaults,
    )
    if not group_sel or "{{" in group_sel or "}}" in group_sel:
        return None

    if is_json_response:
        source_type = "JSON_API"
        group_expr = "" if group_sel == "$" else group_sel
    else:
        source_type = "HTML"
        group_expr = f"css:{group_sel}"

    title_expr = _field_to_css(
        fields.get("title"),
        config_defaults,
        raw_selector=is_json_response,
    ) or _field_to_css(
        fields.get("title_default"),
        config_defaults,
        raw_selector=is_json_response,
    )
    if not title_expr:
        return None
    if not is_json_response and title_expr.endswith("@href"):
        title_expr = title_expr[: -len("@href")]

    size_expr = _field_to_css(
        fields.get("size"),
        config_defaults,
        raw_selector=is_json_response,
    )
    date_expr = (
        _field_to_css(
            fields.get("date"),
            config_defaults,
            raw_selector=is_json_response,
        )
        or _field_to_css(
            fields.get("date_added"),
            config_defaults,
            raw_selector=is_json_response,
        )
        or _field_to_css(
            fields.get("date_default"),
            config_defaults,
            raw_selector=is_json_response,
        )
    )
    magnet_direct = _field_to_css(
        fields.get("magnet"),
        config_defaults,
        raw_selector=is_json_response,
    )
    details_expr = _field_to_css(
        fields.get("details"),
        config_defaults,
        raw_selector=is_json_response,
    )
    download_expr = _field_to_css(
        fields.get("download"),
        config_defaults,
        raw_selector=is_json_response,
    )
    infohash_expr = _field_to_css(
        fields.get("infohash"),
        config_defaults,
        raw_selector=is_json_response,
    )
    top_download_expr = (
        "" if is_json_response else _extract_top_download_css(data, config_defaults)
    )

    if magnet_direct:
        url_expr = ""
        magnet_expr = magnet_direct
    elif top_download_expr and (details_expr or download_expr):
        url_expr = details_expr or download_expr
        magnet_expr = top_download_expr
    elif download_expr and "magnet" in download_expr.lower():
        url_expr = ""
        magnet_expr = download_expr
    elif details_expr and download_expr:
        url_expr = details_expr
        magnet_expr = download_expr
    elif download_expr:
        url_expr = ""
        magnet_expr = download_expr
    elif infohash_expr:
        url_expr = ""
        magnet_expr = infohash_expr
    else:
        return None

    now_str = utc_now_str()
    name = str(data.get("name") or data.get("id") or f"Indexer {rule_id}").strip()
    info = str(
        data.get("description") or f"Synced from Prowlarr ({data.get('id', rule_id)})"
    ).strip()

    rule_dict: dict[str, Any] = {
        "id": rule_id,
        "name": name,
        "info": info,
        "state": True,
        "time": now_str,
        "updateTime": now_str,
        "sourceType": source_type,
        "request": {
            "method": "GET",
            "mainUrl": main_url,
            "searchUrl": search_url,
            "header": {
                "Referer": f"{main_url}/",
                "User-Agent": DEFAULT_USER_AGENT,
            },
        },
        "expressionModel": {
            "group": group_expr,
            "title": title_expr,
            "date": date_expr,
            "size": size_expr,
            "url": url_expr,
            "magnet": magnet_expr,
        },
    }
    if mirror_origins:
        rule_dict["_mirrorOrigins"] = mirror_origins
    return rule_dict


def strip_internal_fields(rule: dict[str, Any]) -> dict[str, Any]:
    """Returns a copy of [rule] with internal helper keys (`_*`) removed before export."""
    return {k: copy.deepcopy(v) for k, v in rule.items() if not str(k).startswith("_")}


def fetch_prowlarr_definition(
    slug: str,
    versions: tuple[str, ...] | list[str] = PROWLARR_DEFINITION_VERSIONS,
    timeout: int = 12,
) -> tuple[int, str, str]:
    """Fetches a Cardigann YAML definition from Prowlarr/Indexers with version directory fallback."""
    version_list = list(versions) if versions else ["v11"]
    last_status = 404
    last_ver = version_list[0]
    for ver in version_list:
        last_ver = ver
        raw_url = f"{PROWLARR_DEFINITIONS_ROOT}/{ver}/{slug}.yml"
        status, _, body = http_get_text(raw_url, timeout=timeout)
        last_status = status
        if status == 200 and body.strip():
            return 200, ver, body
    return last_status, last_ver, ""


def sync_prowlarr_public_rules(
    start_id: int = 10201,
    timeout: int = 12,
    indexers: list[str] | None = None,
    versions: tuple[str, ...] | list[str] = PROWLARR_DEFINITION_VERSIONS,
) -> tuple[list[dict[str, Any]], list[str]]:
    logs: list[str] = []
    converted: list[dict[str, Any]] = []
    next_id = start_id
    target_indexers = indexers if indexers is not None else CURATED_PROWLARR_INDEXERS

    for slug in target_indexers:
        try:
            status, ver, body = fetch_prowlarr_definition(
                slug, versions=versions, timeout=timeout
            )
            if status != 200:
                logs.append(f"拉取 Prowlarr 规则失败 [{slug}]: HTTP {status}")
                continue
            rule = convert_cardigann_yaml(body, next_id)
            if rule is None:
                logs.append(f"跳过不兼容的 Cardigann 规则 [{slug}]")
                continue
            converted.append(rule)
            logs.append(
                f"已转换 Prowlarr 公开规则 [{slug}@{ver}] -> #{next_id} {rule['name']}"
            )
            next_id += 1
        except Exception as exc:  # pragma: no cover - network fallback
            logs.append(f"同步 Prowlarr 规则异常 [{slug}]: {exc}")

    return converted, logs


def _extract_json_path(obj: Any, path: str) -> str:
    current: Any = obj
    for raw_seg in path.split("."):
        seg = raw_seg.strip()
        if not seg:
            continue
        if isinstance(current, dict):
            if seg not in current:
                return ""
            current = current[seg]
        elif isinstance(current, list):
            if not seg.isdigit():
                return ""
            idx = int(seg)
            if idx < 0 or idx >= len(current):
                return ""
            current = current[idx]
        else:
            return ""
    if current is None or isinstance(current, (dict, list)):
        return ""
    val = str(current).strip()
    if val.lower() == "null":
        return ""
    return val


def _resolve_json_field(obj: dict[str, Any], expr: str, default_fallback: str) -> str:
    effective = expr.strip() or default_fallback
    for alt in effective.split("|"):
        path = alt.strip()
        if not path:
            continue
        val = _extract_json_path(obj, path)
        if val:
            return val
    return ""


def is_valid_json_api_response(
    body: str,
    group_expr: str,
    expr_model: dict[str, Any] | None = None,
) -> tuple[bool, int, str]:
    try:
        root = json.loads(body)
    except Exception as exc:
        return False, 0, f"JSON 解析失败: {exc}"

    current: Any = root
    path = group_expr.strip()
    if path and path != "$":
        path = path[2:] if path.startswith("$.") else path.lstrip("$")
        for seg in path.split("."):
            seg = seg.strip()
            if not seg:
                continue
            if isinstance(current, dict) and seg in current:
                current = current[seg]
            elif isinstance(current, list) and seg.isdigit():
                idx = int(seg)
                if 0 <= idx < len(current):
                    current = current[idx]
                else:
                    return False, 0, f"JSON 路径缺失: {group_expr}"
            else:
                return False, 0, f"JSON 路径缺失: {group_expr}"

    if not isinstance(current, list):
        return False, 0, "JSON 结果根节点非数组"

    expr = expr_model if isinstance(expr_model, dict) else {}
    title_expr = str(expr.get("title") or "")
    magnet_expr = str(expr.get("magnet") or "")

    valid_count = 0
    for item in current:
        if not isinstance(item, dict):
            continue
        title = _resolve_json_field(item, title_expr, "title|name")
        if not title or title.lower() == "no results returned":
            continue
        magnet_val = _resolve_json_field(
            item,
            magnet_expr,
            "magnet|magnet_uri|magnetUrl|info_hash|infoHash|infohash|hash",
        )
        if magnet_val.lower() == ZERO_INFO_HASH:
            continue
        if magnet_expr and not magnet_val:
            continue
        valid_count += 1

    if valid_count == 0:
        return False, 0, "JSON 接口无有效结果"
    return True, valid_count, f"解析命中 {valid_count} 条"


def is_valid_rss_response(body: str) -> tuple[bool, int, str]:
    try:
        root = ET.fromstring(body.strip())
    except Exception as exc:
        return False, 0, f"XML 解析失败: {exc}"

    count = 0
    for elem in root.iter():
        tag = elem.tag.split("}")[-1].lower()
        if tag in ("item", "entry"):
            title_text = ""
            for child in elem:
                if child.tag.split("}")[-1].lower() == "title":
                    title_text = "".join(child.itertext()).strip()
                    if title_text:
                        break
            if title_text:
                count += 1

    if count == 0:
        return False, 0, "RSS/Atom 无有效 <item> 或 <entry>"
    return True, count, f"解析命中 {count} 条"


def parse_css_spec(expr: str) -> tuple[str, str | None]:
    """Parses CiliCili `css:<selector>[@<attr>]` syntax matching RuleExtractor.kt."""
    body = expr.lstrip()
    if body.lower().startswith("css:"):
        body = body[4:].strip()
    if not body:
        return "", None
    if body.startswith("@"):
        attr = body[1:].strip()
        if CSS_ATTR_SUFFIX_RE.match(attr):
            return "", attr
    at_idx = body.rfind("@")
    if at_idx > 0:
        prefix = body[:at_idx].strip()
        suffix = body[at_idx + 1 :].strip()
        has_unclosed_bracket = prefix.rfind("[") > prefix.rfind("]")
        if prefix and not has_unclosed_bracket and CSS_ATTR_SUFFIX_RE.match(suffix):
            return prefix, suffix
    return body, None


def _normalize_soup_selector(selector: str) -> str:
    return re.sub(r":contains\(", ":-soup-contains(", selector)


def _eval_bs4_expr(node: Any, expr: str, expect_value: bool = False) -> str:
    clean = expr.strip()
    if not clean:
        return ""
    selector, attr = parse_css_spec(clean)
    target = node if not selector else node.select_one(_normalize_soup_selector(selector))
    if target is None:
        return ""
    if attr:
        val = target.get(attr)
        if isinstance(val, list):
            return " ".join(str(x) for x in val).strip()
        return str(val or "").strip()
    if expect_value:
        for fallback_attr in ("href", "value", "data-magnet", "data-clipboard-text"):
            val = target.get(fallback_attr)
            if val:
                return str(val).strip()
    return target.get_text(" ", strip=True)


def _eval_xpath_expr(node: Any, expr: str, expect_value: bool = False) -> str:
    clean = expr.strip()
    if not clean:
        return ""
    matches = node.xpath(clean)
    if not matches:
        return ""
    first = matches[0]
    if isinstance(first, str):
        return first.strip()
    if hasattr(first, "attrib") and expect_value:
        for fallback_attr in ("href", "value", "data-magnet", "data-clipboard-text"):
            val = first.attrib.get(fallback_attr)
            if val:
                return str(val).strip()
    if hasattr(first, "itertext"):
        return " ".join("".join(first.itertext()).split()).strip()
    return str(first).strip()


MAX_DETAIL_PROBE_SAMPLES = 3


def resolve_detail_url(main_url: str, request_url: str, raw: str) -> str:
    """Resolves relative detail URLs against [request_url] first, matching Kotlin RuleExtractor.resolveUrl."""
    trimmed = raw.strip()
    if not trimmed:
        return ""
    if trimmed.lower().startswith(("http://", "https://", "magnet:")):
        return trimmed
    base = request_url.strip() or main_url.strip()
    return urllib.parse.urljoin(base, trimmed) if base else trimmed


def _parse_html_response(
    body: str,
    expr_model: dict[str, Any] | None,
) -> tuple[bool, int, str, list[str]]:
    """Validates an HTML search response and returns (ok, count, message, sampled_detail_urls)."""
    stripped = body.strip()
    if len(stripped) < 512:
        return False, 0, "HTML 响应内容过短", []

    expr = expr_model if isinstance(expr_model, dict) else {}
    group_expr = str(expr.get("group") or "").strip()
    title_expr = str(expr.get("title") or "").strip()
    url_expr = str(expr.get("url") or "").strip()
    magnet_expr = str(expr.get("magnet") or "").strip()

    if not group_expr:
        return False, 0, "规则缺少 group 选择器", []

    is_css = group_expr.lower().startswith("css:")
    if is_css:
        if BeautifulSoup is None:
            return True, 1, "HTTP 200 可达 (未安装 BeautifulSoup)", []
        try:
            parser_name = "lxml" if lxml_html is not None else "html.parser"
            soup = BeautifulSoup(stripped, parser_name)
            group_sel, _ = parse_css_spec(group_expr)
            if not group_sel:
                return False, 0, "CSS group 选择器为空", []
            nodes = soup.select(_normalize_soup_selector(group_sel))
        except Exception as exc:
            return False, 0, f"HTML CSS 解析异常: {exc}", []
        eval_fn = _eval_bs4_expr
    else:
        if lxml_html is None:
            return True, 1, "HTTP 200 可达 (未安装 lxml)", []
        try:
            doc = lxml_html.fromstring(stripped)
            nodes = doc.xpath(group_expr)
        except Exception as exc:
            return False, 0, f"HTML XPath 解析异常: {exc}", []
        eval_fn = _eval_xpath_expr

    if not nodes:
        return False, 0, "HTML 解析无结果 (group=0)", []

    valid_items = 0
    detail_urls: list[str] = []
    for node in nodes[:30]:
        try:
            title = eval_fn(node, title_expr, False) if title_expr else (
                node.get_text(" ", strip=True) if is_css else " ".join("".join(node.itertext()).split()).strip()
            )
            if not title:
                continue
            if url_expr:
                detail_url = eval_fn(node, url_expr, True)
                if not detail_url:
                    continue
                # App-side RuleExtractor fetches urlExpr as a detail page unless it is already a magnet: URI
                if (
                    not detail_url.lower().startswith("magnet:")
                    and detail_url not in detail_urls
                    and len(detail_urls) < MAX_DETAIL_PROBE_SAMPLES
                ):
                    detail_urls.append(detail_url)
            elif magnet_expr:
                mag_val = eval_fn(node, magnet_expr, True)
                if not mag_val:
                    continue
                # Mirror RuleExtractor.buildRawResult: non-hash/non-magnet values in magnetExpr
                # with empty urlExpr fall back to detail-page fetching.
                if (
                    not mag_val.lower().startswith("magnet:")
                    and not MAGNET_OR_HASH_RE.search(mag_val)
                    and mag_val not in detail_urls
                    and len(detail_urls) < MAX_DETAIL_PROBE_SAMPLES
                ):
                    detail_urls.append(mag_val)
            valid_items += 1
        except Exception:
            continue

    if valid_items == 0:
        return False, 0, f"HTML 命中 {len(nodes)} 组但未解析到有效条目", []
    return True, valid_items, f"解析命中 {valid_items} 条", detail_urls


def is_valid_html_response(
    body: str,
    expr_model: dict[str, Any] | None,
) -> tuple[bool, int, str]:
    """Validates an HTML search response using the rule's actual CSS or XPath selectors."""
    ok, count, msg, _ = _parse_html_response(body, expr_model)
    return ok, count, msg


def is_valid_detail_magnet_response(
    body: str,
    expr_model: dict[str, Any] | None,
) -> tuple[bool, str]:
    """Validates that a two-step detail page HTML yields a magnet URI or 40-char InfoHash."""
    stripped = body.strip()
    if not stripped:
        return False, "详情页内容为空"

    expr = expr_model if isinstance(expr_model, dict) else {}
    magnet_expr = str(expr.get("magnet") or "").strip()

    if magnet_expr:
        is_css = magnet_expr.lower().startswith("css:")
        if is_css and BeautifulSoup is not None:
            try:
                parser_name = "lxml" if lxml_html is not None else "html.parser"
                soup = BeautifulSoup(stripped, parser_name)
                candidate = _eval_bs4_expr(soup, magnet_expr, expect_value=True)
                if candidate and MAGNET_OR_HASH_RE.search(candidate):
                    return True, "详情页磁力可用"
            except Exception:
                pass
        elif not is_css and lxml_html is not None:
            try:
                doc = lxml_html.fromstring(stripped)
                candidate = _eval_xpath_expr(doc, magnet_expr, expect_value=True)
                if candidate and MAGNET_OR_HASH_RE.search(candidate):
                    return True, "详情页磁力可用"
            except Exception:
                pass

    # Fallback matching RuleExtractor.parseDetailMagnet: raw magnet URI in HTML
    if "urn:btih:" in stripped.lower() and MAGNET_OR_HASH_RE.search(stripped):
        return True, "详情页磁力可用"

    if magnet_expr and (
        (magnet_expr.lower().startswith("css:") and BeautifulSoup is None)
        or (not magnet_expr.lower().startswith("css:") and lxml_html is None)
    ):
        return True, "详情页可达 (未安装解析器)"

    return False, "详情页未解析到磁力链接"


def is_cloudflare_challenge(status_code: int, headers: dict[str, str], body: str) -> bool:
    if status_code not in (403, 503, 429):
        return False
    if headers.get("cf-mitigated", "").lower() == "challenge":
        return True
    lower = body.lower()
    return (
        "just a moment..." in lower
        or "challenge-platform" in lower
        or "__cf_chl_" in lower
        or "enable javascript and cookies to continue" in lower
    )


def build_probe_url(rule: dict[str, Any], keyword: str) -> str:
    encoded = urllib.parse.quote(keyword.strip())
    search_url = str(rule.get("request", {}).get("searchUrl", ""))
    return (
        search_url.replace("[keyword]", encoded)
        .replace("[page]", "1")
        .replace("[offset]", "0")
    )


def _probe_single_request(
    rule: dict[str, Any],
    keyword: str,
    timeout: int,
) -> tuple[bool, bool, int, str]:
    """Returns (ok, retry_with_fallback_keyword, latency_ms, message)."""
    url = build_probe_url(rule, keyword)
    if not url.startswith(("http://", "https://")):
        return False, False, 0, "searchUrl 无效"

    start = time.monotonic()
    headers = rule.get("request", {}).get("header", {})
    req_headers = headers if isinstance(headers, dict) else None
    source_type = str(rule.get("sourceType", "HTML")).upper()
    expr_model = rule.get("expressionModel") if isinstance(rule.get("expressionModel"), dict) else {}

    try:
        status, resp_headers, body = http_get_text(
            url,
            headers=req_headers,
            timeout=timeout,
        )
        latency_ms = int((time.monotonic() - start) * 1000)

        if is_cloudflare_challenge(status, resp_headers, body):
            return False, False, latency_ms, f"HTTP {status} Cloudflare 盾"
        if status < 200 or status >= 300:
            return False, False, latency_ms, f"HTTP {status}"

        if source_type == "JSON_API":
            group_expr = str(expr_model.get("group", ""))
            ok, _, msg = is_valid_json_api_response(body, group_expr, expr_model)
            return ok, (not ok and ("无有效结果" in msg or "非数组" in msg or "路径缺失" in msg)), latency_ms, msg
        if source_type == "RSS":
            ok, _, msg = is_valid_rss_response(body)
            return ok, (not ok and "无有效" in msg), latency_ms, msg

        ok, _, msg, detail_urls = _parse_html_response(body, expr_model)
        if not ok:
            return False, ("无结果" in msg), latency_ms, msg

        # End-to-end sample check for two-step HTML rules (up to MAX_DETAIL_PROBE_SAMPLES items;
        # passes as soon as any sampled detail page yields a valid magnet/InfoHash).
        if detail_urls:
            main_url = str(rule.get("request", {}).get("mainUrl") or "").strip()
            last_detail_err = "详情页未解析到磁力链接"
            saw_cf_challenge = False
            probed_any = False

            for raw_detail in detail_urls:
                detail_abs = resolve_detail_url(main_url, url, raw_detail)
                if not detail_abs.lower().startswith(("http://", "https://")):
                    continue
                probed_any = True
                d_status, d_headers, d_body = http_get_text(
                    detail_abs,
                    headers=req_headers,
                    timeout=timeout,
                )
                total_latency_ms = int((time.monotonic() - start) * 1000)
                if is_cloudflare_challenge(d_status, d_headers, d_body):
                    saw_cf_challenge = True
                    last_detail_err = f"详情页 HTTP {d_status} Cloudflare 盾"
                    break
                if d_status < 200 or d_status >= 300:
                    last_detail_err = f"详情页 HTTP {d_status}"
                    continue
                d_ok, d_msg = is_valid_detail_magnet_response(d_body, expr_model)
                if d_ok:
                    return True, False, total_latency_ms, f"{msg} · {d_msg}"
                last_detail_err = d_msg

            if probed_any:
                total_latency_ms = int((time.monotonic() - start) * 1000)
                # Allow fallback keyword retries unless blocked by Cloudflare
                return False, (not saw_cf_challenge), total_latency_ms, last_detail_err

        return True, False, latency_ms, msg
    except Exception as exc:
        latency_ms = int((time.monotonic() - start) * 1000)
        return False, False, latency_ms, f"网络异常: {exc}"


def probe_and_resolve_rule(
    rule: dict[str, Any],
    keyword: str = "ubuntu",
    timeout: int = 12,
    fallback_keywords: tuple[str, ...] = FALLBACK_PROBE_KEYWORDS,
) -> tuple[dict[str, Any], bool, int, str]:
    """Probes [rule] with fallback keywords and alternate `_mirrorOrigins`, returning the winning rule."""
    candidate_rules: list[tuple[dict[str, Any], str | None]] = [(copy.deepcopy(rule), None)]
    mirrors = rule.get("_mirrorOrigins")
    if isinstance(mirrors, list):
        for mirror_origin in mirrors:
            m_str = str(mirror_origin or "").strip().rstrip("/")
            if m_str.startswith(("http://", "https://")):
                candidate_rules.append((replace_rule_origin(rule, m_str), m_str))

    keywords_to_try: list[str] = [keyword]
    for fb in fallback_keywords:
        if fb and fb not in keywords_to_try:
            keywords_to_try.append(fb)

    last_latency = 0
    last_msg = "未测活"
    best_rule = candidate_rules[0][0]

    for cand_rule, switched_origin in candidate_rules:
        for idx, kw in enumerate(keywords_to_try):
            ok, can_retry_kw, latency_ms, msg = _probe_single_request(cand_rule, kw, timeout)
            last_latency = latency_ms
            last_msg = msg
            if ok:
                suffix = f" (词:{kw})" if idx > 0 else ""
                mirror_note = f" [镜像:{switched_origin}]" if switched_origin else ""
                return cand_rule, True, latency_ms, f"{msg}{suffix}{mirror_note}"
            if not can_retry_kw:
                break

    return best_rule, False, last_latency, last_msg


def probe_rule(
    rule: dict[str, Any],
    keyword: str = "ubuntu",
    timeout: int = 12,
) -> tuple[bool, int, str]:
    _, ok, latency_ms, msg = probe_and_resolve_rule(rule, keyword=keyword, timeout=timeout)
    return ok, latency_ms, msg


SITE_FAMILY_DOMAINS: dict[str, tuple[str, ...]] = {
    "family:nyaa": ("nyaa.si", "nyaa.wiki", "nyaa.land", "nyaa.iss.one"),
    "family:dmhy": ("dmhy.org", "dmhy.anoneko.com", "dmhy.b168.net"),
    "family:tokyotosho": ("tokyotosho.info", "tokyotosho.se", "tokyo-tosho.net"),
    "family:0magnet": ("wuji.me", "16mag.net", "0magnet.com", "0magnet.co"),
    "family:thepiratebay": ("apibay.org", "thepiratebay.org", "thepiratebay0.org", "thepiratebay10.xyz"),
}

SITE_FAMILY_EXACT_ALIASES: dict[str, set[str]] = {
    "family:nyaa": {"nyaa", "nyaa.si", "nyaa 动漫 rss"},
    "family:dmhy": {"dmhy", "动漫花园", "动漫花园 rss"},
    "family:tokyotosho": {"tokyotosho", "tokyotosho rss", "tokyo toshokan"},
    "family:0magnet": {"0magnet", "ømagnet"},
    "family:thepiratebay": {"the pirate bay", "thepiratebay", "海盗湾", "海盗湾 api"},
}


def _host_matches_domain(host: str, domain: str) -> bool:
    return host == domain or host.endswith(f".{domain}")


def canonical_site_family(rule: dict[str, Any]) -> str:
    """Normalizes a rule's registered domain or curated alias into a canonical site family key."""
    req = rule.get("request") if isinstance(rule.get("request"), dict) else {}
    raw_url = str(req.get("mainUrl") or req.get("searchUrl") or "").strip()
    parsed = urllib.parse.urlparse(raw_url)
    host = (parsed.hostname or "").lower().removeprefix("www.")
    name_low = str(rule.get("name") or "").strip().lower()

    if host:
        for family, domains in SITE_FAMILY_DOMAINS.items():
            if any(_host_matches_domain(host, dom) for dom in domains):
                return family

    for family, aliases in SITE_FAMILY_EXACT_ALIASES.items():
        if name_low in aliases:
            return family

    if host:
        return f"host:{host}"
    return f"id:{rule.get('id', '')}"


def _rule_dedup_priority(rule: dict[str, Any]) -> tuple[int, int, int, int]:
    """Lower tuple wins when multiple live rules map to the same canonical site family."""
    source_type = str(rule.get("sourceType", "HTML")).upper()
    structured_rank = 0 if source_type in ("JSON_API", "RSS", "PROWLARR", "TORZNAB") else 1
    expr = rule.get("expressionModel") if isinstance(rule.get("expressionModel"), dict) else {}
    two_step_rank = 1 if str(expr.get("url") or "").strip() else 0
    rule_id = int(rule.get("id", 999999)) if isinstance(rule.get("id"), int) else 999999
    curated_rank = 0 if rule_id < 10200 else 1
    return (structured_rank, two_step_rank, curated_rank, rule_id)


def deduplicate_live_rules(
    rules: list[dict[str, Any]],
) -> tuple[list[dict[str, Any]], dict[int, str], list[str]]:
    """Deduplicates overlapping live rules by site family, returning (kept, dropped_reasons_by_id, logs)."""
    best_by_family: dict[str, dict[str, Any]] = {}
    for rule in rules:
        family = canonical_site_family(rule)
        current_best = best_by_family.get(family)
        if current_best is None or _rule_dedup_priority(rule) < _rule_dedup_priority(current_best):
            best_by_family[family] = rule

    winner_ids = {int(r["id"]) for r in best_by_family.values() if isinstance(r.get("id"), int)}
    kept: list[dict[str, Any]] = []
    dropped_reasons: dict[int, str] = {}
    logs: list[str] = []

    for rule in rules:
        rid = rule.get("id")
        family = canonical_site_family(rule)
        winner = best_by_family[family]
        if isinstance(rid, int) and rid not in winner_ids:
            reason = f"与优先源 [{winner['name']} #{winner['id']}] 重复"
            dropped_reasons[rid] = reason
            logs.append(f"已去重冗余源 [{rule['name']} #{rid}] -> 保留 [{winner['name']} #{winner['id']}]")
        else:
            kept.append(rule)

    return kept, dropped_reasons, logs


def merge_rules_by_id(
    base_rules: list[dict[str, Any]],
    extra_rules: list[dict[str, Any]],
) -> list[dict[str, Any]]:
    by_id: dict[int, dict[str, Any]] = {}
    for rule in base_rules + extra_rules:
        rid = rule.get("id")
        if isinstance(rid, int):
            by_id[rid] = copy.deepcopy(rule)
    return [by_id[k] for k in sorted(by_id.keys())]


def parse_args(argv: list[str] | None = None) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Sync & health-check CiliCili site rules.")
    parser.add_argument(
        "--base-rules",
        type=Path,
        default=Path("app/src/main/assets/sites_default.json"),
    )
    parser.add_argument(
        "--domain-sources",
        type=Path,
        default=Path("scripts/domain_sources.json"),
    )
    parser.add_argument(
        "--output",
        type=Path,
        default=Path("rules/sites_live.json"),
    )
    parser.add_argument(
        "--report",
        type=Path,
        default=Path("rules/sync_report.md"),
    )
    parser.add_argument("--keyword", default="ubuntu")
    parser.add_argument(
        "--sync-prowlarr",
        action=argparse.BooleanOptionalAction,
        default=True,
    )
    parser.add_argument(
        "--probe",
        action=argparse.BooleanOptionalAction,
        default=True,
    )
    parser.add_argument("--keep-failed", action="store_true", default=False)
    parser.add_argument("--timeout", type=int, default=12)
    parser.add_argument("--workers", type=int, default=8)
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv)
    base_rules = json.loads(args.base_rules.read_text(encoding="utf-8"))
    if not isinstance(base_rules, list):
        raise ValueError("base-rules must contain a JSON array")

    logs: list[str] = []
    updated_base, domain_logs = apply_domain_sources(
        base_rules, args.domain_sources, timeout=args.timeout
    )
    logs.extend(domain_logs)

    prowlarr_rules: list[dict[str, Any]] = []
    if args.sync_prowlarr:
        prowlarr_rules, prowlarr_logs = sync_prowlarr_public_rules(timeout=args.timeout)
        logs.extend(prowlarr_logs)

    merged = merge_rules_by_id(updated_base, prowlarr_rules)
    probe_rows: list[tuple[dict[str, Any], bool, int, str]] = []
    passing_rules: list[dict[str, Any]] = []
    failed_rules: list[dict[str, Any]] = []
    dropped_reasons: dict[int, str] = {}

    if args.probe:
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
            future_map = {
                pool.submit(probe_and_resolve_rule, rule, args.keyword, args.timeout): rule
                for rule in merged
            }
            results_by_id: dict[int, tuple[dict[str, Any], bool, int, str]] = {}
            for future in concurrent.futures.as_completed(future_map):
                orig_rule = future_map[future]
                resolved_rule, ok, latency_ms, msg = future.result()
                results_by_id[orig_rule["id"]] = (resolved_rule, ok, latency_ms, msg)

        now_str = utc_now_str()
        for rule in merged:
            resolved_rule, ok, latency_ms, msg = results_by_id[rule["id"]]
            orig_main = rule.get("request", {}).get("mainUrl", "")
            new_main = resolved_rule.get("request", {}).get("mainUrl", "")
            if ok and orig_main and new_main and new_main != orig_main:
                logs.append(f"镜像自动切换 [{resolved_rule['name']}]: {orig_main} -> {new_main}")
            probe_rows.append((resolved_rule, ok, latency_ms, msg))
            if ok:
                rule_copy = strip_internal_fields(resolved_rule)
                rule_copy["state"] = True
                rule_copy["updateTime"] = now_str
                passing_rules.append(rule_copy)
            elif args.keep_failed:
                rule_copy = strip_internal_fields(resolved_rule)
                rule_copy["state"] = False
                failed_rules.append(rule_copy)

        deduped_passing, dropped_reasons, dedup_logs = deduplicate_live_rules(passing_rules)
        logs.extend(dedup_logs)
        final_rules = deduped_passing + failed_rules
    else:
        final_rules = [strip_internal_fields(rule) for rule in merged]
        for rule in final_rules:
            probe_rows.append((rule, True, 0, "未测活（--no-probe）"))

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(
        json.dumps(final_rules, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    ok_count = sum(1 for _, ok, _, _ in probe_rows if ok)
    dedup_count = len(dropped_reasons)
    cf_count = sum(1 for _, ok, _, msg in probe_rows if not ok and "Cloudflare" in msg)
    parse_empty_count = sum(
        1 for _, ok, _, msg in probe_rows
        if not ok and ("无结果" in msg or "未解析" in msg or "无有效" in msg)
    )
    http_err_count = sum(
        1 for _, ok, _, msg in probe_rows
        if not ok and ("HTTP " in msg) and "Cloudflare" not in msg
    )
    net_err_count = sum(1 for _, ok, _, msg in probe_rows if not ok and msg.startswith("网络异常"))

    report_lines = [
        "# CiliCili 规则同步与测活报告",
        "",
        f"- 更新时间 (UTC): `{utc_now_str()}`",
        f"- 候选总数: `{len(merged)}`",
        f"- 通过真解析测活 / 去重后保留输出: `{ok_count}` / `{len(final_rules)}`（去重 `{dedup_count}`）",
        f"- 剔除分布: Cloudflare 盾 `{cf_count}` · 假200/解析无结果 `{parse_empty_count}` · HTTP 错误 `{http_err_count}` · 网络异常 `{net_err_count}`",
        "",
    ]
    if logs:
        report_lines.extend(["## 同步日志", ""])
        report_lines.extend([f"- {line}" for line in logs])
        report_lines.append("")

    report_lines.extend(
        [
            "## 节点状态明细",
            "",
            "| ID | 名称 | 类型 | 状态 | 耗时 | 说明 |",
            "| --- | --- | --- | --- | --- | --- |",
        ]
    )
    for rule, ok, latency_ms, msg in probe_rows:
        rid = rule.get("id")
        if ok and isinstance(rid, int) and rid in dropped_reasons:
            st = "去重跳过"
            display_msg = f"{msg}（{dropped_reasons[rid]}）"
        else:
            st = "可用" if ok else "剔除"
            display_msg = msg
        stype = rule.get("sourceType", "HTML")
        report_lines.append(
            f"| {rule['id']} | {rule['name']} | {stype} | {st} | {latency_ms}ms | {display_msg} |"
        )

    args.report.parent.mkdir(parents=True, exist_ok=True)
    args.report.write_text("\n".join(report_lines) + "\n", encoding="utf-8")
    return 0


if __name__ == "__main__":
    sys.exit(main())
