package com.lanhan.cilicili.domain.subscription

/**
 * Diff counts produced by a subscription-aware incremental rule merge.
 */
data class SubscriptionSyncResult(
    val importedCount: Int,
    val added: Int = 0,
    val updated: Int = 0,
    val disabled: Int = 0,
) {
    fun summary(modeLabel: String): String =
        "$modeLabel 新增 $added · 更新 $updated · 停用 $disabled"

    companion object {
        fun fromImportedCount(count: Int): SubscriptionSyncResult =
            SubscriptionSyncResult(importedCount = count, updated = count)
    }
}
