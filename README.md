# CiliCili

**CiliCili** 是一款面向 Android 平台的多源磁力与 BT 聚合搜索工具，采用 **Kotlin + Jetpack Compose** 构建，采用借鉴自 FlClash（`prism_ui`）的 **Prism 极简无边框视觉设计语言**与分级液态玻璃效果，提供高速流式并发检索、客户端相关性过滤、多协议索引源兼容、内置 Cloudflare 过盾凭证复用与每日自动化规则测活订阅。

- **GitHub 仓库**：[https://github.com/SlackHan/CiliCili](https://github.com/SlackHan/CiliCili)
- **最新 APK 下载（Releases）**：[https://github.com/SlackHan/CiliCili/releases](https://github.com/SlackHan/CiliCili/releases)

---

## 视觉与交互设计理念

CiliCili 全面采用 **FlClash / Prism 设计语言**（详见 [.agents/design-system.md](.agents/design-system.md)），用明度台阶构建结构、把色彩留给状态，追求现代、克制、高信息密度的移动端体验：

- **四级自动递进无边框表面**：`Page → Card → Block → Inset` 通过 `SurfaceScope` 自动抬升（深色底部弹窗自动高一阶），彻底去除结构性 `1.dp` 边框。
- **OKLCH 感知均匀配色体系**：
  - 支持 **4 档配色风格**（鲜明 / 微染 / 柔和 / 单色）+ **8 色精选主色与自定义 `#RRGGBB`** + **OLED 纯黑深色模式** + Android 12+ 壁纸取色。
  - 状态色（成功绿 / 警告橙 / 错误红）独立于主题种子色；无痕模式保留专属石板靛蓝 `stealth*` 语义令牌。
- **分级液态玻璃（Liquid Glass）与同窗口浮层**：
  - 底部悬浮胶囊 Dock（居中紧凑 `274×62.dp`，支持点击与拖拽果冻透镜）与同窗口 `PrismOverlayHost`（覆盖层启用时按需采样 `NavHost + Dock`）共享双层实时背景采样。
  - Android 13-15 启用 `RenderEffect` 双段雾化 + AGSL `RuntimeShader` 边缘折射、色散与深色对比度柔化；Android 12 启用 `RenderEffect` 背景雾化；Android 8-11 自动优雅降级为高通透磨砂层。
- **连续曲率、物理动效与极简图标**：
  - 全局采用 `SquircleShape` 超椭圆圆角与 `ContinuousSpring` 闭式阻尼弹簧引擎（保留指针拖拽连续速度）；下拉菜单支持双向锚点液滴弹出/回缩，弹窗采用 `34.dp` 毛玻璃卡片与淡出收起，底部抽屉采用 `8.dp` 内缩 `38.dp` 圆角悬浮设计。
  - 全局重绘 `CiliIcons` 轻量矢量图标（`24×24` 视觉网格），设置页采用纯粹二段式反色图标（卡片背景 + `onSurface` 图标，零多余底板），无痕模式切换保持零纵向布局跳变。
- **高效信息密度与二级设置**：
  - 搜索结果页采用高密度连续分组列表（顶部仅固定搜索框，筛选栏随滚动收起，二次筛选默认折叠）；设置页收敛为极简首页 + `外观` / `DNS` / `检索` 三个二级子页面（进入子页自动隐藏底部 Dock）。

---

## 核心特性

1. **多源并发流式聚合**
   - 基于 Kotlin Coroutines 与 `Flow` 实现多站点并发检索、边搜边出。
   - 按 `InfoHash` 自动归一化去重与多源合并，实时展示各站点响应耗时与命中计数。
2. **多协议索引源支持**
   - **`HTML`**：支持 XPath 与 `css:` 选择器提取列表与详情页延迟解析磁力链接。
   - **`JSON_API`**：直接解析 JSON 接口字段并自动拼接磁力 URI。
   - **`RSS` / Atom**：原生兼容 Nyaa、动漫花园等标准 RSS/Atom 订阅搜索源。
   - **`TORZNAB`（Prowlarr / Jackett）**：支持对接自建 Prowlarr 或 Jackett 的 Torznab 接口（配置 `ApiKey`），也可通过内置脚本直接转换 Prowlarr 公开 Cardigann YAML 规则。
3. **内置 Cloudflare 过盾凭证复用**
   - 遇到 Cloudflare 5 秒盾 / Turnstile 拦截时，支持应用内一键唤起过盾认证，自动提取并按域名持久化复用 `cf_clearance` Cookie 与匹配的 `User-Agent`。
4. **DoH（DNS-over-HTTPS）与无痕模式**
   - 内置 `系统默认` / `阿里 AliDNS` / `Cloudflare` / `Quad9` DoH 安全域名解析，降低 DNS 污染导致的站点不可达问题。
   - 支持一键切换无痕搜索模式，不留存本地搜索历史。
5. **相关性过滤、升降序排序与二次筛选**
   - 内置客户端相关性评分与零命中拦截，自动过滤站端在中文等关键词下静默返回的无关热门榜噪声；支持精确 `InfoHash` / 磁力链直搜与英文分隔符无关匹配。
   - 精简 4 维排序菜单（`综合` / `做种` / `体积` / `时间`），再次点击已选中的方向维度可原地翻转升/降序（`↓` ↔ `↑`），未知项始终沉底。
   - 支持折叠式二次关键词与 `-排除词` / `!排除词` 筛选、点击站点胶囊「仅看该站」以及最小体积门槛（`> 20M` 至 `> 1G`）。
6. **本地稍后下载收藏夹**
   - 搜索结果卡片与详情弹窗均支持一键加入本地 Room 收藏夹（稍后下载清单）。
   - 支持单条复制/打开、一键批量复制全部收藏磁力链接（换行分隔）与一键清空；无痕模式下添加收藏会贴心提示用完可一键清理。
7. **规则健康度管理与自动停用**
   - 内置站点并发测活与 5 档状态筛选（`全部` / `启用` / `可用` / `过盾` / `失效`）。
   - 连续 3 次检索失败的内置公开源将自动停用并提示，避免失效节点拖慢整体搜索速度（用户自建 `PROWLARR` / `TORZNAB` 源不受自动停用影响）。
8. **应用内检查更新**
   - 设置页支持直连 GitHub Releases 接口检查新版本，自动进行 `MAJOR.MINOR.PATCH` 语义化版本比对、展示版本更新日志并一键跳转下载最新 APK。

---

## 官方每日自动测活订阅源

仓库通过 GitHub Actions 每日定时运行 `scripts/sync_rules.py`，自动完成域名发布页探测、Prowlarr 上游公开规则同步与全量节点实测探活，仅将可用规则发布至 `rules/sites_live.json`。

可在应用 **「节点 -> ⋮ -> 远程订阅更新」** 中点击快捷芯片一键填入以下任一官方订阅地址：

- **GitHub Raw 官方源**：
  ```text
  https://raw.githubusercontent.com/SlackHan/CiliCili/main/rules/sites_live.json
  ```
- **jsDelivr CDN 镜像源（国内推荐）**：
  ```text
  https://fastly.jsdelivr.net/gh/SlackHan/CiliCili@main/rules/sites_live.json
  ```

最新一次自动测活明细可查看仓库内的 [rules/sync_report.md](rules/sync_report.md)。

---

## 下载与安装

前往 [GitHub Releases](https://github.com/SlackHan/CiliCili/releases) 页面下载最新版本的 `app-release.apk` 安装包（Android 8.0 / API 26 及以上设备均可安装）。

---

## 工程架构与目录说明

```text
CiliCili/
├── .agents/
│   └── design-system.md                  # Prism / FlClash 视觉与交互设计规范
├── app/
│   ├── src/main/
│   │   ├── assets/
│   │   │   └── sites_default.json        # 内置默认站点规则库
│   │   ├── java/com/lanhan/cilicili/
│   │   │   ├── data/                     # Room 数据库（站点、历史、收藏夹）、DataStore 与网络抓取层
│   │   │   ├── domain/                   # 多协议解析引擎（HTML/JSON/RSS/Torznab）、搜索聚合器与版本检查器
│   │   │   └── ui/
│   │   │       ├── prism/                # 设计系统（色域引擎、超椭圆、四级表面、液态玻璃、闭式弹簧、同窗口浮层与基础组件）
│   │   │       └── ...                   # Compose 界面（搜索、收藏夹、站点管理、过盾页、二级设置）
│   │   └── res/                          # 图标、主题与字符串资源
│   └── src/test/                         # Kotlin 单元测试（解析器、相关性过滤、色彩引擎、阻尼弹簧、设计红线 lint 等）
├── rules/
│   ├── sites_live.json                   # 每日自动测活产出的在线可用订阅源
│   └── sync_report.md                    # 每日站点同步与测活状态报告
└── scripts/
    ├── sync_rules.py                     # 域名发现、Prowlarr 公开规则转换与并发测活脚本
    ├── domain_sources.json               # 多镜像站点域名发布页正则提取配置
    └── test_sync_rules.py                # 规则同步脚本 Python 单元测试
```

---

## 本地构建与规则同步

### 1. Android 单元测试与 APK 构建

请确保本地已配置 JDK 17 与 Android SDK（Android API 35）：

```powershell
# 运行全部 Kotlin 单元测试并构建 Debug APK
.\gradlew.bat testDebugUnitTest assembleDebug
```

构建产物位于 `app/build/outputs/apk/debug/app-debug.apk`。

### 2. 站点规则同步与 Python 单元测试

需要 Python 3.10 及以上环境（可选安装 `PyYAML`，脚本亦内置轻量级 Cardigann YAML 解析回退支持）：

```powershell
# 运行规则同步脚本单元测试
python -m unittest discover -s scripts -p "test_*.py"

# 执行域名探测、Prowlarr 公开规则转换与在线测活，更新 rules/sites_live.json 与 rules/sync_report.md
python scripts/sync_rules.py
```
