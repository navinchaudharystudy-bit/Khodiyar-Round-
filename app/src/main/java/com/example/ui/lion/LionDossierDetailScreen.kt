package com.example.ui.lion

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.LionCatalogs
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.LionDossierPdfExporter
import com.example.util.ReportAndExportEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@Composable
fun LionDossierDetailScreen(
    profile: LionProfileEntity,
    allProfiles: List<LionProfileEntity>,
    sightings: List<LionSightingEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    officerName: String,
    canEditOrDelete: Boolean,
    onOpenLinkedLion: (String) -> Unit,
    onEditProfile: () -> Unit,
    onDeleteProfile: () -> Unit,
    onOpenAiVerify: () -> Unit,
    onShowMessage: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val lionSightings = remember(sightings, profile.id) {
        sightings.filter { it.lionId.equals(profile.id, ignoreCase = true) }
            .sortedByDescending { it.createdAtMillis }
    }
    val latestSighting = lionSightings.firstOrNull()
    val isVetAlert = LionCatalogs.isVetAlertHealth(profile.healthStatus)
    val hasRevAlert = lionSightings.any { it.isRevenueAlert }

    var showDeleteConfirm by remember { mutableStateOf(false) }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { os ->
                            LionDossierPdfExporter.writeOfficialLionDossierPdf(
                                context = context,
                                outputStream = os,
                                profile = profile,
                                sightings = lionSightings,
                                officerName = officerName
                            )
                        } ?: error("PDF ફાઇલ બનાવી શકાઈ નહીં.")
                    }
                }
                res.fold(
                    onSuccess = { onShowMessage("${profile.id} નો સત્તાવાર PDF ડોઝિયર સેવ થયો.") },
                    onFailure = { onShowMessage("PDF ભૂલ: ${it.localizedMessage ?: ""}") }
                )
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Header Bar
        Surface(color = ForestDeepGreen) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા જાઓ", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${profile.id} • ${profile.localName.ifBlank { "અનામી" }}",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "${profile.sex} • ${profile.coreTerritory} • ${lionSightings.size} અવલોકન",
                        style = MaterialTheme.typography.labelSmall,
                        color = GirnarLionGoldSoft
                    )
                }
                if (canEditOrDelete) {
                    IconButton(onClick = onEditProfile) {
                        Icon(Icons.Filled.Edit, contentDescription = "સુધારો", tint = Color.White)
                    }
                    IconButton(onClick = { showDeleteConfirm = true }) {
                        Icon(Icons.Filled.Delete, contentDescription = "કાઢી નાખો", tint = SosEmergencyContainer)
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Digital ID Hero Card
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = if (isVetAlert) SosEmergencyContainer else ForestDeepGreen)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val primaryPhoto = profile.primaryPhotoPath()
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (primaryPhoto.isNotBlank() && File(primaryPhoto).exists()) {
                            AsyncImage(
                                model = File(primaryPhoto),
                                contentDescription = profile.localName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(Icons.Filled.Pets, contentDescription = null, tint = GirnarLionGoldSoft, modifier = Modifier.size(40.dp))
                        }
                    }

                    val textPrimary = if (isVetAlert) SosEmergencyRed else Color.White
                    val textSecondary = if (isVetAlert) Color(0xFF690005) else ForestMintSoft
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(profile.id, style = MaterialTheme.typography.titleMedium, color = textPrimary, fontWeight = FontWeight.Bold)
                        Text(profile.localName.ifBlank { "અનામી સિંહ" }, style = MaterialTheme.typography.bodyMedium, color = textPrimary, fontWeight = FontWeight.SemiBold)
                        Text("પ્રાઈડ: ${profile.prideId.ifBlank { "-" }} • ઉંમર: ${profile.estimatedAge.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall, color = textSecondary)
                        Text("તંદુરસ્તી: ${profile.healthStatus}", style = MaterialTheme.typography.labelMedium, color = if (isVetAlert) SosEmergencyRed else GirnarLionGoldSoft, fontWeight = FontWeight.Bold)
                        if (profile.radioCollarId.isNotBlank()) {
                            val bat = if (profile.collarBatteryPercent >= 0) " (${profile.collarBatteryPercent}%)" else ""
                            Text("કોલર: ${profile.radioCollarId}$bat", style = MaterialTheme.typography.labelSmall, color = textSecondary)
                        }
                    }
                }
            }

            if (hasRevAlert) {
                Surface(color = SosEmergencyContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = SosEmergencyRed)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "🚨 ૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ — આ સિંહનું અવલોકન સરહદ બફર / રેવન્યુ વિસ્તારમાં નોંધાયેલું છે.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SosEmergencyRed,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Action Buttons: PDF Dossier, WhatsApp Share, AI Verify
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { pdfLauncher.launch("Lion_Dossier_${profile.id}.pdf") },
                    colors = ButtonDefaults.buttonColors(containerColor = ForestDeepGreen),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("lion_pdf_dossier_btn")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("PDF ડોઝિયર", maxLines = 1)
                }
                FilledTonalButton(
                    onClick = {
                        val msg = LionDossierPdfExporter.buildWhatsAppLionShareText(profile, latestSighting)
                        ReportAndExportEngine.copyToClipboard(context, "Lion ${profile.id}", msg)
                        ReportAndExportEngine.openWhatsAppShare(context, msg)
                        onShowMessage("WhatsApp શેર ટેક્સ્ટ કોપી થયો.")
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("lion_whatsapp_share_btn")
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("WhatsApp", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onOpenAiVerify,
                    modifier = Modifier.height(48.dp)
                ) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = "AI ઓળખ")
                }
            }

            // 6 Reference Photo Gallery Strip
            val photos = profile.allPhotoPaths().filter { it.second.isNotBlank() && File(it.second).exists() }
            if (photos.isNotEmpty()) {
                Text("૬ રેફરન્સ ફોટા (${photos.size}/6)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    photos.forEach { (slotLabel, path) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = File(path),
                                contentDescription = slotLabel,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(116.dp).clip(RoundedCornerShape(12.dp))
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(slotLabel, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Biometric Matrix Card
            Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("વૈજ્ઞાનિક બાયોમેટ્રિક મેટ્રિક્સ", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen)
                    Text("• ડાબો કાન: ${LionCatalogs.formatEarNotchesGujarati(profile.leftEarNotchMap)}", style = MaterialTheme.typography.bodySmall)
                    Text("• જમણો કાન: ${LionCatalogs.formatEarNotchesGujarati(profile.rightEarNotchMap)}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        "• મૂછના ટપકાં (Row A / B): ડાબી ${profile.whiskerLeftRowA}/${profile.whiskerLeftRowB} | જમણી ${profile.whiskerRightRowA}/${profile.whiskerRightRowB}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (profile.whiskerNotes.isNotBlank()) Text("• મૂછ નોંધ: ${profile.whiskerNotes}", style = MaterialTheme.typography.bodySmall)
                    if (profile.scarsDesc.isNotBlank()) Text("• કાયમી ડાઘ: ${profile.scarsDesc}", style = MaterialTheme.typography.bodySmall)
                    if (profile.maneDesc.isNotBlank()) Text("• કેશવાળી: ${profile.maneDesc}", style = MaterialTheme.typography.bodySmall)
                    if (profile.tailTuftDesc.isNotBlank()) Text("• પૂંછડી ગુચ્છો: ${profile.tailTuftDesc}", style = MaterialTheme.typography.bodySmall)
                    if (profile.notes.isNotBlank()) Text("• વિશેષ નોંધ: ${profile.notes}", style = MaterialTheme.typography.bodySmall)
                }
            }

            // Hyperlinked Family & Pride Members
            val parents = LionCatalogs.parseCsvIds(profile.parentIdsCsv)
            val cubs = LionCatalogs.parseCsvIds(profile.cubIdsCsv)
            val associates = LionCatalogs.parseCsvIds(profile.associatedIdsCsv)
            if (parents.isNotEmpty() || cubs.isNotEmpty() || associates.isNotEmpty()) {
                Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("પરિવાર અને સાથીદારો (ટૅપ કરીને ખોલો)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen)
                        if (parents.isNotEmpty()) FamilyLinkRow("માતા-પિતા:", parents, allProfiles, onOpenLinkedLion)
                        if (cubs.isNotEmpty()) FamilyLinkRow("બચ્ચા:", cubs, allProfiles, onOpenLinkedLion)
                        if (associates.isNotEmpty()) FamilyLinkRow("સાથીદારો:", associates, allProfiles, onOpenLinkedLion)
                    }
                }
            }

            // Digital Movement Path Map & Heatmap Canvas
            val gpsSightings = lionSightings.filter { it.latitude != 0.0 || it.longitude != 0.0 }.sortedBy { it.createdAtMillis }
            if (gpsSightings.isNotEmpty()) {
                LionMovementMapCanvasCard(sightings = gpsSightings, beatBoundaries = beatBoundaries)
            }

            // Movement & Sighting Timeline
            Text("મૂવમેન્ટ અને અવલોકન ઇતિહાસ (${lionSightings.size})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen)
            if (lionSightings.isEmpty()) {
                Text(
                    "હજુ સુધી કોઈ અવલોકન નોંધાયેલ નથી. 'AI ઓળખ' દ્વારા ફોટો અપલોડ કરી અવલોકન લોગ કરો.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                lionSightings.forEach { s ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (s.isRevenueAlert || s.vetAlertFlag) SosEmergencyContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${DateTimeHelper.formatDisplayDate(s.date)} • ${s.time}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestDeepGreen
                                )
                                Text(s.beat, style = MaterialTheme.typography.labelSmall, color = ForestLeafGreen, fontWeight = FontWeight.SemiBold)
                            }
                            Text("વર્તણૂક: ${s.behaviour} • તંદુરસ્તી: ${s.healthAtSighting}", style = MaterialTheme.typography.bodySmall)
                            if (s.predationType.isNotBlank() && s.predationType != "કોઈ નહીં") {
                                Text("શિકાર: ${s.predationType} ${s.predationNotes}", style = MaterialTheme.typography.bodySmall, color = EarthBarkBrown)
                            }
                            if (s.latitude != 0.0 || s.longitude != 0.0) {
                                Text(
                                    String.format(Locale.US, "📍 GPS: %.5f, %.5f", s.latitude, s.longitude),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusWaterBlue
                                )
                            }
                            if (s.isRevenueAlert) {
                                Text("🚨 ૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ", style = MaterialTheme.typography.labelSmall, color = SosEmergencyRed, fontWeight = FontWeight.Bold)
                            }
                            if (s.coSightedLionIdsCsv.isNotBlank()) {
                                Text("સાથે જોવા મળેલા સિંહ: ${s.coSightedLionIdsCsv}", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("પ્રોફાઇલ કાઢી નાખવી?") },
            text = { Text("${profile.id} (${profile.localName}) અને તેના તમામ અવલોકનો કાયમી રીતે દૂર થશે.") },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = SosEmergencyRed),
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteProfile()
                        onBack()
                    }
                ) { Text("કાઢી નાખો") }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("રદ કરો") } }
        )
    }
}

@Composable
private fun FamilyLinkRow(
    label: String,
    ids: List<String>,
    allProfiles: List<LionProfileEntity>,
    onOpenLinkedLion: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ids.forEach { id ->
                val target = allProfiles.firstOrNull { it.id.equals(id, ignoreCase = true) }
                AssistChip(
                    onClick = { if (target != null) onOpenLinkedLion(target.id) },
                    label = { Text(target?.let { "${it.id} (${it.localName})" } ?: id) },
                    leadingIcon = { Icon(Icons.Filled.Pets, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
        }
    }
}

@Composable
private fun LionMovementMapCanvasCard(
    sightings: List<LionSightingEntity>,
    beatBoundaries: List<BeatBoundaryEntity>
) {
    val boundaryPolygons = remember(beatBoundaries) {
        beatBoundaries.mapNotNull { b ->
            val pts = GeoFenceAndBoundaryEngine.decodePointsJson(b.pointsJson)
            if (pts.size >= 3) b.beatName to pts else null
        }
    }
    val allLats = remember(sightings, boundaryPolygons) {
        sightings.map { it.latitude } + boundaryPolygons.flatMap { it.second.map { p -> p.lat } }
    }
    val allLngs = remember(sightings, boundaryPolygons) {
        sightings.map { it.longitude } + boundaryPolygons.flatMap { it.second.map { p -> p.lng } }
    }

    Card(shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("મૂવમેન્ટ મેપ અને હીટમેપ (${sightings.size} GPS પોઈન્ટ)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(ForestLeafGreen))
                    Text("રૂટ", style = MaterialTheme.typography.labelSmall)
                    Box(Modifier.size(8.dp).clip(CircleShape).background(SosEmergencyRed))
                    Text("રેવન્યુ", style = MaterialTheme.typography.labelSmall)
                }
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFEAF3EC))
            ) {
                val minLat = (allLats.minOrNull() ?: 21.5)
                val maxLat = (allLats.maxOrNull() ?: 21.6).coerceAtLeast(minLat + 0.002)
                val minLng = (allLngs.minOrNull() ?: 70.5)
                val maxLng = (allLngs.maxOrNull() ?: 70.6).coerceAtLeast(minLng + 0.002)
                val pad = 26f
                val drawW = (size.width - pad * 2).coerceAtLeast(1f)
                val drawH = (size.height - pad * 2).coerceAtLeast(1f)

                fun project(lat: Double, lng: Double): Offset {
                    val nx = ((lng - minLng) / (maxLng - minLng)).toFloat()
                    val ny = (1.0 - (lat - minLat) / (maxLat - minLat)).toFloat()
                    return Offset(pad + nx * drawW, pad + ny * drawH)
                }

                // Draw beat boundaries
                boundaryPolygons.forEach { (_, pts) ->
                    val path = Path()
                    pts.forEachIndexed { idx, p ->
                        val o = project(p.lat, p.lng)
                        if (idx == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y)
                    }
                    path.close()
                    drawPath(path, color = ForestLeafGreen.copy(alpha = 0.14f))
                    drawPath(path, color = ForestDeepGreen.copy(alpha = 0.55f), style = Stroke(width = 2.dp.toPx()))
                }

                // Heatmap density glow circles
                sightings.forEach { s ->
                    val o = project(s.latitude, s.longitude)
                    val heatColor = if (s.isRevenueAlert) SosEmergencyRed else GirnarLionAmber
                    drawCircle(color = heatColor.copy(alpha = 0.22f), radius = 22.dp.toPx(), center = o)
                }

                // Movement path polyline
                if (sightings.size >= 2) {
                    val routePath = Path()
                    sightings.forEachIndexed { idx, s ->
                        val o = project(s.latitude, s.longitude)
                        if (idx == 0) routePath.moveTo(o.x, o.y) else routePath.lineTo(o.x, o.y)
                    }
                    drawPath(routePath, color = ForestDeepGreen, style = Stroke(width = 2.8.dp.toPx()))
                }

                // Sighting markers
                sightings.forEachIndexed { idx, s ->
                    val o = project(s.latitude, s.longitude)
                    val color = when {
                        s.isRevenueAlert -> SosEmergencyRed
                        idx == sightings.lastIndex -> GirnarLionAmber
                        else -> ForestLeafGreen
                    }
                    drawCircle(color = Color.White, radius = 7.dp.toPx(), center = o)
                    drawCircle(color = color, radius = 5.dp.toPx(), center = o)
                }
            }
        }
    }
}
