package com.example.ui.sarthi

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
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

val SarthiForestGreen = Color(0xFF0B3624)
val SarthiRoyalGold = Color(0xFFD4AF37)
val SarthiIvoryBg = Color(0xFFF7F4E8)
val SarthiSurfaceSoft = Color(0xFFFAF8F2)
val SarthiBorderNeutral = Color(0xFFE5E7EB)
val SarthiTextDark = Color(0xFF1A2820)
val SarthiTextMuted = Color(0xFF4B5C52)

/**
 * Custom isolated AI Assistant / Robot outline emblem for Sarthi AI.
 * Uses Forest Green (#0B3624) crisp stroke with Soft Royal Gold (#D4AF37) accents.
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
            color = accentColor.copy(alpha = 0.22f),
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

        // Tiny gold star accent on top-right corner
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
