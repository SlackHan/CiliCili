# CiliCili 规则同步与测活报告

- 更新时间 (UTC): `2026-12-22 01:57:20`
- 候选总数: `26`
- 通过真解析测活 / 保留输出: `17` / `17`
- 剔除分布: Cloudflare 盾 `6` · 假200/解析无结果 `1` · HTTP 错误 `1` · 网络异常 `1`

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

## 节点状态明细

| ID | 名称 | 类型 | 状态 | 耗时 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 10002 | 磁力引擎搜索 | HTML | 可用 | 318ms | 解析命中 10 条 |
| 10007 | ØMagnet | HTML | 可用 | 582ms | 解析命中 29 条 |
| 10027 | 磁力多 | HTML | 可用 | 606ms | 解析命中 12 条 |
| 10032 | 天天磁力 | HTML | 可用 | 614ms | 解析命中 15 条 |
| 10041 | 磁力片 | HTML | 可用 | 184ms | 解析命中 12 条 |
| 10101 | 海盗湾 API | JSON_API | 剔除 | 150ms | HTTP 403 Cloudflare 盾 |
| 10102 | Nyaa 动漫 RSS | RSS | 可用 | 257ms | 解析命中 1 条 |
| 10103 | 动漫花园 RSS | RSS | 可用 | 306ms | 解析命中 2 条 |
| 10105 | Torrents-CSV API | JSON_API | 可用 | 533ms | 解析命中 25 条 |
| 10106 | SolidTorrents API | JSON_API | 可用 | 582ms | 解析命中 20 条 |
| 10107 | BT4G 磁力 RSS | RSS | 可用 | 298ms | 解析命中 15 条 |
| 10108 | YTS 影视 API | JSON_API | 可用 | 367ms | 解析命中 1 条 (词:inception) |
| 10109 | 蜜柑计划 RSS | RSS | 可用 | 819ms | 解析命中 100 条 (词:frieren) |
| 10110 | TokyoTosho RSS | RSS | 可用 | 11284ms | 解析命中 13 条 |
| 10111 | Knaben 多站聚合 | HTML | 可用 | 850ms | 解析命中 30 条 |
| 10201 | Uindex | HTML | 剔除 | 72ms | HTTP 403 Cloudflare 盾 |
| 10202 | Nyaa.si | HTML | 可用 | 543ms | 解析命中 30 条 (词:frieren) [镜像:https://nyaa.wiki] |
| 10203 | Tokyo Toshokan | HTML | 剔除 | 12029ms | 网络异常: The read operation timed out |
| 10204 | dmhy | HTML | 可用 | 149ms | 解析命中 2 条 |
| 10205 | EZTV | HTML | 剔除 | 95ms | HTTP 403 Cloudflare 盾 |
| 10206 | LimeTorrents | HTML | 剔除 | 61ms | HTTP 403 Cloudflare 盾 |
| 10207 | The Pirate Bay | JSON_API | 剔除 | 26ms | HTTP 403 Cloudflare 盾 |
| 10208 | 1337x | HTML | 剔除 | 70ms | HTTP 403 Cloudflare 盾 |
| 10209 | ACG.RIP | HTML | 剔除 | 560ms | HTML 解析无结果 (group=0) |
| 10210 | 0Magnet | HTML | 可用 | 527ms | 解析命中 29 条 |
| 10211 | Magnet Cat | HTML | 剔除 | 82ms | HTTP 403 |
