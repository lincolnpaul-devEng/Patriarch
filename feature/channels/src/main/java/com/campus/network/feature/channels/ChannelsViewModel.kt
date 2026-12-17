package com.campus.network.feature.channels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.campus.network.core.data.AcademicChannelsRepository
import com.campus.network.core.data.RemoteChannelChatMessage
import com.campus.network.core.data.ServerChannelChatRepository
import com.campus.network.core.data.ServerRepository
import com.campus.network.core.data.StudentProfileRepository
import com.campus.network.core.model.AcademicChannel
import com.campus.network.core.model.ServerBan
import com.campus.network.core.model.ServerInvite
import com.campus.network.core.model.ServerMemberSettings
import com.campus.network.core.model.StudentProfile
import com.campus.network.core.model.firstName
import com.campus.network.core.model.ServerChannelType
import com.campus.network.core.model.ServerRule
import com.campus.network.core.model.stableUserId
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.network.CloudinaryUploader
import com.campus.network.core.network.RealtimeEventType
import com.campus.network.core.network.SupabaseRealtimeClient
import com.campus.network.feature.channels.audio.VoiceChannelManager
import com.campus.network.feature.channels.audio.VoiceChannelState
import com.campus.network.feature.channels.model.ChannelViewMode
import com.campus.network.feature.channels.model.FriendRequestStatus
import com.campus.network.feature.channels.model.PerServerProfile
import com.campus.network.feature.channels.model.ServerMemberItem
import com.campus.network.feature.channels.model.ServerMemberRole
import com.campus.network.feature.channels.model.ServerRoleType
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class ServerChannelItem(
    val id: String,
    val name: String,
    val isUnread: Boolean = false,
    val badgeText: String? = null,
    val hasBoltIcon: Boolean = false,
    val isSelected: Boolean = false,
    val channelType: String = "text", // "text", "rules", "announcements", "voice"
    val categoryName: String = "Text Channels",
    val topic: String = "",
    val minWriteRole: String = "MEMBER",
    val unreadBadgeCount: Int = 0,
    /** Green subtitle when a peer is typing in this channel thread. */
    val typingLabel: String? = null
)

data class ChannelMessageEmbed(
    val provider: String = "GitHub",
    val title: String,
    val description: String,
    val subCardTitle: String? = null,
    val subCardDescription: String? = null,
    val contributorsCount: Int = 2,
    val issuesCount: Int = 0,
    val starsCount: Int = 2,
    val forksCount: Int = 1
)

data class ChannelMessage(
    val id: String,
    val authorName: String,
    val authorId: String = "",
    val authorAvatarRes: String? = null,
    val authorColorHex: Long = 0xFF1E1F22,
    val authorBadge: String? = null,
    val timestamp: String,
    val text: String,
    val linkUrl: String? = null,
    val gifUrl: String? = null,
    val imageUris: List<String> = emptyList(),
    val embed: ChannelMessageEmbed? = null,
    val replyTo: String? = null,
    val reactionCount: Int = 0,
    val isDateDivider: Boolean = false,
    val dateDividerText: String? = null,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val isMine: Boolean = false,
    val isPinned: Boolean = false,
    val threadParentId: String? = null,
    val messageType: String = "text",
    val metadataJson: String = "{}",
    val reactionsJson: String = "{}"
)

data class ChannelTypingUser(
    val userId: String,
    val displayName: String,
    val avatarUrl: String? = null
)

data class ServerItem(
    val id: String,
    val name: String,
    val description: String = "",
    val memberCountText: String = "",
    val memberCount: Int = 1,
    val categoryText: String = "Community",
    val isVerified: Boolean = false,
    val badgeType: String = "verified", // "verified", "booster"
    val iconResName: String,
    val badgeCount: Int = 0,
    val hasUnread: Boolean = false,
    val bannerResName: String? = null,
    val isPreview: Boolean = false,
    val isPublic: Boolean = true,
    val boostCount: Int = 0,
    val boostGoalText: String? = null,
    val hasServerGuide: Boolean = true,
    val guideWelcomeMessage: String = "",
    val guideChecklistJson: String = "[]",
    val roleTagsJson: String = "[]",
    val inviteCode: String = "",
    val ownerId: String = "",
    val channels: List<ServerChannelItem> = emptyList()
)

data class ChannelsUiState(
    val viewMode: ChannelViewMode = ChannelViewMode.CHANNELS_HUB,
    val servers: List<ServerItem> = emptyList(),
    val joinedServers: List<ServerItem> = emptyList(),
    val discoverableServers: List<ServerItem> = emptyList(),
    val joinedServerIds: Set<String> = emptySet(),
    val isJoiningServer: Boolean = false,
    val loadingPreviewServerName: String? = null,
    val previewServer: ServerItem? = null,
    val selectedServerId: String = "",
    val selectedServer: ServerItem? = null,
    val selectedChannelId: String = "",
    val isRailCollapsed: Boolean = false,
    val activeUserName: String = "",
    val activeUserAvatar: String? = null,
    val activeUserStatus: String = "Online",
    /** Total unread across all joined channel threads (for hub / rail indicators). */
    val activeUserUnreadCount: Int = 0,
    /**
     * Unread outside the channel currently open in chat — used for the in-chat back badge.
     * Zero while not in [ChannelViewMode.CHANNEL_CHAT].
     */
    val otherChannelsUnreadCount: Int = 0,
    val activeChatServer: ServerItem? = null,
    val activeChatChannel: ServerChannelItem? = null,
    val studentProfile: StudentProfile? = null,
    val chatMessages: List<ChannelMessage> = emptyList(),
    /** Peers currently typing in the open channel (excludes self). */
    val activeChannelTypingUsers: List<ChannelTypingUser> = emptyList(),
    /** Green header line e.g. "Lincoln is typing…" */
    val activeChannelTypingLabel: String? = null,
    val isMediaDrawerOpen: Boolean = false,
    val activeMediaTab: String = "Photos",
    val activeChannel: AcademicChannel? = null,
    val feedbackMessage: String? = null,
    val activeChannelProfileTab: String = "Members",
    val isServerProfileDrawerOpen: Boolean = false,
    val isAddServerSelected: Boolean = false,
    val isCreateChannelSheetOpen: Boolean = false,
    val isRulesSheetOpen: Boolean = false,
    val isServerInviteSheetOpen: Boolean = false,
    val targetChannelCategory: String = "TEXT CHANNELS",
    val currentServerRules: List<ServerRule> = emptyList(),
    val currentServerInviteCode: String = "",
    val serverMembers: Map<String, List<ServerMemberItem>> = emptyMap(),
    val perServerProfiles: Map<String, PerServerProfile> = emptyMap(),
    val selectedMemberForProfile: ServerMemberItem? = null,
    val isEditServerProfileOpen: Boolean = false,
    val isEditServerSettingsOpen: Boolean = false,
    val isServerMembersSheetOpen: Boolean = false,
    val currentMemberFilterChannelId: String? = null,
    val currentUserRoleInSelectedServer: ServerRoleType = ServerRoleType.MEMBER,
    val isCurrentUserMutedInSelectedServer: Boolean = false,
    val activeServerMemberSettings: ServerMemberSettings = ServerMemberSettings(serverId = ""),
    val activeServerInvites: List<ServerInvite> = emptyList(),
    val activeServerBans: List<ServerBan> = emptyList(),
    val channelToEdit: ServerChannelItem? = null,
    val isServerGuideOpen: Boolean = false,
    val isChannelsAndRolesOpen: Boolean = false,
    val channelsAndRolesInitialTab: Int = 0,
    val activeThreadParent: ChannelMessage? = null,
    val isChannelSearchActive: Boolean = false,
    val channelSearchQuery: String = "",
    val channelSearchResults: List<ChannelMessage> = emptyList(),
    val isSearchingChannel: Boolean = false,
    val hasUserBoostedActiveServer: Boolean = false,
    val memberSearchQuery: String = "",
    val memberSearchResults: List<ServerMemberItem>? = null,
    val isSearchingMembers: Boolean = false,
    val voiceChannelState: VoiceChannelState = VoiceChannelState(),
    val isVoiceSheetOpen: Boolean = false
)

sealed interface ChannelsEvent {
    data class SelectServer(val serverId: String) : ChannelsEvent
    data class SelectChannel(val channelId: String) : ChannelsEvent
    data object ToggleRail : ChannelsEvent
    data class SearchChannels(val query: String) : ChannelsEvent
    data object AddServerClick : ChannelsEvent
    data class CreateServer(
        val name: String,
        val category: String = "Community",
        val description: String = "",
        val avatarResName: String = "server_gradient",
        val bannerResName: String? = null,
        val isPublic: Boolean = true,
        val starterChannels: List<Triple<String, String, String>>? = null,
        val onResult: ((Result<Unit>) -> Unit)? = null
    ) : ChannelsEvent
    data class JoinServerByInvite(val inviteCode: String) : ChannelsEvent
    data class PreviewCommunityServer(val serverName: String) : ChannelsEvent
    data object ExitServerPreview : ChannelsEvent
    data object JoinCurrentPreviewServer : ChannelsEvent
    data class OpenChannelChat(val channel: ServerChannelItem) : ChannelsEvent
    data object CloseChannelChat : ChannelsEvent
    data object OpenChannelProfile : ChannelsEvent
    data object CloseChannelProfile : ChannelsEvent
    data class SelectChannelProfileTab(val tabName: String) : ChannelsEvent
    data object ToggleServerProfileDrawer : ChannelsEvent
    data object OpenServerProfileDrawer : ChannelsEvent
    data object CloseServerProfileDrawer : ChannelsEvent
    data object ToggleMediaDrawer : ChannelsEvent
    data class SelectMediaTab(val tabName: String) : ChannelsEvent
    data class SendChannelMessage(
        val text: String,
        val gifUrl: String? = null,
        val imageUris: List<String> = emptyList()
    ) : ChannelsEvent
    /** Local composer typing heartbeat for channel members. */
    data class SetChannelTyping(val isTyping: Boolean) : ChannelsEvent
    /** Flush offline-queued channel messages to Supabase (mandatory remote sync). */
    data object FlushPendingChannelMessages : ChannelsEvent
    data class ToggleReaction(val messageId: String, val emoji: String = "🔥") : ChannelsEvent
    data object BackToPreviousMode : ChannelsEvent
    data class ShowFeedback(val message: String) : ChannelsEvent
    data class ClearFeedback(val message: String? = null) : ChannelsEvent
    data object ClearSelectedChannel : ChannelsEvent
    data class OpenCreateChannelSheet(val categoryName: String = "TEXT CHANNELS") : ChannelsEvent
    data object CloseCreateChannelSheet : ChannelsEvent
    data class CreateChannel(
        val serverId: String,
        val name: String,
        val categoryName: String = "TEXT CHANNELS",
        val channelType: String = "text",
        val topic: String = ""
    ) : ChannelsEvent
    data class OpenChannelSettings(val channel: ServerChannelItem) : ChannelsEvent
    data object CloseChannelSettings : ChannelsEvent
    data class UpdateChannelSettings(
        val serverId: String,
        val channelId: String,
        val name: String,
        val topic: String,
        val categoryName: String,
        val minWriteRole: String
    ) : ChannelsEvent
    data class DeleteChannel(val serverId: String, val channelId: String) : ChannelsEvent
    data object OpenRulesSheet : ChannelsEvent
    data object CloseRulesSheet : ChannelsEvent
    data class CreateServerRule(val serverId: String, val title: String, val description: String) : ChannelsEvent
    data class DeleteServerRule(val serverId: String, val ruleId: String) : ChannelsEvent
    data object OpenServerInviteSheet : ChannelsEvent
    data object CloseServerInviteSheet : ChannelsEvent
    data class CreateNewServerInvite(val serverId: String, val maxUses: Int = 0, val expiresInHours: Int = 168) : ChannelsEvent
    data class RevokeServerInvite(val serverId: String, val code: String) : ChannelsEvent
    data class OpenMemberProfile(val member: ServerMemberItem) : ChannelsEvent
    data object CloseMemberProfile : ChannelsEvent
    data class SendFriendRequest(val memberId: String) : ChannelsEvent
    data class CancelFriendRequest(val memberId: String) : ChannelsEvent
    data class AcceptFriendRequest(val memberId: String) : ChannelsEvent
    data class DeclineFriendRequest(val memberId: String) : ChannelsEvent
    data object OpenEditServerProfile : ChannelsEvent
    data object CloseEditServerProfile : ChannelsEvent
    data class SavePerServerProfile(
        val serverId: String,
        val nickname: String,
        val tag: String,
        val tagColorHex: Long
    ) : ChannelsEvent
    data object OpenEditServerSettings : ChannelsEvent
    data object CloseEditServerSettings : ChannelsEvent
    data class UpdateServerSettings(
        val serverId: String,
        val name: String,
        val category: String,
        val description: String,
        val avatarResName: String,
        val bannerResName: String? = null,
        val isPublic: Boolean = true
    ) : ChannelsEvent
    data class UpdateMemberRole(
        val serverId: String,
        val memberId: String,
        val newRole: ServerRoleType
    ) : ChannelsEvent
    data class KickMember(val serverId: String, val userId: String, val reason: String = "") : ChannelsEvent
    data class BanMember(val serverId: String, val userId: String, val reason: String = "", val durationHours: Int? = null) : ChannelsEvent
    data class UnbanMember(val serverId: String, val userId: String) : ChannelsEvent
    data class LoadServerBans(val serverId: String) : ChannelsEvent
    data class MuteMember(val serverId: String, val userId: String, val durationMinutes: Int) : ChannelsEvent
    data class TransferOwnership(val serverId: String, val newOwnerUserId: String) : ChannelsEvent
    data class OpenServerMembersSheet(val serverId: String, val channelId: String? = null) : ChannelsEvent
    data object CloseServerMembersSheet : ChannelsEvent
    data class SearchMembersRemote(val serverId: String, val query: String) : ChannelsEvent
    data class LoadMoreMembers(val serverId: String) : ChannelsEvent
    data class DeleteServer(val serverId: String) : ChannelsEvent
    data class LeaveServer(val serverId: String) : ChannelsEvent
    data class MarkAllChannelsRead(val serverId: String) : ChannelsEvent
    data class UpdateServerNotificationSetting(val serverId: String, val setting: String) : ChannelsEvent
    data class UpdateMemberSettings(val settings: ServerMemberSettings) : ChannelsEvent
    data class ToggleChannelMuted(val serverId: String, val channelId: String) : ChannelsEvent
    data class ToggleServerBoost(val serverId: String) : ChannelsEvent
    data class SubmitServerReport(val serverId: String, val reason: String, val details: String) : ChannelsEvent
    data object OpenServerGuide : ChannelsEvent
    data object CloseServerGuide : ChannelsEvent
    data class ToggleGuideStep(val serverId: String, val stepId: String) : ChannelsEvent
    data class SaveServerGuide(val serverId: String, val welcomeMessage: String, val checklistJson: String) : ChannelsEvent
    data class OpenChannelsAndRoles(val initialTab: Int = 0) : ChannelsEvent
    data object CloseChannelsAndRoles : ChannelsEvent
    data class ToggleSelfRoleTag(val serverId: String, val tag: String) : ChannelsEvent
    data class SaveServerRoleTags(val serverId: String, val roleTagsJson: String) : ChannelsEvent
    data class SetChannelSearchActive(val active: Boolean) : ChannelsEvent
    data class SearchChannelMessages(val channelId: String, val query: String) : ChannelsEvent
    data class TogglePinMessage(val messageId: String) : ChannelsEvent
    data class DeleteChannelMessage(val messageId: String) : ChannelsEvent
    data class OpenThread(val parentMessage: ChannelMessage) : ChannelsEvent
    data object CloseThread : ChannelsEvent
    data class SendThreadReply(val parentId: String, val text: String) : ChannelsEvent
    data class CreateChannelPoll(val question: String, val options: List<String>) : ChannelsEvent
    data class VoteChannelPoll(val messageId: String, val optionIndex: Int) : ChannelsEvent
    data class SendChannelFile(val context: android.content.Context, val uri: android.net.Uri) : ChannelsEvent
    data class SendCapturedCameraBitmap(val context: android.content.Context, val bitmap: android.graphics.Bitmap) : ChannelsEvent
    data class JoinVoiceChannel(val context: android.content.Context, val channel: ServerChannelItem) : ChannelsEvent
    data object LeaveVoiceChannel : ChannelsEvent
    data class ToggleVoiceMic(val context: android.content.Context) : ChannelsEvent
    data object ToggleVoiceSpeaker : ChannelsEvent
    data object CloseVoiceSheet : ChannelsEvent
}

class ChannelsViewModel(
    private val repository: AcademicChannelsRepository,
    private val serverRepository: ServerRepository? = null,
    private val studentProfileRepository: StudentProfileRepository = StudentProfileRepository(),
    private val channelChatRepository: ServerChannelChatRepository = ServerChannelChatRepository(),
    private val realtimeClient: SupabaseRealtimeClient = SupabaseRealtimeClient(),
    private val voiceChannelManager: VoiceChannelManager = VoiceChannelManager()
) : ViewModel() {

    constructor(
        repository: AcademicChannelsRepository,
        serverRepository: ServerRepository?,
        studentProfileRepository: StudentProfileRepository,
        serverChannelMessageDao: com.campus.network.core.database.dao.ServerChannelMessageDao
    ) : this(
        repository = repository,
        serverRepository = serverRepository,
        studentProfileRepository = studentProfileRepository,
        channelChatRepository = ServerChannelChatRepository(
            messageDao = serverChannelMessageDao
        )
    )

    private val _currentProfile = MutableStateFlow<StudentProfile?>(null)
    private var channelMessagePollJob: Job? = null
    private var channelTypingPollJob: Job? = null
    private var typingHeartbeatJob: Job? = null
    private val seenRemoteChannelMessageIds = mutableSetOf<String>()
    private val channelMessageWatermarks = mutableMapOf<String, Long>()
    private val _typingByChannelId = MutableStateFlow<Map<String, List<ChannelTypingUser>>>(emptyMap())
    private val _friendRelationships = MutableStateFlow<Map<String, com.campus.network.core.model.FriendRelationship>>(emptyMap())
    private val _previewServerId = MutableStateFlow<String?>(null)
    private val _joinedServerIds = MutableStateFlow<Set<String>>(emptySet())
    private val _isJoiningServer = MutableStateFlow(false)
    private val _loadingPreviewServerName = MutableStateFlow<String?>(null)

    private val _viewMode = MutableStateFlow(ChannelViewMode.CHANNELS_HUB)
    private val _selectedServerId = MutableStateFlow("")
    private val _selectedChannelId = MutableStateFlow("")
    private val _isRailCollapsed = MutableStateFlow(false)
    private val _serverSearchQuery = MutableStateFlow("")
    private val _isServerProfileDrawerOpen = MutableStateFlow(false)
    private val _isAddServerSelected = MutableStateFlow(false)
    private val _activeChatChannel = MutableStateFlow<ServerChannelItem?>(null)
    private val _isMediaDrawerOpen = MutableStateFlow(false)
    private val _activeMediaTab = MutableStateFlow("Photos")
    private val _channelProfileTab = MutableStateFlow("Members")
    private val _channelMessages = MutableStateFlow<Map<String, List<ChannelMessage>>>(emptyMap())
    // typingByChannelId declared above with poll jobs
    private val _selectedChannel = MutableStateFlow<AcademicChannel?>(null)
    private val _feedbackMessage = MutableStateFlow<String?>(null)
    private val _isCreateChannelSheetOpen = MutableStateFlow(false)
    private val _isRulesSheetOpen = MutableStateFlow(false)
    private val _isServerInviteSheetOpen = MutableStateFlow(false)
    private val _targetChannelCategory = MutableStateFlow("TEXT CHANNELS")
    private val _currentServerRules = MutableStateFlow<List<ServerRule>>(emptyList())
    private val _currentServerInviteCode = MutableStateFlow("")
    private val _serverMembers = MutableStateFlow<Map<String, List<ServerMemberItem>>>(emptyMap())
    private val _perServerProfiles = MutableStateFlow<Map<String, PerServerProfile>>(emptyMap())
    private val _selectedMemberForProfile = MutableStateFlow<ServerMemberItem?>(null)
    private val _isEditServerProfileOpen = MutableStateFlow(false)
    private val _isEditServerSettingsOpen = MutableStateFlow(false)
    private val _isServerMembersSheetOpen = MutableStateFlow(false)
    private val _currentMemberFilterChannelId = MutableStateFlow<String?>(null)
    private val _extras = MutableStateFlow(ChannelsExtrasState())
    private val cloudinaryUploader by lazy { CloudinaryUploader() }

    // Master Servers & Channels Catalog (Matching patriarch Layout & Campus Community)
    private val codesistencyChannels = emptyList<ServerChannelItem>()

    private val initialMasterServersList = emptyList<ServerItem>()

    private val _serversList = MutableStateFlow<List<ServerItem>>(emptyList())
    private var realtimeStarted = false

    init {
        _channelMessages.value = emptyMap()
        loadDefaultRules()
        seedDefaultServerMembers()
        viewModelScope.launch {
            var wasConnected = false
            realtimeClient.isConnected.collect { connected ->
                if (connected && !wasConnected) {
                    val activeId = _activeChatChannel.value?.id
                    if (!activeId.isNullOrBlank() && _viewMode.value == ChannelViewMode.CHANNEL_CHAT) {
                        pullChannelMessages(activeId, fullHistory = false)
                    }
                    refreshServers()
                }
                wasConnected = connected
            }
        }
        viewModelScope.launch {
            realtimeClient.changes.collect { change ->
                val payloadJson = change.recordJson ?: change.oldRecordJson ?: return@collect
                val obj = runCatching { JSONObject(payloadJson) }.getOrNull() ?: return@collect
                when (change.table) {
                    "campus_server_channel_messages" -> {
                        val channelId = obj.optString("channel_id", "").trim()
                        val msgId = obj.optString("id", "").trim()
                        if (channelId.isBlank()) return@collect
                        if (change.eventType == RealtimeEventType.DELETE && msgId.isNotBlank()) {
                            val current = _channelMessages.value[channelId].orEmpty()
                            if (current.any { it.id == msgId }) {
                                _channelMessages.value = _channelMessages.value + (channelId to current.filterNot { it.id == msgId })
                            }
                            return@collect
                        }
                        val isKnownChannel = _activeChatChannel.value?.id == channelId ||
                            _serversList.value.any { srv -> srv.channels.any { it.id == channelId } }
                        if (isKnownChannel) {
                            pullChannelMessages(channelId, fullHistory = false)
                        }
                    }
                    "campus_channel_typing" -> {
                        val channelId = obj.optString("channel_id", "").trim().takeIf { it.isNotBlank() }
                        val serverId = obj.optString("server_id", "").trim()
                        val focusId = _activeChatChannel.value?.id
                        if (channelId == focusId || (serverId.isNotBlank() && serverId == _selectedServerId.value)) {
                            refreshChannelTypingOnce(
                                serverId = serverId.ifBlank { _selectedServerId.value },
                                focusChannelId = if (_viewMode.value == ChannelViewMode.CHANNEL_CHAT) focusId else null
                            )
                        }
                    }
                    "servers", "server_boosts" -> {
                        serverRepository?.syncRemoteServers(sinceMs = 0L)
                    }
                    "server_channels" -> {
                        val srvId = obj.optString("server_id", "").trim()
                        if (srvId.isNotBlank() && (srvId == _selectedServerId.value || srvId == _previewServerId.value)) {
                            serverRepository?.syncRemoteChannels(srvId, sinceMs = 0L)
                        }
                    }
                    "server_rules" -> {
                        val srvId = obj.optString("server_id", "").trim()
                        if (srvId.isNotBlank() && (srvId == _selectedServerId.value || srvId == _previewServerId.value)) {
                            serverRepository?.syncRemoteRules(srvId, sinceMs = 0L)
                        }
                    }
                    "server_members" -> {
                        val srvId = obj.optString("server_id", "").trim()
                        val memberUserId = obj.optString("user_id", "").trim()
                        if (change.eventType == RealtimeEventType.DELETE &&
                            matchesCurrentUser(memberUserId) &&
                            srvId.isNotBlank()
                        ) {
                            _joinedServerIds.value = _joinedServerIds.value - srvId
                            if (_selectedServerId.value == srvId || _activeChatChannel.value?.id?.let { chId ->
                                    _serversList.value.find { it.id == srvId }?.channels?.any { it.id == chId }
                                } == true
                            ) {
                                stopChannelMessageStream()
                                _activeChatChannel.value = null
                                _viewMode.value = ChannelViewMode.CHANNELS_HUB
                                _feedbackMessage.value = "You were removed from this server"
                            }
                            refreshServers()
                        } else if (srvId.isNotBlank() && (srvId == _selectedServerId.value || srvId == _previewServerId.value)) {
                            serverRepository?.syncRemoteMembers(srvId, sinceMs = 0L)
                        }
                    }
                    "campus_user_presence" -> {
                        val srvId = _previewServerId.value ?: _selectedServerId.value
                        val uid = obj.optString("user_id", "").trim()
                        if (srvId.isNotBlank() && uid.isNotBlank() &&
                            _serverMembers.value[srvId].orEmpty().any { it.userId.equals(uid, ignoreCase = true) }
                        ) {
                            val online = obj.optBoolean("is_online", false)
                            _serverMembers.value = _serverMembers.value.mapValues { (sId, list) ->
                                if (sId != srvId) list else list.map { mem ->
                                    if (mem.userId.equals(uid, ignoreCase = true)) mem.copy(isOnline = online) else mem
                                }
                            }
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            studentProfileRepository.getProfile().collect { profile ->
                _currentProfile.value = profile
                val studentId = profile.studentId.ifBlank { profile.universityEmail }
                val fullName = studentProfileRepository.knownProfiles.value[studentId]
                    ?.fullName
                    ?.takeIf(String::isRealProfileDisplayName)
                    .orEmpty()
                val avatarUrl = profile.avatarUrl
                val handle = "@" + fullName.lowercase().replace(" ", "").filter { it.isLetterOrDigit() || it == '_' }
                if (studentId.isNotBlank() && fullName.isNotBlank()) {
                    serverRepository?.updateMemberProfileForUser(
                        userId = studentId,
                        displayName = fullName,
                        handle = handle,
                        avatarUrl = avatarUrl,
                        avatarResName = avatarUrl ?: ""
                    )
                }
            }
        }

        viewModelScope.launch {
            _currentProfile.collectLatest { profile ->
                val studentId = profile?.studentId?.ifBlank { profile.universityEmail }.orEmpty().trim()
                val email = profile?.universityEmail.orEmpty().trim().lowercase()
                val activeUserId = studentId.ifBlank { email }
                if (activeUserId.isNotBlank()) {
                    if (!realtimeStarted) {
                        realtimeStarted = true
                        realtimeClient.start(
                            listOf(
                                "campus_server_channel_messages",
                                "campus_channel_typing",
                                "servers",
                                "server_channels",
                                "server_members",
                                "server_rules",
                                "server_boosts",
                                "campus_user_presence"
                            )
                        )
                        flushPendingChannelMessages()
                    }
                    if (serverRepository != null) {
                        runCatching {
                            serverRepository.syncRemoteServers()
                            serverRepository.syncRemoteMemberships(studentId, email)
                        }
                        launch {
                            runCatching {
                                serverRepository.syncRemoteFriends(activeUserId, email)
                            }
                        }
                        launch {
                            serverRepository.getFriendsForUser(activeUserId).collect { friends ->
                                _friendRelationships.value = friends.associateBy { it.friendUserId }
                            }
                        }
                        serverRepository.getJoinedServerIds(studentId, email).collect { ids ->
                            _joinedServerIds.value = ids.toSet()
                        }
                    }
                }
            }
        }

        viewModelScope.launch {
            _friendRelationships.collect { fMap ->
                if (_serverMembers.value.isNotEmpty()) {
                    _serverMembers.value = _serverMembers.value.mapValues { (_, members) ->
                        members.map { mem ->
                            if (mem.isSelf) {
                                mem.copy(friendStatus = FriendRequestStatus.FRIENDS)
                            } else {
                                val rel = fMap[mem.userId] ?: fMap[mem.handle.removePrefix("@")]
                                val status = when (rel?.status) {
                                    com.campus.network.core.model.FriendStatus.FRIENDS -> FriendRequestStatus.FRIENDS
                                    com.campus.network.core.model.FriendStatus.PENDING_SENT -> FriendRequestStatus.REQUEST_SENT
                                    com.campus.network.core.model.FriendStatus.PENDING_RECEIVED -> FriendRequestStatus.REQUEST_RECEIVED
                                    else -> FriendRequestStatus.NONE
                                }
                                mem.copy(friendStatus = status)
                            }
                        }
                    }
                    _selectedMemberForProfile.value = _selectedMemberForProfile.value?.let { sel ->
                        val rel = fMap[sel.userId] ?: fMap[sel.handle.removePrefix("@")]
                        val status = when {
                            sel.isSelf -> FriendRequestStatus.FRIENDS
                            rel?.status == com.campus.network.core.model.FriendStatus.FRIENDS -> FriendRequestStatus.FRIENDS
                            rel?.status == com.campus.network.core.model.FriendStatus.PENDING_SENT -> FriendRequestStatus.REQUEST_SENT
                            rel?.status == com.campus.network.core.model.FriendStatus.PENDING_RECEIVED -> FriendRequestStatus.REQUEST_RECEIVED
                            else -> FriendRequestStatus.NONE
                        }
                        sel.copy(friendStatus = status)
                    }
                }
            }
        }

        if (serverRepository != null) {
            viewModelScope.launch {
                runCatching {
                    serverRepository.syncRemoteServers()
                }
            }
            viewModelScope.launch {
                serverRepository.getServers().collect { dbServers ->
                    val mapped = dbServers.map { srv ->
                        val existing = _serversList.value.find { it.id == srv.id }
                        ServerItem(
                            id = srv.id,
                            name = srv.name,
                            description = srv.description,
                            memberCountText = "${srv.memberCount} ${if (srv.memberCount == 1) "Member" else "Members"}",
                            memberCount = srv.memberCount,
                            categoryText = srv.category,
                            isVerified = srv.isVerified,
                            iconResName = srv.avatarResName,
                            bannerResName = srv.bannerResName,
                            isPublic = srv.isPublic,
                            boostCount = srv.boostCount,
                            boostGoalText = if (srv.boostCount > 0) "${srv.boostCount} Boosts (Level ${ServerRepository.boostLevelForCount(srv.boostCount)})" else null,
                            hasServerGuide = true,
                            guideWelcomeMessage = srv.guideWelcomeMessage,
                            guideChecklistJson = srv.guideChecklistJson,
                            roleTagsJson = srv.roleTagsJson,
                            inviteCode = srv.inviteCode,
                            ownerId = srv.ownerId,
                            channels = existing?.channels.orEmpty().ifEmpty {
                                listOf(
                                    ServerChannelItem(id = "ch_${srv.id}_rules", name = "rules", channelType = "rules", categoryName = "WELCOME", minWriteRole = "MODERATOR"),
                                    ServerChannelItem(id = "ch_${srv.id}_announcements", name = "announcements", channelType = "announcements", categoryName = "WELCOME", minWriteRole = "MODERATOR"),
                                    ServerChannelItem(id = "ch_${srv.id}_general", name = "general", channelType = "text", categoryName = "TEXT CHANNELS", minWriteRole = "MEMBER")
                                )
                            }
                        )
                    }
                    _serversList.value = mapped
                    val joinedOnes = mapped.filter {
                        _joinedServerIds.value.contains(it.id)
                    }
                    if (_selectedServerId.value.isEmpty() && joinedOnes.isNotEmpty()) {
                        _selectedServerId.value = joinedOnes.first().id
                        _selectedChannelId.value = joinedOnes.first().channels.firstOrNull()?.id ?: ""
                    }
                }
            }
            viewModelScope.launch {
                combine(_selectedServerId, _previewServerId) { sel, prev -> prev ?: sel }
                    .collectLatest { serverId ->
                        if (serverId.isNotEmpty()) {
                            runCatching {
                                serverRepository.syncRemoteChannels(serverId)
                            }
                            serverRepository.getChannelsForServer(serverId).collect { dbChannels ->
                                if (dbChannels.isNotEmpty()) {
                                    val mappedChannels = dbChannels.map { ch ->
                                        ServerChannelItem(
                                            id = ch.id,
                                            name = ch.name,
                                            channelType = when (ch.channelType) {
                                                ServerChannelType.RULES -> "rules"
                                                ServerChannelType.ANNOUNCEMENT -> "announcements"
                                                ServerChannelType.VOICE -> "voice"
                                                else -> "text"
                                            },
                                            categoryName = ch.categoryName,
                                            topic = ch.topic,
                                            minWriteRole = ch.minWriteRole,
                                            isUnread = ch.unreadCount > 0,
                                            unreadBadgeCount = ch.unreadCount
                                        )
                                    }.distinctBy { it.id }

                                    _serversList.value = _serversList.value.map { srv ->
                                        if (srv.id == serverId) {
                                            val openId = _activeChatChannel.value?.id
                                            // Don't resurrect unread for the channel the student is viewing
                                            val channels = mappedChannels.map { ch ->
                                                if (ch.id == openId) {
                                                    ch.copy(isUnread = false, unreadBadgeCount = 0)
                                                } else ch
                                            }
                                            val unreadSum = channels.sumOf { it.unreadBadgeCount }
                                            srv.copy(
                                                channels = channels,
                                                badgeCount = unreadSum,
                                                hasUnread = unreadSum > 0 || channels.any { it.isUnread }
                                            )
                                        } else srv
                                    }
                                }
                            }
                        }
                    }
            }
            viewModelScope.launch {
                combine(_selectedServerId, _previewServerId) { sel, prev -> prev ?: sel }
                    .collectLatest { serverId ->
                        if (serverId.isNotEmpty()) {
                            runCatching {
                                serverRepository.syncRemoteRules(serverId)
                            }
                            serverRepository.getRulesForServer(serverId).collect { rules ->
                                if (rules.isNotEmpty()) {
                                    _currentServerRules.value = rules
                                }
                            }
                        }
                    }
            }
            viewModelScope.launch {
                combine(_selectedServerId, _previewServerId) { sel, prev -> prev ?: sel }
                    .collectLatest { serverId ->
                        if (serverId.isNotEmpty()) {
                            runCatching {
                                serverRepository.syncRemoteMembers(serverId)
                            }
                            serverRepository.getMembersForServer(serverId).collect { dbMembers ->
                                run {
                                    val currentAvatar = _currentProfile.value?.avatarUrl
                                    val currentStudentId = _currentProfile.value?.studentId.orEmpty().trim()
                                    val currentEmail = _currentProfile.value?.universityEmail.orEmpty().trim().lowercase()
                                    val known = studentProfileRepository.knownProfiles.value
                                    val mapped = dbMembers.map { mem ->
                                        val cleanUserId = mem.userId.trim()
                                        val isSelf = (currentStudentId.isNotBlank() && cleanUserId.equals(currentStudentId, ignoreCase = true)) ||
                                                (currentEmail.isNotBlank() && cleanUserId.equals(currentEmail, ignoreCase = true))
                                        val matchedProfile = known[cleanUserId] ?: (if (cleanUserId.contains("@")) known[cleanUserId.lowercase()] else null)
                                        val resolvedName = matchedProfile?.fullName
                                            ?.takeIf(String::isRealProfileDisplayName)
                                            .orEmpty()
                                        val resolvedHandle = resolvedName
                                            .takeIf(String::isNotBlank)
                                            ?.let { "@" + it.lowercase().replace(" ", "").filter { char -> char.isLetterOrDigit() || char == '_' } }
                                            .orEmpty()

                                        val rawAvatar = if (isSelf && !currentAvatar.isNullOrBlank()) {
                                            currentAvatar
                                        } else if (matchedProfile?.avatarUrl != null) {
                                            matchedProfile.avatarUrl
                                        } else {
                                            mem.avatarUrl ?: mem.avatarResName
                                        }
                                        val isUrl = rawAvatar?.startsWith("http") == true || rawAvatar?.startsWith("content:") == true
                                        val fMap = _friendRelationships.value
                                        val rel = fMap[mem.userId] ?: fMap[resolvedHandle.removePrefix("@")]
                                        val resolvedFriendStatus = when {
                                            isSelf -> FriendRequestStatus.FRIENDS
                                            rel?.status == com.campus.network.core.model.FriendStatus.FRIENDS -> FriendRequestStatus.FRIENDS
                                            rel?.status == com.campus.network.core.model.FriendStatus.PENDING_SENT -> FriendRequestStatus.REQUEST_SENT
                                            rel?.status == com.campus.network.core.model.FriendStatus.PENDING_RECEIVED -> FriendRequestStatus.REQUEST_RECEIVED
                                            else -> FriendRequestStatus.NONE
                                        }

                                        ServerMemberItem(
                                            id = "mem_${mem.userId}_$serverId",
                                            serverId = serverId,
                                            userId = mem.userId,
                                            name = resolvedName,
                                            handle = resolvedHandle,
                                            avatarResName = if (isUrl) null else rawAvatar,
                                            avatarUrl = if (isUrl) rawAvatar else null,
                                            serverNickname = resolvedName,
                                            serverTag = if (mem.role == com.campus.network.core.model.ServerMemberRole.OWNER) "OWNER" else "MEMBER",
                                            serverTagColorHex = mem.roleColorHex,
                                            role = ServerMemberRole(
                                                name = mem.roleTitle,
                                                roleType = when (mem.role) {
                                                    com.campus.network.core.model.ServerMemberRole.OWNER -> ServerRoleType.OWNER
                                                    com.campus.network.core.model.ServerMemberRole.ADMIN -> ServerRoleType.ADMIN
                                                    com.campus.network.core.model.ServerMemberRole.MODERATOR -> ServerRoleType.MODERATOR
                                                    com.campus.network.core.model.ServerMemberRole.CONTRIBUTOR -> ServerRoleType.CONTRIBUTOR
                                                    else -> ServerRoleType.MEMBER
                                                },
                                                colorHex = mem.roleColorHex,
                                                isOwner = mem.role == com.campus.network.core.model.ServerMemberRole.OWNER
                                            ),
                                            isOnline = mem.isOnline,
                                            mutedUntilEpochMs = mem.mutedUntilEpochMs,
                                            joinedAtEpochMs = mem.joinedAtEpochMs,
                                            joinedDate = "Joined " + java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault()).format(java.util.Date(mem.joinedAtEpochMs)),
                                            bio = mem.customStatus ?: "Campus peer & server member.",
                                            friendStatus = resolvedFriendStatus,
                                            isSelf = isSelf
                                        )
                                    }
                                    _serverMembers.value = _serverMembers.value + (serverId to mapped)
                                }
                            }
                        }
                    }
            }
            // Persist & observe member settings per active server
            viewModelScope.launch {
                combine(_selectedServerId, _previewServerId, _currentProfile) { sel, prev, prof ->
                    Triple(prev ?: sel, prof?.stableUserId().orEmpty(), sel)
                }.collectLatest { (serverId, userId, _) ->
                    if (serverId.isNotEmpty()) {
                        if (userId.isNotBlank()) {
                            runCatching { serverRepository.syncMemberSettings(serverId, userId) }
                        }
                        serverRepository.observeMemberSettings(serverId).collect { dbSettings ->
                            if (dbSettings != null) {
                                _extras.update { ex ->
                                    ex.copy(settingsByServer = ex.settingsByServer + (serverId to dbSettings))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun loadDefaultRules() {
        _currentServerRules.value = emptyList()
    }

    private fun seedDefaultServerMembers() {
        _perServerProfiles.value = emptyMap()
        _serverMembers.value = emptyMap()
    }

    val uiState: StateFlow<ChannelsUiState> = combine(
        combine(
            combine(_viewMode, _selectedServerId, _selectedChannelId) { vm, sId, cId -> Triple(vm, sId, cId) },
            combine(_isRailCollapsed, _serverSearchQuery) { rc, sq -> Pair(rc, sq) },
            _isServerProfileDrawerOpen,
            _isAddServerSelected,
            combine(_currentProfile, _previewServerId, _joinedServerIds, _isJoiningServer, _loadingPreviewServerName) { p, prev, joined, isJoining, loadingPrev ->
                ServerJoinSlice(p, prev, joined, isJoining, loadingPrev)
            }
        ) { t, railAndQuery, isProfileDrawerOpen, isAddServerSelected, joinSlice ->
            ServerStateSlice1(
                viewMode = t.first,
                selectedServerId = t.second,
                selectedChannelId = t.third,
                isRailCollapsed = railAndQuery.first,
                serverSearchQuery = railAndQuery.second,
                isServerProfileDrawerOpen = isProfileDrawerOpen,
                isAddServerSelected = isAddServerSelected,
                studentProfile = joinSlice.studentProfile,
                previewServerId = joinSlice.previewServerId,
                joinedServerIds = joinSlice.joinedServerIds,
                isJoiningServer = joinSlice.isJoiningServer,
                loadingPreviewServerName = joinSlice.loadingPreviewServerName
            )
        },
        combine(
            combine(
                _activeChatChannel,
                _isMediaDrawerOpen,
                _activeMediaTab,
                _channelMessages,
                _channelProfileTab
            ) { cChan, drawerOpen, mTab, cMsgs, cpTab ->
                Quintuple(cChan, drawerOpen, mTab, cMsgs, cpTab)
            },
            _typingByChannelId
        ) { quint, typingMap ->
            ServerStateSlice2(
                activeChatChannel = quint.first,
                isMediaDrawerOpen = quint.second,
                activeMediaTab = quint.third,
                channelMessages = quint.fourth,
                channelProfileTab = quint.fifth,
                typingByChannelId = typingMap
            )
        },
        _feedbackMessage,
        combine(
            _serverMembers,
            _perServerProfiles,
            _selectedMemberForProfile,
            _isEditServerProfileOpen,
            _isServerMembersSheetOpen
        ) { members, profiles, selMember, editOpen, membersSheetOpen ->
            ServerMemberSlice(members, profiles, selMember, editOpen, membersSheetOpen, _currentMemberFilterChannelId.value)
        },
        combine(
            combine(
                _isCreateChannelSheetOpen,
                _isRulesSheetOpen,
                _isServerInviteSheetOpen,
                _isEditServerSettingsOpen,
                _targetChannelCategory
            ) { chOpen, rulesOpen, inviteOpen, settingsOpen, cat ->
                ServerManagementFlags(chOpen, rulesOpen, inviteOpen, settingsOpen, cat)
            },
            _currentServerRules,
            _currentServerInviteCode,
            _serversList,
            combine(_extras, voiceChannelManager.state) { ex, vs -> ex to vs }
        ) { flags, rules, inviteCode, currentServers, extrasAndVoice ->
            Triple(
                ServerManagementSlice(
                    flags.isCreateChannelSheetOpen,
                    flags.isRulesSheetOpen,
                    flags.isServerInviteSheetOpen,
                    flags.isEditServerSettingsOpen,
                    flags.targetChannelCategory,
                    rules,
                    inviteCode
                ),
                currentServers,
                extrasAndVoice
            )
        }
    ) { slice1, slice2, feedback, memberSlice, mgmtTriple ->
        val mgmtSlice = mgmtTriple.first
        val currentServers = mgmtTriple.second
        val extras = mgmtTriple.third.first
        val voiceState = mgmtTriple.third.second

        val allServers = currentServers
        val profile = slice1.studentProfile?.copy(fullName = currentSupabaseProfileName().orEmpty())
        val currentUserId = profile?.studentId?.ifBlank { profile.universityEmail }.orEmpty().trim()
        val currentEmail = profile?.universityEmail.orEmpty().trim().lowercase()

        val typingMap = slice2.typingByChannelId
        val myStableId = profile?.stableUserId().orEmpty()
        val joinedServersList = allServers.filter { srv ->
            slice1.joinedServerIds.contains(srv.id)
        }.map { srv ->
            val channelsWithTyping = srv.channels.map { ch ->
                val typers = typingMap[ch.id].orEmpty()
                    .filter { !it.userId.equals(myStableId, ignoreCase = true) }
                ch.copy(typingLabel = formatTypingLabel(typers))
            }
            val unreadSum = channelsWithTyping.sumOf {
                it.unreadBadgeCount.coerceAtLeast(if (it.isUnread) 1 else 0)
            }
            srv.copy(
                isPreview = false,
                channels = channelsWithTyping,
                badgeCount = unreadSum,
                hasUnread = unreadSum > 0
            )
        }

        val previewServerItem = slice1.previewServerId?.let { pId ->
            allServers.find { it.id == pId }?.copy(isPreview = true)
        }

        val currentServer = if (previewServerItem != null) {
            previewServerItem
        } else {
            joinedServersList.find { it.id == slice1.selectedServerId }
                ?: joinedServersList.firstOrNull()
        }

        val selectedId = currentServer?.id.orEmpty()
        val selectedSettings = extras.settingsByServer[selectedId] ?: ServerMemberSettings(serverId = selectedId)
        val filteredChannels = currentServer?.channels?.filter { channel ->
            val matchesQuery = slice1.serverSearchQuery.isBlank() ||
                channel.name.contains(slice1.serverSearchQuery, ignoreCase = true)
            val isMuted = channel.id in selectedSettings.mutedChannelIds
            matchesQuery && (!selectedSettings.hideMutedChannels || !isMuted)
        }?.map { channel ->
            channel.copy(isSelected = (channel.id == slice1.selectedChannelId))
        } ?: emptyList()

        val enrichedServer = currentServer?.copy(channels = filteredChannels)

        // Resolve caller role in selected server consistently (ownerId OR ServerMember row)
        val selectedMembers = memberSlice.serverMembers[selectedId].orEmpty()
        val selfMember = selectedMembers.firstOrNull { mem ->
            mem.isSelf ||
                (currentUserId.isNotBlank() && mem.userId.equals(currentUserId, ignoreCase = true)) ||
                (currentEmail.isNotBlank() && mem.userId.equals(currentEmail, ignoreCase = true))
        }
        val isServerOwner = currentServer != null && (
            (currentUserId.isNotBlank() && currentServer.ownerId.equals(currentUserId, ignoreCase = true)) ||
                (currentEmail.isNotBlank() && currentServer.ownerId.equals(currentEmail, ignoreCase = true))
            )
        val currentUserRole = when {
            isServerOwner -> ServerRoleType.OWNER
            selfMember != null -> selfMember.role.roleType
            else -> ServerRoleType.MEMBER
        }
        val nowMs = System.currentTimeMillis()
        val isSelfMuted = selfMember?.mutedUntilEpochMs?.let { it > nowMs } == true

        // Resolve active chat channel and its messages (keep current channel even if matched only in full list)
        val activeChannel = slice2.activeChatChannel
            ?: currentServer?.channels?.find { it.id == slice1.selectedChannelId }
            ?: filteredChannels.firstOrNull()
        val currentMessages = activeChannel?.let { slice2.channelMessages[it.id] } ?: emptyList()
        val activeTypers = activeChannel?.id?.let { chId ->
            typingMap[chId].orEmpty().filter { !it.userId.equals(myStableId, ignoreCase = true) }
        }.orEmpty()

        val resolvedName = profile?.fullName?.takeIf(String::isRealProfileDisplayName).orEmpty()
        val resolvedAvatar = profile?.avatarUrl

        val allJoinedIds = slice1.joinedServerIds + joinedServersList.map { it.id }.toSet()

        ChannelsUiState(
            viewMode = slice1.viewMode,
            servers = joinedServersList,
            joinedServers = joinedServersList,
            discoverableServers = allServers,
            joinedServerIds = allJoinedIds,
            isJoiningServer = slice1.isJoiningServer,
            loadingPreviewServerName = slice1.loadingPreviewServerName,
            previewServer = previewServerItem,
            selectedServerId = selectedId,
            selectedServer = enrichedServer,
            selectedChannelId = slice1.selectedChannelId,
            isRailCollapsed = slice1.isRailCollapsed,
            activeUserName = resolvedName,
            activeUserAvatar = resolvedAvatar,
            studentProfile = profile,
            activeUserStatus = "Online",
            activeUserUnreadCount = joinedServersList.sumOf { srv ->
                srv.channels.sumOf { ch -> ch.unreadBadgeCount.coerceAtLeast(if (ch.isUnread) 1 else 0) }
            },
            otherChannelsUnreadCount = if (slice1.viewMode == ChannelViewMode.CHANNEL_CHAT) {
                val openId = activeChannel?.id
                joinedServersList.sumOf { srv ->
                    srv.channels
                        .filter { it.id != openId }
                        .sumOf { ch -> ch.unreadBadgeCount.coerceAtLeast(if (ch.isUnread) 1 else 0) }
                }
            } else {
                0
            },
            activeChatServer = currentServer,
            activeChatChannel = activeChannel,
            chatMessages = currentMessages,
            activeChannelTypingUsers = activeTypers,
            activeChannelTypingLabel = formatTypingLabel(activeTypers),
            isMediaDrawerOpen = slice2.isMediaDrawerOpen,
            activeMediaTab = slice2.activeMediaTab,
            activeChannelProfileTab = slice2.channelProfileTab,
            isServerProfileDrawerOpen = slice1.isServerProfileDrawerOpen,
            isAddServerSelected = slice1.isAddServerSelected,
            isCreateChannelSheetOpen = mgmtSlice.isCreateChannelSheetOpen,
            isRulesSheetOpen = mgmtSlice.isRulesSheetOpen,
            isServerInviteSheetOpen = mgmtSlice.isServerInviteSheetOpen,
            isEditServerSettingsOpen = mgmtSlice.isEditServerSettingsOpen,
            targetChannelCategory = mgmtSlice.targetChannelCategory,
            currentServerRules = mgmtSlice.currentServerRules,
            currentServerInviteCode = mgmtSlice.currentServerInviteCode.ifBlank { currentServer?.inviteCode.orEmpty() },
            serverMembers = memberSlice.serverMembers,
            perServerProfiles = memberSlice.perServerProfiles,
            selectedMemberForProfile = memberSlice.selectedMember,
            isEditServerProfileOpen = memberSlice.isEditServerProfileOpen,
            isServerMembersSheetOpen = memberSlice.isServerMembersSheetOpen,
            currentMemberFilterChannelId = memberSlice.filterChannelId,
            feedbackMessage = feedback,
            currentUserRoleInSelectedServer = currentUserRole,
            isCurrentUserMutedInSelectedServer = isSelfMuted,
            activeServerMemberSettings = selectedSettings,
            activeServerInvites = extras.invitesByServer[selectedId].orEmpty(),
            activeServerBans = extras.bansByServer[selectedId].orEmpty(),
            channelToEdit = extras.channelToEdit,
            isServerGuideOpen = extras.isServerGuideOpen,
            isChannelsAndRolesOpen = extras.isChannelsAndRolesOpen,
            channelsAndRolesInitialTab = extras.channelsAndRolesInitialTab,
            activeThreadParent = extras.activeThreadParent,
            isChannelSearchActive = extras.isChannelSearchActive,
            channelSearchQuery = extras.channelSearchQuery,
            channelSearchResults = extras.channelSearchResults,
            isSearchingChannel = extras.isSearchingChannel,
            hasUserBoostedActiveServer = extras.hasUserBoostedByServer[selectedId] == true,
            memberSearchQuery = extras.memberSearchQuery,
            memberSearchResults = extras.memberSearchResults,
            isSearchingMembers = extras.isSearchingMembers,
            voiceChannelState = voiceState,
            isVoiceSheetOpen = extras.isVoiceSheetOpen
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ChannelsUiState(
            servers = initialMasterServersList,
            selectedServer = initialMasterServersList.firstOrNull()
        )
    )

    fun clearSession() {
        viewModelScope.launch { voiceChannelManager.leaveVoiceChannel() }
        _joinedServerIds.value = emptySet()
        _selectedServerId.value = ""
        _selectedChannelId.value = ""
        _previewServerId.value = null
        _serverMembers.value = emptyMap()
        _currentServerRules.value = emptyList()
        _currentServerInviteCode.value = ""
        _activeChatChannel.value = null
        _extras.value = ChannelsExtrasState()
        _viewMode.value = ChannelViewMode.CHANNELS_HUB
    }

    fun refreshServers() {
        val prof = _currentProfile.value ?: studentProfileRepository.studentProfile.value
        val studentId = prof?.studentId?.ifBlank { prof.universityEmail }.orEmpty().trim()
        val email = prof?.universityEmail.orEmpty().trim().lowercase()
        viewModelScope.launch {
            serverRepository?.let { repo ->
                runCatching {
                    repo.syncRemoteServers()
                    if (studentId.isNotBlank() || email.isNotBlank()) {
                        repo.syncRemoteMemberships(studentId, email)
                    }
                    val currentId = _previewServerId.value ?: _selectedServerId.value
                    if (currentId.isNotBlank()) {
                        repo.syncRemoteMembers(currentId)
                    }
                }
            }
        }
    }

    fun onEvent(event: ChannelsEvent) {
        when (event) {
            is ChannelsEvent.SelectServer -> {
                _previewServerId.value = null
                _isAddServerSelected.value = false
                _selectedServerId.value = event.serverId
                val server = _serversList.value.find { it.id == event.serverId }
                    ?: initialMasterServersList.find { it.id == event.serverId }
                server?.channels?.firstOrNull()?.let {
                    _selectedChannelId.value = it.id
                }
                // Hub-level typing poll so channel thread list shows "X is typing…"
                if (_viewMode.value != ChannelViewMode.CHANNEL_CHAT) {
                    startTypingPresencePoll(serverId = event.serverId, focusChannelId = null)
                }
            }
            is ChannelsEvent.SelectChannel -> {
                _selectedChannelId.value = event.channelId
            }
            is ChannelsEvent.OpenChannelChat -> {
                if (_previewServerId.value != null) {
                    _feedbackMessage.value = "Join this server to chat in #${event.channel.name}!"
                    return
                }
                _activeChatChannel.value = event.channel
                _selectedChannelId.value = event.channel.id
                _isMediaDrawerOpen.value = false
                _viewMode.value = ChannelViewMode.CHANNEL_CHAT
                // Clear unread for the channel the student just opened
                _serversList.value = _serversList.value.map { server ->
                    server.copy(
                        channels = server.channels.map { ch ->
                            if (ch.id == event.channel.id) {
                                ch.copy(isUnread = false, unreadBadgeCount = 0)
                            } else ch
                        },
                        badgeCount = server.channels
                            .filter { it.id != event.channel.id }
                            .sumOf { it.unreadBadgeCount.coerceAtLeast(if (it.isUnread) 1 else 0) },
                        hasUnread = server.channels.any { it.id != event.channel.id && (it.isUnread || it.unreadBadgeCount > 0) }
                    )
                }
                viewModelScope.launch {
                    serverRepository?.markChannelRead(event.channel.id, _selectedServerId.value.takeIf { it.isNotBlank() })
                    // Hydrate from Room first so history survives logout / process death
                    hydrateChannelMessagesFromLocal(event.channel.id)
                }
                _extras.update { it.copy(isChannelSearchActive = false, channelSearchQuery = "", channelSearchResults = emptyList()) }
                realtimeClient.start(
                    listOf(
                        "campus_server_channel_messages",
                        "campus_channel_typing",
                        "servers",
                        "server_channels",
                        "server_members",
                        "server_rules",
                        "server_boosts",
                        "campus_user_presence"
                    )
                )
                startChannelMessageStream(event.channel.id)
                startTypingPresencePoll(serverId = _selectedServerId.value, focusChannelId = event.channel.id)
                flushPendingChannelMessages()
            }
            is ChannelsEvent.CloseChannelChat -> {
                publishTyping(false)
                stopChannelMessageStream()
                _viewMode.value = ChannelViewMode.CHANNELS_HUB
                _isMediaDrawerOpen.value = false
                // Keep light typing poll for channel thread list indicators
                startTypingPresencePoll(serverId = _selectedServerId.value, focusChannelId = null)
            }
            is ChannelsEvent.OpenChannelProfile -> {
                _viewMode.value = ChannelViewMode.CHANNEL_PROFILE
            }
            is ChannelsEvent.CloseChannelProfile -> {
                _viewMode.value = ChannelViewMode.CHANNEL_CHAT
            }
            is ChannelsEvent.SelectChannelProfileTab -> {
                _channelProfileTab.value = event.tabName
            }
            is ChannelsEvent.ToggleServerProfileDrawer -> {
                _isServerProfileDrawerOpen.value = !_isServerProfileDrawerOpen.value
            }
            is ChannelsEvent.OpenServerProfileDrawer -> {
                _isServerProfileDrawerOpen.value = true
                val srvId = _previewServerId.value ?: _selectedServerId.value
                if (srvId.isNotBlank()) {
                    viewModelScope.launch {
                        serverRepository?.syncRemoteMembers(srvId)
                    }
                }
            }
            is ChannelsEvent.CloseServerProfileDrawer -> {
                _isServerProfileDrawerOpen.value = false
            }
            is ChannelsEvent.ToggleMediaDrawer -> {
                _isMediaDrawerOpen.value = !_isMediaDrawerOpen.value
            }
            is ChannelsEvent.SelectMediaTab -> {
                _activeMediaTab.value = event.tabName
            }
            is ChannelsEvent.SendChannelMessage -> {
                val activeChan = _activeChatChannel.value
                    ?: _serversList.value.find { it.id == _selectedServerId.value }?.channels?.find { it.id == _selectedChannelId.value }
                    ?: return
                val profile = _currentProfile.value
                val authorId = profile?.stableUserId().orEmpty()
                if (authorId.isBlank()) {
                    _feedbackMessage.value = "Sign in to send channel messages"
                    return
                }
                val author = currentSupabaseProfileName().orEmpty()
                if (author.isBlank()) {
                    _feedbackMessage.value = "A Supabase profile name is required to send channel messages"
                    return
                }
                val avatar = profile?.avatarUrl
                val now = System.currentTimeMillis()
                val msgId = "cmsg_${java.util.UUID.randomUUID()}"
                val newMessage = ChannelMessage(
                    id = msgId,
                    authorName = author,
                    authorId = authorId,
                    authorColorHex = 0xFF003B68,
                    authorAvatarRes = avatar,
                    timestamp = "Today at " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(now)),
                    text = event.text,
                    gifUrl = event.gifUrl,
                    imageUris = event.imageUris,
                    timestampEpochMs = now,
                    isMine = true
                )
                val currentList = _channelMessages.value[activeChan.id] ?: emptyList()
                _channelMessages.value = _channelMessages.value + (activeChan.id to (currentList + newMessage))
                seenRemoteChannelMessageIds.add(msgId)
                channelMessageWatermarks[activeChan.id] =
                    maxOf(channelMessageWatermarks[activeChan.id] ?: 0L, now)
                // Stop local typing once a message is sent
                publishTyping(false)
                val serverId = _selectedServerId.value
                viewModelScope.launch {
                    // Always persist locally first (offline cache). Remote sync is mandatory when online.
                    channelChatRepository.upsertLocalPending(
                        serverId = serverId,
                        channelId = activeChan.id,
                        senderId = authorId,
                        senderName = author,
                        senderAvatarUrl = avatar,
                        text = event.text,
                        gifUrl = event.gifUrl,
                        imageUrls = event.imageUris,
                        messageId = msgId,
                        timestampEpochMs = now,
                        isMine = true
                    )
                    val remote = channelChatRepository.sendMessage(
                        serverId = serverId,
                        channelId = activeChan.id,
                        senderId = authorId,
                        senderAvatarUrl = avatar,
                        text = event.text,
                        gifUrl = event.gifUrl,
                        imageUrls = event.imageUris,
                        messageId = msgId,
                        timestampEpochMs = now
                    )
                    if (remote.isSuccess) {
                        channelChatRepository.markDelivered(msgId)
                    } else {
                        // Be honest about what happened: distinguish offline-queued (kept for
                        // retry) from transport errors (kept for retry) from real rejections.
                        val failure = remote.exceptionOrNull()
                        _feedbackMessage.value = when (failure) {
                            is com.campus.network.core.network.PostgrestHttpException ->
                                if (failure.isTransient) {
                                    "Server trouble — message saved and will retry automatically"
                                } else {
                                    channelChatRepository.markMessageFailed(msgId)
                                    "Couldn't send — the server rejected this message"
                                }
                            is java.io.IOException -> "Saved offline — will sync when you're back online"
                            else -> "Message saved — will retry when the connection is stable"
                        }
                    }
                }
            }
            is ChannelsEvent.SetChannelTyping -> {
                publishTyping(event.isTyping)
            }
            is ChannelsEvent.FlushPendingChannelMessages -> {
                flushPendingChannelMessages()
            }
            is ChannelsEvent.ToggleReaction -> {
                val activeChan = _activeChatChannel.value ?: return
                val currentList = _channelMessages.value[activeChan.id] ?: emptyList()
                val target = currentList.find { it.id == event.messageId } ?: return
                val prevReactions = target.reactionsJson
                val prevCount = target.reactionCount
                // Optimistic toggle
                val uidKey = _currentProfile.value?.stableUserId().orEmpty().ifBlank { "me" }
                val optimisticObj = runCatching { JSONObject(prevReactions.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                val arr = optimisticObj.optJSONArray(event.emoji) ?: JSONArray()
                val nextArr = JSONArray()
                var existed = false
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v == uidKey) existed = true else nextArr.put(v)
                }
                if (!existed) nextArr.put(uidKey)
                if (nextArr.length() == 0) optimisticObj.remove(event.emoji) else optimisticObj.put(event.emoji, nextArr)
                val optimisticJson = optimisticObj.toString()
                val optimisticCount = ServerChannelChatRepository.countReactionTotal(optimisticJson)
                _channelMessages.value = _channelMessages.value + (
                    activeChan.id to currentList.map { msg ->
                        if (msg.id == event.messageId) msg.copy(reactionsJson = optimisticJson, reactionCount = optimisticCount) else msg
                    }
                    )
                viewModelScope.launch {
                    val res = channelChatRepository.toggleReaction(event.messageId, event.emoji)
                    res.onSuccess { (serverReactionsJson, serverCount) ->
                        val latest = _channelMessages.value[activeChan.id].orEmpty()
                        _channelMessages.value = _channelMessages.value + (
                            activeChan.id to latest.map { m ->
                                if (m.id == event.messageId) m.copy(reactionsJson = serverReactionsJson, reactionCount = serverCount) else m
                            }
                            )
                    }.onFailure {
                        val latest = _channelMessages.value[activeChan.id].orEmpty()
                        _channelMessages.value = _channelMessages.value + (
                            activeChan.id to latest.map { m ->
                                if (m.id == event.messageId) m.copy(reactionsJson = prevReactions, reactionCount = prevCount) else m
                            }
                            )
                        _feedbackMessage.value = "Could not save reaction"
                    }
                }
            }
            is ChannelsEvent.ToggleRail -> {
                _isRailCollapsed.value = !_isRailCollapsed.value
            }
            is ChannelsEvent.SearchChannels -> {
                _serverSearchQuery.value = event.query
            }
            is ChannelsEvent.AddServerClick -> {
                _previewServerId.value = null
                _isAddServerSelected.value = true
                _feedbackMessage.value = null
            }
            is ChannelsEvent.CreateServer -> {
                _isAddServerSelected.value = false
                val newId = "srv_custom_${System.currentTimeMillis()}"
                val cleanAvatar = if (event.avatarResName.isNotBlank()) event.avatarResName else "server_gradient"
                val defaultChannels = listOf(
                    ServerChannelItem(id = "ch_${newId}_rules", name = "rules", channelType = "rules", categoryName = "WELCOME", isUnread = false),
                    ServerChannelItem(id = "ch_${newId}_announcements", name = "announcements", channelType = "announcements", categoryName = "WELCOME", isUnread = false),
                    ServerChannelItem(id = "ch_${newId}_general", name = "general", channelType = "text", categoryName = "TEXT CHANNELS", isUnread = false)
                )
                val prof = _currentProfile.value ?: studentProfileRepository.studentProfile.value
                val author = currentSupabaseProfileName().orEmpty()
                val authorId = prof?.stableUserId().orEmpty()
                if (author.isBlank() || authorId.isBlank()) {
                    _feedbackMessage.value = "A Supabase profile is required to create a server"
                    return
                }
                val authorAvatar = prof?.avatarUrl
                val authorHandle = "@" + author.lowercase().replace(" ", "").filter { it.isLetterOrDigit() || it == '_' }
                val customChannels = event.starterChannels?.mapIndexed { idx, (cName, cCat, cType) ->
                    ServerChannelItem(
                        id = "ch_${newId}_${cName.lowercase()}",
                        name = cName.lowercase(),
                        channelType = cType.lowercase(),
                        categoryName = cCat,
                        minWriteRole = if (cType.lowercase() in listOf("rules", "announcements")) "MODERATOR" else "MEMBER"
                    )
                }.orEmpty()
                val newServer = ServerItem(
                    id = newId,
                    name = event.name,
                    description = event.description,
                    memberCountText = "1 Member",
                    memberCount = 1,
                    ownerId = authorId,
                    categoryText = event.category,
                    isVerified = false,
                    iconResName = cleanAvatar,
                    bannerResName = event.bannerResName,
                    isPublic = event.isPublic,
                    hasServerGuide = true,
                    badgeCount = 0,
                    hasUnread = false,
                    channels = (defaultChannels + customChannels).distinctBy { it.name }
                )
                val newMember = ServerMemberItem(
                    id = "mem_${authorId}_$newId",
                    serverId = newId,
                    name = author,
                    handle = authorHandle,
                    avatarResName = if (authorAvatar?.startsWith("http") == true || authorAvatar?.startsWith("content:") == true) null else authorAvatar,
                    avatarUrl = if (authorAvatar?.startsWith("http") == true || authorAvatar?.startsWith("content:") == true) authorAvatar else null,
                    serverNickname = author,
                    serverTag = "OWNER",
                    serverTagColorHex = 0xFFEAB308,
                    role = ServerMemberRole("Server Owner", ServerRoleType.OWNER, 0xFFEAB308, isOwner = true),
                    isOnline = true,
                    joinedDate = "Joined Just Now",
                    bio = "Server Founder & Owner.",
                    friendStatus = FriendRequestStatus.NONE,
                    isSelf = true
                )

                _feedbackMessage.value = "Creating server ${event.name} on cloud..."

                serverRepository?.let { repo ->
                    viewModelScope.launch {
                        val result = repo.createServer(
                            name = event.name,
                            category = event.category,
                            description = event.description,
                            avatarResName = cleanAvatar,
                            bannerResName = event.bannerResName,
                            customServerId = newId,
                            ownerId = authorId,
                            ownerAvatarUrl = authorAvatar,
                            isPublic = event.isPublic,
                            starterChannels = event.starterChannels
                        )
                        result.onSuccess {
                            _serversList.value = (_serversList.value + newServer).distinctBy { it.id }
                            _joinedServerIds.value = _joinedServerIds.value + newId
                            _selectedServerId.value = newId
                            _selectedChannelId.value = "ch_${newId}_general"
                            _previewServerId.value = null
                            _serverMembers.value = _serverMembers.value + (newId to listOf(newMember))
                            _perServerProfiles.value = _perServerProfiles.value + (newId to PerServerProfile(newId, author, "OWNER", 0xFFEAB308, "Server Owner"))
                            _feedbackMessage.value = "Created server ${event.name}!"
                            event.onResult?.invoke(Result.success(Unit))
                        }.onFailure { err ->
                            _feedbackMessage.value = "Failed to create server on cloud: ${err.localizedMessage ?: "Unknown error"}"
                            event.onResult?.invoke(Result.failure(err))
                        }
                    }
                }
            }
            is ChannelsEvent.OpenCreateChannelSheet -> {
                if (_previewServerId.value != null) {
                    _feedbackMessage.value = "Join this server to create channels!"
                    return
                }
                _targetChannelCategory.value = event.categoryName
                _isCreateChannelSheetOpen.value = true
            }
            is ChannelsEvent.CloseCreateChannelSheet -> {
                _isCreateChannelSheetOpen.value = false
            }
            is ChannelsEvent.CreateChannel -> {
                _isCreateChannelSheetOpen.value = false
                val cleanSlug = event.name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "-").ifEmpty { "channel" }
                _feedbackMessage.value = "Creating #${cleanSlug} on cloud..."

                serverRepository?.let { repo ->
                    viewModelScope.launch {
                        val cType = when (event.channelType.lowercase()) {
                            "announcements" -> ServerChannelType.ANNOUNCEMENT
                            "rules" -> ServerChannelType.RULES
                            "voice" -> ServerChannelType.VOICE
                            else -> ServerChannelType.TEXT
                        }
                        val result = repo.createChannel(
                            serverId = event.serverId,
                            name = event.name,
                            categoryName = event.categoryName,
                            channelType = cType,
                            topic = event.topic
                        )
                        result.onSuccess { createdChannel ->
                            val channelItem = ServerChannelItem(
                                id = createdChannel.id,
                                name = createdChannel.name,
                                channelType = createdChannel.channelType.name.lowercase(),
                                categoryName = createdChannel.categoryName,
                                isUnread = false
                            )
                            _serversList.value = _serversList.value.map { server ->
                                if (server.id == event.serverId) {
                                    server.copy(channels = (server.channels + channelItem).distinctBy { it.id })
                                } else server
                            }
                            _selectedChannelId.value = createdChannel.id
                            _feedbackMessage.value = "Created #${createdChannel.name}"
                        }.onFailure { err ->
                            _feedbackMessage.value = "Failed to create channel: ${err.localizedMessage ?: "Network error"}"
                        }
                    }
                }
            }
            is ChannelsEvent.OpenRulesSheet -> {
                _isRulesSheetOpen.value = true
            }
            is ChannelsEvent.CloseRulesSheet -> {
                _isRulesSheetOpen.value = false
            }
            is ChannelsEvent.CreateServerRule -> {
                val repo = serverRepository
                if (repo == null) {
                    _feedbackMessage.value = "Could not add rule: server repository unavailable."
                    return
                }
                viewModelScope.launch {
                    val result = repo.createRule(event.serverId, event.title, event.description)
                    result.onSuccess { createdRule ->
                        _currentServerRules.value = (_currentServerRules.value + createdRule).distinctBy { it.id }
                        _feedbackMessage.value = "Added rule: ${createdRule.title}"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not save rule to the remote database: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }
            is ChannelsEvent.DeleteServerRule -> {
                val repo = serverRepository
                if (repo == null) {
                    _feedbackMessage.value = "Could not delete rule: server repository unavailable."
                    return
                }
                viewModelScope.launch {
                    val result = repo.deleteRule(event.ruleId)
                    result.onSuccess {
                        _currentServerRules.value = _currentServerRules.value.filter { it.id != event.ruleId }
                        _feedbackMessage.value = "Rule removed"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not delete rule from the remote database: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }
            is ChannelsEvent.OpenServerInviteSheet -> {
                val targetId = _selectedServerId.value
                val currentServer = _serversList.value.find { it.id == targetId }
                _currentServerInviteCode.value = currentServer?.inviteCode.orEmpty()
                _isServerInviteSheetOpen.value = true
                if (targetId.isNotBlank() && serverRepository != null) {
                    viewModelScope.launch {
                        val existing = serverRepository.fetchServerInvites(targetId).getOrNull().orEmpty()
                            .filter { !it.isRevoked && (it.expiresAtEpochMs <= 0L || it.expiresAtEpochMs > System.currentTimeMillis()) }
                        if (existing.isNotEmpty()) {
                            _currentServerInviteCode.value = existing.first().code
                            _extras.update { it.copy(invitesByServer = it.invitesByServer + (targetId to existing)) }
                        } else {
                            val inviterId = _currentProfile.value?.stableUserId().orEmpty()
                            runCatching {
                                val created = serverRepository.createInvite(serverId = targetId, inviterId = inviterId)
                                _currentServerInviteCode.value = created.code
                                _extras.update { it.copy(invitesByServer = it.invitesByServer + (targetId to listOf(created))) }
                            }.onFailure { err ->
                                if (_currentServerInviteCode.value.isBlank()) {
                                    _feedbackMessage.value = err.message ?: "Could not load server invite"
                                }
                            }
                        }
                    }
                }
            }
            is ChannelsEvent.CloseServerInviteSheet -> {
                _isServerInviteSheetOpen.value = false
            }
            is ChannelsEvent.CreateNewServerInvite -> {
                val repo = serverRepository ?: return
                val inviterId = _currentProfile.value?.stableUserId().orEmpty()
                viewModelScope.launch {
                    runCatching {
                        repo.createInvite(event.serverId, inviterId, event.maxUses, event.expiresInHours)
                    }.onSuccess { created ->
                        _currentServerInviteCode.value = created.code
                        val existing = _extras.value.invitesByServer[event.serverId].orEmpty()
                        _extras.update {
                            it.copy(invitesByServer = it.invitesByServer + (event.serverId to (listOf(created) + existing).distinctBy { inv -> inv.code }))
                        }
                        _feedbackMessage.value = "Created new invite ${created.code}"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Failed to generate invite link"
                    }
                }
            }
            is ChannelsEvent.RevokeServerInvite -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.revokeInvite(event.code).onSuccess {
                        val remaining = _extras.value.invitesByServer[event.serverId].orEmpty()
                            .filterNot { it.code.equals(event.code, ignoreCase = true) }
                        _extras.update { it.copy(invitesByServer = it.invitesByServer + (event.serverId to remaining)) }
                        if (_currentServerInviteCode.value.equals(event.code, ignoreCase = true)) {
                            _currentServerInviteCode.value = remaining.firstOrNull()?.code.orEmpty()
                        }
                        _feedbackMessage.value = "Invite ${event.code} revoked"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not revoke invite"
                    }
                }
            }
            is ChannelsEvent.JoinServerByInvite -> {
                _isAddServerSelected.value = false
                val prof = _currentProfile.value ?: studentProfileRepository.studentProfile.value
                val author = currentSupabaseProfileName().orEmpty()
                val authorAvatar = prof?.avatarUrl
                val authorId = prof?.stableUserId().orEmpty()
                if (author.isBlank() || authorId.isBlank()) {
                    _feedbackMessage.value = "A Supabase profile is required to join a server"
                    return
                }
                serverRepository?.let { repo ->
                    viewModelScope.launch {
                        val result = repo.joinServerByInvite(
                            inviteCode = event.inviteCode,
                            userId = authorId,
                            avatarUrl = authorAvatar,
                            avatarResName = authorAvatar ?: ""
                        )
                        result.onSuccess { srv ->
                            _joinedServerIds.value = _joinedServerIds.value + srv.id
                            _selectedServerId.value = srv.id
                            _previewServerId.value = null
                            _feedbackMessage.value = "Joined ${srv.name}!"
                            viewModelScope.launch {
                                repo.syncRemoteMembers(srv.id)
                                repo.syncRemoteServers()
                            }
                        }.onFailure { err ->
                            _feedbackMessage.value = err.message ?: "Failed to join server"
                        }
                    }
                }
            }
            is ChannelsEvent.PreviewCommunityServer -> {
                _isAddServerSelected.value = false
                val existing = _serversList.value.find { it.name.equals(event.serverName, ignoreCase = true) || it.id == event.serverName }
                if (existing != null) {
                    val isOwner = matchesCurrentUser(existing.ownerId)
                    val isJoined = _joinedServerIds.value.contains(existing.id)

                    if (isOwner || isJoined) {
                        _previewServerId.value = null
                        _selectedServerId.value = existing.id
                        existing.channels.firstOrNull()?.let {
                            _selectedChannelId.value = it.id
                        }
                    } else {
                        viewModelScope.launch {
                            _loadingPreviewServerName.value = event.serverName
                            kotlinx.coroutines.delay(350)
                            _loadingPreviewServerName.value = null
                            _previewServerId.value = existing.id
                            existing.channels.firstOrNull()?.let {
                                _selectedChannelId.value = it.id
                            }
                        }
                    }
                }
            }
            is ChannelsEvent.ExitServerPreview -> {
                _previewServerId.value = null
                _isAddServerSelected.value = true
            }
            is ChannelsEvent.JoinCurrentPreviewServer -> {
                val previewId = _previewServerId.value ?: _selectedServerId.value
                if (previewId.isNotBlank()) {
                    val targetServer = _serversList.value.find { it.id == previewId }
                    val prof = _currentProfile.value ?: studentProfileRepository.studentProfile.value
                    val author = currentSupabaseProfileName().orEmpty()
                    val authorAvatar = prof?.avatarUrl
                    val authorId = prof?.stableUserId().orEmpty()
                    if (author.isBlank() || authorId.isBlank()) {
                        _feedbackMessage.value = "A Supabase profile is required to join a server"
                        return
                    }
                    val authorHandle = "@" + author.lowercase().replace(" ", "").filter { it.isLetterOrDigit() || it == '_' }

                    viewModelScope.launch {
                        _isJoiningServer.value = true

                        val repo = serverRepository
                        if (repo == null) {
                            _isJoiningServer.value = false
                            _feedbackMessage.value = "Server repository unavailable"
                            return@launch
                        }

                        val joinResult = repo.joinServerDirectly(
                            serverId = previewId,
                            userId = authorId,
                            avatarUrl = authorAvatar,
                            avatarResName = authorAvatar ?: ""
                        )

                        joinResult.fold(
                            onSuccess = { srv ->
                                _joinedServerIds.value = _joinedServerIds.value + previewId
                                _selectedServerId.value = previewId
                                _previewServerId.value = null

                                val currentMembers = _serverMembers.value[previewId].orEmpty()
                                val newMember = ServerMemberItem(
                                    id = "mem_${authorId}_$previewId",
                                    serverId = previewId,
                                    name = author,
                                    handle = authorHandle,
                                    avatarResName = if (authorAvatar?.startsWith("http") == true || authorAvatar?.startsWith("content:") == true) null else authorAvatar,
                                    avatarUrl = if (authorAvatar?.startsWith("http") == true || authorAvatar?.startsWith("content:") == true) authorAvatar else null,
                                    serverNickname = author,
                                    serverTag = "MEMBER",
                                    serverTagColorHex = 0xFF5C6470,
                                    role = ServerMemberRole("Member", ServerRoleType.MEMBER, 0xFF5C6470, isOwner = false),
                                    isOnline = true,
                                    joinedDate = "Joined Just Now",
                                    bio = "Campus peer & server member.",
                                    friendStatus = FriendRequestStatus.NONE,
                                    isSelf = true
                                )
                                _serverMembers.value = _serverMembers.value + (previewId to (currentMembers + newMember).distinctBy { it.id })

                                runCatching {
                                    repo.syncRemoteMembers(previewId)
                                    repo.syncRemoteServers()
                                }
                                _feedbackMessage.value = "Joined ${targetServer?.name ?: srv.name}!"
                            },
                            onFailure = { err ->
                                _feedbackMessage.value = "Failed to join: ${err.localizedMessage ?: err.message ?: "Network error"}"
                            }
                        )
                        _isJoiningServer.value = false
                    }
                }
            }
            is ChannelsEvent.BackToPreviousMode -> {
                if (_isServerProfileDrawerOpen.value) {
                    _isServerProfileDrawerOpen.value = false
                    return
                }
                when (_viewMode.value) {
                    ChannelViewMode.CHANNEL_PROFILE -> {
                        _viewMode.value = ChannelViewMode.CHANNEL_CHAT
                    }
                    ChannelViewMode.CHANNEL_CHAT -> {
                        publishTyping(false)
                        stopChannelMessageStream()
                        _viewMode.value = ChannelViewMode.CHANNELS_HUB
                        _isMediaDrawerOpen.value = false
                        startTypingPresencePoll(
                            serverId = _selectedServerId.value,
                            focusChannelId = null
                        )
                    }
                    ChannelViewMode.CHANNELS_HUB -> Unit
                }
            }
            is ChannelsEvent.ShowFeedback -> _feedbackMessage.value = event.message
            is ChannelsEvent.ClearFeedback -> _feedbackMessage.value = null
            is ChannelsEvent.ClearSelectedChannel -> _selectedChannel.value = null

            is ChannelsEvent.OpenMemberProfile -> {
                _selectedMemberForProfile.value = event.member
            }

            is ChannelsEvent.CloseMemberProfile -> {
                _selectedMemberForProfile.value = null
            }

            is ChannelsEvent.SendFriendRequest -> {
                val memberId = event.memberId
                val member = _selectedMemberForProfile.value?.takeIf { it.id == memberId }
                    ?: _serverMembers.value.values.flatten().find { it.id == memberId }
                val me = _currentProfile.value
                val myId = me?.studentId?.takeIf { it.isNotBlank() }
                    ?: me?.universityEmail?.takeIf { it.isNotBlank() }
                if (myId.isNullOrBlank()) {
                    _feedbackMessage.value = "Sign in to send friend requests."
                    return
                }
                val peerUserId = extractMemberUserId(member, memberId, member?.serverId.orEmpty())
                if (peerUserId.isNotBlank()) {
                    viewModelScope.launch {
                        val result = runCatching {
                            (serverRepository ?: error("Friend services are unavailable"))
                                .sendFriendRequest(
                                    userId = myId,
                                    friendUserId = peerUserId,
                                    serverId = member?.serverId
                                )
                        }
                        result.fold(
                            onSuccess = { friendName ->
                                _serverMembers.value = _serverMembers.value.mapValues { (_, members) ->
                                    members.map { mem ->
                                        if (mem.id == memberId) {
                                            mem.copy(friendStatus = FriendRequestStatus.REQUEST_SENT)
                                        } else mem
                                    }
                                }
                                _selectedMemberForProfile.value = _selectedMemberForProfile.value?.let {
                                    if (it.id == memberId) it.copy(friendStatus = FriendRequestStatus.REQUEST_SENT) else it
                                }
                                _feedbackMessage.value = "Friend request sent to $friendName!"
                            },
                            onFailure = { err ->
                                _feedbackMessage.value = "Could not send friend request: ${err.localizedMessage ?: "Please check your connection and try again."}"
                            }
                        )
                    }
                }
            }

            is ChannelsEvent.CancelFriendRequest -> {
                val memberId = event.memberId
                val member = _selectedMemberForProfile.value?.takeIf { it.id == memberId }
                    ?: _serverMembers.value.values.flatten().find { it.id == memberId }
                val me = _currentProfile.value
                val myId = me?.studentId?.takeIf { it.isNotBlank() }
                    ?: me?.universityEmail?.takeIf { it.isNotBlank() }
                val peerUserId = extractMemberUserId(member, memberId, member?.serverId.orEmpty())
                if (myId.isNullOrBlank() || peerUserId.isBlank() || serverRepository == null) {
                    _feedbackMessage.value = "Could not cancel friend request."
                    return
                }
                viewModelScope.launch {
                    val result = serverRepository.declineOrRemoveFriend(userId = myId, friendUserId = peerUserId)
                    result.fold(
                        onSuccess = {
                            _serverMembers.value = _serverMembers.value.mapValues { (_, members) ->
                                members.map { mem ->
                                    if (mem.id == memberId) {
                                        mem.copy(friendStatus = FriendRequestStatus.NONE)
                                    } else mem
                                }
                            }
                            _selectedMemberForProfile.value = _selectedMemberForProfile.value?.let {
                                if (it.id == memberId) it.copy(friendStatus = FriendRequestStatus.NONE) else it
                            }
                            _feedbackMessage.value = "Friend request cancelled."
                        },
                        onFailure = { err ->
                            _feedbackMessage.value = "Could not cancel friend request: ${err.localizedMessage ?: "Please check your connection and try again."}"
                        }
                    )
                }
            }

            is ChannelsEvent.AcceptFriendRequest -> {
                val memberId = event.memberId
                val member = _selectedMemberForProfile.value?.takeIf { it.id == memberId }
                    ?: _serverMembers.value.values.flatten().find { it.id == memberId }
                val me = _currentProfile.value
                val myId = me?.studentId?.takeIf { it.isNotBlank() }
                    ?: me?.universityEmail?.takeIf { it.isNotBlank() }
                val peerUserId = extractMemberUserId(member, memberId, member?.serverId.orEmpty())
                if (myId.isNullOrBlank() || peerUserId.isBlank()) {
                    _feedbackMessage.value = "Sign in to accept friend requests."
                    return
                }
                viewModelScope.launch {
                    val result = runCatching {
                        (serverRepository ?: error("Friend services are unavailable"))
                            .acceptFriendRequest(userId = myId, friendUserId = peerUserId)
                    }
                    result.fold(
                        onSuccess = { friendName ->
                            _serverMembers.value = _serverMembers.value.mapValues { (_, members) ->
                                members.map { mem ->
                                    if (mem.id == memberId) {
                                        mem.copy(friendStatus = FriendRequestStatus.FRIENDS)
                                    } else mem
                                }
                            }
                            _selectedMemberForProfile.value = _selectedMemberForProfile.value?.let {
                                if (it.id == memberId) it.copy(friendStatus = FriendRequestStatus.FRIENDS) else it
                            }
                            _feedbackMessage.value = "You are now friends with $friendName!"
                        },
                        onFailure = { err ->
                            _feedbackMessage.value = "Could not accept friend request: ${err.localizedMessage ?: "Please check your connection and try again."}"
                        }
                    )
                }
            }

            is ChannelsEvent.DeclineFriendRequest -> {
                val memberId = event.memberId
                val member = _selectedMemberForProfile.value?.takeIf { it.id == memberId }
                    ?: _serverMembers.value.values.flatten().find { it.id == memberId }
                val me = _currentProfile.value
                val myId = me?.studentId?.takeIf { it.isNotBlank() }
                    ?: me?.universityEmail?.takeIf { it.isNotBlank() }
                val peerUserId = extractMemberUserId(member, memberId, member?.serverId.orEmpty())
                if (myId.isNullOrBlank() || peerUserId.isBlank() || serverRepository == null) {
                    _feedbackMessage.value = "Could not decline friend request."
                    return
                }
                viewModelScope.launch {
                    val result = serverRepository.declineOrRemoveFriend(userId = myId, friendUserId = peerUserId)
                    result.fold(
                        onSuccess = {
                            _serverMembers.value = _serverMembers.value.mapValues { (_, members) ->
                                members.map { mem ->
                                    if (mem.id == memberId) {
                                        mem.copy(friendStatus = FriendRequestStatus.NONE)
                                    } else mem
                                }
                            }
                            _selectedMemberForProfile.value = _selectedMemberForProfile.value?.let {
                                if (it.id == memberId) it.copy(friendStatus = FriendRequestStatus.NONE) else it
                            }
                            _feedbackMessage.value = "Friend request declined."
                        },
                        onFailure = { err ->
                            _feedbackMessage.value = "Could not decline friend request: ${err.localizedMessage ?: "Please check your connection and try again."}"
                        }
                    )
                }
            }

            is ChannelsEvent.OpenEditServerProfile -> {
                _isEditServerProfileOpen.value = true
            }

            is ChannelsEvent.CloseEditServerProfile -> {
                _isEditServerProfileOpen.value = false
            }

            is ChannelsEvent.SavePerServerProfile -> {
                val repo = serverRepository
                val userId = _currentProfile.value?.stableUserId().orEmpty()
                if (repo == null || userId.isBlank()) {
                    _feedbackMessage.value = "Sign in to update your server profile."
                    return
                }
                viewModelScope.launch {
                    val result = repo.savePerServerProfile(
                        serverId = event.serverId,
                        userId = userId,
                        nickname = event.nickname,
                        tag = event.tag,
                        tagColorHex = event.tagColorHex
                    )
                    result.onSuccess {
                        val profile = PerServerProfile(
                            serverId = event.serverId,
                            nickname = event.nickname,
                            tag = event.tag,
                            tagColorHex = event.tagColorHex
                        )
                        _perServerProfiles.value = _perServerProfiles.value + (event.serverId to profile)

                        _serverMembers.value = _serverMembers.value.mapValues { (sId, members) ->
                            if (sId == event.serverId) {
                                members.map { mem ->
                                    val selfName = _currentProfile.value?.fullName?.ifBlank { "You" } ?: "You"
                                    val selfFirst = _currentProfile.value?.firstName?.ifBlank { "You" } ?: "You"
                                    if (mem.name.contains(selfFirst, ignoreCase = true) || mem.name.contains(selfName, ignoreCase = true) || mem.isSelf) {
                                        mem.copy(
                                            serverNickname = event.nickname,
                                            serverTag = event.tag,
                                            serverTagColorHex = event.tagColorHex
                                        )
                                    } else mem
                                }
                            } else members
                        }
                        _feedbackMessage.value = "Updated server profile tag [${event.tag.uppercase()}]!"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not update server profile: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }

            is ChannelsEvent.OpenEditServerSettings -> {
                _isEditServerSettingsOpen.value = true
            }

            is ChannelsEvent.CloseEditServerSettings -> {
                _isEditServerSettingsOpen.value = false
            }

            is ChannelsEvent.UpdateServerSettings -> {
                _isEditServerSettingsOpen.value = false
                val repo = serverRepository
                if (repo == null) {
                    _feedbackMessage.value = "Could not update server settings: server repository unavailable."
                    return
                }
                viewModelScope.launch {
                    val result = repo.updateServerProfile(
                        serverId = event.serverId,
                        name = event.name,
                        description = event.description,
                        category = event.category,
                        avatarResName = event.avatarResName,
                        bannerResName = event.bannerResName,
                        isPublic = event.isPublic
                    )
                    result.onSuccess {
                        _serversList.value = _serversList.value.map { srv ->
                            if (srv.id == event.serverId) {
                                srv.copy(
                                    name = event.name.trim().ifEmpty { srv.name },
                                    description = event.description.trim(),
                                    categoryText = event.category.trim().ifEmpty { srv.categoryText },
                                    iconResName = event.avatarResName.ifEmpty { srv.iconResName },
                                    bannerResName = event.bannerResName ?: srv.bannerResName,
                                    isPublic = event.isPublic
                                )
                            } else srv
                        }
                        _feedbackMessage.value = "Server settings updated"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not update server settings on the remote database: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }

            is ChannelsEvent.UpdateMemberRole -> {
                val (roleTitle, roleColor, domainRole) = when (event.newRole) {
                    ServerRoleType.ADMIN -> Triple("Server Admin", 0xFF5865F2, com.campus.network.core.model.ServerMemberRole.ADMIN)
                    ServerRoleType.MODERATOR -> Triple("Moderator", 0xFF23A55A, com.campus.network.core.model.ServerMemberRole.MODERATOR)
                    ServerRoleType.CONTRIBUTOR -> Triple("Core Contributor", 0xFFF59E0B, com.campus.network.core.model.ServerMemberRole.CONTRIBUTOR)
                    ServerRoleType.MEMBER -> Triple("Member", 0xFF5C6470, com.campus.network.core.model.ServerMemberRole.MEMBER)
                    ServerRoleType.OWNER -> Triple("Server Owner", 0xFFEAB308, com.campus.network.core.model.ServerMemberRole.OWNER)
                }
                val repo = serverRepository
                if (repo == null) {
                    _feedbackMessage.value = "Could not update member role: server repository unavailable."
                    return
                }
                viewModelScope.launch {
                    val result = repo.updateMemberRole(
                        serverId = event.serverId,
                        userId = event.memberId,
                        role = domainRole,
                        roleTitle = roleTitle,
                        roleColorHex = roleColor
                    )
                    result.onSuccess {
                        val members = _serverMembers.value[event.serverId].orEmpty()
                        val updatedMembers = members.map { mem ->
                            if (mem.id == event.memberId) {
                                mem.copy(
                                    role = mem.role.copy(
                                        name = roleTitle,
                                        roleType = event.newRole,
                                        colorHex = roleColor,
                                        isOwner = (event.newRole == ServerRoleType.OWNER)
                                    )
                                )
                            } else mem
                        }
                        _serverMembers.value = _serverMembers.value + (event.serverId to updatedMembers)
                        if (_selectedMemberForProfile.value?.id == event.memberId) {
                            _selectedMemberForProfile.value = updatedMembers.find { it.id == event.memberId }
                        }
                        _feedbackMessage.value = "Role updated to $roleTitle"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not update member role on the remote database: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }

            is ChannelsEvent.OpenServerMembersSheet -> {
                _currentMemberFilterChannelId.value = event.channelId
                _isServerMembersSheetOpen.value = true
                if (event.serverId.isNotBlank()) {
                    viewModelScope.launch {
                        serverRepository?.syncRemoteMembers(event.serverId)
                    }
                }
            }

            is ChannelsEvent.CloseServerMembersSheet -> {
                _isServerMembersSheetOpen.value = false
                _currentMemberFilterChannelId.value = null
            }

            is ChannelsEvent.DeleteServer -> {
                val targetServerId = event.serverId
                val repo = serverRepository
                if (repo == null) {
                    _feedbackMessage.value = "Could not delete server: server repository unavailable."
                    return
                }
                viewModelScope.launch {
                    val result = repo.deleteServer(targetServerId)
                    result.onSuccess {
                        _isServerProfileDrawerOpen.value = false
                        _joinedServerIds.value = _joinedServerIds.value - targetServerId
                        _serversList.value = _serversList.value.filterNot { it.id == targetServerId }
                        val remaining = _serversList.value.filter { it.id in _joinedServerIds.value }
                        if (_selectedServerId.value == targetServerId) {
                            val nextServer = remaining.firstOrNull()
                            _selectedServerId.value = nextServer?.id.orEmpty()
                            _selectedChannelId.value = nextServer?.channels?.firstOrNull()?.id.orEmpty()
                        }
                        _feedbackMessage.value = "Server deleted"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not delete server from the remote database: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }

            is ChannelsEvent.LeaveServer -> {
                val targetServerId = event.serverId
                val repo = serverRepository
                val currentStudentId = _currentProfile.value?.studentId?.ifBlank { _currentProfile.value?.universityEmail } ?: ""
                if (repo == null || currentStudentId.isBlank()) {
                    _feedbackMessage.value = "Could not leave server: please verify your account session."
                    return
                }
                viewModelScope.launch {
                    val result = repo.removeMember(targetServerId, currentStudentId)
                    result.onSuccess {
                        _isServerProfileDrawerOpen.value = false
                        _joinedServerIds.value = _joinedServerIds.value - targetServerId
                        val remaining = _serversList.value.filter { it.id in _joinedServerIds.value }
                        if (_selectedServerId.value == targetServerId) {
                            val nextServer = remaining.firstOrNull()
                            _selectedServerId.value = nextServer?.id.orEmpty()
                            _selectedChannelId.value = nextServer?.channels?.firstOrNull()?.id.orEmpty()
                        }
                        _feedbackMessage.value = "Left server"
                    }.onFailure { err ->
                        _feedbackMessage.value = "Could not leave server on the remote database: ${err.localizedMessage ?: "Please check your connection and try again."}"
                    }
                }
            }

            is ChannelsEvent.UpdateServerNotificationSetting -> {
                val repo = serverRepository ?: return
                val userId = _currentProfile.value?.stableUserId().orEmpty()
                val currentSettings = _extras.value.settingsByServer[event.serverId] ?: ServerMemberSettings(serverId = event.serverId, userId = userId)
                val updated = currentSettings.copy(notificationLevel = event.setting, userId = userId)
                _extras.update { it.copy(settingsByServer = it.settingsByServer + (event.serverId to updated)) }
                viewModelScope.launch {
                    repo.saveMemberSettings(updated, userId).onSuccess {
                        _feedbackMessage.value = "Notifications set to ${event.setting}"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not save notification preference"
                    }
                }
            }
            is ChannelsEvent.UpdateMemberSettings -> {
                val repo = serverRepository ?: return
                val userId = _currentProfile.value?.stableUserId().orEmpty()
                val updated = event.settings.copy(userId = userId)
                _extras.update { it.copy(settingsByServer = it.settingsByServer + (updated.serverId to updated)) }
                viewModelScope.launch {
                    repo.saveMemberSettings(updated, userId).onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not save server preference"
                    }
                }
            }
            is ChannelsEvent.ToggleChannelMuted -> {
                val repo = serverRepository ?: return
                val userId = _currentProfile.value?.stableUserId().orEmpty()
                val cur = _extras.value.settingsByServer[event.serverId] ?: ServerMemberSettings(serverId = event.serverId, userId = userId)
                val nextMuted = if (event.channelId in cur.mutedChannelIds) {
                    cur.mutedChannelIds - event.channelId
                } else {
                    cur.mutedChannelIds + event.channelId
                }
                val updated = cur.copy(mutedChannelIds = nextMuted, userId = userId)
                _extras.update { it.copy(settingsByServer = it.settingsByServer + (event.serverId to updated)) }
                viewModelScope.launch {
                    repo.saveMemberSettings(updated, userId).onSuccess {
                        _feedbackMessage.value = if (event.channelId in nextMuted) "Channel muted" else "Channel notifications restored"
                    }
                }
            }
            is ChannelsEvent.MarkAllChannelsRead -> {
                _serversList.value = _serversList.value.map { srv ->
                    if (srv.id != event.serverId) srv else srv.copy(
                        badgeCount = 0,
                        hasUnread = false,
                        channels = srv.channels.map { it.copy(isUnread = false, unreadBadgeCount = 0) }
                    )
                }
                viewModelScope.launch {
                    serverRepository?.markAllChannelsRead(event.serverId)
                    _feedbackMessage.value = "All channels marked as read"
                }
            }
            is ChannelsEvent.OpenChannelSettings -> {
                _extras.update { it.copy(channelToEdit = event.channel) }
            }
            is ChannelsEvent.CloseChannelSettings -> {
                _extras.update { it.copy(channelToEdit = null) }
            }
            is ChannelsEvent.UpdateChannelSettings -> {
                _extras.update { it.copy(channelToEdit = null) }
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.updateChannel(
                        channelId = event.channelId,
                        serverId = event.serverId,
                        name = event.name,
                        topic = event.topic,
                        categoryName = event.categoryName,
                        minWriteRole = event.minWriteRole
                    ).onSuccess {
                        _serversList.value = _serversList.value.map { srv ->
                            if (srv.id != event.serverId) srv else srv.copy(
                                channels = srv.channels.map { ch ->
                                    if (ch.id == event.channelId) {
                                        ch.copy(
                                            name = event.name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-').ifBlank { ch.name },
                                            topic = event.topic.trim(),
                                            categoryName = event.categoryName.trim().ifBlank { ch.categoryName },
                                            minWriteRole = event.minWriteRole
                                        )
                                    } else ch
                                }
                            )
                        }
                        if (_activeChatChannel.value?.id == event.channelId) {
                            _activeChatChannel.value = _activeChatChannel.value?.copy(
                                name = event.name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "-").trim('-').ifBlank { _activeChatChannel.value!!.name },
                                topic = event.topic.trim(),
                                categoryName = event.categoryName.trim(),
                                minWriteRole = event.minWriteRole
                            )
                        }
                        _feedbackMessage.value = "Channel updated"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not update channel"
                    }
                }
            }
            is ChannelsEvent.DeleteChannel -> {
                _extras.update { it.copy(channelToEdit = null) }
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.deleteChannel(event.channelId).onSuccess {
                        _serversList.value = _serversList.value.map { srv ->
                            if (srv.id != event.serverId) srv else srv.copy(
                                channels = srv.channels.filterNot { it.id == event.channelId }
                            )
                        }
                        if (_activeChatChannel.value?.id == event.channelId) {
                            stopChannelMessageStream()
                            _activeChatChannel.value = null
                            _viewMode.value = ChannelViewMode.CHANNELS_HUB
                        }
                        _feedbackMessage.value = "Channel deleted"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not delete channel"
                    }
                }
            }
            is ChannelsEvent.KickMember -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.kickOrBanMember(event.serverId, event.userId, ban = false, reason = event.reason).onSuccess {
                        _selectedMemberForProfile.value = null
                        _serverMembers.value = _serverMembers.value.mapValues { (sId, list) ->
                            if (sId == event.serverId) list.filterNot { it.userId.equals(event.userId, ignoreCase = true) } else list
                        }
                        _feedbackMessage.value = "Member removed from server"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not kick member"
                    }
                }
            }
            is ChannelsEvent.BanMember -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.kickOrBanMember(event.serverId, event.userId, ban = true, reason = event.reason, durationHours = event.durationHours).onSuccess {
                        _selectedMemberForProfile.value = null
                        _serverMembers.value = _serverMembers.value.mapValues { (sId, list) ->
                            if (sId == event.serverId) list.filterNot { it.userId.equals(event.userId, ignoreCase = true) } else list
                        }
                        repo.fetchServerBans(event.serverId).onSuccess { bans ->
                            _extras.update { it.copy(bansByServer = it.bansByServer + (event.serverId to bans)) }
                        }
                        _feedbackMessage.value = "Member banned from server"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not ban member"
                    }
                }
            }
            is ChannelsEvent.UnbanMember -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.unbanMember(event.serverId, event.userId).onSuccess {
                        val remaining = _extras.value.bansByServer[event.serverId].orEmpty()
                            .filterNot { it.userId.equals(event.userId, ignoreCase = true) }
                        _extras.update { it.copy(bansByServer = it.bansByServer + (event.serverId to remaining)) }
                        _feedbackMessage.value = "Member unbanned"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not unban member"
                    }
                }
            }
            is ChannelsEvent.LoadServerBans -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.fetchServerBans(event.serverId).onSuccess { bans ->
                        _extras.update { it.copy(bansByServer = it.bansByServer + (event.serverId to bans)) }
                    }
                }
            }
            is ChannelsEvent.MuteMember -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.muteMember(event.serverId, event.userId, event.durationMinutes).onSuccess {
                        _feedbackMessage.value = if (event.durationMinutes > 0) {
                            "Member timed out for ${event.durationMinutes} min"
                        } else {
                            "Member timeout cleared"
                        }
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not update member timeout"
                    }
                }
            }
            is ChannelsEvent.TransferOwnership -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.transferOwnership(event.serverId, event.newOwnerUserId).onSuccess {
                        _isServerProfileDrawerOpen.value = false
                        _feedbackMessage.value = "Ownership transferred"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not transfer ownership"
                    }
                }
            }
            is ChannelsEvent.SearchMembersRemote -> {
                _extras.update { it.copy(memberSearchQuery = event.query, isSearchingMembers = event.query.isNotBlank()) }
                val repo = serverRepository ?: return
                if (event.query.isBlank()) {
                    _extras.update { it.copy(memberSearchResults = null, isSearchingMembers = false) }
                    return
                }
                viewModelScope.launch {
                    repo.searchRemoteMembers(event.serverId, event.query, limit = 50).onSuccess { rows ->
                        val curUser = _currentProfile.value?.stableUserId().orEmpty()
                        val mapped = rows.map { mem ->
                            ServerMemberItem(
                                id = "mem_${mem.userId}_${mem.serverId}",
                                serverId = mem.serverId,
                                userId = mem.userId,
                                name = mem.displayName,
                                handle = mem.handle,
                                avatarUrl = mem.avatarUrl,
                                role = ServerMemberRole(
                                    name = mem.roleTitle,
                                    roleType = ServerRoleType.entries.find { it.name == mem.role.name } ?: ServerRoleType.MEMBER,
                                    colorHex = mem.roleColorHex,
                                    isOwner = mem.role.name == "OWNER"
                                ),
                                isOnline = mem.isOnline,
                                mutedUntilEpochMs = mem.mutedUntilEpochMs,
                                isSelf = mem.userId.equals(curUser, ignoreCase = true)
                            )
                        }
                        _extras.update { it.copy(memberSearchResults = mapped, isSearchingMembers = false) }
                    }.onFailure {
                        _extras.update { it.copy(isSearchingMembers = false) }
                    }
                }
            }
            is ChannelsEvent.LoadMoreMembers -> {
                val repo = serverRepository ?: return
                val cursor = _serverMembers.value[event.serverId].orEmpty()
                    .mapNotNull { it.joinedAtEpochMs.takeIf { ms -> ms > 0L } }
                    .minOrNull()
                viewModelScope.launch {
                    repo.searchRemoteMembers(event.serverId, query = "", limit = 50, cursorJoinedMs = cursor)
                }
            }
            is ChannelsEvent.ToggleServerBoost -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.toggleServerBoost(event.serverId).onSuccess { (boosted, count) ->
                        _extras.update { it.copy(hasUserBoostedByServer = it.hasUserBoostedByServer + (event.serverId to boosted)) }
                        _serversList.value = _serversList.value.map { srv ->
                            if (srv.id == event.serverId) {
                                srv.copy(
                                    boostCount = count,
                                    boostGoalText = if (count > 0) "$count Boosts (Level ${ServerRepository.boostLevelForCount(count)})" else null
                                )
                            } else srv
                        }
                        _feedbackMessage.value = if (boosted) "Boosted server!" else "Server boost removed"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not update boost"
                    }
                }
            }
            is ChannelsEvent.SubmitServerReport -> {
                val repo = serverRepository ?: return
                val reporterId = _currentProfile.value?.stableUserId().orEmpty()
                viewModelScope.launch {
                    repo.submitServerReport(event.serverId, reporterId, event.reason, event.details).onSuccess {
                        _feedbackMessage.value = "Report submitted to Trust & Safety"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not submit report"
                    }
                }
            }
            is ChannelsEvent.OpenServerGuide -> {
                _extras.update { it.copy(isServerGuideOpen = true) }
            }
            is ChannelsEvent.CloseServerGuide -> {
                _extras.update { it.copy(isServerGuideOpen = false) }
            }
            is ChannelsEvent.ToggleGuideStep -> {
                val repo = serverRepository ?: return
                val userId = _currentProfile.value?.stableUserId().orEmpty()
                val cur = _extras.value.settingsByServer[event.serverId] ?: ServerMemberSettings(serverId = event.serverId, userId = userId)
                val next = if (event.stepId in cur.completedGuideSteps) cur.completedGuideSteps - event.stepId else cur.completedGuideSteps + event.stepId
                val updated = cur.copy(completedGuideSteps = next, userId = userId)
                _extras.update { it.copy(settingsByServer = it.settingsByServer + (event.serverId to updated)) }
                viewModelScope.launch { repo.saveMemberSettings(updated, userId) }
            }
            is ChannelsEvent.SaveServerGuide -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.updateServerGuide(event.serverId, event.welcomeMessage, event.checklistJson).onSuccess {
                        _serversList.value = _serversList.value.map { srv ->
                            if (srv.id == event.serverId) srv.copy(guideWelcomeMessage = event.welcomeMessage, guideChecklistJson = event.checklistJson) else srv
                        }
                        _feedbackMessage.value = "Server Guide saved"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not save Server Guide"
                    }
                }
            }
            is ChannelsEvent.OpenChannelsAndRoles -> {
                _extras.update { it.copy(isChannelsAndRolesOpen = true, channelsAndRolesInitialTab = event.initialTab) }
            }
            is ChannelsEvent.CloseChannelsAndRoles -> {
                _extras.update { it.copy(isChannelsAndRolesOpen = false) }
            }
            is ChannelsEvent.ToggleSelfRoleTag -> {
                val repo = serverRepository ?: return
                val userId = _currentProfile.value?.stableUserId().orEmpty()
                val cur = _extras.value.settingsByServer[event.serverId] ?: ServerMemberSettings(serverId = event.serverId, userId = userId)
                val next = if (event.tag in cur.selectedTags) cur.selectedTags - event.tag else cur.selectedTags + event.tag
                val updated = cur.copy(selectedTags = next, userId = userId)
                _extras.update { it.copy(settingsByServer = it.settingsByServer + (event.serverId to updated)) }
                viewModelScope.launch { repo.saveMemberSettings(updated, userId) }
            }
            is ChannelsEvent.SaveServerRoleTags -> {
                val repo = serverRepository ?: return
                viewModelScope.launch {
                    repo.updateServerRoleTags(event.serverId, event.roleTagsJson).onSuccess {
                        _serversList.value = _serversList.value.map { srv ->
                            if (srv.id == event.serverId) srv.copy(roleTagsJson = event.roleTagsJson) else srv
                        }
                        _feedbackMessage.value = "Server role tags updated"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not save role tags"
                    }
                }
            }
            is ChannelsEvent.SetChannelSearchActive -> {
                _extras.update {
                    it.copy(
                        isChannelSearchActive = event.active,
                        channelSearchQuery = if (!event.active) "" else it.channelSearchQuery,
                        channelSearchResults = if (!event.active) emptyList() else it.channelSearchResults
                    )
                }
            }
            is ChannelsEvent.SearchChannelMessages -> {
                val clean = event.query.trim()
                _extras.update { it.copy(channelSearchQuery = event.query, isSearchingChannel = clean.isNotBlank()) }
                if (clean.isBlank()) {
                    _extras.update { it.copy(channelSearchResults = emptyList(), isSearchingChannel = false) }
                    return
                }
                val me = _currentProfile.value?.stableUserId().orEmpty()
                viewModelScope.launch {
                    channelChatRepository.searchMessages(event.channelId, clean).onSuccess { rows ->
                        _extras.update {
                            it.copy(
                                channelSearchResults = rows.map { r -> mapRemoteChannelMessage(r, me) },
                                isSearchingChannel = false
                            )
                        }
                    }.onFailure {
                        _extras.update { it.copy(isSearchingChannel = false) }
                    }
                }
            }
            is ChannelsEvent.TogglePinMessage -> {
                val activeChan = _activeChatChannel.value ?: return
                val currentList = _channelMessages.value[activeChan.id].orEmpty()
                val target = currentList.find { it.id == event.messageId } ?: return
                val nextPin = !target.isPinned
                _channelMessages.value = _channelMessages.value + (
                    activeChan.id to currentList.map { m -> if (m.id == event.messageId) m.copy(isPinned = nextPin) else m }
                    )
                viewModelScope.launch {
                    channelChatRepository.togglePinMessage(event.messageId, nextPin).onSuccess {
                        _feedbackMessage.value = if (nextPin) "Message pinned" else "Message unpinned"
                    }.onFailure {
                        _channelMessages.value = _channelMessages.value + (
                            activeChan.id to currentList.map { m -> if (m.id == event.messageId) m.copy(isPinned = target.isPinned) else m }
                            )
                        _feedbackMessage.value = "Could not update pin"
                    }
                }
            }
            is ChannelsEvent.DeleteChannelMessage -> {
                val activeChan = _activeChatChannel.value ?: return
                val currentList = _channelMessages.value[activeChan.id].orEmpty()
                _channelMessages.value = _channelMessages.value + (
                    activeChan.id to currentList.filterNot { it.id == event.messageId }
                    )
                viewModelScope.launch {
                    channelChatRepository.deleteMessage(event.messageId).onSuccess {
                        _feedbackMessage.value = "Message deleted"
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not delete message"
                        pullChannelMessages(activeChan.id, fullHistory = true)
                    }
                }
            }
            is ChannelsEvent.OpenThread -> {
                _extras.update { it.copy(activeThreadParent = event.parentMessage) }
            }
            is ChannelsEvent.CloseThread -> {
                _extras.update { it.copy(activeThreadParent = null) }
            }
            is ChannelsEvent.SendThreadReply -> {
                postChannelPayload(
                    text = event.text,
                    threadParentId = event.parentId,
                    messageType = "thread_reply"
                )
            }
            is ChannelsEvent.CreateChannelPoll -> {
                val cleanOpts = event.options.map { it.trim() }.filter { it.isNotBlank() }
                if (event.question.isBlank() || cleanOpts.size < 2) {
                    _feedbackMessage.value = "Enter a poll question and at least 2 options"
                    return
                }
                val meta = JSONObject().apply {
                    put("question", event.question.trim())
                    put("options", JSONArray(cleanOpts))
                    put("votes", JSONObject())
                }.toString()
                postChannelPayload(
                    text = event.question.trim(),
                    messageType = "poll",
                    metadataJson = meta
                )
                _isMediaDrawerOpen.value = false
            }
            is ChannelsEvent.VoteChannelPoll -> {
                val activeChan = _activeChatChannel.value ?: return
                viewModelScope.launch {
                    channelChatRepository.votePoll(event.messageId, event.optionIndex).onSuccess { updatedMeta ->
                        val currentList = _channelMessages.value[activeChan.id].orEmpty()
                        _channelMessages.value = _channelMessages.value + (
                            activeChan.id to currentList.map { m ->
                                if (m.id == event.messageId) m.copy(metadataJson = updatedMeta) else m
                            }
                            )
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not record vote"
                    }
                }
            }
            is ChannelsEvent.SendChannelFile -> {
                viewModelScope.launch {
                    _feedbackMessage.value = "Uploading file..."
                    cloudinaryUploader.uploadRawFileFromUri(event.context, event.uri, category = "channel_file").onSuccess { res ->
                        val fileName = res.publicId?.substringAfterLast('/') ?: "attachment"
                        val meta = JSONObject().apply {
                            put("fileUrl", res.url)
                            put("fileName", fileName)
                            put("sizeBytes", res.bytes)
                        }.toString()
                        postChannelPayload(
                            text = fileName,
                            messageType = "file",
                            metadataJson = meta
                        )
                        _isMediaDrawerOpen.value = false
                        _feedbackMessage.value = null
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "File upload failed"
                    }
                }
            }
            is ChannelsEvent.SendCapturedCameraBitmap -> {
                viewModelScope.launch {
                    _feedbackMessage.value = "Uploading photo..."
                    cloudinaryUploader.uploadBitmap(event.bitmap, category = "channel_camera").onSuccess { res ->
                        postChannelPayload(
                            text = "",
                            imageUris = listOf(res.url)
                        )
                        _isMediaDrawerOpen.value = false
                        _feedbackMessage.value = null
                    }.onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Photo upload failed"
                    }
                }
            }
            is ChannelsEvent.JoinVoiceChannel -> {
                val profile = _currentProfile.value ?: studentProfileRepository.studentProfile.value
                val uid = profile?.stableUserId().orEmpty()
                val name = currentSupabaseProfileName().orEmpty().ifBlank { "Member" }
                val srvId = _selectedServerId.value
                _extras.update { it.copy(isVoiceSheetOpen = true) }
                viewModelScope.launch {
                    voiceChannelManager.joinVoiceChannel(
                        context = event.context,
                        channelId = event.channel.id,
                        serverId = srvId,
                        channelName = event.channel.name,
                        userId = uid,
                        displayName = name
                    ).onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Could not join voice room"
                    }
                }
            }
            is ChannelsEvent.LeaveVoiceChannel -> {
                _extras.update { it.copy(isVoiceSheetOpen = false) }
                viewModelScope.launch { voiceChannelManager.leaveVoiceChannel() }
            }
            is ChannelsEvent.ToggleVoiceMic -> {
                viewModelScope.launch {
                    voiceChannelManager.toggleMic(event.context).onFailure { err ->
                        _feedbackMessage.value = err.message ?: "Microphone permission required"
                    }
                }
            }
            is ChannelsEvent.ToggleVoiceSpeaker -> {
                viewModelScope.launch { voiceChannelManager.toggleSpeaker() }
            }
            is ChannelsEvent.CloseVoiceSheet -> {
                _extras.update { it.copy(isVoiceSheetOpen = false) }
            }
        }
    }

    private fun postChannelPayload(
        text: String,
        gifUrl: String? = null,
        imageUris: List<String> = emptyList(),
        threadParentId: String? = null,
        messageType: String = "text",
        metadataJson: String = "{}"
    ) {
        val activeChan = _activeChatChannel.value
            ?: _serversList.value.find { it.id == _selectedServerId.value }?.channels?.find { it.id == _selectedChannelId.value }
            ?: return
        val profile = _currentProfile.value
        val authorId = profile?.stableUserId().orEmpty()
        if (authorId.isBlank()) {
            _feedbackMessage.value = "Sign in to post in this channel"
            return
        }
        val author = currentSupabaseProfileName().orEmpty()
        if (author.isBlank()) {
            _feedbackMessage.value = "A Supabase profile name is required"
            return
        }
        val avatar = profile?.avatarUrl
        val now = System.currentTimeMillis()
        val msgId = "cmsg_${java.util.UUID.randomUUID()}"
        val newMessage = ChannelMessage(
            id = msgId,
            authorName = author,
            authorId = authorId,
            authorColorHex = 0xFF003B68,
            authorAvatarRes = avatar,
            timestamp = "Today at " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault()).format(java.util.Date(now)),
            text = text,
            gifUrl = gifUrl,
            imageUris = imageUris,
            timestampEpochMs = now,
            isMine = true,
            threadParentId = threadParentId,
            messageType = messageType,
            metadataJson = metadataJson
        )
        val currentList = _channelMessages.value[activeChan.id] ?: emptyList()
        _channelMessages.value = _channelMessages.value + (activeChan.id to (currentList + newMessage))
        seenRemoteChannelMessageIds.add(msgId)
        channelMessageWatermarks[activeChan.id] = maxOf(channelMessageWatermarks[activeChan.id] ?: 0L, now)
        val serverId = _selectedServerId.value
        viewModelScope.launch {
            channelChatRepository.upsertLocalPending(
                serverId = serverId,
                channelId = activeChan.id,
                senderId = authorId,
                senderName = author,
                senderAvatarUrl = avatar,
                text = text,
                gifUrl = gifUrl,
                imageUrls = imageUris,
                messageId = msgId,
                timestampEpochMs = now,
                isMine = true,
                threadParentId = threadParentId,
                messageType = messageType,
                metadataJson = metadataJson
            )
            val remote = channelChatRepository.sendMessage(
                serverId = serverId,
                channelId = activeChan.id,
                senderId = authorId,
                senderAvatarUrl = avatar,
                text = text,
                gifUrl = gifUrl,
                imageUrls = imageUris,
                messageId = msgId,
                timestampEpochMs = now,
                threadParentId = threadParentId,
                messageType = messageType,
                metadataJson = metadataJson
            )
            if (remote.isSuccess) {
                channelChatRepository.markDelivered(msgId)
            } else {
                channelChatRepository.markMessageFailed(msgId)
                _feedbackMessage.value = remote.exceptionOrNull()?.message ?: "Could not deliver message"
            }
        }
    }

    private fun matchesCurrentUser(candidateId: String?): Boolean {
        val clean = candidateId?.trim()?.takeIf { it.isNotBlank() } ?: return false
        val profile = _currentProfile.value ?: studentProfileRepository.studentProfile.value ?: return false
        val studentId = profile.studentId.trim()
        val email = profile.universityEmail.trim()
        return (studentId.isNotBlank() && clean.equals(studentId, ignoreCase = true)) ||
            (email.isNotBlank() && clean.equals(email, ignoreCase = true))
    }

    /** Member UI ids are `mem_{userId}_{serverId}` — peel back to the stable user id. */
    private fun extractMemberUserId(member: ServerMemberItem?, memberId: String, serverId: String): String {
        if (!member?.userId.isNullOrBlank()) return member!!.userId
        val raw = memberId.trim()
        if (raw.isBlank()) return ""
        val withoutMem = raw.removePrefix("mem_")
        if (serverId.isNotBlank() && withoutMem.endsWith("_$serverId")) {
            return withoutMem.removeSuffix("_$serverId")
        }
        // Fallback: strip trailing _srv… segment when serverId unknown
        val lastSrv = withoutMem.lastIndexOf("_srv")
        if (lastSrv > 0) return withoutMem.substring(0, lastSrv)
        return withoutMem
    }

    private fun formatTypingLabel(typers: List<ChannelTypingUser>): String? {
        val namedTypers = typers.filter { it.displayName.isRealProfileDisplayName() }
        if (namedTypers.isEmpty()) return null
        return when (namedTypers.size) {
            1 -> "${namedTypers[0].displayName} is typing…"
            2 -> "${namedTypers[0].displayName} and ${namedTypers[1].displayName} are typing…"
            else -> "${namedTypers[0].displayName} and ${namedTypers.size - 1} others are typing…"
        }
    }

    private fun currentSupabaseProfileName(): String? {
        val profile = _currentProfile.value ?: studentProfileRepository.studentProfile.value ?: return null
        val userId = profile.stableUserId()
        val known = studentProfileRepository.knownProfiles.value
        val knownProfile = known[userId]
            ?: known[userId.lowercase()]
            ?: known.values.firstOrNull { it.stableUserId().equals(userId, ignoreCase = true) }
        return knownProfile?.fullName?.takeIf(String::isRealProfileDisplayName)
    }

    private fun publishTyping(isTyping: Boolean) {
        typingHeartbeatJob?.cancel()
        val channel = _activeChatChannel.value ?: return
        val serverId = _selectedServerId.value
        val profile = _currentProfile.value
        val userId = profile?.stableUserId().orEmpty()
        if (userId.isBlank() || channel.id.isBlank()) return
        val displayName = currentSupabaseProfileName().orEmpty()
        if (isTyping && displayName.isBlank()) return
        val avatar = profile?.avatarUrl
        if (!isTyping) {
            viewModelScope.launch {
                channelChatRepository.setTyping(
                    serverId = serverId,
                    channelId = channel.id,
                    userId = userId,
                    avatarUrl = avatar,
                    isTyping = false
                )
            }
            return
        }
        // Heartbeat every 2s while composer has text
        typingHeartbeatJob = viewModelScope.launch {
            while (isActive) {
                channelChatRepository.setTyping(
                    serverId = serverId,
                    channelId = channel.id,
                    userId = userId,
                    avatarUrl = avatar,
                    isTyping = true
                )
                delay(2_000L)
            }
        }
    }

    private fun startChannelMessageStream(channelId: String) {
        channelMessagePollJob?.cancel()
        channelMessagePollJob = viewModelScope.launch {
            // Initial history pull
            pullChannelMessages(channelId, fullHistory = true)
            while (isActive) {
                // Fast poll only when WebSocket Realtime is disconnected; slow safety reconciliation otherwise.
                delay(if (realtimeClient.isConnected.value) 45_000L else 3_500L)
                pullChannelMessages(channelId, fullHistory = false)
            }
        }
    }

    private fun stopChannelMessageStream() {
        channelMessagePollJob?.cancel()
        channelMessagePollJob = null
    }

    private suspend fun hydrateChannelMessagesFromLocal(channelId: String) {
        val me = _currentProfile.value?.stableUserId().orEmpty()
        val local = channelChatRepository.loadLocalMessages(channelId)
        if (local.isEmpty()) return
        val mapped = local.map { mapRemoteChannelMessage(it, me) }
        var maxTs = channelMessageWatermarks[channelId] ?: 0L
        local.forEach { msg ->
            seenRemoteChannelMessageIds.add(msg.id)
            maxTs = maxOf(maxTs, msg.timestampEpochMs)
        }
        channelMessageWatermarks[channelId] = maxTs
        val existing = _channelMessages.value[channelId].orEmpty().associateBy { it.id }.toMutableMap()
        mapped.forEach { existing[it.id] = it }
        _channelMessages.value =
            _channelMessages.value + (channelId to existing.values.sortedBy { it.timestampEpochMs })
    }

    private fun flushPendingChannelMessages() {
        viewModelScope.launch {
            val pending = channelChatRepository.getPendingMessages()
            if (pending.isEmpty()) return@launch
            for (msg in pending) {
                val remote = channelChatRepository.sendMessage(
                    serverId = msg.serverId,
                    channelId = msg.channelId,
                    senderId = msg.senderId,
                    senderAvatarUrl = msg.senderAvatarUrl,
                    text = msg.text,
                    gifUrl = msg.gifUrl,
                    imageUrls = msg.imageUrls,
                    messageId = msg.id,
                    timestampEpochMs = msg.timestampEpochMs,
                    threadParentId = msg.threadParentId,
                    messageType = msg.messageType,
                    metadataJson = msg.metadataJson
                )
                if (remote.isSuccess) {
                    channelChatRepository.markDelivered(msg.id)
                } else {
                    val failure = remote.exceptionOrNull()
                    if (failure is com.campus.network.core.network.PostgrestHttpException && !failure.isTransient) {
                        channelChatRepository.markMessageFailed(msg.id)
                    }
                }
            }
        }
    }

    private suspend fun pullChannelMessages(channelId: String, fullHistory: Boolean) {
        val after = if (fullHistory) 0L else (channelMessageWatermarks[channelId] ?: 0L)
        val result = channelChatRepository.fetchMessages(channelId, afterEpochMs = after)
        val remote = result.getOrNull() ?: return
        if (remote.isEmpty()) return
        val me = _currentProfile.value?.stableUserId().orEmpty()
        // Durable local cache of whatever we pulled from remote
        channelChatRepository.cacheRemoteMessages(remote, me)
        val existing = _channelMessages.value[channelId].orEmpty().associateBy { it.id }.toMutableMap()
        var maxTs = channelMessageWatermarks[channelId] ?: 0L
        for (msg in remote) {
            maxTs = maxOf(maxTs, msg.timestampEpochMs)
            if (!seenRemoteChannelMessageIds.add(msg.id) && existing.containsKey(msg.id)) continue
            existing[msg.id] = mapRemoteChannelMessage(msg, me)
            // Bump unread when message arrives for a channel that isn't open
            val viewingThis = _viewMode.value == ChannelViewMode.CHANNEL_CHAT &&
                _activeChatChannel.value?.id == channelId
            if (!viewingThis && !msg.senderId.equals(me, ignoreCase = true)) {
                _serversList.value = _serversList.value.map { srv ->
                    srv.copy(
                        channels = srv.channels.map { ch ->
                            if (ch.id != channelId) ch
                            else ch.copy(
                                isUnread = true,
                                unreadBadgeCount = (ch.unreadBadgeCount + 1).coerceAtLeast(1)
                            )
                        }
                    )
                }
            }
        }
        channelMessageWatermarks[channelId] = maxTs
        val merged = existing.values.sortedBy { it.timestampEpochMs }
        _channelMessages.value = _channelMessages.value + (channelId to merged)
    }

    private fun mapRemoteChannelMessage(msg: RemoteChannelChatMessage, myUserId: String): ChannelMessage {
        val timeLabel = "Today at " + java.text.SimpleDateFormat("h:mm a", java.util.Locale.getDefault())
            .format(java.util.Date(msg.timestampEpochMs))
        val isMine = myUserId.isNotBlank() && msg.senderId.equals(myUserId, ignoreCase = true)
        return ChannelMessage(
            id = msg.id,
            authorName = msg.senderName,
            authorId = msg.senderId,
            authorAvatarRes = msg.senderAvatarUrl,
            authorColorHex = if (isMine) 0xFF003B68 else 0xFF1E1F22,
            timestamp = timeLabel,
            text = msg.text,
            gifUrl = msg.gifUrl,
            imageUris = msg.imageUrls,
            reactionCount = msg.reactionCount,
            timestampEpochMs = msg.timestampEpochMs,
            isMine = isMine,
            isPinned = msg.isPinned,
            threadParentId = msg.threadParentId,
            messageType = msg.messageType,
            metadataJson = msg.metadataJson,
            reactionsJson = msg.reactionsJson
        )
    }

    private suspend fun refreshChannelTypingOnce(serverId: String, focusChannelId: String?) {
        val me = _currentProfile.value?.stableUserId().orEmpty()
        val remote = when {
            !focusChannelId.isNullOrBlank() ->
                channelChatRepository.fetchTypingForChannel(focusChannelId).getOrNull().orEmpty()
            serverId.isNotBlank() ->
                channelChatRepository.fetchTypingForServer(serverId).getOrNull().orEmpty()
            else -> emptyList()
        }
        val grouped = remote
            .filter { !it.userId.equals(me, ignoreCase = true) }
            .groupBy { it.channelId }
            .mapValues { (_, users) ->
                users.distinctBy { it.userId }.map {
                    ChannelTypingUser(
                        userId = it.userId,
                        displayName = it.displayName,
                        avatarUrl = it.avatarUrl
                    )
                }
            }
        _typingByChannelId.value = if (focusChannelId.isNullOrBlank()) {
            grouped
        } else {
            val base = _typingByChannelId.value.toMutableMap()
            base.keys.filter { it != focusChannelId && it !in grouped }.forEach { base.remove(it) }
            grouped.forEach { (k, v) -> base[k] = v }
            if (focusChannelId !in grouped) base.remove(focusChannelId)
            base
        }
    }

    private fun startTypingPresencePoll(serverId: String, focusChannelId: String?) {
        channelTypingPollJob?.cancel()
        if (serverId.isBlank() && focusChannelId.isNullOrBlank()) return
        channelTypingPollJob = viewModelScope.launch {
            while (isActive) {
                refreshChannelTypingOnce(serverId, focusChannelId)
                delay(if (realtimeClient.isConnected.value) 15_000L else 2_500L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        channelMessagePollJob?.cancel()
        channelTypingPollJob?.cancel()
        typingHeartbeatJob?.cancel()
        realtimeClient.stop()
        voiceChannelManager.release()
    }
}

private data class ChannelsExtrasState(
    val settingsByServer: Map<String, ServerMemberSettings> = emptyMap(),
    val invitesByServer: Map<String, List<ServerInvite>> = emptyMap(),
    val bansByServer: Map<String, List<ServerBan>> = emptyMap(),
    val channelToEdit: ServerChannelItem? = null,
    val isServerGuideOpen: Boolean = false,
    val isChannelsAndRolesOpen: Boolean = false,
    val channelsAndRolesInitialTab: Int = 0,
    val activeThreadParent: ChannelMessage? = null,
    val isChannelSearchActive: Boolean = false,
    val channelSearchQuery: String = "",
    val channelSearchResults: List<ChannelMessage> = emptyList(),
    val isSearchingChannel: Boolean = false,
    val hasUserBoostedByServer: Map<String, Boolean> = emptyMap(),
    val memberSearchQuery: String = "",
    val memberSearchResults: List<ServerMemberItem>? = null,
    val isSearchingMembers: Boolean = false,
    val isVoiceSheetOpen: Boolean = false
)

private data class ServerJoinSlice(
    val studentProfile: StudentProfile?,
    val previewServerId: String?,
    val joinedServerIds: Set<String>,
    val isJoiningServer: Boolean,
    val loadingPreviewServerName: String?
)

private data class ServerStateSlice1(
    val viewMode: ChannelViewMode,
    val selectedServerId: String,
    val selectedChannelId: String,
    val isRailCollapsed: Boolean,
    val serverSearchQuery: String,
    val isServerProfileDrawerOpen: Boolean = false,
    val isAddServerSelected: Boolean = false,
    val studentProfile: StudentProfile? = null,
    val previewServerId: String? = null,
    val joinedServerIds: Set<String> = emptySet(),
    val isJoiningServer: Boolean = false,
    val loadingPreviewServerName: String? = null
)

private data class ServerStateSlice2(
    val activeChatChannel: ServerChannelItem?,
    val isMediaDrawerOpen: Boolean,
    val activeMediaTab: String,
    val channelMessages: Map<String, List<ChannelMessage>>,
    val channelProfileTab: String = "Members",
    val typingByChannelId: Map<String, List<ChannelTypingUser>> = emptyMap()
)

/** Tiny tuple helper for nested combine without Pair nesting. */
private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

private data class ServerManagementFlags(
    val isCreateChannelSheetOpen: Boolean,
    val isRulesSheetOpen: Boolean,
    val isServerInviteSheetOpen: Boolean,
    val isEditServerSettingsOpen: Boolean,
    val targetChannelCategory: String
)

private data class ServerManagementSlice(
    val isCreateChannelSheetOpen: Boolean,
    val isRulesSheetOpen: Boolean,
    val isServerInviteSheetOpen: Boolean,
    val isEditServerSettingsOpen: Boolean,
    val targetChannelCategory: String,
    val currentServerRules: List<ServerRule>,
    val currentServerInviteCode: String
)

private data class ServerMemberSlice(
    val serverMembers: Map<String, List<ServerMemberItem>>,
    val perServerProfiles: Map<String, PerServerProfile>,
    val selectedMember: ServerMemberItem?,
    val isEditServerProfileOpen: Boolean,
    val isServerMembersSheetOpen: Boolean,
    val filterChannelId: String?
)
