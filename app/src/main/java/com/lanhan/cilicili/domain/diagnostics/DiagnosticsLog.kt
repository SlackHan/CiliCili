package com.lanhan.cilicili.domain.diagnostics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticLevel(val label: String) {
    INFO("INFO"),
    WARN("WARN"),
    ERROR("ERR"),
}

data class DiagnosticLogEntry(
    val timestampMs: Long,
    val level: DiagnosticLevel,
    val category: String,
    val message: String,
)

/**
 * Thread-safe in-memory ring buffer capturing sanitized network, sync, and update events
 * for power-user inspection with zero disk I/O or extra permissions.
 */
class DiagnosticsLog(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
) {
    private val lock = Any()
    private val entries = ArrayDeque<DiagnosticLogEntry>()
    private val _entriesFlow = MutableStateFlow<List<DiagnosticLogEntry>>(emptyList())
    val entriesFlow: StateFlow<List<DiagnosticLogEntry>> = _entriesFlow.asStateFlow()

    fun info(category: String, message: String) = record(DiagnosticLevel.INFO, category, message)
    fun warn(category: String, message: String) = record(DiagnosticLevel.WARN, category, message)
    fun error(category: String, message: String) = record(DiagnosticLevel.ERROR, category, message)

    fun record(
        level: DiagnosticLevel,
        category: String,
        message: String,
        timestampMs: Long = System.currentTimeMillis(),
    ) {
        val clean = redactSensitiveText(message).take(MAX_MESSAGE_LENGTH)
        synchronized(lock) {
            entries.addFirst(
                DiagnosticLogEntry(
                    timestampMs = timestampMs,
                    level = level,
                    category = category.trim().ifBlank { "app" },
                    message = clean,
                ),
            )
            while (entries.size > maxEntries.coerceAtLeast(1)) {
                entries.removeLast()
            }
            _entriesFlow.value = entries.toList()
        }
    }

    fun clear() {
        synchronized(lock) {
            entries.clear()
            _entriesFlow.value = emptyList()
        }
    }

    fun formatAsText(): String {
        val snapshot = _entriesFlow.value
        if (snapshot.isEmpty()) return "(暂无日志)"
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        return snapshot.joinToString("\n") { entry ->
            "[${fmt.format(Date(entry.timestampMs))}] [${entry.level.label}] [${entry.category}] ${entry.message}"
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 120
        private const val MAX_MESSAGE_LENGTH = 260
        private val SENSITIVE_QUERY_REGEX = Regex(
            "(?i)([?&])(apikey|api_key|passkey|token|access_token|auth|secret|key)=([^&#\\s]+)",
        )
        private val BEARER_OR_KEY_REGEX = Regex("(?i)(bearer|basic)\\s+[A-Za-z0-9._~+/=-]+")

        fun redactSensitiveText(raw: String): String {
            var out = SENSITIVE_QUERY_REGEX.replace(raw) { m -> "${m.groupValues[1]}${m.groupValues[2]}=***" }
            out = BEARER_OR_KEY_REGEX.replace(out) { m -> "${m.groupValues[1]} ***" }
            return out
        }
    }
}
