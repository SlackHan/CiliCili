package com.lanhan.cilicili.data.local

import com.lanhan.cilicili.domain.model.SiteRule
import com.lanhan.cilicili.domain.model.SiteRuleDto
import com.lanhan.cilicili.domain.subscription.SubscriptionSyncResult
import kotlinx.serialization.json.Json

/**
 * Incremental subscription merge that preserves local enablement, health, user edits,
 * and deletion tombstones. Manual JSON import continues to use overwrite semantics.
 */
internal object SiteRuleSubscriptionMerger {

    data class MergePlan(
        val entities: List<SiteRuleEntity>,
        val result: SubscriptionSyncResult,
        val stalePublicIds: List<Long>,
    )

    fun plan(
        existingRules: List<SiteRuleEntity>,
        incoming: List<SiteRuleDto>,
        tombstoneIds: Set<Long>,
        deactivateMissingPublicSites: Boolean,
        json: Json,
    ): MergePlan {
        val existingById = existingRules.associateBy { it.id }
        var nextSortOrder = (existingRules.maxOfOrNull { it.sortOrder } ?: -1) + 1
        var added = 0
        var updated = 0
        val entities = ArrayList<SiteRuleEntity>(incoming.size)

        for (dto in incoming) {
            if (dto.id in tombstoneIds) continue
            val existing = existingById[dto.id]
            val sortOrder = existing?.sortOrder ?: (nextSortOrder++)
            val remote = SiteRule.fromDto(dto, sortOrder = sortOrder)
            if (existing == null) {
                entities += SiteRuleEntity.fromDomain(remote, json)
                added += 1
                continue
            }
            val merged = mergeExisting(existing, remote, json)
            if (contentChanged(existing, merged)) updated += 1
            entities += merged
        }

        val importedIds = incoming.map { it.id }.toSet()
        val stalePublicIds = if (deactivateMissingPublicSites && incoming.isNotEmpty()) {
            SiteRuleRepository.findStalePublicSiteIds(existingRules, importedIds)
        } else {
            emptyList()
        }
        return MergePlan(
            entities = entities,
            result = SubscriptionSyncResult(
                importedCount = entities.size,
                added = added,
                updated = updated,
                disabled = stalePublicIds.size,
            ),
            stalePublicIds = stalePublicIds,
        )
    }

    private fun mergeExisting(
        existing: SiteRuleEntity,
        remote: SiteRule,
        json: Json,
    ): SiteRuleEntity {
        val local = existing.toDomain(json)
        val preservedHealth = local.copy(
            healthStatus = local.healthStatus,
            lastLatencyMs = local.lastLatencyMs,
            lastCheckedAt = local.lastCheckedAt,
            lastErrorMessage = local.lastErrorMessage,
        )
        val next = if (existing.userModified) {
            preservedHealth.copy(
                enabled = existing.enabled,
                sortOrder = existing.sortOrder,
                userModified = true,
            )
        } else {
            val contentSame = sameRuleContent(local, remote)
            remote.copy(
                enabled = existing.enabled,
                sortOrder = existing.sortOrder,
                userModified = false,
                healthStatus = if (contentSame) local.healthStatus else remote.healthStatus,
                lastLatencyMs = if (contentSame) local.lastLatencyMs else null,
                lastCheckedAt = if (contentSame) local.lastCheckedAt else null,
                lastErrorMessage = if (contentSame) local.lastErrorMessage else null,
            )
        }
        return SiteRuleEntity.fromDomain(next, json)
    }

    private fun contentChanged(before: SiteRuleEntity, after: SiteRuleEntity): Boolean {
        return before.name != after.name ||
            before.searchUrl != after.searchUrl ||
            before.mainUrl != after.mainUrl ||
            before.groupExpr != after.groupExpr ||
            before.titleExpr != after.titleExpr ||
            before.magnetExpr != after.magnetExpr ||
            before.filesExpr != after.filesExpr ||
            before.headersJson != after.headersJson ||
            before.sourceType != after.sourceType
    }

    private fun sameRuleContent(local: SiteRule, remote: SiteRule): Boolean {
        return local.name == remote.name &&
            local.info == remote.info &&
            local.method == remote.method &&
            local.mainUrl == remote.mainUrl &&
            local.searchUrl == remote.searchUrl &&
            local.headers == remote.headers &&
            local.groupExpr == remote.groupExpr &&
            local.titleExpr == remote.titleExpr &&
            local.dateExpr == remote.dateExpr &&
            local.sizeExpr == remote.sizeExpr &&
            local.urlExpr == remote.urlExpr &&
            local.magnetExpr == remote.magnetExpr &&
            local.filesExpr == remote.filesExpr &&
            local.sourceType == remote.sourceType &&
            local.probeKeyword == remote.probeKeyword &&
            local.probeUrl == remote.probeUrl
    }
}
