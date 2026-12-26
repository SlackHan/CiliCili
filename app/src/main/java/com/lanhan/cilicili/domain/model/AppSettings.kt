package com.lanhan.cilicili.domain.model

import com.lanhan.cilicili.domain.subscription.SubscriptionSources

/**
 * User-configurable application settings stored via preferences.
 */
data class AppSettings(
    val dohProvider: DohProvider = DohProvider.SYSTEM,
    val proxyConfig: ProxyConfig = ProxyConfig(),
    val maxConcurrency: Int = 6,
    val timeoutSeconds: Int = 10,
    val incognitoMode: Boolean = false,
    val appendPublicTrackers: Boolean = true,
    val defaultAction: DefaultResultAction = DefaultResultAction.ASK,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val colorStyle: ColorStyle = ColorStyle.VIVID,
    val seedColorArgb: Long = DEFAULT_SEED_COLOR_ARGB,
    val pureBlack: Boolean = false,
    val liquidGlassMode: LiquidGlassMode = LiquidGlassMode.ULTRA,
    val dynamicColor: Boolean = false,
    val proNodeMode: Boolean = false,
    val subscriptionUrl: String = SubscriptionSources.DEFAULT_URL,
    val autoSyncSubscription: Boolean = true,
    val subscriptionSyncIntervalHours: Int = 24,
    val lastSubscriptionSyncAt: Long = 0L,
    val lastSubscriptionSyncSummary: String = "",
    val builtInPublicSourcesSeeded: Boolean = false,
    val savedFilterTerms: List<SavedFilterTerm> = emptyList(),
) {
    val liquidGlass: Boolean
        get() = liquidGlassMode != LiquidGlassMode.NONE

    companion object {
        const val DEFAULT_SEED_COLOR_ARGB = 0xFF007AFFL
    }
}
