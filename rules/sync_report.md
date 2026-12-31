# CiliCili 规则同步与测活报告

- 更新时间 (UTC): `2026-12-31 00:49:08`
- 候选总数: `25`
- 通过真解析测活 / 去重后保留输出: `17` / `13`（去重 `4`）
- 剔除分布: Cloudflare 盾 `5` · 假200/解析无结果 `1` · HTTP 错误 `1` · 网络异常 `1`

## 同步日志

- 已转换 Prowlarr 公开规则 [uindex@v11] -> #10201 Uindex
- 已转换 Prowlarr 公开规则 [nyaasi@v11] -> #10202 Nyaa.si
- 已转换 Prowlarr 公开规则 [tokyotosho@v11] -> #10203 Tokyo Toshokan
- 已转换 Prowlarr 公开规则 [dmhy@v11] -> #10204 dmhy
- 拉取 Prowlarr 规则失败 [eztv]: HTTP 404
- 已转换 Prowlarr 公开规则 [limetorrents@v11] -> #10205 LimeTorrents
- 已转换 Prowlarr 公开规则 [thepiratebay@v11] -> #10206 The Pirate Bay
- 已转换 Prowlarr 公开规则 [1337x@v11] -> #10207 1337x
- 已转换 Prowlarr 公开规则 [acgrip@v11] -> #10208 ACG.RIP
- 已转换 Prowlarr 公开规则 [0magnet@v11] -> #10209 0Magnet
- 已转换 Prowlarr 公开规则 [magnetcat@v11] -> #10210 Magnet Cat
- 镜像自动切换 [Nyaa.si]: https://nyaa.si -> https://nyaa.wiki
- 镜像自动切换 [Tokyo Toshokan]: https://www.tokyotosho.info -> https://www.tokyotosho.se
- 已去重冗余源 [Nyaa.si #10202] -> 保留 [Nyaa 动漫 RSS #10102]
- 已去重冗余源 [Tokyo Toshokan #10203] -> 保留 [TokyoTosho RSS #10110]
- 已去重冗余源 [dmhy #10204] -> 保留 [动漫花园 RSS #10103]
- 已去重冗余源 [0Magnet #10209] -> 保留 [ØMagnet #10007]

## 节点状态明细

| ID | 名称 | 类型 | 状态 | 耗时 | 说明 |
| --- | --- | --- | --- | --- | --- |
| 10002 | 磁力引擎搜索 | HTML | 可用 | 529ms | 解析命中 10 条 · 详情页磁力可用 |
| 10007 | ØMagnet | HTML | 可用 | 827ms | 解析命中 29 条 · 详情页磁力可用 |
| 10027 | 磁力多 | HTML | 可用 | 609ms | 解析命中 12 条 |
| 10032 | 天天磁力 | HTML | 可用 | 370ms | 解析命中 15 条 |
| 10041 | 磁力片 | HTML | 可用 | 116ms | 解析命中 12 条 |
| 10101 | 海盗湾 API | JSON_API | 剔除 | 60ms | HTTP 403 Cloudflare 盾 |
| 10102 | Nyaa 动漫 RSS | RSS | 可用 | 1070ms | 解析命中 75 条 (词:frieren) |
| 10103 | 动漫花园 RSS | RSS | 可用 | 799ms | 解析命中 500 条 (词:frieren) |
| 10105 | Torrents-CSV API | JSON_API | 可用 | 487ms | 解析命中 25 条 |
| 10106 | SolidTorrents API | JSON_API | 剔除 | 12098ms | 网络异常: The read operation timed out |
| 10107 | BT4G 磁力 RSS | RSS | 可用 | 289ms | 解析命中 15 条 |
| 10108 | YTS 影视 API | JSON_API | 可用 | 571ms | 解析命中 1 条 (探针页) |
| 10109 | 蜜柑计划 RSS | RSS | 可用 | 796ms | 解析命中 100 条 (词:frieren) |
| 10110 | TokyoTosho RSS | RSS | 可用 | 1829ms | 解析命中 149 条 (词:frieren) |
| 10111 | Knaben 多站聚合 | HTML | 可用 | 758ms | 解析命中 30 条 |
| 10201 | Uindex | HTML | 剔除 | 40ms | HTTP 403 Cloudflare 盾 |
| 10202 | Nyaa.si | HTML | 去重跳过 | 1437ms | 解析命中 30 条 (词:frieren) [镜像:https://nyaa.wiki]（与优先源 [Nyaa 动漫 RSS #10102] 重复） |
| 10203 | Tokyo Toshokan | HTML | 去重跳过 | 837ms | 解析命中 15 条 (词:frieren) [镜像:https://www.tokyotosho.se]（与优先源 [TokyoTosho RSS #10110] 重复） |
| 10204 | dmhy | HTML | 去重跳过 | 130ms | 解析命中 30 条 (词:frieren)（与优先源 [动漫花园 RSS #10103] 重复） |
| 10205 | LimeTorrents | HTML | 剔除 | 55ms | HTTP 403 Cloudflare 盾 |
| 10206 | The Pirate Bay | JSON_API | 剔除 | 21ms | HTTP 403 Cloudflare 盾 |
| 10207 | 1337x | HTML | 剔除 | 77ms | HTTP 403 Cloudflare 盾 |
| 10208 | ACG.RIP | HTML | 剔除 | 989ms | HTML 命中 30 组但未解析到有效条目 |
| 10209 | 0Magnet | HTML | 去重跳过 | 1046ms | 解析命中 29 条 · 详情页磁力可用（与优先源 [ØMagnet #10007] 重复） |
| 10210 | Magnet Cat | HTML | 剔除 | 32ms | HTTP 403 |
