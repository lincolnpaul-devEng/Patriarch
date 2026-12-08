package com.campus.network.core.ui.accessibility

import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Returns true when Android system animations are turned off (Remove animations / animator scale == 0).
 */
@Composable
fun rememberReducedMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale <= 0f
        }.getOrDefault(false)
    }
}

/**
 * Ensures an interactive control meets the 48 x 48 dp Android minimum touch target size.
 */
fun Modifier.accessibleTouchTarget(
    minWidth: Dp = 48.dp,
    minHeight: Dp = 48.dp
): Modifier = this
    .minimumInteractiveComponentSize()
    .defaultMinSize(minWidth = minWidth, minHeight = minHeight)

/** Marks a Text element as a section heading for TalkBack heading navigation. */
fun Modifier.accessibleHeading(): Modifier = this.semantics { heading() }

/** Marks a status/error region so screen readers announce dynamic changes without stealing focus. */
fun Modifier.accessibleLiveRegion(assertive: Boolean = false): Modifier = this.semantics {
    liveRegion = if (assertive) LiveRegionMode.Assertive else LiveRegionMode.Polite
}

/** Attaches a semantic error announcement to a form field or summary container. */
fun Modifier.accessibleError(errorMessage: String?): Modifier = this.semantics {
    val clean = errorMessage?.trim()
    if (!clean.isNullOrEmpty()) {
        error(clean)
        liveRegion = LiveRegionMode.Assertive
    }
}

/** Hides purely decorative icons, illustrations, or canvases from assistive technologies. */
fun Modifier.decorativeMedia(): Modifier = this.clearAndSetSemantics { }

/** Marks a modal sheet, dialog, or route root as a distinct focus-grouped pane for screen readers. */
fun Modifier.accessiblePane(title: String): Modifier = this.semantics {
    paneTitle = title
    isTraversalGroup = true
}

/** Draws a >= 3:1 visible outline when focused by external keyboard, D-pad, or Switch Access. */
fun Modifier.accessibleFocusIndicator(
    focusedColor: Color = Color(0xFF014784),
    shape: Shape = RoundedCornerShape(10.dp),
    width: Dp = 2.5.dp
): Modifier = composed {
    var isFocused by remember { mutableStateOf(false) }
    this
        .onFocusChanged { isFocused = it.isFocused }
        .then(
            if (isFocused) Modifier.border(width = width, color = focusedColor, shape = shape)
            else Modifier
        )
}
