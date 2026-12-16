package com.campus.network.feature.hub.socialfeed

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import com.campus.network.core.ui.components.HomescreenInk
import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.HomescreenPurpleDark
import com.campus.network.core.ui.theme.BrandGold
import com.campus.network.core.ui.theme.BrandGoldSoft
import com.campus.network.core.ui.theme.BrandGoldText
import com.campus.network.core.ui.theme.CampusThemeController
import com.campus.network.core.ui.theme.DarkSurfaceElevated
import com.campus.network.core.ui.theme.DarkTextPrimary
import com.campus.network.core.ui.theme.DarkTextSecondary
import com.campus.network.core.ui.theme.TextMuted
import com.campus.network.core.ui.theme.TextOnPurplePrimary
import com.campus.network.core.ui.theme.TextOnPurpleSecondary
import com.campus.network.core.ui.theme.TextWhite

@Immutable
internal data class SocialFeedPalette(
    val isDark: Boolean,
    val headerBackdrop: Color,
    val onCanvasPrimary: Color,
    val onCanvasSecondary: Color,
    val canvasButtonBg: Color,
    val onCanvasButton: Color,
    val canvasChipBg: Color,
    val onCanvasChip: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val cardTextPrimary: Color,
    val cardTextSecondary: Color,
    val cardTextMuted: Color,
    val pillBg: Color,
    val onPill: Color,
    val accent: Color,
    val onAccent: Color,
    val avatarPlaceholderBg: Color,
    val avatarPlaceholderText: Color,
    val mediaPlaceholderBg: Color,
    val error: Color,
    val highlightBg: Color,
    val onHighlight: Color,
    val toastBg: Color,
    val onToast: Color,
    val spotlightScrim: Color,
    val spotlightControlBg: Color,
    val spotlightControlIcon: Color,
    val onSpotlight: Color,
    val mediaDismissScrim: Color,
    val onMediaDismiss: Color,
    val charRingTrack: Color
)

@Composable
internal fun rememberSocialFeedPalette(): SocialFeedPalette {
    val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
    val colorScheme = MaterialTheme.colorScheme
    return remember(isDarkMode, colorScheme) {
        SocialFeedPalette(
            isDark = isDarkMode,
            headerBackdrop = if (isDarkMode) HomescreenPurpleDark else HomescreenPurple,
            onCanvasPrimary = if (isDarkMode) DarkTextPrimary else TextOnPurplePrimary,
            onCanvasSecondary = if (isDarkMode) DarkTextSecondary else TextOnPurpleSecondary,
            canvasButtonBg = if (isDarkMode) colorScheme.surfaceVariant else HomescreenInk,
            onCanvasButton = if (isDarkMode) DarkTextPrimary else TextWhite,
            canvasChipBg = if (isDarkMode) colorScheme.surfaceVariant else HomescreenInk.copy(alpha = 0.14f),
            onCanvasChip = if (isDarkMode) DarkTextPrimary else TextOnPurplePrimary,
            cardBg = colorScheme.surface,
            cardBorder = colorScheme.outline.copy(alpha = if (isDarkMode) 0.45f else 0.35f),
            cardTextPrimary = colorScheme.onSurface,
            cardTextSecondary = colorScheme.onSurfaceVariant,
            cardTextMuted = if (isDarkMode) DarkTextSecondary.copy(alpha = 0.72f) else TextMuted,
            pillBg = colorScheme.surfaceVariant,
            onPill = colorScheme.onSurface,
            accent = if (isDarkMode) HomescreenPurple else colorScheme.primary,
            onAccent = if (isDarkMode) HomescreenInk else colorScheme.onPrimary,
            avatarPlaceholderBg = colorScheme.primaryContainer,
            avatarPlaceholderText = colorScheme.onPrimaryContainer,
            mediaPlaceholderBg = colorScheme.surfaceVariant,
            error = colorScheme.error,
            highlightBg = if (isDarkMode) BrandGold.copy(alpha = 0.35f) else BrandGoldSoft,
            onHighlight = if (isDarkMode) DarkTextPrimary else BrandGoldText,
            toastBg = if (isDarkMode) colorScheme.surfaceVariant else HomescreenInk.copy(alpha = 0.94f),
            onToast = if (isDarkMode) DarkTextPrimary else TextWhite,
            spotlightScrim = HomescreenInk.copy(alpha = 0.94f),
            spotlightControlBg = DarkSurfaceElevated,
            spotlightControlIcon = DarkTextSecondary,
            onSpotlight = TextWhite,
            mediaDismissScrim = HomescreenInk.copy(alpha = 0.72f),
            onMediaDismiss = TextWhite,
            charRingTrack = colorScheme.outline.copy(alpha = 0.45f)
        )
    }
}
