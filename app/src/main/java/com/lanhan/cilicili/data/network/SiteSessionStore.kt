package com.lanhan.cilicili.data.network

import android.content.Context
import com.lanhan.cilicili.domain.port.SessionStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.concurrent.ConcurrentHashMap

typealias HostSessionCredential = com.lanhan.cilicili.domain.port.HostSessionCredential

/**
 * SharedPreferences-backed [SessionStore] holding per-host Cloudflare clearance cookies
 * paired with the exact WebView User-Agent that solved the challenge.
 */
class SiteSessionStore(context: Context? = null) : SessionStore {

    private val json = Json { ignoreUnknownKeys = true }
    private val prefs = context?.getSharedPreferences("cf_sessions", Context.MODE_PRIVATE)
    private val cache = ConcurrentHashMap<String, HostSessionCredential>()
    private val _hostsFlow = MutableStateFlow<Set<String>>(emptySet())
    override val verifiedHostsFlow: StateFlow<Set<String>> = _hostsFlow.asStateFlow()

    init {
        prefs?.all?.forEach { (key, value) ->
            val raw = value as? String ?: return@forEach
            runCatching { json.decodeFromString<HostSessionCredential>(raw) }
                .getOrNull()
                ?.let { cache[key.lowercase()] = it }
        }
        _hostsFlow.value = cache.keys.toSet()
    }

    override fun get(host: String): HostSessionCredential? {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty()) return null
        return cache[normalized]
    }

    override fun save(host: String, cookieHeader: String, userAgent: String) {
        val normalized = normalizeHost(host)
        if (normalized.isEmpty() || cookieHeader.isBlank()) return
        val credential = HostSessionCredential(
            host = normalized,
            cookieHeader = cookieHeader.trim(),
            userAgent = userAgent.trim(),
            updatedAt = System.currentTimeMillis(),
        )
        cache[normalized] = credential
        prefs?.edit()?.putString(normalized, json.encodeToString(credential))?.apply()
        _hostsFlow.value = cache.keys.toSet()
    }

    override fun clear(host: String) {
        val normalized = normalizeHost(host)
        cache.remove(normalized)
        prefs?.edit()?.remove(normalized)?.apply()
        _hostsFlow.value = cache.keys.toSet()
    }

    override fun clearAll() {
        cache.clear()
        prefs?.edit()?.clear()?.apply()
        _hostsFlow.value = emptySet()
    }

    private fun normalizeHost(host: String): String = host.trim().lowercase()
}
