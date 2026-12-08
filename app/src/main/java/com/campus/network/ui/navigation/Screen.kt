package com.campus.network.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Navigation routes for the 5-Tab cohesive Navigation Graph.
 */
sealed class Screen(
    val route: String,
    val title: String,
    val icon: ImageVector,
    val badgeLabel: String? = null
) {
    data object Splash : Screen(
        route = "splash",
        title = "Splash",
        icon = Icons.Default.Home
    )

    data object Onboarding : Screen(
        route = "onboarding",
        title = "Onboarding",
        icon = Icons.Default.Home
    )

    data object OnboardingTransition : Screen(
        route = "onboarding_transition",
        title = "Transition",
        icon = Icons.Default.Home
    )

    data object Auth : Screen(
        route = "auth",
        title = "Auth",
        icon = Icons.Default.Home
    )

    data object Verify : Screen(
        route = "verify?target={target}&isPhone={isPhone}",
        title = "Verify",
        icon = Icons.Default.Home
    ) {
        fun createRoute(target: String, isPhone: Boolean = false): String =
            "verify?target=${java.net.URLEncoder.encode(target, "UTF-8")}&isPhone=$isPhone"
    }

    data object OnboardingSurvey : Screen(
        route = "onboarding_survey",
        title = "Onboarding Survey",
        icon = Icons.Default.Home
    )

    data object Hub : Screen(
        route = "tab_hub",
        title = "Home",
        icon = Icons.Default.Home
    )

    data object Map : Screen(
        route = "tab_map",
        title = "Map",
        icon = Icons.Default.Place,
        badgeLabel = null
    )

    data object Channels : Screen(
        route = "tab_channels",
        title = "Servers",
        icon = Icons.Default.Forum
    )

    data object Messages : Screen(
        route = "tab_messages",
        title = "Messages",
        icon = Icons.Default.Email
    )

    data object Profile : Screen(
        route = "tab_profile",
        title = "Profile",
        icon = Icons.Default.Person
    )

    data object LiveFeed : Screen(
        route = "campus_live_feed?storyId={storyId}",
        title = "Live Feed",
        icon = Icons.Default.Home
    ) {
        fun createRoute(storyId: String): String = "campus_live_feed?storyId=$storyId"
    }

    data object LiveRoom : Screen(
        route = "live_room",
        title = "Live Room",
        icon = Icons.Default.Home
    )

    data object GoLive : Screen(
        route = "go_live",
        title = "Go Live",
        icon = Icons.Default.Home
    )

    data object Notifications : Screen(
        route = "notifications",
        title = "Notifications",
        icon = Icons.Default.Home
    )

    data object NotificationSettings : Screen(
        route = "notification_settings",
        title = "Notification Settings",
        icon = Icons.Default.Home
    )

    data object Market : Screen(
        route = "market?itemId={itemId}",
        title = "Market",
        icon = Icons.Default.Home
    ) {
        fun createRoute(itemId: String? = null): String =
            if (itemId.isNullOrBlank()) "market?itemId=" else "market?itemId=$itemId"
    }

    data object MySelling : Screen(
        route = "my_selling",
        title = "My Selling",
        icon = Icons.Default.Home
    )

    data object Settings : Screen(
        route = "settings",
        title = "Settings",
        icon = Icons.Default.Settings
    )

    companion object {
        val bottomTabs: List<Screen>
            get() = listOf(Hub, Map, Channels, Messages, Profile)
    }
}
