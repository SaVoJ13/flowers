package com.flowers.app.ui.lia

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.paint
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.flowers.app.R
import com.flowers.app.ui.theme.CalmCoachColors

internal const val LIA_USER_BUBBLE_ALPHA = 0.62f
internal const val LIA_REPLY_CARD_ALPHA = 0.52f

@Composable
internal fun liaBackdropBaseColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() < 0.5f) CalmCoachColors.DarkBackground
    else CalmCoachColors.WarmIvoryBackground

@Composable
internal fun Modifier.liaChatBackdrop(): Modifier {
    val baseColor = liaBackdropBaseColor()
    val dark = baseColor.luminance() < 0.5f
    return background(baseColor)
        .paint(
            painter = painterResource(R.drawable.lia_jade_space),
            sizeToIntrinsics = false,
            contentScale = ContentScale.Crop,
            alpha = if (dark) 0.40f else 0.28f
        )
        .drawWithCache {
            val fade = Brush.verticalGradient(
                0f to baseColor,
                0.14f to baseColor.copy(alpha = 0.84f),
                0.30f to Color.Transparent,
                0.70f to Color.Transparent,
                0.87f to baseColor.copy(alpha = 0.90f),
                1f to baseColor
            )
            onDrawBehind { drawRect(fade) }
        }
}
