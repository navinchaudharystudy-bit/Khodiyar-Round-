package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AllInclusive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.GpsOff
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.TrackChanges
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal val CompassForestGreen = Color(0xFF0B3624)
internal val CompassForestGreenDeep = Color(0xFF072417)
internal val CompassRoyalGold = Color(0xFFD4AF37)
internal val CompassRoyalGoldLight = Color(0xFFEBD17E)
internal val CompassRoyalGoldDark = Color(0xFF9F7A16)
internal val CompassCreamWhite = Color(0xFFF5F1E1)
internal val CompassNorthRed = Color(0xFFC62828)

/**
 * Full-screen Girnar mountain sunrise, lush forest, Asiatic lion (left),
 * spotted chital deer & peacock (right), and watch-tower (bottom) backdrop.
 */
@Composable
internal fun GirnarScenicCompassBackdrop(modifier: Modifier = Modifier) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_compass_girnar_bg_1798400608242)
    } else {
        null
    }

    Box(modifier = modifier.background(CompassForestGreenDeep)) {
        AsyncImage(
            model = R.drawable.img_compass_girnar_bg_1798400608242,
            contentDescription = "ગિરનાર પર્વત, જંગલ અને વન્યજીવ બેકગ્રાઉન્ડ",
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        // Very subtle vignette near bottom edge to ground the 4-column GPS card
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1.0f to CompassForestGreenDeep.copy(alpha = 0.40f)
                    )
                )
        )
    }
}

/**
 * Curved official Gujarat Forest Department header with Royal Gold bottom border,
 * white Emblem of India (`સત્યમેવ જયતે`), centered Gujarati title + leaf accents,
 * and two 3D cream-gold circular action buttons (Calibrate `∞` and Close `×`).
 */
@Composable
internal fun CurvedOfficialCompassHeader(
    statusTopInset: Dp,
    onCalibrateClick: () -> Unit,
    onSpiritLevelClick: () -> Unit = {},
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, clip = false)
            .drawBehind {
                val w = size.width
                val h = size.height
                val curveDepth = 16.dp.toPx()

                val headerPath = Path().apply {
                    moveTo(0f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h - curveDepth)
                    quadraticTo(w / 2f, h + curveDepth * 0.55f, 0f, h - curveDepth)
                    close()
                }
                drawPath(
                    path = headerPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0E412C),
                            CompassForestGreen,
                            CompassForestGreenDeep
                        )
                    )
                )

                // Thin curved golden border along bottom edge
                val borderPath = Path().apply {
                    moveTo(0f, h - curveDepth)
                    quadraticTo(w / 2f, h + curveDepth * 0.55f, w, h - curveDepth)
                }
                drawPath(
                    path = borderPath,
                    color = CompassRoyalGold,
                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                )
                drawPath(
                    path = borderPath,
                    color = CompassRoyalGoldLight.copy(alpha = 0.55f),
                    style = Stroke(width = 0.8.dp.toPx())
                )
            }
            .padding(
                top = maxOf(statusTopInset + 4.dp, 10.dp),
                bottom = 16.dp,
                start = 8.dp,
                end = 2.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Left: Official White Emblem of India + સત્યમેવ જયતે + Vertical Divider
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_ashoka_white),
                        contentDescription = "ભારતનું રાજચિહ્ન - સત્યમેવ જયતે",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .height(30.dp)
                            .width(20.dp)
                    )
                    Text(
                        text = "સત્યમેવ જયતે",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 6.sp,
                        lineHeight = 7.sp,
                        color = Color.White.copy(alpha = 0.92f),
                        maxLines = 1,
                        softWrap = false
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(38.dp)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Transparent,
                                    CompassRoyalGoldLight.copy(alpha = 0.78f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }

            // Center: ગુજરાત વન વિભાગ + ફિલ્ડ નેવિગેશન – હોકાયંત્ર (with leaf icons)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "ગુજરાત વન વિભાગ",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    lineHeight = 19.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("compass_header_title")
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Eco,
                        contentDescription = null,
                        tint = CompassRoyalGoldLight,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "ફિલ્ડ નેવિગેશન – હોકાયંત્ર",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        color = CompassRoyalGoldLight,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Filled.Eco,
                        contentDescription = null,
                        tint = CompassRoyalGoldLight,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            // Right: Three identical circular golden-cream 3D buttons (Calibrate ∞, Spirit Level 🎯, Close ×)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((-12).dp)
            ) {
                GoldenCream3DCircleButton(
                    icon = Icons.Filled.AllInclusive,
                    contentDescription = "કૅલિબ્રેટ",
                    onClick = onCalibrateClick,
                    testTag = "compass_calibrate_btn"
                )
                GoldenCream3DCircleButton(
                    icon = Icons.Filled.TrackChanges,
                    contentDescription = "સ્પિરિટ લેવલ",
                    onClick = onSpiritLevelClick,
                    testTag = "compass_spirit_level_header_btn"
                )
                GoldenCream3DCircleButton(
                    icon = Icons.Filled.Close,
                    contentDescription = "બંધ કરો",
                    onClick = onCloseClick,
                    testTag = "compass_modal_close_btn"
                )
            }
        }
    }
}

@Composable
private fun GoldenCream3DCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, radius = 24.dp, color = CompassRoyalGoldLight),
                onClick = onClick
            )
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(30.dp)
                .shadow(elevation = 4.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFFFFFCF0),
                            CompassCreamWhite,
                            CompassRoyalGoldLight
                        )
                    )
                )
                .border(
                    width = 1.4.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0xFFFFF5C8), CompassRoyalGold, CompassRoyalGoldDark)
                    ),
                    shape = CircleShape
                )
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = CompassForestGreen,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/**
 * Royal Brass & Cream compass dial with dark forest-green degree ring,
 * subtle inner tree & deer silhouette, always-upright Gujarati cardinal/intercardinal labels,
 * 4-point golden/green faceted star needle, red North indicator, locked target arrow,
 * and center forest-green hub with mountain icon + degree readout + golden direction pill.
 */
@Composable
internal fun GirnarRoyalBrassDial(
    azimuthDegrees: Float,
    degInt: Int,
    directionFullLabel: String,
    hasSensor: Boolean,
    lockedBearing: Int?,
    dialSize: Dp,
    modifier: Modifier = Modifier
) {
    val directions = remember {
        listOf(
            0f to "ઉ",
            45f to "ઈ",
            90f to "પૂ",
            135f to "અ",
            180f to "દ",
            225f to "નૈ",
            270f to "પ",
            315f to "વા"
        )
    }

    Box(
        modifier = modifier.size(dialSize),
        contentAlignment = Alignment.Center
    ) {
        // Outer soft drop shadow & metallic brass dial
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .shadow(elevation = 16.dp, shape = CircleShape, clip = false)
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = size.minDimension / 2f - 2.dp.toPx()

            // 1. Real Teakwood & Brass outer bezel ring
            val bezelOuterR = maxR
            val brassEdge = maxR * 0.024f
            val teakWidth = maxR * 0.078f
            val degRingOuterR = bezelOuterR - brassEdge - teakWidth
            val degRingWidth = maxR * 0.165f
            val creamFaceR = degRingOuterR - degRingWidth

            // Outer brass bevel rim
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        CompassRoyalGoldDark,
                        CompassRoyalGoldLight,
                        Color(0xFFFFF3C4),
                        CompassRoyalGold,
                        CompassRoyalGoldDark,
                        CompassRoyalGoldLight,
                        CompassRoyalGold,
                        CompassRoyalGoldDark
                    ),
                    center = Offset(cx, cy)
                ),
                radius = bezelOuterR,
                center = Offset(cx, cy)
            )

            // Textured Teakwood ring
            val teakOuterR = bezelOuterR - brassEdge
            drawCircle(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        Color(0xFF4E2F18),
                        Color(0xFF7B4E2A),
                        Color(0xFF5D381C),
                        Color(0xFF8A5932),
                        Color(0xFF4A2B15),
                        Color(0xFF764926),
                        Color(0xFF5A361B),
                        Color(0xFF4E2F18)
                    ),
                    center = Offset(cx, cy)
                ),
                radius = teakOuterR,
                center = Offset(cx, cy)
            )
            // Subtle concentric teakwood grain fibers
            for (g in 1..4) {
                val grainR = degRingOuterR + (teakWidth * g / 5f)
                drawCircle(
                    color = if (g % 2 == 0) Color(0xFF3A200E).copy(alpha = 0.28f) else Color(0xFFD4AF37).copy(alpha = 0.10f),
                    radius = grainR,
                    center = Offset(cx, cy),
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }
            // Inner brass bezel ring bordering the green degree ring
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(CompassRoyalGoldLight, CompassRoyalGold, CompassRoyalGoldDark)
                ),
                radius = degRingOuterR + 2.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 2.2.dp.toPx())
            )
            // Recessed shadow groove before degree ring
            drawCircle(
                color = CompassForestGreenDeep,
                radius = degRingOuterR + 0.5.dp.toPx(),
                center = Offset(cx, cy)
            )

            // 2. Deep Forest Green degree ring
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF0E432C), CompassForestGreen, CompassForestGreenDeep),
                    center = Offset(cx, cy),
                    radius = degRingOuterR
                ),
                radius = degRingOuterR,
                center = Offset(cx, cy)
            )
            // Subtle inner gold separator between degree ring and cream dial
            drawCircle(
                color = CompassRoyalGold,
                radius = creamFaceR + 1.dp.toPx(),
                center = Offset(cx, cy),
                style = Stroke(width = 1.6.dp.toPx())
            )

            // 3. Inner Ivory-Cream textured paper dial face (#F5F1E1)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFDFBF1),
                        CompassCreamWhite,
                        Color(0xFFE9E0C1)
                    ),
                    center = Offset(cx, cy),
                    radius = creamFaceR
                ),
                radius = creamFaceR,
                center = Offset(cx, cy)
            )
            // Delicate antique concentric rings on cream face
            drawCircle(
                color = CompassForestGreen.copy(alpha = 0.14f),
                radius = creamFaceR * 0.90f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.9.dp.toPx())
            )
            drawCircle(
                color = CompassRoyalGoldDark.copy(alpha = 0.24f),
                radius = creamFaceR * 0.62f,
                center = Offset(cx, cy),
                style = Stroke(width = 0.9.dp.toPx())
            )
            // Subtle topographic contour lines across the ivory-cream dial
            val topoColor = CompassForestGreen.copy(alpha = 0.085f)
            for (ring in 1..3) {
                val tr = creamFaceR * (0.28f + ring * 0.19f)
                val topoPath = Path()
                for (a in 0..360 step 12) {
                    val rad = a * PI / 180.0
                    val wobble = (sin(rad * 3.0 + ring) * 0.055f + cos(rad * 2.0 - ring * 0.7) * 0.045f) * creamFaceR
                    val px = cx + (tr + wobble.toFloat()) * cos(rad).toFloat()
                    val py = cy + (tr + wobble.toFloat()) * sin(rad).toFloat()
                    if (a == 0) topoPath.moveTo(px, py) else topoPath.lineTo(px, py)
                }
                topoPath.close()
                drawPath(topoPath, color = topoColor, style = Stroke(width = 0.85.dp.toPx()))
            }

            // 4. Subtle light-green tree & deer silhouette along bottom edge of cream dial
            drawDialBottomWildlifeSilhouette(
                cx = cx,
                cy = cy,
                creamR = creamFaceR
            )

            // 5. Rotating degree ticks, North red arrow & 4-point star compass needle
            rotate(degrees = -azimuthDegrees, pivot = Offset(cx, cy)) {
                // Fine ticks in the dark green degree ring
                for (deg in 0 until 360 step 3) {
                    val rad = (deg - 90) * PI / 180.0
                    val isMajor30 = deg % 30 == 0
                    val isMajor15 = deg % 15 == 0
                    val tickOuter = degRingOuterR - 2.dp.toPx()
                    val tickLen = when {
                        deg == 0 -> 11.dp.toPx()
                        isMajor30 -> 9.dp.toPx()
                        isMajor15 -> 6.dp.toPx()
                        else -> 3.6.dp.toPx()
                    }
                    val tickColor = when {
                        deg == 0 -> Color(0xFFEF5350)
                        isMajor30 -> CompassRoyalGoldLight
                        isMajor15 -> CompassCreamWhite.copy(alpha = 0.72f)
                        else -> CompassCreamWhite.copy(alpha = 0.36f)
                    }
                    drawLine(
                        color = tickColor,
                        start = Offset(cx + tickOuter * cos(rad).toFloat(), cy + tickOuter * sin(rad).toFloat()),
                        end = Offset(cx + (tickOuter - tickLen) * cos(rad).toFloat(), cy + (tickOuter - tickLen) * sin(rad).toFloat()),
                        strokeWidth = when {
                            deg == 0 -> 2.4.dp.toPx()
                            isMajor30 -> 1.7.dp.toPx()
                            isMajor15 -> 1.1.dp.toPx()
                            else -> 0.7.dp.toPx()
                        },
                        cap = StrokeCap.Round
                    )
                }

                // 4-point diagonal minor brass star rays
                val diagLen = creamFaceR * 0.56f
                val diagBase = creamFaceR * 0.13f
                for (d in listOf(45f, 135f, 225f, 315f)) {
                    rotate(degrees = d, pivot = Offset(cx, cy)) {
                        val leftHalf = Path().apply {
                            moveTo(cx, cy - diagLen)
                            lineTo(cx - diagBase, cy)
                            lineTo(cx, cy)
                            close()
                        }
                        val rightHalf = Path().apply {
                            moveTo(cx, cy - diagLen)
                            lineTo(cx + diagBase, cy)
                            lineTo(cx, cy)
                            close()
                        }
                        drawPath(leftHalf, color = CompassRoyalGoldLight.copy(alpha = 0.9f))
                        drawPath(rightHalf, color = CompassRoyalGoldDark.copy(alpha = 0.85f))
                    }
                }

                // 4-point main Golden / Forest-Green / Red North Star Needle
                val armLen = creamFaceR * 0.72f
                val armHalfW = creamFaceR * 0.155f
                // North arm (Red + Dark Red facet for high clarity)
                drawPath(
                    path = Path().apply {
                        moveTo(cx, cy - armLen * 1.06f)
                        lineTo(cx - armHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    },
                    color = CompassNorthRed
                )
                drawPath(
                    path = Path().apply {
                        moveTo(cx, cy - armLen * 1.06f)
                        lineTo(cx + armHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    },
                    color = Color(0xFF8E1B1B)
                )
                // South arm (Deep Forest Green + Gold bevel)
                drawPath(
                    path = Path().apply {
                        moveTo(cx, cy + armLen)
                        lineTo(cx - armHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    },
                    color = Color(0xFF145A3B)
                )
                drawPath(
                    path = Path().apply {
                        moveTo(cx, cy + armLen)
                        lineTo(cx + armHalfW, cy)
                        lineTo(cx, cy)
                        close()
                    },
                    color = CompassForestGreen
                )
                // East & West arms (Royal Gold + Forest Green faceted)
                for (side in listOf(90f, 270f)) {
                    rotate(degrees = side, pivot = Offset(cx, cy)) {
                        drawPath(
                            path = Path().apply {
                                moveTo(cx, cy - armLen * 0.88f)
                                lineTo(cx - armHalfW * 0.88f, cy)
                                lineTo(cx, cy)
                                close()
                            },
                            color = CompassRoyalGoldLight
                        )
                        drawPath(
                            path = Path().apply {
                                moveTo(cx, cy - armLen * 0.88f)
                                lineTo(cx + armHalfW * 0.88f, cy)
                                lineTo(cx, cy)
                                close()
                            },
                            color = CompassRoyalGoldDark
                        )
                    }
                }

                // Red North pointer triangle right next to 'ઉ'
                val nPtrPath = Path().apply {
                    moveTo(cx, cy - creamFaceR + 1.5.dp.toPx())
                    lineTo(cx - 5.5.dp.toPx(), cy - creamFaceR + 10.5.dp.toPx())
                    lineTo(cx + 5.5.dp.toPx(), cy - creamFaceR + 10.5.dp.toPx())
                    close()
                }
                drawPath(nPtrPath, color = CompassNorthRed)

                // Golden Target / Locked Bearing Arrow on outer bezel
                if (lockedBearing != null) {
                    val rad = (lockedBearing - 90) * PI / 180.0
                    val tipR = creamFaceR - 14.dp.toPx()
                    val baseR = bezelOuterR - 1.dp.toPx()
                    val halfSpread = 0.08
                    val targetArrow = Path().apply {
                        moveTo(cx + tipR * cos(rad).toFloat(), cy + tipR * sin(rad).toFloat())
                        lineTo(cx + baseR * cos(rad - halfSpread).toFloat(), cy + baseR * sin(rad - halfSpread).toFloat())
                        lineTo(cx + baseR * cos(rad + halfSpread).toFloat(), cy + baseR * sin(rad + halfSpread).toFloat())
                        close()
                    }
                    drawPath(targetArrow, color = CompassRoyalGold)
                    drawPath(
                        targetArrow,
                        color = CompassForestGreenDeep,
                        style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round)
                    )
                }
            }

            // 6. Degree numbers (0, 30, 60, ..., 330) — ALWAYS UPRIGHT in the dark green ring
            val degPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                textSize = 9.5.sp.toPx()
            }
            val numR = creamFaceR + degRingWidth * 0.44f
            for (deg in 0 until 360 step 30) {
                val screenRad = (deg - azimuthDegrees - 90f) * PI / 180.0
                val nx = cx + numR * cos(screenRad).toFloat()
                val ny = cy + numR * sin(screenRad).toFloat()
                degPaint.color = if (deg == 0) {
                    android.graphics.Color.rgb(255, 118, 117)
                } else {
                    android.graphics.Color.rgb(245, 241, 225)
                }
                val fm = degPaint.fontMetrics
                drawContext.canvas.nativeCanvas.drawText(
                    "$deg",
                    nx,
                    ny - (fm.ascent + fm.descent) / 2f,
                    degPaint
                )
            }

            // 7. 8 Gujarati direction letters — ALWAYS UPRIGHT via screen-space counter-rotation
            val labelPaint = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            val letterR = creamFaceR * 0.80f
            directions.forEach { (deg, label) ->
                val screenRad = (deg - azimuthDegrees - 90f) * PI / 180.0
                val lx = cx + letterR * cos(screenRad).toFloat()
                val ly = cy + letterR * sin(screenRad).toFloat()
                val isCardinal = (deg.toInt() % 90 == 0)
                labelPaint.textSize = when {
                    deg == 0f -> 19.sp.toPx()
                    isCardinal -> 16.5.sp.toPx()
                    else -> 12.sp.toPx()
                }
                labelPaint.color = when {
                    deg == 0f -> android.graphics.Color.rgb(198, 40, 40) // ઉ — Red
                    else -> android.graphics.Color.rgb(11, 54, 36) // ઈ, પૂ, અ, દ, નૈ, પ, વા — Deep Forest Green
                }
                val fm = labelPaint.fontMetrics
                drawContext.canvas.nativeCanvas.drawText(
                    label,
                    lx,
                    ly - (fm.ascent + fm.descent) / 2f,
                    labelPaint
                )
            }

            // 8. Fixed top lubber triangle pointer indicating current phone heading
            val lubber = Path().apply {
                moveTo(cx, cy - degRingOuterR + 8.dp.toPx())
                lineTo(cx - 7.5.dp.toPx(), cy - bezelOuterR - 4.dp.toPx())
                lineTo(cx + 7.5.dp.toPx(), cy - bezelOuterR - 4.dp.toPx())
                close()
            }
            drawPath(lubber, color = CompassRoyalGold)
            drawPath(
                lubber,
                color = CompassForestGreenDeep,
                style = Stroke(width = 1.dp.toPx(), join = StrokeJoin.Round)
            )
        }

        // Center Deep Forest Green circular hub with golden mountain icon & big white degrees
        val hubSize = dialSize * 0.36f
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(hubSize)
                .shadow(elevation = 8.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF104930), CompassForestGreen, CompassForestGreenDeep)
                    )
                )
                .border(
                    width = 2.dp,
                    brush = Brush.verticalGradient(
                        listOf(CompassRoyalGoldLight, CompassRoyalGold, CompassRoyalGoldDark)
                    ),
                    shape = CircleShape
                )
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Landscape,
                    contentDescription = null,
                    tint = CompassRoyalGoldLight,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (hasSensor) "${degInt}°" else "—°",
                    fontFamily = HeaderEnglishSansFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 29.sp,
                    lineHeight = 32.sp,
                    color = Color.White,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    maxLines = 1
                )
            }
        }

        // Golden pill badge overlapping lower edge of the center green hub: ઉત્તર-પશ્ચિમ (વાયવ્ય) • NW
        Surface(
            color = CompassRoyalGoldLight,
            shape = RoundedCornerShape(50),
            shadowElevation = 5.dp,
            border = BorderStroke(1.2.dp, CompassRoyalGoldDark),
            modifier = Modifier
                .offset(y = hubSize * 0.44f)
                .testTag("compass_direction_badge")
        ) {
            Text(
                text = if (hasSensor) directionFullLabel else "સેન્સર ઉપલબ્ધ નથી",
                fontFamily = GujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                lineHeight = 14.sp,
                color = CompassForestGreen,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.5.dp)
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDialBottomWildlifeSilhouette(
    cx: Float,
    cy: Float,
    creamR: Float
) {
    val silColor = Color(0xFF2D6A4F).copy(alpha = 0.16f)
    val baseY = cy + creamR * 0.72f

    // Gentle hill curve tucked inside lower inner dial
    val hill = Path().apply {
        moveTo(cx - creamR * 0.56f, baseY + creamR * 0.04f)
        quadraticTo(cx - creamR * 0.25f, baseY - creamR * 0.11f, cx + creamR * 0.05f, baseY + creamR * 0.02f)
        quadraticTo(cx + creamR * 0.30f, baseY - creamR * 0.10f, cx + creamR * 0.56f, baseY + creamR * 0.04f)
        quadraticTo(cx, cy + creamR * 0.96f, cx - creamR * 0.56f, baseY + creamR * 0.04f)
        close()
    }
    drawPath(hill, color = silColor)

    // Left stylized forest tree
    val tx = cx - creamR * 0.30f
    val ty = baseY - creamR * 0.04f
    val tree = Path().apply {
        moveTo(tx, ty - creamR * 0.18f)
        lineTo(tx - creamR * 0.08f, ty - creamR * 0.03f)
        lineTo(tx - creamR * 0.04f, ty - creamR * 0.03f)
        lineTo(tx - creamR * 0.095f, ty + creamR * 0.04f)
        lineTo(tx + creamR * 0.095f, ty + creamR * 0.04f)
        lineTo(tx + creamR * 0.04f, ty - creamR * 0.03f)
        lineTo(tx + creamR * 0.08f, ty - creamR * 0.03f)
        close()
    }
    drawPath(tree, color = silColor)

    // Right graceful deer silhouette
    val dx = cx + creamR * 0.23f
    val dy = baseY - creamR * 0.02f
    val s = creamR * 0.011f
    val deer = Path().apply {
        moveTo(dx - 5f * s, dy)
        lineTo(dx + 5f * s, dy)
        lineTo(dx + 7f * s, dy - 6f * s)
        lineTo(dx + 9f * s, dy - 8f * s)
        lineTo(dx + 7.5f * s, dy - 9.5f * s)
        lineTo(dx + 5.5f * s, dy - 7f * s)
        lineTo(dx + 3.5f * s, dy - 3f * s)
        lineTo(dx - 4.5f * s, dy - 3f * s)
        close()
    }
    drawPath(deer, color = silColor)
    // Deer slender legs & small antler
    drawLine(silColor, Offset(dx - 4f * s, dy - 0.5f * s), Offset(dx - 4.5f * s, dy + 5f * s), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    drawLine(silColor, Offset(dx + 3.5f * s, dy - 0.5f * s), Offset(dx + 4.5f * s, dy + 5f * s), strokeWidth = 1.6.dp.toPx(), cap = StrokeCap.Round)
    drawLine(silColor, Offset(dx + 7f * s, dy - 9f * s), Offset(dx + 9.5f * s, dy - 14f * s), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
    drawLine(silColor, Offset(dx + 7f * s, dy - 9f * s), Offset(dx + 5.5f * s, dy - 13f * s), strokeWidth = 1.2.dp.toPx(), cap = StrokeCap.Round)
}

/**
 * Full-pill Deep Forest Green 'દિશા લોક કરો' button with Royal Gold border & golden lock icon.
 */
@Composable
internal fun CompassLockBearingPillButton(
    isLocked: Boolean,
    displayDegrees: Int,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 2.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (!isLocked) CompassForestGreen else Color(0xFF144C33),
            contentColor = Color.White,
            disabledContainerColor = CompassForestGreen.copy(alpha = 0.45f),
            disabledContentColor = Color.White.copy(alpha = 0.8f)
        ),
        border = BorderStroke(
            width = 2.dp,
            color = if (!isLocked) CompassRoyalGold else CompassRoyalGoldLight
        ),
        modifier = modifier
            .heightIn(min = 50.dp)
            .testTag("compass_lock_bearing_btn")
    ) {
        Icon(
            imageVector = if (!isLocked) Icons.Filled.Lock else Icons.Filled.LockOpen,
            contentDescription = null,
            tint = CompassRoyalGoldLight,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (!isLocked) "દિશા લોક કરો ($displayDegrees°)" else "દિશા અનલોક કરો ($displayDegrees°)",
            fontFamily = GujaratiFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.5.sp,
            color = Color.White,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}

/**
 * 4-column Cream-Gold GPS card (`#F5F1E1` at 95%, `2.dp` `#D4AF37` border)
 * with subtle light-green forest silhouette texture along the bottom edge.
 */
@Composable
internal fun CompassFourColumnGpsCard(
    hasLocationPerm: Boolean,
    latDisplay: String?,
    lngDisplay: String?,
    altText: String,
    accText: String,
    onRequestPermission: () -> Unit,
    onCopyCoordinates: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = CompassCreamWhite.copy(alpha = 0.95f),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp,
        border = BorderStroke(2.dp, CompassRoyalGold),
        modifier = modifier
            .fillMaxWidth()
            .testTag("compass_gps_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .drawBehind {
                    // Subtle light-green forest canopy silhouette along bottom edge of card
                    val w = size.width
                    val h = size.height
                    val treeSilColor = Color(0xFF0B3624).copy(alpha = 0.075f)
                    val path = Path().apply {
                        moveTo(0f, h)
                        lineTo(0f, h * 0.72f)
                        val peaks = 14
                        val seg = w / peaks
                        for (i in 0 until peaks) {
                            val px = i * seg
                            val peakH = if (i % 3 == 0) h * 0.50f else if (i % 2 == 0) h * 0.62f else h * 0.68f
                            lineTo(px + seg * 0.35f, peakH)
                            lineTo(px + seg * 0.72f, h * 0.74f)
                        }
                        lineTo(w, h * 0.66f)
                        lineTo(w, h)
                        close()
                    }
                    drawPath(path, color = treeSilColor)
                }
        ) {
            if (!hasLocationPerm) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.GpsOff,
                            contentDescription = null,
                            tint = CompassRoyalGoldDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "GPS કોઓર્ડિનેટ્સ માટે પરવાનગી આપો",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CompassForestGreen
                        )
                    }
                    TextButton(
                        onClick = onRequestPermission,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(
                            text = "મંજૂરી આપો",
                            fontFamily = GujaratiFontFamily,
                            color = CompassForestGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                val hasFix = (latDisplay != null && lngDisplay != null)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Column 1: Location Pin + Lat / Lng + Copy
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1.75f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = hasFix, onClick = onCopyCoordinates)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("compass_copy_gps_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocationOn,
                            contentDescription = "GPS સ્થાન",
                            tint = if (hasFix) CompassNorthRed else CompassRoyalGoldDark,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(1.dp)
                        ) {
                            Text(
                                text = if (hasFix) "Lat: $latDisplay" else "GPS શોધાઈ",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                color = CompassForestGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = if (hasFix) "Lng: $lngDisplay" else "રહ્યું છે...",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                color = CompassForestGreen,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                            )
                        }
                        if (hasFix) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "GPS કોપી કરો",
                                tint = CompassForestGreen.copy(alpha = 0.72f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    GpsColumnDivider()

                    // Column 2: Altitude
                    GpsStatColumn(
                        icon = Icons.Filled.Landscape,
                        label = "ઊંચાઈ",
                        value = altText,
                        modifier = Modifier.weight(0.88f)
                    )

                    GpsColumnDivider()

                    // Column 3: Accuracy
                    GpsStatColumn(
                        icon = Icons.Filled.TrackChanges,
                        label = "સચોટતા",
                        value = accText,
                        modifier = Modifier.weight(0.90f)
                    )

                    GpsColumnDivider()

                    // Column 4: Magnetic North
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                        modifier = Modifier
                            .weight(0.95f)
                            .padding(horizontal = 3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Navigation,
                            contentDescription = "ચુંબકીય ઉત્તર",
                            tint = CompassForestGreen,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "ચુંબકીય\nઉત્તર",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.5.sp,
                            lineHeight = 11.5.sp,
                            color = CompassForestGreen,
                            textAlign = TextAlign.Center,
                            maxLines = 2
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsColumnDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .fillMaxHeight(0.76f)
            .background(CompassForestGreen.copy(alpha = 0.22f))
    )
}

@Composable
private fun GpsStatColumn(
    icon: ImageVector,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.padding(horizontal = 2.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = CompassForestGreen,
            modifier = Modifier.size(15.dp)
        )
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 9.sp,
            lineHeight = 11.sp,
            color = CompassForestGreen.copy(alpha = 0.80f),
            maxLines = 1
        )
        Text(
            text = value,
            fontFamily = HeaderEnglishSansFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 10.5.sp,
            lineHeight = 13.sp,
            color = CompassForestGreen,
            maxLines = 1,
            style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
        )
    }
}
