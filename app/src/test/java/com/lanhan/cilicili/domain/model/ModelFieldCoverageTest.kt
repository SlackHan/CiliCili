package com.lanhan.cilicili.domain.model

import com.lanhan.cilicili.domain.model.AppSettingsFieldPolicy.BackupClass
import com.lanhan.cilicili.domain.model.SiteRuleFieldPolicy.ContentClass
import com.lanhan.cilicili.domain.model.SiteRuleFieldPolicy.ExportClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

class ModelFieldCoverageTest {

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
}
