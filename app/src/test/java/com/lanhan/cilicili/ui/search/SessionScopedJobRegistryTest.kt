package com.lanhan.cilicili.ui.search

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionScopedJobRegistryTest {

    @Test
    fun `launching the same key cancels the previous job`() = runTest {
        var sessionId = 1L
        val registry = SessionScopedJobRegistry(this) { sessionId }
        val firstStarted = CompletableDeferred<Unit>()
        val firstCancelled = CompletableDeferred<Unit>()
        registry.launch("search", 1L) {
            firstStarted.complete(Unit)
            try {
                CompletableDeferred<Unit>().await()
            } finally {
                firstCancelled.complete(Unit)
            }
        }
        firstStarted.await()
        var secondRan = false
        registry.launch("search", 1L) { secondRan = true }
        advanceUntilIdle()
        assertTrue(firstCancelled.isCompleted)
        assertTrue(secondRan)
    }

    @Test
    fun `cancelAll drops in-flight jobs and stale session writes are rejected`() = runTest {
        var sessionId = 1L
        val registry = SessionScopedJobRegistry(this) { sessionId }
        val gate = CompletableDeferred<Unit>()
        var wrote = false
        registry.launch("search", 1L) { launched ->
            gate.await()
            if (registry.isCurrent(launched)) wrote = true
        }
        sessionId = 2L
        registry.cancelAll()
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(wrote)
        assertFalse(registry.isCurrent(1L))
        assertTrue(registry.isCurrent(2L))
    }

    @Test
    fun `cancelPrefix only cancels matching keys`() = runTest {
        val registry = SessionScopedJobRegistry(this) { 1L }
        var retryRan = false
        var searchRan = false
        val hold = CompletableDeferred<Unit>()
        registry.launch("retry:1", 1L) {
            hold.await()
            retryRan = true
        }
        registry.launch("search", 1L) { searchRan = true }
        registry.cancelPrefix("retry:")
        hold.complete(Unit)
        advanceUntilIdle()
        assertFalse(retryRan)
        assertTrue(searchRan)
        assertEquals(false, registry.isActive("retry:1"))
    }

    @Test
    fun `eager completion does not leak a finished job`() = runTest {
        val registry = SessionScopedJobRegistry(CoroutineScope(UnconfinedTestDispatcher(testScheduler))) { 1L }
        var ran = false
        registry.launch("search", 1L) { ran = true }
        assertTrue(ran)
        assertFalse(registry.isActive("search"))
    }

    @Test
    fun `cancel immediately after launch wins over a not-yet-started job`() = runTest {
        val registry = SessionScopedJobRegistry(this) { 1L }
        var ran = false
        registry.launch("search", 1L) { ran = true }
        registry.cancel("search")
        advanceUntilIdle()
        assertFalse(ran)
        assertFalse(registry.isActive("search"))
    }

    @Test
    fun `relaunching a key cancels the prior job even if the first has not started`() = runTest {
        val registry = SessionScopedJobRegistry(this) { 1L }
        var firstRan = false
        var secondRan = false
        registry.launch("search", 1L) { firstRan = true }
        registry.launch("search", 1L) { secondRan = true }
        advanceUntilIdle()
        assertFalse(firstRan)
        assertTrue(secondRan)
    }
}
