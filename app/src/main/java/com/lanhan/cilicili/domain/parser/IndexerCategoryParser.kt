package com.lanhan.cilicili.domain.parser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import org.jsoup.nodes.Element

/**
 * Extracts Newznab/Torznab/Prowlarr category identifiers and labels from indexer payloads.
 */
object IndexerCategoryParser {

    fun fromProwlarr(obj: JsonObject): List<String> {
        val raw = obj["categories"] ?: obj["category"] ?: return emptyList()
        val out = LinkedHashSet<String>()
        when (raw) {
            is JsonArray -> raw.forEach { element ->
                when (element) {
                    is JsonObject -> {
                        element.str("name").takeIf { it.isNotBlank() }?.let(out::add)
                        element.int("id")?.let { out.add(it.toString()) }
                        val subs = element["subCategories"] as? JsonArray
                        subs?.forEach { sub ->
                            val subObj = sub as? JsonObject ?: return@forEach
                            subObj.str("name").takeIf { it.isNotBlank() }?.let(out::add)
                            subObj.int("id")?.let { out.add(it.toString()) }
                        }
                    }
                    is JsonPrimitive -> element.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
                    else -> Unit
                }
            }
            is JsonPrimitive -> raw.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }?.let(out::add)
            is JsonObject -> {
                raw.str("name").takeIf { it.isNotBlank() }?.let(out::add)
                raw.int("id")?.let { out.add(it.toString()) }
            }
        }
        return out.toList()
    }

    fun fromTorznab(item: Element, attrs: Map<String, String>): List<String> {
        val out = LinkedHashSet<String>()
        item.select("category").forEach { node ->
            node.text().trim().takeIf { it.isNotEmpty() }?.let(out::add)
        }
        attrs["category"]?.split(',', ' ', ';')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.forEach(out::add)
        return out.toList()
    }

    private fun JsonObject.str(key: String): String =
        (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.intOrNull
}
