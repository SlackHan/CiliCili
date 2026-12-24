"""Prowlarr public Cardigann YAML conversion and fetcher."""

from __future__ import annotations

import copy
import datetime as dt
import re
import urllib.parse
from typing import Any

from .http_utils import DEFAULT_USER_AGENT, http_get_text, utc_now_str
from .yaml_mini import load_yaml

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
    http_get: Any = http_get_text,
) -> tuple[int, str, str]:
    """Fetches a Cardigann YAML definition from Prowlarr/Indexers with version directory fallback."""
    version_list = list(versions) if versions else ["v11"]
    last_status = 404
    last_ver = version_list[0]
    for ver in version_list:
        last_ver = ver
        raw_url = f"{PROWLARR_DEFINITIONS_ROOT}/{ver}/{slug}.yml"
        status, _, body = http_get(raw_url, timeout=timeout)
        last_status = status
        if status == 200 and body.strip():
            return 200, ver, body
    return last_status, last_ver, ""


def sync_prowlarr_public_rules(
    start_id: int = 10201,
    timeout: int = 12,
    indexers: list[str] | None = None,
    versions: tuple[str, ...] | list[str] = PROWLARR_DEFINITION_VERSIONS,
    http_get: Any = http_get_text,
) -> tuple[list[dict[str, Any]], list[str]]:
    logs: list[str] = []
    converted: list[dict[str, Any]] = []
    next_id = start_id
    target_indexers = indexers if indexers is not None else CURATED_PROWLARR_INDEXERS

    for slug in target_indexers:
        try:
            status, ver, body = fetch_prowlarr_definition(
                slug, versions=versions, timeout=timeout, http_get=http_get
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


