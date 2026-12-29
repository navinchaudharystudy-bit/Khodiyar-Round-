package com.example.ui.gpspatrol

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.model.AccessLevel
import com.example.data.repository.RolePasswordRepository
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.PatrolChartMode
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
internal fun GpsPatrolSettingsDialog(
    initialTab: GpsSettingsTab = GpsSettingsTab.RECORDING,
    settings: GpsPatrolAdvancedSettings,
    totalTrips: Int,
    binnedTrips: Int,
    storageMb: Double,
    onUpdateSettings: (GpsPatrolAdvancedSettings) -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onResetAgps: () -> Unit,
    onEraseAllContentVerified: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val roleRepo = remember(context) { RolePasswordRepository(context) }

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var showDangerPinDialog by remember { mutableStateOf(false) }
    var showAltCorrectionModal by remember { mutableStateOf(false) }
    var showGpsIssuesGuideDialog by remember { mutableStateOf(false) }
    var showMeasurementUnitsModal by remember { mutableStateOf(false) }

    val hasBgLocation = remember(context, activeTab) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color(0xFF0F1B15),
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(HeaderDeepGreen)
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = HeroPillGoldBg)
                    }
                    Text(
                        text = "GPS પેટ્રોલિંગ • Settings",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.5.sp,
                        color = HeroPillGoldBg
                    )
                }

                // Scrollable 6-Tab Bar
                ScrollableTabRow(
                    selectedTabIndex = activeTab.ordinal,
                    containerColor = GpsDarkPanel,
                    contentColor = HeroPillGoldBg,
                    edgePadding = 8.dp
                ) {
                    GpsSettingsTab.entries.forEach { tab ->
                        Tab(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            text = {
                                Text(
                                    text = tab.label,
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                    color = if (activeTab == tab) HeroPillGoldBg else Color.White.copy(alpha = 0.72f)
                                )
                            }
                        )
                    }
                }

                // Tab Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (activeTab) {
                        GpsSettingsTab.RECORDING -> {
                            SettingsCard("Background location permission") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (hasBgLocation) "બેકગ્રાઉન્ડ લોકેશન ચાલુ છે" else "બેકગ્રાઉન્ડ પરવાનગી બાકી છે",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.5.sp,
                                        color = Color.White,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (hasBgLocation) Color(0xFF14532D) else Color(0xFF422006),
                                        border = BorderStroke(1.dp, if (hasBgLocation) Color(0xFF4ADE80) else HeaderRoyalGold)
                                    ) {
                                        Text(
                                            text = if (hasBgLocation) "Active ✓" else "Allow Needed",
                                            fontFamily = HeaderEnglishSansFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (hasBgLocation) Color(0xFF86EFAC) else HeroPillGoldBg,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "સ્ક્રીન બંધ હોય ત્યારે પણ ચોક્કસ GPS પેટ્રોલિંગ માટે 'Allow all the time' પરવાનગી ચાલુ રાખો.",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                                if (!hasBgLocation) {
                                    Button(
                                        onClick = {
                                            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                data = Uri.fromParts("package", context.packageName, null)
                                            }
                                            runCatching { context.startActivity(intent) }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Open system settings", color = HeaderDeepGreen, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            SettingsDropdownRow(
                                label = "Record profile",
                                value = settings.recordProfile.label,
                                options = GpsRecordProfile.entries.map { it.label },
                                optionSubtitles = GpsRecordProfile.entries.associate { it.label to it.guHint }
                            ) { chosen ->
                                GpsRecordProfile.entries.firstOrNull { it.label == chosen }?.let {
                                    onUpdateSettings(settings.copy(recordProfile = it))
                                }
                            }

                            SettingsSwitchRow("Mark stops", "રોકાણ આપમેળે માર્ક કરો", settings.markStops) {
                                onUpdateSettings(settings.copy(markStops = it))
                            }
                            SettingsSwitchRow("Ask before ending", "રેકોર્ડિંગ બંધ કરતા પહેલા પૂછો", settings.askBeforeEnding) {
                                onUpdateSettings(settings.copy(askBeforeEnding = it))
                            }
                            SettingsDropdownRow(
                                label = "Default track name",
                                value = settings.defaultTrackName,
                                options = listOf(
                                    "GPS પેટ્રોલિંગ • તારીખ",
                                    "બીટ નામ • તારીખ",
                                    "Trip YYYY-MM-DD HH:mm",
                                    "રાઉન્ડ + બીટ + તારીખ/સમય"
                                )
                            ) {
                                onUpdateSettings(settings.copy(defaultTrackName = it))
                            }
                        }

                        GpsSettingsTab.LOCATION -> {
                            SettingsDropdownRow(
                                label = "GPS Mode (Auto / Manual)",
                                value = settings.gpsPowerMode.shortLabel,
                                options = GpsPowerAutoMode.entries.map { it.shortLabel },
                                optionSubtitles = GpsPowerAutoMode.entries.associate { it.shortLabel to it.guHint }
                            ) { chosen ->
                                GpsPowerAutoMode.entries.firstOrNull { it.shortLabel == chosen }?.let {
                                    onUpdateSettings(settings.copy(gpsPowerMode = it))
                                }
                            }

                            SettingsDropdownRow(
                                label = "Location source",
                                value = settings.locationSource,
                                options = listOf(
                                    "Auto — Bluetooth receiver when available",
                                    "This device",
                                    "Bluetooth receiver only"
                                )
                            ) {
                                onUpdateSettings(settings.copy(locationSource = it))
                            }
                            SettingsSwitchRow("Use compass", "હેડિંગ માટે ફોનના હોકાયંત્રનો ઉપયોગ કરો", settings.useCompass) {
                                onUpdateSettings(settings.copy(useCompass = it))
                            }
                            SettingsDropdownRow(
                                label = "Altitude baseline",
                                value = settings.altitudeBaseline,
                                options = listOf("WGS84 (default)", "Sea level / EGM96 (MSL)")
                            ) {
                                onUpdateSettings(settings.copy(altitudeBaseline = it))
                            }

                            // Altitude correction (+/- modal)
                            Surface(
                                onClick = { showAltCorrectionModal = true },
                                shape = RoundedCornerShape(14.dp),
                                color = GpsDarkPanel,
                                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.28f)),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Altitude correction (meters)", fontFamily = HeaderEnglishSansFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg)
                                        Text("ઊંચાઈ સુધારો (+ / - મીટર)", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f))
                                    }
                                    val sign = if (settings.altitudeCorrectionM > 0) "+" else ""
                                    Text(
                                        text = "$sign${settings.altitudeCorrectionM.toInt()} m",
                                        style = GpsTabularStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                                    )
                                }
                            }

                            // GPS time correction (seconds)
                            var timeCorrText by remember(settings.gpsTimeCorrectionSec) {
                                mutableStateOf(settings.gpsTimeCorrectionSec.toString())
                            }
                            SettingsCard("GPS time correction (seconds)") {
                                OutlinedTextField(
                                    value = timeCorrText,
                                    onValueChange = {
                                        timeCorrText = it
                                        it.toIntOrNull()?.let { sec ->
                                            onUpdateSettings(settings.copy(gpsTimeCorrectionSec = sec))
                                        }
                                    },
                                    placeholder = { Text("0", color = Color.White.copy(alpha = 0.5f)) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedTextColor = Color.White,
                                        unfocusedTextColor = Color.White,
                                        focusedBorderColor = HeaderRoyalGold,
                                        unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            // Handling GPS issues toggle + guide dialog
                            SettingsCard("Handling GPS issues") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("ઓટો-રીકનેક્ટ & ડ્રિફ્ટ ફિલ્ટર", fontFamily = GujaratiFontFamily, fontSize = 13.sp, color = Color.White)
                                        Text("25m થી વધુ જંપ પોઈન્ટ અવગણો", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.68f))
                                    }
                                    Switch(
                                        checked = settings.handlingGpsIssuesEnabled,
                                        onCheckedChange = { onUpdateSettings(settings.copy(handlingGpsIssuesEnabled = it)) }
                                    )
                                }
                                OutlinedButton(
                                    onClick = { showGpsIssuesGuideDialog = true },
                                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.65f)),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.HelpOutline, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("GPS સમસ્યા માર્ગદર્શિકા", fontFamily = GujaratiFontFamily, color = Color.White)
                                }
                            }

                            Button(
                                onClick = onResetAgps,
                                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                border = BorderStroke(1.dp, HeaderRoyalGold),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.GpsFixed, contentDescription = null, tint = HeroPillGoldBg)
                                Spacer(Modifier.width(8.dp))
                                Text("Reset A-GPS data", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }

                        GpsSettingsTab.DISPLAY -> {
                            // Dedicated Measurement units sub-screen/modal trigger
                            Surface(
                                onClick = { showMeasurementUnitsModal = true },
                                shape = RoundedCornerShape(14.dp),
                                color = GpsDarkPanel,
                                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Measurement units", fontFamily = HeaderEnglishSansFamily, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg)
                                        Text(
                                            text = "${settings.distanceUnit.suffix} • ${settings.altitudeUnit.suffix} • ${settings.slopeUnit.suffix} • ${settings.coordFormat.label}",
                                            style = GpsTabularStyle.copy(fontSize = 11.5.sp, color = Color.White.copy(alpha = 0.8f))
                                        )
                                    }
                                    Icon(Icons.Filled.ChevronRight, contentDescription = "Open", tint = HeroPillGoldBg)
                                }
                            }

                            SettingsDropdownRow(
                                label = "Default x-axis for charts",
                                value = settings.defaultChartAxis.labelEn,
                                options = PatrolChartMode.entries.map { it.labelEn }
                            ) { chosen ->
                                PatrolChartMode.entries.firstOrNull { it.labelEn == chosen }?.let {
                                    onUpdateSettings(settings.copy(defaultChartAxis = it))
                                }
                            }

                            SettingsCard("CONTROLS ON THE MAP") {
                                SettingsSwitchRow("Zoom buttons", "+ / - બટનો", settings.showZoomButtons) {
                                    onUpdateSettings(settings.copy(showZoomButtons = it))
                                }
                                SettingsSwitchRow("My location button", "◎ બટન", settings.showMyLocationButton) {
                                    onUpdateSettings(settings.copy(showMyLocationButton = it))
                                }
                                SettingsSwitchRow("Follow my location", "ચાલુ લોકેશનને ફોલો કરો", settings.followMyLocation) {
                                    onUpdateSettings(settings.copy(followMyLocation = it))
                                }
                                SettingsSwitchRow("Traffic light", "GPS સચોટતા કલર ડોટ", settings.showTrafficLight) {
                                    onUpdateSettings(settings.copy(showTrafficLight = it))
                                }
                                SettingsSwitchRow("Status panel", "બોટમ GNSS સ્ટેટસ બાર", settings.showStatusPanel) {
                                    onUpdateSettings(settings.copy(showStatusPanel = it))
                                }
                                SettingsSwitchRow("Auto-hide controls", "થોડા સમય પછી કંટ્રોલ છુપાવો", settings.autoHideControls) {
                                    onUpdateSettings(settings.copy(autoHideControls = it))
                                }
                                SettingsSwitchRow("Keep Screen On", "પેટ્રોલિંગ દરમિયાન સ્ક્રીન ચાલુ રાખો", settings.keepScreenOn) {
                                    onUpdateSettings(settings.copy(keepScreenOn = it))
                                }
                            }

                            SettingsCard("APPEARANCE") {
                                SettingsDropdownRow(
                                    label = "Night mode",
                                    value = settings.nightMode.label,
                                    options = GpsNightMode.entries.map { it.label }
                                ) { chosen ->
                                    GpsNightMode.entries.firstOrNull { it.label == chosen }?.let {
                                        onUpdateSettings(settings.copy(nightMode = it))
                                    }
                                }
                                SettingsDropdownRow(
                                    label = "App language",
                                    value = settings.appLanguage.label,
                                    options = GpsAppLanguage.entries.map { it.label }
                                ) { chosen ->
                                    GpsAppLanguage.entries.firstOrNull { it.label == chosen }?.let {
                                        onUpdateSettings(settings.copy(appLanguage = it))
                                    }
                                }
                                SettingsSwitchRow(
                                    "Forest Patrol Statistics",
                                    "ચઢાણ, ઉતરાણ અને રોકાણ સમયના આંકડા બતાવો",
                                    settings.showForestPatrolStats
                                ) {
                                    onUpdateSettings(settings.copy(showForestPatrolStats = it))
                                }
                            }
                        }

                        GpsSettingsTab.DATA -> {
                            SettingsCard("Choose a folder") {
                                Text(settings.backupFolderLabel, fontFamily = HeaderEnglishSansFamily, fontSize = 12.5.sp, color = HeroPillGoldBg)
                                OutlinedButton(
                                    onClick = { onShowMessage("ડિફોલ્ટ બેકઅપ ફોલ્ડર: ${settings.backupFolderLabel}") },
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Change folder", color = Color.White)
                                }
                            }
                            SettingsSwitchRow(
                                "Export extended data",
                                "સ્પીડ, સચોટતા અને સેટેલાઈટ માહિતી GPX/KML માં ઉમેરો",
                                settings.exportExtendedData
                            ) {
                                onUpdateSettings(settings.copy(exportExtendedData = it))
                            }
                            SettingsCard("Storage") {
                                Text(
                                    text = "$totalTrips trips • $binnedTrips in the bin • ${String.format(Locale.US, "%.2f MB", storageMb)}",
                                    style = GpsTabularStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                )
                            }
                        }

                        GpsSettingsTab.PRIVACY -> {
                            SettingsSwitchRow("Usage statistics", "એપ વપરાશ આંકડા", settings.usageStatistics) {
                                onUpdateSettings(settings.copy(usageStatistics = it))
                            }
                            SettingsSwitchRow("Crash reports", "ક્રેશ રિપોર્ટિંગ", settings.crashReports) {
                                onUpdateSettings(settings.copy(crashReports = it))
                            }
                            SettingsSwitchRow("Diagnostics", "GNSS ડાયગ્નોસ્ટિક્સ", settings.diagnostics) {
                                onUpdateSettings(settings.copy(diagnostics = it))
                            }
                            SettingsCard("Privacy policy & Terms of Use") {
                                Text(
                                    text = "તમારો GPS લોકેશન ડેટા ગુજરાત વન વિભાગની અધિકૃત ફિલ્ડ કામગીરી માટે જ સુરક્ષિત રાખવામાં આવે છે.",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }

                        GpsSettingsTab.ADVANCED -> {
                            SettingsCard("Database Tools") {
                                Button(
                                    onClick = {
                                        File(context.cacheDir, "exports").deleteRecursively()
                                        onShowMessage("લોકલ કેશ અને ડેટાબેઝ ઓપ્ટિમાઈઝ થયા.")
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) { Text("Optimize database", color = Color.White) }
                                Button(
                                    onClick = onExportBackup,
                                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) { Text("Export database", color = Color.White) }
                                Button(
                                    onClick = onImportBackup,
                                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                                    border = BorderStroke(1.dp, HeaderRoyalGold),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) { Text("Import / Restore database", color = Color.White) }
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF3A1214),
                                border = BorderStroke(1.5.dp, Color(0xFFEF4444)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "DANGER ZONE",
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFFFCA5A5)
                                    )
                                    Text(
                                        text = "માત્ર સુપર એડમિન PIN વેરિફિકેશન પછી જ તમામ લોકલ GPS માર્કર્સ અને સેટિંગ્સ સાફ થશે. ક્લાઉડ ડેટાબેઝ (`khodiyarroundfieldapp`) સુરક્ષિત રહેશે.",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 12.sp,
                                        color = Color.White.copy(alpha = 0.85f)
                                    )
                                    Button(
                                        onClick = { showDangerPinDialog = true },
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("gps_danger_erase_btn")
                                    ) {
                                        Text("Erase application content", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAltCorrectionModal) {
        var valueText by remember { mutableStateOf(settings.altitudeCorrectionM.toInt().toString()) }
        AlertDialog(
            onDismissRequest = { showAltCorrectionModal = false },
            containerColor = GpsDropdownBg,
            titleContentColor = HeroPillGoldBg,
            textContentColor = Color.White,
            title = { Text("Altitude correction (meters)", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("ઊંચાઈ સુધારવા માટે + / - મીટર પસંદ કરો (દા.ત. 0, +5, -3):", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color.White.copy(alpha = 0.85f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                val next = (valueText.toIntOrNull() ?: 0) - 1
                                valueText = next.toString()
                            },
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("-1", color = HeroPillGoldBg, fontWeight = FontWeight.Bold) }
                        OutlinedTextField(
                            value = valueText,
                            onValueChange = { valueText = it },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = HeaderRoyalGold,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = {
                                val next = (valueText.toIntOrNull() ?: 0) + 1
                                valueText = next.toString()
                            },
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) { Text("+1", color = HeroPillGoldBg, fontWeight = FontWeight.Bold) }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val v = valueText.toDoubleOrNull() ?: 0.0
                        onUpdateSettings(settings.copy(altitudeCorrectionM = v))
                        showAltCorrectionModal = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Save", color = HeaderDeepGreen, fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showAltCorrectionModal = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = Color.White)
                }
            }
        )
    }

    if (showGpsIssuesGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGpsIssuesGuideDialog = false },
            containerColor = GpsDropdownBg,
            titleContentColor = HeroPillGoldBg,
            textContentColor = Color.White,
            title = { Text("GPS સમસ્યા માર્ગદર્શિકા", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "1. ફોનમાં 'High Accuracy / Improve Location Accuracy' ચાલુ રાખો.\n" +
                        "2. ગાઢ જંગલમાં 20–30 સેકન્ડ ખુલ્લા આકાશ નીચે ઉભા રહીને સેટેલાઈટ લોક થવા દો.\n" +
                        "3. બેટરી ઓપ્ટિમાઈઝેશનમાં આ એપને 'Unrestricted' રાખો.\n" +
                        "4. જો GPS અટકી જાય તો 'Reset A-GPS data' બટન દબાવો.",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = { showGpsIssuesGuideDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("OK", color = HeaderDeepGreen, fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showMeasurementUnitsModal) {
        AlertDialog(
            onDismissRequest = { showMeasurementUnitsModal = false },
            containerColor = GpsDropdownBg,
            titleContentColor = HeroPillGoldBg,
            textContentColor = Color.White,
            title = { Text("Measurement units", fontFamily = HeaderEnglishSansFamily, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SettingsDropdownRow(
                        label = "Distances",
                        value = settings.distanceUnit.label,
                        options = GpsDistanceUnit.entries.map { it.label }
                    ) { chosen ->
                        GpsDistanceUnit.entries.firstOrNull { it.label == chosen }?.let {
                            onUpdateSettings(settings.copy(distanceUnit = it))
                        }
                    }
                    SettingsDropdownRow(
                        label = "Altitudes",
                        value = settings.altitudeUnit.label,
                        options = GpsAltitudeUnit.entries.map { it.label }
                    ) { chosen ->
                        GpsAltitudeUnit.entries.firstOrNull { it.label == chosen }?.let {
                            val legacy = when {
                                settings.distanceUnit == GpsDistanceUnit.MI && it == GpsAltitudeUnit.FT -> GpsMeasurementUnit.MI_FT
                                it == GpsAltitudeUnit.FT -> GpsMeasurementUnit.KM_FT
                                else -> GpsMeasurementUnit.KM_M
                            }
                            onUpdateSettings(settings.copy(altitudeUnit = it, measurementUnit = legacy))
                        }
                    }
                    SettingsDropdownRow(
                        label = "Slopes",
                        value = settings.slopeUnit.label,
                        options = GpsSlopeUnit.entries.map { it.label }
                    ) { chosen ->
                        GpsSlopeUnit.entries.firstOrNull { it.label == chosen }?.let {
                            onUpdateSettings(settings.copy(slopeUnit = it))
                        }
                    }
                    SettingsDropdownRow(
                        label = "Coordinates",
                        value = settings.coordFormat.label,
                        options = GpsCoordFormat.entries.map { it.label }
                    ) { chosen ->
                        GpsCoordFormat.entries.firstOrNull { it.label == chosen }?.let {
                            onUpdateSettings(settings.copy(coordFormat = it))
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showMeasurementUnitsModal = false },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderRoyalGold),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Done", color = HeaderDeepGreen, fontWeight = FontWeight.Bold) }
            }
        )
    }

    if (showDangerPinDialog) {
        var pin by remember { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showDangerPinDialog = false },
            containerColor = GpsDropdownBg,
            titleContentColor = Color(0xFFFCA5A5),
            textContentColor = Color.White,
            title = { Text("સુપર એડમિન PIN ચકાસણી", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it; pinErr = null },
                    label = { Text("Super Admin PIN", color = HeroPillGoldBg) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    isError = pinErr != null,
                    supportingText = pinErr?.let { { Text(it, fontFamily = GujaratiFontFamily, color = Color(0xFFFCA5A5)) } },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = HeaderRoyalGold,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            val ok = roleRepo.verifyPin(AccessLevel.SUPER_ADMIN, pin)
                            if (ok) {
                                showDangerPinDialog = false
                                onEraseAllContentVerified()
                            } else {
                                pinErr = "ખોટો સુપર એડમિન PIN છે."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) { Text("Verify & Erase") }
            },
            dismissButton = {
                TextButton(onClick = { showDangerPinDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Cancel", color = Color.White)
                }
            }
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = GpsDarkPanel,
        border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.28f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontFamily = HeaderEnglishSansFamily, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = HeroPillGoldBg)
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(title: String, subtitleGu: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = GpsDarkPanel,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable { onChange(!checked) }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontFamily = HeaderEnglishSansFamily, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(subtitleGu, fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color.White.copy(alpha = 0.68f))
            }
            Switch(checked = checked, onCheckedChange = onChange)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsDropdownRow(
    label: String,
    value: String,
    options: List<String>,
    optionSubtitles: Map<String, String> = emptyMap(),
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label, color = HeroPillGoldBg) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedBorderColor = HeaderRoyalGold,
                unfocusedBorderColor = Color.White.copy(alpha = 0.3f)
            ),
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = GpsDropdownBg,
            shape = GpsDropdownShape,
            border = GpsDropdownBorder
        ) {
            options.forEach { opt ->
                val sub = optionSubtitles[opt]
                val isSelected = opt == value
                DropdownMenuItem(
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = opt,
                                fontFamily = GujaratiFontFamily,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) HeroPillGoldBg else Color.White
                            )
                            if (!sub.isNullOrBlank()) {
                                Text(
                                    text = sub,
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 10.5.sp,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                        }
                    },
                    onClick = {
                        onSelect(opt)
                        expanded = false
                    }
                )
            }
        }
    }
}
