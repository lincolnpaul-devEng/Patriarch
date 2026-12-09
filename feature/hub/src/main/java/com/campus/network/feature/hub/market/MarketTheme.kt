package com.campus.network.feature.hub.market

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import com.campus.network.core.model.MarketItem
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.core.ui.components.HomescreenInk
import com.campus.network.core.ui.components.HomescreenOrange
import com.campus.network.core.ui.components.HomescreenPurple
import com.campus.network.core.ui.components.HomescreenPurpleDark
import com.campus.network.core.ui.theme.AppSansFontFamily
import com.campus.network.core.ui.theme.BrandBlueAction
import com.campus.network.core.ui.theme.BrandBlueLight
import com.campus.network.core.ui.theme.BrandBluePrimary
import com.campus.network.core.ui.theme.BrandGold
import com.campus.network.core.ui.theme.BrandGoldSoft
import com.campus.network.core.ui.theme.BrandGoldText
import com.campus.network.core.ui.theme.BrandGreen
import com.campus.network.core.ui.theme.DarkTextPrimary
import com.campus.network.core.ui.theme.DarkTextSecondary
import com.campus.network.core.ui.theme.SurfaceElevated
import com.campus.network.core.ui.theme.SurfaceSubtle
import com.campus.network.core.ui.theme.SurfaceWhite
import com.campus.network.core.ui.theme.TextMuted
import com.campus.network.core.ui.theme.TextPrimary
import com.campus.network.core.ui.theme.TextSecondary
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToLong

// Maintain the app's existing typography family across the Market screen.
internal val MarketFontFamily: FontFamily = AppSansFontFamily

@Immutable
internal data class MarketPalette(
    val isDark: Boolean,
    val screenBg: Color,
    val cardBg: Color,
    val cardBorder: Color,
    val headerBg: Color,
    val headerContent: Color,
    val searchBg: Color,
    val searchBorder: Color,
    val searchPlaceholder: Color,
    val sellPillBrush: Brush,
    val sellPillBorder: Color,
    val sellPillText: Color,
    val heroBannerBrush: Brush,
    val heroBannerBorder: Color,
    val heroBannerText: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val activeBorder: Color,
    val walletActionBg: Color,
    val walletCircleBg: Color,
    val tilePurple: Color,
    val tileBlue: Color,
    val tileCoral: Color,
    val tileGold: Color,
    val tileNeutral: Color,
    val plusBannerBrush: Brush,
    val plusCtaBrush: Brush,
    val featuredCardBrush: Brush,
    val flashBarBrush: Brush,
    val flashBadgeBg: Color,
    val flashTitle: Color,
    val flashSubtitle: Color,
    val flashArrowBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val divider: Color
)

@Composable
internal fun rememberMarketPalette(isDarkMode: Boolean): MarketPalette =
    remember(isDarkMode) {
        if (isDarkMode) {
            MarketPalette(
                isDark = true,
                screenBg = HomescreenPurpleDark,
                cardBg = Color(0xFF161229),
                cardBorder = Color(0xFF2D244D),
                headerBg = Color(0xFF151026),
                headerContent = DarkTextPrimary,
                searchBg = Color(0xFF211A3B),
                searchBorder = Color(0xFF3E316B),
                searchPlaceholder = DarkTextSecondary,
                sellPillBrush = Brush.verticalGradient(listOf(Color(0xFFFDE047), BrandGold)),
                sellPillBorder = Color(0xFFFDE047),
                sellPillText = HomescreenInk,
                heroBannerBrush = Brush.horizontalGradient(
                    listOf(Color(0xFF26164D), Color(0xFF1E133D), Color(0xFF160E2E))
                ),
                heroBannerBorder = HomescreenPurple.copy(alpha = 0.55f),
                heroBannerText = Color(0xFFF3E8FF),
                primaryAccent = HomescreenPurple,
                secondaryAccent = Color(0xFFFDE047),
                activeBorder = Color(0xFFFDE047),
                walletActionBg = HomescreenPurple,
                walletCircleBg = Color(0xFF241B42),
                tilePurple = Color(0xFF241B42),
                tileBlue = Color(0xFF172842),
                tileCoral = Color(0xFF341D26),
                tileGold = Color(0xFF2D2414),
                tileNeutral = Color(0xFF1F1B33),
                plusBannerBrush = Brush.horizontalGradient(
                    listOf(Color(0xFF26184A), Color(0xFF2E224F), Color(0xFF26184A))
                ),
                plusCtaBrush = Brush.verticalGradient(listOf(HomescreenPurple, Color(0xFF7C3AED))),
                featuredCardBrush = Brush.verticalGradient(
                    listOf(Color(0xFF19142E), Color(0xFF19142E), Color(0xFF231B40))
                ),
                flashBarBrush = Brush.verticalGradient(
                    listOf(Color(0xFF2D1624), Color(0xFF21111C), Color(0xFF190E17))
                ),
                flashBadgeBg = HomescreenOrange,
                flashTitle = DarkTextPrimary,
                flashSubtitle = DarkTextSecondary,
                flashArrowBg = Color(0xFF2C1F38),
                textPrimary = DarkTextPrimary,
                textSecondary = DarkTextSecondary,
                textMuted = Color(0xFF94A3B8),
                divider = Color(0xFF272044)
            )
        } else {
            MarketPalette(
                isDark = false,
                screenBg = SurfaceSubtle,
                cardBg = SurfaceWhite,
                cardBorder = Color(0xFFE2E8F0),
                headerBg = HomescreenPurple,
                headerContent = HomescreenInk,
                searchBg = Color.White,
                searchBorder = Color(0xFFD8B4FE),
                searchPlaceholder = TextMuted,
                sellPillBrush = Brush.verticalGradient(listOf(BrandGoldSoft, Color(0xFFFDE047))),
                sellPillBorder = BrandGold,
                sellPillText = BrandGoldText,
                heroBannerBrush = Brush.horizontalGradient(
                    listOf(Color(0xFFF3E8FF), Color(0xFFE9D5FF), Color(0xFFD8B4FE))
                ),
                heroBannerBorder = HomescreenPurple,
                heroBannerText = Color(0xFF2E1065),
                primaryAccent = BrandBluePrimary,
                secondaryAccent = Color(0xFF7C3AED),
                activeBorder = Color(0xFF7C3AED),
                walletActionBg = BrandBlueAction,
                walletCircleBg = BrandBlueLight,
                tilePurple = Color(0xFFEDE9FE),
                tileBlue = BrandBlueLight,
                tileCoral = Color(0xFFFFE4DE),
                tileGold = Color(0xFFFEF3C7),
                tileNeutral = SurfaceElevated,
                plusBannerBrush = Brush.horizontalGradient(
                    listOf(Color(0xFFE9D5FF), Color(0xFFFEF9C3), Color(0xFFE9D5FF))
                ),
                plusCtaBrush = Brush.verticalGradient(listOf(BrandBlueAction, BrandBluePrimary)),
                featuredCardBrush = Brush.verticalGradient(
                    listOf(Color.White, Color.White, Color(0xFFF5F0FF))
                ),
                flashBarBrush = Brush.verticalGradient(
                    listOf(Color(0xFFFFE4DC), Color(0xFFFFF0EB), Color(0xFFFFF8F6))
                ),
                flashBadgeBg = HomescreenOrange,
                flashTitle = HomescreenInk,
                flashSubtitle = TextSecondary,
                flashArrowBg = Color.White,
                textPrimary = TextPrimary,
                textSecondary = TextSecondary,
                textMuted = TextMuted,
                divider = Color(0xFFE2E8F0)
            )
        }
    }

// Harmonized Patriarch palette aliases & card accents
internal val MarketGreen = BrandGreen
internal val MarketCardRed = HomescreenOrange
internal val MarketJoinText = BrandGoldText
internal val MarketJoinBorder = BrandGold

internal val MarketPromoGradientPalette = listOf(
    Color(0xFF5B21B6) to Color(0xFFA969FE),
    Color(0xFF014784) to Color(0xFF2658B7),
    Color(0xFFD94826) to Color(0xFFFF6B4A)
)

internal val MarketCardFallbackPalette = listOf(
    Color(0xFFEDE9FE) to Color(0xFFD8B4FE),
    Color(0xFFE0EDFA) to Color(0xFFBFDBFE),
    Color(0xFFFFE4DE) to Color(0xFFFECACA),
    Color(0xFFFEF3C7) to Color(0xFFFDE68A)
)

internal val MarketThumbFallbackPalette = listOf(
    Color(0xFFEDE9FE),
    Color(0xFFE0EDFA),
    Color(0xFFFFE4DE)
)

internal fun diagonalPromoBrush(colors: Pair<Color, Color>): Brush = Brush.linearGradient(
    colors = listOf(colors.first, colors.second),
    start = Offset.Zero,
    end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)
)

/**
 * Tactile press feedback: scales to 0.96 and dims 3% over 120 ms ease.
 */
@Composable
internal fun PressableScaleBox(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescriptionLabel: String? = null,
    roleType: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit
) {
    val reducedMotion = rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (!reducedMotion && isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "MarketPressScale"
    )
    val alpha by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "MarketPressAlpha"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .semantics(mergeDescendants = true) {
                role = roleType
                if (!contentDescriptionLabel.isNullOrBlank()) {
                    contentDescription = contentDescriptionLabel
                }
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        content = content
    )
}

/** Formats money using Kenyan locale grouping displayed as `KSh 250`. */
internal fun formatKes(amount: Double, currency: String = "KES"): String {
    val safeAmount = if (amount.isFinite()) amount.coerceAtLeast(0.0).roundToLong() else 0L
    val formattedNumber = NumberFormat.getNumberInstance(Locale("sw", "KE")).format(safeAmount)
    val prefix = if (currency.isBlank() || currency.equals("KES", ignoreCase = true) || currency.equals("KSh", ignoreCase = true)) {
        "KSh"
    } else {
        currency.trim().uppercase(Locale.ROOT)
    }
    return "$prefix $formattedNumber"
}

/** Formats remaining flash countdown seconds as `00:mm:ss` for tabular rendering. */
internal fun formatCountdown(totalSeconds: Int): String {
    val clamped = totalSeconds.coerceAtLeast(0)
    val minutes = clamped / 60
    val seconds = clamped % 60
    return String.format(Locale.US, "00:%02d:%02d", minutes, seconds)
}

/** Computes real total value and count of active/non-sold listings belonging to the signed-in student. */
internal fun computeUserActiveListingTotal(
    items: List<MarketItem>,
    userId: String
): Pair<Double, Int> {
    val normalizedId = userId.trim()
    val owned = if (normalizedId.isBlank()) {
        emptyList()
    } else {
        items.filter { item ->
            !item.status.equals("SOLD", ignoreCase = true) &&
                item.sellerUserId.trim().equals(normalizedId, ignoreCase = true)
        }
    }
    val totalValue = owned.sumOf { it.price.coerceAtLeast(0.0) }
    return totalValue to owned.size
}

/** Selects the cheapest real ACTIVE listing for the bottom flash-deal bar, or null when empty. */
internal fun selectFlashDealItem(items: List<MarketItem>): MarketItem? {
    return items
        .asSequence()
        .filter { item ->
            item.status.isBlank() || item.status.equals("ACTIVE", ignoreCase = true)
        }
        .minByOrNull { it.price }
}
