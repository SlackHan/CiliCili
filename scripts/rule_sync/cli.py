"""CLI entrypoint and Markdown probe report generator."""

from __future__ import annotations

import argparse
import concurrent.futures
import json
from pathlib import Path
from typing import Any

from .cardigann import strip_internal_fields, sync_prowlarr_public_rules
from .domain_discovery import apply_domain_sources
from .http_utils import http_get_text, utc_now_str
from .prober import (
    FALLBACK_PROBE_KEYWORDS,
    deduplicate_live_rules,
    merge_rules_by_id,
    probe_and_resolve_rule,
)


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


def main(argv: list[str] | None = None, http_get: Any = http_get_text) -> int:
    args = parse_args(argv)
    base_rules = json.loads(args.base_rules.read_text(encoding="utf-8"))
    if not isinstance(base_rules, list):
        raise ValueError("base-rules must contain a JSON array")

    logs: list[str] = []
    updated_base, domain_logs = apply_domain_sources(
        base_rules, args.domain_sources, timeout=args.timeout, http_get=http_get
    )
    logs.extend(domain_logs)

    prowlarr_rules: list[dict[str, Any]] = []
    if args.sync_prowlarr:
        prowlarr_rules, prowlarr_logs = sync_prowlarr_public_rules(timeout=args.timeout, http_get=http_get)
        logs.extend(prowlarr_logs)

    merged = merge_rules_by_id(updated_base, prowlarr_rules)
    probe_rows: list[tuple[dict[str, Any], bool, int, str]] = []
    passing_rules: list[dict[str, Any]] = []
    failed_rules: list[dict[str, Any]] = []
    dropped_reasons: dict[int, str] = {}

    if args.probe:
        with concurrent.futures.ThreadPoolExecutor(max_workers=max(1, args.workers)) as pool:
            future_map = {
                pool.submit(probe_and_resolve_rule, rule, args.keyword, args.timeout, FALLBACK_PROBE_KEYWORDS, http_get): rule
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
