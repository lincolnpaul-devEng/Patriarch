package com.campus.network.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.navigation.NavHostController
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.theme.CampusThemeController
import com.campus.network.core.data.DeltaSyncManager
import com.campus.network.core.data.ServerRepository
import com.campus.network.core.data.StudentProfileRepository
import com.campus.network.core.model.StudentProfile
import com.campus.network.core.ui.components.HomescreenBackground
import com.campus.network.core.ui.components.ScreenNavIndicatorDots
import com.campus.network.feature.channels.ChannelsScreen
import com.campus.network.feature.channels.ChannelsViewModel
import com.campus.network.feature.hub.bestfootball.BestFootballMatchScreen
import com.campus.network.feature.hub.bestfootball.UnreadFriendMessage
import com.campus.network.feature.messages.ThreadCategory
import com.campus.network.feature.map.MapScreen
import com.campus.network.feature.map.MapViewModel
import com.campus.network.feature.messages.MessagesScreen
import com.campus.network.feature.messages.MessagesViewModel
import com.campus.network.feature.profile.ProfileScreen
import com.campus.network.feature.profile.ProfileViewModel
import com.campus.network.ui.navigation.Screen
import kotlinx.coroutines.launch

private data class NavTabItem(
    val index: Int,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun MainSwipeablePagerScreen(
    currentProfile: StudentProfile?,
    mapViewModel: MapViewModel,
    channelsViewModel: ChannelsViewModel,
    messagesViewModel: MessagesViewModel,
    profileViewModel: ProfileViewModel,
    navController: NavHostController,
    serverRepository: ServerRepository,
    studentProfileRepository: StudentProfileRepository,
    context: Context,
    modifier: Modifier = Modifier,
    initialPage: Int = 0,
    escrowOrdersLoader: suspend () -> List<com.campus.network.core.model.EscrowOrder> = { emptyList() },
    campusStats: com.campus.network.core.data.CampusStatsRepository.CampusStats =
        com.campus.network.core.data.CampusStatsRepository.CampusStats.Empty
) {
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(initialPage = initialPage) { 5 }
    val messagesUiState by messagesViewModel.uiState.collectAsState()
    val unreadFriendMessages = messagesUiState.threads
        .asSequence()
        .filter { it.category == ThreadCategory.DIRECT && it.unreadCount > 0 && it.peerName.isNotBlank() }
        .sortedByDescending { it.unreadCount }
        .map { thread ->
            UnreadFriendMessage(
                id = thread.id,
                name = thread.peerName,
                avatarUrl = thread.avatarUrl,
                unreadCount = thread.unreadCount
            )
        }
        .toList()

    BackHandler(enabled = pagerState.currentPage != 0) {
        coroutineScope.launch { pagerState.animateScrollToPage(0) }
    }

    val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
    val navBarBg = Color(0xFF0B0612)
    val navBarActive = if (isDarkMode) Color(0xFFFFF874) else Color.White
    val navBarInactive = Color(0xFFB8B2CC)
    val activePillColor = if (isDarkMode) {
        Color(0xFFFDE047).copy(alpha = 0.18f)
    } else {
        Color(0xFFA969FE).copy(alpha = 0.28f)
    }
    val tabs = listOf(
        NavTabItem(0, "Home", Icons.Filled.Home, Icons.Outlined.Home),
        NavTabItem(1, "Servers", Icons.Filled.Forum, Icons.Outlined.Forum),
        NavTabItem(2, "Map", Icons.Filled.Place, Icons.Outlined.Place),
        NavTabItem(3, "Messages", Icons.Filled.Email, Icons.Outlined.Email),
        NavTabItem(4, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    )

    val view = LocalView.current
    DisposableEffect(view) {
        var ctx: Context = view.context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightNav = controller?.isAppearanceLightNavigationBars
        controller?.isAppearanceLightNavigationBars = false
        onDispose {
            if (controller != null && previousLightNav != null) {
                controller.isAppearanceLightNavigationBars = previousLightNav
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .consumeWindowInsets(WindowInsets.navigationBars),
            userScrollEnabled = true,
            beyondViewportPageCount = 0,
            key = { page -> page }
        ) { page ->
        when (page) {
            0 -> {
                // Page 0: Homescreen (BestFootballMatchScreen)
                BestFootballMatchScreen(
                    userFullName = currentProfile?.fullName,
                    userAvatarUrl = currentProfile?.avatarUrl,
                    campusStats = campusStats,
                    unreadFriendMessages = unreadFriendMessages,
                    isActivePage = pagerState.currentPage == 0,
                    onNavigateToProfile = {
                        coroutineScope.launch { pagerState.animateScrollToPage(4) }
                    },
                    onNavigateToGoLive = {
                        navController.navigate(Screen.LiveRoom.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToChannels = {
                        coroutineScope.launch { pagerState.animateScrollToPage(1) }
                    },
                    onNavigateToMap = {
                        coroutineScope.launch { pagerState.animateScrollToPage(2) }
                    },
                    onNavigateToMessages = {
                        coroutineScope.launch { pagerState.animateScrollToPage(3) }
                    },
                    onNavigateToMarket = {
                        navController.navigate(Screen.Market.createRoute()) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            1 -> {
                // Page 1: Channels (Servers)
                HomescreenBackground {
                    ChannelsScreen(
                        viewModel = channelsViewModel,
                        isActivePage = pagerState.currentPage == 1,
                        onNavigateToChannelChat = {
                            coroutineScope.launch { pagerState.animateScrollToPage(3) }
                        },
                        onNavigateToMessages = {
                            coroutineScope.launch { pagerState.animateScrollToPage(3) }
                        },
                        onNavigateToProfile = {
                            coroutineScope.launch { pagerState.animateScrollToPage(4) }
                        },
                        onNavigateToNotifications = {
                            navController.navigate(Screen.Notifications.route)
                        },
                        onNavigateToDirectChat = { peerId: String, peerName: String, peerHandle: String?, serverName: String?, serverTag: String? ->
                            messagesViewModel.onEvent(
                                com.campus.network.feature.messages.MessagesEvent.OpenOrCreateDirectChat(
                                    peerId = peerId,
                                    peerName = peerName,
                                    peerHandle = peerHandle,
                                    serverName = serverName,
                                    serverTag = serverTag
                                )
                            )
                            coroutineScope.launch { pagerState.animateScrollToPage(3) }
                        }
                    )

                    ScreenNavIndicatorDots(
                        selectedPage = pagerState.currentPage,
                        onSelectPage = { targetPage ->
                            coroutineScope.launch { pagerState.animateScrollToPage(targetPage) }
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }

            2 -> {
                // Page 2: Map
                HomescreenBackground {
                    MapScreen(
                        viewModel = mapViewModel,
                        isActivePage = pagerState.currentPage == 2,
                        hasUnreadNotifications = unreadFriendMessages.isNotEmpty(),
                        onNavigateToMessages = {
                            coroutineScope.launch { pagerState.animateScrollToPage(3) }
                        },
                        onOpenDirectChat = { peerId, peerName ->
                            if (peerId.isNotBlank()) {
                                messagesViewModel.onEvent(
                                    com.campus.network.feature.messages.MessagesEvent.OpenOrCreateDirectChat(
                                        peerId = peerId,
                                        peerName = peerName,
                                        peerHandle = "@${peerId.trim()}"
                                    )
                                )
                            }
                            coroutineScope.launch { pagerState.animateScrollToPage(3) }
                        },
                        onNavigateToProfile = {
                            coroutineScope.launch { pagerState.animateScrollToPage(4) }
                        },
                        onNavigateToNotifications = {
                            navController.navigate(Screen.Notifications.route)
                        },
                        onRetrySync = {
                            coroutineScope.launch {
                                DeltaSyncManager.get(context).retryFailedSyncs()
                            }
                        }
                    )

                    ScreenNavIndicatorDots(
                        selectedPage = pagerState.currentPage,
                        onSelectPage = { targetPage ->
                            coroutineScope.launch { pagerState.animateScrollToPage(targetPage) }
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }

            3 -> {
                // Page 3: Messages
                HomescreenBackground {
                    MessagesScreen(
                        viewModel = messagesViewModel,
                        isActivePage = pagerState.currentPage == 3,
                        onNavigateBack = {
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                        },
                        onNavigateToProfile = {
                            coroutineScope.launch { pagerState.animateScrollToPage(4) }
                        },
                        onNavigateToServer = { serverId: String ->
                            if (serverId.isNotBlank()) {
                                channelsViewModel.onEvent(
                                    com.campus.network.feature.channels.ChannelsEvent.SelectServer(serverId)
                                )
                            }
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        },
                        onAddServer = {
                            channelsViewModel.onEvent(
                                com.campus.network.feature.channels.ChannelsEvent.AddServerClick
                            )
                            coroutineScope.launch { pagerState.animateScrollToPage(1) }
                        }
                    )

                    ScreenNavIndicatorDots(
                        selectedPage = pagerState.currentPage,
                        onSelectPage = { targetPage ->
                            coroutineScope.launch { pagerState.animateScrollToPage(targetPage) }
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }

            4 -> {
                // Page 4: Profile
                HomescreenBackground {
                    ProfileScreen(
                        viewModel = profileViewModel,
                        escrowOrdersLoader = escrowOrdersLoader,
                        isActivePage = pagerState.currentPage == 4,
                        onBackClick = {
                            coroutineScope.launch { pagerState.animateScrollToPage(0) }
                        },
                        onRetrySync = {
                            coroutineScope.launch {
                                profileViewModel.retryFailedUploads()
                            }
                        },
                        onOpenSettings = {
                            navController.navigate(Screen.Settings.route) {
                                launchSingleTop = true
                            }
                        },
                        onSignOut = {
                            coroutineScope.launch {
                                profileViewModel.resetDeletionState()
                                com.campus.network.core.ui.components.MoodCheckIn.clearActiveUser()
                                val authClient = com.campus.network.core.network.SupabaseGoogleAuthClient(context)
                                authClient.signOut()
                                studentProfileRepository.signOut()
                                serverRepository.clearLocalCache()
                                channelsViewModel.clearSession()
                                profileViewModel.onEvent(com.campus.network.feature.profile.ProfileEvent.SignOut)
                                navController.navigate(Screen.Auth.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    )

                    ScreenNavIndicatorDots(
                        selectedPage = pagerState.currentPage,
                        onSelectPage = { targetPage ->
                            coroutineScope.launch { pagerState.animateScrollToPage(targetPage) }
                        },
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }
            }
        }
    }

        // Accessible single-tap + keyboard/switch focusable 5-tab navigation dock
        Surface(
            color = navBarBg,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = Color.White.copy(alpha = 0.12f)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEach { tab ->
                        val isSelected = pagerState.currentPage == tab.index
                        val tint = if (isSelected) navBarActive else navBarInactive
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .accessibleTouchTarget(minHeight = 48.dp)
                                .accessibleFocusIndicator(focusedColor = navBarActive, shape = RoundedCornerShape(12.dp))
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    role = Role.Tab,
                                    onClickLabel = "Open ${tab.title} tab"
                                ) {
                                    coroutineScope.launch { pagerState.animateScrollToPage(tab.index) }
                                }
                                .semantics(mergeDescendants = true) {
                                    selected = isSelected
                                    contentDescription = "${tab.title} tab, ${if (isSelected) "selected" else "not selected"}"
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (isSelected) activePillColor else Color.Transparent)
                                    .padding(horizontal = 14.dp, vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                text = tab.title,
                                color = tint,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
