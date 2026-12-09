package com.campus.network.core.ui.components

/**
 * Semantic tone for transient snack/banner notifications across the app.
 */
enum class CampusSnackTone {
    SUCCESS,
    ERROR,
    INFO
}

/**
 * Classifies and sanitizes raw feedback strings so users never see Kotlin/JVM class names,
 * serialization stack hints, SQL codes, or internal URLs inside in-app popups.
 */
object CampusFeedbackFormatter {

    private val ERROR_PHRASES = listOf(
        "could not",
        "couldn't",
        "failed",
        "unable to",
        "error",
        "cannot",
        "can't",
        "not found",
        "expired",
        "revoked",
        "rejected",
        "denied",
        "invalid",
        "missing",
        "check your connection",
        "check your internet",
        "no registered account",
        "already exists",
        "too short",
        "too many attempts",
        "unavailable",
        "serializer",
        "exception"
    )

    private val INFO_PREFIXES = listOf(
        "sign in to",
        "all historical",
        "copied",
        "privacy policy",
        "no ",
        "tip:",
        "please enter",
        "please complete",
        "please select"
    )

    private val TECHNICAL_MARKERS = listOf(
        "serializer for class",
        "@serializable",
        "compiler plugin",
        "serializationexception",
        "jsondecodingexception",
        "postgresthttpexception",
        "illegalstateexception",
        "illegalargumentexception",
        "nullpointerexception",
        "classcastexception",
        "runtimeexception",
        "securityexception",
        "unknownhostexception",
        "sockettimeoutexception",
        "connectexception",
        "httprequesttimeoutexception",
        "java.",
        "kotlin.",
        "kotlinx.",
        "io.ktor.",
        "io.github.jan.",
        "androidx.",
        "pgrst",
        "http 4",
        "http 5",
        "status=4",
        "status=5",
        "sqlstate",
        "duplicate key",
        "violates row-level security",
        "42501",
        "23505",
        "supabase.co",
        "unable to resolve host",
        "failed to connect",
        "connection reset",
        "jwt"
    )

    private val NETWORK_MARKERS = listOf(
        "unknownhostexception",
        "sockettimeoutexception",
        "connectexception",
        "httprequesttimeoutexception",
        "unable to resolve host",
        "failed to connect",
        "connection reset",
        "timeout",
        "network"
    )

    private val AUTH_MARKERS = listOf(
        "42501",
        "violates row-level security",
        "401",
        "403",
        "jwt",
        "securityexception",
        "unauthorized"
    )

    private val DUPLICATE_MARKERS = listOf(
        "duplicate key",
        "23505",
        "409",
        "already exists"
    )

    fun detectTone(rawMessage: String): CampusSnackTone {
        val lower = rawMessage.trim().lowercase()
        if (lower.isEmpty()) return CampusSnackTone.INFO
        if (ERROR_PHRASES.any { lower.contains(it) }) {
            return CampusSnackTone.ERROR
        }
        if (INFO_PREFIXES.any { lower.startsWith(it) }) {
            return CampusSnackTone.INFO
        }
        return CampusSnackTone.SUCCESS
    }

    fun sanitizeMessage(
        rawMessage: String,
        fallback: String = "Something went wrong. Please try again in a moment."
    ): String {
        val trimmed = rawMessage.trim()
        if (trimmed.isEmpty()) return fallback

        val lower = trimmed.lowercase()
        val hasTechnicalJargon = TECHNICAL_MARKERS.any { lower.contains(it) }
        if (!hasTechnicalJargon) {
            return trimmed
        }

        val friendlyDetail = when {
            NETWORK_MARKERS.any { lower.contains(it) } ->
                "Please check your internet connection and try again."
            AUTH_MARKERS.any { lower.contains(it) } ->
                "Please sign in again and try once more."
            DUPLICATE_MARKERS.any { lower.contains(it) } ->
                "This already exists."
            else ->
                "Please try again in a moment."
        }

        val colonIndex = trimmed.indexOf(':')
        if (colonIndex > 0) {
            val prefix = trimmed.substring(0, colonIndex).trim()
            val prefixLower = prefix.lowercase()
            val prefixHasTech = TECHNICAL_MARKERS.any { prefixLower.contains(it) } ||
                prefixLower.contains("exception") ||
                prefixLower.contains("http ")
            if (prefix.isNotEmpty() && prefix.length <= 64 && !prefixHasTech) {
                val normalizedPrefix = prefix.trimEnd('.', ':', ' ')
                return "$normalizedPrefix. $friendlyDetail"
            }
        }

        return friendlyDetail
    }

    fun formatError(
        actionPrefix: String,
        error: Throwable?,
        fallbackDetail: String = "Please check your connection and try again."
    ): String {
        val rawDetail = error?.localizedMessage?.trim().orEmpty()
        if (rawDetail.isEmpty()) {
            val cleanPrefix = actionPrefix.trim().trimEnd('.', ':', ' ')
            return "$cleanPrefix. $fallbackDetail"
        }
        return sanitizeMessage("$actionPrefix: $rawDetail", fallback = "$actionPrefix. $fallbackDetail")
    }
}
