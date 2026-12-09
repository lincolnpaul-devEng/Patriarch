package com.campus.network.core.data

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseUpdatePayloadSerializationTest {

    private val json = Json { encodeDefaults = true }

    @Test
    fun typedSupabaseUpdateDtosSerializeWithoutAnyFallback() {
        val friendJson = json.encodeToString(
            FriendAcceptUpdateRow(
                status = "FRIENDS",
                dm_channel_id = "dm_a_b",
                last_interaction_epoch_ms = 1733730000000L,
                friend_display_name = "Lincoln Paul"
            )
        )
        assertTrue(friendJson.contains("\"status\":\"FRIENDS\""))
        assertTrue(friendJson.contains("\"last_interaction_epoch_ms\":1733730000000"))

        val roleJson = json.encodeToString(
            ServerMemberRoleUpdateRow(
                role = "ADMIN",
                role_title = "Lead",
                role_color_hex = 0xFF1E88E5L
            )
        )
        assertTrue(roleJson.contains("\"role\":\"ADMIN\""))

        val perServerJson = json.encodeToString(
            PerServerProfileUpsertRow(
                id = "srv:usr",
                server_id = "srv",
                user_id = "usr",
                nickname = "Jordan",
                tag = "CS",
                tag_color_hex = 0xFFA969FEL,
                role_title = "Member"
            )
        )
        assertTrue(perServerJson.contains("\"nickname\":\"Jordan\""))

        val serverSettingsJson = json.encodeToString(
            ServerSettingsUpdateRow(
                name = "TUK Devs",
                description = "Campus Builders",
                category = "Tech",
                avatar_res_name = "server_codesistency",
                banner_res_name = null
            )
        )
        assertTrue(serverSettingsJson.contains("\"name\":\"TUK Devs\""))

        val callStatusJson = json.encodeToString(
            CallSessionStatusUpdateRow(
                status = "ACTIVE",
                updated_at_epoch_ms = 1733730000123L
            )
        )
        assertTrue(callStatusJson.contains("\"status\":\"ACTIVE\""))

        val liveEndJson = json.encodeToString(
            LiveStreamEndUpdateRow(
                is_live = false,
                ended_at_epoch_ms = 1733730000999L,
                duration_seconds = 120,
                peak_viewers = 15,
                like_count = 42
            )
        )
        assertTrue(liveEndJson.contains("\"is_live\":false"))
        assertTrue(liveEndJson.contains("\"like_count\":42"))
    }
}
