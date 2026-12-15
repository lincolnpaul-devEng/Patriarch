package com.campus.network.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.campus.network.core.model.FlashMeet
import com.campus.network.core.model.MeetCategory
import com.campus.network.core.model.SyncStatus
import com.campus.network.core.model.isRealProfileDisplayName

@Entity(tableName = "flash_meets")
data class FlashMeetEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val categoryName: String,
    val latitude: Double,
    val longitude: Double,
    val locationName: String,
    val creatorName: String,
    val creatorUserId: String = "",
    val creatorAvatar: String?,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val attendeeCount: Int,
    val maxAttendees: Int,
    /** Offline-first sync status. Defaults to SYNCED for server-pulled rows; PENDING for local-first writes. */
    val syncStatus: String = SyncStatus.SYNCED.name,
    /** Client-generated UUID used as idempotency key for remote retries. */
    val syncId: String? = null
) {
    fun toDomain(): FlashMeet = FlashMeet(
        id = id,
        title = title,
        description = description,
        category = runCatching { MeetCategory.valueOf(categoryName) }.getOrDefault(MeetCategory.STUDY_JAM),
        latitude = latitude,
        longitude = longitude,
        locationName = locationName,
        creatorName = creatorName.takeIf(String::isRealProfileDisplayName).orEmpty(),
        creatorUserId = creatorUserId,
        creatorAvatar = creatorAvatar,
        createdAtEpochMs = createdAtEpochMs,
        expiresAtEpochMs = expiresAtEpochMs,
        attendeeCount = attendeeCount,
        maxAttendees = maxAttendees,
        syncStatus = syncStatus,
        syncId = syncId
    )
}

@Entity(tableName = "academic_channels")
data class AcademicChannelEntity(
    @PrimaryKey val id: String,
    val courseCode: String,
    val courseTitle: String,
    val faculty: String,
    val department: String,
    val unreadCount: Int,
    val lastMessageSnippet: String,
    val lastMessageTime: String,
    val activeStudentsCount: Int,
    val isPinned: Boolean
)

@Entity(
    tableName = "chat_messages",
    indices = [
        androidx.room.Index(value = ["ownerUserId", "channelId", "timestampEpochMs"])
    ]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val channelId: String,
    val senderId: String,
    val senderName: String,
    val text: String,
    val timestampEpochMs: Long,
    val isOptimistic: Boolean = false,
    val settlementPayloadJson: String? = null,
    val imageUri: String? = null,
    val imageUrl: String? = null,
    val gifUrl: String? = null,
    val replyToText: String? = null,
    val isMine: Boolean = false,
    val isDelivered: Boolean = true,
    val isRead: Boolean = true,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "")
    val ownerUserId: String = ""
)

@Entity(tableName = "market_items")
data class MarketItemEntity(
    @PrimaryKey val id: String,
    val title: String,
    val price: Double,
    val currency: String,
    val category: String,
    val condition: String,
    val sellerName: String,
    val sellerUserId: String = "",
    val sellerRating: Float = 0f,
    val isCampusVerifiedSeller: Boolean = false,
    val campusHallLocation: String,
    val imageUrl: String?,
    val timestampMs: Long,
    val description: String = "",
    val pickupSpotName: String,
    val pickupSecurityLevel: String,
    val pickupLatitude: Double,
    val pickupLongitude: Double,
    val pickupTiming: String,
    val payoutMethod: String,
    val requiresQrReleaseCode: Boolean = true,
    /** Empty for non-owners; only populated for the listing owner. */
    val qrReleaseCode: String = "",
    /** ACTIVE / RESERVED / SOLD — mirrored from the server. */
    val status: String = "ACTIVE",
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)

@Entity(tableName = "micro_gigs")
data class MicroGigEntity(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val payoutAmount: Double,
    val currency: String,
    val estimatedDuration: String,
    val posterName: String,
    val posterUserId: String = "",
    val posterTrustScore: Int,
    val tag: String,
    val urgencyName: String,
    val spotsAvailable: Int,
    val timestampMs: Long,
    val bannerUrl: String? = null,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)

@Entity(tableName = "live_streams")
data class LiveStreamEntity(
    @PrimaryKey val id: String,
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

@Entity(tableName = "streamer_profiles")
data class StreamerProfileEntity(
    @PrimaryKey val studentId: String,
    val location: String,
    val joinedDate: String,
    val hoursLive: Int,
    val followersCount: String,
    val bestDay: String,
    val streamsPerWeek: Int,
    val topTopicsCsv: String,
    val weeklyActivityCsv: String
)

@Entity(tableName = "stream_comments")
data class StreamCommentEntity(
    @PrimaryKey val id: String,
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

@Entity(tableName = "campus_places")
data class CampusPlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val subtitle: String,
    val address: String,
    val categoryName: String,
    val neighborhood: String,
    val campusRegion: String,
    val description: String,
    val latitude: Double,
    val longitude: Double,
    val savesCount: Int,
    val rating: Float,
    val reviewCount: Int,
    val hoursText: String,
    val isOpenNow: Boolean,
    val securityLevel: String,
    val isVerifiedSafeTrade: Boolean,
    val hasWifi: Boolean,
    val hasPowerOutlets: Boolean,
    val imageUrl: String?
)

@Entity(tableName = "campus_events")
data class CampusEventEntity(
    @PrimaryKey val id: String,
    val creatorId: String,
    val title: String,
    val hostName: String,
    val description: String,
    val locationName: String,
    val fullAddress: String,
    val latitude: Double,
    val longitude: Double,
    val startTimeIso: String,
    val startTimeEpochMs: Long,
    val category: String,
    val priceLabel: String?,
    val maxCapacity: Int,
    val attendeeCount: Int,
    val artworkKey: String,
    val bannerUrl: String?,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
)
