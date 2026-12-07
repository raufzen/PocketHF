package com.localhf.chat.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * iOS 27-inspired Liquid Glass design helpers with translucent layered tints and specular rim highlights.
 */
object LiquidGlass {

    fun surfaceBrush(pColors: PocketColors, elevated: Boolean = false): Brush {
        val base = if (elevated) pColors.card else pColors.surface
        return if (pColors.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    base.copy(alpha = 0.84f),
                    base.copy(alpha = 0.68f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.88f),
                    base.copy(alpha = 0.74f)
                )
            )
        }
    }

    fun rimBrush(pColors: PocketColors): Brush {
        return if (pColors.isDark) {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.24f),
                    pColors.border.copy(alpha = 0.35f),
                    Color.White.copy(alpha = 0.08f)
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.92f),
                    pColors.border.copy(alpha = 0.45f),
                    Color.Black.copy(alpha = 0.06f)
                )
            )
        }
    }

    fun pillContainerColor(pColors: PocketColors): Color =
        if (pColors.isDark) pColors.card.copy(alpha = 0.86f) else Color.White.copy(alpha = 0.88f)
}

@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    elevated: Boolean = true,
    elevation: Dp = 8.dp,
    content: @Composable () -> Unit
) {
    val pColors = LocalPocketColors.current
    Surface(
        color = Color.Transparent,
        shape = shape,
        border = BorderStroke(1.dp, LiquidGlass.rimBrush(pColors)),
        modifier = modifier
            .shadow(elevation = elevation, shape = shape, ambientColor = pColors.primary.copy(alpha = 0.14f), spotColor = pColors.primary.copy(alpha = 0.14f))
            .clip(shape)
            .background(LiquidGlass.surfaceBrush(pColors, elevated))
    ) {
        content()
    }
}

fun Modifier.liquidGlass(
    pColors: PocketColors,
    shape: Shape = RoundedCornerShape(22.dp),
    elevated: Boolean = false
): Modifier = this
    .clip(shape)
    .background(LiquidGlass.surfaceBrush(pColors, elevated))
    .border(1.dp, LiquidGlass.rimBrush(pColors), shape)
