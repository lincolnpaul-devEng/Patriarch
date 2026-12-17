package com.campus.network.core.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.campus.network.core.model.FriendRelationship
import com.campus.network.core.model.FriendStatus
import com.campus.network.core.model.Server
import com.campus.network.core.model.ServerChannel
import com.campus.network.core.model.ServerChannelType
import com.campus.network.core.model.ServerInvite
import com.campus.network.core.model.ServerMember
import com.campus.network.core.model.ServerMemberRole
import com.campus.network.core.model.ServerMemberSettings
import com.campus.network.core.model.ServerRule
import com.campus.network.core.model.SyncStatus
import org.json.JSONArray

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val description: String,
    val category: String,
    val ownerId: String,
    val avatarResName: String,
    val bannerResName: String?,
    val isVerified: Boolean,
    val memberCount: Int,
    val inviteCode: String,
    val createdAtEpochMs: Long,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null,
    val isPublic: Boolean = true,
    val boostCount: Int = 0,
    val guideWelcomeMessage: String = "",
    val guideChecklistJson: String = "[]",
    val roleTagsJson: String = "[]"
) {
    fun toDomain(): Server = Server(
        id = id,
        name = name,
        description = description,
        category = category,
        ownerId = ownerId,
        avatarResName = avatarResName,
        bannerResName = bannerResName,
        isVerified = isVerified,
        memberCount = memberCount,
        inviteCode = inviteCode,
        isPublic = isPublic,
        boostCount = boostCount,
        guideWelcomeMessage = guideWelcomeMessage,
        guideChecklistJson = guideChecklistJson,
        roleTagsJson = roleTagsJson,
        createdAtEpochMs = createdAtEpochMs,
        syncStatus = syncStatus,
        syncId = syncId
    )

    companion object {
        fun fromDomain(server: Server): ServerEntity = ServerEntity(
            id = server.id,
            name = server.name,
            description = server.description,
            category = server.category,
            ownerId = server.ownerId,
            avatarResName = server.avatarResName,
            bannerResName = server.bannerResName,
            isVerified = server.isVerified,
            memberCount = server.memberCount,
            inviteCode = server.inviteCode,
            createdAtEpochMs = server.createdAtEpochMs,
            syncStatus = server.syncStatus,
            syncId = server.syncId,
            isPublic = server.isPublic,
            boostCount = server.boostCount,
            guideWelcomeMessage = server.guideWelcomeMessage,
            guideChecklistJson = server.guideChecklistJson,
            roleTagsJson = server.roleTagsJson
        )
    }
}

@Entity(tableName = "server_channels")
data class ServerChannelEntity(
    @PrimaryKey val id: String,
    val serverId: String,
    val name: String,
    val categoryName: String,
    val channelType: String,
    val topic: String,
    val unreadCount: Int,
    val isPinned: Boolean,
    val orderIndex: Int,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null,
    val minWriteRole: String = "MEMBER"
) {
    fun toDomain(): ServerChannel = ServerChannel(
        id = id,
        serverId = serverId,
        name = name,
        categoryName = categoryName,
        channelType = runCatching { ServerChannelType.valueOf(channelType) }.getOrDefault(ServerChannelType.TEXT),
        topic = topic,
        unreadCount = unreadCount,
        isPinned = isPinned,
        orderIndex = orderIndex,
        minWriteRole = minWriteRole,
        syncStatus = syncStatus,
        syncId = syncId
    )

    companion object {
        fun fromDomain(channel: ServerChannel): ServerChannelEntity = ServerChannelEntity(
            id = channel.id,
            serverId = channel.serverId,
            name = channel.name,
            categoryName = channel.categoryName,
            channelType = channel.channelType.name,
            topic = channel.topic,
            unreadCount = channel.unreadCount,
            isPinned = channel.isPinned,
            orderIndex = channel.orderIndex,
            syncStatus = channel.syncStatus,
            syncId = channel.syncId,
            minWriteRole = channel.minWriteRole
        )
    }
}

@Entity(tableName = "server_rules")
data class ServerRuleEntity(
    @PrimaryKey val id: String,
    val serverId: String,
    val ruleIndex: Int,
    val title: String,
    val description: String,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
) {
    fun toDomain(): ServerRule = ServerRule(
        id = id,
        serverId = serverId,
        ruleIndex = ruleIndex,
        title = title,
        description = description,
        syncStatus = syncStatus,
        syncId = syncId
    )

    companion object {
        fun fromDomain(rule: ServerRule): ServerRuleEntity = ServerRuleEntity(
            id = rule.id,
            serverId = rule.serverId,
            ruleIndex = rule.ruleIndex,
            title = rule.title,
            description = rule.description,
            syncStatus = rule.syncStatus,
            syncId = rule.syncId
        )
    }
}

@Entity(tableName = "server_members")
data class ServerMemberEntity(
    @PrimaryKey val id: String, // "$serverId:$userId"
    val userId: String,
    val serverId: String,
    val displayName: String,
    val handle: String,
    val role: String,
    val roleTitle: String,
    val roleColorHex: Long,
    val avatarUrl: String?,
    val avatarResName: String,
    val isOnline: Boolean,
    val customStatus: String?,
    val joinedAtEpochMs: Long,
    val badge: String?,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null,
    val mutedUntilEpochMs: Long? = null
) {
    fun toDomain(): ServerMember = ServerMember(
        userId = userId,
        serverId = serverId,
        displayName = displayName,
        handle = handle,
        role = runCatching { ServerMemberRole.valueOf(role) }.getOrDefault(ServerMemberRole.MEMBER),
        roleTitle = roleTitle,
        roleColorHex = roleColorHex,
        avatarUrl = avatarUrl,
        avatarResName = avatarResName,
        isOnline = isOnline,
        customStatus = customStatus,
        joinedAtEpochMs = joinedAtEpochMs,
        badge = badge,
        mutedUntilEpochMs = mutedUntilEpochMs,
        syncStatus = syncStatus,
        syncId = syncId
    )

    companion object {
        fun fromDomain(member: ServerMember): ServerMemberEntity = ServerMemberEntity(
            id = "${member.serverId}:${member.userId}",
            userId = member.userId,
            serverId = member.serverId,
            displayName = member.displayName,
            handle = member.handle,
            role = member.role.name,
            roleTitle = member.roleTitle,
            roleColorHex = member.roleColorHex,
            avatarUrl = member.avatarUrl,
            avatarResName = member.avatarResName ?: "",
            isOnline = member.isOnline,
            customStatus = member.customStatus,
            joinedAtEpochMs = member.joinedAtEpochMs,
            badge = member.badge,
            syncStatus = member.syncStatus,
            syncId = member.syncId,
            mutedUntilEpochMs = member.mutedUntilEpochMs
        )
    }
}

@Entity(tableName = "friends")
data class FriendEntity(
    @PrimaryKey val id: String, // "$userId:$friendUserId"
    val userId: String,
    val friendUserId: String,
    val friendDisplayName: String,
    val friendHandle: String,
    val friendAvatarResName: String,
    val status: String,
    val lastInteractionEpochMs: Long,
    val dmChannelId: String?,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
) {
    fun toDomain(): FriendRelationship = FriendRelationship(
        id = id,
        userId = userId,
        friendUserId = friendUserId,
        friendDisplayName = friendDisplayName,
        friendHandle = friendHandle,
        friendAvatarResName = friendAvatarResName,
        status = runCatching { FriendStatus.valueOf(status) }.getOrDefault(FriendStatus.NONE),
        lastInteractionEpochMs = lastInteractionEpochMs,
        dmChannelId = dmChannelId,
        syncStatus = syncStatus,
        syncId = syncId
    )

    companion object {
        fun fromDomain(rel: FriendRelationship): FriendEntity = FriendEntity(
            id = rel.id.ifEmpty { "${rel.userId}:${rel.friendUserId}" },
            userId = rel.userId,
            friendUserId = rel.friendUserId,
            friendDisplayName = rel.friendDisplayName,
            friendHandle = rel.friendHandle,
            friendAvatarResName = rel.friendAvatarResName ?: "",
            status = rel.status.name,
            lastInteractionEpochMs = rel.lastInteractionEpochMs,
            dmChannelId = rel.dmChannelId,
            syncStatus = rel.syncStatus,
            syncId = rel.syncId
        )
    }
}

@Entity(tableName = "server_invites")
data class ServerInviteEntity(
    @PrimaryKey val code: String,
    val serverId: String,
    val serverName: String,
    val inviterId: String,
    val inviterName: String,
    val expiresAtEpochMs: Long,
    val maxUses: Int,
    val usesCount: Int,
    val isRevoked: Boolean,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null
) {
    fun toDomain(): ServerInvite = ServerInvite(
        code = code,
        serverId = serverId,
        serverName = serverName,
        inviterId = inviterId,
        inviterName = inviterName,
        expiresAtEpochMs = expiresAtEpochMs,
        maxUses = maxUses,
        usesCount = usesCount,
        isRevoked = isRevoked,
        syncStatus = syncStatus,
        syncId = syncId
    )

    companion object {
        fun fromDomain(invite: ServerInvite): ServerInviteEntity = ServerInviteEntity(
            code = invite.code,
            serverId = invite.serverId,
            serverName = invite.serverName,
            inviterId = invite.inviterId,
            inviterName = invite.inviterName,
            expiresAtEpochMs = invite.expiresAtEpochMs,
            maxUses = invite.maxUses,
            usesCount = invite.usesCount,
            isRevoked = invite.isRevoked,
            syncStatus = invite.syncStatus,
            syncId = invite.syncId
        )
    }
}

/**
 * Local cache for server-channel chat.
 * Offline: store with [isOptimistic]=true / [isDelivered]=false.
 * Online: upsert remote then clear pending flags. Never treat remote sync as optional.
 */
@Entity(tableName = "server_channel_messages")
data class ServerChannelMessageEntity(
    @PrimaryKey val id: String,
    val serverId: String,
    val channelId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarUrl: String? = null,
    val text: String = "",
    val gifUrl: String? = null,
    /** JSON array string of image URLs. */
    val imageUrlsJson: String = "[]",
    val reactionCount: Int = 0,
    val timestampEpochMs: Long,
    val isOptimistic: Boolean = false,
    val isDelivered: Boolean = false,
    val isMine: Boolean = false,
    val syncStatus: String = SyncStatus.SYNCED.name,
    val syncId: String? = null,
    val isPinned: Boolean = false,
    val threadParentId: String? = null,
    val messageType: String = "text",
    val metadataJson: String = "{}",
    val reactionsJson: String = "{}"
)

@Entity(tableName = "server_member_settings")
data class ServerMemberSettingsEntity(
    @PrimaryKey val serverId: String,
    val userId: String = "",
    val notificationLevel: String = "All Messages",
    val showAllChannels: Boolean = true,
    val hideMutedChannels: Boolean = false,
    val mutedChannelIdsJson: String = "[]",
    val allowDirectMessages: Boolean = true,
    val allowMessageRequests: Boolean = true,
    val completedGuideStepsJson: String = "[]",
    val selectedTagsJson: String = "[]",
    val updatedAtEpochMs: Long = 0L
) {
    fun toDomain(): ServerMemberSettings = ServerMemberSettings(
        serverId = serverId,
        userId = userId,
        notificationLevel = notificationLevel,
        showAllChannels = showAllChannels,
        hideMutedChannels = hideMutedChannels,
        mutedChannelIds = parseStringSet(mutedChannelIdsJson),
        allowDirectMessages = allowDirectMessages,
        allowMessageRequests = allowMessageRequests,
        completedGuideSteps = parseStringSet(completedGuideStepsJson),
        selectedTags = parseStringSet(selectedTagsJson),
        updatedAtEpochMs = updatedAtEpochMs
    )

    companion object {
        private fun parseStringSet(json: String): Set<String> = runCatching {
            val arr = JSONArray(json.ifBlank { "[]" })
            buildSet {
                for (i in 0 until arr.length()) {
                    arr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }.getOrDefault(emptySet())

        fun fromDomain(settings: ServerMemberSettings): ServerMemberSettingsEntity =
            ServerMemberSettingsEntity(
                serverId = settings.serverId,
                userId = settings.userId,
                notificationLevel = settings.notificationLevel,
                showAllChannels = settings.showAllChannels,
                hideMutedChannels = settings.hideMutedChannels,
                mutedChannelIdsJson = JSONArray(settings.mutedChannelIds.toList()).toString(),
                allowDirectMessages = settings.allowDirectMessages,
                allowMessageRequests = settings.allowMessageRequests,
                completedGuideStepsJson = JSONArray(settings.completedGuideSteps.toList()).toString(),
                selectedTagsJson = JSONArray(settings.selectedTags.toList()).toString(),
                updatedAtEpochMs = settings.updatedAtEpochMs
            )
    }
}
