#!/usr/bin/env python3
"""Sync and health-check CiliCili site rules (backward-compatible facade over `rule_sync`)."""

from __future__ import annotations

import sys
from pathlib import Path
from typing import Any

from rule_sync import cardigann as _cardigann
from rule_sync import cli as _cli
from rule_sync import domain_discovery as _domain_discovery
from rule_sync import http_utils as _http_utils
from rule_sync import prober as _prober
from rule_sync import validators as _validators
from rule_sync import yaml_mini as _yaml_mini

BeautifulSoup = _validators.BeautifulSoup
lxml_html = _validators.lxml_html
yaml = _yaml_mini.yaml

DEFAULT_USER_AGENT = _http_utils.DEFAULT_USER_AGENT
MAX_HTTP_RESPONSE_BYTES = _http_utils.MAX_HTTP_RESPONSE_BYTES
MAX_DETAIL_PROBE_SAMPLES = _validators.MAX_DETAIL_PROBE_SAMPLES
PROWLARR_RAW_BASE = _cardigann.PROWLARR_RAW_BASE
PROWLARR_DEFINITIONS_ROOT = _cardigann.PROWLARR_DEFINITIONS_ROOT
PROWLARR_DEFINITION_VERSIONS = _cardigann.PROWLARR_DEFINITION_VERSIONS
CURATED_PROWLARR_INDEXERS = _cardigann.CURATED_PROWLARR_INDEXERS
FALLBACK_PROBE_KEYWORDS = _prober.FALLBACK_PROBE_KEYWORDS
SITE_FAMILY_DOMAINS = _prober.SITE_FAMILY_DOMAINS
SITE_FAMILY_EXACT_ALIASES = _prober.SITE_FAMILY_EXACT_ALIASES

load_yaml = _yaml_mini.load_yaml
utc_now_str = _http_utils.utc_now_str
http_get_text = _http_utils.http_get_text
is_cloudflare_challenge = _http_utils.is_cloudflare_challenge

replace_rule_origin = _domain_discovery.replace_rule_origin
convert_cardigann_yaml = _cardigann.convert_cardigann_yaml
strip_internal_fields = _cardigann.strip_internal_fields

parse_css_spec = _validators.parse_css_spec
resolve_detail_url = _validators.resolve_detail_url
_parse_html_response = _validators._parse_html_response
is_valid_json_api_response = _validators.is_valid_json_api_response
is_valid_rss_response = _validators.is_valid_rss_response
is_valid_html_response = _validators.is_valid_html_response
is_valid_detail_magnet_response = _validators.is_valid_detail_magnet_response
is_valid_detail_files_selector = _validators.is_valid_detail_files_selector

build_probe_url = _prober.build_probe_url
canonical_site_family = _prober.canonical_site_family
deduplicate_live_rules = _prober.deduplicate_live_rules
merge_rules_by_id = _prober.merge_rules_by_id
parse_args = _cli.parse_args


def apply_domain_sources(
    rules: list[dict[str, Any]],
    domain_sources_path: Path,
    timeout: int = 12,
) -> tuple[list[dict[str, Any]], list[str]]:
    return _domain_discovery.apply_domain_sources(
        rules,
        domain_sources_path,
        timeout=timeout,
        http_get=http_get_text,
    )


def fetch_prowlarr_definition(
    slug: str,
    versions: tuple[str, ...] | list[str] = PROWLARR_DEFINITION_VERSIONS,
    timeout: int = 12,
) -> tuple[int, str, str]:
    return _cardigann.fetch_prowlarr_definition(
        slug,
        versions=versions,
        timeout=timeout,
        http_get=http_get_text,
    )


def sync_prowlarr_public_rules(
    start_id: int = 10201,
    timeout: int = 12,
    indexers: list[str] | None = None,
    versions: tuple[str, ...] | list[str] = PROWLARR_DEFINITION_VERSIONS,
) -> tuple[list[dict[str, Any]], list[str]]:
    return _cardigann.sync_prowlarr_public_rules(
        start_id=start_id,
        timeout=timeout,
        indexers=indexers,
        versions=versions,
        http_get=http_get_text,
    )


def _probe_single_request(
    rule: dict[str, Any],
    keyword: str,
    timeout: int,
) -> tuple[bool, bool, int, str]:
    return _prober._probe_single_request(
        rule,
        keyword=keyword,
        timeout=timeout,
        http_get=http_get_text,
        parse_html=_parse_html_response,
    )


def probe_and_resolve_rule(
    rule: dict[str, Any],
    keyword: str = "ubuntu",
    timeout: int = 12,
    fallback_keywords: tuple[str, ...] = FALLBACK_PROBE_KEYWORDS,
) -> tuple[dict[str, Any], bool, int, str]:
    return _prober.probe_and_resolve_rule(
        rule,
        keyword=keyword,
        timeout=timeout,
        fallback_keywords=fallback_keywords,
        http_get=http_get_text,
        parse_html=_parse_html_response,
    )


def probe_rule(
    rule: dict[str, Any],
    keyword: str = "ubuntu",
    timeout: int = 12,
) -> tuple[bool, int, str]:
    return _prober.probe_rule(
        rule,
        keyword=keyword,
        timeout=timeout,
        http_get=http_get_text,
    )


def main(argv: list[str] | None = None) -> int:
    return _cli.main(argv=argv, http_get=http_get_text)


if __name__ == "__main__":
    sys.exit(main())
