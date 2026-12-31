package com.example.ui.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Light Forest Green Edition tokens for Navin AI
val NavinAiStarForestGreen = Color(0xFF3E7A5D)
val NavinAiStarPressedGreen = Color(0xFF31634B)
val NavinAiHeadingGreen = Color(0xFF264E3B)
val NavinAiStarRoyalGold = Color(0xFFB58D31)
val NavinAiChipBorderColor = Color(0xFFDCD8CD)
val NavinAiSwitchTrackColor = Color(0xFFEAE7DE)
val NavinAiSendDisabledColor = Color(0xFFC6D2CC)
val NavinAiMintPillBg = Color.Transparent

/**
 * Unified borderless Navin AI 3-star sparkle logo:
 * Renders ONLY 3 crisp four-point sparkle stars (1 large left, 2 smaller right)
 * in Light Forest Green (#3E7A5D) on a completely transparent background.
 * No circle, ring, pill, or border.
 */
@Composable
fun NavinAiLogo(
    size: Dp = 32.dp,
    primaryColor: Color = NavinAiStarForestGreen,
    @Suppress("UNUSED_PARAMETER") accentColor: Color = NavinAiStarRoyalGold,
    @Suppress("UNUSED_PARAMETER") glowAlpha: Float = 0f,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") badgeColor: Color = Color.Transparent,
    @Suppress("UNUSED_PARAMETER") borderColor: Color = Color.Transparent
) {
    val semanticsModifier = if (contentDescription != null) {
        modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        modifier
    }

    Canvas(modifier = semanticsModifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val starColor = primaryColor.takeIf { it != Color.White } ?: NavinAiStarForestGreen

        // 1. Primary large 4-point sparkle star (left-center)
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.38f,
                cy = h * 0.54f,
                outerRadiusX = w * 0.34f,
                outerRadiusY = h * 0.38f,
                innerFactor = 0.25f
            ),
            color = starColor
        )

        // 2. Medium top-right 4-point sparkle star
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.77f,
                cy = h * 0.27f,
                outerRadiusX = w * 0.17f,
                outerRadiusY = h * 0.19f,
                innerFactor = 0.26f
            ),
            color = starColor
        )

        // 3. Small bottom-right 4-point sparkle star
        drawPath(
            path = createFourPointStarPath(
                cx = w * 0.74f,
                cy = h * 0.74f,
                outerRadiusX = w * 0.12f,
                outerRadiusY = h * 0.135f,
                innerFactor = 0.28f
            ),
            color = starColor
        )
    }
}

/**
 * Convenience preset keeping the exact same borderless 3-star sparkle logo.
 */
@Composable
fun NavinAiLogoOnDark(
    size: Dp = 28.dp,
    contentDescription: String? = "Navin AI",
    modifier: Modifier = Modifier
) {
    NavinAiLogo(
        size = size,
        primaryColor = NavinAiStarForestGreen,
        contentDescription = contentDescription,
        modifier = modifier
    )
}

private fun createFourPointStarPath(
    cx: Float,
    cy: Float,
    outerRadiusX: Float,
    outerRadiusY: Float,
    innerFactor: Float
): Path {
    val ix = outerRadiusX * innerFactor
    val iy = outerRadiusY * innerFactor
    return Path().apply {
        moveTo(cx, cy - outerRadiusY)
        quadraticTo(cx + ix * 0.35f, cy - iy * 0.35f, cx + outerRadiusX, cy)
        quadraticTo(cx + ix * 0.35f, cy + iy * 0.35f, cx, cy + outerRadiusY)
        quadraticTo(cx - ix * 0.35f, cy + iy * 0.35f, cx - outerRadiusX, cy)
        quadraticTo(cx - ix * 0.35f, cy - iy * 0.35f, cx, cy - outerRadiusY)
        close()
    }
}
