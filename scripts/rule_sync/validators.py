"""Multi-protocol response validators for JSON API, RSS/Atom, and HTML rules."""

from __future__ import annotations

import json
import re
import xml.etree.ElementTree as ET
from typing import Any

try:
    from bs4 import BeautifulSoup  # type: ignore
except ImportError:  # pragma: no cover - optional for stdlib-only local runs
    BeautifulSoup = None

try:
    from lxml import html as lxml_html  # type: ignore
except ImportError:  # pragma: no cover - optional for stdlib-only local runs
    lxml_html = None

ZERO_INFO_HASH = "0" * 40
CSS_ATTR_SUFFIX_RE = re.compile(r"^[a-zA-Z0-9_-]+$")
MAGNET_OR_HASH_RE = re.compile(
    r"(?:magnet:\?xt=urn:btih:[a-zA-Z0-9]{32,40}|(?<![a-fA-F0-9])[a-fA-F0-9]{40}(?![a-fA-F0-9]))"
)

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
    import urllib.parse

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

    if "urn:btih:" in stripped.lower() and MAGNET_OR_HASH_RE.search(stripped):
        return True, "详情页磁力可用"

    if magnet_expr and (
        (magnet_expr.lower().startswith("css:") and BeautifulSoup is None)
        or (not magnet_expr.lower().startswith("css:") and lxml_html is None)
    ):
        return True, "详情页可达 (未安装解析器)"

    return False, "详情页未解析到磁力链接"


def is_valid_detail_files_selector(expr_model: dict[str, Any] | None) -> tuple[bool, str]:
    """Validates an optional detail-page file-list selector when present."""
    expr = expr_model if isinstance(expr_model, dict) else {}
    files_expr = str(expr.get("files") or "").strip()
    if not files_expr:
        return True, "未配置文件列表选择器"
    if files_expr.lower().startswith("css:"):
        selector, _attr = parse_css_spec(files_expr)
        if not selector:
            return False, "files CSS 选择器为空"
        if BeautifulSoup is None:
            return True, "files 选择器已声明 (未安装解析器)"
        try:
            from bs4 import BeautifulSoup as _Soup  # noqa: F401
            soup = BeautifulSoup("<html><body><ul class='files'><li>a.mkv</li></ul></body></html>", "html.parser")
            soup.select(selector)
            return True, "files 选择器可用"
        except Exception as exc:
            return False, f"files 选择器无效: {exc}"
    return True, "files XPath 选择器已声明"


