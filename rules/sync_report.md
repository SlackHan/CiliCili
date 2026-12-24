# CiliCili 规则同步与测活报告

- 更新时间 (UTC): `2026-12-24 13:08:23`
- 候选总数: `26`
- 通过真解析测活 / 去重后保留输出: `17` / `14`（去重 `3`）
- 剔除分布: Cloudflare 盾 `5` · 假200/解析无结果 `1` · HTTP 错误 `1` · 网络异常 `0`

## 同步日志

- 已转换 Prowlarr 公开规则 [uindex@v11] -> #10201 Uindex
- 已转换 Prowlarr 公开规则 [nyaasi@v11] -> #10202 Nyaa.si
- 已转换 Prowlarr 公开规则 [tokyotosho@v11] -> #10203 Tokyo Toshokan
- 已转换 Prowlarr 公开规则 [dmhy@v11] -> #10204 dmhy
- 已转换 Prowlarr 公开规则 [eztv@v11] -> #10205 EZTV
- 已转换 Prowlarr 公开规则 [limetorrents@v11] -> #10206 LimeTorrents
- 已转换 Prowlarr 公开规则 [thepiratebay@v11] -> #10207 The Pirate Bay
- 已转换 Prowlarr 公开规则 [1337x@v11] -> #10208 1337x
- 已转换 Prowlarr 公开规则 [acgrip@v11] -> #10209 ACG.RIP
- 已转换 Prowlarr 公开规则 [0magnet@v11] -> #10210 0Magnet
- 已转换 Prowlarr 公开规则 [magnetcat@v11] -> #10211 Magnet Cat
- 镜像自动切换 [Nyaa.si]: https://nyaa.si -> https://nyaa.wiki
- 镜像自动切换 [Tokyo Toshokan]: https://www.tokyotosho.info -> https://www.tokyotosho.se
- 已去重冗余源 [Nyaa.si #10202] -> 保留 [Nyaa 动漫 RSS #10102]
- 已去重冗余源 [Tokyo Toshokan #10203] -> 保留 [TokyoTosho RSS #10110]
- 已去重冗余源 [dmhy #10204] -> 保留 [动漫花园 RSS #10103]

## 节点状态明细

| ID | 名称 | 类型 | 状态 | 耗时 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 10002 | 磁力引擎搜索 | HTML | 可用 | 768ms | 解析命中 10 条 · 详情页磁力可用 |
| 10007 | ØMagnet | HTML | 剔除 | 444ms | HTML CSS 解析异常: Using strict rules as proposed by CSS, the complex selectors at postition 35 is not allowed
  line 1:
table.file-list > tbody > tr:has(td a[href])
                                   ^ |
| 10027 | 磁力多 | HTML | 可用 | 674ms | 解析命中 12 条 |
| 10032 | 天天磁力 | HTML | 剔除 | 673ms | HTML CSS 解析异常: Using strict rules as proposed by CSS, the complex selectors at postition 15 is not allowed
  line 1:
div.card:has(h5 a[href^="/detail/"])
               ^ |
| 10041 | 磁力片 | HTML | 可用 | 209ms | 解析命中 12 条 |
| 10101 | 海盗湾 API | JSON_API | 剔除 | 76ms | HTTP 403 Cloudflare 盾 |
| 10102 | Nyaa 动漫 RSS | RSS | 可用 | 688ms | 解析命中 75 条 (词:frieren) |
| 10103 | 动漫花园 RSS | RSS | 可用 | 583ms | 解析命中 500 条 (词:frieren) |
| 10105 | Torrents-CSV API | JSON_API | 可用 | 371ms | 解析命中 25 条 |
| 10106 | SolidTorrents API | JSON_API | 可用 | 545ms | 解析命中 20 条 |
| 10107 | BT4G 磁力 RSS | RSS | 可用 | 594ms | 解析命中 15 条 |
| 10108 | YTS 影视 API | JSON_API | 可用 | 1046ms | 解析命中 1 条 (探针页) |
| 10109 | 蜜柑计划 RSS | RSS | 可用 | 649ms | 解析命中 100 条 (词:frieren) |
| 10110 | TokyoTosho RSS | RSS | 可用 | 1451ms | 解析命中 149 条 (词:frieren) |
| 10111 | Knaben 多站聚合 | HTML | 可用 | 535ms | 解析命中 30 条 |
| 10201 | Uindex | HTML | 可用 | 514ms | 解析命中 30 条 |
| 10202 | Nyaa.si | HTML | 去重跳过 | 1859ms | 解析命中 30 条 (词:frieren) [镜像:https://nyaa.wiki]（与优先源 [Nyaa 动漫 RSS #10102] 重复） |
| 10203 | Tokyo Toshokan | HTML | 去重跳过 | 587ms | 解析命中 15 条 (词:frieren) [镜像:https://www.tokyotosho.se]（与优先源 [TokyoTosho RSS #10110] 重复） |
| 10204 | dmhy | HTML | 去重跳过 | 205ms | 解析命中 30 条 (词:frieren)（与优先源 [动漫花园 RSS #10103] 重复） |
| 10205 | EZTV | HTML | 剔除 | 62ms | HTTP 403 Cloudflare 盾 |
| 10206 | LimeTorrents | HTML | 剔除 | 85ms | HTTP 403 Cloudflare 盾 |
| 10207 | The Pirate Bay | JSON_API | 剔除 | 29ms | HTTP 403 Cloudflare 盾 |
| 10208 | 1337x | HTML | 剔除 | 75ms | HTTP 403 Cloudflare 盾 |
| 10209 | ACG.RIP | HTML | 剔除 | 646ms | HTML 解析无结果 (group=0) |
| 10210 | 0Magnet | HTML | 可用 | 660ms | 解析命中 29 条 · 详情页磁力可用 |
| 10211 | Magnet Cat | HTML | 剔除 | 88ms | HTTP 403 |
