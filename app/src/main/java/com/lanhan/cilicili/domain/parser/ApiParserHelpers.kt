package com.lanhan.cilicili.domain.parser

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import org.jsoup.nodes.Element
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Shared JSON, XML attribute, URL, and date normalization utilities for API response parsers.
 */
internal object ApiParserHelpers {
    val json = Json { ignoreUnknownKeys = true }
    const val ZERO_INFO_HASH = "0000000000000000000000000000000000000000"

    private val DATE_OUT_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE
    private val RFC_DATE_ONLY_FORMAT = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
    private val EPOCH_10_REGEX = Regex("^\\d{10}$")
    private val EPOCH_13_REGEX = Regex("^\\d{13}$")
    private val COMMA_MISSING_SPACE_REGEX = Regex(",(?=\\S)")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val RFC_DATE_WITH_DAY_REGEX = Regex("^(?:[A-Za-z]{3},\\s*)?(\\d{1,2}\\s+[A-Za-z]{3}\\s+\\d{4})(?:\\s+.*)?$")

    fun resolveJsonArray(root: JsonElement, groupExpr: String): JsonArray? {
        val clean = groupExpr.trim()
        if (clean.isEmpty() || clean == "$") return root as? JsonArray
        val path = clean.removePrefix("$.").removePrefix("$")
        if (path.isEmpty()) return root as? JsonArray
        var current: JsonElement = root
        for (segment in path.split('.')) {
            val key = segment.trim()
            if (key.isEmpty()) continue
            current = when (current) {
                is JsonObject -> current[key] ?: return null
                is JsonArray -> {
                    val idx = key.toIntOrNull() ?: return null
                    current.getOrNull(idx) ?: return null
                }
                else -> return null
            }
        }
        return current as? JsonArray
    }

    fun resolveJsonField(
        obj: JsonObject,
        expr: String,
        defaultFallback: String,
    ): String {
        val effective = expr.trim().ifBlank { defaultFallback }
        for (alt in effective.split('|')) {
            val path = alt.trim()
            if (path.isEmpty()) continue
            val value = extractJsonPath(obj, path)
            if (value.isNotBlank()) return value
        }
        return ""
    }

    fun extractJsonPath(obj: JsonObject, path: String): String {
        var current: JsonElement = obj
        for (segment in path.split('.')) {
            val key = segment.trim()
            if (key.isEmpty()) continue
            current = when (current) {
                is JsonObject -> current[key] ?: return ""
                is JsonArray -> {
                    val idx = key.toIntOrNull() ?: return ""
                    current.getOrNull(idx) ?: return ""
                }
                else -> return ""
            }
        }
        val prim = current as? JsonPrimitive ?: return ""
        if (prim.isString && prim.content.equals("null", ignoreCase = true)) return ""
        return prim.contentOrNull?.trim().orEmpty()
    }

    fun parseTorznabAttrs(item: Element): Map<String, String> {
        val attrs = HashMap<String, String>()
        for (el in item.children()) {
            val tag = el.tagName().lowercase()
            if (tag == "torznab:attr" || tag == "newznab:attr" || tag == "attr") {
                val name = el.attr("name").trim().lowercase()
                val value = el.attr("value").trim()
                if (name.isNotEmpty() && value.isNotEmpty()) {
                    attrs[name] = value
                }
            }
        }
        return attrs
    }

    fun formatDateLabel(raw: String): String {
        val clean = raw.trim()
        if (clean.isEmpty()) return ""
        if (EPOCH_10_REGEX.matches(clean)) {
            return runCatching {
                Instant.ofEpochSecond(clean.toLong()).atOffset(ZoneOffset.UTC)
                    .toLocalDate()
                    .format(DATE_OUT_FORMAT)
            }.getOrDefault(clean.take(16))
        }
        if (EPOCH_13_REGEX.matches(clean)) {
            return runCatching {
                Instant.ofEpochMilli(clean.toLong()).atOffset(ZoneOffset.UTC)
                    .toLocalDate()
                    .format(DATE_OUT_FORMAT)
            }.getOrDefault(clean.take(16))
        }
        val rfcNormalized = clean
            .replace(COMMA_MISSING_SPACE_REGEX, ", ")
            .replace(MULTI_SPACE_REGEX, " ")
        val parsed = runCatching {
            Instant.parse(clean).atOffset(ZoneOffset.UTC).toLocalDate().format(DATE_OUT_FORMAT)
        }.recoverCatching {
            OffsetDateTime.parse(clean).toLocalDate().format(DATE_OUT_FORMAT)
        }.recoverCatching {
            ZonedDateTime.parse(rfcNormalized, DateTimeFormatter.RFC_1123_DATE_TIME)
                .toLocalDate()
                .format(DATE_OUT_FORMAT)
        }.recoverCatching {
            val datePart = RFC_DATE_WITH_DAY_REGEX.matchEntire(rfcNormalized)?.groupValues?.get(1)
                ?: error("Not an RFC date")
            LocalDate.parse(datePart, RFC_DATE_ONLY_FORMAT).format(DATE_OUT_FORMAT)
        }.getOrNull()
        return parsed ?: clean.take(16)
    }

    fun isNavigableUrl(raw: String): Boolean =
        isHttpUrl(raw) || raw.startsWith("/")

    fun isHttpUrl(raw: String): Boolean =
        raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)

    fun JsonElement.primitiveOrNull(): JsonPrimitive? =
        this as? JsonPrimitive

    fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.longOrNull

    fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
}
