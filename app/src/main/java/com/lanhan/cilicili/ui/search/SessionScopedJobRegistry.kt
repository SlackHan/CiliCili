package com.lanhan.cilicili.ui.search

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Strongly keyed coroutine jobs bound to a search [sessionId].
 *
 * Launching the same [key] cancels the previous job for that key. [cancelAll] drops every
 * in-flight job on session reset/clear. Callers must still consult [isCurrent] before writing
 * UI state so a cancelled job's `finally` block cannot clobber a newer session.
 */
class SessionScopedJobRegistry(
    private val scope: CoroutineScope,
    private val currentSessionId: () -> Long,
) {
    private val lock = Any()
    private val jobs = HashMap<String, Job>()

    fun isCurrent(sessionId: Long): Boolean = currentSessionId() == sessionId

    fun isActive(key: String): Boolean = synchronized(lock) { jobs[key]?.isActive == true }

    fun launch(
        key: String,
        sessionId: Long,
        block: suspend CoroutineScope.(sessionId: Long) -> Unit,
    ): Job {
        val previous: Job?
        val job: Job
        synchronized(lock) {
            previous = jobs.remove(key)
            job = scope.launch(start = CoroutineStart.LAZY) {
                if (!isCurrent(sessionId)) return@launch
                block(sessionId)
            }
            jobs[key] = job
            job.invokeOnCompletion {
                synchronized(lock) {
                    if (jobs[key] === job) jobs.remove(key)
                }
            }
        }
        previous?.cancel()
        job.start()
        return job
    }

    fun cancel(key: String) {
        synchronized(lock) {
            jobs.remove(key)?.cancel()
        }
    }

    fun cancelPrefix(prefix: String) {
        val snapshot: List<Job>
        synchronized(lock) {
            val keys = jobs.keys.filter { it.startsWith(prefix) }
            snapshot = keys.mapNotNull { jobs.remove(it) }
        }
        snapshot.forEach { it.cancel() }
    }

    fun cancelAll() {
        val snapshot: List<Job>
        synchronized(lock) {
            snapshot = jobs.values.toList()
            jobs.clear()
        }
        snapshot.forEach { it.cancel() }
    }
}
