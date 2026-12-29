package com.example.ui.wildlife

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.BiodiversityCategory
import com.example.data.model.PbrSafetyBadge
import com.example.data.model.UserRole
import com.example.data.preferences.OfficerSession
import com.example.data.remote.WildlifeAiObservation
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.*
import com.example.util.DateTimeHelper
import com.example.util.LocationHelper
import com.example.util.PbrHybridMatcher
import com.example.util.PhotoWatermarkHelper
import com.example.util.PhotoWatermarkMeta
import com.example.viewmodel.AiAnalysisUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun BiodiversityAiSheetDialog(
    session: OfficerSession,
    existingEntries: List<WildlifeSightingEntity> = emptyList(),
    categoryHint: BiodiversityCategory?,
    aiState: AiAnalysisUiState,
    onAnalyzePhoto: (android.graphics.Bitmap, String, String) -> Unit,
    onSaveGeminiApiKey: (String) -> Unit = {},
    onResetAi: () -> Unit,
    onShowMessage: (String) -> Unit,
    onOpenFormWithAi: (photoPath: String, obs: WildlifeAiObservation) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var aiPhotoPath by remember { mutableStateOf("") }
    var aiContextNote by remember { mutableStateOf("") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val isForester = session.role == UserRole.FORESTER || session.role == UserRole.OFFICER
    var showKeyConfig by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf("") }
    var showApiKeyText by remember { mutableStateOf(false) }

    suspend fun stampAndAnalyze(savedPath: String?) {
        if (savedPath != null) {
            aiPhotoPath = savedPath
            val bitmap = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(savedPath) }
            if (bitmap != null) {
                onAnalyzePhoto(bitmap, aiContextNote, categoryHint?.gujaratiTitle.orEmpty())
            } else {
                onShowMessage("ફોટો વાંચવામાં ભૂલ આવી.")
            }
        }
    }

    suspend fun buildMeta(): PhotoWatermarkMeta {
        val coord = if (LocationHelper.hasLocationPermission(context)) {
            LocationHelper.getCurrentLocation(context)
        } else null
        return PhotoWatermarkMeta(
            date = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso()),
            time = DateTimeHelper.currentTime(),
            latitude = coord?.latitude ?: 0.0,
            longitude = coord?.longitude ?: 0.0,
            beatName = session.assignedBeat,
            staffName = session.displayName.ifBlank { session.role.badgeTitle }
        )
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = pendingCameraFile
        if (ok && file != null && file.exists()) {
            scope.launch {
                val meta = buildMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.stampWatermarkOnExistingFile(context, file.absolutePath, meta)
                }
                stampAndAnalyze(stamped)
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                val meta = buildMeta()
                val stamped = withContext(Dispatchers.IO) {
                    PhotoWatermarkHelper.saveWatermarkedPhotoFromUri(context, uri, meta)
                }
                stampAndAnalyze(stamped)
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = com.example.ui.components.SafeModalDialogProperties
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(vertical = 14.dp)
                .fillMaxHeight(0.82f),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Surface(color = ForestDeepGreen) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = GirnarLionGoldSoft)
                            Column {
                                Text("AI Species Identifier", style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
                                Text("અજાણ્યા પાન, ફૂલ, વૃક્ષ, પક્ષી, સાપ કે પ્રાણીની ઓળખ", style = MaterialTheme.typography.labelSmall, color = ForestMintSoft)
                            }
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(color = GirnarLionGoldSoft, shape = RoundedCornerShape(12.dp)) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Filled.Info, contentDescription = "સૂચના", tint = Color(0xFF6B3E00))
                            Text(
                                text = WildlifeAiObservation.AI_DISCLAIMER_GUJARATI,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF4A2B00)
                            )
                        }
                    }

                    if (isForester) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (session.isGeminiKeyConfigured) "AI Key: ક્લાઉડમાં સેટ છે ✓" else "AI Key સેટ નથી (વનપાલ સેટઅપ)",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (session.isGeminiKeyConfigured) ForestLeafGreen else ForestDeepGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                            TextButton(onClick = { showKeyConfig = !showKeyConfig }) {
                                Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (showKeyConfig) "છુપાવો" else "API Key સેટ/બદલો")
                            }
                        }

                        val isMissingOrInvalidKeyError = aiState is AiAnalysisUiState.Error &&
                            (aiState.message.contains("API Key") || aiState.message.contains("403") || aiState.message.contains("401"))

                        if (showKeyConfig || isMissingOrInvalidKeyError) {
                            Surface(
                                color = ForestSageTint.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "અહીં સેવ કરવાથી Key AES-256-GCM એન્ક્રિપ્ટ થઈને તમામ સ્ટાફના ફોનમાં આપમેળે AI ચાલુ કરશે.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ForestDeepGreen
                                    )
                                    OutlinedTextField(
                                        value = apiKeyInput,
                                        onValueChange = { apiKeyInput = it },
                                        label = { Text("Gemini API Key (AIza...)") },
                                        singleLine = true,
                                        visualTransformation = if (showApiKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showApiKeyText = !showApiKeyText }) {
                                                Icon(
                                                    imageVector = if (showApiKeyText) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                    contentDescription = if (showApiKeyText) "API Key છુપાવો" else "API Key બતાવો"
                                                )
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("ai_sheet_api_key_input")
                                    )
                                    Button(
                                        onClick = {
                                            if (apiKeyInput.isNotBlank()) {
                                                onSaveGeminiApiKey(apiKeyInput.trim())
                                                apiKeyInput = ""
                                                showApiKeyText = false
                                                showKeyConfig = false
                                            }
                                        },
                                        enabled = apiKeyInput.isNotBlank(),
                                        modifier = Modifier.fillMaxWidth().testTag("ai_sheet_save_key_btn")
                                    ) {
                                        Text("API Key સેવ કરો")
                                    }
                                }
                            }
                        }
                    }

                    GujaratiVoiceTextField(
                        value = aiContextNote,
                        onValueChange = { aiContextNote = it },
                        label = "વધારાની માહિતી (સ્થળ, ઉંચાઈ, પગમાર્ક વગેરે - વૈકલ્પિક)",
                        onVoiceError = onShowMessage,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    val (file, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                                    pendingCameraFile = file
                                    cameraLauncher.launch(uri)
                                }.onFailure { onShowMessage("કેમેરા ખોલવામાં ભૂલ આવી.") }
                            },
                            enabled = aiState !is AiAnalysisUiState.Loading,
                            modifier = Modifier.weight(1f).testTag("ai_sheet_camera_btn")
                        ) {
                            Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("કેમેરા ફોટો")
                        }
                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            },
                            enabled = aiState !is AiAnalysisUiState.Loading,
                            modifier = Modifier.weight(1f).testTag("pick_ai_wildlife_photo")
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ગેલેરી ફોટો")
                        }
                    }

                    if (aiPhotoPath.isNotBlank()) {
                        PhotoPreviewThumb(
                            photoPath = aiPhotoPath,
                            contentDescription = "AI વિશ્લેષણ ફોટો",
                            modifier = Modifier.fillMaxWidth().height(190.dp)
                        )
                    }

                    when (aiState) {
                        is AiAnalysisUiState.Idle -> {}
                        is AiAnalysisUiState.Loading -> {
                            Card(colors = CardDefaults.cardColors(containerColor = ForestSageTint.copy(alpha = 0.45f))) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(20.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(26.dp))
                                    Spacer(Modifier.width(12.dp))
                                    Text("Gemini AI દ્વારા વૈજ્ઞાનિક અને ગુજરાતી ઓળખ તૈયાર થઈ રહી છે...")
                                }
                            }
                        }
                        is AiAnalysisUiState.Error -> {
                            Card(colors = CardDefaults.cardColors(containerColor = SosEmergencyContainer)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("AI વિશ્લેષણમાં ભૂલ", style = MaterialTheme.typography.titleSmall, color = SosEmergencyRed)
                                    Text(aiState.message, style = MaterialTheme.typography.bodySmall)
                                    TextButton(onClick = onResetAi) { Text("ફરી પ્રયાસ કરો") }
                                }
                            }
                        }
                        is AiAnalysisUiState.Success -> {
                            val obs = aiState.observation
                            val cat = BiodiversityCategory.safeFromCode(obs.categoryCode)
                            val hybridMatch = remember(obs, existingEntries) {
                                PbrHybridMatcher.findBestMatch(obs, existingEntries)
                            }
                            if (hybridMatch != null) {
                                val saved = hybridMatch.matchedEntry
                                val savedBadge = PbrSafetyBadge.safeFromCode(saved.safetyBadge)
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = ForestSageTint.copy(alpha = 0.72f)),
                                    border = androidx.compose.foundation.BorderStroke(1.5.dp, ForestLeafGreen)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(color = ForestLeafGreen, shape = RoundedCornerShape(50)) {
                                                Text(
                                                    text = "✓ મેચ થયું (${hybridMatch.confidenceScore}%)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                )
                                            }
                                            Text(
                                                text = savedBadge.gujaratiLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = ForestDeepGreen
                                            )
                                        }
                                        Text(
                                            text = "આપણા રજીસ્ટરમાં ઉપલબ્ધ નોંધ:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ForestLeafGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = saved.species + (if (saved.englishName.isNotBlank()) " (${saved.englishName})" else ""),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ForestDeepGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (saved.scientificName.isNotBlank()) {
                                            Text(
                                                text = "વૈજ્ઞાનિક નામ: ${saved.scientificName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontStyle = FontStyle.Italic,
                                                color = ForestLeafGreen
                                            )
                                        }
                                        AiDetailRow("મેચનું કારણ", hybridMatch.matchReasonGujarati)
                                        AiDetailRow("નોંધાયેલ બીટ અને સ્થળ", "${saved.beat} • ${saved.location.ifBlank { "-" }}")
                                        if (saved.fieldIdMarks.isNotBlank()) AiDetailRow("ઓળખની ચાવી", saved.fieldIdMarks)
                                        if (saved.medicinalValue.isNotBlank()) AiDetailRow("ઔષધીય ઉપયોગ", saved.medicinalValue)
                                        if (saved.notes.isNotBlank()) AiDetailRow("સ્ટાફ નોંધ", saved.notes)
                                        Text(
                                            text = if (saved.verificationStatus == "VERIFIED") "✓ પ્રમાણિત નોંધ (${saved.verifiedBy.ifBlank { "વનપાલ" }})" else "⏳ ચકાસણી બાકી • નોંધનાર: ${saved.observerName}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ForestDeepGreen,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        if (saved.photoPath.isNotBlank()) {
                                            PhotoPreviewThumb(
                                                photoPath = saved.photoPath,
                                                contentDescription = saved.species,
                                                modifier = Modifier.fillMaxWidth().height(130.dp)
                                            )
                                        }
                                        if (session.role.canRecordWildlife) {
                                            OutlinedButton(
                                                onClick = { onOpenFormWithAi(aiPhotoPath, obs) },
                                                modifier = Modifier.fillMaxWidth().testTag("ai_log_additional_sighting_btn")
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("નવા સ્થળે આ પ્રજાતિની અલગ નોંધ ઉમેરો")
                                            }
                                        }
                                    }
                                }
                            } else {
                                Card(colors = CardDefaults.cardColors(containerColor = ForestSageTint.copy(alpha = 0.35f))) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(color = GirnarLionGoldSoft, shape = RoundedCornerShape(50)) {
                                            Text(
                                                text = "નવી પ્રજાતિ (રજીસ્ટરમાં નથી)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color(0xFF4A2B00),
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = "${cat.gujaratiTitle}: ${obs.probableSpecies}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ForestDeepGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (obs.englishName.isNotBlank()) {
                                            Text(
                                                text = "અંગ્રેજી નામ: ${obs.englishName}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = EarthBarkBrown,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        if (obs.scientificName.isNotBlank()) {
                                            Text(
                                                text = "વૈજ્ઞાનિક નામ: ${obs.scientificName}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontStyle = FontStyle.Italic,
                                                color = ForestLeafGreen
                                            )
                                        }
                                        if (obs.family.isNotBlank() || obs.genus.isNotBlank()) {
                                            AiDetailRow(
                                                "કુળ / પ્રજાતિ (Family / Genus)",
                                                "${obs.family.ifBlank { "-" }} / ${obs.genus.ifBlank { "-" }}"
                                            )
                                        }
                                        if (obs.fieldIdMarks.isNotBlank()) AiDetailRow("ઓળખની ચાવી", obs.fieldIdMarks)
                                        AiDetailRow("દેખાતી વિશેષતાઓ", obs.visibleFeatures)
                                        if (obs.seasonality.isNotBlank()) AiDetailRow("ઋતુ", obs.seasonality)
                                        if (obs.leavesDesc.isNotBlank()) AiDetailRow("પાન", obs.leavesDesc)
                                        if (obs.leafIdNotes.isNotBlank()) AiDetailRow("પાંદડાં આધારિત ઓળખ", obs.leafIdNotes)
                                        if (obs.trunkBarkDesc.isNotBlank()) AiDetailRow("થડ / છાલ", obs.trunkBarkDesc)
                                        if (obs.flowerDesc.isNotBlank()) AiDetailRow("ફૂલ", obs.flowerDesc)
                                        if (obs.fruitSeedDesc.isNotBlank()) AiDetailRow("ફળ / બીજ", obs.fruitSeedDesc)
                                        if (obs.flowerFruitIdNotes.isNotBlank()) AiDetailRow("ફૂલ-ફળ આધારિત ઓળખ", obs.flowerFruitIdNotes)
                                        if (obs.similarSpeciesComparison.isNotBlank()) AiDetailRow("મળતી આવતી પ્રજાતિઓની સરખામણી", obs.similarSpeciesComparison)
                                        if (obs.medicinalValue.isNotBlank()) AiDetailRow("ઔષધીય ઉપયોગ", obs.medicinalValue)
                                        if (obs.ecologicalUse.isNotBlank()) AiDetailRow("ઇકોલોજીકલ ઉપયોગ", obs.ecologicalUse)
                                        if (obs.wildlifeUse.isNotBlank()) AiDetailRow("વન્યજીવ ઉપયોગીતા", obs.wildlifeUse)
                                        if (obs.habitatAndBehaviour.isNotBlank()) AiDetailRow("વર્તણૂક અને રહેઠાણ", obs.habitatAndBehaviour)
                                        if (obs.pugmarkDescription.isNotBlank()) AiDetailRow("પગમાર્ક / નિશાનીઓ", obs.pugmarkDescription)
                                        AiDetailRow(
                                            "વિશ્વાસનું સ્તર (Confidence)",
                                            obs.confidenceLevel + if (obs.confidenceScore > 0) " (${obs.confidenceScore}%)" else ""
                                        )
                                        if (obs.identificationLimitations.isNotBlank()) AiDetailRow("ઓળખની મર્યાદા", obs.identificationLimitations)
                                        AiDetailRow("વધારાની તપાસ", obs.furtherInspectionSuggestions)

                                        if (session.role.canRecordWildlife) {
                                            Spacer(Modifier.height(4.dp))
                                            Button(
                                                onClick = { onOpenFormWithAi(aiPhotoPath, obs) },
                                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("ai_fill_register_btn")
                                            ) {
                                                Icon(Icons.Filled.AutoFixHigh, contentDescription = null)
                                                Spacer(Modifier.width(6.dp))
                                                Text("+ PBR રજીસ્ટરમાં નવી નોંધ ઉમેરો")
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiDetailRow(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ForestDeepGreen)
        Text(value, style = MaterialTheme.typography.bodySmall)
    }
}
