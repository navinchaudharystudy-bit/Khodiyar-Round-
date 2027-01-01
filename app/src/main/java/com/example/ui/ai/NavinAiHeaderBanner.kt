package com.example.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.HeadsetMic
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.sarthi.SarthiLanguage
import com.example.ui.sarthi.SarthiPalette
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.NotoSansGujaratiFontFamily

// Unified Navin AI Deep Forest Palette (matching official screenshots)
internal val NavinDeepForestHeader = Color(0xFF0D4325)
internal val NavinDeepForestActive = Color(0xFF00441B)
internal val NavinDeepForestIcon = Color(0xFF004D23)
internal val NavinDeepForestText = Color(0xFF0D2E1C)
internal val NavinSubtextDark = Color(0xFF2A3D32)
internal val NavinCreamCanvas = Color(0xFFF4F6EE)
internal val NavinCardBorder = Color(0xFFE6EAE2)
internal val NavinPillBorder = Color(0xFF96B09D)
internal val NavinSubtitlePillBg = Color(0x99A8C99E)
internal val NavinComposerBorder = Color(0xFFDCE2D8)
internal val NavinMicButtonBg = Color(0xFFE5EDE2)
internal val NavinActiveNavPillBg = Color(0xFFE8F0E5)

/**
 * Shared solid Deep Forest Green official top header bar across both Navin AI views:
 * - Left: Hamburger menu (≡)
 * - Emblem 1: Ashoka Lion Capital with सत्यमेव जयते
 * - Center title block between crisp vertical white dividers
 * - Right: Circular Gujarat Forest Department lion emblem
 */
@Composable
internal fun NavinAiOfficialForestHeader(
    onMenuClick: () -> Unit
) {
    Surface(
        color = NavinDeepForestHeader,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(60.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier.testTag("navin_header_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Menu,
                    contentDescription = "મેનુ અને ચેટ હિસ્ટ્રી",
                    tint = Color.White,
                    modifier = Modifier.size(26.dp)
                )
            }

            Image(
                painter = painterResource(id = R.drawable.img_ashoka_white),
                contentDescription = "ભારતનું રાષ્ટ્રીય પ્રતીક - અશોક સ્તંભ",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(42.dp)
                    .width(30.dp)
            )

            Spacer(Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(Color.White.copy(alpha = 0.55f))
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "ગુજરાત વન વિભાગ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    lineHeight = 22.sp,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Gujarat Forest Department",
                    fontFamily = HeaderEnglishSansFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(34.dp)
                    .background(Color.White.copy(alpha = 0.55f))
            )

            Spacer(Modifier.width(10.dp))

            Image(
                painter = painterResource(id = R.drawable.img_gfd_official_logo),
                contentDescription = "ગુજરાત વન વિભાગ લોગો",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
            )

            Spacer(Modifier.width(6.dp))
        }
    }
}

/**
 * Shared scenic Navin AI hero banner:
 * - Soft cream-to-mint atmospheric background (#F4F6EE)
 * - Optional tree/deer & sage-green hills silhouette artwork (shown on સ્માર્ટ એજન્ટ view)
 * - Top-right floating language pill (ગુજ ▾), headset icon, and history clock icon
 * - Centered double fresh green leaves, bold "Navin AI" title, and "આપનો ડિજિટલ સહાયક" pill
 */
@Composable
internal fun NavinAiScenicHeroBanner(
    palette: SarthiPalette,
    title: String,
    language: SarthiLanguage,
    showLanguageMenu: Boolean,
    isAudioActive: Boolean,
    showScenicSilhouettes: Boolean,
    onToggleLanguageMenu: () -> Unit,
    onSelectLanguage: (SarthiLanguage) -> Unit,
    onVoiceToggle: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val bgBase = if (palette.isDark) palette.background else NavinCreamCanvas
    val headingColor = if (palette.isDark) palette.textPrimary else NavinDeepForestText
    val iconColor = if (palette.isDark) Color(0xFF74C69D) else NavinDeepForestHeader
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(id = R.drawable.img_navin_ai_hero_bg_1798773685365)
    } else {
        null
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(142.dp)
            .background(
                Brush.verticalGradient(
                    if (palette.isDark) {
                        listOf(bgBase, bgBase)
                    } else {
                        listOf(NavinCreamCanvas, Color(0xFFEDF2E7))
                    }
                )
            )
    ) {
        if (showScenicSilhouettes && !palette.isDark) {
            AsyncImage(
                model = R.drawable.img_navin_ai_hero_bg_1798773685365,
                contentDescription = null,
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top-right floating controls (ગુજ ▾, headset, history)
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 6.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (palette.isDark) palette.cardSurface else NavinCreamCanvas,
                    border = BorderStroke(1.dp, NavinPillBorder),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable(onClick = onToggleLanguageMenu)
                        .testTag("sarthi_header_lang_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = when (language) {
                                SarthiLanguage.GUJARATI -> "ગુજ"
                                SarthiLanguage.HINDI -> "हिन्"
                                SarthiLanguage.ENGLISH -> "EN"
                            },
                            fontFamily = if (language == SarthiLanguage.ENGLISH) HeaderEnglishSansFamily else NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            color = iconColor
                        )
                        Icon(
                            imageVector = Icons.Filled.ArrowDropDown,
                            contentDescription = "ભાષા પસંદ કરો",
                            tint = iconColor,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                DropdownMenu(
                    expanded = showLanguageMenu,
                    onDismissRequest = onToggleLanguageMenu,
                    containerColor = palette.cardSurface
                ) {
                    SarthiLanguage.entries.forEach { lang ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = lang.labelNative,
                                        fontFamily = if (lang == SarthiLanguage.ENGLISH) HeaderEnglishSansFamily else NotoSansGujaratiFontFamily,
                                        fontWeight = if (lang == language) FontWeight.Bold else FontWeight.Normal,
                                        color = palette.textPrimary
                                    )
                                    if (lang == language) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null,
                                            tint = NavinDeepForestActive,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            },
                            onClick = { onSelectLanguage(lang) }
                        )
                    }
                }
            }

            IconButton(
                onClick = onVoiceToggle,
                modifier = Modifier.testTag("sarthi_header_voice_btn")
            ) {
                Icon(
                    imageVector = if (isAudioActive) Icons.Filled.GraphicEq else Icons.Outlined.HeadsetMic,
                    contentDescription = "લાઈવ વોઈસ મોડ",
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onOpenHistory,
                modifier = Modifier.testTag("sarthi_header_history_btn")
            ) {
                Icon(
                    imageVector = Icons.Outlined.History,
                    contentDescription = "ચેટ હિસ્ટ્રી",
                    tint = iconColor,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Centered Branding Block (two leaves + Navin AI + pill subtitle)
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(top = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            DoubleForestLeavesIcon(modifier = Modifier.size(width = 40.dp, height = 28.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                text = title,
                fontFamily = HeaderEnglishSansFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 28.sp,
                lineHeight = 32.sp,
                color = headingColor,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(5.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = if (palette.isDark) NavinDeepForestActive.copy(alpha = 0.55f) else NavinSubtitlePillBg
            ) {
                Text(
                    text = "આપનો ડિજિટલ સહાયક",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = headingColor,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun DoubleForestLeavesIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Left smaller lighter green leaf
        val leftLeaf = Path().apply {
            moveTo(w * 0.44f, h * 0.88f)
            cubicTo(w * 0.16f, h * 0.78f, w * 0.08f, h * 0.42f, w * 0.12f, h * 0.22f)
            cubicTo(w * 0.34f, h * 0.24f, w * 0.48f, h * 0.52f, w * 0.44f, h * 0.88f)
            close()
        }
        drawPath(path = leftLeaf, color = Color(0xFF4A934A))

        // Right larger deep green leaf with subtle center vein cutout
        val rightLeaf = Path().apply {
            moveTo(w * 0.43f, h * 0.90f)
            cubicTo(w * 0.42f, h * 0.44f, w * 0.62f, h * 0.12f, w * 0.90f, h * 0.08f)
            cubicTo(w * 0.90f, h * 0.52f, w * 0.72f, h * 0.88f, w * 0.43f, h * 0.90f)
            close()
        }
        drawPath(path = rightLeaf, color = Color(0xFF1F632E))
        drawLine(
            color = NavinCreamCanvas.copy(alpha = 0.70f),
            start = androidx.compose.ui.geometry.Offset(w * 0.46f, h * 0.86f),
            end = androidx.compose.ui.geometry.Offset(w * 0.78f, h * 0.28f),
            strokeWidth = 1.6.dp.toPx()
        )
    }
}
