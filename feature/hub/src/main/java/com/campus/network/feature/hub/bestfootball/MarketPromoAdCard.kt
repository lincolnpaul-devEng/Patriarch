package com.campus.network.feature.hub.bestfootball

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.ui.accessibility.decorativeMedia
import com.campus.network.core.ui.accessibility.rememberReducedMotionEnabled
import com.campus.network.core.ui.theme.AppSansFontFamily
import com.campus.network.feature.hub.R
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

enum class HomePromoAdAction {
    OPEN_MARKET,
    OPEN_CHANNELS,
    OPEN_LIVE_ROOM,
    OPEN_MAP
}

@Immutable
sealed interface HomePromoAdSlide {
    val id: String
    val contentDescription: String
    val action: HomePromoAdAction

    @Immutable
    data object BuyOrSellPrimary : HomePromoAdSlide {
        override val id: String = "buy_or_sell_primary"
        override val contentDescription: String = "Open Campus Market, Buy or Sell"
        override val action: HomePromoAdAction = HomePromoAdAction.OPEN_MARKET
    }

    @Immutable
    data class EditorialInfoAd(
        override val id: String,
        val badge: String,
        val title: String,
        val subtitle: String,
        val ctaLabel: String,
        val gradientColors: List<Color>,
        val ctaBgColor: Color,
        val ctaTextColor: Color,
        @DrawableRes val illustrationRes: Int? = null,
        override val contentDescription: String,
        override val action: HomePromoAdAction
    ) : HomePromoAdSlide
}

/**
 * Pure JVM-testable auto-rotation policy for the Home info/ad showcase card.
 */
object PromoAdRotationPolicy {
    const val AUTO_ADVANCE_INTERVAL_MS: Long = 4_500L

    fun nextSlideIndex(currentIndex: Int, slideCount: Int): Int {
        if (slideCount <= 1) return 0
        val safeCurrent = currentIndex.coerceIn(0, slideCount - 1)
        return (safeCurrent + 1) % slideCount
    }

    fun shouldAutoAdvance(
        isActivePage: Boolean,
        isOverlayOpen: Boolean,
        reducedMotion: Boolean,
        isPressed: Boolean,
        slideCount: Int
    ): Boolean = isActivePage && !isOverlayOpen && !reducedMotion && !isPressed && slideCount > 1
}

val DefaultHomePromoAdSlides: List<HomePromoAdSlide> = listOf(
    HomePromoAdSlide.BuyOrSellPrimary,
    HomePromoAdSlide.EditorialInfoAd(
        id = "ad_campus_tech",
        badge = "AD",
        title = "Campus\nTech Deals",
        subtitle = "Verified laptops & audio",
        ctaLabel = "LEARN MORE",
        gradientColors = listOf(Color(0xFF062B45), Color(0xFF0A4F66), Color(0xFF0E768A)),
        ctaBgColor = Color(0xFF1D88E5),
        ctaTextColor = Color.White,
        illustrationRes = R.drawable.ic_market_cat_electronics,
        contentDescription = "Campus Tech Deals: Learn more in Market",
        action = HomePromoAdAction.OPEN_MARKET
    ),
    HomePromoAdSlide.EditorialInfoAd(
        id = "ad_safe_escrow",
        badge = "INFO",
        title = "Safe\nEscrow Pay",
        subtitle = "Protected student trades",
        ctaLabel = "LEARN MORE",
        gradientColors = listOf(Color(0xFF0B1038), Color(0xFF172554), Color(0xFF1D3B8B)),
        ctaBgColor = Color(0xFF2563EB),
        ctaTextColor = Color.White,
        illustrationRes = R.drawable.market_escrow_ticket,
        contentDescription = "Safe Escrow Pay: Learn more in Market",
        action = HomePromoAdAction.OPEN_MARKET
    ),
    HomePromoAdSlide.EditorialInfoAd(
        id = "ad_campus_hubs",
        badge = "HUBS",
        title = "Campus\nStudy Hubs",
        subtitle = "Explore live peer clubs",
        ctaLabel = "EXPLORE",
        gradientColors = listOf(Color(0xFF121A14), Color(0xFF1B2B1F), Color(0xFF273E2D)),
        ctaBgColor = Color.White,
        ctaTextColor = Ink,
        illustrationRes = R.drawable.ic_market_cat_books,
        contentDescription = "Campus Study Hubs: Explore channels",
        action = HomePromoAdAction.OPEN_CHANNELS
    )
)

private val EaseOutStrong = CubicBezierEasing(0.23f, 1.0f, 0.32f, 1.0f)

/**
 * Stationary Home promo/ad showcase card (`108.dp x 142.dp` at `(270, 116)`) whose outer
 * silhouette and folded corner never move or flip while its interior slides smoothly animate
 * from "BUY OR SELL NOW" through automated info/ad cards.
 */
@Composable
fun AutomatedPromoAdCard(
    slides: List<HomePromoAdSlide>,
    isActivePage: Boolean,
    isOverlayOpen: Boolean,
    onSlideAction: (HomePromoAdAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val safeSlides = remember(slides) {
        slides.ifEmpty { listOf(HomePromoAdSlide.BuyOrSellPrimary) }
    }
    var currentIndex by remember(safeSlides.size) { mutableIntStateOf(0) }
    val activeSlide = safeSlides[currentIndex.coerceIn(0, safeSlides.lastIndex)]

    val reducedMotion = rememberReducedMotionEnabled()
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val canAutoAdvance = PromoAdRotationPolicy.shouldAutoAdvance(
        isActivePage = isActivePage,
        isOverlayOpen = isOverlayOpen,
        reducedMotion = reducedMotion,
        isPressed = isPressed,
        slideCount = safeSlides.size
    )

    LaunchedEffect(canAutoAdvance, safeSlides.size) {
        if (!canAutoAdvance) return@LaunchedEffect
        while (true) {
            delay(PromoAdRotationPolicy.AUTO_ADVANCE_INTERVAL_MS)
            currentIndex = PromoAdRotationPolicy.nextSlideIndex(currentIndex, safeSlides.size)
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(White)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = { onSlideAction(activeSlide.action) }
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = activeSlide.contentDescription
            }
    ) {
        AnimatedContent(
            targetState = activeSlide,
            contentKey = { it.id },
            transitionSpec = {
                if (reducedMotion) {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(180))
                } else {
                    (slideInVertically(tween(280, easing = EaseOutStrong)) { (it * 0.28f).roundToInt() } +
                        fadeIn(tween(280, easing = EaseOutStrong)) +
                        scaleIn(
                            initialScale = 0.96f,
                            animationSpec = tween(280, easing = EaseOutStrong)
                        )) togetherWith
                        (slideOutVertically(tween(220, easing = EaseOutStrong)) { -(it * 0.18f).roundToInt() } +
                            fadeOut(tween(220, easing = EaseOutStrong)) +
                            scaleOut(
                                targetScale = 0.97f,
                                animationSpec = tween(220, easing = EaseOutStrong)
                            ))
                }
            },
            label = "homePromoAdContent",
            modifier = Modifier.fillMaxSize()
        ) { slide ->
            when (slide) {
                HomePromoAdSlide.BuyOrSellPrimary -> BuyOrSellPrimaryContent()
                is HomePromoAdSlide.EditorialInfoAd -> EditorialInfoAdContent(slide = slide)
            }
        }

        // Stationary top-right fold corner: keeps card identity identical across every slide.
        Canvas(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(width = 38.dp, height = 26.dp)
        ) {
            val fold = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width, size.height)
                close()
            }
            drawPath(fold, color = Lilac)
            drawLine(
                color = Purple.copy(alpha = 0.55f),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
                strokeWidth = 2.4f.dp.toPx()
            )
        }

        // Subtle interior progress dots along bottom edge (purely decorative).
        if (safeSlides.size > 1) {
            val isLightSlide = activeSlide is HomePromoAdSlide.BuyOrSellPrimary
            val activeDotColor = if (isLightSlide) Ink.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.92f)
            val inactiveDotColor = if (isLightSlide) Ink.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.32f)

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 5.dp)
                    .decorativeMedia(),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                safeSlides.forEachIndexed { idx, _ ->
                    val selected = idx == currentIndex
                    Box(
                        modifier = Modifier
                            .size(width = if (selected) 10.dp else 3.5.dp, height = 3.5.dp)
                            .clip(CircleShape)
                            .background(if (selected) activeDotColor else inactiveDotColor)
                    )
                }
            }
        }
    }
}

@Composable
private fun BuyOrSellPrimaryContent() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(White)
    ) {
        Box(modifier = Modifier.offset(x = 12.dp, y = 16.dp)) {
            DText(
                text = "BUY OR\nSELL",
                size = 23f,
                color = Ink,
                lineHeight = 21f
            )
        }

        Box(modifier = Modifier.offset(x = 12.dp, y = 64.dp)) {
            DText(
                text = "NOW",
                size = 32f,
                color = Red,
                strokeEm = 0.02f
            )
        }
    }
}

@Composable
private fun EditorialInfoAdContent(slide: HomePromoAdSlide.EditorialInfoAd) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(slide.gradientColors))
            .padding(start = 10.dp, end = 10.dp, top = 9.dp, bottom = 13.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(end = 22.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.White.copy(alpha = 0.18f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = slide.badge,
                    fontFamily = AppSansFontFamily,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.4.sp,
                    color = Color.White,
                    maxLines = 1
                )
            }
            if (slide.illustrationRes != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Image(
                    painter = painterResource(id = slide.illustrationRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(26.dp)
                        .decorativeMedia()
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = slide.title,
            fontFamily = AppSansFontFamily,
            fontSize = 13.5.sp,
            lineHeight = 14.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.2).sp,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.height(3.dp))

        Text(
            text = slide.subtitle,
            fontFamily = AppSansFontFamily,
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.86f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(modifier = Modifier.weight(1f))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(23.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(slide.ctaBgColor),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = slide.ctaLabel,
                fontFamily = AppSansFontFamily,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.3.sp,
                color = slide.ctaTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
