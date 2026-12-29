package com.example.ui.gpstracking

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.EmployeeEntity
import com.example.data.local.GpsDailyReportEntity
import com.example.data.local.StaffGpsLocationEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.data.repository.GpsTrackingRemoteConfig
import com.example.ui.theme.HrmsExecBg
import com.example.ui.theme.HrmsExecBorder
import com.example.ui.theme.HrmsExecGold
import com.example.ui.theme.HrmsExecGoldSoft
import com.example.ui.theme.HrmsExecMetaBg
import com.example.ui.theme.HrmsExecPrimary
import com.example.ui.theme.HrmsExecRoseBg
import com.example.ui.theme.HrmsExecRoseText
import com.example.ui.theme.HrmsExecSlate
import com.example.ui.theme.HrmsExecSlateDark
import com.example.ui.theme.HrmsExecSurface
import com.example.util.StaffGpsAnalyticsEngine
import com.example.viewmodel.StaffGpsKpi
import java.util.Locale

fun parseHexSafe(hex: String, fallback: Color = HrmsExecPrimary): Color =
    runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)

fun staffInitials(name: String): String {
    val clean = name.trim().ifBlank { "ST" }
    val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
    return if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}".uppercase()
    else clean.take(2).uppercase()
}

@Composable
fun StaffGpsKpiStrip(kpi: StaffGpsKpi, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        KpiTile(Modifier.weight(1f), "કુલ સ્ટાફ", "${kpi.totalStaff}", HrmsExecPrimary, HrmsExecSurface)
        KpiTile(Modifier.weight(1f), "લાઇવ", "${kpi.reportingNow}", Color(0xFF15803D), HrmsExecSurface)
        KpiTile(Modifier.weight(1f), "ઓફલાઇન", "${kpi.staleOrOffline}", HrmsExecSlate, HrmsExecSurface)
        KpiTile(
            Modifier.weight(1f),
            "એલર્ટ",
            "${kpi.outOfBeatAlerts}",
            if (kpi.outOfBeatAlerts > 0) HrmsExecRoseText else HrmsExecGold,
            if (kpi.outOfBeatAlerts > 0) HrmsExecRoseBg else HrmsExecGoldSoft
        )
    }
}

@Composable
private fun KpiTile(
    modifier: Modifier,
    label: String,
    value: String,
    accent: Color,
    bg: Color
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, HrmsExecBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = HrmsExecSlate,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StaffLiveBeaconCard(
    status: StaffGpsStatusEntity,
    phoneNumber: String,
    distanceKm: Double,
    trackedMinutes: Int,
    context: Context,
    onViewOnMap: () -> Unit
) {
    val now = System.currentTimeMillis()
    val ageMs = if (status.lastLocationAt > 0L) now - status.lastLocationAt else Long.MAX_VALUE
    val isLive = status.isTrackingActive && ageMs <= StaffGpsAnalyticsEngine.ACTIVE_ONLINE_THRESHOLD_MS
    val routeColor = parseHexSafe(status.routeColorHex, HrmsExecPrimary)
    val badgeBg = if (isLive) Color(0xFFDCFCE7) else HrmsExecMetaBg
    val badgeFg = if (isLive) Color(0xFF166534) else HrmsExecSlate

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onViewOnMap() }
            .testTag("gps_staff_card_${status.staffId}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
        border = BorderStroke(1.dp, HrmsExecBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(routeColor),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = staffInitials(status.staffName),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = status.staffName.ifBlank { "વન સ્ટાફ" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = HrmsExecSlateDark,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.width(6.dp))
                        Surface(
                            color = badgeBg,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (isLive) "લાઇવ" else "છેલ્લું",
                                color = badgeFg,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "${status.designation.ifBlank { "વન રક્ષક" }} • ${status.beatId.ifBlank { "ખોડિયાર રાઉન્ડ" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = HrmsExecSlate,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (phoneNumber.isNotBlank()) {
                    IconButton(
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phoneNumber")))
                            }
                        },
                        modifier = Modifier.testTag("gps_call_${status.staffId}")
                    ) {
                        Icon(Icons.Filled.Call, contentDescription = "કોલ કરો", tint = HrmsExecPrimary)
                    }
                    IconButton(
                        onClick = {
                            val cleanPhone = phoneNumber.filter { it.isDigit() }
                            val waNum = if (cleanPhone.length == 10) "91$cleanPhone" else cleanPhone
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$waNum")))
                            }
                        },
                        modifier = Modifier.testTag("gps_wa_${status.staffId}")
                    ) {
                        Icon(Icons.Filled.Chat, contentDescription = "WhatsApp સંદેશ", tint = Color(0xFF15803D))
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricChip("અંતર", String.format(Locale.US, "%.2f km", distanceKm))
                MetricChip("ટ્રેક સમય", StaffGpsAnalyticsEngine.formatDuration(trackedMinutes))
                MetricChip("ચોકસાઈ", "±${status.accuracy.toInt()}m")
                MetricChip("બેટરી", if (status.batteryLevel >= 0) "${status.batteryLevel}%" else "—")
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "છેલ્લો સિંક: ${StaffGpsAnalyticsEngine.formatIstTime(status.lastSyncAt)} • ${status.networkStatus}",
                    style = MaterialTheme.typography.labelSmall,
                    color = HrmsExecSlate
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(routeColor)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "રૂટ રંગ",
                        style = MaterialTheme.typography.labelSmall,
                        color = HrmsExecSlate
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricChip(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = HrmsExecPrimary)
        Text(text = label, fontSize = 10.sp, color = HrmsExecSlate)
    }
}

@Composable
fun GpsConsentDialog(
    onAccept: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HrmsExecSurface,
        title = {
            Text(
                text = "24x7 GPS ટ્રેકિંગ સંમતિ",
                fontWeight = FontWeight.Bold,
                color = HrmsExecPrimary
            )
        },
        text = {
            Text(
                text = "ખોડિયાર રાઉન્ડની સત્તાવાર ફરજ, વન સુરક્ષા અને કટોકટી સહાય માટે આ એપ બેકગ્રાઉન્ડમાં પણ તમારું GPS લોકેશન, ચોકસાઈ, બેટરી અને નેટવર્ક સ્થિતિ રેકોર્ડ કરીને ફક્ત વનપાલશ્રી/અધિકારી સાથે સુરક્ષિત રીતે સિંક કરશે. તમે કોઈપણ સમયે ટ્રેકિંગ થોભાવી શકો છો.",
                color = HrmsExecSlateDark,
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                modifier = Modifier.testTag("gps_consent_accept_button")
            ) {
                Text("સંમતિ આપું છું અને શરૂ કરો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો", color = HrmsExecSlate) }
        }
    )
}

@Composable
fun GpsAdminConfigDialog(
    current: GpsTrackingRemoteConfig,
    onSave: (intervalSec: Int, minDistMeters: Float, hourIst: Int, minuteIst: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var intervalSec by remember { mutableStateOf((current.intervalMs / 1000L).toString()) }
    var minDist by remember { mutableStateOf(current.minDistanceMeters.toInt().toString()) }
    var hourIst by remember { mutableStateOf(current.autoReportHourIst.toString()) }
    var minuteIst by remember { mutableStateOf(current.autoReportMinuteIst.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HrmsExecSurface,
        title = { Text("GPS ટ્રેકિંગ સેટિંગ્સ (Admin)", color = HrmsExecPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = intervalSec,
                    onValueChange = { intervalSec = it.filter(Char::isDigit) },
                    label = { Text("અંતરાલ (સેકંડ, 15 થી 900)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = minDist,
                    onValueChange = { minDist = it.filter(Char::isDigit) },
                    label = { Text("ન્યૂનતમ અંતર ફિલ્ટર (મીટર)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = hourIst,
                        onValueChange = { hourIst = it.filter(Char::isDigit) },
                        label = { Text("રિપોર્ટ કલાક (IST)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minuteIst,
                        onValueChange = { minuteIst = it.filter(Char::isDigit) },
                        label = { Text("મિનિટ") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        (intervalSec.toIntOrNull() ?: 60).coerceIn(15, 900),
                        (minDist.toFloatOrNull() ?: 100f).coerceIn(10f, 1000f),
                        (hourIst.toIntOrNull() ?: 23).coerceIn(0, 23),
                        (minuteIst.toIntOrNull() ?: 55).coerceIn(0, 59)
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                modifier = Modifier.testTag("gps_admin_config_save_button")
            ) {
                Text("સાચવો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("બંધ કરો", color = HrmsExecSlate) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ManualGpsReportDialog(
    employees: List<EmployeeEntity>,
    statuses: List<StaffGpsStatusEntity>,
    onGenerate: (scope: String, staffId: String, name: String, designation: String, beat: String, hoursBack: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var scope by remember { mutableStateOf("TEAM") }
    var beatFilter by remember { mutableStateOf("ALL") }
    var hoursBack by remember { mutableStateOf(24) }
    var expandedStaff by remember { mutableStateOf(false) }

    val staffOptions = remember(employees, statuses) {
        val map = linkedMapOf<String, Triple<String, String, String>>()
        statuses.forEach { map[it.staffId] = Triple(it.staffName, it.designation, it.beatId) }
        employees.filter { it.status == "ACTIVE" }.forEach {
            if (!map.containsKey(it.id)) map[it.id] = Triple(it.name, it.effectiveDesignation(), it.effectiveBeat())
        }
        map.toList()
    }
    var selectedStaffIdx by remember { mutableStateOf(0) }

    val beats = listOf("ALL" to "તમામ બીટ", "દુબડી" to "દુબડી બીટ", "સામુદ્રી" to "સામુદ્રી બીટ", "વિછૂડા" to "વિછૂડા બીટ", "નાકા" to "નાકા પોસ્ટ")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = HrmsExecSurface,
        title = { Text("મેન્યુઅલ GPS રિપોર્ટ બનાવો", color = HrmsExecPrimary, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = scope == "TEAM",
                        onClick = { scope = "TEAM" },
                        label = { Text("તમામ ટીમ") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = HrmsExecPrimary, selectedLabelColor = Color.White)
                    )
                    FilterChip(
                        selected = scope == "INDIVIDUAL",
                        onClick = { scope = "INDIVIDUAL" },
                        label = { Text("વ્યક્તિગત") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = HrmsExecPrimary, selectedLabelColor = Color.White)
                    )
                }

                if (scope == "INDIVIDUAL" && staffOptions.isNotEmpty()) {
                    val chosen = staffOptions.getOrNull(selectedStaffIdx) ?: staffOptions.first()
                    ExposedDropdownMenuBox(
                        expanded = expandedStaff,
                        onExpandedChange = { expandedStaff = it }
                    ) {
                        OutlinedTextField(
                            value = chosen.second.first,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("સ્ટાફ પસંદ કરો") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStaff) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = expandedStaff,
                            onDismissRequest = { expandedStaff = false }
                        ) {
                            staffOptions.forEachIndexed { idx, entry ->
                                DropdownMenuItem(
                                    text = { Text("${entry.second.first} (${entry.second.second})") },
                                    onClick = {
                                        selectedStaffIdx = idx
                                        expandedStaff = false
                                    }
                                )
                            }
                        }
                    }
                }

                Text("બીટ ફિલ્ટર", style = MaterialTheme.typography.labelMedium, color = HrmsExecSlate)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    beats.forEach { (code, label) ->
                        FilterChip(
                            selected = beatFilter == code,
                            onClick = { beatFilter = code },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Text("સમયગાળો", style = MaterialTheme.typography.labelMedium, color = HrmsExecSlate)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(6, 12, 24, 48, 168, 720).forEach { hrs ->
                        FilterChip(
                            selected = hoursBack == hrs,
                            onClick = { hoursBack = hrs },
                            label = { Text(if (hrs >= 24) "${hrs / 24}દિ." else "${hrs}ક.") }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val chosen = if (scope == "INDIVIDUAL") staffOptions.getOrNull(selectedStaffIdx) else null
                    onGenerate(
                        scope,
                        chosen?.first ?: "TEAM_ALL",
                        chosen?.second?.first ?: "ખોડિયાર રાઉન્ડ સંયુક્ત ટીમ",
                        chosen?.second?.second ?: "તમામ સ્ટાફ",
                        beatFilter,
                        hoursBack
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = HrmsExecPrimary),
                modifier = Modifier.testTag("gps_manual_report_confirm_button")
            ) {
                Text("રિપોર્ટ બનાવો")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("રદ કરો", color = HrmsExecSlate) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GpsReportSummaryCard(
    report: GpsDailyReportEntity,
    onExportPdf: () -> Unit,
    onExportXlsx: () -> Unit,
    onExportCsv: () -> Unit,
    onExportKml: () -> Unit,
    onExportGeoJson: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = HrmsExecSurface),
        border = BorderStroke(1.dp, HrmsExecBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = StaffGpsAnalyticsEngine.stripMarkdownStars(report.staffName),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = HrmsExecPrimary
                    )
                    Text(
                        text = "${report.reportDate} • ${report.beatId} • ${if (report.scope == "TEAM") "સંયુક્ત ટીમ" else report.designation}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HrmsExecSlate
                    )
                }
                Surface(color = HrmsExecGoldSoft, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = String.format(Locale.US, "%.2f km", report.totalDistanceKm),
                        color = HrmsExecGold,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                MetricChip("રેકોર્ડ્સ", "${report.totalRecords} (${report.validRecords})")
                MetricChip("હલનચલન", StaffGpsAnalyticsEngine.formatDuration(report.movementDurationMinutes))
                MetricChip("ટ્રેક ગાળો", StaffGpsAnalyticsEngine.formatDuration(report.trackedSpanMinutes))
                MetricChip("ચોકસાઈ", "${report.avgAccuracyMeters.toInt()}m")
            }

            Text(
                text = "સ્ટોપેજ (>20મિ.): ${report.stoppageCount} • બીટ બહાર: ${report.outOfBeatCount} • ખૂટતા અંતરાલ: ${report.missingIntervalsCount}",
                style = MaterialTheme.typography.labelSmall,
                color = HrmsExecSlate
            )
            Text(
                text = "છેલ્લું: ${StaffGpsAnalyticsEngine.formatDecimal(report.lastLat, report.lastLng)}",
                style = MaterialTheme.typography.labelSmall,
                color = HrmsExecSlate
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExportPill("PDF", Icons.Filled.PictureAsPdf, HrmsExecPrimary, onExportPdf)
                ExportPill("Excel", Icons.Filled.TableChart, Color(0xFF15803D), onExportXlsx)
                ExportPill("CSV", Icons.Filled.Description, HrmsExecSlateDark, onExportCsv)
                ExportPill("KML", Icons.Filled.Map, HrmsExecGold, onExportKml)
                ExportPill("GeoJSON", Icons.Filled.Download, HrmsExecSlate, onExportGeoJson)
                ExportPill("WhatsApp", Icons.Filled.Share, Color(0xFF16A34A), onShareWhatsApp)
            }
        }
    }
}

@Composable
private fun ExportPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, HrmsExecBorder),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = tint, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun HealthStatusRow(
    label: String,
    value: String,
    isGood: Boolean,
    valueColor: Color? = null,
    trailingAction: (@Composable () -> Unit)? = null
) {
    val resolvedColor = valueColor ?: if (isGood) HrmsExecPrimary else HrmsExecRoseText
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(HrmsExecBg, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = HrmsExecSlateDark,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = resolvedColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            trailingAction?.invoke()
        }
    }
}

@Composable
fun GpsAccuracyBadge(accuracyMeters: Float, hasFix: Boolean) {
    if (!hasFix || !accuracyMeters.isFinite() || accuracyMeters <= 0f) {
        Surface(
            color = HrmsExecMetaBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, HrmsExecBorder)
        ) {
            Text(
                text = "—",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = HrmsExecSlate,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        return
    }
    val tier = StaffGpsAnalyticsEngine.accuracyTier(accuracyMeters)
    val label = StaffGpsAnalyticsEngine.accuracyTierBadgeText(accuracyMeters)
    val (bg, fg, border) = when (tier) {
        com.example.util.GpsAccuracyTier.EXCELLENT -> Triple(HrmsExecPrimary, Color.White, HrmsExecPrimary)
        com.example.util.GpsAccuracyTier.GOOD -> Triple(Color(0xFFFEF3C7), Color(0xFF92400E), HrmsExecGold)
        com.example.util.GpsAccuracyTier.POOR -> Triple(HrmsExecRoseBg, HrmsExecRoseText, HrmsExecRoseText.copy(alpha = 0.4f))
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
