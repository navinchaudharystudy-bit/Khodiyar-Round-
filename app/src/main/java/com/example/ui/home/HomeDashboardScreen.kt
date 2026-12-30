package com.example.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.*
import com.example.data.model.BiodiversityCategory
import com.example.data.model.ForestCatalogs
import com.example.data.model.SyncState
import com.example.data.model.UserRole
import com.example.data.preferences.OfficerSession
import com.example.ui.components.*
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.ReportAndExportEngine
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeDashboardScreen(
    session: OfficerSession,
    syncState: SyncState,
    pendingSyncCount: Int,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    diaries: List<DailyDiaryEntity>,
    patrols: List<PatrolSessionEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    nakaRecords: List<NakaRecordEntity>,
    sosAlerts: List<SosAlertEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    onSyncTap: () -> Unit,
    onQuickAttendance: () -> Unit,
    onQuickDiary: () -> Unit,
    onQuickDigitalDiary: () -> Unit = {},
    onQuickLionLocation: () -> Unit,
    onQuickPbrRegister: () -> Unit = onQuickLionLocation,
    onQuickPatrol: () -> Unit,
    onQuickWaterPoint: () -> Unit,
    onQuickNaka: () -> Unit,
    onQuickPor: () -> Unit = {},
    onQuickEarthView: () -> Unit = {},
    onQuickTaskManager: () -> Unit = {},
    onQuickDigitalMap: () -> Unit,
    onQuickStaffGps: () -> Unit = {},
    onQuickHierarchy: () -> Unit = {},
    onQuickStaffTree: () -> Unit = {},
    onQuickDocuments: () -> Unit = {},
    onQuickNotifications: () -> Unit = {},
    unreadNotificationsCount: Int = 0,
    onQuickGpsCamera: () -> Unit = {},
    onQuickRegisters: () -> Unit = {},
    onQuickSarthiAi: () -> Unit = {},
    onQuickSos: () -> Unit,
    onShowMessage: (String) -> Unit,
    lionProfiles: List<LionProfileEntity> = emptyList(),
    lionSightings: List<LionSightingEntity> = emptyList(),
    headerContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    var showCompassModal by remember { mutableStateOf(false) }
    var liveDateTime by remember { mutableStateOf(SimpleDateFormat("dd/MM/yyyy | HH:mm:ss", Locale.US).format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            liveDateTime = SimpleDateFormat("dd/MM/yyyy | HH:mm:ss", Locale.US).format(Date())
            delay(1000L)
        }
    }

    if (showCompassModal) {
        val compassState = rememberOfflineCompassState()
        FullScreenOfflineCompassDialog(
            compass = compassState,
            onDismiss = { showCompassModal = false }
        )
    }

    val todayIso = remember { DateTimeHelper.todayIso() }
    val todayAttendance = remember(attendance, todayIso) { attendance.filter { it.date == todayIso } }
    val presentCount = remember(todayAttendance) {
        todayAttendance.count { it.status == "P" || it.status == "OD" || it.status == "HD" }
    }
    val absentCount = remember(todayAttendance) { todayAttendance.count { it.status == "A" } }

    val todayDiariesCount = remember(diaries, todayIso) { diaries.count { it.date == todayIso } }
    val pendingReportsCount = remember(diaries) { diaries.count { it.workflowStatus == "DRAFT" || it.workflowStatus == "SUBMITTED" } }
    val todayWildlife = remember(wildlife, todayIso) { wildlife.filter { it.date == todayIso } }
    val lionSightingsCount = remember(wildlife) { wildlife.filter { it.species.contains("સિંહ") }.sumOf { it.totalCount } }

    val lowWater = remember(waterPoints) { waterPoints.count { it.waterLevel == "LOW" } }
    val emptyWater = remember(waterPoints) { waterPoints.count { it.waterLevel == "EMPTY" } }
    val activeSosCount = remember(sosAlerts) { sosAlerts.count { it.status != "RESOLVED" } }

    val roleSubtitle = remember(session.role, session.assignedBeat) {
        when (session.role) {
            UserRole.OFFICER -> "અધિકારી શ્રી"
            UserRole.FORESTER -> "વનપાલ • ખોડિયાર રાઉન્ડ"
            UserRole.BEAT_1_GUARD -> "દુબડી બીટ"
            UserRole.BEAT_2_GUARD -> "સામુદ્રી બીટ"
            UserRole.BEAT_3_GUARD -> "વિછૂડા બીટ"
            else -> ForestCatalogs.normalizeBeatName(session.assignedBeat).ifBlank { session.role.badgeTitle }
        }
    }

    val revenueAlertsToday = remember(todayWildlife, beatBoundaries) {
        todayWildlife.count { w ->
            BiodiversityCategory.isFaunaCode(w.entryCategory) &&
                GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(w.latitude, w.longitude, beatBoundaries).isRevenueAlert
        }
    }
    val lionRevenueAlertsToday = remember(lionSightings, todayIso) {
        lionSightings.count { it.date == todayIso && it.isRevenueAlert }
    }
    val lionVetAlertsCount = remember(lionProfiles) {
        lionProfiles.count { LionCatalogs.isVetAlertHealth(it.healthStatus) }
    }
    val totalRevenueAlertsToday = revenueAlertsToday + lionRevenueAlertsToday

    fun triggerOneClickWhatsAppReport() {
        val summary = ReportAndExportEngine.generateOfficialGujaratiReport(
            date = todayIso,
            officerName = session.displayName.ifBlank { "વન અધિકારી" },
            roleLabel = session.role.badgeTitle,
            diaries = diaries,
            attendance = attendance,
            wildlife = wildlife,
            waterPoints = waterPoints,
            nakaRecords = nakaRecords,
            sosAlerts = sosAlerts,
            beatLabel = session.assignedBeat
        )
        ReportAndExportEngine.copyToClipboard(context, "Khodiyar Daily Report", summary)
        onShowMessage("આજનો ગુજરાતી રિપોર્ટ કોપી થયો છે — WhatsApp ખુલી રહ્યું છે.")
        ReportAndExportEngine.openWhatsAppShare(context, summary)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(top = 10.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (headerContent != null) {
            item(key = "non_sticky_home_header") {
                headerContent()
            }
        }

        // Official Gujarat Forest Department & Girnar Sanctuary Hero Banner (User-Uploaded Photo)
        item {
            val previewHeroPainter = if (LocalInspectionMode.current) {
                painterResource(id = R.drawable.img_girnar_user_hero)
            } else {
                null
            }
            val previewEmblemPainter = if (LocalInspectionMode.current) {
                painterResource(id = R.drawable.ic_khodiyar_app_logo)
            } else {
                null
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .testTag("official_hero_banner"),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.40f)),
                colors = CardDefaults.cardColors(containerColor = HeaderDeepGreen),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Upper Photographic Hero Section framed so both left-side lion and top Girnar peak stay visible
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.88f)
                            .heightIn(min = 172.dp, max = 202.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.img_girnar_user_hero,
                            contentDescription = "ગિરનાર પર્વતનું શિખર, લીલુંછમ જંગલ અને ડાબી બાજુ પથ્થર પર બેઠેલો સિંહ",
                            placeholder = previewHeroPainter,
                            error = previewHeroPainter,
                            modifier = Modifier.matchParentSize(),
                            contentScale = ContentScale.Crop,
                            alignment = BiasAlignment(0f, 0.30f) // Equivalent to object-[center_65%]
                        )
                        // Natural forest gradient overlay: 25% top -> 45% mid -> 80% bottom
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to HeaderDeepGreen.copy(alpha = 0.25f),
                                        0.50f to HeaderDeepGreen.copy(alpha = 0.45f),
                                        1.0f to HeaderDeepGreen.copy(alpha = 0.80f)
                                    )
                                )
                        )

                        // Top-left Forest Department logo & Top-right App K logo (identical frame symmetry)
                        val previewForestPainter = if (LocalInspectionMode.current) {
                            painterResource(id = R.drawable.img_gfd_official_logo)
                        } else {
                            null
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.80f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("hero_forest_dept_logo")
                            ) {
                                AsyncImage(
                                    model = R.drawable.img_gfd_official_logo,
                                    contentDescription = "ગુજરાત વન વિભાગનો સત્તાવાર લોગો",
                                    placeholder = previewForestPainter,
                                    error = previewForestPainter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.80f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("hero_app_k_logo")
                            ) {
                                AsyncImage(
                                    model = R.drawable.ic_khodiyar_app_logo,
                                    contentDescription = "Khodiyar Round એપ લોગો",
                                    placeholder = previewEmblemPainter,
                                    error = previewEmblemPainter,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }

                        // Centered 3-line official English hierarchy over hero image
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.Center)
                                .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 10.dp)
                                .testTag("hero_centered_hierarchy"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "JUNAGADH FOREST DIVISION",
                                style = TextStyle(
                                    fontFamily = androidx.compose.ui.text.font.FontFamily.Serif,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 18.sp,
                                    lineHeight = 23.sp,
                                    letterSpacing = 0.6.sp,
                                    color = Color(0xFFEBD286),
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.90f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 6f
                                    )
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "DUNGAR SOUTH RANGE",
                                style = TextStyle(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.5.sp,
                                    lineHeight = 16.sp,
                                    letterSpacing = 1.4.sp,
                                    color = Color.White,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.85f),
                                        offset = Offset(0f, 1.5f),
                                        blurRadius = 4f
                                    )
                                ),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                softWrap = false
                            )
                            Surface(
                                color = Color(0xFFF2DB83),
                                shape = RoundedCornerShape(50),
                                shadowElevation = 4.dp,
                                modifier = Modifier.padding(top = 3.dp)
                            ) {
                                Text(
                                    text = "Khodiyar Round",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    lineHeight = 16.sp,
                                    color = Color(0xFF0F3823),
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Bottom Staff & Live Clock Bar (#0B3624/95 with top royal gold border)
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = HeaderRoyalGold.copy(alpha = 0.40f)
                    )
                    Surface(
                        color = HeaderDeepGreen.copy(alpha = 0.95f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Left half: Avatar + Officer Name + Gujarati Beat
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.10f))
                                        .border(
                                            width = 1.dp,
                                            color = HeaderRoyalGold.copy(alpha = 0.60f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = "અધિકારી પ્રોફાઇલ",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = "N.K. Chaudhari",
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.5.sp,
                                        lineHeight = 16.sp,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Eco,
                                            contentDescription = null,
                                            tint = Color(0xFF4ADE80),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = "દુબડી બીટ",
                                            fontFamily = GujaratiFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 11.5.sp,
                                            lineHeight = 14.sp,
                                            color = Color(0xFFD1FAE5),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.testTag("hero_dynamic_role_text")
                                        )
                                    }
                                }
                            }

                            // Dead-center thin golden vertical divider
                            Box(
                                modifier = Modifier
                                    .padding(horizontal = 6.dp)
                                    .width(1.dp)
                                    .height(32.dp)
                                    .background(HeaderRoyalGold.copy(alpha = 0.50f))
                            )

                            // Right half: Live Date & Time pill WITH seconds (DD/MM/YYYY | HH:mm:ss)
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.20f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, Color(0xFFEBD286).copy(alpha = 0.50f)),
                                    modifier = Modifier.testTag("banner_datetime_box")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarToday,
                                            contentDescription = null,
                                            tint = Color(0xFFEBD286),
                                            modifier = Modifier.size(11.dp)
                                        )
                                        Text(
                                            text = liveDateTime,
                                            style = TextStyle(
                                                fontFamily = HeaderEnglishSansFamily,
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 9.5.sp,
                                                lineHeight = 12.sp,
                                                letterSpacing = (-0.2).sp,
                                                fontFeatureSettings = "tnum",
                                                color = Color.White
                                            ),
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Active Revenue Geo-Fence Alert / Lion Vet Alert / SOS / Empty Water Alert Banner
        if (totalRevenueAlertsToday > 0 || activeSosCount > 0 || lionVetAlertsCount > 0 || emptyWater > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .clickable {
                            when {
                                activeSosCount > 0 -> onQuickSos()
                                totalRevenueAlertsToday > 0 -> onQuickLionLocation()
                                lionVetAlertsCount > 0 -> onQuickLionLocation()
                                else -> onQuickWaterPoint()
                            }
                        }
                        .testTag("dashboard_priority_alert_banner"),
                    colors = CardDefaults.cardColors(containerColor = SosEmergencyContainer)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Filled.Warning,
                            contentDescription = "ચેતવણી",
                            tint = SosEmergencyRed
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    activeSosCount > 0 -> "સક્રિય SOS ઇમરજન્સી એલર્ટ: $activeSosCount"
                                    totalRevenueAlertsToday > 0 -> "🚨 ૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ: આજના $totalRevenueAlertsToday સિંહ/વન્યજીવ અવલોકન સરહદ ઝોનમાં"
                                    lionVetAlertsCount > 0 -> "🩺 AI આરોગ્ય ચેતવણી: $lionVetAlertsCount સિંહને વેટરનરી તપાસ જરૂરી"
                                    else -> "ખાલી પાણીના કુંડની ચેતવણી: $emptyWater કુંડ ખાલી છે"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = SosEmergencyRed,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (lionVetAlertsCount > 0 && totalRevenueAlertsToday > 0) {
                                    "સાથે $lionVetAlertsCount સિંહ માટે AI આરોગ્ય ચેતવણી સક્રિય છે • વિગત જોવા ટૅપ કરો"
                                } else {
                                    "તાત્કાલિક વિગત જોવા અને કાર્યવાહી કરવા ટૅપ કરો"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF690005)
                            )
                        }
                        Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = SosEmergencyRed)
                    }
                }
            }
        }

        // Two Dedicated Separate Modules: Module A (PBR) & Module B (Lion Sighting & ID)
        item {
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            SectionTitleRow(title = "જૈવવિવિધતા અને સિંહ મોનિટરિંગ", icon = Icons.Filled.Eco)
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Card(
                    onClick = onQuickPbrRegister,
                    modifier = Modifier
                        .weight(1f)
                        .height(114.dp)
                        .testTag("home_card_pbr_module"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = OfficialDeepForestGreen),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(OfficialWarmCream.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Filled.Park, contentDescription = "જૈવવિવિધતા PBR", tint = OfficialWarmIvory, modifier = Modifier.size(20.dp))
                            }
                            Text(
                                text = "${wildlife.size}",
                                style = MaterialTheme.typography.titleMedium,
                                color = OfficialNaturalGold,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column {
                            Text(
                                text = "જૈવવિવિધતા (PBR) રજીસ્ટર",
                                fontFamily = NotoSansGujaratiFontFamily,
                                style = MaterialTheme.typography.labelLarge,
                                color = OfficialWarmCream,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "ડિજિટલ ફ્લોરા-ફૌના • AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = OfficialWarmCream.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Card(
                    onClick = onQuickLionLocation,
                    modifier = Modifier
                        .weight(1f)
                        .height(114.dp)
                        .testTag("home_card_lion_module"),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    border = BorderStroke(1.dp, LionCardSaffronBorder.copy(alpha = 0.45f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(LionCardSaffronStart, LionCardSaffronEnd)
                                )
                            )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.22f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Filled.Pets,
                                        contentDescription = "સિંહ અવલોકન અને ID",
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Text(
                                    text = "${lionProfiles.size}",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontFamily = HeaderEnglishSansFamily,
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Column {
                                Text(
                                    text = "સિંહ અવલોકન અને ID",
                                    fontFamily = GujaratiFontFamily,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "બાયોમેટ્રિક • દર્શન: ${lionSightings.size}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFeatureSettings = "tnum"
                                    ),
                                    color = Color.White.copy(alpha = 0.92f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        // Quick Actions Section (Uniform 5x3 grid, bg-white rounded-2xl border-slate-200)
        item {
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            SectionTitleRow(title = "ઝડપી કામગીરી (Quick Actions)", icon = Icons.Filled.Bolt)
            Spacer(Modifier.height(6.dp))
            val actions = listOf(
                // Row 1
                QuickActionItem("હાજરી નોંધો", Icons.Filled.HowToReg, "quick_attendance", onClick = onQuickAttendance),
                QuickActionItem("દૈનિક ડાયરી", Icons.Filled.MenuBook, "quick_diary", onClick = onQuickDiary),
                QuickActionItem("ડિજિટલ ફૂટપ્રિન્ટ", Icons.Filled.Fingerprint, "quick_digital_diary", onClick = onQuickDigitalDiary),
                // Row 2 (Separate tabs: Water Point, Naka, POR)
                QuickActionItem("વોટર પોઈન્ટ", Icons.Filled.WaterDrop, "quick_water_point", onClick = onQuickWaterPoint),
                QuickActionItem("નાકા નોંધ", Icons.Filled.DirectionsCar, "quick_naka", onClick = onQuickNaka),
                QuickActionItem("POR / ઘટના", Icons.Filled.Gavel, "quick_incident_por", onClick = onQuickPor),
                // Row 3 (Unified GPS પેટ્રોલિંગ, Task Manager, WhatsApp Report)
                QuickActionItem("GPS પેટ્રોલિંગ", Icons.Filled.Public, "quick_smart_gps_3d_patrol", onClick = onQuickPatrol),
                QuickActionItem("ટાસ્ક મેનેજર", Icons.Filled.TaskAlt, "quick_task_manager", onClick = onQuickTaskManager),
                QuickActionItem("WhatsApp રિપોર્ટ", Icons.Filled.Share, "one_click_whatsapp_report_btn") { triggerOneClickWhatsAppReport() },
                // Row 4
                QuickActionItem("કર્મચારી વૃક્ષ", Icons.Filled.Groups, "home_card_staff_tree", onClick = onQuickStaffTree),
                QuickActionItem("દસ્તાવેજ વ્યવસ્થાપન", Icons.Filled.Folder, "quick_documents_vault", onClick = onQuickDocuments),
                QuickActionItem(
                    title = "સૂચના",
                    icon = Icons.Filled.Notifications,
                    tag = "quick_notifications",
                    badgeCount = unreadNotificationsCount,
                    onClick = onQuickNotifications
                ),
                // Row 5 (Symmetrical 5x3 grid)
                QuickActionItem("વિભાગ પદાનુક્રમ", Icons.Filled.AccountTree, "quick_department_hierarchy", onClick = onQuickHierarchy),
                QuickActionItem("હોકાયંત્ર", Icons.Filled.Explore, "quick_offline_compass", onClick = { showCompassModal = true }),
                QuickActionItem("GPS કેમેરા", Icons.Filled.PhotoCamera, "quick_gps_camera", onClick = onQuickGpsCamera)
            )

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                actions.chunked(3).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { item ->
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(104.dp)
                                    .clickable(onClick = item.onClick)
                                    .testTag(item.tag),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = Color.White
                                ),
                                border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 6.dp, vertical = 10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(HeaderDeepGreen.copy(alpha = 0.08f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = item.icon,
                                                contentDescription = item.title,
                                                tint = HeaderDeepGreen,
                                                modifier = Modifier.size(21.dp)
                                            )
                                        }
                                        Spacer(Modifier.height(7.dp))
                                        Text(
                                            text = item.title,
                                            fontFamily = GujaratiFontFamily,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = OfficialCharcoalGreen,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (item.badgeCount > 0) {
                                        Surface(
                                            color = HeaderSosRed,
                                            shape = CircleShape,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                        ) {
                                            Text(
                                                text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString(),
                                                style = TextStyle(
                                                    fontFamily = HeaderEnglishSansFamily,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 9.5.sp,
                                                    fontFeatureSettings = "tnum",
                                                    color = Color.White
                                                ),
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // Isolated Sarthi AI Quick Action Card (official Forest Green & Soft Gold accent)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 68.dp)
                        .clickable(onClick = onQuickSarthiAi)
                        .testTag("quick_sarthi_ai"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.2.dp, HeaderRoyalGold.copy(alpha = 0.55f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(HeaderRoyalGold.copy(alpha = 0.16f))
                                .border(1.dp, HeaderDeepGreen.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            com.example.ui.sarthi.SarthiAiLogo(
                                size = 28.dp,
                                strokeColor = HeaderDeepGreen,
                                accentColor = HeaderRoyalGold,
                                contentDescriptionText = "Sarthi AI"
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Sarthi AI",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = HeaderDeepGreen
                                )
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = HeaderDeepGreen.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = "AI સહાયક",
                                        fontFamily = GujaratiFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 10.sp,
                                        color = HeaderDeepGreen,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            Text(
                                text = "ગુજરાતી, હિન્દી અને અંગ્રેજીમાં સીધી AI ચેટ, વોઈસ અને દસ્તાવેજ સહાય",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = OfficialCharcoalGreen.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Sarthi AI ખોલો",
                            tint = HeaderDeepGreen
                        )
                    }
                }
            }
            }
        }

        // Live Database Metrics Grid (6 equal-height cards in 2 columns)
        item {
            Column(modifier = Modifier.padding(horizontal = 12.dp)) {
            SectionTitleRow(title = "આજની લાઇવ સ્થિતિ", icon = Icons.Filled.Analytics)
            Spacer(Modifier.height(6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatMetricCard(
                        title = "હાજર સ્ટાફ (આજ)",
                        value = presentCount.toString(),
                        icon = Icons.Filled.CheckCircle,
                        accentColor = StatusPresentGreen,
                        modifier = Modifier.weight(1f).height(112.dp),
                        onClick = onQuickAttendance
                    )
                    StatMetricCard(
                        title = "ગેરહાજર સ્ટાફ (આજ)",
                        value = absentCount.toString(),
                        icon = Icons.Filled.Cancel,
                        accentColor = SosEmergencyRed,
                        modifier = Modifier.weight(1f).height(112.dp),
                        onClick = onQuickAttendance
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatMetricCard(
                        title = "આજના પેટ્રોલિંગ રિપોર્ટ",
                        value = "${todayDiariesCount + patrols.count { it.date == todayIso }}",
                        icon = Icons.Filled.Assignment,
                        accentColor = ForestLeafGreen,
                        subtitle = "બાકી રિપોર્ટ: $pendingReportsCount",
                        modifier = Modifier.weight(1f).height(112.dp),
                        onClick = onQuickDiary
                    )
                    StatMetricCard(
                        title = "આજના વન્યજીવ અવલોકન",
                        value = todayWildlife.size.toString(),
                        icon = Icons.Filled.Visibility,
                        accentColor = GirnarLionAmber,
                        subtitle = "કુલ સિંહ ID: ${lionProfiles.size} • દર્શન: $lionSightingsCount",
                        modifier = Modifier.weight(1f).height(112.dp),
                        onClick = onQuickPbrRegister
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatMetricCard(
                        title = "વોટર પોઈન્ટ સ્થિતિ",
                        value = "${waterPoints.size}",
                        icon = Icons.Filled.WaterDrop,
                        accentColor = StatusWaterBlue,
                        subtitle = "ઓછું/ખાલી: ${lowWater + emptyWater}",
                        modifier = Modifier.weight(1f).height(112.dp),
                        onClick = onQuickWaterPoint
                    )
                    StatMetricCard(
                        title = "ઇમરજન્સી SOS એલર્ટ",
                        value = activeSosCount.toString(),
                        icon = Icons.Filled.Emergency,
                        accentColor = SosEmergencyRed,
                        subtitle = "કુલ નોંધ: ${sosAlerts.size}",
                        modifier = Modifier.weight(1f).height(112.dp),
                        onClick = onQuickSos
                    )
                }
            }
            }
        }

        item {
            Spacer(
                Modifier.height(
                    80.dp + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                )
            )
        }
    }
}

private data class QuickActionItem(
    val title: String,
    val icon: ImageVector,
    val tag: String,
    val badgeCount: Int = 0,
    val onClick: () -> Unit
)

/**
 * Decorative golden curving wave swirl flourish (~ ⌇) drawn cleanly for the Hero Banner range title.
 */
@Composable
private fun GoldWaveSwirlFlourish(
    isLeft: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cy = h / 2f

        fun buildWavePath(offsetY: Float = 0f): Path = Path().apply {
            if (isLeft) {
                moveTo(w * 0.05f, cy + offsetY)
                cubicTo(
                    w * 0.22f, cy - h * 0.42f + offsetY,
                    w * 0.38f, cy + h * 0.42f + offsetY,
                    w * 0.58f, cy + offsetY
                )
                cubicTo(
                    w * 0.72f, cy - h * 0.28f + offsetY,
                    w * 0.84f, cy + h * 0.22f + offsetY,
                    w * 0.94f, cy + offsetY
                )
            } else {
                moveTo(w * 0.95f, cy + offsetY)
                cubicTo(
                    w * 0.78f, cy - h * 0.42f + offsetY,
                    w * 0.62f, cy + h * 0.42f + offsetY,
                    w * 0.42f, cy + offsetY
                )
                cubicTo(
                    w * 0.28f, cy - h * 0.28f + offsetY,
                    w * 0.16f, cy + h * 0.22f + offsetY,
                    w * 0.06f, cy + offsetY
                )
            }
        }

        val dotX = if (isLeft) w * 0.96f else w * 0.04f

        // Subtle dark drop shadow behind wave for crisp readability over foliage
        drawPath(
            path = buildWavePath(offsetY = 1.4f),
            color = Color.Black.copy(alpha = 0.65f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
        )
        drawCircle(
            color = Color.Black.copy(alpha = 0.65f),
            radius = 2.1.dp.toPx(),
            center = Offset(dotX, cy + 1.4f)
        )

        // Bright royal gold curving flourish
        drawPath(
            path = buildWavePath(),
            color = HeroPillGoldBg,
            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
        )
        drawCircle(
            color = HeaderRoyalGold,
            radius = 2.dp.toPx(),
            center = Offset(dotX, cy)
        )
    }
}
