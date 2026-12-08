package com.campus.network.feature.messages

import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.homescreenDotGrid
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.components.CampusStudentAvatar

/**
 * Campus-style directory to find students with accounts and send / accept friend requests.
 */
@Composable
fun FindFriendsScreen(
    uiState: MessagesUiState,
    onEvent: (MessagesEvent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    LaunchedEffect(uiState.findFriendsFeedback) {
        if (!uiState.findFriendsFeedback.isNullOrBlank()) {
            kotlinx.coroutines.delay(2_400L)
            onEvent(MessagesEvent.DismissFindFriendsFeedback())
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(HomescreenPurple).homescreenDotGrid()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White)
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.accessibleTouchTarget()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Back",
                    tint = Color(0xFF0F172A),
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Find Friends",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0F172A),
                    modifier = Modifier.accessibleHeading()
                )
                Text(
                    text = "Students on Campus Network",
                    fontSize = 14.sp,
                    color = Color(0xFF334155)
                )
            }
            Icon(
                imageVector = Icons.Default.PersonSearch,
                contentDescription = null,
                tint = Color(0xFF5865F2),
                modifier = Modifier
                    .padding(end = 12.dp)
                    .size(24.dp)
            )
        }

        Surface(
            color = Color.White,
            shadowElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFFF1F5F9))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = Color(0xFF64748B),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicTextField(
                    value = uiState.findFriendsQuery,
                    onValueChange = { onEvent(MessagesEvent.FindFriendsQueryChanged(it)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    textStyle = TextStyle(
                        fontSize = 15.sp,
                        color = Color(0xFF0F172A),
                        fontWeight = FontWeight.Medium
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .semantics { contentDescription = "Search by name or campus email" },
                    decorationBox = { inner ->
                        if (uiState.findFriendsQuery.isBlank()) {
                            Text(
                                text = "Search by name or campus email",
                                color = Color(0xFF475569),
                                fontSize = 15.5.sp
                            )
                        }
                        inner()
                    }
                )
                if (uiState.findFriendsQuery.isNotEmpty()) {
                    IconButton(
                        onClick = { onEvent(MessagesEvent.FindFriendsQueryChanged("")) },
                        modifier = Modifier.accessibleTouchTarget()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Clear search",
                            tint = Color(0xFF475569),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        uiState.findFriendsFeedback?.let { feedback ->
            Text(
                text = feedback,
                color = Color(0xFF166534),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .fillMaxWidth()
                    .accessibleLiveRegion(assertive = false)
                    .background(Color(0xFFDCFCE7))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        when {
            uiState.isFindFriendsLoading && uiState.discoverablePeers.isEmpty() -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color(0xFF4F46E5),
                        modifier = Modifier.semantics { contentDescription = "Loading campus students" }
                    )
                }
            }
            uiState.discoverablePeers.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.School,
                        contentDescription = null,
                        tint = Color(0xFF1F1233),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No campus peers found",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = Color(0xFF0B0612)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try another search, or ask classmates to join Campus Network.",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF1F1233),
                        lineHeight = 21.sp
                    )
                }
            }
            else -> {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Text(
                            text = "${uiState.discoverablePeers.size} students",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1F1233),
                            modifier = Modifier.padding(start = 4.dp, bottom = 2.dp)
                        )
                    }
                    items(uiState.discoverablePeers, key = { it.userId }) { peer ->
                        CampusPeerFriendCard(
                            peer = peer,
                            onAddFriend = {
                                onEvent(
                                    MessagesEvent.SendCampusFriendRequest(
                                        peerUserId = peer.userId,
                                        peerName = peer.fullName
                                    )
                                )
                            },
                            onAccept = {
                                onEvent(
                                    MessagesEvent.AcceptCampusFriendRequest(
                                        peerUserId = peer.userId,
                                        peerName = peer.fullName
                                    )
                                )
                            },
                            onMessage = {
                                onEvent(
                                    MessagesEvent.MessageCampusFriend(
                                        peerUserId = peer.userId,
                                        peerName = peer.fullName,
                                        avatarUrl = peer.avatarUrl
                                    )
                                )
                            }
                        )
                    }
                    item { Spacer(modifier = Modifier.height(24.dp)) }
                }
            }
        }
    }
}

@Composable
private fun CampusPeerFriendCard(
    peer: DiscoverableCampusPeer,
    onAddFriend: () -> Unit,
    onAccept: () -> Unit,
    onMessage: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        shadowElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                CampusStudentAvatar(
                    avatarUrl = peer.avatarUrl,
                    fullName = peer.fullName,
                    modifier = Modifier.fillMaxSize(),
                    backgroundColor = Color(0xFF4F46E5),
                    initialsColor = Color.White,
                    fontSize = 16.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = peer.fullName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = Color(0xFF0B0612),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = peer.handle,
                    fontSize = 14.sp,
                    color = Color(0xFF334155),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (peer.universityName.isNotBlank()) {
                    Text(
                        text = peer.universityName,
                        fontSize = 13.5.sp,
                        color = Color(0xFF475569),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            when (peer.friendStatus) {
                DiscoverFriendStatus.NONE -> {
                    Button(
                        onClick = onAddFriend,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4F46E5)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .semantics { contentDescription = "Add ${peer.fullName} as friend" }
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                DiscoverFriendStatus.REQUEST_SENT -> {
                    OutlinedButton(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .semantics { contentDescription = "Friend request pending for ${peer.fullName}" }
                    ) {
                        Text("Pending", fontSize = 13.5.sp, color = Color(0xFF334155))
                    }
                }
                DiscoverFriendStatus.REQUEST_RECEIVED -> {
                    Button(
                        onClick = onAccept,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF047857)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .semantics { contentDescription = "Accept friend request from ${peer.fullName}" }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Accept", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                DiscoverFriendStatus.FRIENDS -> {
                    Button(
                        onClick = onMessage,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .semantics { contentDescription = "Message ${peer.fullName}" }
                    ) {
                        Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
                DiscoverFriendStatus.SELF -> Unit
            }
        }
    }
}
