"""Live rule probing, two-step detail sampling, deduplication, and rule merging."""

from __future__ import annotations

import copy
import time
import urllib.parse
from typing import Any

from .domain_discovery import replace_rule_origin
from .http_utils import http_get_text, is_cloudflare_challenge
from .validators import (
    _parse_html_response,
    is_valid_detail_files_selector,
    is_valid_detail_magnet_response,
    is_valid_json_api_response,
    is_valid_rss_response,
    resolve_detail_url,
)

FALLBACK_PROBE_KEYWORDS: tuple[str, ...] = ("frieren", "inception")

ANIME_PROBE_HINTS: tuple[str, ...] = (
    "nyaa", "mikan", "dmhy", "tokyotosho", "tokyo-tosho", "acgrip", "acg.rip", "动漫", "蜜柑", "动画"
)
MOVIE_PROBE_HINTS: tuple[str, ...] = ("yts", "影视", "电影")
SERIES_PROBE_HINTS: tuple[str, ...] = ("eztv", "美剧")


def _infer_builtin_probe_keyword(rule: dict[str, Any]) -> str | None:
    req = rule.get("request") if isinstance(rule.get("request"), dict) else {}
    raw_url = str(req.get("mainUrl") or req.get("searchUrl") or "")
    host = urllib.parse.urlparse(raw_url).hostname or ""
    haystack = f"{rule.get('name', '')} {host}".lower()
    if any(hint in haystack for hint in ANIME_PROBE_HINTS):
        return "frieren"
    if any(hint in haystack for hint in MOVIE_PROBE_HINTS):
        return "inception"
    if any(hint in haystack for hint in SERIES_PROBE_HINTS):
        return "breaking"
    return None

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
    parse_html: Any = _parse_html_response,
    target_url: str | None = None,
) -> tuple[bool, bool, int, str]:
    """Returns (ok, retry_with_fallback_keyword, latency_ms, message)."""
    url = target_url.strip() if target_url else build_probe_url(rule, keyword)
    if not url.startswith(("http://", "https://")):
        return False, False, 0, "searchUrl 无效"

    start = time.monotonic()
    headers = rule.get("request", {}).get("header", {})
    req_headers = headers if isinstance(headers, dict) else None
    source_type = str(rule.get("sourceType", "HTML")).upper()
    expr_model = rule.get("expressionModel") if isinstance(rule.get("expressionModel"), dict) else {}

    try:
        status, resp_headers, body = http_get(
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

        ok, _, msg, detail_urls = parse_html(body, expr_model)
        if not ok:
            return False, ("无结果" in msg), latency_ms, msg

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
                d_status, d_headers, d_body = http_get(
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
                    files_ok, files_msg = is_valid_detail_files_selector(expr_model)
                    if not files_ok:
                        return False, True, total_latency_ms, files_msg
                    suffix = f"{msg} · {d_msg}"
                    if str(expr_model.get("files") or "").strip():
                        suffix = f"{suffix} · {files_msg}"
                    return True, False, total_latency_ms, suffix
                last_detail_err = d_msg

            if probed_any:
                total_latency_ms = int((time.monotonic() - start) * 1000)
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
    http_get: Any = http_get_text,
    parse_html: Any = _parse_html_response,
) -> tuple[dict[str, Any], bool, int, str]:
    """Probes [rule] with fallback keywords and alternate `_mirrorOrigins`, returning the winning rule."""
    candidate_rules: list[tuple[dict[str, Any], str | None]] = [(copy.deepcopy(rule), None)]
    mirrors = rule.get("_mirrorOrigins")
    if isinstance(mirrors, list):
        for mirror_origin in mirrors:
            m_str = str(mirror_origin or "").strip().rstrip("/")
            if m_str.startswith(("http://", "https://")):
                candidate_rules.append((replace_rule_origin(rule, m_str), m_str))

    last_latency = 0
    last_msg = "未测活"
    best_rule = candidate_rules[0][0]

    for cand_rule, switched_origin in candidate_rules:
        targets: list[tuple[str | None, str, str]] = []
        raw_probe_url = str(cand_rule.get("probeUrl") or "").strip()
        if raw_probe_url.lower().startswith(("http://", "https://")):
            targets.append((raw_probe_url, "", " (探针页)"))

        seen_kws: set[str] = set()
        def _add_kw(raw_kw: str, note: str) -> None:
            clean = raw_kw.strip()
            if clean and clean.lower() not in seen_kws:
                seen_kws.add(clean.lower())
                targets.append((None, clean, note))

        rule_probe_kw = str(cand_rule.get("probeKeyword") or "").strip()
        if rule_probe_kw:
            _add_kw(rule_probe_kw, f" (词:{rule_probe_kw})" if rule_probe_kw.lower() != keyword.lower() else "")
        else:
            inferred = _infer_builtin_probe_keyword(cand_rule)
            if inferred:
                _add_kw(inferred, f" (词:{inferred})")

        _add_kw(keyword, "")
        for fb in fallback_keywords:
            if fb:
                _add_kw(fb, f" (词:{fb})")

        for direct_url, kw, kw_note in targets:
            ok, can_retry_kw, latency_ms, msg = _probe_single_request(
                cand_rule,
                kw,
                timeout,
                http_get=http_get,
                parse_html=parse_html,
                target_url=direct_url,
            )
            last_latency = latency_ms
            last_msg = msg
            if ok:
                mirror_note = f" [镜像:{switched_origin}]" if switched_origin else ""
                return cand_rule, True, latency_ms, f"{msg}{kw_note}{mirror_note}"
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
