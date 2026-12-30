package com.flowers.app.ui.lia

import com.flowers.app.BuildConfig
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.flowers.app.ui.theme.CalmCoachColors

internal const val LIA_USER_BUBBLE_ALPHA = 0.62f
internal const val LIA_REPLY_CARD_ALPHA = 0.52f

@Composable
internal fun liaBackdropBaseColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) CalmCoachColors.DarkBackground
    else if (BuildConfig.NEW_NAV) MaterialTheme.colorScheme.background
    else CalmCoachColors.WarmIvoryBackground

/**
 * "Light glass" backdrop shared by LIA chats (CR-001): soft sage and warm light over the ivory canvas.
 * Replaces the old two-leaf sprout picture so the chats match the new leaf LIA.
 */
@Composable
internal fun Modifier.liaChatBackdrop(): Modifier {
    val baseColor = liaBackdropBaseColor()
    val dark = baseColor.luminance() < 0.5f
    return background(baseColor)
        .drawWithCache {
            val sage = Brush.radialGradient(
                listOf(Color(0xFFD8EBCB).copy(alpha = if (dark) 0.08f else 0.70f), Color.Transparent),
                center = Offset(size.width * 1.02f, size.height * 0.04f),
                radius = size.width * 0.75f
            )
            val fresh = Brush.radialGradient(
                listOf(Color(0xFFE9F1D6).copy(alpha = if (dark) 0.06f else 0.65f), Color.Transparent),
                center = Offset(size.width * -0.05f, size.height * 0.48f),
                radius = size.width * 0.70f
            )
            val warm = Brush.radialGradient(
                listOf(Color(0xFFFFF1CF).copy(alpha = if (dark) 0.04f else 0.40f), Color.Transparent),
                center = Offset(size.width * 0.70f, size.height * 0.78f),
                radius = size.width * 0.60f
            )
            onDrawBehind {
                drawRect(sage)
                drawRect(fresh)
                drawRect(warm)
            }
        }
}
