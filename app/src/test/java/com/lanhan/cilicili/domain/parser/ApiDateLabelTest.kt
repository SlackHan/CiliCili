package com.lanhan.cilicili.domain.parser

import org.junit.Assert.assertEquals
import org.junit.Test

class ApiDateLabelTest {

    @Test
    fun normalizesRfc822WithMissingSpaceAfterComma() {
        assertEquals("2026-10-28", ApiParserHelpers.formatDateLabel("Wed,28 Oct 2026 14:22:00 GMT"))
        assertEquals("2026-10-28", ApiParserHelpers.formatDateLabel("Wed,28 Oct 2026"))
        assertEquals("2026-10-05", ApiParserHelpers.formatDateLabel("Mon,5 Oct 2026 03:00:00 +0000"))
    }

    @Test
    fun preservesStandardIsoAndRfc1123AndEpochFormats() {
        assertEquals("2026-10-28", ApiParserHelpers.formatDateLabel("Wed, 28 Oct 2026 14:22:00 +0000"))
        assertEquals("2026-10-20", ApiParserHelpers.formatDateLabel("2026-10-20T14:22:10Z"))
        assertEquals("2026-10-28", ApiParserHelpers.formatDateLabel("28 Oct 2026"))
        assertEquals("2020-09-05", ApiParserHelpers.formatDateLabel("1599264000"))
        assertEquals("", ApiParserHelpers.formatDateLabel("   "))
    }
}
