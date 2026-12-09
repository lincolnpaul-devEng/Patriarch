package com.campus.network.core.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessibleTouchTarget

/**
 * Universal High-Contrast Tone-Aware Feedback Snack Banner.
 * Automatically formats raw technical errors into plain language, chooses appropriate
 * colors (Emerald Success, Crimson Error, Deep Slate Notice) with >= 4.5:1 contrast,
 * sets appropriate live-region politeness, and exposes a >= 48dp dismiss target.
 */
@Composable
fun CampusSuccessSnackBanner(
    message: String,
    modifier: Modifier = Modifier,
    contentPadding: Boolean = true,
    tone: CampusSnackTone? = null,
    onDismiss: (() -> Unit)? = null
) {
    val resolvedTone = tone ?: CampusFeedbackFormatter.detectTone(message)
    val displayMessage = CampusFeedbackFormatter.sanitizeMessage(message)
    val (bgColor, iconVector, a11yPrefix, isAssertive) = when (resolvedTone) {
        CampusSnackTone.SUCCESS -> Quadruple(
            Color(0xFF047857), // Accessible emerald green (5.4:1 with white)
            Icons.Default.Check,
            "Success",
            false
        )
        CampusSnackTone.ERROR -> Quadruple(
            Color(0xFFB91C1C), // Accessible crimson red (6.5:1 with white)
            Icons.Default.ErrorOutline,
            "Error",
            true
        )
        CampusSnackTone.INFO -> Quadruple(
            Color(0xFF1E293B), // Accessible deep slate (14.6:1 with white)
            Icons.Default.Info,
            "Notice",
            false
        )
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (contentPadding) Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                else Modifier
            )
            .accessibleLiveRegion(assertive = isAssertive)
            .semantics(mergeDescendants = true) {
                contentDescription = "$a11yPrefix: $displayMessage"
            }
            .then(
                if (onDismiss != null) Modifier.clickable(onClickLabel = "Dismiss message", onClick = onDismiss)
                else Modifier
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = if (onDismiss != null) 4.dp else 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = iconVector,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = displayMessage,
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onDismiss != null) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.accessibleTouchTarget()
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Dismiss notification",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
