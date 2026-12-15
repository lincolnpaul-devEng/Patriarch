package com.campus.network.core.model

/**
 * Tab 1 Domain: Dynamic Flash-Meetup with active countdown & campus coordinates.
 */
data class FlashMeet(
    val id: String,
    val title: String,
    val description: String,
    val category: MeetCategory,
    val latitude: Double,
    val longitude: Double,
    val locationName: String,
    val creatorName: String,
    val creatorUserId: String = "",
    val creatorAvatar: String? = null,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val attendeeCount: Int = 1,
    val maxAttendees: Int = 8,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
) {
    val isExpired: Boolean
        get() = System.currentTimeMillis() >= expiresAtEpochMs

    val remainingSeconds: Long
        get() = ((expiresAtEpochMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
}

enum class MeetCategory {
    STUDY_JAM,
    SAFETRADE_EXCHANGE,
    PROJECT_HACK,
    SPORTS_PICKUP,
    CAMPUS_WALK,
    COMMUTE_POOL
}

/**
 * Tab 2 Domain: Cascading nested academic channels for faculty, department, and course codes.
 */
data class AcademicChannel(
    val id: String,
    val courseCode: String, // e.g., "#cs-201"
    val courseTitle: String,
    val faculty: String,
    val department: String,
    val unreadCount: Int = 0,
    val lastMessageSnippet: String = "",
    val lastMessageTime: String = "",
    val activeStudentsCount: Int = 0,
    val isPinned: Boolean = false
)

data class FacultyDepartmentGroup(
    val facultyName: String,
    val departments: List<DepartmentAccordion>
)

data class DepartmentAccordion(
    val departmentName: String,
    val courses: List<AcademicChannel>
)

/**
 * Tab 3 Domain: Inline peer transaction settlement payload for Stream Chat slot factory.
 */
data class PeerTransactionPayload(
    val transactionId: String,
    val senderName: String,
    val recipientName: String,
    val amount: Double,
    val currency: String = "KES",
    val purpose: String,
    val status: SettlementStatus,
    val timestampMs: Long,
    val referenceCode: String
)

enum class SettlementStatus {
    PENDING_ESCROW,
    ESCROW_LOCKED,
    SETTLED,
    CANCELLED
}

/**
 * Tab 4 Domain: Campus Micro-Commerce (Storefront Item Grid & Real-Time Micro-Gig Board).
 */
data class MarketItem(
    val id: String,
    val title: String,
    val price: Double,
    val currency: String = "KES",
    val category: String,
    val condition: String,
    val sellerName: String,
    /** Stable seller identity (studentId / auth uid). Never use display name for ownership. */
    val sellerUserId: String = "",
    val sellerRating: Float = 0f,
    val isCampusVerifiedSeller: Boolean = false,
    val campusHallLocation: String,
    val imageUrl: String? = null,
    val imageUrls: List<String> = if (imageUrl != null) listOf(imageUrl) else emptyList(),
    val timestampMs: Long,
    val description: String = "",
    val pickupSpotName: String,
    val pickupSecurityLevel: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupTiming: String,
    val payoutMethod: String,
    val requiresQrReleaseCode: Boolean = true,
    /** Seller-only secret. Empty for non-owners after sync/redaction. */
    val qrReleaseCode: String = "",
    /** ACTIVE / RESERVED / SOLD — owned server-side; RESERVED/SOLD block buying. */
    val status: String = "ACTIVE",
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null,
    val sellerAvatarUrl: String? = null
)

/**
 * Stable user identity for ownership, messaging, and authz.
 * Prefer studentId; fall back to normalized university email. Never invent shared placeholders.
 */
fun StudentProfile.stableUserId(): String {
    val sid = studentId.trim()
    if (sid.isNotBlank()) return sid
    return universityEmail.trim().lowercase()
}

/** Canonical 1:1 DM channel id that is identical for both participants. */
fun directMessageChannelId(userA: String, userB: String): String {
    val parts = listOf(userA.trim().lowercase(), userB.trim().lowercase())
        .filter { it.isNotBlank() }
        .sorted()
    require(parts.size == 2) { "Both participants require a stable user id for DM channels" }
    return "dm_${parts[0]}_${parts[1]}"
}

/**
 * Returns the other participant of a canonical `dm_{a}_{b}` channel when [myUserId] is an
 * EXACT participant (whole segment match, never a substring), otherwise null.
 *
 * Substring matching (e.g. `channelId.contains(me)`) leaks conversations: a user with id
 * `12` would "own" `dm_123_456`, and peer extraction via `replace(me, "")` corrupts ids.
 */
fun directMessagePeerId(channelId: String, myUserId: String): String? {
    val channel = channelId.trim().lowercase()
    val me = myUserId.trim().lowercase()
    if (me.isBlank() || !channel.startsWith("dm_")) return null
    val body = channel.removePrefix("dm_")
    val candidates = buildList {
        if (body.startsWith("${me}_")) add(body.removePrefix("${me}_"))
        if (body.endsWith("_$me")) add(body.removeSuffix("_$me"))
    }.filter { it.isNotBlank() }
    // Canonical ids are built by directMessageChannelId, so verify the round-trip.
    return candidates.firstOrNull { peer -> directMessageChannelId(me, peer) == channel }
        ?: candidates.firstOrNull()
}

/** True only when [myUserId] is an exact participant of the canonical DM [channelId]. */
fun isDirectMessageParticipant(channelId: String, myUserId: String): Boolean =
    directMessagePeerId(channelId, myUserId) != null

data class MicroGig(
    val id: String,
    val title: String,
    val description: String,
    val payoutAmount: Double,
    val currency: String = "KES",
    val estimatedDuration: String,
    val posterName: String,
    val posterUserId: String = "",
    val posterTrustScore: Int,
    val tag: String,
    val urgencyLevel: GigUrgency,
    val spotsAvailable: Int = 1,
    val timestampMs: Long,
    val bannerUrl: String? = null,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)

enum class GigUrgency {
    NORMAL,
    HIGH,
    FLASH_URGENT
}

/**
 * Tab 5 Domain: Gamified Persona (Student identity, verified skill tags, private Quest Deck).
 */
data class StudentProfile(
    val studentId: String = "",
    val fullName: String = "",
    val universityEmail: String = "",
    val universityName: String = "",
    val degreeProgram: String = "",
    val academicYear: String = "",
    val consistencyStreakDays: Int = 0,
    val behavioralTrustScore: Int = 50, // 0 - 100
    val campusMeritPoints: Int = 0,
    val verifiedSkillBadges: List<VerifiedSkillBadge> = emptyList(),
    val privateQuestDeck: List<ConsistencyQuest> = emptyList(),
    val statusNote: String? = null,
    val statusNoteEmoji: String? = null,
    val statusNoteExpiry: String? = null,
    val bio: String = "",
    val avatarUrl: String? = null,
    val campusResidence: String = "",
    val phoneNumber: String = "",
    val interests: List<String> = emptyList(),
    val savedListingIds: List<String> = emptyList(),
    val watchlistIds: List<String> = emptyList(),
    val preferredRendezvousPoint: String = "",
    val storageUsedBytes: Long = 0L,
    val storageQuotaBytes: Long = 1_073_741_824L,
    val notificationsEnabled: Boolean = true,
    val escrowAlertsEnabled: Boolean = true,
    val questRemindersEnabled: Boolean = true,
    val isTrustScorePublic: Boolean = true,
    val isOnlineStatusVisible: Boolean = true,
    val activityLedgerVisibility: String = "Public to Campus",
    val personaRole: String = "Undergraduate Student",
    val locationPrivacyScope: LocationPrivacyScope = LocationPrivacyScope.VERIFIED_CAMPUS_PEERS,
    val walletBalance: Double = 0.0,
    val vaultProtectedBalance: Double = 0.0,
    val alternateProfiles: List<StudentProfile> = emptyList(),
    val onboardingPreferences: OnboardingPreferences = OnboardingPreferences(),
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)

data class SafePayHold(
    val id: String,
    val itemTitle: String,
    val amount: String,
    val role: String,
    val counterparty: String,
    val status: String,
    val canRelease: Boolean
)

data class WalletTransaction(
    val id: String,
    val title: String,
    val timestamp: String,
    val amount: String,
    val isCredit: Boolean,
    val status: String,
    val note: String
)

data class OnboardingPreferences(
    val languageCode: String = "en",
    val countryCode: String = "KE",
    val countryName: String = "Kenya",
    val currencyCode: String = "KES",
    val regionName: String = "",
    val universityName: String = "",
    val universityDomain: String = "",
    val isCustomUniversity: Boolean = false,
    val isVerifiedStudentEmail: Boolean = false,
    val faculty: String = "",
    val yearOfStudy: String = "",
    val intents: List<String> = emptyList(),
    val favoriteCategories: List<String> = emptyList(),
    val priorities: List<String> = emptyList(),
    val pushNotificationsOptIn: Boolean = false,
    val personalizedNewsConsent: Boolean = false,
    val hasCompletedSurvey: Boolean = false
)

data class CountryDirectoryEntry(
    val code: String,
    val name: String,
    val currencyCode: String,
    val isFeatured: Boolean
)

data class UniversityDirectoryEntry(
    val name: String,
    val countryCode: String,
    val region: String,
    val domain: String,
    val featuredOrder: Int
)

val StudentProfile.firstName: String
    get() = fullName.trim().split(" ").firstOrNull()?.takeIf { it.isNotEmpty() } ?: fullName

val StudentProfile.initials: String
    get() {
        val parts = fullName.trim().split(" ").filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "U"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts[0].first()}${parts[1].first()}".uppercase()
        }
    }

data class VerifiedSkillBadge(
    val id: String,
    val name: String,
    val facultyVerifier: String,
    val verifiedDate: String,
    val endorsementCount: Int,
    val level: BadgeLevel
)

enum class BadgeLevel {
    BRONZE,
    SILVER,
    GOLD,
    CAMPUS_MASTER
}

data class ConsistencyQuest(
    val id: String,
    val title: String,
    val description: String,
    val xpReward: Int,
    val currentProgress: Int,
    val targetProgress: Int,
    val isCompleted: Boolean,
    val category: QuestCategory
) {
    val progressPercentage: Float
        get() = if (targetProgress > 0) (currentProgress.toFloat() / targetProgress.toFloat()).coerceIn(0f, 1f) else 0f
}

enum class QuestCategory {
    ACADEMIC_PEER_HELP,
    COMMERCE_RELIABILITY,
    COMMUNITY_ENGAGEMENT,
    FOCUS_STREAK
}

/**
 * Domain Models for Campus Live Streaming and Profiles.
 */
data class LiveStream(
    val id: String,
    val broadcasterId: String,
    val broadcasterName: String,
    val broadcasterHandle: String,
    val broadcasterAvatarRes: Int = 0,
    val broadcasterAvatarUrl: String? = null,
    val title: String,
    val description: String,
    val category: String,
    val audience: String = "CAMPUS",
    val isLive: Boolean = true,
    val streamPlaybackUrl: String? = null,
    val backdropImageRes: Int = 0,
    val backdropImageUrl: String? = null,
    val viewerCount: Int = 0,
    val peakViewers: Int = 0,
    val likeCount: Int = 0,
    val startedAtEpochMs: Long = System.currentTimeMillis(),
    val endedAtEpochMs: Long? = null,
    val durationSeconds: Int = 0,
    val serverId: String? = null,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)

data class StreamComment(
    val id: String,
    val streamId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarUrl: String? = null,
    val senderAvatarRes: Int = 0,
    val commentText: String,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)
