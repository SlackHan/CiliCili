package com.lanhan.cilicili.data.local

import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteSourceType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteRuleSubscriptionPreserveTest {

    @Test
    fun `subscription sync preserves disabled edited deleted rules and unchanged health`() = runTest {
        val dao = FakeDao(
            listOf(
                entity(id = 1L, name = "KeepDisabled", enabled = false, searchUrl = "https://old.example/s?q=[keyword]"),
                entity(
                    id = 2L,
                    name = "UserEdited",
                    enabled = true,
                    searchUrl = "https://edited.example/s?q=[keyword]",
                    userModified = true,
                ),
                entity(
                    id = 3L,
                    name = "HealthyUnchanged",
                    enabled = true,
                    searchUrl = "https://same.example/s?q=[keyword]",
                    healthStatus = SiteHealthStatus.OK.name,
                    lastLatencyMs = 120L,
                ),
            ),
        )
        val tombstones = FakeTombstoneDao(mutableSetOf(4L))
        val repository = SiteRuleRepository(context = null, dao = dao, tombstoneDao = tombstones)

        val json = """
            [
              {"id":1,"name":"KeepDisabled","state":true,"request":{"searchUrl":"https://new1.example/s?q=[keyword]","mainUrl":"https://new1.example"}},
              {"id":2,"name":"RemoteEdited","state":true,"request":{"searchUrl":"https://remote.example/s?q=[keyword]","mainUrl":"https://remote.example"}},
              {"id":3,"name":"HealthyUnchanged","state":true,"request":{"searchUrl":"https://same.example/s?q=[keyword]","mainUrl":"https://example.org"}},
              {"id":4,"name":"DeletedShouldStayGone","state":true,"request":{"searchUrl":"https://gone.example/s?q=[keyword]","mainUrl":"https://gone.example"}},
              {"id":5,"name":"BrandNew","state":true,"request":{"searchUrl":"https://new5.example/s?q=[keyword]","mainUrl":"https://new5.example"}}
            ]
        """.trimIndent()

        val result = repository.syncFromSubscriptionJson(
            rawJson = json,
            replaceAll = false,
            preserveApiSources = true,
            deactivateMissingPublicSites = true,
        )

        val byId = dao.getAll().associateBy { it.id }
        assertFalse(byId.getValue(1L).enabled)
        assertEquals("https://new1.example/s?q=[keyword]", byId.getValue(1L).searchUrl)
        assertEquals("UserEdited", byId.getValue(2L).name)
        assertEquals("https://edited.example/s?q=[keyword]", byId.getValue(2L).searchUrl)
        assertEquals(SiteHealthStatus.OK.name, byId.getValue(3L).healthStatus)
        assertEquals(120L, byId.getValue(3L).lastLatencyMs)
        assertTrue(4L !in byId)
        assertTrue(byId.getValue(5L).enabled)
        assertEquals(1, result.added)
        assertTrue(result.updated >= 1)
    }

    @Test
    fun `disabled count ignores already disabled stale public sites`() = runTest {
        val dao = FakeDao(
            listOf(
                entity(id = 1L, name = "Live", enabled = true, searchUrl = "https://live.example/s"),
                entity(id = 2L, name = "AlreadyOff", enabled = false, searchUrl = "https://off.example/s"),
            ),
        )
        val repository = SiteRuleRepository(context = null, dao = dao)
        val result = repository.syncFromSubscriptionJson(
            rawJson = """[{"id":1,"name":"Live","state":true,"request":{"searchUrl":"https://live.example/s","mainUrl":"https://example.org"}}]""",
            deactivateMissingPublicSites = true,
        )
        assertEquals(0, result.disabled)
        assertFalse(dao.getAll().first { it.id == 2L }.enabled)
    }

    @Test
    fun `manual json import still overwrites local enablement`() = runTest {
        val dao = FakeDao(
            listOf(entity(id = 1L, name = "LocalOff", enabled = false, searchUrl = "https://old.example/s")),
        )
        val repository = SiteRuleRepository(context = null, dao = dao)
        repository.importFromJson(
            rawJson = """{"id":1,"name":"LocalOff","state":true,"request":{"searchUrl":"https://new.example/s","mainUrl":"https://new.example"}}""",
            replaceAll = false,
        )
        assertTrue(dao.getAll().first().enabled)
    }

    private fun entity(
        id: Long,
        name: String,
        enabled: Boolean,
        searchUrl: String,
        userModified: Boolean = false,
        healthStatus: String = SiteHealthStatus.UNKNOWN.name,
        lastLatencyMs: Long? = null,
    ) = SiteRuleEntity(
        id = id,
        name = name,
        info = "",
        enabled = enabled,
        sortOrder = id.toInt(),
        time = "",
        updateTime = "",
        method = "GET",
        mainUrl = "https://example.org",
        searchUrl = searchUrl,
        headersJson = "{}",
        groupExpr = "",
        titleExpr = "",
        dateExpr = "",
        sizeExpr = "",
        urlExpr = "",
        magnetExpr = "",
        sourceType = SiteSourceType.HTML.name,
        userModified = userModified,
        healthStatus = healthStatus,
        lastLatencyMs = lastLatencyMs,
    )

    private class FakeTombstoneDao(
        private val ids: MutableSet<Long>,
    ) : SubscriptionTombstoneDao {
        override suspend fun getAllIds(): List<Long> = ids.toList()
        override suspend fun insert(entity: SubscriptionTombstoneEntity) {
            ids += entity.id
        }
        override suspend fun deleteById(id: Long) {
            ids.remove(id)
        }
        override suspend fun deleteByIds(ids: List<Long>) {
            this.ids.removeAll(ids.toSet())
        }
        override suspend fun deleteAll() {
            ids.clear()
        }
    }

    private class FakeDao(initial: List<SiteRuleEntity>) : SiteRuleDao {
        private val store = LinkedHashMap<Long, SiteRuleEntity>().apply { initial.forEach { put(it.id, it) } }
        private val stateFlow = MutableStateFlow(store.values.toList())
        private fun emit() { stateFlow.value = store.values.toList() }
        override fun observeAll(): Flow<List<SiteRuleEntity>> = stateFlow
        override fun observeEnabled(): Flow<List<SiteRuleEntity>> = stateFlow.map { it.filter { e -> e.enabled } }
        override suspend fun getAll(): List<SiteRuleEntity> = store.values.toList()
        override suspend fun count(): Int = store.size
        override suspend fun upsertAll(entities: List<SiteRuleEntity>) { entities.forEach { store[it.id] = it }; emit() }
        override suspend fun upsert(entity: SiteRuleEntity) { store[entity.id] = entity; emit() }
        override suspend fun setEnabled(id: Long, enabled: Boolean) { store[id]?.let { store[id] = it.copy(enabled = enabled) }; emit() }
        override suspend fun disableByIds(ids: List<Long>) { ids.forEach { id -> store[id]?.let { store[id] = it.copy(enabled = false) } }; emit() }
        override suspend fun updateHealth(id: Long, status: String, latencyMs: Long?, checkedAt: Long, errorMessage: String?) {}
        override suspend fun enableOnlyHealthy() {}
        override suspend fun disableUnavailable() {}
        override suspend fun enableAll() {}
        override suspend fun deleteById(id: Long) { store.remove(id); emit() }
        override suspend fun deleteNonApiRules() {}
        override suspend fun getSelfHostedApiIds(): List<Long> = emptyList()
        override suspend fun deleteAll() { store.clear(); emit() }
    }
}
