package com.campus.network.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.campus.network.core.database.entity.FriendEntity
import com.campus.network.core.database.entity.ServerChannelEntity
import com.campus.network.core.database.entity.ServerChannelMessageEntity
import com.campus.network.core.database.entity.ServerEntity
import com.campus.network.core.database.entity.ServerInviteEntity
import com.campus.network.core.database.entity.ServerMemberEntity
import com.campus.network.core.database.entity.ServerMemberSettingsEntity
import com.campus.network.core.database.entity.ServerRuleEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY createdAtEpochMs ASC")
    fun getAllServers(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :serverId LIMIT 1")
    fun getServerById(serverId: String): Flow<ServerEntity?>

    @Query("SELECT * FROM servers WHERE id = :serverId LIMIT 1")
    suspend fun getServerByIdSync(serverId: String): ServerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertServer(server: ServerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertServers(servers: List<ServerEntity>)

    @Query("UPDATE servers SET inviteCode = :inviteCode WHERE id = :serverId")
    suspend fun updateInviteCode(serverId: String, inviteCode: String)

    @Query("UPDATE servers SET memberCount = memberCount + 1 WHERE id = :serverId")
    suspend fun incrementMemberCount(serverId: String)

    @Query("UPDATE servers SET memberCount = :count WHERE id = :serverId")
    suspend fun updateMemberCount(serverId: String, count: Int)

    @Query("DELETE FROM servers WHERE id = :serverId")
    suspend fun deleteServer(serverId: String)

    @Query("DELETE FROM servers")
    suspend fun clearAllServers()

    @Query("UPDATE servers SET syncStatus = :status WHERE id = :serverId AND syncId = :syncId")
    suspend fun updateSyncStatus(serverId: String, syncId: String?, status: String)

    @Query("SELECT * FROM servers WHERE syncStatus = 'PENDING' ORDER BY createdAtEpochMs ASC")
    suspend fun getPendingServers(): List<ServerEntity>

    @Query("SELECT * FROM servers WHERE syncStatus = 'FAILED' ORDER BY createdAtEpochMs ASC")
    suspend fun getFailedServers(): List<ServerEntity>

    @Query("DELETE FROM servers WHERE id NOT IN (:validIds) AND syncStatus != 'PENDING'")
    suspend fun deleteGhostServers(validIds: List<String>)

    @Query("DELETE FROM servers WHERE syncStatus != 'PENDING'")
    suspend fun clearSyncedServers()

    @Query("""
        SELECT DISTINCT s.* FROM servers s
        LEFT JOIN server_members m ON s.id = m.serverId
        WHERE s.ownerId = :userId OR (m.userId = :userId AND m.userId IS NOT NULL AND m.userId != '')
        ORDER BY s.createdAtEpochMs ASC
    """)
    fun getJoinedServersForUser(userId: String): Flow<List<ServerEntity>>
}

@Dao
interface ServerChannelDao {
    @Query("SELECT * FROM server_channels WHERE serverId = :serverId ORDER BY orderIndex ASC, name ASC")
    fun getChannelsForServer(serverId: String): Flow<List<ServerChannelEntity>>

    @Query("SELECT * FROM server_channels WHERE id = :channelId LIMIT 1")
    fun getChannelById(channelId: String): Flow<ServerChannelEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannel(channel: ServerChannelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChannels(channels: List<ServerChannelEntity>)

    @Query("UPDATE server_channels SET syncStatus = :status WHERE id = :channelId AND syncId = :syncId")
    suspend fun updateSyncStatus(channelId: String, syncId: String?, status: String)

    @Query("SELECT * FROM server_channels WHERE syncStatus = 'PENDING' ORDER BY orderIndex ASC")
    suspend fun getPendingChannels(): List<ServerChannelEntity>

    @Query("SELECT * FROM server_channels WHERE syncStatus = 'FAILED' ORDER BY orderIndex ASC")
    suspend fun getFailedChannels(): List<ServerChannelEntity>

    @Query("DELETE FROM server_channels WHERE id = :channelId")
    suspend fun deleteChannel(channelId: String)

    @Query("DELETE FROM server_channels WHERE serverId = :serverId AND id NOT IN (:validIds) AND syncStatus != 'PENDING'")
    suspend fun deleteChannelsNotIn(serverId: String, validIds: List<String>)

    @Query("UPDATE server_channels SET name = :name, topic = :topic, categoryName = :categoryName, minWriteRole = :minWriteRole WHERE id = :channelId")
    suspend fun updateChannelDetails(channelId: String, name: String, topic: String, categoryName: String, minWriteRole: String)

    @Query("UPDATE server_channels SET unreadCount = 0 WHERE id = :channelId")
    suspend fun markChannelRead(channelId: String)

    @Query("UPDATE server_channels SET unreadCount = 0 WHERE serverId = :serverId")
    suspend fun markAllChannelsReadForServer(serverId: String)
}

@Dao
interface ServerRuleDao {
    @Query("SELECT * FROM server_rules WHERE serverId = :serverId ORDER BY ruleIndex ASC")
    fun getRulesForServer(serverId: String): Flow<List<ServerRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRule(rule: ServerRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRules(rules: List<ServerRuleEntity>)

    @Query("UPDATE server_rules SET syncStatus = :status WHERE id = :ruleId AND syncId = :syncId")
    suspend fun updateSyncStatus(ruleId: String, syncId: String?, status: String)

    @Query("SELECT * FROM server_rules WHERE syncStatus = 'PENDING' ORDER BY ruleIndex ASC")
    suspend fun getPendingRules(): List<ServerRuleEntity>

    @Query("SELECT * FROM server_rules WHERE syncStatus = 'FAILED' ORDER BY ruleIndex ASC")
    suspend fun getFailedRules(): List<ServerRuleEntity>

    @Query("DELETE FROM server_rules WHERE id = :ruleId")
    suspend fun deleteRule(ruleId: String)
}

@Dao
interface ServerMemberDao {
    @Query("SELECT * FROM server_members WHERE serverId = :serverId ORDER BY isOnline DESC, role ASC, displayName ASC")
    fun getMembersForServer(serverId: String): Flow<List<ServerMemberEntity>>

    @Query("SELECT * FROM server_members WHERE serverId = :serverId AND userId = :userId LIMIT 1")
    fun getMember(serverId: String, userId: String): Flow<ServerMemberEntity?>

    @Query("SELECT * FROM server_members WHERE serverId = :serverId AND userId = :userId LIMIT 1")
    suspend fun getMemberSync(serverId: String, userId: String): ServerMemberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMember(member: ServerMemberEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMembers(members: List<ServerMemberEntity>)

    @Query("UPDATE server_members SET syncStatus = :status WHERE id = :memberId AND syncId = :syncId")
    suspend fun updateSyncStatus(memberId: String, syncId: String?, status: String)

    @Query("SELECT * FROM server_members WHERE syncStatus = 'PENDING' ORDER BY joinedAtEpochMs ASC")
    suspend fun getPendingMembers(): List<ServerMemberEntity>

    @Query("SELECT * FROM server_members WHERE syncStatus = 'FAILED' ORDER BY joinedAtEpochMs ASC")
    suspend fun getFailedMembers(): List<ServerMemberEntity>

    @Query("UPDATE server_members SET role = :role, roleTitle = :roleTitle, roleColorHex = :roleColorHex WHERE serverId = :serverId AND userId = :userId")
    suspend fun updateMemberRole(serverId: String, userId: String, role: String, roleTitle: String, roleColorHex: Long)

    @Query("DELETE FROM server_members WHERE serverId = :serverId AND userId = :userId")
    suspend fun removeMember(serverId: String, userId: String)

    @Query("DELETE FROM server_members")
    suspend fun clearAllMembers()

    @Query("SELECT DISTINCT serverId FROM server_members WHERE userId = :userId OR (:email != '' AND userId = :email)")
    fun getJoinedServerIdsForUser(userId: String, email: String = ""): Flow<List<String>>

    @Query("SELECT DISTINCT serverId FROM server_members WHERE userId = :userId OR (:email != '' AND userId = :email)")
    suspend fun getJoinedServerIdsForUserSync(userId: String, email: String = ""): List<String>

    @Query("UPDATE server_members SET displayName = :displayName, handle = :handle, avatarUrl = :avatarUrl, avatarResName = :avatarResName WHERE userId = :userId")
    suspend fun updateMemberProfileForUser(userId: String, displayName: String, handle: String, avatarUrl: String?, avatarResName: String)

    @Query("UPDATE server_members SET displayName = :displayName, handle = :handle, avatarUrl = :avatarUrl, avatarResName = :avatarResName WHERE serverId = :serverId AND role = 'OWNER'")
    suspend fun updateServerOwnerProfile(serverId: String, displayName: String, handle: String, avatarUrl: String?, avatarResName: String)

    @Query("DELETE FROM server_members WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND syncStatus != 'PENDING' AND serverId NOT IN (:validServerIds)")
    suspend fun deleteGhostMemberships(userId: String, email: String, validServerIds: List<String>)

    @Query("DELETE FROM server_members WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND syncStatus != 'PENDING'")
    suspend fun clearSyncedMembershipsForUser(userId: String, email: String)
}

@Dao
interface FriendDao {
    @Query("SELECT * FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) ORDER BY lastInteractionEpochMs DESC")
    fun getFriendsForUser(userId: String, email: String = ""): Flow<List<FriendEntity>>

    @Query("SELECT COUNT(*) FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND status = 'PENDING_RECEIVED'")
    fun getPendingReceivedFriendRequestsCount(userId: String, email: String = ""): Flow<Int>

    @Query("SELECT * FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND status = 'PENDING_RECEIVED' ORDER BY lastInteractionEpochMs DESC")
    fun getPendingReceivedFriendRequests(userId: String, email: String = ""): Flow<List<FriendEntity>>

    @Query("SELECT * FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND friendUserId = :friendUserId LIMIT 1")
    fun getFriendRelationship(userId: String, friendUserId: String, email: String = ""): Flow<FriendEntity?>

    @Query("SELECT * FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND friendUserId = :friendUserId LIMIT 1")
    suspend fun getFriendRelationshipSync(userId: String, friendUserId: String, email: String = ""): FriendEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFriend(friend: FriendEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFriends(friends: List<FriendEntity>)

    @Query("UPDATE friends SET syncStatus = :status WHERE id = :friendId AND syncId = :syncId")
    suspend fun updateSyncStatus(friendId: String, syncId: String?, status: String)

    @Query("SELECT * FROM friends WHERE syncStatus = 'PENDING' ORDER BY lastInteractionEpochMs ASC")
    suspend fun getPendingFriends(): List<FriendEntity>

    @Query("SELECT * FROM friends WHERE syncStatus = 'FAILED' ORDER BY lastInteractionEpochMs ASC")
    suspend fun getFailedFriends(): List<FriendEntity>

    @Query("UPDATE friends SET status = :status, lastInteractionEpochMs = :lastInteractionMs WHERE id = :id")
    suspend fun updateFriendStatus(id: String, status: String, lastInteractionMs: Long)

    @Query("UPDATE friends SET dmChannelId = :dmChannelId WHERE id = :id")
    suspend fun updateDmChannelId(id: String, dmChannelId: String)

    @Query("DELETE FROM friends WHERE id = :id")
    suspend fun deleteFriendRelationship(id: String)

    @Query("DELETE FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND id NOT IN (:validIds) AND syncStatus != 'PENDING'")
    suspend fun deleteGhostFriends(userId: String, email: String, validIds: List<String>)

    @Query("DELETE FROM friends WHERE (userId = :userId OR (:email != '' AND userId = :email)) AND syncStatus != 'PENDING'")
    suspend fun clearSyncedFriends(userId: String, email: String)
}

@Dao
interface ServerInviteDao {
    @Query("SELECT * FROM server_invites WHERE code = :code LIMIT 1")
    fun getInviteByCode(code: String): Flow<ServerInviteEntity?>

    @Query("SELECT * FROM server_invites WHERE code = :code LIMIT 1")
    suspend fun getInviteByCodeSync(code: String): ServerInviteEntity?

    @Query("SELECT * FROM server_invites WHERE serverId = :serverId ORDER BY expiresAtEpochMs ASC")
    fun getInvitesForServer(serverId: String): Flow<List<ServerInviteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertInvite(invite: ServerInviteEntity)

    @Query("UPDATE server_invites SET usesCount = usesCount + 1 WHERE code = :code")
    suspend fun incrementInviteUsage(code: String)

    @Query("UPDATE server_invites SET isRevoked = 1 WHERE code = :code")
    suspend fun revokeInvite(code: String)
}

@Dao
interface ServerChannelMessageDao {
    @Query(
        """
        SELECT * FROM server_channel_messages
        WHERE channelId = :channelId
        ORDER BY timestampEpochMs ASC
        """
    )
    fun observeMessagesForChannel(channelId: String): Flow<List<ServerChannelMessageEntity>>

    @Query(
        """
        SELECT * FROM server_channel_messages
        WHERE channelId = :channelId
        ORDER BY timestampEpochMs ASC
        """
    )
    suspend fun getMessagesForChannel(channelId: String): List<ServerChannelMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ServerChannelMessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessages(messages: List<ServerChannelMessageEntity>)

    @Query("UPDATE server_channel_messages SET syncStatus = :status WHERE id = :messageId AND syncId = :syncId")
    suspend fun updateSyncStatus(messageId: String, syncId: String?, status: String)

    @Query("SELECT * FROM server_channel_messages WHERE syncStatus = 'PENDING' ORDER BY timestampEpochMs ASC")
    suspend fun getPendingSyncMessages(): List<ServerChannelMessageEntity>

    @Query("SELECT * FROM server_channel_messages WHERE syncStatus = 'FAILED' ORDER BY timestampEpochMs ASC")
    suspend fun getFailedSyncMessages(): List<ServerChannelMessageEntity>

    @Query(
        """
        UPDATE server_channel_messages
        SET isOptimistic = 0, isDelivered = 1, syncStatus = 'SYNCED', syncId = NULL
        WHERE id = :messageId
        """
    )
    suspend fun markMessageDelivered(messageId: String)

    @Query(
        """
        SELECT * FROM server_channel_messages
        WHERE isOptimistic = 1 OR isDelivered = 0
        ORDER BY timestampEpochMs ASC
        """
    )
    suspend fun getPendingMessages(): List<ServerChannelMessageEntity>

    @Query("DELETE FROM server_channel_messages WHERE channelId = :channelId")
    suspend fun clearChannelMessages(channelId: String)

    @Query("DELETE FROM server_channel_messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    @Query("UPDATE server_channel_messages SET isPinned = :isPinned WHERE id = :messageId")
    suspend fun updatePin(messageId: String, isPinned: Boolean)

    @Query("UPDATE server_channel_messages SET reactionsJson = :reactionsJson, reactionCount = :reactionCount WHERE id = :messageId")
    suspend fun updateReactions(messageId: String, reactionsJson: String, reactionCount: Int)

    @Query("UPDATE server_channel_messages SET metadataJson = :metadataJson WHERE id = :messageId")
    suspend fun updateMetadata(messageId: String, metadataJson: String)

    @Query("SELECT * FROM server_channel_messages WHERE channelId = :channelId AND text LIKE '%' || :query || '%' ORDER BY timestampEpochMs DESC LIMIT :limit")
    suspend fun searchMessages(channelId: String, query: String, limit: Int = 40): List<ServerChannelMessageEntity>

}

@Dao
interface ServerMemberSettingsDao {
    @Query("SELECT * FROM server_member_settings WHERE serverId = :serverId LIMIT 1")
    fun observeSettings(serverId: String): Flow<ServerMemberSettingsEntity?>

    @Query("SELECT * FROM server_member_settings WHERE serverId = :serverId LIMIT 1")
    suspend fun getSettingsSync(serverId: String): ServerMemberSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: ServerMemberSettingsEntity)

    @Query("DELETE FROM server_member_settings")
    suspend fun clearAllSettings()
}
