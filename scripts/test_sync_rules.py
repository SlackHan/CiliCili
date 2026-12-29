import json
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import sync_rules


SAMPLE_PUBLIC_CARDIGANN_YAML = """
id: samplepublic
name: Sample Public Tracker
description: Clean public GET tracker
type: public
links:
  - https://sample.example.org/
search:
  paths:
    - path: search/{{ .Keywords }}/{{ .Page }}/
      method: get
  rows:
    selector: table.torrents tbody tr
  fields:
    title:
      selector: td.name a.title
    details:
      selector: td.name a.title
      attribute: href
    size:
      selector: td.size
    date:
      selector: td.date
    magnet:
      selector: td.dl a.magnet
      attribute: href
"""

SAMPLE_PRIVATE_CARDIGANN_YAML = """
id: sampleprivate
name: Private Tracker
type: private
links:
  - https://private.example.org/
search:
  paths:
    - path: browse.php?q={{ .Keywords }}
      method: get
  rows:
    selector: table tr
  fields:
    title:
      selector: td a
    download:
      selector: td a
      attribute: href
"""

SAMPLE_CONDITIONAL_LIMETORRENTS_YAML = """
id: limetorrents
name: LimeTorrents
description: LimeTorrents is a Public general torrent index
type: public
links:
  - https://www.limetorrents.lol/
settings:
  - name: primarydownloadlink
    type: select
    default: "magnet:"
  - name: sort
    type: select
    default: date
download:
  selectors:
    - selector: a.csprite_dltorrent[href*="{{ .Config.primarydownloadlink }}"]
      attribute: href
search:
  paths:
    - path: "{{ if .Keywords }}search/all/{{ .Keywords }}/{{ .Config.sort }}/1/{{ else }}/latest100{{ end }}"
  rows:
    selector: .table2 > tbody > tr[bgcolor]
  fields:
    title:
      selector: div.tt-name > a[href^="/"]
      attribute: href
    details:
      selector: div.tt-name > a[href^="/"]
      attribute: href
    download:
      selector: div.tt-name > a[href^="/"]
      attribute: href
    date:
      selector: td:nth-child(2)
    size:
      selector: td:nth-child(3)
"""

SAMPLE_INFOHASH_AND_ENTRY_INPUTS_YAML = """
id: magnetcat
name: MagnetCat
type: public
links:
  - https://magnetcat.example.org/
settings:
  - name: cat-id
    type: select
    default: 0
  - name: sort
    type: select
    default: 2
search:
  paths:
    - path: search.html
      inputs:
        q: "{{ if .Keywords }}{{ .Keywords }}{{ else }}{{ .Today.Year }}{{ end }}"
        cat: "{{ .Config.cat-id }}"
  inputs:
    sort: "{{ .Config.sort }}"
    unused: "{{ .Config.nonexistent }}"
  rows:
    selector: article.zsky-result-row
  fields:
    title_default:
      selector: a[href^="/hash/"]
    infohash:
      selector: a[href^="/hash/"]
      attribute: href
    date:
      selector: div.zsky-result-meta span:nth-child(1)
    size:
      selector: div.zsky-result-meta span:nth-child(2)
"""

SAMPLE_JSON_CARDIGANN_YAML = r"""
id: thepiratebay
name: The Pirate Bay
type: public
links:
  - https://thepiratebay.org/
settings:
  - name: apiurl
    type: text
    default: apibay.org
  - name: uploader
    type: text
search:
  paths:
    - path: "https://{{ .Config.apiurl }}/{{ if .Keywords }}q.php?q={{ .Keywords }}&cat={{ join .Categories \",\" }}{{ else }}precompiled/data_top100.json{{ end }}"
      response:
        type: json
  rows:
    selector: "${{ if .Config.uploader }}:has(username:contains({{ .Config.uploader }})){{ else }}{{ end }}"
  fields:
    title:
      selector: name
    infohash:
      selector: info_hash
    date:
      selector: added
    size:
      selector: size
"""


class SyncRulesTest(unittest.TestCase):
    def test_convert_cardigann_yaml_public_and_reject_private(self) -> None:
        converted = sync_rules.convert_cardigann_yaml(SAMPLE_PUBLIC_CARDIGANN_YAML, 10201)
        self.assertIsNotNone(converted)
        assert converted is not None
        self.assertEqual(10201, converted["id"])
        self.assertEqual("Sample Public Tracker", converted["name"])
        self.assertEqual("HTML", converted["sourceType"])
        self.assertEqual("https://sample.example.org", converted["request"]["mainUrl"])
        self.assertEqual(
            "https://sample.example.org/search/[keyword]/[page]/",
            converted["request"]["searchUrl"],
        )
        expr = converted["expressionModel"]
        self.assertEqual("css:table.torrents tbody tr", expr["group"])
        self.assertEqual("css:td.name a.title", expr["title"])
        self.assertEqual("css:td.size", expr["size"])
        self.assertEqual("css:td.dl a.magnet@href", expr["magnet"])
        self.assertEqual("", expr["url"])

        self.assertIsNone(sync_rules.convert_cardigann_yaml(SAMPLE_PRIVATE_CARDIGANN_YAML, 10202))

    def test_convert_cardigann_yaml_conditional_template_and_top_download(self) -> None:
        converted = sync_rules.convert_cardigann_yaml(SAMPLE_CONDITIONAL_LIMETORRENTS_YAML, 10205)
        self.assertIsNotNone(converted)
        assert converted is not None
        self.assertEqual("LimeTorrents", converted["name"])
        self.assertEqual(
            "https://www.limetorrents.lol/search/all/[keyword]/date/1/",
            converted["request"]["searchUrl"],
        )
        expr = converted["expressionModel"]
        self.assertEqual('css:div.tt-name > a[href^="/"]@href', expr["url"])
        self.assertEqual('css:a.csprite_dltorrent[href*="magnet:"]@href', expr["magnet"])

    def test_convert_cardigann_yaml_entry_inputs_title_default_and_infohash(self) -> None:
        converted = sync_rules.convert_cardigann_yaml(SAMPLE_INFOHASH_AND_ENTRY_INPUTS_YAML, 10206)
        self.assertIsNotNone(converted)
        assert converted is not None
        self.assertEqual(
            "https://magnetcat.example.org/search.html?q=[keyword]&cat=0&sort=2",
            converted["request"]["searchUrl"],
        )
        expr = converted["expressionModel"]
        self.assertEqual('css:a[href^="/hash/"]', expr["title"])
        self.assertEqual("", expr["url"])
        self.assertEqual('css:a[href^="/hash/"]@href', expr["magnet"])

    def test_convert_cardigann_yaml_json_response_type(self) -> None:
        converted = sync_rules.convert_cardigann_yaml(SAMPLE_JSON_CARDIGANN_YAML, 10207)
        self.assertIsNotNone(converted)
        assert converted is not None
        self.assertEqual("JSON_API", converted["sourceType"])
        self.assertEqual("https://apibay.org", converted["request"]["mainUrl"])
        self.assertEqual(
            "https://apibay.org/q.php?q=[keyword]&cat=0",
            converted["request"]["searchUrl"],
        )
        expr = converted["expressionModel"]
        self.assertEqual("", expr["group"])
        self.assertEqual("name", expr["title"])
        self.assertEqual("info_hash", expr["magnet"])

    def test_prowlarr_version_directory_fallback(self) -> None:
        calls: list[str] = []

        def fake_http_get(url: str, headers=None, timeout: int = 12):
            calls.append(url)
            if "/v12/" in url:
                return 404, {}, "Not Found"
            if "/v11/" in url:
                return 200, {}, SAMPLE_PUBLIC_CARDIGANN_YAML
            return 404, {}, "Not Found"

        with mock.patch.object(sync_rules, "http_get_text", side_effect=fake_http_get):
            rules, logs = sync_rules.sync_prowlarr_public_rules(
                start_id=10201,
                indexers=["samplepublic"],
                versions=("v12", "v11", "v10"),
            )

        self.assertEqual(1, len(rules))
        self.assertEqual(10201, rules[0]["id"])
        self.assertEqual(2, len(calls))
        self.assertTrue(any("samplepublic@v11" in line for line in logs))

    def test_replace_rule_origin_updates_urls_and_headers(self) -> None:
        rule = {
            "id": 10001,
            "name": "SOBT",
            "request": {
                "method": "GET",
                "mainUrl": "https://sobt22.top",
                "searchUrl": "https://sobt22.top/[keyword].html?sort=rel&page=[page]",
                "header": {
                    "Host": "sobt22.top",
                    "Referer": "https://sobt22.top/",
                    "Origin": "https://sobt22.top",
                },
            },
        }
        updated = sync_rules.replace_rule_origin(rule, "https://sobt99.top")
        self.assertEqual("https://sobt99.top", updated["request"]["mainUrl"])
        self.assertEqual(
            "https://sobt99.top/[keyword].html?sort=rel&page=[page]",
            updated["request"]["searchUrl"],
        )
        self.assertEqual("sobt99.top", updated["request"]["header"]["Host"])
        self.assertEqual("https://sobt99.top/", updated["request"]["header"]["Referer"])
        self.assertEqual("https://sobt99.top", updated["request"]["header"]["Origin"])

    def test_apply_domain_sources_update_and_graceful_degradation(self) -> None:
        base_rules = [
            {
                "id": 10001,
                "name": "SOBT",
                "request": {
                    "mainUrl": "https://sobt22.top",
                    "searchUrl": "https://sobt22.top/[keyword].html",
                    "header": {"Referer": "https://sobt22.top/"},
                },
            },
            {
                "id": 10019,
                "name": "磁力爬",
                "request": {
                    "mainUrl": "https://clp138.shop",
                    "searchUrl": "https://clp138.shop/Search/[keyword]",
                    "header": {"Referer": "https://clp138.shop/"},
                },
            },
        ]
        cfg = {
            "entries": [
                {
                    "id": 10001,
                    "name": "SOBT",
                    "publishUrl": "https://dead-publish.example.org/",
                    "publishUrls": [
                        "https://dead-publish.example.org/",
                        "https://mirror-publish.example.org/",
                    ],
                    "domainRegex": r"https?://sobt[0-9]+\.top",
                },
                {
                    "id": 10019,
                    "name": "磁力爬",
                    "publishUrl": "https://unreachable.example.org/",
                    "domainRegex": r"https?://clp[0-9]+\.shop",
                },
            ]
        }

        def fake_http_get(url: str, headers=None, timeout: int = 12):
            if "dead-publish" in url:
                return 502, {}, "Bad Gateway"
            if "mirror-publish" in url:
                return 200, {}, "最新地址: <a href='https://sobt88.top'>进入</a>"
            return 404, {}, "Not Found"

        with tempfile.TemporaryDirectory() as tmp_dir:
            cfg_path = Path(tmp_dir) / "domain_sources.json"
            cfg_path.write_text(json.dumps(cfg, ensure_ascii=False), encoding="utf-8")
            with mock.patch.object(sync_rules, "http_get_text", side_effect=fake_http_get):
                updated_rules, logs = sync_rules.apply_domain_sources(base_rules, cfg_path)

        self.assertEqual("https://sobt88.top", updated_rules[0]["request"]["mainUrl"])
        self.assertEqual(
            "https://sobt88.top/[keyword].html",
            updated_rules[0]["request"]["searchUrl"],
        )
        # Unreachable publish page preserves original rule without mutating it
        self.assertEqual("https://clp138.shop", updated_rules[1]["request"]["mainUrl"])
        self.assertTrue(any("域名已更新 [SOBT]" in line for line in logs))
        self.assertTrue(any("域名发现失败 [磁力爬]" in line for line in logs))

    def test_repo_domain_sources_json_has_valid_entries(self) -> None:
        cfg_path = Path(__file__).resolve().parent / "domain_sources.json"
        self.assertTrue(cfg_path.exists())
        data = json.loads(cfg_path.read_text(encoding="utf-8"))
        entries = data.get("entries", [])
        self.assertIsInstance(entries, list)
        self.assertGreaterEqual(len(entries), 5)
        for entry in entries:
            self.assertIn("id", entry)
            self.assertTrue(entry.get("publishUrl"))
            self.assertTrue(entry.get("domainRegex"))

    def test_is_valid_json_api_response_filters_sentinel(self) -> None:
        sentinel_body = '[{"id":"0","name":"No results returned","info_hash":"0000000000000000000000000000000000000000"}]'
        ok, count, _ = sync_rules.is_valid_json_api_response(sentinel_body, "")
        self.assertFalse(ok)
        self.assertEqual(0, count)

        nested_body = '{"data":{"movies":[{"title":"Ubuntu ISO","info_hash":"1111111111111111111111111111111111111111"}]}}'
        ok2, count2, _ = sync_rules.is_valid_json_api_response(nested_body, "data.movies")
        self.assertTrue(ok2)
        self.assertEqual(1, count2)

    def test_is_valid_rss_response_rss_and_atom(self) -> None:
        rss_xml = "<rss version='2.0'><channel><item><title>Ubuntu</title></item></channel></rss>"
        ok, count, _ = sync_rules.is_valid_rss_response(rss_xml)
        self.assertTrue(ok)
        self.assertEqual(1, count)

        atom_xml = "<feed xmlns='http://www.w3.org/2005/Atom'><entry><title>Debian</title></entry></feed>"
        ok2, count2, _ = sync_rules.is_valid_rss_response(atom_xml)
        self.assertTrue(ok2)
        self.assertEqual(1, count2)

    def test_is_valid_json_api_response_supports_nested_expression_model(self) -> None:
        yts_body = json.dumps(
            {
                "data": {
                    "movies": [
                        {
                            "title_long": "Inception (2010)",
                            "torrents": [
                                {"hash": "ce9156eb497762f8b7577b71c0647a4b0c3423e1"}
                            ],
                        }
                    ]
                }
            }
        )
        expr = {
            "group": "data.movies",
            "title": "title_long|title",
            "magnet": "torrents.0.hash",
        }
        ok, count, _ = sync_rules.is_valid_json_api_response(yts_body, "data.movies", expr)
        self.assertTrue(ok)
        self.assertEqual(1, count)

    def test_is_valid_html_response_detects_fake_200_when_parsers_available(self) -> None:
        padding = "<!-- " + ("x" * 600) + " -->"
        fake_page = f"<html><body>{padding}<div>Parking Page</div></body></html>"
        valid_css_page = (
            f"<html><body>{padding}<table><tbody>"
            '<tr data-id="abc"><td>PC</td>'
            '<td><a href="magnet:?xt=urn:btih:1111111111111111111111111111111111111111">Ubuntu</a></td>'
            "</tr></tbody></table></body></html>"
        )
        css_expr = {
            "group": "css:table tbody tr[data-id]",
            "title": 'css:td:nth-child(2) a[href^="magnet:"]',
            "url": "",
            "magnet": 'css:td:nth-child(2) a[href^="magnet:"]@href',
        }
        if sync_rules.BeautifulSoup is not None:
            ok_fake, _, _ = sync_rules.is_valid_html_response(fake_page, css_expr)
            self.assertFalse(ok_fake)
            ok_real, hits, _ = sync_rules.is_valid_html_response(valid_css_page, css_expr)
            self.assertTrue(ok_real)
            self.assertEqual(1, hits)

        xpath_expr = {
            "group": "//div[@class='item']",
            "title": ".//a",
            "url": ".//a/@href",
            "magnet": "//input/@value",
        }
        valid_xpath_page = f"<html><body>{padding}<div class='item'><a href='/d/1'>Ubuntu ISO</a></div></body></html>"
        if sync_rules.lxml_html is not None:
            ok_fake_x, _, _ = sync_rules.is_valid_html_response(fake_page, xpath_expr)
            self.assertFalse(ok_fake_x)
            ok_real_x, hits_x, _ = sync_rules.is_valid_html_response(valid_xpath_page, xpath_expr)
            self.assertTrue(ok_real_x)
            self.assertEqual(1, hits_x)

    def test_probe_and_resolve_rule_fallback_keyword_and_mirror_failover(self) -> None:
        multi_mirror_yaml = """
id: samplemirror
name: Sample Mirror
type: public
links:
  - https://dead-primary.example.org/
  - https://alive-mirror.example.org/
search:
  paths:
    - path: search?q={{ .Keywords }}
      method: get
      response:
        type: json
  rows:
    selector: items
  fields:
    title:
      selector: title
    infohash:
      selector: infohash
"""
        rule = sync_rules.convert_cardigann_yaml(multi_mirror_yaml, 10299)
        self.assertIsNotNone(rule)
        assert rule is not None
        self.assertEqual(["https://alive-mirror.example.org"], rule.get("_mirrorOrigins"))

        def fake_http_get(url: str, headers=None, timeout: int = 12):
            if "dead-primary" in url:
                return 403, {"cf-mitigated": "challenge"}, "Just a moment..."
            if "alive-mirror" in url and "q=ubuntu" in url:
                return 200, {}, '{"items": []}'
            if "alive-mirror" in url and "q=frieren" in url:
                return 200, {}, '{"items": [{"title": "Frieren", "infohash": "1111111111111111111111111111111111111111"}]}'
            return 404, {}, "Not Found"

        with mock.patch.object(sync_rules, "http_get_text", side_effect=fake_http_get):
            resolved, ok, _, msg = sync_rules.probe_and_resolve_rule(rule, keyword="ubuntu")

        self.assertTrue(ok)
        self.assertEqual("https://alive-mirror.example.org", resolved["request"]["mainUrl"])
        self.assertIn("frieren", msg)
        cleaned = sync_rules.strip_internal_fields(resolved)
        self.assertNotIn("_mirrorOrigins", cleaned)

    def test_deduplicate_live_rules_prefers_structured_and_curated_sources(self) -> None:
        live_rules = [
            {
                "id": 10007,
                "name": "ØMagnet",
                "sourceType": "HTML",
                "request": {"mainUrl": "https://wuji.me", "searchUrl": "https://wuji.me/s?q=[keyword]"},
                "expressionModel": {"url": "./td[1]/a/@href", "magnet": "//input/@value"},
            },
            {
                "id": 10102,
                "name": "Nyaa 动漫 RSS",
                "sourceType": "RSS",
                "request": {"mainUrl": "https://nyaa.si", "searchUrl": "https://nyaa.si/?page=rss&q=[keyword]"},
                "expressionModel": {},
            },
            {
                "id": 10202,
                "name": "Nyaa.si",
                "sourceType": "HTML",
                "request": {"mainUrl": "https://nyaa.wiki", "searchUrl": "https://nyaa.wiki/?q=[keyword]"},
                "expressionModel": {"url": "", "magnet": "css:a[href^='magnet:']@href"},
            },
            {
                "id": 10103,
                "name": "动漫花园 RSS",
                "sourceType": "RSS",
                "request": {"mainUrl": "https://dmhy.anoneko.com", "searchUrl": "https://dmhy.anoneko.com/rss?keyword=[keyword]"},
                "expressionModel": {},
            },
            {
                "id": 10204,
                "name": "dmhy",
                "sourceType": "HTML",
                "request": {"mainUrl": "https://share.dmhy.org", "searchUrl": "https://share.dmhy.org/s?keyword=[keyword]"},
                "expressionModel": {"url": "", "magnet": "css:a.magnet@href"},
            },
            {
                "id": 10210,
                "name": "0Magnet",
                "sourceType": "HTML",
                "request": {"mainUrl": "https://16mag.net", "searchUrl": "https://16mag.net/search?q=[keyword]"},
                "expressionModel": {"url": "css:td a@href", "magnet": "css:#input-magnet@value"},
            },
            {
                "id": 10203,
                "name": "Tokyo Toshokan",
                "sourceType": "HTML",
                "request": {"mainUrl": "https://www.tokyotosho.se", "searchUrl": "https://www.tokyotosho.se/search.php?terms=[keyword]"},
                "expressionModel": {"url": "", "magnet": "css:a[href^='magnet:']@href"},
            },
            {
                "id": 10299,
                "name": "MyNyaaMirrorCommunity",
                "sourceType": "HTML",
                "request": {"mainUrl": "https://unrelated-anime.example.org", "searchUrl": "https://unrelated-anime.example.org/s?q=[keyword]"},
                "expressionModel": {"url": "", "magnet": "css:a@href"},
            },
        ]

        kept, dropped, logs = sync_rules.deduplicate_live_rules(live_rules)
        kept_ids = [r["id"] for r in kept]
        # 10102 beats 10202, 10103 beats 10204, 10007 beats 10210 (16mag.net -> family:0magnet);
        # 10203 survives as failover because TokyoTosho RSS (10110) is absent;
        # 10299 is NOT falsely merged into family:nyaa despite containing "nyaa" in its name.
        self.assertEqual([10007, 10102, 10103, 10203, 10299], kept_ids)
        self.assertEqual({10202, 10204, 10210}, set(dropped.keys()))
        self.assertEqual(3, len(logs))

    def test_is_valid_detail_magnet_response(self) -> None:
        detail_with_magnet = (
            '<html><body><input id="input-magnet" '
            'value="magnet:?xt=urn:btih:1111111111111111111111111111111111111111&dn=Ubuntu"/></body></html>'
        )
        ok, msg = sync_rules.is_valid_detail_magnet_response(
            detail_with_magnet, {"magnet": "//input[@id='input-magnet']/@value"}
        )
        self.assertTrue(ok)
        self.assertIn("磁力可用", msg)

        detail_broken = "<html><body><h1>404 Torrent Removed</h1></body></html>"
        ok_broken, _ = sync_rules.is_valid_detail_magnet_response(detail_broken, {})
        self.assertFalse(ok_broken)

    def test_optional_detail_files_selector(self) -> None:
        ok_empty, msg_empty = sync_rules.is_valid_detail_files_selector({})
        self.assertTrue(ok_empty)
        self.assertIn("未配置", msg_empty)
        ok_css, _ = sync_rules.is_valid_detail_files_selector({"files": "css:ul.files li"})
        self.assertTrue(ok_css)
        ok_contains, _ = sync_rules.is_valid_detail_files_selector({"files": "css:li:contains(mkv)"})
        self.assertTrue(ok_contains)
        bad, _ = sync_rules.is_valid_detail_files_selector({"files": "css:"})
        self.assertFalse(bad)

    def test_resolve_detail_url_prefers_request_url_for_relative_paths(self) -> None:
        self.assertEqual(
            "https://site.example.org/sub/detail/42.html",
            sync_rules.resolve_detail_url(
                "https://site.example.org",
                "https://site.example.org/sub/list.php?q=ubuntu",
                "detail/42.html",
            ),
        )
        self.assertEqual(
            "https://site.example.org/view.php?id=123",
            sync_rules.resolve_detail_url(
                "https://site.example.org",
                "https://site.example.org/sub/list.php?q=ubuntu",
                "/view.php?id=123",
            ),
        )

    def test_two_step_html_probe_samples_multiple_details_and_allows_keyword_fallback(self) -> None:
        hex_hash = "a" * 40
        two_step_rule = {
            "id": 10041,
            "name": "TwoStepHashDetailSite",
            "sourceType": "HTML",
            "request": {
                "mainUrl": "https://twostep.example.org",
                "searchUrl": "https://twostep.example.org/search?q=[keyword]",
                "header": {},
            },
            "expressionModel": {
                "group": "css:div.item",
                "title": "css:a",
                "url": "css:a@href",
                "magnet": "css:a.mag@href",
            },
        }
        padding = "<!-- " + ("x" * 600) + " -->"
        list_html_multi = (
            f"<html><body>{padding}"
            f"<div class='item'><a href='/view.php?id={hex_hash}'>Dead First Item</a></div>"
            f"<div class='item'><a href='/view.php?id={'b' * 40}'>Healthy Second Item</a></div>"
            "</body></html>"
        )
        good_detail = (
            '<html><body><a class="mag" '
            'href="magnet:?xt=urn:btih:bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb">DL</a></body></html>'
        )
        dead_detail = "<html><body><div>No magnet here</div></body></html>"

        # 1) When 1st detail URL (even with 40-hex id) returns 404, 2nd sampled detail succeeds
        visited: list[str] = []

        def fake_multi_http(url: str, headers=None, timeout: int = 12):
            visited.append(url)
            if "/search?" in url:
                return 200, {}, list_html_multi
            if url.endswith(f"/view.php?id={hex_hash}"):
                return 404, {}, "Not Found"
            if url.endswith(f"/view.php?id={'b' * 40}"):
                return 200, {}, good_detail
            return 404, {}, "Not Found"

        if sync_rules.BeautifulSoup is not None:
            with mock.patch.object(sync_rules, "http_get_text", side_effect=fake_multi_http):
                ok, _, _, msg = sync_rules._probe_single_request(two_step_rule, "ubuntu", 12)
            self.assertTrue(ok)
            self.assertIn("详情页磁力可用", msg)
            self.assertIn(f"https://twostep.example.org/view.php?id={hex_hash}", visited)
            self.assertIn(f"https://twostep.example.org/view.php?id={'b' * 40}", visited)
        else:
            with (
                mock.patch.object(sync_rules, "http_get_text", side_effect=fake_multi_http),
                mock.patch.object(
                    sync_rules,
                    "_parse_html_response",
                    return_value=(True, 2, "解析命中 2 条", [f"/view.php?id={hex_hash}", f"/view.php?id={'b' * 40}"]),
                ),
            ):
                ok, _, _, msg = sync_rules._probe_single_request(two_step_rule, "ubuntu", 12)
            self.assertTrue(ok)
            self.assertIn("详情页磁力可用", msg)

        # 2) When all sampled detail URLs for "ubuntu" fail with non-CF error, fallback keyword "frieren" is tried
        calls: list[str] = []

        def tracking_http(url: str, headers=None, timeout: int = 12):
            calls.append(url)
            if "q=ubuntu" in url:
                return 200, {}, list_html_multi
            if "q=frieren" in url:
                return 200, {}, list_html_multi
            if url.endswith(f"/view.php?id={hex_hash}"):
                return 404, {}, "Not Found"
            if url.endswith(f"/view.php?id={'b' * 40}"):
                # Fail on ubuntu's detail probe, succeed when probed under frieren
                return (200, {}, good_detail) if any("q=frieren" in u for u in calls) else (404, {}, "Not Found")
            return 404, {}, "Not Found"

        with (
            mock.patch.object(sync_rules, "http_get_text", side_effect=tracking_http),
            mock.patch.object(
                sync_rules,
                "_parse_html_response",
                return_value=(True, 2, "解析命中 2 条", [f"/view.php?id={hex_hash}", f"/view.php?id={'b' * 40}"]),
            ),
        ):
            _, ok_fb, _, msg_fb = sync_rules.probe_and_resolve_rule(
                two_step_rule, keyword="ubuntu", fallback_keywords=("frieren",)
            )
        self.assertTrue(ok_fb)
        self.assertIn("frieren", msg_fb)

    def test_empty_url_non_hash_magnet_expr_extracts_detail_urls_when_bs4_available(self) -> None:
        if sync_rules.BeautifulSoup is None:
            return
        padding = "<!-- " + ("x" * 600) + " -->"
        html_page = (
            f"<html><body>{padding}"
            "<div class='card'><a href='/detail/12345.html'>Ubuntu</a></div>"
            "</body></html>"
        )
        expr = {
            "group": "css:div.card",
            "title": "css:a",
            "url": "",
            "magnet": "css:a@href",
        }
        ok, count, _, detail_urls = sync_rules._parse_html_response(html_page, expr)
        self.assertTrue(ok)
        self.assertEqual(1, count)
        self.assertEqual(["/detail/12345.html"], detail_urls)

    def test_http_get_text_rejects_oversized_body(self) -> None:
        class FakeResp:
            status = 200

            class _Headers:
                def get_content_charset(self):
                    return "utf-8"

                def items(self):
                    return []

            headers = _Headers()

            def __enter__(self):
                return self

            def __exit__(self, exc_type, exc, tb):
                return False

            def read(self, n: int = -1) -> bytes:
                return b"a" * (n if n > 0 else 2048)

        with mock.patch("urllib.request.urlopen", return_value=FakeResp()):
            with self.assertRaises(ValueError):
                sync_rules.http_get_text("https://example.org/huge.bin", max_bytes=1024)

    def test_sync_rules_facade_exports_all_public_rule_sync_functions(self) -> None:
        from rule_sync import cardigann, cli, domain_discovery, http_utils, prober, validators, yaml_mini

        missing: list[str] = []
        for mod in (cardigann, cli, domain_discovery, http_utils, prober, validators, yaml_mini):
            for name, obj in vars(mod).items():
                if name.startswith("_"):
                    continue
                if callable(obj) and getattr(obj, "__module__", None) == mod.__name__:
                    if not hasattr(sync_rules, name):
                        missing.append(f"{mod.__name__}.{name}")
        for patched_helper in ("_parse_html_response", "_probe_single_request"):
            if not hasattr(sync_rules, patched_helper):
                missing.append(patched_helper)

        self.assertEqual([], missing, f"sync_rules.py facade missing symbols: {missing}")

    def test_probe_prefers_probe_url_and_vertical_probe_keyword_with_mirror_rewrite(self) -> None:
        calls: list[str] = []

        def fake_get(url: str, headers=None, timeout=12):
            calls.append(url)
            if url == "https://alive-yts.example/api/v2/list_movies.json?limit=1":
                return (
                    200,
                    {},
                    '{"status":"ok","data":{"movies":[{"title":"Inception","torrents":[{"hash":"1111111111111111111111111111111111111111"}]}]}}',
                )
            if url == "https://old-yts.example/api/v2/list_movies.json?limit=1":
                return 503, {}, "Down"
            return 404, {}, "Not Found"

        rule = {
            "id": 10108,
            "name": "YTS 影视 API",
            "sourceType": "JSON_API",
            "probeKeyword": "inception",
            "probeUrl": "https://old-yts.example/api/v2/list_movies.json?limit=1",
            "_mirrorOrigins": ["https://alive-yts.example"],
            "request": {
                "method": "GET",
                "mainUrl": "https://old-yts.example",
                "searchUrl": "https://old-yts.example/api/v2/list_movies.json?query_term=[keyword]",
                "header": {},
            },
            "expressionModel": {
                "group": "data.movies",
                "title": "title",
                "magnet": "torrents.0.hash",
            },
        }
        with mock.patch.object(sync_rules, "http_get_text", side_effect=fake_get):
            resolved, ok, _, msg = sync_rules.probe_and_resolve_rule(rule, keyword="ubuntu")
        self.assertTrue(ok)
        self.assertEqual(
            [
                "https://old-yts.example/api/v2/list_movies.json?limit=1",
                "https://alive-yts.example/api/v2/list_movies.json?limit=1",
            ],
            calls,
        )
        self.assertEqual(
            "https://alive-yts.example/api/v2/list_movies.json?limit=1",
            resolved["probeUrl"],
        )
        self.assertIn("探针页", msg)

        anime_calls: list[str] = []

        def fake_anime_get(url: str, headers=None, timeout=12):
            anime_calls.append(url)
            if "q=frieren" in url:
                return (
                    200,
                    {},
                    "<rss version='2.0'><channel><item><title>Frieren</title></item></channel></rss>",
                )
            return 200, {}, "<rss version='2.0'><channel></channel></rss>"

        anime_rule = {
            "id": 10109,
            "name": "蜜柑计划 RSS",
            "sourceType": "RSS",
            "request": {
                "method": "GET",
                "mainUrl": "https://mikan.example",
                "searchUrl": "https://mikan.example/rss?q=[keyword]",
                "header": {},
            },
            "expressionModel": {},
        }
        with mock.patch.object(sync_rules, "http_get_text", side_effect=fake_anime_get):
            _, ok_anime, _, anime_msg = sync_rules.probe_and_resolve_rule(anime_rule, keyword="ubuntu")
        self.assertTrue(ok_anime)
        self.assertEqual(["https://mikan.example/rss?q=frieren"], anime_calls)
        self.assertIn("frieren", anime_msg)


if __name__ == "__main__":
    unittest.main()
