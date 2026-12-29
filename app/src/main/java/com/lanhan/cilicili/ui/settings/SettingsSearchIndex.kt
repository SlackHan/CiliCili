package com.lanhan.cilicili.ui.settings

/**
 * Lightweight searchable directory of all basic & advanced settings for instant jump-to access.
 */
data class SettingsSearchEntry(
    val id: String,
    val title: String,
    val pathLabel: String,
    val route: String,
    val keywords: String,
    val isAdvanced: Boolean = false,
    val expandSectionKey: String? = null,
)

object SettingsSearchIndex {
    const val KEY_APPEARANCE_ADVANCED = "appearance_advanced"
    const val KEY_SUB_ADVANCED = "sub_advanced"
    const val KEY_PRIVACY_ADVANCED = "privacy_advanced"
    const val KEY_DIAG_ADVANCED = "diag_advanced"

    val ALL: List<SettingsSearchEntry> = listOf(
        // Appearance
        SettingsSearchEntry("theme", "主题模式 / 配色风格", "外观", SettingsRoutes.APPEARANCE, "浅色 深色 跟随系统 鲜明 微染 柔和 单色 theme"),
        SettingsSearchEntry("seed", "主题主色", "外观", SettingsRoutes.APPEARANCE, "颜色 色值 hex 主色 蔚蓝 朱砂橙 color"),
        SettingsSearchEntry("glass", "液态玻璃", "外观", SettingsRoutes.APPEARANCE, "模糊 折射 毛玻璃 性能 liquid glass"),
        SettingsSearchEntry("oled", "纯黑模式", "外观", SettingsRoutes.APPEARANCE, "oled 暗黑 纯黑 pure black"),
        SettingsSearchEntry("dyn_color", "壁纸取色", "外观", SettingsRoutes.APPEARANCE, "动态取色 material you wallpaper"),
        SettingsSearchEntry("font_scale", "字体缩放", "外观 › 进阶排版", SettingsRoutes.APPEARANCE, "字号 大小 放大 缩小 font scale", true, KEY_APPEARANCE_ADVANCED),
        SettingsSearchEntry("haptic", "触感反馈", "外观 › 进阶排版", SettingsRoutes.APPEARANCE, "震动 振动 反馈 haptic", true, KEY_APPEARANCE_ADVANCED),
        SettingsSearchEntry("title_lines", "结果标题行数", "外观 › 进阶排版", SettingsRoutes.APPEARANCE, "行数 折叠 截断 完整 标题 lines", true, KEY_APPEARANCE_ADVANCED),
        SettingsSearchEntry("show_date", "始终显示发布日期", "外观 › 进阶排版", SettingsRoutes.APPEARANCE, "时间 日期 列表 date", true, KEY_APPEARANCE_ADVANCED),
        SettingsSearchEntry("show_hash", "列表显示短 InfoHash", "外观 › 进阶排版", SettingsRoutes.APPEARANCE, "哈希 hash infohash 磁力", true, KEY_APPEARANCE_ADVANCED),
        // Network & DNS
        SettingsSearchEntry("doh", "加密 DNS (DoH)", "网络与 DNS", SettingsRoutes.DNS, "dns doh 阿里 cloudflare quad9 自定义 域名 解析"),
        SettingsSearchEntry("proxy", "应用内代理", "网络与 DNS", SettingsRoutes.DNS, "proxy http socks5 直连 clash 端口"),
        SettingsSearchEntry("conn_test", "连通性自检", "网络与 DNS", SettingsRoutes.DNS, "测速 延迟 测试 代理 gstatic"),
        SettingsSearchEntry("doh_adv", "DoH 回退与 IPv6", "网络与 DNS › 进阶", SettingsRoutes.DNS_ADVANCED, "防污染 泄漏 aaaa ipv6 回退 fallback", true),
        SettingsSearchEntry("proxy_auth", "代理认证与绕过域名", "网络与 DNS › 进阶", SettingsRoutes.DNS_ADVANCED, "账号 密码 tailscale 局域网 直连 绕过 bypass", true),
        SettingsSearchEntry("ua", "User-Agent / Accept-Language", "网络与 DNS › 进阶", SettingsRoutes.DNS_ADVANCED, "ua useragent chrome firefox android 语言 请求头", true),
        SettingsSearchEntry("max_body", "单响应体上限 / 自动重试", "网络与 DNS › 进阶", SettingsRoutes.DNS_ADVANCED, "大小 mb 限制 重试 retry 502 503 504", true),
        // Engine
        SettingsSearchEntry("default_sort", "默认排序", "检索与行为", SettingsRoutes.ENGINE, "综合 命中 体积 时间 做种 升序 降序 sort"),
        SettingsSearchEntry("click_action", "默认点击行为", "检索与行为", SettingsRoutes.ENGINE, "询问 复制 下载 点击 动作 action"),
        SettingsSearchEntry("downloader", "目标下载器", "检索与行为", SettingsRoutes.ENGINE, "包名 libretorrent flud 115 pikpak 迅雷 唤起"),
        SettingsSearchEntry("saved_terms", "常用筛选词库", "检索与行为", SettingsRoutes.ENGINE, "包含 排除 常驻 筛选 词条 filter"),
        SettingsSearchEntry("public_trackers", "自动附加公共 Tracker", "检索与行为", SettingsRoutes.ENGINE, "tracker pt 私有站 磁力 加速"),
        SettingsSearchEntry("refresh_trackers", "刷新公共 Tracker 列表", "检索与行为", SettingsRoutes.ENGINE, "tracker 远程 刷新 更新 列表"),
        SettingsSearchEntry("concurrency", "并发站点数", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "并发 线程 速度 站点 concurrency", true),
        SettingsSearchEntry("timeout", "普通请求 / 自建 API 超时", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "超时 秒 prowlarr torznab timeout", true),
        SettingsSearchEntry("detail_cache", "详情磁力缓存上限", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "缓存 详情 内存 lru cache", true),
        SettingsSearchEntry("reveal_window", "首屏揭幕缓冲窗口", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "即时流式 缓冲 锁序 窗口 动画 reveal", true),
        SettingsSearchEntry("strict_rel", "严格相关性过滤", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "相关性 过滤 非匹配 noise filter", true),
        SettingsSearchEntry("custom_trackers", "自定义 Tracker / 包含显示名称 (&dn)", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "tracker dn 磁力 格式 自定义", true),
        SettingsSearchEntry("probe_kw", "默认测活关键词 / 被动健康追踪", "检索与行为 › 进阶", SettingsRoutes.ENGINE_ADVANCED, "测活 探针 ubuntu 健康 容错 probe", true),
        // Subscription
        SettingsSearchEntry("sub_url", "订阅源与立即同步", "规则与订阅", SettingsRoutes.SUBSCRIPTION, "订阅 github raw cdn 镜像 同步 更新"),
        SettingsSearchEntry("sub_auto", "自动同步与同步间隔", "规则与订阅", SettingsRoutes.SUBSCRIPTION, "自动 定时 间隔 6h 12h 24h 3天 7天"),
        SettingsSearchEntry("sub_import", "导入 / 导出 / 重置规则", "规则与订阅 › 进阶", SettingsRoutes.SUBSCRIPTION_ADVANCED_ANCHOR, "json 导入 导出 完整 公开 出厂 重置 停用", true, KEY_SUB_ADVANCED),
        // Privacy
        SettingsSearchEntry("incognito", "无痕模式", "数据与隐私", SettingsRoutes.PRIVACY, "隐身 无痕 隐私 incognito"),
        SettingsSearchEntry("history", "搜索历史与保留上限", "数据与隐私", SettingsRoutes.PRIVACY, "历史 记录 上限 清空 history"),
        SettingsSearchEntry("bookmarks", "收藏夹导出、导入与清空", "数据与隐私", SettingsRoutes.PRIVACY, "收藏 导出 导入 磁力 json 清空 bookmark"),
        SettingsSearchEntry("safe_mode", "安全模式 / NSFW 过滤", "数据与隐私", SettingsRoutes.PRIVACY, "安全 成人 nsfw safe 过滤"),
        SettingsSearchEntry("cf_cache", "过盾 Cookie 缓存", "数据与隐私", SettingsRoutes.PRIVACY, "cf cloudflare cookie 过盾 缓存 逐站"),
        SettingsSearchEntry("backup", "配置备份、恢复与重置全部设置", "数据与隐私", SettingsRoutes.PRIVACY, "备份 恢复 导入 导出 默认 重置 全部 backup reset"),
        SettingsSearchEntry("flag_secure", "防截屏 / 仅无痕防截屏", "数据与隐私 › 进阶", SettingsRoutes.PRIVACY, "截屏 最近任务 模糊 flag_secure", true, KEY_PRIVACY_ADVANCED),
        SettingsSearchEntry("webview_clear", "清除 WebView 缓存", "数据与隐私 › 进阶", SettingsRoutes.PRIVACY, "webview cookie 网页 存储 清理", true, KEY_PRIVACY_ADVANCED),
        // Diagnostics
        SettingsSearchEntry("update", "检查更新 / Releases 发布页", "高级与诊断", SettingsRoutes.DIAGNOSTICS, "版本 更新 apk github release"),
        SettingsSearchEntry("env_report", "运行环境与复制诊断报告", "高级与诊断", SettingsRoutes.DIAGNOSTICS, "报告 环境 api 玻璃层级 节点 统计"),
        SettingsSearchEntry("prerelease", "接收测试版更新 (Pre-release)", "高级与诊断 › 进阶", SettingsRoutes.DIAGNOSTICS, "测试版 预发布 beta rc atom prerelease", true, KEY_DIAG_ADVANCED),
        SettingsSearchEntry("diag_logs", "诊断日志", "高级与诊断 › 进阶", SettingsRoutes.DIAGNOSTICS, "日志 log 调试 报错 脱敏", true, KEY_DIAG_ADVANCED),
    )

    fun search(query: String): List<SettingsSearchEntry> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        return ALL.filter { entry ->
            val haystack = "${entry.title} ${entry.pathLabel} ${entry.keywords}".lowercase()
            tokens.all { haystack.contains(it) }
        }
    }
}

private val SettingsRoutes.SUBSCRIPTION_ADVANCED_ANCHOR: String
    get() = SettingsRoutes.SUBSCRIPTION
