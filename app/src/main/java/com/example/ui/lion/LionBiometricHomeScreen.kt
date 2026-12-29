package com.example.ui.lion

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.LionCatalogs
import com.example.data.local.LionPendingAiEntity
import com.example.data.local.LionProfileEntity
import com.example.data.local.LionSightingEntity
import com.example.data.preferences.OfficerSession
import com.example.data.remote.LionAiIdentificationResult
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import java.io.File

@Composable
fun LionBiometricHomeScreen(
    session: OfficerSession,
    isOnline: Boolean,
    profiles: List<LionProfileEntity>,
    sightings: List<LionSightingEntity>,
    pendingAiQueue: List<LionPendingAiEntity>,
    beatBoundaries: List<BeatBoundaryEntity>,
    onSaveProfile: (LionProfileEntity) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onLogConfirmedSighting: (LionSightingEntity, String) -> Unit,
    onAnalyzeLionPhoto: suspend (android.graphics.Bitmap, String) -> Result<LionAiIdentificationResult>,
    onEnqueuePendingAi: (LionPendingAiEntity) -> Unit,
    onMarkQueueDone: (LionPendingAiEntity) -> Unit,
    onMarkQueueFailed: (LionPendingAiEntity, String) -> Unit,
    onRemoveQueueItem: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    onAddToDailyDiary: ((beat: String, wildlifeObs: String, otherNotes: String, photoPath: String) -> Unit)? = null
) {
    var searchQuery by remember { mutableStateOf("") }
    var territoryFilter by remember { mutableStateOf("બધા") }

    var showProfileForm by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<LionProfileEntity?>(null) }
    var prefillPhoto by remember { mutableStateOf("") }
    var prefillHealth by remember { mutableStateOf("") }
    var prefillNotes by remember { mutableStateOf("") }

    var activeDetailLionId by remember { mutableStateOf<String?>(null) }
    var showAiScreen by remember { mutableStateOf(false) }
    var activeQueueItemForAi by remember { mutableStateOf<LionPendingAiEntity?>(null) }
    var showQueueDialog by remember { mutableStateOf(false) }

    val pendingCount = remember(pendingAiQueue) { pendingAiQueue.count { it.status != "DONE" } }
    val vetAlertsCount = remember(profiles) { profiles.count { LionCatalogs.isVetAlertHealth(it.healthStatus) } }
    val revenueAlertsCount = remember(sightings) { sightings.count { it.isRevenueAlert } }

    val filteredProfiles = remember(profiles, territoryFilter, searchQuery) {
        profiles.filter { p ->
            val terrOk = territoryFilter == "બધા" || p.coreTerritory == territoryFilter
            val q = searchQuery.trim().lowercase()
            val qOk = q.isBlank() ||
                p.id.lowercase().contains(q) ||
                p.localName.lowercase().contains(q) ||
                p.prideId.lowercase().contains(q) ||
                p.scarsDesc.lowercase().contains(q)
            terrOk && qOk
        }
    }

    // Route to AI Identification full view
    if (showAiScreen) {
        LionAiIdentificationScreen(
            isOnline = isOnline,
            allProfiles = profiles,
            beatBoundaries = beatBoundaries,
            initialQueueItem = activeQueueItemForAi,
            initialBeat = com.example.data.model.ForestCatalogs.normalizeBeatName(session.assignedBeat).takeIf { it.contains("બીટ") } ?: "દુબડી બીટ",
            onAnalyzeLionPhoto = onAnalyzeLionPhoto,
            onConfirmSighting = { sighting, name ->
                onLogConfirmedSighting(sighting, name)
            },
            onCreateNewLionProfile = { path, health, notes ->
                showAiScreen = false
                activeQueueItemForAi = null
                editingProfile = null
                prefillPhoto = path
                prefillHealth = health
                prefillNotes = notes
                showProfileForm = true
            },
            onEnqueueOfflineAi = onEnqueuePendingAi,
            onQueueItemCompleted = onMarkQueueDone,
            onQueueItemFailed = onMarkQueueFailed,
            onShowMessage = onShowMessage,
            onBack = {
                showAiScreen = false
                activeQueueItemForAi = null
            }
        )
        return
    }

    // Route to Digital Dossier detail view
    val detailProfile = activeDetailLionId?.let { id ->
        profiles.firstOrNull { it.id.equals(id, ignoreCase = true) }
    }
    if (detailProfile != null) {
        LionDossierDetailScreen(
            profile = detailProfile,
            allProfiles = profiles,
            sightings = sightings,
            beatBoundaries = beatBoundaries,
            officerName = session.displayName.ifBlank { session.role.badgeTitle },
            canEditOrDelete = session.role.canRecordWildlife,
            onOpenLinkedLion = { activeDetailLionId = it },
            onEditProfile = {
                editingProfile = detailProfile
                prefillPhoto = ""
                prefillHealth = ""
                prefillNotes = ""
                showProfileForm = true
            },
            onDeleteProfile = {
                onDeleteProfile(detailProfile.id)
                activeDetailLionId = null
            },
            onOpenAiVerify = {
                activeDetailLionId = null
                activeQueueItemForAi = null
                showAiScreen = true
            },
            onShowMessage = onShowMessage,
            onBack = { activeDetailLionId = null }
        )
    } else {
        val bottomNavInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier.fillMaxSize().background(HrmsExecBg),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 88.dp + bottomNavInset),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Enterprise Lion ID Hero Header
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, HeaderRoyalGold.copy(alpha = 0.45f)),
                    shadowElevation = 2.dp
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Brush.horizontalGradient(listOf(HeaderDeepGreen, Color(0xFF134B32))))
                            .padding(16.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "સિંહની વ્યક્તિગત ઓળખ અને સંશોધન સિસ્ટમ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.5.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Individual Lion ID & Biometric Register • ગિરનાર અભયારણ્ય",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.sp,
                                color = HeroPillGoldBg
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LionKpiChip("કુલ સિંહ", "${profiles.size}", Color.White.copy(alpha = 0.14f), Color.White, Modifier.weight(1f))
                                LionKpiChip("વેટ એલર્ટ", "$vetAlertsCount", if (vetAlertsCount > 0) SosEmergencyRed else Color.White.copy(alpha = 0.14f), Color.White, Modifier.weight(1f))
                                LionKpiChip("૧૦૦m એલર્ટ", "$revenueAlertsCount", if (revenueAlertsCount > 0) HeaderRoyalGold.copy(alpha = 0.90f) else Color.White.copy(alpha = 0.14f), if (revenueAlertsCount > 0) HeaderDeepGreen else Color.White, Modifier.weight(1f))
                                LionKpiChip("ઓફલાઇન ક્યૂ", "$pendingCount", if (pendingCount > 0) StatusWarningAmber else Color.White.copy(alpha = 0.14f), Color.White, Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // Primary Action Buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                editingProfile = null
                                prefillPhoto = ""
                                prefillHealth = ""
                                prefillNotes = ""
                                showProfileForm = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeaderDeepGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("add_lion_profile_btn")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("નવો સિંહ ID", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                activeQueueItemForAi = null
                                showAiScreen = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HeaderRoyalGold),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 1.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = HeroPillGoldBg,
                                contentColor = HeaderDeepGreen
                            ),
                            modifier = Modifier.weight(1.1f).heightIn(min = 48.dp).testTag("open_lion_ai_btn")
                        ) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp), tint = HeaderDeepGreen)
                            Spacer(Modifier.width(4.dp))
                            Text("AI સિંહ ઓળખ", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen, maxLines = 1)
                        }
                    }

                    if (pendingCount > 0 || pendingAiQueue.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showQueueDialog = true },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("open_pending_lion_queue_btn")
                        ) {
                            Icon(Icons.Filled.CloudQueue, contentDescription = null, tint = StatusWarningAmber)
                            Spacer(Modifier.width(6.dp))
                            Text("Pending AI Analysis ક્યૂ ($pendingCount બાકી)")
                        }
                    }
                }
            }

            // Search & Territory Filter
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GujaratiVoiceTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = "શોધો (ID, નામ, પ્રાઈડ, ડાઘ)",
                        singleLine = true,
                        testTagName = "lion_search_input",
                        onVoiceError = onShowMessage,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (listOf("બધા") + LionCatalogs.territories).forEach { terr ->
                            LionUniformChip(
                                label = terr,
                                selected = territoryFilter == terr,
                                onClick = { territoryFilter = terr }
                            )
                        }
                    }
                }
            }

            if (filteredProfiles.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = Icons.Filled.Pets,
                        title = "કોઈ સિંહ બાયોમેટ્રિક પ્રોફાઇલ નથી",
                        subtitle = "'+ નવો સિંહ ID' થી માસ્ટર ડિજિટલ ઓળખપત્ર બનાવો અથવા 'AI સિંહ ઓળખ' દ્વારા ફોટો વિશ્લેષણ કરો."
                    )
                }
            } else {
                items(filteredProfiles, key = { it.id }) { lion ->
                    val lionSightingCount = sightings.count { it.lionId.equals(lion.id, ignoreCase = true) }
                    val hasRev = sightings.any { it.lionId.equals(lion.id, ignoreCase = true) && it.isRevenueAlert }
                    LionDossierSummaryCard(
                        profile = lion,
                        sightingCount = lionSightingCount,
                        hasRevenueAlert = hasRev,
                        onClick = { activeDetailLionId = lion.id }
                    )
                }
            }
            item { Spacer(Modifier.height(20.dp)) }
        }
    }

    if (showProfileForm) {
        LionProfileFormDialog(
            initialProfile = editingProfile,
            existingProfiles = profiles,
            prefillFrontPhotoPath = prefillPhoto,
            prefillHealth = prefillHealth,
            prefillNotes = prefillNotes,
            onSave = { saved ->
                onSaveProfile(saved)
                showProfileForm = false
                editingProfile = null
            },
            onShowMessage = onShowMessage,
            onDismiss = {
                showProfileForm = false
                editingProfile = null
            },
            onAddToDailyDiary = onAddToDailyDiary
        )
    }

    if (showQueueDialog) {
        AlertDialog(
            onDismissRequest = { showQueueDialog = false },
            properties = com.example.ui.components.SafeModalDialogProperties,
            modifier = Modifier.padding(horizontal = 16.dp),
            title = { Text("Pending AI Analysis (ઓફલાઇન ક્યૂ)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (pendingAiQueue.isEmpty()) {
                        Text("ઓફલાઇન ક્યૂ ખાલી છે.")
                    } else {
                        pendingAiQueue.forEach { item ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (item.photoPath.isNotBlank() && File(item.photoPath).exists()) {
                                        AsyncImage(
                                            model = File(item.photoPath),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(54.dp).clip(RoundedCornerShape(8.dp))
                                        )
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text("${item.beat} • ${item.status}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                        Text(DateTimeHelper.formatTimestamp(item.createdAtMillis), style = MaterialTheme.typography.labelSmall)
                                        if (item.notes.isNotBlank()) Text(item.notes, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    }
                                    IconButton(onClick = {
                                        showQueueDialog = false
                                        activeQueueItemForAi = item
                                        showAiScreen = true
                                    }) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = "વિશ્લેષણ કરો", tint = ForestDeepGreen)
                                    }
                                    IconButton(onClick = { onRemoveQueueItem(item.id) }) {
                                        Icon(Icons.Filled.Delete, contentDescription = "કાઢી નાખો", tint = SosEmergencyRed)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showQueueDialog = false }) { Text("બંધ કરો") } }
        )
    }
}

@Composable
private fun LionKpiChip(label: String, value: String, bg: Color, fg: Color, modifier: Modifier = Modifier) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        modifier = modifier
    ) {
        Column(Modifier.padding(vertical = 7.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = value,
                fontFamily = HeaderEnglishSansFamily,
                fontSize = 16.sp,
                color = fg,
                fontWeight = FontWeight.Bold,
                style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
            )
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 10.5.sp,
                color = fg.copy(alpha = 0.92f),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LionDossierSummaryCard(
    profile: LionProfileEntity,
    sightingCount: Int,
    hasRevenueAlert: Boolean,
    onClick: () -> Unit
) {
    val isVetAlert = LionCatalogs.isVetAlertHealth(profile.healthStatus)
    val photo = profile.primaryPhotoPath()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder),
        shadowElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().clickable { onClick() }.testTag("lion_card_${profile.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(HeaderDeepGreen.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                if (photo.isNotBlank() && File(photo).exists()) {
                    AsyncImage(
                        model = File(photo),
                        contentDescription = profile.localName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Filled.Pets, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(32.dp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${profile.id} • ${profile.localName.ifBlank { "અનામી" }}",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeaderDeepGreen,
                        style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = if (isVetAlert) SosEmergencyRed else HeaderDeepGreen,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            profile.healthStatus,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                Text("${profile.sex} • પ્રાઈડ: ${profile.prideId.ifBlank { "-" }} • ${profile.coreTerritory}", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = HrmsExecSlateDark)
                Text(
                    "ફોટા: ${profile.photoCount()}/6 • અવલોકન: $sightingCount${if (profile.radioCollarId.isNotBlank()) " • કોલર: ${profile.radioCollarId}" else ""}",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = HrmsExecSlate,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                )
                if (hasRevenueAlert) {
                    Text(
                        "🚨 ૧૦૦m રેવન્યુ એલર્ટ ઇતિહાસ",
                        style = MaterialTheme.typography.labelSmall,
                        color = SosEmergencyRed,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = ForestLeafGreen)
        }
    }
}
