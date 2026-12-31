package com.lanhan.cilicili.domain.model

/**
 * Explicit classification of every [SiteRule] property for export redaction and content equality.
 * Reflection tests fail CI when a new property is added without updating these sets.
 */
object SiteRuleFieldPolicy {
    enum class ExportClass {
        SAFE_TO_EXPORT,
        SANITIZE_ON_EXPORT,
        OMIT_RUNTIME,
    }

    enum class ContentClass {
        SEMANTIC_CONTENT,
        LOCAL_RUNTIME,
    }

    val exportClass: Map<String, ExportClass> = mapOf(
        "id" to ExportClass.SAFE_TO_EXPORT,
        "name" to ExportClass.SAFE_TO_EXPORT,
        "info" to ExportClass.SAFE_TO_EXPORT,
        "enabled" to ExportClass.SAFE_TO_EXPORT,
        "sortOrder" to ExportClass.OMIT_RUNTIME,
        "time" to ExportClass.SAFE_TO_EXPORT,
        "updateTime" to ExportClass.SAFE_TO_EXPORT,
        "sourceType" to ExportClass.SAFE_TO_EXPORT,
        "method" to ExportClass.SAFE_TO_EXPORT,
        "mainUrl" to ExportClass.SANITIZE_ON_EXPORT,
        "searchUrl" to ExportClass.SANITIZE_ON_EXPORT,
        "headers" to ExportClass.SANITIZE_ON_EXPORT,
        "groupExpr" to ExportClass.SAFE_TO_EXPORT,
        "titleExpr" to ExportClass.SAFE_TO_EXPORT,
        "dateExpr" to ExportClass.SAFE_TO_EXPORT,
        "sizeExpr" to ExportClass.SAFE_TO_EXPORT,
        "urlExpr" to ExportClass.SAFE_TO_EXPORT,
        "magnetExpr" to ExportClass.SAFE_TO_EXPORT,
        "healthStatus" to ExportClass.OMIT_RUNTIME,
        "lastLatencyMs" to ExportClass.OMIT_RUNTIME,
        "lastCheckedAt" to ExportClass.OMIT_RUNTIME,
        "lastErrorMessage" to ExportClass.OMIT_RUNTIME,
        "probeKeyword" to ExportClass.SAFE_TO_EXPORT,
        "probeUrl" to ExportClass.SANITIZE_ON_EXPORT,
        "filesExpr" to ExportClass.SAFE_TO_EXPORT,
        "userModified" to ExportClass.OMIT_RUNTIME,
    )

    val contentClass: Map<String, ContentClass> = mapOf(
        "id" to ContentClass.LOCAL_RUNTIME,
        "name" to ContentClass.SEMANTIC_CONTENT,
        "info" to ContentClass.SEMANTIC_CONTENT,
        "enabled" to ContentClass.LOCAL_RUNTIME,
        "sortOrder" to ContentClass.LOCAL_RUNTIME,
        "time" to ContentClass.LOCAL_RUNTIME,
        "updateTime" to ContentClass.LOCAL_RUNTIME,
        "sourceType" to ContentClass.SEMANTIC_CONTENT,
        "method" to ContentClass.SEMANTIC_CONTENT,
        "mainUrl" to ContentClass.SEMANTIC_CONTENT,
        "searchUrl" to ContentClass.SEMANTIC_CONTENT,
        "headers" to ContentClass.SEMANTIC_CONTENT,
        "groupExpr" to ContentClass.SEMANTIC_CONTENT,
        "titleExpr" to ContentClass.SEMANTIC_CONTENT,
        "dateExpr" to ContentClass.SEMANTIC_CONTENT,
        "sizeExpr" to ContentClass.SEMANTIC_CONTENT,
        "urlExpr" to ContentClass.SEMANTIC_CONTENT,
        "magnetExpr" to ContentClass.SEMANTIC_CONTENT,
        "healthStatus" to ContentClass.LOCAL_RUNTIME,
        "lastLatencyMs" to ContentClass.LOCAL_RUNTIME,
        "lastCheckedAt" to ContentClass.LOCAL_RUNTIME,
        "lastErrorMessage" to ContentClass.LOCAL_RUNTIME,
        "probeKeyword" to ContentClass.SEMANTIC_CONTENT,
        "probeUrl" to ContentClass.SEMANTIC_CONTENT,
        "filesExpr" to ContentClass.SEMANTIC_CONTENT,
        "userModified" to ContentClass.LOCAL_RUNTIME,
    )

    private val sensitiveExportHeaders = setOf(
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
    private val sensitiveQueryParamRegex = Regex(
        "(?i)([?&])(apikey|api_key|passkey|token|access_token|auth|secret|key)=([^&#]*)",
    )

    fun sanitizeUrlSecrets(url: String): String {
        if (url.isBlank() || !url.contains('?')) return url
        return sensitiveQueryParamRegex.replace(url) { match ->
            val prefix = match.groupValues[1]
            val paramName = match.groupValues[2]
            val value = match.groupValues[3]
            if (value.startsWith("[") && value.endsWith("]")) {
                match.value
            } else {
                "$prefix$paramName="
            }
        }
    }

    fun sanitizeForExport(rule: SiteRule): SiteRule = rule.copy(
        mainUrl = sanitizeUrlSecrets(rule.mainUrl),
        searchUrl = sanitizeUrlSecrets(rule.searchUrl),
        probeUrl = sanitizeUrlSecrets(rule.probeUrl),
        headers = rule.headers.filterKeys { key ->
            key.trim().lowercase() !in sensitiveExportHeaders
        },
    )

    fun sameRuleContent(local: SiteRule, remote: SiteRule): Boolean {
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
