package com.lanhan.cilicili.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedFilterTermCodecTest {

    @Test
    fun encodeDecodeRoundTripsAndHandlesCorruptInput() {
        val original = listOf(
            SavedFilterTerm("4K", isExclude = false, pinned = true),
            SavedFilterTerm("CAM", isExclude = true, pinned = false),
        )
        val encoded = SavedFilterTermCodec.encode(original)
        assertEquals(original, SavedFilterTermCodec.decode(encoded))
        assertEquals(emptyList<SavedFilterTerm>(), SavedFilterTermCodec.decode(""))
        assertEquals(emptyList<SavedFilterTerm>(), SavedFilterTermCodec.decode("{bad json"))
    }

    @Test
    fun upsertDeduplicatesCaseInsensitivelyAndPreservesPinned() {
        var terms = SavedFilterTermCodec.upsertTerm(emptyList(), "4K", isExclude = false)
        terms = SavedFilterTermCodec.togglePinned(terms, "4k")
        assertTrue(terms.single().pinned)

        // Moving same word to exclude updates polarity without duplicating and keeps pinned.
        terms = SavedFilterTermCodec.upsertTerm(terms, "4k", isExclude = true)
        assertEquals(1, terms.size)
        assertTrue(terms.single().isExclude)
        assertTrue(terms.single().pinned)

        terms = SavedFilterTermCodec.flipPolarity(terms, "4K")
        assertFalse(terms.single().isExclude)

        terms = SavedFilterTermCodec.removeTerm(terms, "4k")
        assertTrue(terms.isEmpty())
    }

    @Test
    fun evictionPrefersOldestUnpinnedTerms() {
        var terms = listOf(SavedFilterTerm("PINNED", isExclude = false, pinned = true))
        for (i in 1..SavedFilterTermCodec.MAX_SAVED_TERMS) {
            terms = SavedFilterTermCodec.upsertTerm(terms, "term$i", isExclude = false)
        }
        assertEquals(SavedFilterTermCodec.MAX_SAVED_TERMS, terms.size)
        assertTrue(terms.any { it.term == "PINNED" && it.pinned })
        assertFalse(terms.any { it.term == "term1" })
    }

    @Test
    fun splitTokensAndBuildDefaultFacetsWorkCleanly() {
        assertEquals(listOf("4K", "中字"), SavedFilterTermCodec.splitTokens("  4K  -4k 中字 !中字 "))
        val defaults = SavedFilterTermCodec.buildDefaultFacets(
            listOf(
                SavedFilterTerm("4K", isExclude = false, pinned = true),
                SavedFilterTerm("1080p", isExclude = false, pinned = false),
                SavedFilterTerm("CAM", isExclude = true, pinned = true),
            ),
        )
        assertEquals("4K", defaults.secondaryQuery)
        assertEquals("CAM", defaults.excludeQuery)
        assertEquals(2, defaults.activeFacetCount)
    }
}
