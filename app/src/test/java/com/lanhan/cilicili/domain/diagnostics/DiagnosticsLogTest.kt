package com.lanhan.cilicili.domain.diagnostics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosticsLogTest {

    @Test
    fun `evicts oldest entries beyond maxEntries and redacts sensitive parameters`() {
        val log = DiagnosticsLog(maxEntries = 3)
        log.info("http", "GET https://api.local/search?apikey=SECRET123&q=test")
        log.warn("http", "Authorization: Bearer abc.def.ghi")
        log.error("net", "timeout #3")
        log.info("sync", "done #4")

        val entries = log.entriesFlow.value
        assertEquals(3, entries.size)
        assertEquals("done #4", entries[0].message)
        assertEquals("timeout #3", entries[1].message)
        assertFalse(entries[2].message.contains("abc.def.ghi"))
        assertTrue(entries[2].message.contains("Bearer ***"))

        val redactedQuery = DiagnosticsLog.redactSensitiveText("https://host/api?token=myToken&passkey=999")
        assertFalse(redactedQuery.contains("myToken"))
        assertFalse(redactedQuery.contains("999"))
        assertTrue(redactedQuery.contains("token=***"))
        assertTrue(redactedQuery.contains("passkey=***"))

        log.clear()
        assertTrue(log.entriesFlow.value.isEmpty())
    }
}
