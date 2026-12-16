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
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.Email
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
import com.campus.network.feature.channels.ChannelsViewModel
import com.campus.network.feature.hub.bestfootball.BestFootballMatchScreen
import com.campus.network.feature.hub.bestfootball.UnreadFriendMessage
import com.campus.network.feature.hub.socialfeed.SocialFeedScreen
import com.campus.network.feature.hub.socialfeed.SocialFeedViewModel
import com.campus.network.feature.messages.MessagesScreenMode
import com.campus.network.feature.messages.ThreadCategory
import com.campus.network.feature.map.MapScreen
import com.campus.network.feature.map.MapViewModel
import com.campus.network.feature.messages.MessagesScreen
import com.campus.network.feature.messages.MessagesViewModel
import com.campus.network.feature.profile.ProfileScreen
import com.campus.network.feature.profile.ProfileViewModel
import com.campus.network.ui.navigation.Screen
import kotlinx.coroutines.launch
import kotlin.math.abs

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
    socialFeedViewModel: SocialFeedViewModel,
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
    val socialFeedUiState by socialFeedViewModel.uiState.collectAsState()
    val messagesUiState by messagesViewModel.uiState.collectAsState()

    val isInNestedSubScreen = when (pagerState.currentPage) {
        1 -> socialFeedUiState.hasActiveOverlay
        3 -> messagesUiState.currentScreen != MessagesScreenMode.THREADS
        else -> false
    }
    val isInActiveCall = messagesUiState.currentScreen == MessagesScreenMode.AUDIO_CALL ||
        messagesUiState.currentScreen == MessagesScreenMode.VIDEO_CALL
    val shouldHideBottomNavDock = isInActiveCall || pagerState.currentPage == 1
    val isPagerSwipeEnabled = !isInNestedSubScreen && !isInActiveCall

    fun navigateToTab(targetPage: Int) {
        if (targetPage == pagerState.currentPage) return
        coroutineScope.launch {
            if (abs(targetPage - pagerState.currentPage) == 1) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                // WhatsApp-style direct jump for non-adjacent tabs so intermediate screens
                // never flash or overlap across the viewport.
                pagerState.scrollToPage(targetPage)
            }
        }
    }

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

    BackHandler(enabled = pagerState.currentPage != 0 && !isInNestedSubScreen) {
        navigateToTab(0)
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
        NavTabItem(1, "Feeds", Icons.Filled.DynamicFeed, Icons.Outlined.DynamicFeed),
        NavTabItem(2, "Map", Icons.Filled.Place, Icons.Outlined.Place),
        NavTabItem(3, "Messages", Icons.Filled.Email, Icons.Outlined.Email),
        NavTabItem(4, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
    )

    val view = LocalView.current
    DisposableEffect(view, isDarkMode, pagerState.currentPage) {
        var ctx: Context = view.context
        while (ctx is ContextWrapper && ctx !is Activity) {
            ctx = ctx.baseContext
        }
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previousLightNav = controller?.isAppearanceLightNavigationBars
        val previousLightStatus = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightNavigationBars = if (pagerState.currentPage == 1) !isDarkMode else false
        controller?.isAppearanceLightStatusBars = !isDarkMode
        onDispose {
            if (controller != null && previousLightNav != null) {
                controller.isAppearanceLightNavigationBars = previousLightNav
            }
            if (controller != null && previousLightStatus != null) {
                controller.isAppearanceLightStatusBars = previousLightStatus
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
                .then(
                    if (!shouldHideBottomNavDock) {
                        Modifier.consumeWindowInsets(WindowInsets.navigationBars)
                    } else {
                        Modifier
                    }
                ),
            userScrollEnabled = isPagerSwipeEnabled,
            pageSpacing = 0.dp,
            beyondViewportPageCount = 0,
            flingBehavior = PagerDefaults.flingBehavior(
                state = pagerState,
                pagerSnapDistance = PagerSnapDistance.atMost(1)
            ),
            key = { page -> page }
        ) { page ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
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
                        navigateToTab(4)
                    },
                    onNavigateToGoLive = {
                        navController.navigate(Screen.LiveRoom.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToChannels = {
                        navController.navigate(Screen.Channels.route) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateToMap = {
                        navigateToTab(2)
                    },
                    onNavigateToMessages = {
                        navigateToTab(3)
                    },
                    onNavigateToMarket = {
                        navController.navigate(Screen.Market.createRoute()) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            1 -> {
                // Page 1: Campus Social Feeds
                HomescreenBackground {
                    SocialFeedScreen(
                        viewModel = socialFeedViewModel,
                        isActivePage = pagerState.currentPage == 1,
                        onNavigateHome = {
                            navigateToTab(0)
                        },
                        onNavigateToNotifications = {
                            navController.navigate(Screen.Notifications.route) {
                                launchSingleTop = true
                            }
                        },
                        onNavigateToProfile = {
                            navigateToTab(4)
                        },
                        onNavigateToDirectChat = { peerId, peerName ->
                            if (peerId.isNotBlank()) {
                                messagesViewModel.onEvent(
                                    com.campus.network.feature.messages.MessagesEvent.OpenOrCreateDirectChat(
                                        peerId = peerId,
                                        peerName = peerName,
                                        peerHandle = "@${peerId.trim()}"
                                    )
                                )
                            }
                            navigateToTab(3)
                        }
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
                            navigateToTab(3)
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
                            navigateToTab(3)
                        },
                        onNavigateToProfile = {
                            navigateToTab(4)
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
                }
            }

            3 -> {
                // Page 3: Messages
                HomescreenBackground {
                    MessagesScreen(
                        viewModel = messagesViewModel,
                        isActivePage = pagerState.currentPage == 3,
                        onNavigateBack = {
                            navigateToTab(0)
                        },
                        onNavigateToProfile = {
                            navigateToTab(4)
                        },
                        onNavigateToServer = { serverId: String ->
                            if (serverId.isNotBlank()) {
                                channelsViewModel.onEvent(
                                    com.campus.network.feature.channels.ChannelsEvent.SelectServer(serverId)
                                )
                            }
                            navController.navigate(Screen.Channels.route) {
                                launchSingleTop = true
                            }
                        },
                        onAddServer = {
                            channelsViewModel.onEvent(
                                com.campus.network.feature.channels.ChannelsEvent.AddServerClick
                            )
                            navController.navigate(Screen.Channels.route) {
                                launchSingleTop = true
                            }
                        }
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
                            navigateToTab(0)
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
                                val app = context.applicationContext as? com.campus.network.CampusApplication
                                val authClient = com.campus.network.core.network.SupabaseGoogleAuthClient(context)
                                com.campus.network.AccountSessionManager.signOutCompletely(
                                    context = context,
                                    container = app?.container,
                                    authClient = authClient,
                                    streamChatEngine = app?.streamChatEngine,
                                    messagesViewModel = messagesViewModel,
                                    channelsViewModel = channelsViewModel,
                                    profileViewModel = profileViewModel,
                                    socialFeedViewModel = socialFeedViewModel
                                )
                                if (app == null) {
                                    serverRepository.clearLocalCache()
                                    studentProfileRepository.signOut()
                                }
                                navController.navigate(Screen.Auth.route) {
                                    popUpTo(0) { inclusive = true }
                                }
                            }
                        }
                    )
                }
            }
        }
        }
    }

        // Accessible single-tap + keyboard/switch focusable 5-tab navigation dock (hidden during Feeds and full-screen calls)
        if (!shouldHideBottomNavDock) {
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
                                    navigateToTab(tab.index)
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
}
