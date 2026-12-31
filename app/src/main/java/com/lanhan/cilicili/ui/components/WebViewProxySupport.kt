package com.lanhan.cilicili.ui.components

import android.os.Handler
import android.os.Looper
import androidx.webkit.ProxyConfig as WebkitProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import com.lanhan.cilicili.domain.model.ProxyConfig
import com.lanhan.cilicili.domain.model.ProxyUri
import com.lanhan.cilicili.domain.model.toProxyUri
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
        bypassPrivateNetworks: Boolean = true,
        proxyBypassList: String = "",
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
        val builder = WebkitProxyConfig.Builder().addProxyRule(rule)
        ProxyUri.webViewBypassRules(bypassPrivateNetworks, proxyBypassList).forEach { builder.addBypassRule(it) }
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

    internal fun proxyRule(proxyConfig: ProxyConfig): String? = proxyConfig.toProxyUri()

    internal fun bracketIpv6Host(host: String): String = ProxyUri.bracketIpv6Host(host)
}
