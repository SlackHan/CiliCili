"""HTTP fetch utilities, UTC formatting, and Cloudflare challenge detection."""

from __future__ import annotations

import datetime as dt
import urllib.error
import urllib.request

DEFAULT_USER_AGENT = (
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/132.0.0.0 Safari/537.36"
)
MAX_HTTP_RESPONSE_BYTES = 8 * 1024 * 1024


def utc_now_str() -> str:
    return dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d %H:%M:%S")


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
