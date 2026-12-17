package com.campus.network.feature.channels.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Signpost
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.data.ServerRepository
import com.campus.network.core.model.ServerBan
import com.campus.network.core.model.ServerGuideStep
import com.campus.network.core.model.ServerMemberSettings
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessiblePane
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.components.HomescreenOrange
import com.campus.network.feature.channels.ChannelMessage
import com.campus.network.feature.channels.ServerChannelItem
import com.campus.network.feature.channels.ServerItem
import com.campus.network.feature.channels.audio.VoiceChannelState
import com.campus.network.feature.channels.audio.VoiceConnectionState
import com.campus.network.feature.channels.model.ServerMemberItem
import org.json.JSONArray
import org.json.JSONObject

private fun defaultGuideStepsForServer(server: ServerItem): List<ServerGuideStep> = listOf(
    ServerGuideStep("step_rules", "Read #rules & Code of Conduct", "Review community guidelines before posting.", "rules"),
    ServerGuideStep("step_intro", "Say hello in #general", "Introduce yourself, your course, and your study goals.", "general"),
    ServerGuideStep("step_roles", "Pick your Campus Role Tags", "Let peers know what topics or teams you follow.", "announcements")
)

private fun parseGuideSteps(server: ServerItem): List<ServerGuideStep> {
    val parsed = runCatching {
        val arr = JSONArray(server.guideChecklistJson.ifBlank { "[]" })
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").ifBlank { "step_$i" }
                val title = obj.optString("title").trim()
                if (title.isNotBlank()) {
                    add(
                        ServerGuideStep(
                            id = id,
                            title = title,
                            description = obj.optString("description").trim(),
                            targetChannelName = obj.optString("targetChannelName", "general")
                        )
                    )
                }
            }
        }
    }.getOrDefault(emptyList())
    return parsed.ifEmpty { defaultGuideStepsForServer(server) }
}

private fun parseRoleTags(server: ServerItem): List<String> {
    val parsed = runCatching {
        val arr = JSONArray(server.roleTagsJson.ifBlank { "[]" })
        buildList {
            for (i in 0 until arr.length()) {
                arr.optString(i).trim().takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }.getOrDefault(emptyList())
    return parsed.ifEmpty {
        listOf("Study Group", "Announcements", "Events", "Project Peers", "Q&A Helper")
    }
}

/**
 * Interactive Server Guide bottom sheet: welcome brief, tracked onboarding checklist,
 * direct channel shortcuts, and Owner/Admin editing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerGuideSheet(
    server: ServerItem,
    settings: ServerMemberSettings,
    canManageGuide: Boolean,
    onDismiss: () -> Unit,
    onToggleStep: (stepId: String) -> Unit,
    onOpenChannelByName: (channelName: String) -> Unit,
    onSaveGuide: (welcomeMessage: String, checklistJson: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val steps = remember(server.id, server.guideChecklistJson) { parseGuideSteps(server) }
    var isEditing by remember { mutableStateOf(false) }
    var welcomeDraft by remember(server.id, server.guideWelcomeMessage) {
        mutableStateOf(
            server.guideWelcomeMessage.ifBlank {
                "Welcome to ${server.name}! Complete these steps to get plugged into conversations."
            }
        )
    }
    var newStepTitle by remember { mutableStateOf("") }
    val editableSteps = remember(server.id, server.guideChecklistJson) {
        mutableStateListOf<ServerGuideStep>().apply { addAll(steps) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HomescreenOrange,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .accessiblePane("Server Guide")
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Signpost, contentDescription = null, tint = Color(0xFF1E1F22))
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${server.name} Guide",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E1F22),
                        modifier = Modifier.accessibleHeading()
                    )
                    Text(
                        text = "${steps.count { it.id in settings.completedGuideSteps }} of ${steps.size} completed",
                        fontSize = 12.5.sp,
                        color = Color(0xFF475569)
                    )
                }
                if (canManageGuide) {
                    IconButton(onClick = { isEditing = !isEditing }, modifier = Modifier.accessibleTouchTarget()) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Server Guide", tint = Color(0xFF1E1F22))
                    }
                }
                IconButton(onClick = onDismiss, modifier = Modifier.accessibleTouchTarget()) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF1E1F22))
                }
            }

            Spacer(Modifier.height(12.dp))

            if (isEditing && canManageGuide) {
                OutlinedTextField(
                    value = welcomeDraft,
                    onValueChange = { welcomeDraft = it },
                    label = { Text("Welcome message") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
                Spacer(Modifier.height(10.dp))
                editableSteps.forEachIndexed { idx, step ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(step.title, modifier = Modifier.weight(1f), fontSize = 14.sp, color = Color(0xFF1E1F22))
                        IconButton(onClick = { editableSteps.removeAt(idx) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove step", tint = Color(0xFFDA373C))
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newStepTitle,
                        onValueChange = { newStepTitle = it },
                        label = { Text("Add checklist step") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            if (newStepTitle.isNotBlank()) {
                                editableSteps.add(
                                    ServerGuideStep(
                                        id = "step_${System.currentTimeMillis()}",
                                        title = newStepTitle.trim(),
                                        description = "",
                                        targetChannelName = "general"
                                    )
                                )
                                newStepTitle = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add step", tint = Color(0xFF1E1F22))
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        val arr = JSONArray()
                        editableSteps.forEach { s ->
                            arr.put(JSONObject().apply {
                                put("id", s.id)
                                put("title", s.title)
                                put("description", s.description)
                                put("targetChannelName", s.targetChannelName)
                            })
                        }
                        onSaveGuide(welcomeDraft.trim(), arr.toString())
                        isEditing = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                ) {
                    Text("Save Server Guide", color = Color.White, fontWeight = FontWeight.Bold)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF8FAFC),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = welcomeDraft,
                        fontSize = 14.sp,
                        color = Color(0xFF1E1F22),
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                steps.forEach { step ->
                    val done = step.id in settings.completedGuideSteps
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (done) Color(0xFFECFDF5) else Color.White,
                        border = BorderStroke(1.dp, if (done) Color(0xFF10B981) else Color(0xFFE2E8F0)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clickable { onToggleStep(step.id) }
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                                contentDescription = if (done) "Completed" else "Incomplete",
                                tint = if (done) Color(0xFF059669) else Color(0xFF64748B)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(step.title, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1F22))
                                if (step.description.isNotBlank()) {
                                    Text(step.description, fontSize = 12.5.sp, color = Color(0xFF475569))
                                }
                            }
                            TextButton(onClick = {
                                onDismiss()
                                onOpenChannelByName(step.targetChannelName)
                            }) {
                                Text("#${step.targetChannelName}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }
}

/**
 * Interactive "Channels & Roles" sheet:
 * Tab 0: Customize Role Tags (+ Admin tag editor)
 * Tab 1: Browse & Mute/Unmute Channels + Jump directly to any channel
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChannelsAndRolesSheet(
    server: ServerItem,
    settings: ServerMemberSettings,
    initialTab: Int,
    canManageRoles: Boolean,
    onDismiss: () -> Unit,
    onToggleRoleTag: (tag: String) -> Unit,
    onSaveRoleTags: (roleTagsJson: String) -> Unit,
    onToggleChannelMuted: (channelId: String) -> Unit,
    onSelectAndOpenChannel: (ServerChannelItem) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tabIndex by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    val tags = remember(server.id, server.roleTagsJson) { parseRoleTags(server) }
    var customTagDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HomescreenOrange,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .accessiblePane("Channels and Roles")
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Tune, contentDescription = null, tint = Color(0xFF1E1F22))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Channels & Roles",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22),
                    modifier = Modifier.weight(1f).accessibleHeading()
                )
                IconButton(onClick = onDismiss, modifier = Modifier.accessibleTouchTarget()) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF1E1F22))
                }
            }

            TabRow(selectedTabIndex = tabIndex, containerColor = Color.Transparent) {
                Tab(selected = tabIndex == 0, onClick = { tabIndex = 0 }, text = { Text("Customize Tags") })
                Tab(selected = tabIndex == 1, onClick = { tabIndex = 1 }, text = { Text("Browse Channels") })
            }

            Spacer(Modifier.height(14.dp))

            if (tabIndex == 0) {
                Text(
                    text = "Select the campus topic tags for your profile in ${server.name}:",
                    fontSize = 13.5.sp,
                    color = Color(0xFF334155)
                )
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tags.forEach { tag ->
                        val selected = tag in settings.selectedTags
                        FilterChip(
                            selected = selected,
                            onClick = { onToggleRoleTag(tag) },
                            label = { Text(tag, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium) }
                        )
                    }
                }
                if (canManageRoles) {
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = customTagDraft,
                            onValueChange = { customTagDraft = it },
                            label = { Text("Add server role tag") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val t = customTagDraft.trim()
                                if (t.isNotBlank() && t !in tags) {
                                    val updated = (tags + t)
                                    onSaveRoleTags(JSONArray(updated).toString())
                                    customTagDraft = ""
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                        ) {
                            Text("Add", color = Color.White)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(server.channels, key = { it.id }) { ch ->
                        val isMuted = ch.id in settings.mutedChannelIds
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onSelectAndOpenChannel(ch)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = when (ch.channelType) {
                                        "voice" -> Icons.Default.VolumeUp
                                        "announcements" -> Icons.Default.Campaign
                                        "rules" -> Icons.Default.Gavel
                                        else -> Icons.Default.Tag
                                    },
                                    contentDescription = null,
                                    tint = Color(0xFF475569),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ch.name, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1F22))
                                    Text(
                                        text = ch.categoryName + if (ch.minWriteRole != "MEMBER") " • ${ch.minWriteRole}+" else "",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (isMuted) {
                                        Icon(
                                            Icons.Default.NotificationsOff,
                                            contentDescription = "Muted",
                                            tint = Color(0xFFDC2626),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                    }
                                    Switch(
                                        checked = !isMuted,
                                        onCheckedChange = { onToggleChannelMuted(ch.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Channel Edit / Permissions / Delete sheet (Admin+ full edit; Members view details & mute toggle).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelSettingsSheet(
    channel: ServerChannelItem,
    canManageChannel: Boolean,
    isMuted: Boolean,
    onDismiss: () -> Unit,
    onSaveChannel: (name: String, topic: String, categoryName: String, minWriteRole: String) -> Unit,
    onDeleteChannel: () -> Unit,
    onToggleMute: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(channel.id) { mutableStateOf(channel.name) }
    var topic by remember(channel.id) { mutableStateOf(channel.topic) }
    var category by remember(channel.id) { mutableStateOf(channel.categoryName) }
    var minWriteRole by remember(channel.id) { mutableStateOf(channel.minWriteRole.ifBlank { "MEMBER" }) }
    var confirmDelete by remember { mutableStateOf(false) }

    val roleOptions = listOf(
        "MEMBER" to "Everyone",
        "CONTRIBUTOR" to "Contributor+",
        "MODERATOR" to "Moderator+",
        "ADMIN" to "Admin+"
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = HomescreenOrange,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .accessiblePane("Channel Settings")
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "#${channel.name} Settings",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22),
                    modifier = Modifier.weight(1f).accessibleHeading()
                )
                IconButton(onClick = onDismiss, modifier = Modifier.accessibleTouchTarget()) {
                    Icon(Icons.Default.Close, contentDescription = "Close", tint = Color(0xFF1E1F22))
                }
            }

            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.NotificationsOff, contentDescription = null, tint = Color(0xFF334155))
                    Spacer(Modifier.width(10.dp))
                    Text("Mute #${channel.name}", modifier = Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = Color(0xFF1E1F22))
                    Switch(checked = isMuted, onCheckedChange = { onToggleMute() })
                }
            }

            Spacer(Modifier.height(12.dp))

            if (canManageChannel) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.lowercase().replace(" ", "-").replace(Regex("[^a-z0-9_-]"), "") },
                    label = { Text("Channel Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.uppercase() },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Topic / Guidelines") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text("WHO CAN SEND MESSAGES", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF475569))
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    roleOptions.forEach { (roleCode, label) ->
                        FilterChip(
                            selected = minWriteRole.equals(roleCode, ignoreCase = true),
                            onClick = { minWriteRole = roleCode },
                            label = { Text(label) }
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { onSaveChannel(name, topic, category, minWriteRole) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5))
                ) {
                    Text("Save Channel Changes", color = Color.White, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    border = BorderStroke(1.dp, Color(0xFFDA373C)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDA373C))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Delete Channel", fontWeight = FontWeight.Bold)
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Channel Topic", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF64748B))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = channel.topic.ifBlank { "No topic set yet." },
                            fontSize = 14.sp,
                            color = Color(0xFF1E1F22)
                        )
                        if (channel.minWriteRole != "MEMBER") {
                            Spacer(Modifier.height(8.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF475569), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Posting restricted to ${channel.minWriteRole}+", fontSize = 12.5.sp, color = Color(0xFF475569))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete #${channel.name}?", fontWeight = FontWeight.Bold) },
            text = { Text("This deletes the channel and its message stream permanently for all members.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDelete = false
                        onDeleteChannel()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDA373C))
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Real Stream Video WebRTC Voice Channel Audio Room Sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceChannelSheet(
    voiceState: VoiceChannelState,
    onDismiss: () -> Unit,
    onToggleMic: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onLeaveVoice: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF111827),
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .accessiblePane("Voice Channel")
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = Color(0xFF22C55E))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = voiceState.channelName.ifBlank { "Voice Lounge" },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        modifier = Modifier.accessibleHeading()
                    )
                    val statusLabel = when (voiceState.connectionState) {
                        VoiceConnectionState.CONNECTING -> "Connecting to voice room..."
                        VoiceConnectionState.CONNECTED -> "Voice Connected (${voiceState.participants.size} in room)"
                        VoiceConnectionState.FAILED -> voiceState.errorMessage ?: "Connection failed"
                        VoiceConnectionState.IDLE -> "Idle"
                    }
                    Text(
                        text = statusLabel,
                        fontSize = 12.5.sp,
                        color = if (voiceState.connectionState == VoiceConnectionState.FAILED) Color(0xFFF87171) else Color(0xFF4ADE80)
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.accessibleTouchTarget()) {
                    Icon(Icons.Default.Close, contentDescription = "Minimize", tint = Color.White)
                }
            }

            if (voiceState.connectionState == VoiceConnectionState.CONNECTING) {
                Spacer(Modifier.height(16.dp))
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF4ADE80))
                }
            }

            Spacer(Modifier.height(14.dp))

            if (voiceState.participants.isEmpty() && voiceState.connectionState == VoiceConnectionState.CONNECTED) {
                Text(
                    text = "You are in the voice lounge. Other server members can join anytime.",
                    color = Color(0xFF94A3B8),
                    fontSize = 13.sp
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(voiceState.participants, key = { it.sessionId }) { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF1E293B))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(36.dp).clip(CircleShape)) {
                                CampusStudentAvatar(
                                    avatarUrl = p.avatarUrl,
                                    fullName = p.displayName.ifBlank { p.userId },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = p.displayName.ifBlank { p.userId } + if (p.isSelf) " (You)" else "",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (p.isAudioEnabled) Icons.Default.Mic else Icons.Default.MicOff,
                                contentDescription = if (p.isAudioEnabled) "Speaking" else "Muted",
                                tint = if (p.isAudioEnabled) Color(0xFF4ADE80) else Color(0xFFF87171)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Button(
                    onClick = onToggleMic,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState.isMicMuted) Color(0xFF334155) else Color(0xFF22C55E)
                    )
                ) {
                    Icon(if (voiceState.isMicMuted) Icons.Default.MicOff else Icons.Default.Mic, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (voiceState.isMicMuted) "Unmute" else "Mute")
                }

                Button(
                    onClick = onToggleSpeaker,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (voiceState.isSpeakerOn) Color(0xFF4F46E5) else Color(0xFF334155)
                    )
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (voiceState.isSpeakerOn) "Speaker On" else "Earpiece")
                }

                Button(
                    onClick = onLeaveVoice,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Icon(Icons.Default.CallEnd, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Leave")
                }
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

/**
 * Message Thread Sheet showing the parent message + real persisted replies + reply input.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelThreadSheet(
    parentMessage: ChannelMessage,
    replies: List<ChannelMessage>,
    canReply: Boolean,
    onDismiss: () -> Unit,
    onSendReply: (text: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var replyDraft by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .accessiblePane("Thread")
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Thread (${replies.size} ${if (replies.size == 1) "reply" else "replies"})",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E1F22),
                    modifier = Modifier.weight(1f).accessibleHeading()
                )
                IconButton(onClick = onDismiss, modifier = Modifier.accessibleTouchTarget()) {
                    Icon(Icons.Default.Close, contentDescription = "Close thread", tint = Color(0xFF1E1F22))
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF1F5F9),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = parentMessage.authorName.ifBlank { "Member" } + " • " + parentMessage.timestamp,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF475569)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(parentMessage.text, fontSize = 14.sp, color = Color(0xFF1E1F22))
                }
            }

            HorizontalDivider()

            LazyColumn(
                modifier = Modifier.fillMaxWidth().height(260.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(replies, key = { it.id }) { rep ->
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(
                            text = rep.authorName.ifBlank { "Member" } + " • " + rep.timestamp,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF334155)
                        )
                        Text(rep.text, fontSize = 14.sp, color = Color(0xFF1E1F22))
                    }
                }
            }

            if (canReply) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = replyDraft,
                        onValueChange = { replyDraft = it },
                        placeholder = { Text("Reply in thread...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (replyDraft.isNotBlank()) {
                                onSendReply(replyDraft.trim())
                                replyDraft = ""
                            }
                        }
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = Color(0xFF4F46E5))
                    }
                }
            }
        }
    }
}

@Composable
fun BannedMembersDialog(
    bans: List<ServerBan>,
    onDismiss: () -> Unit,
    onUnban: (userId: String) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Block, contentDescription = null, tint = Color(0xFFDC2626))
                Spacer(Modifier.width(8.dp))
                Text("Banned Members (${bans.size})", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            if (bans.isEmpty()) {
                Text("No members are currently banned from this server.", color = Color(0xFF475569))
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(240.dp)) {
                    items(bans, key = { it.id }) { ban ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ban.userId, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (ban.reason.isNotBlank()) {
                                    Text(ban.reason, fontSize = 12.sp, color = Color(0xFF64748B))
                                }
                            }
                            TextButton(onClick = { onUnban(ban.userId) }) {
                                Text("Unban", fontWeight = FontWeight.Bold, color = Color(0xFF4F46E5))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun TransferOwnershipDialog(
    serverName: String,
    eligibleMembers: List<ServerMemberItem>,
    onDismiss: () -> Unit,
    onConfirmTransfer: (newOwnerUserId: String) -> Unit
) {
    var selectedTarget by remember { mutableStateOf<ServerMemberItem?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = Color(0xFFD97706))
                Spacer(Modifier.width(8.dp))
                Text("Transfer Ownership", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            if (eligibleMembers.isEmpty()) {
                Text("No other members in $serverName are available to receive ownership.")
            } else if (selectedTarget == null) {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(240.dp)) {
                    items(eligibleMembers, key = { it.id }) { member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTarget = member }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = member.name.ifBlank { member.userId },
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(member.role.name, fontSize = 12.sp, color = Color(0xFF64748B))
                        }
                    }
                }
            } else {
                Text(
                    "Transfer full ownership of $serverName to ${selectedTarget!!.name.ifBlank { selectedTarget!!.userId }}? You will become an Admin."
                )
            }
        },
        confirmButton = {
            selectedTarget?.let { target ->
                Button(
                    onClick = { onConfirmTransfer(target.userId) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706))
                ) {
                    Text("Transfer Ownership", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (selectedTarget != null) selectedTarget = null else onDismiss()
            }) {
                Text(if (selectedTarget != null) "Back" else "Cancel")
            }
        }
    )
}

@Composable
fun ServerBoostDialog(
    serverName: String,
    boostCount: Int,
    hasUserBoosted: Boolean,
    onDismiss: () -> Unit,
    onToggleBoost: () -> Unit
) {
    val level = ServerRepository.boostLevelForCount(boostCount)
    val nextGoal = ServerRepository.nextBoostTargetForCount(boostCount)
    val progress = (boostCount.toFloat() / nextGoal.toFloat()).coerceIn(0f, 1f)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = Color(0xFFD946EF))
                Spacer(Modifier.width(8.dp))
                Text("Server Boosts", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (level == 0) "$boostCount Boosts • Working toward Level 1 (2 Boosts)"
                    else "Level $level Boost Active ($boostCount Boosts)",
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFD946EF)
                )
                LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Next tier threshold: $boostCount / $nextGoal boosts for $serverName.",
                    fontSize = 13.sp,
                    color = Color(0xFF4E5058)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onToggleBoost,
                colors = ButtonDefaults.buttonColors(containerColor = if (hasUserBoosted) Color(0xFF64748B) else Color(0xFFD946EF))
            ) {
                Text(if (hasUserBoosted) "Remove Boost" else "Boost Server", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
