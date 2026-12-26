package com.lanhan.cilicili.domain.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * User-created include/exclude filter term persisted across searches.
 * When [pinned] is true, the term is automatically pre-selected on every new search.
 */
@Serializable
data class SavedFilterTerm(
    val term: String,
    val isExclude: Boolean = false,
    val pinned: Boolean = false,
)

/**
 * Pure codec and list-mutation helpers for the personal saved filter term library.
 */
object SavedFilterTermCodec {
    const val MAX_SAVED_TERMS = 24
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(SavedFilterTerm.serializer())

    fun encode(terms: List<SavedFilterTerm>): String =
        json.encodeToString(serializer, terms)

    fun decode(raw: String?): List<SavedFilterTerm> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .filter { it.term.isNotBlank() }
    }

    /**
     * Splits raw user keyword input into clean, order-preserving, case-insensitively unique tokens.
     */
    fun splitTokens(raw: String): List<String> {
        val seen = HashSet<String>()
        val result = mutableListOf<String>()
        for (part in raw.trim().split(WHITESPACE_REGEX)) {
            val cleaned = part.removePrefix("-").removePrefix("!").trim()
            if (cleaned.isNotEmpty() && seen.add(cleaned.lowercase())) {
                result.add(cleaned)
            }
        }
        return result
    }

    fun joinTokens(tokens: List<String>): String = tokens.joinToString(" ")

    /**
     * Inserts or updates [rawTerm] (deduplicated case-insensitively across both polarities so a
     * single word cannot simultaneously exist in include and exclude). Evicts oldest unpinned
     * entries first when exceeding [MAX_SAVED_TERMS].
     */
    fun upsertTerm(
        list: List<SavedFilterTerm>,
        rawTerm: String,
        isExclude: Boolean,
    ): List<SavedFilterTerm> {
        val clean = rawTerm.removePrefix("-").removePrefix("!").trim()
        if (clean.isEmpty()) return list
        val key = clean.lowercase()
        val existing = list.firstOrNull { it.term.lowercase() == key }
        val updated = SavedFilterTerm(
            term = existing?.term ?: clean,
            isExclude = isExclude,
            pinned = existing?.pinned ?: false,
        )
        val without = list.filterNot { it.term.lowercase() == key }
        val combined = mutableListOf(updated).apply { addAll(without) }
        while (combined.size > MAX_SAVED_TERMS) {
            val evictIdx = combined.indexOfLast { !it.pinned }
            if (evictIdx >= 0) combined.removeAt(evictIdx) else combined.removeAt(combined.lastIndex)
        }
        return combined
    }

    fun togglePinned(list: List<SavedFilterTerm>, term: String): List<SavedFilterTerm> {
        val key = term.trim().lowercase()
        return list.map { if (it.term.lowercase() == key) it.copy(pinned = !it.pinned) else it }
    }

    fun flipPolarity(list: List<SavedFilterTerm>, term: String): List<SavedFilterTerm> {
        val key = term.trim().lowercase()
        return list.map { if (it.term.lowercase() == key) it.copy(isExclude = !it.isExclude) else it }
    }

    fun removeTerm(list: List<SavedFilterTerm>, term: String): List<SavedFilterTerm> {
        val key = term.trim().lowercase()
        return list.filterNot { it.term.lowercase() == key }
    }

    fun buildDefaultFacets(savedTerms: List<SavedFilterTerm>): SearchFacetFilter {
        val pinnedIncludes = savedTerms.filter { it.pinned && !it.isExclude }.map { it.term }
        val pinnedExcludes = savedTerms.filter { it.pinned && it.isExclude }.map { it.term }
        return SearchFacetFilter(
            secondaryQuery = joinTokens(pinnedIncludes),
            excludeQuery = joinTokens(pinnedExcludes),
        )
    }
}
