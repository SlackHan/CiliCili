package com.lanhan.cilicili.domain.model

import com.lanhan.cilicili.data.local.SiteRuleDao
import com.lanhan.cilicili.data.local.SiteRuleEntity
import com.lanhan.cilicili.data.local.SiteRuleRepository
import com.lanhan.cilicili.domain.model.AppSettingsFieldPolicy.BackupClass
import com.lanhan.cilicili.domain.model.SiteRuleFieldPolicy.ContentClass
import com.lanhan.cilicili.domain.model.SiteRuleFieldPolicy.ExportClass
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class ModelFieldCoverageTest {

    private val exportJson = Json { ignoreUnknownKeys = true }

    @Test
    fun `every SiteRule property is classified for export redaction and content equality`() {
        val declared = declaredProperties(SiteRule::class.java)
        assertEquals(declared, SiteRuleFieldPolicy.exportClass.keys)
        assertEquals(declared, SiteRuleFieldPolicy.contentClass.keys)
        assertTrue(SiteRuleFieldPolicy.exportClass.values.contains(ExportClass.SANITIZE_ON_EXPORT))
        assertTrue(SiteRuleFieldPolicy.contentClass.values.contains(ContentClass.SEMANTIC_CONTENT))
        assertTrue(SiteRuleFieldPolicy.contentClass.values.contains(ContentClass.LOCAL_RUNTIME))
    }

    @Test
    fun `sameRuleContent tracks semantic fields and ignores local runtime metadata`() {
        val base = sampleRule()
        SiteRuleFieldPolicy.contentClass.forEach { (field, role) ->
            val mutated = mutateRule(base, field)
            val same = SiteRuleFieldPolicy.sameRuleContent(base, mutated)
            when (role) {
                ContentClass.SEMANTIC_CONTENT -> assertFalse("$field must affect sameRuleContent", same)
                ContentClass.LOCAL_RUNTIME -> assertTrue("$field must be ignored by sameRuleContent", same)
            }
        }
    }

    @Test
    fun `every AppSettings and ProxyConfig property is classified for backup redaction`() {
        assertEquals(declaredProperties(AppSettings::class.java), AppSettingsFieldPolicy.backupClass.keys)
        assertEquals(declaredProperties(ProxyConfig::class.java), AppSettingsFieldPolicy.proxyBackupClass.keys)
        assertEquals(BackupClass.REDACT_SECRET, AppSettingsFieldPolicy.proxyBackupClass["username"])
        assertEquals(BackupClass.REDACT_SECRET, AppSettingsFieldPolicy.proxyBackupClass["password"])
        val encoded = SettingsBackupCodec.encode(
            AppSettings(
                proxyConfig = ProxyConfig(
                    mode = ProxyMode.HTTP,
                    host = "127.0.0.1",
                    port = 7890,
                    username = "secret-user",
                    password = "secret-password",
                ),
            ),
            includeSecrets = false,
            exportedAt = 1L,
        )
        assertFalse(encoded.contains("secret-user"))
        assertFalse(encoded.contains("secret-password"))
        AppSettingsFieldPolicy.backupClass
            .filterValues { it == BackupClass.RUNTIME_ONLY }
            .keys
            .forEach { field ->
                assertFalse("Runtime-only field $field leaked into backup DTO", encoded.contains("\"$field\""))
            }
    }

    @Test
    fun `SiteRule export sanitizes SANITIZE_ON_EXPORT fields and omits OMIT_RUNTIME fields`() = runTest {
        val rule = sampleRule().copy(
            mainUrl = "https://example.org/?apikey=leaked-main",
            searchUrl = "https://example.org/s?key=[keyword]&token=leaked-search",
            probeUrl = "https://example.org/p?passkey=leaked-probe",
            headers = mapOf(
                "Referer" to "https://example.org/",
                "Cookie" to "cf_clearance=secret-cookie",
                "Authorization" to "Bearer secret-auth",
            ),
            healthStatus = SiteHealthStatus.OK,
            lastLatencyMs = 42L,
            lastCheckedAt = 99L,
            lastErrorMessage = "runtime-error",
            userModified = true,
            sortOrder = 7,
        )
        val sanitized = SiteRuleFieldPolicy.sanitizeForExport(rule)
        SiteRuleFieldPolicy.exportClass
            .filterValues { it == ExportClass.SANITIZE_ON_EXPORT }
            .keys
            .forEach { field ->
                when (field) {
                    "mainUrl" -> {
                        assertFalse(sanitized.mainUrl.contains("leaked-main"))
                        assertTrue(sanitized.mainUrl.contains("apikey="))
                    }
                    "searchUrl" -> {
                        assertFalse(sanitized.searchUrl.contains("leaked-search"))
                        assertTrue(sanitized.searchUrl.contains("key=[keyword]"))
                    }
                    "probeUrl" -> assertFalse(sanitized.probeUrl.contains("leaked-probe"))
                    "headers" -> {
                        assertTrue(sanitized.headers.containsKey("Referer"))
                        assertFalse(sanitized.headers.keys.any { it.equals("Cookie", ignoreCase = true) })
                        assertFalse(sanitized.headers.keys.any { it.equals("Authorization", ignoreCase = true) })
                    }
                    else -> error("Add sanitize assertion for $field")
                }
            }

        val exported = SiteRuleRepository(
            context = null,
            dao = SingleRuleDao(SiteRuleEntity.fromDomain(rule, exportJson)),
        ).exportToJson(includeSelfHostedApi = true)
        assertFalse(exported.contains("leaked-main"))
        assertFalse(exported.contains("leaked-search"))
        assertFalse(exported.contains("leaked-probe"))
        assertFalse(exported.contains("secret-cookie"))
        assertFalse(exported.contains("secret-auth"))
        assertTrue(exported.contains("Referer"))
        SiteRuleFieldPolicy.exportClass
            .filterValues { it == ExportClass.OMIT_RUNTIME }
            .keys
            .forEach { field ->
                assertFalse("Runtime field $field leaked into exported JSON", exported.contains("\"$field\""))
            }
        val decoded = exportJson.decodeFromString<List<SiteRuleDto>>(exported)
        assertEquals(1, decoded.size)
        assertEquals("n", decoded.first().name)
    }

    private fun declaredProperties(clazz: Class<*>): Set<String> =
        clazz.declaredFields
            .filter { field ->
                !field.isSynthetic &&
                    !Modifier.isStatic(field.modifiers) &&
                    '$' !in field.name &&
                    field.name != "Companion"
            }
            .map { it.name }
            .toSet()

    private fun sampleRule() = SiteRule(
        id = 1L,
        name = "n",
        info = "i",
        enabled = true,
        sortOrder = 1,
        time = "t",
        updateTime = "u",
        method = "GET",
        mainUrl = "https://example.org",
        searchUrl = "https://example.org/s",
        headers = mapOf("A" to "b"),
        groupExpr = "g",
        titleExpr = "t",
        dateExpr = "d",
        sizeExpr = "s",
        urlExpr = "u",
        magnetExpr = "m",
    )

    private fun mutateRule(rule: SiteRule, field: String): SiteRule = when (field) {
        "id" -> rule.copy(id = 99L)
        "name" -> rule.copy(name = "other")
        "info" -> rule.copy(info = "other")
        "enabled" -> rule.copy(enabled = !rule.enabled)
        "sortOrder" -> rule.copy(sortOrder = 42)
        "time" -> rule.copy(time = "other")
        "updateTime" -> rule.copy(updateTime = "other")
        "sourceType" -> rule.copy(sourceType = SiteSourceType.RSS)
        "method" -> rule.copy(method = "POST")
        "mainUrl" -> rule.copy(mainUrl = "https://other.example")
        "searchUrl" -> rule.copy(searchUrl = "https://other.example/s")
        "headers" -> rule.copy(headers = mapOf("X" to "y"))
        "groupExpr" -> rule.copy(groupExpr = "other")
        "titleExpr" -> rule.copy(titleExpr = "other")
        "dateExpr" -> rule.copy(dateExpr = "other")
        "sizeExpr" -> rule.copy(sizeExpr = "other")
        "urlExpr" -> rule.copy(urlExpr = "other")
        "magnetExpr" -> rule.copy(magnetExpr = "other")
        "healthStatus" -> rule.copy(healthStatus = SiteHealthStatus.OK)
        "lastLatencyMs" -> rule.copy(lastLatencyMs = 12L)
        "lastCheckedAt" -> rule.copy(lastCheckedAt = 34L)
        "lastErrorMessage" -> rule.copy(lastErrorMessage = "err")
        "probeKeyword" -> rule.copy(probeKeyword = "ubuntu")
        "probeUrl" -> rule.copy(probeUrl = "https://example.org/p")
        "filesExpr" -> rule.copy(filesExpr = "css:li")
        "userModified" -> rule.copy(userModified = true)
        else -> error("Add mutateRule coverage for new SiteRule field $field")
    }

    private class SingleRuleDao(private val entity: SiteRuleEntity) : SiteRuleDao {
        override fun observeAll(): Flow<List<SiteRuleEntity>> = flowOf(listOf(entity))
        override fun observeEnabled(): Flow<List<SiteRuleEntity>> = flowOf(listOf(entity))
        override suspend fun getAll(): List<SiteRuleEntity> = listOf(entity)
        override suspend fun count(): Int = 1
        override suspend fun upsertAll(entities: List<SiteRuleEntity>) = Unit
        override suspend fun upsert(entity: SiteRuleEntity) = Unit
        override suspend fun setEnabled(id: Long, enabled: Boolean) = Unit
        override suspend fun disableByIds(ids: List<Long>) = Unit
        override suspend fun updateHealth(
            id: Long,
            status: String,
            latencyMs: Long?,
            checkedAt: Long,
            errorMessage: String?,
        ) = Unit
        override suspend fun enableOnlyHealthy() = Unit
        override suspend fun disableUnavailable() = Unit
        override suspend fun enableAll() = Unit
        override suspend fun deleteById(id: Long) = Unit
        override suspend fun deleteNonApiRules() = Unit
        override suspend fun getSelfHostedApiIds(): List<Long> = emptyList()
        override suspend fun deleteAll() = Unit
    }
}
