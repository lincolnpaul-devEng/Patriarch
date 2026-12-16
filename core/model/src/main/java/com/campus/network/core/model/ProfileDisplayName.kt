package com.campus.network.core.model

private val nonProfileDisplayNames = setOf(
    "campus peer",
    "campus member",
    "campus student",
    "friend",
    "guest",
    "member",
    "new user",
    "patriarch user",
    "peer",
    "student",
    "student peer",
    "student user",
    "unknown",
    "unknown user",
    "verified student",
    "you"
)

private val fullUuidRegex = Regex(
    "^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$",
    RegexOption.IGNORE_CASE
)

private val partialUuidRegex = Regex(
    "^[0-9a-f]{8}-[0-9a-f]{4}(?:-[0-9a-f]{1,12})*(?:\\.{3}|…)?$",
    RegexOption.IGNORE_CASE
)

private val longHexTokenRegex = Regex(
    "^(?=.*\\d)[0-9a-f-]{12,}$",
    RegexOption.IGNORE_CASE
)

private val machinePrefixRegex = Regex(
    "^(dm|thread|ch|mem|srv|call|user|usr|uid|anon|msg)_[a-z0-9_\\-:.@]{2,}$",
    RegexOption.IGNORE_CASE
)

private val registrationCodeRegex = Regex(
    "^(?=.*\\d)(?=.*[/\\-_])[a-z0-9/\\-_]{5,}$",
    RegexOption.IGNORE_CASE
)

/**
 * True when [this] looks like a developer/database identifier (UUID, truncated UUID, hex key,
 * `dm_`/`thread_`/`mem_` id, registration code, email, or pure numeric token) rather than a person's name.
 */
fun String.looksLikeInternalIdentifier(): Boolean {
    val trimmed = trim()
    if (trimmed.isEmpty()) return false
    val lower = trimmed.lowercase()
    if ('@' in lower) return true
    if (lower == "general" || lower.endsWith("_general")) return true
    if (machinePrefixRegex.matches(lower)) return true
    if (fullUuidRegex.matches(trimmed) || partialUuidRegex.matches(trimmed)) return true
    if (longHexTokenRegex.matches(trimmed)) return true
    if (' ' !in trimmed && registrationCodeRegex.matches(trimmed)) return true
    if (trimmed.none { it.isLetter() }) return true
    return false
}

fun String.isRealProfileDisplayName(): Boolean {
    val trimmed = trim()
    if (trimmed.looksLikeInternalIdentifier()) return false
    val name = cleanDisplayName(trimmed)
    return name.isNotEmpty() &&
        !name.looksLikeInternalIdentifier() &&
        name.lowercase() !in nonProfileDisplayNames
}

fun sanitizeUserFacingName(raw: String?, fallback: String = ""): String {
    val source = raw?.trim().orEmpty()
    if (source.isEmpty() || source.looksLikeInternalIdentifier()) return fallback
    val cleaned = cleanDisplayName(source)
    return if (cleaned.isRealProfileDisplayName()) cleaned else fallback
}

fun cleanDisplayName(name: String?): String {
    if (name.isNullOrBlank()) return ""
    var cleaned = name
        .replace(Regex("\\s*\\(Verified Student Seller\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\(Verified Student\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\(Verified\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\(Seller\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("\\s*\\(Member\\)", RegexOption.IGNORE_CASE), "")
        .replace(Regex("_+verified_student_seller_?$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("_+verified_student_?$", RegexOption.IGNORE_CASE), "")
        .replace(Regex("_+verified_?$", RegexOption.IGNORE_CASE), "")
        .trim()
    if (cleaned.contains('_') && !cleaned.contains(' ')) {
        cleaned = cleaned.split('_').filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }
    return cleaned.trim()
}

fun String.cleanProfileDisplayName(): String = cleanDisplayName(this)
