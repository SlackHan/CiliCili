"""Cross-platform CSS selector compatibility tests against validators.py / soupsieve."""

from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

SCRIPTS_DIR = Path(__file__).resolve().parent
REPO_ROOT = SCRIPTS_DIR.parent
sys.path.insert(0, str(SCRIPTS_DIR))

try:
    from bs4 import BeautifulSoup
    import soupsieve
except ImportError as exc:  # pragma: no cover - must fail loudly in CI
    raise AssertionError(
        "selector compatibility tests require beautifulsoup4 and soupsieve; "
        "install scripts/requirements.txt"
    ) from exc

from rule_sync import validators


FIXTURE_PATH = REPO_ROOT / "scripts" / "fixtures" / "selector_compat_cases.json"
DEFAULT_RULES_PATH = REPO_ROOT / "app" / "src" / "main" / "assets" / "sites_default.json"
LIVE_RULES_PATH = REPO_ROOT / "rules" / "sites_live.json"
CSS_FIELDS = ("group", "title", "date", "size", "url", "magnet", "files")


def _load_json(path: Path):
    if not path.is_file():
        raise AssertionError(f"missing required file: {path}")
    return json.loads(path.read_text(encoding="utf-8"))


def _compile_css_expr(expr: str) -> str:
    selector, _attr = validators.parse_css_spec(expr)
    if not selector:
        return ""
    normalized = validators._normalize_soup_selector(selector)
    soupsieve.compile(normalized)
    return normalized


def _extract_case(html: str, expr_model: dict) -> list[dict[str, str]]:
    parser_name = "lxml" if validators.lxml_html is not None else "html.parser"
    soup = BeautifulSoup(html, parser_name)
    group_sel = _compile_css_expr(str(expr_model.get("group") or ""))
    if not group_sel:
        return []
    rows: list[dict[str, str]] = []
    for node in soup.select(group_sel):
        title = validators._eval_bs4_expr(node, str(expr_model.get("title") or ""), False)
        if not title:
            continue
        rows.append(
            {
                "title": title,
                "date": validators._eval_bs4_expr(node, str(expr_model.get("date") or ""), False),
                "size": validators._eval_bs4_expr(node, str(expr_model.get("size") or ""), False),
                "url": validators._eval_bs4_expr(node, str(expr_model.get("url") or ""), True)
                if expr_model.get("url")
                else "",
                "magnet": validators._eval_bs4_expr(node, str(expr_model.get("magnet") or ""), True)
                if expr_model.get("magnet")
                else "",
            }
        )
    return rows


class SelectorCompatTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        if validators.BeautifulSoup is None:
            raise AssertionError("validators.BeautifulSoup is unavailable; install beautifulsoup4")
        cls.fixture = _load_json(FIXTURE_PATH)

    def test_requires_soupsieve_and_bs4(self) -> None:
        self.assertIsNotNone(BeautifulSoup)
        self.assertTrue(hasattr(soupsieve, "compile"))
        self.assertIs(validators.BeautifulSoup, BeautifulSoup)

    def test_shared_fixture_valid_selectors_extract_expected_values(self) -> None:
        cases = self.fixture.get("validCases") or []
        self.assertGreater(len(cases), 0)
        for case in cases:
            expected = case.get("pythonExpected") or case.get("expected") or []
            for field in CSS_FIELDS:
                expr = str((case.get("expressionModel") or {}).get(field) or "")
                if expr.lower().startswith("css:"):
                    _compile_css_expr(expr)
            got = _extract_case(case["html"], case["expressionModel"])
            self.assertEqual(len(expected), len(got), f"{case['id']} match count")
            for index, want in enumerate(expected):
                row = got[index]
                self.assertEqual(want.get("title", ""), row["title"], f"{case['id']} title")
                self.assertEqual(want.get("date", ""), row["date"], f"{case['id']} date")
                self.assertEqual(want.get("size", ""), row["size"], f"{case['id']} size")
                if case["expressionModel"].get("url"):
                    self.assertEqual(want.get("url", ""), row["url"], f"{case['id']} url")
                if case["expressionModel"].get("magnet"):
                    self.assertEqual(want.get("magnet", ""), row["magnet"], f"{case['id']} magnet")

    def test_shared_fixture_detail_files_selectors_extract_expected_names(self) -> None:
        cases = self.fixture.get("filesCases") or []
        self.assertGreater(len(cases), 0)
        parser_name = "lxml" if validators.lxml_html is not None else "html.parser"
        for case in cases:
            expr = str(case.get("files") or "")
            self.assertTrue(expr.lower().startswith("css:"), f"{case['id']} files expr must be css:")
            compiled = _compile_css_expr(expr)
            soup = BeautifulSoup(case["html"], parser_name)
            names = [node.get_text(" ", strip=True) for node in soup.select(compiled)]
            names = [name for name in names if name]
            # Preserve encounter order while dropping duplicates, matching Android parseDetailFiles.
            deduped: list[str] = []
            for name in names:
                if name not in deduped:
                    deduped.append(name)
            self.assertEqual(case.get("expected") or [], deduped, f"{case['id']} files")
            ok, msg = validators.is_valid_detail_files_selector({"files": expr})
            self.assertTrue(ok, f"{case['id']} files selector rejected by prober/validators: {msg}")

    def test_shared_fixture_reject_cases_fail_soupsieve_compile(self) -> None:
        cases = self.fixture.get("rejectCases") or []
        self.assertGreater(len(cases), 0)
        for case in cases:
            expr = case["selector"]
            selector, _attr = validators.parse_css_spec(expr)
            normalized = validators._normalize_soup_selector(selector)
            with self.assertRaises((soupsieve.SelectorSyntaxError, NotImplementedError)):
                soupsieve.compile(normalized)

    def test_shared_fixture_guard_accept_cases_compile_on_soupsieve(self) -> None:
        cases = self.fixture.get("guardAcceptCases") or []
        self.assertGreater(len(cases), 0)
        for case in cases:
            expr = case["selector"]
            selector, _attr = validators.parse_css_spec(expr)
            normalized = validators._normalize_soup_selector(selector)
            try:
                soupsieve.compile(normalized)
            except Exception as exc:
                self.fail(f"{case['id']} should compile on soupsieve: {expr} ({exc})")

    def test_contains_is_normalized_before_soupsieve_compile(self) -> None:
        raw = "div.item:contains(Linux)"
        normalized = validators._normalize_soup_selector(raw)
        self.assertEqual("div.item:-soup-contains(Linux)", normalized)
        soupsieve.compile(normalized)
        nested = "div.item:contains(Mint)"
        self.assertEqual("div.item:-soup-contains(Mint)", validators._normalize_soup_selector(nested))
        soupsieve.compile(validators._normalize_soup_selector(nested))

    def test_bundled_and_live_css_expressions_compile_on_soupsieve(self) -> None:
        for path in (DEFAULT_RULES_PATH, LIVE_RULES_PATH):
            rules = _load_json(path)
            self.assertIsInstance(rules, list)
            css_count = 0
            for rule in rules:
                source_type = str(rule.get("sourceType") or "HTML").upper()
                if source_type != "HTML":
                    continue
                expr_model = rule.get("expressionModel") or {}
                for field in CSS_FIELDS:
                    expr = str(expr_model.get(field) or "").strip()
                    if not expr.lower().startswith("css:"):
                        continue
                    css_count += 1
                    try:
                        compiled = _compile_css_expr(expr)
                    except Exception as exc:
                        self.fail(
                            f"{path.name} rule {rule.get('id')} {field} failed soupsieve compile: "
                            f"{expr} ({exc})"
                        )
                    self.assertTrue(
                        compiled or "@" in expr,
                        f"{path.name} rule {rule.get('id')} {field} parsed to empty selector: {expr}",
                    )
            self.assertGreater(css_count, 0, f"{path.name} should contain css: expressions")


if __name__ == "__main__":
    unittest.main()
