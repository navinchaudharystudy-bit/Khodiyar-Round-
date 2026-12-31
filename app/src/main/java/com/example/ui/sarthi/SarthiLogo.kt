package com.example.ui.sarthi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Light Forest Green Edition Palette for Navin AI
val SarthiForestGreen = Color(0xFF3E7A5D)
val SarthiForestGreenPressed = Color(0xFF31634B)
val SarthiForestGreenSoft = Color(0xFF264E3B)
val SarthiRoyalGold = Color(0xFFB58D31)
val SarthiGoldBright = Color(0xFFD4AF37)
val SarthiIvoryBg = Color(0xFFF5F3EC)
val SarthiAlabasterTop = Color(0xFFF9F8F3)
val SarthiAlabasterBottom = Color(0xFFEFECE3)
val SarthiSurfaceSoft = Color(0xFFF9F8F3)
val SarthiBorderNeutral = Color(0xFFDCD8CD)
val SarthiSwitchTrack = Color(0xFFEAE7DE)
val SarthiSendDisabled = Color(0xFFC6D2CC)
val SarthiTextDark = Color(0xFF264E3B)
val SarthiTextMuted = Color(0xFF5A6D63)

// Dark Mode Slate / Emerald Palette
val SarthiDarkBg = Color(0xFF0F1F18)
val SarthiDarkHeader = Color(0xFF12261D)
val SarthiDarkCard = Color(0xFF162C22)
val SarthiDarkBorder = Color(0xFF274538)
val SarthiDarkText = Color(0xFFEFF5F1)
val SarthiDarkTextMuted = Color(0xFFA8BBB0)

@Immutable
data class SarthiPalette(
    val isDark: Boolean,
    val background: Color,
    val headerSurface: Color,
    val cardSurface: Color,
    val surfaceElevated: Color,
    val border: Color,
    val primary: Color,
    val primaryOnDarkSafe: Color,
    val accentGold: Color,
    val textPrimary: Color,
    val textMuted: Color,
    val userBubbleBg: Color,
    val userBubbleText: Color,
    val chipBg: Color,
    val statusGreen: Color
)

fun sarthiPalette(isDark: Boolean): SarthiPalette = if (isDark) {
    SarthiPalette(
        isDark = true,
        background = SarthiDarkBg,
        headerSurface = SarthiDarkHeader,
        cardSurface = SarthiDarkCard,
        surfaceElevated = Color(0xFF1C382B),
        border = SarthiDarkBorder,
        primary = SarthiForestGreen,
        primaryOnDarkSafe = Color(0xFF74C69D),
        accentGold = SarthiGoldBright,
        textPrimary = SarthiDarkText,
        textMuted = SarthiDarkTextMuted,
        userBubbleBg = Color(0xFF245740),
        userBubbleText = Color.White,
        chipBg = Color(0xFF1D382B),
        statusGreen = Color(0xFF4ADE80)
    )
} else {
    SarthiPalette(
        isDark = false,
        background = SarthiIvoryBg,
        headerSurface = Color.White,
        cardSurface = Color.White,
        surfaceElevated = SarthiSurfaceSoft,
        border = SarthiBorderNeutral,
        primary = SarthiForestGreen,
        primaryOnDarkSafe = SarthiForestGreen,
        accentGold = SarthiRoyalGold,
        textPrimary = SarthiTextDark,
        textMuted = SarthiTextMuted,
        userBubbleBg = SarthiForestGreen,
        userBubbleText = Color.White,
        chipBg = Color(0xFFECEAE2),
        statusGreen = Color(0xFF16A34A)
    )
}

/**
 * Custom isolated AI Assistant / Robot outline emblem for Sarthi AI.
 * Uses Official Forest Green (#1B4332) with Heritage Gold (#B0892B / #D4AF37) accents.
 */
@Composable
fun SarthiAiLogo(
    size: Dp = 28.dp,
    strokeColor: Color = SarthiForestGreen,
    accentColor: Color = SarthiRoyalGold,
    contentDescriptionText: String? = "Sarthi AI",
    modifier: Modifier = Modifier
) {
    val semanticsMod = if (contentDescriptionText != null) {
        modifier.semantics { contentDescription = contentDescriptionText }
    } else modifier

    Canvas(modifier = semanticsMod.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val strokeW = (w * 0.085f).coerceAtLeast(1.8f)

        // Subtle gold glow halo behind robot head
        drawRoundRect(
            color = accentColor.copy(alpha = 0.20f),
            topLeft = Offset(w * 0.16f, h * 0.28f),
            size = Size(w * 0.68f, h * 0.54f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f)
        )

        // Antenna stem + glowing gold spark tip
        drawLine(
            color = strokeColor,
            start = Offset(w * 0.50f, h * 0.28f),
            end = Offset(w * 0.50f, h * 0.15f),
            strokeWidth = strokeW,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = accentColor,
            radius = w * 0.078f,
            center = Offset(w * 0.50f, h * 0.11f)
        )
        drawCircle(
            color = strokeColor,
            radius = w * 0.078f,
            center = Offset(w * 0.50f, h * 0.11f),
            style = Stroke(width = strokeW * 0.65f)
        )

        // Side ear nodes
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(w * 0.06f, h * 0.44f),
            size = Size(w * 0.10f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )
        drawRoundRect(
            color = accentColor,
            topLeft = Offset(w * 0.84f, h * 0.44f),
            size = Size(w * 0.10f, h * 0.22f),
            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
        )

        // Robot head rounded outline
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(w * 0.16f, h * 0.28f),
            size = Size(w * 0.68f, h * 0.54f),
            cornerRadius = CornerRadius(w * 0.18f, w * 0.18f),
            style = Stroke(width = strokeW, join = StrokeJoin.Round)
        )

        // Visor inner eyes
        drawCircle(
            color = strokeColor,
            radius = w * 0.065f,
            center = Offset(w * 0.37f, h * 0.51f)
        )
        drawCircle(
            color = strokeColor,
            radius = w * 0.065f,
            center = Offset(w * 0.63f, h * 0.51f)
        )

        // Friendly smile arc
        val smilePath = Path().apply {
            moveTo(w * 0.38f, h * 0.66f)
            quadraticTo(w * 0.50f, h * 0.74f, w * 0.62f, h * 0.66f)
        }
        drawPath(
            path = smilePath,
            color = strokeColor,
            style = Stroke(width = strokeW * 0.82f, cap = StrokeCap.Round)
        )

        // Small gold star accent on top-right corner
        val sx = w * 0.83f
        val sy = h * 0.18f
        val sr = w * 0.095f
        val star = Path().apply {
            moveTo(sx, sy - sr)
            lineTo(sx + sr * 0.28f, sy - sr * 0.28f)
            lineTo(sx + sr, sy)
            lineTo(sx + sr * 0.28f, sy + sr * 0.28f)
            lineTo(sx, sy + sr)
            lineTo(sx - sr * 0.28f, sy + sr * 0.28f)
            lineTo(sx - sr, sy)
            lineTo(sx - sr * 0.28f, sy - sr * 0.28f)
            close()
        }
        drawPath(path = star, color = accentColor)
    }
}
