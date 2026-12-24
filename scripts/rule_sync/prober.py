"""Live rule probing, keyword/mirror fallback resolution, and rule merging."""

from __future__ import annotations

import copy
import time
import urllib.parse
from typing import Any

from .domain_discovery import replace_rule_origin
from .http_utils import http_get_text, is_cloudflare_challenge
from .validators import (
    is_valid_html_response,
    is_valid_json_api_response,
    is_valid_rss_response,
)

FALLBACK_PROBE_KEYWORDS: tuple[str, ...] = ("frieren", "inception")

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
    http_get: Any = http_get_text,
) -> tuple[bool, bool, int, str]:
    """Returns (ok, retry_with_fallback_keyword, latency_ms, message)."""
    url = build_probe_url(rule, keyword)
    if not url.startswith(("http://", "https://")):
        return False, False, 0, "searchUrl 无效"

    start = time.monotonic()
    headers = rule.get("request", {}).get("header", {})
    source_type = str(rule.get("sourceType", "HTML")).upper()
    expr_model = rule.get("expressionModel") if isinstance(rule.get("expressionModel"), dict) else {}

    try:
        status, resp_headers, body = http_get(
            url,
            headers=headers if isinstance(headers, dict) else None,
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

        ok, _, msg = is_valid_html_response(body, expr_model)
        return ok, (not ok and "无结果" in msg), latency_ms, msg
    except Exception as exc:
        latency_ms = int((time.monotonic() - start) * 1000)
        return False, False, latency_ms, f"网络异常: {exc}"


def probe_and_resolve_rule(
    rule: dict[str, Any],
    keyword: str = "ubuntu",
    timeout: int = 12,
    fallback_keywords: tuple[str, ...] = FALLBACK_PROBE_KEYWORDS,
    http_get: Any = http_get_text,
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
            ok, can_retry_kw, latency_ms, msg = _probe_single_request(cand_rule, kw, timeout, http_get=http_get)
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
    http_get: Any = http_get_text,
) -> tuple[bool, int, str]:
    _, ok, latency_ms, msg = probe_and_resolve_rule(rule, keyword=keyword, timeout=timeout, http_get=http_get)
    return ok, latency_ms, msg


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


