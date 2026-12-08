package com.campus.network.feature.messages

import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.homescreenDotGrid
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import com.campus.network.core.ui.accessibility.accessibleHeading
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.core.ui.theme.BrandBlueAction
import com.campus.network.core.ui.theme.BrandBlueMid
import com.campus.network.core.ui.theme.BrandBluePrimary

/**
 * Dedicated WhatsApp/patriarch-style New Message / Contact Selection screen.
 * Supports instantaneous single chat opening or multi-contact group selection.
 */
@Composable
fun NewChatScreen(
    threads: List<ConversationThread>,
    onBack: () -> Unit,
    onSelectPeer: (String) -> Unit,
    onStartGroupChat: (List<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var isMultiSelectMode by remember { mutableStateOf(false) }
    val selectedPeerIds = remember { mutableStateListOf<String>() }
    val reducedMotion = rememberReducedMotionEnabled()

    val filteredContacts = threads.filter {
        searchQuery.isBlank() ||
            it.peerName.contains(searchQuery, ignoreCase = true) ||
            it.peerHandle.contains(searchQuery, ignoreCase = true)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HomescreenPurple).homescreenDotGrid()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // 1. Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .accessibleTouchTarget()
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF2F3F5))
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = Color(0xFF1E1F22),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(14.dp))

                    Column {
                        Text(
                            text = if (isMultiSelectMode) "New Group" else "Select Contact",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1E1F22),
                            modifier = Modifier.accessibleHeading()
                        )
                        Text(
                            text = if (isMultiSelectMode) "${selectedPeerIds.size} selected" else "${threads.size} contacts on campus",
                            fontSize = 12.sp,
                            color = Color(0xFF475569)
                        )
                    }
                }

                // Multi-select toggle pill
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isMultiSelectMode) Color(0xFF4F46E5) else Color(0xFFF2F3F5),
                    border = BorderStroke(1.dp, if (isMultiSelectMode) Color(0xFF4F46E5) else Color(0xFFE3E5E8)),
                    modifier = Modifier
                        .accessibleTouchTarget(minHeight = 48.dp)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable {
                            isMultiSelectMode = !isMultiSelectMode
                            if (!isMultiSelectMode) selectedPeerIds.clear()
                        }
                ) {
                    Text(
                        text = if (isMultiSelectMode) "Single" else "Select Multiple",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isMultiSelectMode) Color.White else Color(0xFF1E1F22),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 0.8.dp, color = Color(0xFFE3E5E8))

            // 2. Search Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFF2F3F5),
                border = BorderStroke(1.dp, Color(0xFFE3E5E8)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(44.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = Color(0xFF475569),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "Search by name or @handle...",
                                fontSize = 13.5.sp,
                                color = Color(0xFF475569)
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            textStyle = TextStyle(
                                fontSize = 13.5.sp,
                                color = Color(0xFF1E1F22)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { contentDescription = "Search contacts by name or handle" }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // 3. Quick Action Tiles
            if (!isMultiSelectMode) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 56.dp)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable { isMultiSelectMode = true }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF4F46E5)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GroupAdd,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "New Group Chat",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E1F22)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .accessibleTouchTarget(minHeight = 56.dp)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable { onBack() }
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF2F3F5)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.School,
                            contentDescription = null,
                            tint = Color(0xFF4F46E5),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Text(
                        text = "New Study Channel",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF1E1F22)
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "CAMPUS CONTACTS",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF334155),
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 6.dp)
                        .accessibleHeading()
                )
            }

            // 4. Contact List
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                items(filteredContacts, key = { it.id }) { contact ->
                    val isSelected = contact.id in selectedPeerIds
                    val rowSelectionModifier = if (isMultiSelectMode) {
                        Modifier.toggleable(
                            value = isSelected,
                            role = Role.Checkbox,
                            onValueChange = { checked ->
                                if (checked) {
                                    if (!selectedPeerIds.contains(contact.id)) selectedPeerIds.add(contact.id)
                                } else {
                                    selectedPeerIds.remove(contact.id)
                                }
                            }
                        )
                    } else {
                        Modifier
                            .semantics(mergeDescendants = true) { role = Role.Button }
                            .clickable { onSelectPeer(contact.id) }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .accessibleTouchTarget(minHeight = 56.dp)
                            .then(rowSelectionModifier)
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.linearGradient(listOf(Color(0xFF5865F2), Color(0xFF3B82F6)))),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = contact.avatarInitials,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = contact.peerName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF1E1F22),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (contact.isVerified) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Verified",
                                        tint = Color(0xFF5865F2),
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                            }
                            Text(
                                text = contact.peerHandle,
                                fontSize = 12.5.sp,
                                color = Color(0xFF5C6470)
                            )
                        }

                        if (isMultiSelectMode) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color(0xFF5865F2) else Color(0xFFF2F3F5))
                                    .border(1.dp, if (isSelected) Color(0xFF5865F2) else Color(0xFFCBD5E1), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Selected",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(thickness = 0.6.dp, color = Color(0xFFF2F3F5), modifier = Modifier.padding(start = 80.dp))
                }
            }
        }

        // Floating Action Button when multiple contacts selected
        AnimatedVisibility(
            visible = isMultiSelectMode && selectedPeerIds.isNotEmpty(),
            enter = if (reducedMotion) EnterTransition.None else fadeIn(),
            exit = if (reducedMotion) ExitTransition.None else fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
        ) {
            FloatingActionButton(
                onClick = { onStartGroupChat(selectedPeerIds.toList()) },
                containerColor = Color(0xFF5865F2),
                contentColor = Color.White,
                shape = CircleShape
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Next (${selectedPeerIds.size})",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Continue",
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
