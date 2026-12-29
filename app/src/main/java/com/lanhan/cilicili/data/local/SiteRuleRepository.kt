package com.lanhan.cilicili.data.local

import android.content.Context
import com.lanhan.cilicili.domain.model.SiteHealthStatus
import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import com.lanhan.cilicili.domain.model.SiteSourceType
import com.lanhan.cilicili.domain.port.SiteRuleStore
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncResult
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SiteRuleRepository(
    private val context: Context?,
    private val dao: SiteRuleDao,
    private val tombstoneDao: SubscriptionTombstoneDao? = null,
    private val database: CiliDatabase? = null,
) : SiteRuleStore {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    override val allRulesFlow: Flow<List<SiteRule>> = dao.observeAll().map { entities ->
        entities.map { it.toDomain(json) }
    }

    override val enabledRulesFlow: Flow<List<SiteRule>> = dao.observeEnabled().map { entities ->
        entities.map { it.toDomain(json) }
    }

    private fun loadBundledDtos(): List<SiteRuleDto> {
        val ctx = requireNotNull(context) { "Context is required to load bundled assets" }
        val rawJson = ctx.assets.open("sites_default.json")
            .bufferedReader()
            .use { it.readText() }
        return json.decodeFromString<List<SiteRuleDto>>(rawJson)
    }

    /**
     * Seeds the Room database from `assets/sites_default.json` on first launch.
     */
    override suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (dao.count() > 0) return@withContext
        val dtos = loadBundledDtos()
        val entities = dtos.mapIndexed { index, dto ->
            SiteRuleEntity.fromDomain(SiteRule.fromDto(dto, sortOrder = index), json)
        }
        dao.upsertAll(entities)
    }

    /**
     * Appends built-in public JSON_API/RSS sources (id >= [BUILTIN_PUBLIC_MIN_ID]) for existing
     * installs without overwriting user-configured rules.
     */
    override suspend fun seedMissingPublicSources(): Int = withContext(Dispatchers.IO) {
        val existing = dao.getAll()
        val existingIds = existing.map { it.id }.toSet()
        val tombstoneIds = tombstoneDao?.getAllIds()?.toSet().orEmpty()
        val missing = loadBundledDtos().filter { dto ->
            dto.id >= BUILTIN_PUBLIC_MIN_ID && dto.id !in existingIds && dto.id !in tombstoneIds
        }
        if (missing.isEmpty()) return@withContext 0
        val startOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val entities = missing.mapIndexed { index, dto ->
            SiteRuleEntity.fromDomain(SiteRule.fromDto(dto, sortOrder = startOrder + index), json)
        }
        dao.upsertAll(entities)
        entities.size
    }

    override suspend fun resetToDefaults(preserveApiSources: Boolean): Int = withContext(Dispatchers.IO) {
        val dtos = loadBundledDtos()
        inTransaction {
            val safeDtos = if (preserveApiSources) {
                dao.deleteNonApiRules()
                val protectedIds = dao.getSelfHostedApiIds().toSet()
                filterDtosForSafeImport(dtos, protectedIds, preserveApiSources = true)
            } else {
                dao.deleteAll()
                dtos
            }
            val existingMaxOrder = if (preserveApiSources) {
                dao.getAll().maxOfOrNull { it.sortOrder } ?: -1
            } else {
                -1
            }
            val entities = safeDtos.mapIndexed { index, dto ->
                SiteRuleEntity.fromDomain(SiteRule.fromDto(dto, sortOrder = existingMaxOrder + 1 + index), json)
            }
            dao.upsertAll(entities)
            tombstoneDao?.deleteAll()
            entities.size
        }
    }

    /**
     * Imports rules from a JSON string (`site-1.0.0.json` array or single object),
     * merging by site `id` and returning the imported count.
     *
     * When [replaceAll] is false and [deactivateMissingPublicSites] is true, any existing
     * subscription-managed public rule (`id < CUSTOM_RULE_MIN_ID` and non-self-hosted API)
     * that is absent from the imported payload is automatically set to `enabled = false`
     * while preserving its local record, user custom rules (`id >= 20000`), and
     * self-hosted `PROWLARR` / `TORZNAB` sources.
     */
    override suspend fun importFromJson(
        rawJson: String,
        replaceAll: Boolean,
        preserveApiSources: Boolean,
        deactivateMissingPublicSites: Boolean,
    ): Int = withContext(Dispatchers.IO) {
        val trimmed = rawJson.trim()
        val dtos = if (trimmed.startsWith("[")) {
            json.decodeFromString<List<SiteRuleDto>>(trimmed)
        } else {
            listOf(json.decodeFromString<SiteRuleDto>(trimmed))
        }
        if (replaceAll) {
            return@withContext inTransaction {
                val protectedIds = if (preserveApiSources) dao.getSelfHostedApiIds().toSet() else emptySet()
                val safeDtos = filterDtosForSafeImport(dtos, protectedIds, preserveApiSources)
                if (preserveApiSources) dao.deleteNonApiRules() else dao.deleteAll()
                val existingMaxOrder = if (preserveApiSources) {
                    dao.getAll().maxOfOrNull { it.sortOrder } ?: -1
                } else {
                    -1
                }
                val entities = safeDtos.mapIndexed { index, dto ->
                    SiteRuleEntity.fromDomain(
                        SiteRule.fromDto(dto, sortOrder = existingMaxOrder + 1 + index),
                        json,
                    )
                }
                dao.upsertAll(entities)
                tombstoneDao?.deleteByIds(safeDtos.map { it.id })
                entities.size
            }
        }

        val protectedIds = if (preserveApiSources) dao.getSelfHostedApiIds().toSet() else emptySet()
        val safeDtos = filterDtosForSafeImport(dtos, protectedIds, preserveApiSources)
        val existingRules = dao.getAll()
        val existingById = existingRules.associateBy { it.id }
        var nextSortOrder = (existingRules.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val entities = safeDtos.map { dto ->
            val existing = existingById[dto.id]
            val sortOrder = existing?.sortOrder ?: (nextSortOrder++)
            SiteRuleEntity.fromDomain(
                SiteRule.fromDto(dto, sortOrder = sortOrder),
                json,
            )
        }
        inTransaction {
            dao.upsertAll(entities)
            tombstoneDao?.deleteByIds(safeDtos.map { it.id })
            if (deactivateMissingPublicSites && safeDtos.isNotEmpty()) {
                val importedIds = safeDtos.map { it.id }.toSet()
                val stalePublicIds = findStalePublicSiteIds(existingRules, importedIds)
                if (stalePublicIds.isNotEmpty()) {
                    dao.disableByIds(stalePublicIds)
                }
            }
        }
        entities.size
    }

    override suspend fun syncFromSubscriptionJson(
        rawJson: String,
        replaceAll: Boolean,
        preserveApiSources: Boolean,
        deactivateMissingPublicSites: Boolean,
    ): SubscriptionSyncResult = withContext(Dispatchers.IO) {
        if (replaceAll) {
            val count = importFromJson(
                rawJson = rawJson,
                replaceAll = true,
                preserveApiSources = preserveApiSources,
                deactivateMissingPublicSites = false,
            )
            return@withContext SubscriptionSyncResult.fromImportedCount(count)
        }
        val trimmed = rawJson.trim()
        val dtos = if (trimmed.startsWith("[")) {
            json.decodeFromString<List<SiteRuleDto>>(trimmed)
        } else {
            listOf(json.decodeFromString<SiteRuleDto>(trimmed))
        }
        inTransaction {
            val protectedIds = if (preserveApiSources) dao.getSelfHostedApiIds().toSet() else emptySet()
            val safeDtos = filterDtosForSafeImport(dtos, protectedIds, preserveApiSources)
            val existingRules = dao.getAll()
            val tombstones = tombstoneDao?.getAllIds()?.toSet().orEmpty()
            val plan = SiteRuleSubscriptionMerger.plan(
                existingRules = existingRules,
                incoming = safeDtos,
                tombstoneIds = tombstones,
                deactivateMissingPublicSites = deactivateMissingPublicSites,
                json = json,
            )
            if (plan.entities.isNotEmpty()) {
                dao.upsertAll(plan.entities)
            }
            if (plan.stalePublicIds.isNotEmpty()) {
                dao.disableByIds(plan.stalePublicIds)
            }
            plan.result
        }
    }

    override suspend fun exportToJson(includeSelfHostedApi: Boolean): String = withContext(Dispatchers.IO) {
        val dtos = dao.getAll()
            .map { it.toDomain(json) }
            .filter { includeSelfHostedApi || !it.sourceType.isSelfHostedApi }
            .map { rule ->
                val sanitizedHeaders = rule.headers.filterKeys { key ->
                    key.trim().lowercase() !in SENSITIVE_EXPORT_HEADERS
                }
                rule.copy(
                    mainUrl = sanitizeUrlSecrets(rule.mainUrl),
                    searchUrl = sanitizeUrlSecrets(rule.searchUrl),
                    probeUrl = sanitizeUrlSecrets(rule.probeUrl),
                    headers = sanitizedHeaders,
                ).toDto()
            }
        json.encodeToString(dtos)
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        dao.setEnabled(id, enabled)
    }

    override suspend fun upsertRule(rule: SiteRule) {
        val existing = dao.getAll().firstOrNull { it.id == rule.id }
        val marked = if (existing != null && rule.id < CUSTOM_RULE_MIN_ID && !rule.sourceType.isSelfHostedApi) {
            rule.copy(userModified = true)
        } else {
            rule
        }
        inTransaction {
            dao.upsert(SiteRuleEntity.fromDomain(marked, json))
            tombstoneDao?.deleteById(rule.id)
        }
    }

    override suspend fun deleteRule(id: Long) {
        inTransaction {
            dao.deleteById(id)
            if (id < CUSTOM_RULE_MIN_ID) {
                tombstoneDao?.insert(SubscriptionTombstoneEntity(id))
            }
        }
    }

    private suspend fun <T> inTransaction(block: suspend () -> T): T {
        val db = database
        return if (db != null) db.withTransaction { block() } else block()
    }

    override suspend fun nextCustomRuleId(): Long = withContext(Dispatchers.IO) {
        val maxId = dao.getAll().maxOfOrNull { it.id } ?: CUSTOM_RULE_MIN_ID
        maxOf(CUSTOM_RULE_MIN_ID + 1L, maxId + 1L)
    }

    override suspend fun nextSortOrder(): Int = withContext(Dispatchers.IO) {
        val minOrder = dao.getAll().minOfOrNull { it.sortOrder } ?: 0
        minOrder - 1
    }

    override suspend fun updateHealth(
        id: Long,
        status: SiteHealthStatus,
        latencyMs: Long?,
        errorMessage: String?,
    ) {
        dao.updateHealth(
            id = id,
            status = status.name,
            latencyMs = latencyMs,
            checkedAt = System.currentTimeMillis(),
            errorMessage = errorMessage,
        )
    }

    override suspend fun enableOnlyHealthy() = dao.enableOnlyHealthy()

    override suspend fun disableUnavailable() = dao.disableUnavailable()

    override suspend fun enableAll() = dao.enableAll()

    companion object {
        const val BUILTIN_PUBLIC_MIN_ID = 10100L
        const val CUSTOM_RULE_MIN_ID = 20000L
        private val SENSITIVE_EXPORT_HEADERS = setOf(
            "cookie",
            "set-cookie",
            "authorization",
            "proxy-authorization",
            "x-api-key",
            "api-key",
            "apikey",
            "x-auth-token",
            "x-access-token",
            "token",
        )
        private val SENSITIVE_QUERY_PARAM_REGEX = Regex(
            "(?i)([?&])(apikey|api_key|passkey|token|access_token|auth|secret|key)=([^&#]*)",
        )

        internal fun sanitizeUrlSecrets(url: String): String {
            if (url.isBlank() || !url.contains('?')) return url
            return SENSITIVE_QUERY_PARAM_REGEX.replace(url) { match ->
                val prefix = match.groupValues[1]
                val paramName = match.groupValues[2]
                val value = match.groupValues[3]
                // Preserve template placeholders like [keyword] / [page]
                if (value.startsWith("[") && value.endsWith("]")) {
                    match.value
                } else {
                    "$prefix$paramName="
                }
            }
        }

        fun isManagedPublicRule(entity: SiteRuleEntity): Boolean {
            return entity.id < CUSTOM_RULE_MIN_ID &&
                !SiteSourceType.fromRaw(entity.sourceType).isSelfHostedApi
        }

        fun findStalePublicSiteIds(
            existingRules: List<SiteRuleEntity>,
            importedIds: Set<Long>,
        ): List<Long> {
            return existingRules
                .filter { entity ->
                    isManagedPublicRule(entity) && entity.id !in importedIds && entity.enabled
                }
                .map { it.id }
        }

        fun filterDtosForSafeImport(
            incoming: List<SiteRuleDto>,
            protectedApiIds: Set<Long>,
            preserveApiSources: Boolean,
        ): List<SiteRuleDto> {
            if (!preserveApiSources || protectedApiIds.isEmpty()) return incoming
            return incoming.filter { dto ->
                dto.id !in protectedApiIds || SiteSourceType.fromRaw(dto.sourceType).isSelfHostedApi
            }
        }
    }
}
