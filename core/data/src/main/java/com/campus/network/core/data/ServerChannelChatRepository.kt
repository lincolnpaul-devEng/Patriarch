package com.campus.network.core.data

import com.campus.network.core.database.dao.ServerChannelMessageDao
import com.campus.network.core.database.entity.ServerChannelMessageEntity
import com.campus.network.core.model.SyncStatus
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.network.SupabaseSdkClientProvider
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.postgrest.rpc
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONArray
import org.json.JSONObject

@Serializable
data class ServerChannelMessageRow(
    val id: String = "",
    val server_id: String = "",
    val channel_id: String = "",
    val sender_id: String = "",
    val sender_name: String = "",
    val sender_avatar_url: String? = null,
    val text: String = "",
    val gif_url: String? = null,
    val image_urls: String? = null,
    val reaction_count: Int = 0,
    val timestamp_epoch_ms: Long = 0L,
    val is_pinned: Boolean = false,
    val thread_parent_id: String? = null,
    val message_type: String = "text",
    val metadata_json: JsonElement? = null,
    val reactions_json: JsonElement? = null
)

@Serializable
internal data class ToggleReactionRpcParams(val p_message_id: String, val p_emoji: String)

@Serializable
internal data class VotePollRpcParams(val p_message_id: String, val p_option_index: Int)

@Serializable
internal data class PinMessageUpdateRow(
    val is_pinned: Boolean,
    val pinned_at_epoch_ms: Long?
)

@Serializable
internal data class SearchChannelMessagesRpcParams(
    val p_channel_id: String,
    val p_query: String,
    val p_limit: Int = 40
)

@Serializable
data class ServerChannelTypingRow(
    val channel_id: String = "",
    val user_id: String = "",
    val server_id: String = "",
    val display_name: String = "",
    val avatar_url: String? = null,
    val updated_at_epoch_ms: Long = 0L
)

data class RemoteChannelChatMessage(
    val id: String,
    val serverId: String,
    val channelId: String,
    val senderId: String,
    val senderName: String,
    val senderAvatarUrl: String?,
    val text: String,
    val gifUrl: String?,
    val imageUrls: List<String>,
    val reactionCount: Int,
    val timestampEpochMs: Long,
    val isPending: Boolean,
    val isPinned: Boolean = false,
    val threadParentId: String? = null,
    val messageType: String = "text",
    val metadataJson: String = "{}",
    val reactionsJson: String = "{}"
)

data class RemoteChannelTypingUser(
    val channelId: String,
    val serverId: String,
    val userId: String,
    val displayName: String,
    val avatarUrl: String?,
    val updatedAtEpochMs: Long
)

/**
 * Server-channel chat: Room is offline cache only; Supabase upsert is required once online.
 */
class ServerChannelChatRepository(
    private val supabase: SupabaseClient = SupabaseSdkClientProvider.defaultClient,
    private val messageDao: ServerChannelMessageDao? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    private val profileNameResolver = SupabaseProfileNameResolver(supabase)

    suspend fun upsertLocalPending(
        serverId: String,
        channelId: String,
        senderId: String,
        senderName: String,
        senderAvatarUrl: String?,
        text: String,
        gifUrl: String? = null,
        imageUrls: List<String> = emptyList(),
        messageId: String,
        timestampEpochMs: Long,
        isMine: Boolean,
        threadParentId: String? = null,
        messageType: String = "text",
        metadataJson: String = "{}"
    ) = withContext(ioDispatcher) {
        val dao = messageDao ?: return@withContext
        dao.insertMessage(
            ServerChannelMessageEntity(
                id = messageId,
                serverId = serverId,
                channelId = channelId,
                senderId = senderId,
                senderName = senderName.takeIf(String::isRealProfileDisplayName).orEmpty(),
                senderAvatarUrl = senderAvatarUrl,
                text = text,
                gifUrl = gifUrl,
                imageUrlsJson = JSONArray(imageUrls).toString(),
                reactionCount = 0,
                timestampEpochMs = timestampEpochMs,
                isOptimistic = true,
                isDelivered = false,
                isMine = isMine,
                syncStatus = SyncStatus.PENDING.name,
                syncId = java.util.UUID.randomUUID().toString(),
                threadParentId = threadParentId,
                messageType = messageType,
                metadataJson = metadataJson.ifBlank { "{}" }
            )
        )
    }

    suspend fun loadLocalMessages(channelId: String): List<RemoteChannelChatMessage> =
        withContext(ioDispatcher) {
            val dao = messageDao ?: return@withContext emptyList()
            val messages = dao.getMessagesForChannel(channelId).map { it.toRemote() }
            val names = profileNameResolver.resolve(messages.map { it.senderId })
            messages.map { message ->
                message.copy(senderName = names[message.senderId.lowercase()].orEmpty())
            }
        }

    suspend fun cacheRemoteMessages(
        messages: List<RemoteChannelChatMessage>,
        myUserId: String
    ) = withContext(ioDispatcher) {
        val dao = messageDao ?: return@withContext
        if (messages.isEmpty()) return@withContext
        val entities = messages.map { message ->
            val isMine = myUserId.isNotBlank() &&
                message.senderId.equals(myUserId, ignoreCase = true)
            ServerChannelMessageEntity(
                id = message.id,
                serverId = message.serverId,
                channelId = message.channelId,
                senderId = message.senderId,
                senderName = message.senderName,
                senderAvatarUrl = message.senderAvatarUrl,
                text = message.text,
                gifUrl = message.gifUrl,
                imageUrlsJson = JSONArray(message.imageUrls).toString(),
                reactionCount = message.reactionCount,
                timestampEpochMs = message.timestampEpochMs,
                isOptimistic = false,
                isDelivered = true,
                isMine = isMine,
                isPinned = message.isPinned,
                threadParentId = message.threadParentId,
                messageType = message.messageType,
                metadataJson = message.metadataJson.ifBlank { "{}" },
                reactionsJson = message.reactionsJson.ifBlank { "{}" }
            )
        }
        dao.insertMessages(entities)
    }

    suspend fun markMessageDelivered(messageId: String) = withContext(ioDispatcher) {
        messageDao?.markMessageDelivered(messageId)
    }

    suspend fun markDelivered(messageId: String) = markMessageDelivered(messageId)

    suspend fun markMessageFailed(messageId: String) = withContext(ioDispatcher) {
        messageDao?.updateSyncStatus(messageId, null, com.campus.network.core.model.SyncStatus.FAILED.name)
    }

    suspend fun getPendingMessages(): List<RemoteChannelChatMessage> = withContext(ioDispatcher) {
        val dao = messageDao ?: return@withContext emptyList()
        dao.getPendingMessages().map { it.toRemote() }
    }

    suspend fun sendMessage(
        serverId: String,
        channelId: String,
        senderId: String,
        senderAvatarUrl: String?,
        text: String,
        gifUrl: String? = null,
        imageUrls: List<String> = emptyList(),
        messageId: String = "cmsg_${java.util.UUID.randomUUID()}",
        timestampEpochMs: Long = System.currentTimeMillis(),
        threadParentId: String? = null,
        messageType: String = "text",
        metadataJson: String = "{}"
    ): Result<RemoteChannelChatMessage> = dispatchMessage(
        serverId = serverId,
        channelId = channelId,
        senderId = senderId,
        senderAvatarUrl = senderAvatarUrl,
        text = text,
        gifUrl = gifUrl,
        imageUrls = imageUrls,
        messageId = messageId,
        timestampEpochMs = timestampEpochMs,
        threadParentId = threadParentId,
        messageType = messageType,
        metadataJson = metadataJson
    )

    suspend fun dispatchMessage(
        serverId: String,
        channelId: String,
        senderId: String,
        senderAvatarUrl: String?,
        text: String,
        gifUrl: String?,
        imageUrls: List<String>,
        messageId: String,
        timestampEpochMs: Long,
        threadParentId: String? = null,
        messageType: String = "text",
        metadataJson: String = "{}"
    ): Result<RemoteChannelChatMessage> = withContext(ioDispatcher) {
        val resolvedSenderName = try {
            profileNameResolver.resolve(listOf(senderId))[senderId.trim().lowercase()]
        } catch (error: Exception) {
            return@withContext Result.failure(error)
        } ?: return@withContext Result.failure(
            IllegalStateException("A Supabase profile name is required to send a channel message")
        )

        runCatching {
            val parsedMeta = Json.parseToJsonElement(metadataJson.ifBlank { "{}" })
            supabase.from("campus_server_channel_messages").upsert(
                ServerChannelMessageRow(
                    id = messageId,
                    server_id = serverId,
                    channel_id = channelId,
                    sender_id = senderId,
                    sender_name = resolvedSenderName,
                    sender_avatar_url = senderAvatarUrl,
                    text = text,
                    gif_url = gifUrl,
                    image_urls = JSONArray(imageUrls).toString(),
                    reaction_count = 0,
                    timestamp_epoch_ms = timestampEpochMs,
                    is_pinned = false,
                    thread_parent_id = threadParentId,
                    message_type = messageType,
                    metadata_json = parsedMeta
                )
            )
            RemoteChannelChatMessage(
                id = messageId,
                serverId = serverId,
                channelId = channelId,
                senderId = senderId,
                senderName = resolvedSenderName,
                senderAvatarUrl = senderAvatarUrl,
                text = text,
                gifUrl = gifUrl,
                imageUrls = imageUrls,
                reactionCount = 0,
                timestampEpochMs = timestampEpochMs,
                isPending = false,
                isPinned = false,
                threadParentId = threadParentId,
                messageType = messageType,
                metadataJson = metadataJson.ifBlank { "{}" },
                reactionsJson = "{}"
            )
        }
    }

    suspend fun fetchMessages(
        channelId: String,
        afterEpochMs: Long = 0L,
        limit: Int = 120
    ): Result<List<RemoteChannelChatMessage>> = withContext(ioDispatcher) {
        runCatching {
            val rawRows: List<ServerChannelMessageRow> = supabase.from("campus_server_channel_messages")
                .select(columns = Columns.ALL) {
                    filter {
                        eq("channel_id", channelId)
                        if (afterEpochMs > 0L) {
                            gt("timestamp_epoch_ms", afterEpochMs)
                        }
                    }
                    order(
                        "timestamp_epoch_ms",
                        order = if (afterEpochMs > 0L) Order.ASCENDING else Order.DESCENDING
                    )
                    limit(limit.toLong())
                }
                .decodeList<ServerChannelMessageRow>()
            val rows = if (afterEpochMs > 0L) rawRows else rawRows.reversed()

            val names = try {
                profileNameResolver.resolve(rows.map { it.sender_id })
            } catch (error: Exception) {
                return@runCatching emptyList<RemoteChannelChatMessage>()
            }

            rows.map { row ->
                val images = mutableListOf<String>()
                if (!row.image_urls.isNullOrBlank()) {
                    runCatching {
                        val arr = JSONArray(row.image_urls)
                        for (i in 0 until arr.length()) {
                            arr.optString(i).takeIf { it.isNotBlank() }?.let { images.add(it) }
                        }
                    }
                }
                RemoteChannelChatMessage(
                    id = row.id,
                    serverId = row.server_id,
                    channelId = row.channel_id,
                    senderId = row.sender_id,
                    senderName = names[row.sender_id.lowercase()].orEmpty(),
                    senderAvatarUrl = row.sender_avatar_url,
                    text = row.text,
                    gifUrl = row.gif_url,
                    imageUrls = images,
                    reactionCount = row.reaction_count,
                    timestampEpochMs = row.timestamp_epoch_ms,
                    isPending = false,
                    isPinned = row.is_pinned,
                    threadParentId = row.thread_parent_id,
                    messageType = row.message_type.ifBlank { "text" },
                    metadataJson = row.metadata_json?.toString() ?: "{}",
                    reactionsJson = row.reactions_json?.toString() ?: "{}"
                )
            }
        }
    }

    suspend fun toggleReaction(
        messageId: String,
        emoji: String
    ): Result<Pair<String, Int>> = withContext(ioDispatcher) {
        runCatching {
            val response = supabase.postgrest.rpc(
                "toggle_channel_message_reaction",
                ToggleReactionRpcParams(p_message_id = messageId, p_emoji = emoji)
            )
            val obj = Json.parseToJsonElement(response.data).jsonObject
            val reactionsJson = obj["reactions_json"]?.toString() ?: "{}"
            val reactionCount = obj["reaction_count"]?.jsonPrimitive?.intOrNull ?: 0
            messageDao?.updateReactions(messageId, reactionsJson, reactionCount)
            reactionsJson to reactionCount
        }
    }

    suspend fun votePoll(
        messageId: String,
        optionIndex: Int
    ): Result<String> = withContext(ioDispatcher) {
        runCatching {
            val response = supabase.postgrest.rpc(
                "vote_channel_poll",
                VotePollRpcParams(p_message_id = messageId, p_option_index = optionIndex)
            )
            val metaJson = response.data.ifBlank { "{}" }
            messageDao?.updateMetadata(messageId, metaJson)
            metaJson
        }
    }

    suspend fun togglePinMessage(messageId: String, isPinned: Boolean): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            supabase.from("campus_server_channel_messages").update(
                PinMessageUpdateRow(
                    is_pinned = isPinned,
                    pinned_at_epoch_ms = if (isPinned) System.currentTimeMillis() else null
                )
            ) {
                filter { eq("id", messageId) }
            }
            messageDao?.updatePin(messageId, isPinned)
            Unit
        }
    }

    suspend fun deleteMessage(messageId: String): Result<Unit> = withContext(ioDispatcher) {
        runCatching {
            supabase.from("campus_server_channel_messages").delete {
                filter { eq("id", messageId) }
            }
            messageDao?.deleteMessage(messageId)
            Unit
        }
    }

    suspend fun searchMessages(
        channelId: String,
        query: String,
        limit: Int = 40
    ): Result<List<RemoteChannelChatMessage>> = withContext(ioDispatcher) {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return@withContext Result.success(emptyList())
        val remoteAttempt = runCatching {
            val rows = supabase.postgrest.rpc(
                "search_channel_messages",
                SearchChannelMessagesRpcParams(p_channel_id = channelId, p_query = cleanQuery, p_limit = limit)
            ).decodeList<ServerChannelMessageRow>()
            val names = profileNameResolver.resolve(rows.map { it.sender_id })
            rows.map { row ->
                val images = mutableListOf<String>()
                if (!row.image_urls.isNullOrBlank()) {
                    runCatching {
                        val arr = JSONArray(row.image_urls)
                        for (i in 0 until arr.length()) {
                            arr.optString(i).takeIf { it.isNotBlank() }?.let { images.add(it) }
                        }
                    }
                }
                RemoteChannelChatMessage(
                    id = row.id,
                    serverId = row.server_id,
                    channelId = row.channel_id,
                    senderId = row.sender_id,
                    senderName = names[row.sender_id.lowercase()].orEmpty(),
                    senderAvatarUrl = row.sender_avatar_url,
                    text = row.text,
                    gifUrl = row.gif_url,
                    imageUrls = images,
                    reactionCount = row.reaction_count,
                    timestampEpochMs = row.timestamp_epoch_ms,
                    isPending = false,
                    isPinned = row.is_pinned,
                    threadParentId = row.thread_parent_id,
                    messageType = row.message_type.ifBlank { "text" },
                    metadataJson = row.metadata_json?.toString() ?: "{}",
                    reactionsJson = row.reactions_json?.toString() ?: "{}"
                )
            }
        }
        if (remoteAttempt.isSuccess) return@withContext remoteAttempt
        runCatching {
            val localRows = messageDao?.searchMessages(channelId, cleanQuery, limit).orEmpty().map { it.toRemote() }
            val names = profileNameResolver.resolve(localRows.map { it.senderId })
            localRows.map { it.copy(senderName = names[it.senderId.lowercase()].orEmpty()) }
        }
    }

    suspend fun setTyping(
        serverId: String,
        channelId: String,
        userId: String,
        avatarUrl: String?,
        isTyping: Boolean
    ): Result<Unit> = withContext(ioDispatcher) {
        if (channelId.isBlank() || userId.isBlank()) {
            return@withContext Result.success(Unit)
        }
        runCatching {
            if (!isTyping) {
                supabase.from("campus_channel_typing").delete {
                    filter {
                        eq("channel_id", channelId)
                        eq("user_id", userId)
                    }
                }
            } else {
                val resolvedDisplayName = try {
                    profileNameResolver.resolve(listOf(userId))[userId.trim().lowercase()]
                } catch (error: Exception) {
                    return@withContext Result.failure(error)
                } ?: return@withContext Result.failure(
                    IllegalStateException("A Supabase profile name is required to publish channel typing")
                )
                supabase.from("campus_channel_typing").upsert(
                    ServerChannelTypingRow(
                        channel_id = channelId,
                        user_id = userId,
                        server_id = serverId,
                        display_name = resolvedDisplayName,
                        avatar_url = avatarUrl,
                        updated_at_epoch_ms = System.currentTimeMillis()
                    )
                )
            }
            Unit
        }
    }

    suspend fun fetchTypingForChannel(
        channelId: String,
        fresherThanEpochMs: Long = System.currentTimeMillis() - 4_500L
    ): Result<List<RemoteChannelTypingUser>> = withContext(ioDispatcher) {
        runCatching {
            val rows: List<ServerChannelTypingRow> = supabase.from("campus_channel_typing")
                .select(columns = Columns.ALL) {
                    filter {
                        eq("channel_id", channelId)
                        gt("updated_at_epoch_ms", fresherThanEpochMs)
                    }
                    order("updated_at_epoch_ms", order = Order.DESCENDING)
                    limit(20)
                }
                .decodeList<ServerChannelTypingRow>()
            val names = profileNameResolver.resolve(rows.map { it.user_id })
            rows.map { row ->
                RemoteChannelTypingUser(
                    channelId = row.channel_id,
                    serverId = row.server_id,
                    userId = row.user_id,
                    displayName = names[row.user_id.lowercase()].orEmpty(),
                    avatarUrl = row.avatar_url,
                    updatedAtEpochMs = row.updated_at_epoch_ms
                )
            }
        }
    }

    suspend fun fetchTypingForServer(
        serverId: String,
        fresherThanEpochMs: Long = System.currentTimeMillis() - 4_500L
    ): Result<List<RemoteChannelTypingUser>> = withContext(ioDispatcher) {
        runCatching {
            val rows: List<ServerChannelTypingRow> = supabase.from("campus_channel_typing")
                .select(columns = Columns.ALL) {
                    filter {
                        eq("server_id", serverId)
                        gt("updated_at_epoch_ms", fresherThanEpochMs)
                    }
                    order("updated_at_epoch_ms", order = Order.DESCENDING)
                    limit(40)
                }
                .decodeList<ServerChannelTypingRow>()
            val names = profileNameResolver.resolve(rows.map { it.user_id })
            rows.map { row ->
                RemoteChannelTypingUser(
                    channelId = row.channel_id,
                    serverId = row.server_id,
                    userId = row.user_id,
                    displayName = names[row.user_id.lowercase()].orEmpty(),
                    avatarUrl = row.avatar_url,
                    updatedAtEpochMs = row.updated_at_epoch_ms
                )
            }
        }
    }

    private fun ServerChannelMessageEntity.toRemote(): RemoteChannelChatMessage {
        val images = mutableListOf<String>()
        runCatching {
            val arr = JSONArray(imageUrlsJson)
            for (i in 0 until arr.length()) {
                arr.optString(i).takeIf { it.isNotBlank() }?.let { images.add(it) }
            }
        }
        return RemoteChannelChatMessage(
            id = id,
            serverId = serverId,
            channelId = channelId,
            senderId = senderId,
            senderName = senderName.takeIf(String::isRealProfileDisplayName).orEmpty(),
            senderAvatarUrl = senderAvatarUrl,
            text = text,
            gifUrl = gifUrl,
            imageUrls = images,
            reactionCount = reactionCount,
            timestampEpochMs = timestampEpochMs,
            isPending = isOptimistic || !isDelivered,
            isPinned = isPinned,
            threadParentId = threadParentId,
            messageType = messageType.ifBlank { "text" },
            metadataJson = metadataJson.ifBlank { "{}" },
            reactionsJson = reactionsJson.ifBlank { "{}" }
        )
    }

    companion object {
        fun parsePollMetadata(metadataJson: String): Pair<String, List<String>>? = runCatching {
            val obj = JSONObject(metadataJson.ifBlank { "{}" })
            val q = obj.optString("question", "").trim()
            val optsArr = obj.optJSONArray("options") ?: return@runCatching null
            val opts = buildList {
                for (i in 0 until optsArr.length()) {
                    optsArr.optString(i).takeIf { it.isNotBlank() }?.let(::add)
                }
            }
            if (q.isBlank() || opts.size < 2) null else (q to opts)
        }.getOrNull()

        fun countReactionTotal(reactionsJson: String): Int = runCatching {
            val obj = JSONObject(reactionsJson.ifBlank { "{}" })
            var total = 0
            val keys = obj.keys()
            while (keys.hasNext()) {
                val arr = obj.optJSONArray(keys.next())
                if (arr != null) total += arr.length()
            }
            total
        }.getOrDefault(0)
    }
}
