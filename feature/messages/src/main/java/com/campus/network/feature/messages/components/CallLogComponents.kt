package com.campus.network.feature.messages.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.model.CallLogCodec
import com.campus.network.core.model.CallLogDirection
import com.campus.network.core.model.CallLogMetadata
import com.campus.network.core.model.CallLogOutcome
import com.campus.network.core.model.CallMediaKind
import com.campus.network.core.model.sanitizeUserFacingName
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.components.CampusStudentAvatar
import com.campus.network.core.ui.components.MessageThreadRowSkeleton
import com.campus.network.feature.messages.CallHistoryEntry
import com.campus.network.feature.messages.ConversationThread
import com.campus.network.feature.messages.ThreadCategory
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val MissedRed = Color(0xFFDC2626)
private val AnsweredGreen = Color(0xFF16A34A)
private val CallOutgoingSurface = Color(0xFFEEF2FF)
private val CallOutgoingBorder = Color(0xFFC7D2FE)
private val CallMissedSurface = Color(0xFFFEF2F2)
private val CallMissedBorder = Color(0xFFFECACA)
private val CallNeutralSurface = Color(0xFFFFFFFF)
private val CallNeutralBorder = Color(0xFFE2E8F0)

/**
 * WhatsApp-style in-chat call log card showing media kind, direction, outcome/duration,
 * and one-tap call-back.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CallLogChatBubble(
    timestampEpochMs: Long,
    isMine: Boolean,
    callLog: CallLogMetadata,
    onCallBack: (isVideo: Boolean) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isVideo = callLog.mediaKind == CallMediaKind.VIDEO
    val isMissedIncoming = callLog.direction == CallLogDirection.INCOMING &&
        callLog.outcome == CallLogOutcome.MISSED
    val isAlertOutcome = callLog.outcome != CallLogOutcome.COMPLETED

    val containerColor = when {
        isMissedIncoming -> CallMissedSurface
        isMine -> CallOutgoingSurface
        else -> CallNeutralSurface
    }
    val borderColor = when {
        isMissedIncoming -> CallMissedBorder
        isMine -> CallOutgoingBorder
        else -> CallNeutralBorder
    }
    val accentTint = if (isAlertOutcome) MissedRed else AnsweredGreen
    val badgeBg = if (isAlertOutcome) Color(0xFFFEE2E2) else Color(0xFFDCFCE7)

    val title = when {
        isMissedIncoming && isVideo -> "Missed video call"
        isMissedIncoming -> "Missed voice call"
        isVideo -> "Video call"
        else -> "Voice call"
    }
    val subtitle = when (callLog.outcome) {
        CallLogOutcome.COMPLETED -> {
            val human = CallLogCodec.formatHumanDuration(callLog.durationSeconds)
            if (human.isNotBlank()) human else if (isMine) "Outgoing" else "Incoming"
        }
        CallLogOutcome.MISSED -> if (callLog.direction == CallLogDirection.OUTGOING) "No answer" else "Tap to call back"
        CallLogOutcome.DECLINED -> "Declined"
        CallLogOutcome.FAILED -> "Call failed"
    }
    val arrowIcon = when {
        isMissedIncoming -> Icons.AutoMirrored.Filled.CallMissed
        callLog.direction == CallLogDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
        else -> Icons.AutoMirrored.Filled.CallReceived
    }
    val timeLabel = remember(timestampEpochMs) {
        if (timestampEpochMs <= 0L) "Just now"
        else SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(timestampEpochMs))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = 0.5.dp,
            modifier = Modifier
                .widthIn(min = 216.dp, max = 278.dp)
                .semantics {
                    contentDescription = "$title, $subtitle, $timeLabel. Tap to call back."
                    customActions = listOf(
                        CustomAccessibilityAction("Message actions") {
                            onLongClick()
                            true
                        }
                    )
                }
                .combinedClickable(
                    onClick = { onCallBack(isVideo) },
                    onLongClick = onLongClick
                )
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMissedIncoming) MissedRed else Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = arrowIcon,
                            contentDescription = null,
                            tint = accentTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = Color(0xFF475569),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = timeLabel,
                        fontSize = 11.sp,
                        color = Color(0xFF64748B)
                    )
                }
            }
        }
    }
}

/**
 * Dedicated WhatsApp-style Recent Calls tab content with All/Missed filter chips,
 * search support, call-back buttons, and clean empty states.
 */
@Composable
fun CallsHistoryTabContent(
    calls: List<CallHistoryEntry>,
    isLoading: Boolean,
    searchQuery: String,
    onCallRowClick: (CallHistoryEntry) -> Unit,
    onVoiceCallClick: (CallHistoryEntry) -> Unit,
    onVideoCallClick: (CallHistoryEntry) -> Unit,
    onStartNewCall: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterIndex by remember { mutableIntStateOf(0) } // 0 = All, 1 = Missed

    val filteredCalls = remember(calls, filterIndex, searchQuery) {
        val cleanQuery = searchQuery.trim()
        calls.filter { entry ->
            val matchesFilter = when (filterIndex) {
                1 -> entry.direction == CallLogDirection.INCOMING && entry.outcome == CallLogOutcome.MISSED
                else -> true
            }
            val safeName = sanitizeUserFacingName(entry.peerName)
            val kindLabel = if (entry.mediaKind == CallMediaKind.VIDEO) "video" else "voice"
            val matchesQuery = cleanQuery.isBlank() ||
                safeName.contains(cleanQuery, ignoreCase = true) ||
                kindLabel.contains(cleanQuery, ignoreCase = true) ||
                entry.outcome.name.contains(cleanQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Sub-filter chips: All | Missed
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CallFilterChip(
                label = "All",
                selected = filterIndex == 0,
                onClick = { filterIndex = 0 }
            )
            val missedTotal = calls.count {
                it.direction == CallLogDirection.INCOMING && it.outcome == CallLogOutcome.MISSED
            }
            CallFilterChip(
                label = if (missedTotal > 0) "Missed ($missedTotal)" else "Missed",
                selected = filterIndex == 1,
                onClick = { filterIndex = 1 }
            )
        }

        if (isLoading && calls.isEmpty()) {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 4.dp, bottom = 80.dp)
            ) {
                items(6) {
                    MessageThreadRowSkeleton()
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = Color(0xFFF2F3F5),
                        modifier = Modifier.padding(start = 72.dp)
                    )
                }
            }
        } else if (filteredCalls.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF2F3F5)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (filterIndex == 1) Icons.AutoMirrored.Filled.CallMissed else Icons.Default.Call,
                            contentDescription = null,
                            tint = Color(0xFF80848E),
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Text(
                        text = if (filterIndex == 1) "No missed calls" else "No recent calls",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF1E1F22)
                    )
                    Text(
                        text = if (filterIndex == 1) {
                            "Calls you missed from friends will show up here."
                        } else {
                            "Voice and video calls with classmates appear here automatically."
                        },
                        fontSize = 13.sp,
                        color = Color(0xFF5C6470),
                        textAlign = TextAlign.Center
                    )
                    if (filterIndex == 0 && searchQuery.isBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Button(
                            onClick = onStartNewCall,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF5865F2)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Call,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start a Call", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(top = 2.dp, bottom = 84.dp)
            ) {
                items(filteredCalls, key = { it.sessionId }) { entry ->
                    CallHistoryRow(
                        entry = entry,
                        onRowClick = { onCallRowClick(entry) },
                        onCallBackClick = {
                            if (entry.mediaKind == CallMediaKind.VIDEO) {
                                onVideoCallClick(entry)
                            } else {
                                onVoiceCallClick(entry)
                            }
                        }
                    )
                    HorizontalDivider(
                        thickness = 0.6.dp,
                        color = Color(0xFFF2F3F5),
                        modifier = Modifier.padding(start = 72.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CallFilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (selected) Color(0xFFEEF2FF) else Color(0xFFF2F3F5),
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) Color(0xFF5865F2) else Color.Transparent
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color(0xFF4338CA) else Color(0xFF475569),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun CallHistoryRow(
    entry: CallHistoryEntry,
    onRowClick: () -> Unit,
    onCallBackClick: () -> Unit
) {
    val realName = sanitizeUserFacingName(entry.peerName)
    val isMissedIncoming = entry.direction == CallLogDirection.INCOMING &&
        entry.outcome == CallLogOutcome.MISSED
    val isAlertOutcome = entry.outcome != CallLogOutcome.COMPLETED
    val arrowTint = if (isAlertOutcome) MissedRed else AnsweredGreen
    val arrowIcon = when {
        isMissedIncoming -> Icons.AutoMirrored.Filled.CallMissed
        entry.direction == CallLogDirection.OUTGOING -> Icons.AutoMirrored.Filled.CallMade
        else -> Icons.AutoMirrored.Filled.CallReceived
    }
    val detailText = buildString {
        append(formatRelativeCallTimestamp(entry.timestampEpochMs))
        val duration = CallLogCodec.formatHumanDuration(entry.durationSeconds)
        when (entry.outcome) {
            CallLogOutcome.COMPLETED -> if (duration.isNotBlank()) append(" · $duration")
            CallLogOutcome.MISSED -> append(
                if (entry.direction == CallLogDirection.OUTGOING) " · No answer" else " · Missed"
            )
            CallLogOutcome.DECLINED -> append(" · Declined")
            CallLogOutcome.FAILED -> append(" · Failed")
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .accessibleTouchTarget(minHeight = 60.dp)
            .semantics(mergeDescendants = true) { role = Role.Button }
            .clickable(onClick = onRowClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CampusStudentAvatar(
            avatarUrl = entry.peerAvatarUrl,
            fullName = realName,
            modifier = Modifier.size(46.dp),
            shape = RoundedCornerShape(16.dp),
            initialsColor = Color.White,
            backgroundColor = if (entry.isPeerAccountUnavailable) Color(0xFF94A3B8) else Color(0xFF5865F2),
            fontSize = 15.sp
        )

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            if (realName.isNotBlank()) {
                Text(
                    text = realName,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isMissedIncoming) MissedRed else Color(0xFF1E1F22),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else if (entry.isPeerAccountUnavailable) {
                Text(
                    text = "Deleted account",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(124.dp)
                        .height(14.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFFE5E7EB))
                )
            }

            Spacer(modifier = Modifier.height(3.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = arrowIcon,
                    contentDescription = null,
                    tint = arrowTint,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = detailText,
                    fontSize = 12.5.sp,
                    color = Color(0xFF475569),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!entry.isPeerAccountUnavailable) {
            IconButton(
                onClick = onCallBackClick,
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = if (entry.mediaKind == CallMediaKind.VIDEO) {
                        Icons.Default.Videocam
                    } else {
                        Icons.Default.Call
                    },
                    contentDescription = if (entry.mediaKind == CallMediaKind.VIDEO) {
                        "Call back with video"
                    } else {
                        "Call back with voice"
                    },
                    tint = Color(0xFF5865F2),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallHistoryDetailSheet(
    entry: CallHistoryEntry,
    onDismiss: () -> Unit,
    onVoiceCall: () -> Unit,
    onVideoCall: () -> Unit,
    onOpenChat: () -> Unit
) {
    val realName = sanitizeUserFacingName(entry.peerName)
    val outcomeLabel = when (entry.outcome) {
        CallLogOutcome.COMPLETED -> {
            val dur = CallLogCodec.formatHumanDuration(entry.durationSeconds)
            val prefix = if (entry.direction == CallLogDirection.OUTGOING) "Outgoing" else "Incoming"
            if (dur.isNotBlank()) "$prefix · $dur" else prefix
        }
        CallLogOutcome.MISSED -> if (entry.direction == CallLogDirection.OUTGOING) "No answer" else "Missed call"
        CallLogOutcome.DECLINED -> "Declined"
        CallLogOutcome.FAILED -> "Call failed"
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CampusStudentAvatar(
                avatarUrl = entry.peerAvatarUrl,
                fullName = realName,
                modifier = Modifier.size(64.dp),
                shape = CircleShape,
                initialsColor = Color.White,
                backgroundColor = Color(0xFF5865F2),
                fontSize = 20.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = realName.ifBlank { if (entry.isPeerAccountUnavailable) "Deleted account" else "Call details" },
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E1F22)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${if (entry.mediaKind == CallMediaKind.VIDEO) "Video call" else "Voice call"} · $outcomeLabel",
                fontSize = 13.sp,
                color = Color(0xFF475569)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = formatRelativeCallTimestamp(entry.timestampEpochMs),
                fontSize = 12.sp,
                color = Color(0xFF64748B)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SheetActionPill(
                    icon = Icons.Default.Call,
                    label = "Voice",
                    enabled = !entry.isPeerAccountUnavailable,
                    onClick = onVoiceCall,
                    modifier = Modifier.weight(1f)
                )
                SheetActionPill(
                    icon = Icons.Default.Videocam,
                    label = "Video",
                    enabled = !entry.isPeerAccountUnavailable,
                    onClick = onVideoCall,
                    modifier = Modifier.weight(1f)
                )
                SheetActionPill(
                    icon = Icons.Default.Forum,
                    label = "Message",
                    enabled = true,
                    onClick = onOpenChat,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun SheetActionPill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (enabled) Color(0xFFF1F5F9) else Color(0xFFF8FAFC),
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (enabled) Color(0xFF5865F2) else Color(0xFF94A3B8),
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) Color(0xFF1E1F22) else Color(0xFF94A3B8)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewCallContactSheet(
    threads: List<ConversationThread>,
    onDismiss: () -> Unit,
    onVoiceCall: (ConversationThread) -> Unit,
    onVideoCall: (ConversationThread) -> Unit
) {
    val callableThreads = remember(threads) {
        threads.filter {
            it.category == ThreadCategory.DIRECT &&
                it.peerUserId.isNotBlank() &&
                !it.isPeerAccountUnavailable &&
                sanitizeUserFacingName(it.peerName).isNotBlank()
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 14.dp)
        ) {
            Text(
                text = "New Call",
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF1E1F22),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
            )
            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE5E7EB))

            if (callableThreads.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Start a conversation in Inbox first to place a call.",
                        fontSize = 13.5.sp,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(vertical = 6.dp)
                ) {
                    items(callableThreads, key = { it.id }) { thread ->
                        val name = sanitizeUserFacingName(thread.peerName)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CampusStudentAvatar(
                                avatarUrl = thread.avatarUrl,
                                fullName = name,
                                modifier = Modifier.size(42.dp),
                                shape = RoundedCornerShape(14.dp),
                                initialsColor = Color.White,
                                backgroundColor = Color(0xFF5865F2),
                                fontSize = 14.sp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF1E1F22),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onVoiceCall(thread) },
                                modifier = Modifier.accessibleTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Voice call $name",
                                    tint = Color(0xFF5865F2),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { onVideoCall(thread) },
                                modifier = Modifier.accessibleTouchTarget()
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Videocam,
                                    contentDescription = "Video call $name",
                                    tint = Color(0xFF5865F2),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatRelativeCallTimestamp(epochMs: Long): String {
    if (epochMs <= 0L) return "Recent"
    val locale = Locale.getDefault()
    val timeStr = SimpleDateFormat("h:mm a", locale).format(Date(epochMs))
    val targetCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val todayCal = Calendar.getInstance()
    val yesterdayCal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }

    return when {
        targetCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) ->
            "Today, $timeStr"
        targetCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR) ->
            "Yesterday, $timeStr"
        else -> {
            val dateStr = SimpleDateFormat("MMM d", locale).format(Date(epochMs))
            "$dateStr, $timeStr"
        }
    }
}
