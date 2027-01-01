package com.example.ui.patrol

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.patrol.*
import com.example.service.ActivePatrolAlarmUi
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.NotoSansGujaratiFontFamily
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Exact Theme Palette requested for Patrol Schedule & Alarm Module
internal val PatrolDeepGreen = Color(0xFF0D4325)
internal val PatrolLightGreen = Color(0xFF3E7A5D)
internal val PatrolHeritageGold = Color(0xFFB58D31)
internal val PatrolSoftAlabaster = Color(0xFFF5F3EC)
internal val PatrolCardBorder = Color(0xFFE2E6DE)
internal val PatrolUploadBg = Color(0xFFF7F9F5)
internal val PatrolUploadDash = Color(0xFFA2BFA9)
internal val PatrolEntryCardBg = Color(0xFFFBFBFA)
internal val PatrolEntryBorder = Color(0xFFE6EAE2)
internal val PatrolSwitchTrackOff = Color(0xFFD6DDD7)
internal val PatrolMutedText = Color(0xFF56665B)
internal val PatrolToggleBorder = Color(0xFFDFDCD2)

@Composable
internal fun PatrolOfficialHeaderBar(
    selectedRound: String,
    onBack: () -> Unit
) {
    Surface(
        color = PatrolDeepGreen,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("patrol_schedule_back_btn")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "પાછા જાઓ",
                    tint = Color.White
                )
            }

            Image(
                painter = painterResource(id = R.drawable.img_ashoka_white),
                contentDescription = "ભારતનું રાષ્ટ્રીય પ્રતીક",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(40.dp)
                    .width(28.dp)
            )

            Spacer(Modifier.width(10.dp))

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "ગુજરાત વન વિભાગ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 21.sp,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "$selectedRound • પેટ્રોલિંગ શેડ્યૂલ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = Color.White.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(Modifier.width(10.dp))

            Image(
                painter = painterResource(id = R.drawable.img_gfd_official_logo),
                contentDescription = "ગુજરાત વન વિભાગ લોગો",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
            )

            Spacer(Modifier.width(8.dp))
        }
    }
}

@Composable
internal fun PatrolRangePdfUploadCard(
    state: PatrolScheduleState,
    isParsingFile: Boolean,
    showRoundMenu: Boolean,
    onPickFileClick: () -> Unit,
    onToggleRoundMenu: () -> Unit,
    onSelectRound: (String) -> Unit,
    onResyncClick: () -> Unit = {}
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, PatrolCardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Card Header + Month Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Description,
                        contentDescription = null,
                        tint = PatrolDeepGreen,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "રેન્જ પેટ્રોલિંગ PDF અપલોડ (6 રાઉન્ડ)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PatrolDeepGreen,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = PatrolHeritageGold.copy(alpha = 0.16f),
                    border = BorderStroke(0.8.dp, PatrolHeritageGold.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = state.monthLabel,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        color = PatrolDeepGreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "1 અથવા વધુ PDF (વિગતવાર ઓર્ડર + તારીજ) એકસાથે કે વારાફરતી અપલોડ કરો. ${state.selectedRound} ની તારીખો, ટીમ, બીટ, સ્ટાફ અને સમય આપોઆપ મર્જ થશે.",
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 12.sp,
                lineHeight = 17.5.sp,
                color = PatrolMutedText
            )

            // Dashed Green Drag & Drop / Pick File Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(PatrolUploadBg)
                    .clickable(enabled = !isParsingFile, onClick = onPickFileClick)
                    .testTag("patrol_upload_pdf_zone"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    drawRoundRect(
                        color = PatrolUploadDash,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                        ),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isParsingFile) {
                        CircularProgressIndicator(
                            color = PatrolDeepGreen,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = "ફાઈલ વાંચીને તારીખો અલગ થઈ રહી છે...",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = PatrolDeepGreen,
                            textAlign = TextAlign.Center
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = "PDF અથવા Excel અપલોડ કરો",
                            tint = PatrolLightGreen,
                            modifier = Modifier.size(34.dp)
                        )
                        Text(
                            text = "એક અથવા વધુ PDF અહીં પસંદ કરો (PDF, Excel)",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = PatrolDeepGreen,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "ગુજરાતી OCR / નવા મહિના માટે AI ઓટો-ડિટેક્શન",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.sp,
                            color = PatrolMutedText,
                            textAlign = TextAlign.Center
                        )
                        if (state.uploadSuccess && (state.uploadedFiles.isNotEmpty() || state.uploadedFileName.isNotBlank())) {
                            val badgeLabel = if (state.uploadedFiles.size > 1) {
                                "${PatrolDateFormatterGu.toGujaratiDigits(state.uploadedFiles.size)} ફાઈલો મર્જ (${state.uploadedFileSizeLabel}) ✓ સફળ"
                            } else {
                                val name = state.uploadedFiles.firstOrNull() ?: state.uploadedFileName
                                "$name (${state.uploadedFileSizeLabel}) ✓ અપલોડ સફળ"
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFFE5F2E8),
                                border = BorderStroke(1.dp, PatrolLightGreen.copy(alpha = 0.45f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = PatrolLightGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = badgeLabel,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PatrolDeepGreen,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (state.uploadedFiles.size > 1) {
                                Text(
                                    text = state.uploadedFiles.joinToString(" • "),
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 10.5.sp,
                                    color = PatrolMutedText,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            if (state.hasSkippedManualEdits) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFFFF8E7),
                    border = BorderStroke(1.dp, PatrolHeritageGold.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "તમારા મેન્યુઅલ એડિટ સુરક્ષિત રખાયા છે.",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = PatrolDeepGreen,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = onResyncClick,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("patrol_resync_manual_btn")
                        ) {
                            Text(
                                text = "ફરીથી અપડેટ કરો",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = PatrolDeepGreen
                            )
                        }
                    }
                }
            }

            // Target Round Dropdown Filter
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "પસંદ કરેલ રાઉન્ડ:",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = PatrolDeepGreen
                    )
                    Box {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = PatrolUploadBg,
                            border = BorderStroke(1.dp, PatrolHeritageGold.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onToggleRoundMenu)
                                .testTag("patrol_round_dropdown")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = state.selectedRound,
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = PatrolDeepGreen
                                )
                                Icon(
                                    imageVector = Icons.Filled.ArrowDropDown,
                                    contentDescription = "રાઉન્ડ પસંદ કરો",
                                    tint = PatrolHeritageGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showRoundMenu,
                            onDismissRequest = onToggleRoundMenu,
                            containerColor = Color.White
                        ) {
                            RANGE_PATROL_ROUNDS.forEach { round ->
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = round,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = if (round == state.selectedRound) FontWeight.Bold else FontWeight.Normal,
                                                color = PatrolDeepGreen
                                            )
                                            if (round == state.selectedRound) {
                                                Icon(
                                                    imageVector = Icons.Filled.Check,
                                                    contentDescription = null,
                                                    tint = PatrolLightGreen,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    },
                                    onClick = { onSelectRound(round) }
                                )
                            }
                        }
                    }
                }
                Text(
                    text = "ફક્ત ${state.selectedRound} નું શીડ્યુલ ફિલ્ટર થયેલ છે",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = PatrolLightGreen,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun PatrolAlarmSettingsCard(
    settings: PatrolAlarmSettings,
    isPreviewPlaying: Boolean,
    onMorningToggle: (Boolean) -> Unit,
    onEveningToggle: (Boolean) -> Unit,
    onTestRingtone: () -> Unit,
    onVolumeChange: (Int) -> Unit,
    onRingOnPatrolDaysToggle: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, PatrolCardBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NotificationsActive,
                    contentDescription = null,
                    tint = PatrolHeritageGold,
                    modifier = Modifier.size(21.dp)
                )
                Text(
                    text = "પેટ્રોલિંગ એલાર્મ & રિંગ સેટિંગ્સ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = PatrolDeepGreen
                )
            }

            // Morning 09:00 AM Row
            AlarmTimeRow(
                title = "સવારે 09:00 વાગ્યે (09:00 AM)",
                subtitle = "પેટ્રોલિંગના દિવસે સવારનું રીમાઇન્ડર",
                checked = settings.morningEnabled,
                onCheckedChange = onMorningToggle,
                switchTag = "patrol_alarm_morning_switch"
            )

            HorizontalDivider(thickness = 0.8.dp, color = PatrolEntryBorder)

            // Evening 08:00 PM Row
            AlarmTimeRow(
                title = "સાંજે 08:00 વાગ્યે (08:00 PM)",
                subtitle = "પેટ્રોલિંગના દિવસે સાંજ/રાત્રિ રીમાઇન્ડર",
                checked = settings.eveningEnabled,
                onCheckedChange = onEveningToggle,
                switchTag = "patrol_alarm_evening_switch"
            )

            HorizontalDivider(thickness = 0.8.dp, color = PatrolEntryBorder)

            // Ringtone Test Pill Button
            Surface(
                shape = RoundedCornerShape(50),
                color = if (isPreviewPlaying) Color(0xFFFEE2E2) else PatrolUploadBg,
                border = BorderStroke(
                    1.dp,
                    if (isPreviewPlaying) Color(0xFFDC2626) else PatrolLightGreen.copy(alpha = 0.55f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onTestRingtone)
                    .testTag("patrol_test_ringtone_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Filled.Stop else Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = if (isPreviewPlaying) Color(0xFFDC2626) else PatrolDeepGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isPreviewPlaying) "રિંગટોન ટેસ્ટ બંધ કરો" else "${settings.ringtoneLabel} (ટેસ્ટ)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = if (isPreviewPlaying) Color(0xFFDC2626) else PatrolDeepGreen
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = if (isPreviewPlaying) Icons.Filled.VolumeUp else Icons.Outlined.VolumeUp,
                        contentDescription = null,
                        tint = if (isPreviewPlaying) Color(0xFFDC2626) else PatrolHeritageGold,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // Volume Slider
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "એલાર્મ અવાજ (Volume)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = PatrolMutedText
                    )
                    Text(
                        text = "${settings.volumePercent}%",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = PatrolDeepGreen
                    )
                }
                Slider(
                    value = settings.volumePercent.toFloat(),
                    onValueChange = { onVolumeChange(it.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = PatrolDeepGreen,
                        activeTrackColor = PatrolLightGreen,
                        inactiveTrackColor = PatrolSwitchTrackOff
                    ),
                    modifier = Modifier.testTag("patrol_alarm_volume_slider")
                )
            }

            // Ring on Patrol Days Checkbox
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onRingOnPatrolDaysToggle(!settings.ringOnPatrolDays) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = settings.ringOnPatrolDays,
                    onCheckedChange = onRingOnPatrolDaysToggle,
                    colors = CheckboxDefaults.colors(
                        checkedColor = PatrolLightGreen,
                        uncheckedColor = PatrolMutedText
                    ),
                    modifier = Modifier.testTag("patrol_ring_on_days_checkbox")
                )
                Text(
                    text = "રિંગ વગાડીને એલાર્મ વગાડો (Alarm on patrol days)",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = PatrolDeepGreen,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AlarmTimeRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    switchTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(if (checked) Color(0xFFE6EFE8) else Color(0xFFF0F1ED)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.Alarm,
                contentDescription = null,
                tint = if (checked) PatrolDeepGreen else PatrolMutedText,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = PatrolDeepGreen
            )
            Text(
                text = subtitle,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 11.5.sp,
                color = PatrolMutedText
            )
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = if (checked) Icons.Outlined.VolumeUp else Icons.Outlined.VolumeOff,
                    contentDescription = null,
                    tint = if (checked) PatrolLightGreen else PatrolMutedText,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = if (checked) "રિંગટોન ચાલુ" else "રિંગટોન બંધ",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (checked) PatrolLightGreen else PatrolMutedText
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = PatrolLightGreen,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = PatrolSwitchTrackOff,
                uncheckedBorderColor = Color.Transparent
            ),
            modifier = Modifier.testTag(switchTag)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PatrolScheduleEntryCard(
    entry: PatrolScheduleEntry,
    alarmSummary: String,
    alarmsEnabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeBg = if (entry.isNight) Color(0xFFECE7F6) else Color(0xFFE7F1EA)
    val badgeFg = if (entry.isNight) Color(0xFF4A2E7E) else PatrolDeepGreen

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PatrolEntryCardBg,
        border = BorderStroke(1.dp, PatrolEntryBorder),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CalendarToday,
                        contentDescription = null,
                        tint = PatrolDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "${entry.displayDateGu} (${entry.dayOfWeekGu})",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.5.sp,
                        color = PatrolDeepGreen,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onEdit,
                    modifier = Modifier.testTag("patrol_edit_entry_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = "એડિટ કરો",
                        tint = PatrolDeepGreen,
                        modifier = Modifier.size(19.dp)
                    )
                }

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("patrol_delete_entry_${entry.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "ડિલીટ કરો",
                        tint = Color(0xFFB91C1C),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            // Badges row: Team Code, Patrol Type, Manually Edited
            FlowRow(
                modifier = Modifier.padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (entry.teamCode.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = PatrolHeritageGold.copy(alpha = 0.2f),
                        border = BorderStroke(0.8.dp, PatrolHeritageGold.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "ટીમ: ${entry.teamCode}",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = PatrolDeepGreen,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeBg
                ) {
                    Text(
                        text = entry.patrolTypeLabel,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        color = badgeFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }

                if (entry.manuallyEdited) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFE0F2FE),
                        border = BorderStroke(0.8.dp, Color(0xFF0284C7).copy(alpha = 0.4f))
                    ) {
                        Text(
                            text = "એડિટેડ",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.5.sp,
                            color = Color(0xFF0369A1),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (entry.beats.isNotEmpty()) {
                EntryMetaRow(
                    icon = Icons.Outlined.Terrain,
                    label = "બીટ: ${entry.beats.joinToString(" • ")}",
                    tint = PatrolLightGreen
                )
            }

            if (entry.staffNames.isNotEmpty()) {
                EntryMetaRow(
                    icon = Icons.Outlined.Groups,
                    label = "સ્ટાફ: ${entry.staffNames.joinToString(", ")}",
                    tint = PatrolDeepGreen
                )
            }

            if (entry.timeWindow.isNotBlank() || entry.startEndLocation.isNotBlank()) {
                val timeLoc = listOf(entry.timeWindow, entry.startEndLocation)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                EntryMetaRow(
                    icon = Icons.Outlined.Schedule,
                    label = timeLoc,
                    tint = PatrolMutedText
                )
            }

            if (entry.specialNotes.isNotBlank()) {
                EntryMetaRow(
                    icon = Icons.Outlined.StickyNote2,
                    label = "નોંધ: ${entry.specialNotes}",
                    tint = Color(0xFF8A5A00)
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                modifier = Modifier.padding(top = 1.dp, end = 8.dp)
            ) {
                Icon(
                    imageVector = if (alarmsEnabled) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                    contentDescription = null,
                    tint = if (alarmsEnabled) PatrolHeritageGold else PatrolMutedText,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = alarmSummary,
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = PatrolMutedText
                )
            }
        }
    }
}

@Composable
private fun EntryMetaRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.padding(end = 10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier
                .padding(top = 2.dp)
                .size(14.dp)
        )
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 12.sp,
            lineHeight = 16.5.sp,
            color = PatrolDeepGreen.copy(alpha = 0.9f)
        )
    }
}

@Composable
internal fun PatrolDateEditorDialog(
    selectedRound: String,
    defaultMonthYear: String,
    initialEntry: PatrolScheduleEntry? = null,
    onDismiss: () -> Unit,
    onSave: (
        dateIso: String,
        patrolType: String,
        isNight: Boolean,
        teamCode: String,
        beats: List<String>,
        staffNames: List<String>,
        timeWindow: String,
        startEndLocation: String,
        specialNotes: String
    ) -> Unit
) {
    val initParts = remember(initialEntry, defaultMonthYear) {
        val baseIso = initialEntry?.dateIso?.takeIf { it.length >= 10 }
            ?: if (defaultMonthYear.matches(Regex("""^20\d{2}-(0[1-9]|1[0-2])$"""))) {
                "$defaultMonthYear-01"
            } else {
                val cal = Calendar.getInstance()
                String.format(
                    Locale.US,
                    "%04d-%02d-%02d",
                    cal.get(Calendar.YEAR),
                    cal.get(Calendar.MONTH) + 1,
                    cal.get(Calendar.DAY_OF_MONTH)
                )
            }
        val parts = baseIso.split("-")
        Triple(
            parts.getOrNull(0)?.toIntOrNull() ?: 2027,
            parts.getOrNull(1)?.toIntOrNull() ?: 1,
            parts.getOrNull(2)?.toIntOrNull() ?: 1
        )
    }

    var year by remember { mutableIntStateOf(initParts.first) }
    var month by remember { mutableIntStateOf(initParts.second.coerceIn(1, 12)) }
    var day by remember { mutableIntStateOf(initParts.third.coerceIn(1, 31)) }
    var selectedTypeIndex by remember {
        val idx = initialEntry?.let { e ->
            PATROL_TYPE_OPTIONS.indexOfFirst { it.first == e.patrolTypeLabel }
                .takeIf { it >= 0 } ?: if (e.isNight) 2 else 0
        } ?: 0
        mutableIntStateOf(idx)
    }
    var teamCode by remember { mutableStateOf(initialEntry?.teamCode.orEmpty()) }
    var beatsText by remember { mutableStateOf(initialEntry?.beats?.joinToString(", ").orEmpty()) }
    var staffText by remember { mutableStateOf(initialEntry?.staffNames?.joinToString(", ").orEmpty()) }
    var timeWindow by remember { mutableStateOf(initialEntry?.timeWindow.orEmpty()) }
    var startEndLocation by remember { mutableStateOf(initialEntry?.startEndLocation.orEmpty()) }
    var specialNotes by remember { mutableStateOf(initialEntry?.specialNotes.orEmpty()) }

    val maxDaysInMonth = remember(year, month) {
        val c = Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month - 1)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        c.getActualMaximum(Calendar.DAY_OF_MONTH)
    }
    val safeDay = day.coerceIn(1, maxDaysInMonth)
    val previewIso = remember(year, month, safeDay) {
        String.format(Locale.US, "%04d-%02d-%02d", year, month, safeDay)
    }
    val (previewDisp, previewDow) = remember(previewIso) {
        PatrolDateFormatterGu.formatDateParts(previewIso)
    }

    val isEditing = initialEntry != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        title = {
            Text(
                text = if (isEditing) "પેટ્રોલિંગ તારીખ એડિટ કરો" else "નવી પેટ્રોલિંગ તારીખ ઉમેરો",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = PatrolDeepGreen
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "રાઉન્ડ: ${initialEntry?.roundName ?: selectedRound}",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PatrolLightGreen
                )

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = PatrolUploadBg,
                    border = BorderStroke(1.dp, PatrolCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "$previewDisp ($previewDow)",
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = PatrolDeepGreen,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 12.dp)
                    )
                }

                // Compact Day / Month / Year Steppers (each touch target >= 48.dp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DateStepperColumn("દિવસ", safeDay, { day = if (safeDay <= 1) maxDaysInMonth else safeDay - 1 }, { day = if (safeDay >= maxDaysInMonth) 1 else safeDay + 1 })
                    DateStepperColumn("મહિનો", month, { month = if (month <= 1) 12 else month - 1 }, { month = if (month >= 12) 1 else month + 1 })
                    DateStepperColumn("વર્ષ", year, { year = (year - 1).coerceAtLeast(2025) }, { year = (year + 1).coerceAtMost(2035) })
                }

                Text(
                    text = "પેટ્રોલિંગ પ્રકાર:",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = PatrolDeepGreen
                )

                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    PATROL_TYPE_OPTIONS.forEachIndexed { idx, (label, _) ->
                        val selected = selectedTypeIndex == idx
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) PatrolDeepGreen else PatrolUploadBg,
                            border = BorderStroke(1.dp, if (selected) PatrolDeepGreen else PatrolCardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { selectedTypeIndex = idx }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = label,
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) Color.White else PatrolDeepGreen
                                )
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = teamCode,
                    onValueChange = { teamCode = it },
                    label = { Text("ટીમ કોડ (દા.ત. S-2)", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = beatsText,
                    onValueChange = { beatsText = it },
                    label = { Text("બીટ (અલ્પવિરામથી: દુબડી, સામુદ્રી, વિછુડા)", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = staffText,
                    onValueChange = { staffText = it },
                    label = { Text("સ્ટાફ નામો (અલ્પવિરામથી અલગ)", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = timeWindow,
                    onValueChange = { timeWindow = it },
                    label = { Text("સમય (દા.ત. રાત્રે 11:00 થી 04:00)", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = startEndLocation,
                    onValueChange = { startEndLocation = it },
                    label = { Text("સ્થળ / ડેપો (દા.ત. પ્લાસવા ડેપો)", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = specialNotes,
                    onValueChange = { specialNotes = it },
                    label = { Text("ખાસ નોંધ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val (typeLabel, isNight) = PATROL_TYPE_OPTIONS[selectedTypeIndex]
                    val beats = beatsText.split(",", "،", "•").map { it.trim() }.filter { it.isNotBlank() }.distinct()
                    val staff = staffText.split(",", "،").map { it.trim() }.filter { it.isNotBlank() }.distinct()
                    onSave(
                        previewIso,
                        typeLabel,
                        isNight,
                        teamCode.trim(),
                        beats,
                        staff,
                        timeWindow.trim(),
                        startEndLocation.trim(),
                        specialNotes.trim()
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = PatrolDeepGreen),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    text = if (isEditing) "સાચવો" else "ઉમેરો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = PatrolMutedText)
            }
        }
    )
}

@Composable
internal fun ConfirmDeleteMonthDialog(
    monthLabel: String,
    count: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val countGu = PatrolDateFormatterGu.toGujaratiDigits(count)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color.White,
        icon = {
            Icon(
                imageVector = Icons.Outlined.DeleteSweep,
                contentDescription = null,
                tint = Color(0xFFB91C1C),
                modifier = Modifier.size(32.dp)
            )
        },
        title = {
            Text(
                text = "આ મહિનાનું તમામ ડિલીટ કરો?",
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = PatrolDeepGreen,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = "$monthLabel ની કુલ $countGu પેટ્રોલિંગ તારીખો અને તેના 09:00 AM / 08:00 PM એલાર્મ કાયમી ધોરણે દૂર થશે.",
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 13.5.sp,
                lineHeight = 20.sp,
                color = PatrolMutedText,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("patrol_confirm_delete_month_btn")
            ) {
                Text("તમામ ડિલીટ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = PatrolMutedText)
            }
        }
    )
}

@Composable
private fun DateStepperColumn(
    label: String,
    value: Int,
    onDec: () -> Unit,
    onInc: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            fontFamily = NotoSansGujaratiFontFamily,
            fontSize = 11.sp,
            color = PatrolMutedText
        )
        IconButton(onClick = onInc) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "$label વધારો", tint = PatrolDeepGreen)
        }
        Text(
            text = if (value < 10) "0$value" else value.toString(),
            fontFamily = HeaderEnglishSansFamily,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            color = PatrolDeepGreen
        )
        IconButton(onClick = onDec) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "$label ઘટાડો", tint = PatrolDeepGreen)
        }
    }
}

@Composable
internal fun ActivePatrolAlarmDialog(
    alarm: ActivePatrolAlarmUi,
    onDismissAlarm: () -> Unit,
    onStartGpsTracking: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissAlarm,
        containerColor = Color.White,
        icon = {
            Icon(
                imageVector = Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = Color(0xFFDC2626),
                modifier = Modifier.size(36.dp)
            )
        },
        title = {
            Text(
                text = alarm.title,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp,
                color = PatrolDeepGreen,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Text(
                text = alarm.body,
                fontFamily = NotoSansGujaratiFontFamily,
                fontSize = 14.sp,
                lineHeight = 21.sp,
                color = PatrolMutedText,
                textAlign = TextAlign.Center
            )
        },
        confirmButton = {
            Button(
                onClick = onStartGpsTracking,
                colors = ButtonDefaults.buttonColors(containerColor = PatrolDeepGreen),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("GPS ટ્રેકિંગ શરૂ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismissAlarm,
                border = BorderStroke(1.dp, Color(0xFFDC2626)),
                shape = RoundedCornerShape(50),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("એલાર્મ બંધ કરો", fontFamily = NotoSansGujaratiFontFamily, color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
            }
        }
    )
}
