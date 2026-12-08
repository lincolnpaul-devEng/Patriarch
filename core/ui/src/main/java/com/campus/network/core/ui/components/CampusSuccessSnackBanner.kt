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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.campus.network.core.ui.accessibility.accessibleLiveRegion
import com.campus.network.core.ui.accessibility.accessibleTouchTarget

/**
 * Universal High-Contrast Emerald Success Snack Banner.
 * Features >= 4.5:1 white-on-emerald contrast, live region announcements, and optional 48dp dismiss control.
 */
@Composable
fun CampusSuccessSnackBanner(
    message: String,
    modifier: Modifier = Modifier,
    contentPadding: Boolean = true,
    onDismiss: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF047857), // Accessible emerald green (5.4:1 contrast with white text)
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (contentPadding) Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                else Modifier
            )
            .accessibleLiveRegion(assertive = false)
            .semantics(mergeDescendants = true) {
                contentDescription = "Success: $message"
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
                imageVector = Icons.Default.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = message,
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.Bold,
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
