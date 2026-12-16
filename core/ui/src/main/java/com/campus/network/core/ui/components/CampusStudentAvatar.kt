package com.campus.network.core.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.campus.network.core.model.isRealProfileDisplayName
import com.campus.network.core.model.sanitizeUserFacingName

/**
 * Universal Student Avatar Composable that stays reactive to the user's profile identity.
 * Supports bundled drawable resources, content URIs, web URLs, and clean initials/silhouette fallbacks.
 *
 * ZERO EMOJI POLICY: Clean vector and typography visuals only.
 */
@Composable
fun CampusStudentAvatar(
    avatarUrl: String?,
    fullName: String,
    modifier: Modifier = Modifier,
    shape: Shape = CircleShape,
    initialsColor: Color = Color(0xFFF1F5F9),
    backgroundColor: Color = Color(0xFF1E293B),
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    hideFromAccessibility: Boolean = false
) {
    val cleanName = sanitizeUserFacingName(fullName)
    val hasRealName = cleanName.isRealProfileDisplayName()
    val initials = if (hasRealName) {
        cleanName
            .split("\\s+".toRegex())
            .filter { it.isNotBlank() }
            .take(2)
            .mapNotNull { it.firstOrNull()?.uppercaseChar() }
            .joinToString("")
    } else {
        ""
    }
    val accessibleName = cleanName.ifBlank { "Student" }

    val isRemoteOrLocalUri = !avatarUrl.isNullOrBlank() && (
        avatarUrl.startsWith("http://") || avatarUrl.startsWith("https://") ||
        avatarUrl.startsWith("content://") || avatarUrl.startsWith("file://")
    )

    val semanticsModifier = if (hideFromAccessibility) {
        Modifier.clearAndSetSemantics { }
    } else {
        Modifier.semantics(mergeDescendants = true) {
            contentDescription = "$accessibleName profile photo"
        }
    }

    Box(
        modifier = modifier
            .then(semanticsModifier)
            .clip(shape)
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        if (isRemoteOrLocalUri) {
            SubcomposeAsyncImage(
                model = avatarUrl,
                contentDescription = if (hideFromAccessibility) null else "$accessibleName profile photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                error = {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(backgroundColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (initials.isNotEmpty()) {
                            Text(
                                text = initials,
                                color = initialsColor,
                                fontSize = fontSize,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.clearAndSetSemantics { }
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = initialsColor,
                                modifier = Modifier
                                    .fillMaxSize(0.56f)
                                    .clearAndSetSemantics { }
                            )
                        }
                    }
                }
            )
        } else if (initials.isNotEmpty()) {
            Text(
                text = initials,
                color = initialsColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clearAndSetSemantics { }
            )
        } else {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = null,
                tint = initialsColor,
                modifier = Modifier
                    .fillMaxSize(0.56f)
                    .clearAndSetSemantics { }
            )
        }
    }
}
