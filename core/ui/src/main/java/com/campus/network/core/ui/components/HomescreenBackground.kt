package com.campus.network.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.campus.network.core.ui.accessibility.accessibleFocusIndicator
import com.campus.network.core.ui.accessibility.accessibleTouchTarget
import com.campus.network.core.ui.theme.CampusThemeController

val HomescreenPurple = Color(0xFFA969FE)
val HomescreenPurpleDark = Color(0xFF0E0B1A)
val HomescreenInk = Color(0xFF0B0612)
val HomescreenOrange = Color(0xFFFF4D32)

/**
 * Full-bleed edge-to-edge container for screen content (replaces the earlier
 * hardcoded 52.dp corner mask that clipped the system status bar and bottom navigation corners).
 */
@Composable
fun HomescreenRoundedFrame(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize()
    ) {
        content()
    }
}

@Composable
fun HomescreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val isDarkMode by CampusThemeController.isDarkMode.collectAsState()
    val bgColor = if (isDarkMode) HomescreenPurpleDark else HomescreenPurple
    HomescreenRoundedFrame(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .homescreenDotGrid(isDarkMode = isDarkMode)
        ) {
            content()
        }
    }
}

/**
 * Orange drawer-sheet background matching the home screen's RedPanel look:
 * flat HomescreenOrange with a red dot grid fading to transparent at 60% height.
 */
@Composable
fun DrawerSheetBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(HomescreenOrange)
            .drawerDotGrid()
    ) {
        content()
    }
}

/** Violet dot grid drawn behind content — mirrors the home screen canvas. */
fun Modifier.homescreenDotGrid(isDarkMode: Boolean = false): Modifier = drawBehind {
    val dotColor = if (isDarkMode) {
        Color(169, 105, 254, 24)
    } else {
        Color(70, 20, 140, (255 * 0.16f).toInt())
    }
    val step = 14f.dp.toPx()
    val rows = (size.height / step).toInt()
    val cols = (size.width / step).toInt()
    val fadeStart = 324f.dp.toPx()
    val fadeEnd = 596f.dp.toPx()

    for (r in 0..rows) {
        val cy = 4f.dp.toPx() + r * step
        val alpha = when {
            cy <= fadeStart -> 1f
            cy >= fadeEnd -> 0f
            else -> 1f - (cy - fadeStart) / (fadeEnd - fadeStart)
        }
        if (alpha <= 0.01f) continue
        for (c in 0..cols) {
            val cx = 7f.dp.toPx() + c * step
            drawCircle(
                color = dotColor.copy(alpha = dotColor.alpha * alpha),
                radius = 1.7f.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

/** Red dot grid drawn behind content — mirrors the home screen's red panel canvas. */
fun Modifier.drawerDotGrid(): Modifier = drawBehind {
    val dotColor = Color(130, 20, 0, (255 * 0.20f).toInt())
    val step = 14f.dp.toPx()
    val rows = (size.height / step).toInt()
    val cols = (size.width / step).toInt()
    val fadeEnd = size.height * 0.60f

    for (r in 0..rows) {
        val cy = 4f.dp.toPx() + r * step
        val alpha = (1f - (cy / fadeEnd)).coerceIn(0f, 1f)
        if (alpha <= 0.01f) continue
        for (c in 0..cols) {
            val cx = 7f.dp.toPx() + c * step
            drawCircle(
                color = dotColor.copy(alpha = dotColor.alpha * alpha),
                radius = 1.7f.dp.toPx(),
                center = Offset(cx, cy)
            )
        }
    }
}

/**
 * Top horizontal screen navigation indicator dots (...)
 * Reflects active screen index (0: Home, 1: Channels, 2: Map, 3: Messages, 4: Profile)
 */
@Composable
fun ScreenNavIndicatorDots(
    selectedPage: Int,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pageCount: Int = 5
) {
    val tabNames = listOf("Home", "Channels", "Map", "Messages", "Profile")
    Row(
        modifier = modifier
            .statusBarsPadding()
            .padding(top = 4.dp)
            .fillMaxWidth(),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until pageCount) {
            val isSelected = i == selectedPage
            val tabName = tabNames.getOrElse(i) { "Tab ${i + 1}" }
            Box(
                modifier = Modifier
                    .accessibleTouchTarget(minWidth = 48.dp, minHeight = 48.dp)
                    .accessibleFocusIndicator(shape = CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClickLabel = "Switch to $tabName",
                        onClick = { onSelectPage(i) }
                    )
                    .semantics {
                        selected = isSelected
                        role = Role.Tab
                        contentDescription = "$tabName tab, ${i + 1} of $pageCount"
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 9.dp else 6.dp)
                        .clip(CircleShape)
                        .background(
                            if (isSelected) HomescreenInk else HomescreenInk.copy(alpha = 0.45f)
                        )
                )
            }
        }
    }
}
