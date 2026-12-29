package com.lanhan.cilicili.ui.components

import android.os.Handler
import android.os.Looper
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
    fun apply(
        proxyConfig: ProxyConfig,
        executor: Executor = Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        },
        onApplied: (Boolean) -> Unit = {},
    ) {
        if (!proxyConfig.isActive) {
            clear(executor) { onApplied(false) }
            return
        }
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            onApplied(false)
            return
        }
        val rule = proxyRule(proxyConfig) ?: run {
            onApplied(false)
            return
        }
        val builder = WebkitProxyConfig.Builder()
            .addProxyRule(rule)
            .addBypassRule("localhost")
            .addBypassRule("127.0.0.1")
        val started = runCatching {
            ProxyController.getInstance().setProxyOverride(builder.build(), executor) {
                onApplied(true)
            }
            true
        }.getOrDefault(false)
        if (!started) onApplied(false)
    }

    fun clear(
        executor: Executor = Executor { command ->
            Handler(Looper.getMainLooper()).post(command)
        },
        onCleared: () -> Unit = {},
    ) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) {
            onCleared()
            return
        }
        val started = runCatching {
            ProxyController.getInstance().clearProxyOverride(executor) { onCleared() }
            true
        }.getOrDefault(false)
        if (!started) onCleared()
    }

    internal fun proxyRule(proxyConfig: ProxyConfig): String? {
        if (!proxyConfig.isActive) return null
        val scheme = when (proxyConfig.mode) {
            ProxyMode.HTTP -> "http"
            ProxyMode.SOCKS5 -> "socks5"
            ProxyMode.DIRECT -> return null
        }
        val host = bracketIpv6Host(proxyConfig.host.trim())
        return "$scheme://$host:${proxyConfig.port}"
    }

    internal fun bracketIpv6Host(host: String): String {
        if (host.isEmpty() || host.startsWith("[")) return host
        return if (host.contains(':')) "[$host]" else host
    }
}
