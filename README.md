# CiliCili

一个面向 Android 的多源磁力与 BT 搜索小工具，基于 Kotlin 和 Jetpack Compose 编写。

主要用来把分散的公开索引源和自建 Prowlarr / Torznab 接口聚在一起查，顺手把过滤、过盾、收藏和节点测活做得够用、顺手一点。

[![Release](https://img.shields.io/github/v/release/SlackHan/CiliCili?label=Release)](https://github.com/SlackHan/CiliCili/releases)
[![Android](https://img.shields.io/badge/Android-8.0%2B-34C759?logo=android&logoColor=white)](https://github.com/SlackHan/CiliCili/releases)
[![License](https://img.shields.io/github/license/SlackHan/CiliCili)](LICENSE)

[下载最新 APK](https://github.com/SlackHan/CiliCili/releases) · [每日测活报告](rules/sync_report.md) · [设计规范](.agents/design-system.md)

## 截图

<p align="center">
  <img src="assets/screenshots/home.webp" width="196" alt="检索首页" />
  <img src="assets/screenshots/results.webp" width="196" alt="并发搜索结果" />
  <img src="assets/screenshots/sites-menu-dark.webp" width="196" alt="深色节点与液态玻璃菜单" />
  <img src="assets/screenshots/settings.webp" width="196" alt="设置页" />
</p>

## 功能

- **并发聚合搜索**：多站点同时检索、边搜边出，按 InfoHash 自动去重合并，并展示来源站点、体积与做种数。
- **多协议规则**：支持 HTML（XPath / `css:` 选择器）、JSON API、RSS/Atom，以及自建 Prowlarr / Torznab 接口。
- **过滤与排序**：内置客户端相关性过滤（减少站端返回的无关热门噪声），支持 InfoHash / 磁力链直搜、五维排序（综合 / 命中 / 体积 / 时间 / 做种，后三者支持升降序）、自由「包含 / 排除」词条（长按可常驻 / 翻转极性 / 删除）、标题规格芯片（分辨率 / 片源 / 中字）、最小–最大体积区间（独立 KB/MB/GB）与日期范围筛选；默认带 1.8s 首屏锁序揭幕缓冲窗口（可调为即时流式），新结果收在悬浮 `+N 条新结果` 胶囊后避免阅读跳动。
- **过盾与隐私**：支持在应用内完成 Cloudflare 验证并按域名复用凭证（验证页 WebView 会跟随应用内代理）；内置可选 DoH（支持失败回退与 IPv6 开关）、应用内代理（HTTP / SOCKS5，含认证与自定义绕过，局域网与 Tailscale 自动直连）、自定义 UA / Accept-Language 与瞬时故障重试；提供无痕模式、可选安全模式（过滤成人分类与标题特征）、防截屏（`FLAG_SECURE` / 仅无痕防截屏）、历史保留上限、WebView 缓存清理、本地稍后下载收藏夹（批量解析、磁力/JSON 导出与 JSON 导入合并）及设置备份恢复（默认不含代理密码）。
- **节点测活与更新**：支持节点简单 / 专业双模式与智能探针（支持站点专属探针页/词与搜索时被动健康追踪）、规则去重与两步详情探测、连续失败自动停用（不影响自建源）、订阅同步保留本地启停/编辑/删除并汇报新增/更新/停用、公开/自定义 Tracker 与远程公共 Tracker 刷新、`&dn` 开关、多通道检查 Releases 更新（可选 Pre-release 测试版通道），以及内存脱敏诊断日志与环境报告。
- **界面与动效**：参考 FlClash（`prism_ui`）的设计思路实现，支持多种配色风格、OLED 纯黑、弹性按压手势、顶栏一体玻璃胶囊、可搜索的渐进式披露设置页（含分级重置与 `默认 X · 还原` 芯片），以及液态玻璃开关（Android 13+ 含双段雾化与实时折射，低版本自动降级）。

## 下载与订阅源

前往 [GitHub Releases](https://github.com/SlackHan/CiliCili/releases) 下载 `CiliCili-v<版本号>.apk`（附带 `SHA256SUMS.txt`，要求 Android 8.0 / API 26 及以上）。

仓库通过 GitHub Actions 每日运行 `scripts/sync_rules.py` 探测并测活公开规则。可在应用 **「设置 → 规则与订阅」** 中一键填入以下任一官方源（也可在 **「节点 → ⋯ → 远程订阅更新」** 中设置，默认开启节点专业模式）：

- **jsDelivr CDN（国内通常更快）**：
  ```text
  https://fastly.jsdelivr.net/gh/SlackHan/CiliCili@main/rules/sites_live.json
  ```
- **GitHub Raw**：
  ```text
  https://raw.githubusercontent.com/SlackHan/CiliCili/main/rules/sites_live.json
  ```

最近一次测活结果见 [rules/sync_report.md](rules/sync_report.md)。

## 一些说明

- 公开站点的域名、网络可达性和风控策略会不定期变化，内置与订阅规则不保证在所有网络环境下都可用；追求稳定建议配合自建 Prowlarr / Torznab。
- 本项目仅做公开索引信息的检索聚合与本地解析，不存储、不托管也不分发任何资源文件，请遵守所在地区的法律法规。
- 个人业余维护的小项目，如果遇到规则失效或体验问题，欢迎提 Issue 或 PR。

<details>
<summary>本地构建与规则脚本</summary>

### Android 构建（JDK 17 / Android SDK 35）

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`。项目分层与设计约定见 [AGENTS.md](AGENTS.md) 与 [.agents/design-system.md](.agents/design-system.md)。

### 规则同步脚本（Python 3.10+）

```powershell
python -m unittest discover -s scripts -p "test_*.py"
python scripts/sync_rules.py
```

脚本入口为 `scripts/sync_rules.py`，主要模块位于 `scripts/rule_sync/`，依赖见 `scripts/requirements.txt`。上述 `unittest` 会一并运行规则同步、跨平台 CSS 选择器兼容性（`test_selector_compat.py`）与 CI Gradle 重试封装（`test_gradle_retry.py`）测试。

</details>

## 致谢

- 界面语言、液态玻璃与浮层动效思路大量参考了 [FlClash](https://github.com/chen08209/FlClash) 及其 UI 库 [prism_ui](https://github.com/chen08209/prism_ui)（GPL-3.0）。
- 上游公开索引规则转换参考了 [Prowlarr](https://github.com/Prowlarr/Prowlarr) Indexers。

## 开源协议

本项目基于 [GNU General Public License v3.0 (GPL-3.0)](LICENSE) 开源。
