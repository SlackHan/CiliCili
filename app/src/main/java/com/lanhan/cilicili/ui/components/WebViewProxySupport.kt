package com.lanhan.cilicili.ui.components

import androidx.webkit.ProxyConfig as WebkitProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyMode
import java.util.concurrent.Executor

/**
 * Applies the app proxy to WebView when [ProxyController] is supported, and clears it on dismiss.
 */
internal object WebViewProxySupport {
    fun apply(proxyConfig: ProxyConfig, executor: Executor = Executor { it.run() }): Boolean {
        if (!proxyConfig.isActive) {
            clear(executor)
            return false
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            return false
        }
        val scheme = when (proxyConfig.mode) {
            ProxyMode.HTTP -> "http"
            ProxyMode.SOCKS5 -> "socks"
            ProxyMode.DIRECT -> return false
        }
        val host = proxyConfig.host.trim()
        val rule = "$scheme://$host:${proxyConfig.port}"
        val builder = WebkitProxyConfig.Builder()
            .addProxyRule(rule)
            .addBypassRule("localhost")
            .addBypassRule("127.0.0.1")
        return runCatching {
            ProxyController.getInstance().setProxyOverride(builder.build(), executor) {}
            true
        }.getOrDefault(false)
    }

    fun clear(executor: Executor = Executor { it.run() }) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
        runCatching {
            ProxyController.getInstance().clearProxyOverride(executor) {}
        }
    }
}
