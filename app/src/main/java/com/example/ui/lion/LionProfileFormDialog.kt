package com.example.ui.lion

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.local.LionCatalogs
import com.example.data.local.LionProfileEntity
import com.example.ui.components.AddToDailyDiaryToggle
import com.example.ui.components.GujaratiVoiceTextField
import com.example.ui.components.SafeModalDialogProperties
import com.example.ui.components.safeModalBackdropPadding
import com.example.ui.components.safeCenteredModalFooterPadding
import com.example.ui.theme.*
import com.example.util.LionImageEditorHelper
import com.example.util.PhotoWatermarkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LionProfileFormDialog(
    initialProfile: LionProfileEntity?,
    existingProfiles: List<LionProfileEntity>,
    prefillFrontPhotoPath: String = "",
    prefillHealth: String = "",
    prefillNotes: String = "",
    onSave: (LionProfileEntity) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit,
    onAddToDailyDiary: ((beat: String, wildlifeObs: String, otherNotes: String, photoPath: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isEditing = initialProfile != null
    var addToDailyDiary by remember { mutableStateOf(false) }
    val existingIds = remember(existingProfiles) { existingProfiles.map { it.id } }

    var sex by remember { mutableStateOf(initialProfile?.sex ?: LionCatalogs.sexOptions.first()) }
    // Auto-generated unique ID: GFL-M-01 / GFL-F-01 (read-only locked; switches dynamically with gender when creating)
    val lionId = remember(isEditing, initialProfile?.id, sex, existingIds) {
        if (isEditing) initialProfile!!.id
        else LionCatalogs.generateUniqueLionId(sex, existingIds)
    }

    var localName by remember { mutableStateOf(initialProfile?.localName.orEmpty()) }
    var prideId by remember { mutableStateOf(initialProfile?.prideId.orEmpty()) }
    var estimatedAge by remember { mutableStateOf(initialProfile?.estimatedAge.orEmpty()) }
    var coreTerritory by remember { mutableStateOf(initialProfile?.coreTerritory ?: "દુબડી બીટ") }
    var healthStatus by remember {
        mutableStateOf(prefillHealth.ifBlank { initialProfile?.healthStatus ?: "તંદુરસ્ત" })
    }

    // Ear Notch Maps
    var leftNotches by remember {
        mutableStateOf(LionCatalogs.decodeEarNotches(initialProfile?.leftEarNotchMap.orEmpty()).toMutableMap())
    }
    var rightNotches by remember {
        mutableStateOf(LionCatalogs.decodeEarNotches(initialProfile?.rightEarNotchMap.orEmpty()).toMutableMap())
    }

    // Whisker Spots
    var wLeftA by remember { mutableIntStateOf(initialProfile?.whiskerLeftRowA ?: 0) }
    var wLeftB by remember { mutableIntStateOf(initialProfile?.whiskerLeftRowB ?: 0) }
    var wRightA by remember { mutableIntStateOf(initialProfile?.whiskerRightRowA ?: 0) }
    var wRightB by remember { mutableIntStateOf(initialProfile?.whiskerRightRowB ?: 0) }
    var whiskerNotes by remember { mutableStateOf(initialProfile?.whiskerNotes.orEmpty()) }

    // Physical & Collar
    var scarsDesc by remember { mutableStateOf(initialProfile?.scarsDesc.orEmpty()) }
    var maneDesc by remember { mutableStateOf(initialProfile?.maneDesc.orEmpty()) }
    var tailTuftDesc by remember { mutableStateOf(initialProfile?.tailTuftDesc.orEmpty()) }
    var radioCollarId by remember { mutableStateOf(initialProfile?.radioCollarId.orEmpty()) }
    var collarBatteryText by remember {
        mutableStateOf(
            if ((initialProfile?.collarBatteryPercent ?: -1) >= 0) {
                initialProfile!!.collarBatteryPercent.toString()
            } else ""
        )
    }
    var notes by remember { mutableStateOf(prefillNotes.ifBlank { initialProfile?.notes.orEmpty() }) }

    // Family links
    var parentIds by remember { mutableStateOf(LionCatalogs.parseCsvIds(initialProfile?.parentIdsCsv.orEmpty()).toSet()) }
    var cubIds by remember { mutableStateOf(LionCatalogs.parseCsvIds(initialProfile?.cubIdsCsv.orEmpty()).toSet()) }
    var associatedIds by remember { mutableStateOf(LionCatalogs.parseCsvIds(initialProfile?.associatedIdsCsv.orEmpty()).toSet()) }

    // 6 Reference Photo Slots
    var photoPaths by remember {
        val initList = MutableList(6) { idx ->
            when {
                idx == 0 && prefillFrontPhotoPath.isNotBlank() -> prefillFrontPhotoPath
                else -> initialProfile?.photoPathAt(idx).orEmpty()
            }
        }
        mutableStateOf(initList)
    }

    var activeSlotIndex by remember { mutableIntStateOf(0) }
    var showPhotoSourceSheet by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var cropSlotTarget by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var previewPhotoTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = withContext(Dispatchers.IO) {
                    LionImageEditorHelper.compressAndSaveFromUri(context, uri)
                }
                if (compressed != null) {
                    photoPaths = photoPaths.toMutableList().apply { set(activeSlotIndex, compressed) }
                    cropSlotTarget = activeSlotIndex to compressed
                } else {
                    onShowMessage("ફોટો લોડ થઈ શક્યો નથી.")
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            scope.launch {
                val compressed = withContext(Dispatchers.IO) {
                    LionImageEditorHelper.compressAndSaveFromUri(context, uri)
                }
                if (compressed != null) {
                    photoPaths = photoPaths.toMutableList().apply { set(activeSlotIndex, compressed) }
                    cropSlotTarget = activeSlotIndex to compressed
                }
            }
        }
    }

    val otherLions = remember(existingProfiles, lionId) {
        existingProfiles.filter { !it.id.equals(lionId.trim(), ignoreCase = true) }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = SafeModalDialogProperties
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .safeModalBackdropPadding(horizontal = 10.dp, minTop = 14.dp, minBottom = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .fillMaxHeight(0.82f),
                shape = RoundedCornerShape(20.dp),
                color = HrmsExecBg,
                border = BorderStroke(1.dp, HrmsExecBorder),
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Official Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(HeaderDeepGreen)
                            .padding(start = 6.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Filled.Close, contentDescription = "બંધ કરો", tint = Color.White)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isEditing) "સિંહ બાયોમેટ્રિક પ્રોફાઇલ સુધારો" else "નવી સિંહ ID & બાયોમેટ્રિક નોંધ",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 15.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ખોડિયાર રાઉન્ડ માસ્ટર બાયોમેટ્રિક રજીસ્ટર",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(HeaderRoyalGold)
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Basic Identity (Read-only Auto-Generated GFL-M-01 / GFL-F-01 ID!)
                        LionFormSectionBanner("૧. ઓળખ વિગતો (Digital ID)")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = lionId,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("યુનિક ID (ઓટો-લોક)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Lock,
                                        contentDescription = "લોક કરેલ ID",
                                        tint = HeaderDeepGreen,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                textStyle = LocalTextStyle.current.copy(
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = HeaderDeepGreen,
                                    fontFeatureSettings = "tnum"
                                ),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFFF1F5F9),
                                    unfocusedContainerColor = Color(0xFFF1F5F9),
                                    focusedBorderColor = HeaderDeepGreen,
                                    unfocusedBorderColor = HeaderRoyalGold.copy(alpha = 0.70f)
                                ),
                                modifier = Modifier.weight(1.08f).testTag("lion_id_input")
                            )
                            OutlinedTextField(
                                value = prideId,
                                onValueChange = { prideId = it },
                                label = { Text("પ્રાઈડ/ગ્રુપ ID", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = HeaderDeepGreen,
                                    unfocusedBorderColor = HrmsExecBorder
                                ),
                                modifier = Modifier.weight(0.92f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GujaratiVoiceTextField(
                                value = localName,
                                onValueChange = { localName = it },
                                label = "સ્થાનિક નામ (દા.ત. ખોડિયાર નર)",
                                singleLine = true,
                                testTagName = "lion_name_input",
                                onVoiceError = onShowMessage,
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = estimatedAge,
                                onValueChange = { estimatedAge = it },
                                label = { Text("ઉંમર (વર્ષ)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = HeaderDeepGreen,
                                    unfocusedBorderColor = HrmsExecBorder
                                ),
                                modifier = Modifier.weight(0.8f)
                            )
                        }

                        Text("લિંગ (ID આપમેળે M/F બદલાશે):", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LionCatalogs.sexOptions.forEach { opt ->
                                LionUniformChip(
                                    label = opt,
                                    selected = sex == opt,
                                    onClick = { sex = opt }
                                )
                            }
                        }

                        Text("મુખ્ય વિસ્તાર (Core Territory):", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LionCatalogs.territories.forEach { t ->
                                LionUniformChip(
                                    label = t,
                                    selected = coreTerritory == t,
                                    onClick = { coreTerritory = t }
                                )
                            }
                        }

                        // 2. 6 Reference Photo Slots with Preview & × Remove
                        LionFormSectionBanner("૨. ૬ રેફરન્સ ફોટાની ગેલેરી")
                        Text(
                            text = "દરેક ફોટો અપલોડ કરતી વખતે આપમેળે કમ્પ્રેસ થાય છે. ફોટો પરથી Preview, ક્રોપ/એન્હાન્સ અથવા × દૂર કરી શકાય છે.",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            color = HrmsExecSlate
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LionCatalogs.photoSlotLabels.chunked(2).forEachIndexed { rowIdx, pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    pair.forEachIndexed { colIdx, label ->
                                        val slotIdx = rowIdx * 2 + colIdx
                                        val path = photoPaths[slotIdx]
                                        PhotoSlotCard(
                                            label = label,
                                            photoPath = path,
                                            onPick = {
                                                activeSlotIndex = slotIdx
                                                showPhotoSourceSheet = true
                                            },
                                            onPreview = {
                                                if (path.isNotBlank()) previewPhotoTarget = label to path
                                            },
                                            onEditCrop = {
                                                if (path.isNotBlank()) cropSlotTarget = slotIdx to path
                                            },
                                            onClear = {
                                                photoPaths = photoPaths.toMutableList().apply { set(slotIdx, "") }
                                            },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Ear Notch Map (Full-width FlowRow — ZERO clipping!)
                        LionFormSectionBanner("૩. કાનના કટનો નકશો")
                        EarNotchEditorCard(
                            title = "ડાબો કાન (Left Ear)",
                            notchMap = leftNotches,
                            onUpdate = { pos, cut ->
                                leftNotches = leftNotches.toMutableMap().apply { put(pos, cut) }
                            }
                        )
                        EarNotchEditorCard(
                            title = "જમણો કાન (Right Ear)",
                            notchMap = rightNotches,
                            onUpdate = { pos, cut ->
                                rightNotches = rightNotches.toMutableMap().apply { put(pos, cut) }
                            }
                        )

                        // 4. Whisker Spot Pattern
                        LionFormSectionBanner("૪. મૂછના ટપકાંની પેટ્રન")
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    WhiskerCounterBox("ડાબી Row A", wLeftA, { wLeftA = it }, Modifier.weight(1f))
                                    WhiskerCounterBox("ડાબી Row B", wLeftB, { wLeftB = it }, Modifier.weight(1f))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    WhiskerCounterBox("જમણી Row A", wRightA, { wRightA = it }, Modifier.weight(1f))
                                    WhiskerCounterBox("જમણી Row B", wRightB, { wRightB = it }, Modifier.weight(1f))
                                }
                                GujaratiVoiceTextField(
                                    value = whiskerNotes,
                                    onValueChange = { whiskerNotes = it },
                                    label = "મૂછના ટપકાંની પોઝિશન નોંધ",
                                    onVoiceError = onShowMessage,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        // 5. Scars, Mane, Tail, Radio Collar
                        LionFormSectionBanner("૫. ડાઘ, કેશવાળી, પૂંછડી અને કોલર")
                        GujaratiVoiceTextField(
                            value = scarsDesc,
                            onValueChange = { scarsDesc = it },
                            label = "ચહેરા/નાક/શરીર પરના કાયમી ડાઘ (Scars)",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text("કેશવાળી (Mane):", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LionCatalogs.maneOptions.forEach { m ->
                                LionUniformChip(
                                    label = m,
                                    selected = maneDesc == m,
                                    onClick = { maneDesc = m }
                                )
                            }
                        }
                        GujaratiVoiceTextField(
                            value = tailTuftDesc,
                            onValueChange = { tailTuftDesc = it },
                            label = "પૂંછડીના ગુચ્છાની ખાસિયત",
                            singleLine = true,
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = radioCollarId,
                                onValueChange = { radioCollarId = it },
                                label = { Text("રેડિયો કોલર/માઈક્રોચિપ ID", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = HeaderDeepGreen,
                                    unfocusedBorderColor = HrmsExecBorder
                                ),
                                modifier = Modifier.weight(1.3f)
                            )
                            OutlinedTextField(
                                value = collarBatteryText,
                                onValueChange = { t -> collarBatteryText = t.filter { it.isDigit() }.take(3) },
                                label = { Text("બેટરી %", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color.White,
                                    unfocusedContainerColor = Color.White,
                                    focusedBorderColor = HeaderDeepGreen,
                                    unfocusedBorderColor = HrmsExecBorder
                                ),
                                modifier = Modifier.weight(0.7f)
                            )
                        }

                        // 6. Health Status (Strict Uniform Chip Rule!)
                        LionFormSectionBanner("૬. તંદુરસ્તી અને આરોગ્ય સ્થિતિ")
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LionCatalogs.healthStatuses.forEach { st ->
                                LionUniformChip(
                                    label = st,
                                    selected = healthStatus == st,
                                    onClick = { healthStatus = st }
                                )
                            }
                        }

                        // 7. Family / Pride Hyperlinks
                        if (otherLions.isNotEmpty()) {
                            LionFormSectionBanner("૭. પરિવાર અને સાથીદારો (Hyperlinked)")
                            MultiLionSelectorWrap("માતા-પિતા (Parents):", otherLions, parentIds) { parentIds = it }
                            MultiLionSelectorWrap("બચ્ચા (Cubs):", otherLions, cubIds) { cubIds = it }
                            MultiLionSelectorWrap("સાથીદારો (Pride Members):", otherLions, associatedIds) { associatedIds = it }
                        }

                        GujaratiVoiceTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = "વધારાની સંશોધન નોંધ",
                            onVoiceError = onShowMessage,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (onAddToDailyDiary != null) {
                            AddToDailyDiaryToggle(
                                checked = addToDailyDiary,
                                onCheckedChange = { addToDailyDiary = it },
                                testTag = "lion_add_to_diary_checkbox"
                            )
                        }
                    }

                    // Safe-Area Sticky Save Bar
                    HorizontalDivider(thickness = 1.dp, color = HrmsExecBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color.White)
                            .safeCenteredModalFooterPadding(horizontal = 14.dp, top = 10.dp, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, HrmsExecBorder),
                            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = HrmsExecSlateDark),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("રદ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                        }
                        Button(
                            onClick = {
                                // Duplicate-ID safety check before saving!
                                val finalId = if (isEditing) {
                                    initialProfile!!.id.trim().uppercase()
                                } else {
                                    val candidate = lionId.trim().uppercase()
                                    val exists = existingIds.any { it.equals(candidate, ignoreCase = true) }
                                    if (candidate.isBlank() || exists) {
                                        LionCatalogs.generateUniqueLionId(sex, existingIds)
                                    } else {
                                        candidate
                                    }
                                }
                                val battery = collarBatteryText.toIntOrNull()?.coerceIn(0, 100) ?: -1
                                val profile = LionProfileEntity(
                                    id = finalId,
                                    ownerUid = initialProfile?.ownerUid.orEmpty(),
                                    localName = localName.trim(),
                                    prideId = prideId.trim(),
                                    sex = sex,
                                    estimatedAge = estimatedAge.trim(),
                                    leftEarNotchMap = LionCatalogs.encodeEarNotches(leftNotches),
                                    rightEarNotchMap = LionCatalogs.encodeEarNotches(rightNotches),
                                    whiskerLeftRowA = wLeftA,
                                    whiskerLeftRowB = wLeftB,
                                    whiskerRightRowA = wRightA,
                                    whiskerRightRowB = wRightB,
                                    whiskerNotes = whiskerNotes.trim(),
                                    scarsDesc = scarsDesc.trim(),
                                    maneDesc = maneDesc.trim(),
                                    tailTuftDesc = tailTuftDesc.trim(),
                                    radioCollarId = radioCollarId.trim(),
                                    collarBatteryPercent = battery,
                                    healthStatus = healthStatus,
                                    parentIdsCsv = LionCatalogs.formatCsvIds(parentIds),
                                    cubIdsCsv = LionCatalogs.formatCsvIds(cubIds),
                                    associatedIdsCsv = LionCatalogs.formatCsvIds(associatedIds),
                                    coreTerritory = coreTerritory,
                                    frontPhotoPath = photoPaths[0],
                                    leftPhotoPath = photoPaths[1],
                                    rightPhotoPath = photoPaths[2],
                                    whiskerPhotoPath = photoPaths[3],
                                    scarPhotoPath = photoPaths[4],
                                    fullBodyPhotoPath = photoPaths[5],
                                    notes = notes.trim(),
                                    updatedAtMillis = System.currentTimeMillis()
                                )
                                onSave(profile)
                                if (addToDailyDiary) {
                                    onAddToDailyDiary?.invoke(
                                        coreTerritory,
                                        "સિંહ ID: $lionId ($sex)${if (localName.isNotBlank()) " • ${localName.trim()}" else ""}",
                                        notes.trim(),
                                        photoPaths[0]
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen, contentColor = Color.White),
                            modifier = Modifier.weight(1.5f).heightIn(min = 48.dp).testTag("lion_save_profile_btn")
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("પ્રોફાઈલ સેવ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showPhotoSourceSheet) {
        AlertDialog(
            onDismissRequest = { showPhotoSourceSheet = false },
            properties = SafeModalDialogProperties,
            modifier = Modifier.padding(horizontal = 20.dp),
            title = { Text(LionCatalogs.photoSlotLabels[activeSlotIndex], fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen) },
            text = { Text("ફોટો કેમેરાથી પાડવો છે કે ગેલેરીમાંથી પસંદ કરવો છે?", fontFamily = GujaratiFontFamily) },
            confirmButton = {
                Button(
                    onClick = {
                        showPhotoSourceSheet = false
                        val (_, uri) = PhotoWatermarkHelper.createCameraCaptureFile(context)
                        pendingCameraUri = uri
                        cameraLauncher.launch(uri)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen)
                ) {
                    Icon(Icons.Filled.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("કેમેરા", fontFamily = GujaratiFontFamily)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = {
                        showPhotoSourceSheet = false
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    border = BorderStroke(1.dp, HeaderDeepGreen)
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp), tint = HeaderDeepGreen)
                    Spacer(Modifier.width(6.dp))
                    Text("ગેલેરી", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen)
                }
            }
        )
    }

    previewPhotoTarget?.let { (label, path) ->
        LionPhotoPreviewDialog(
            title = label,
            photoPath = path,
            onDismiss = { previewPhotoTarget = null }
        )
    }

    cropSlotTarget?.let { (slotIdx, path) ->
        LionImageEnhanceCropDialog(
            sourcePath = path,
            title = LionCatalogs.photoSlotLabels[slotIdx],
            onDismiss = { cropSlotTarget = null },
            onApplied = { editedPath, _, _ ->
                photoPaths = photoPaths.toMutableList().apply { set(slotIdx, editedPath) }
                cropSlotTarget = null
            }
        )
    }
}

@Composable
private fun PhotoSlotCard(
    label: String,
    photoPath: String,
    onPick: () -> Unit,
    onPreview: () -> Unit,
    onEditCrop: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasPhoto = photoPath.isNotBlank() && File(photoPath).exists()
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(
                width = 1.dp,
                color = if (hasPhoto) HeaderDeepGreen.copy(alpha = 0.50f) else HeaderDeepGreen.copy(alpha = 0.25f),
                shape = RoundedCornerShape(12.dp)
            )
            .background(HrmsExecBg)
            .clickable { onPick() }
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            if (hasPhoto) {
                AsyncImage(
                    model = File(photoPath),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Top-right crisp × Remove button
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(34.dp)
                        .clickable { onClear() }
                        .padding(4.dp),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.78f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "ફોટો કાઢો",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                // Top-left Preview button
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .size(34.dp)
                        .clickable { onPreview() }
                        .padding(4.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(HeaderDeepGreen.copy(alpha = 0.88f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = "ફોટો જુઓ",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.AddAPhoto,
                    contentDescription = label,
                    tint = HeaderDeepGreen.copy(alpha = 0.65f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = HeaderDeepGreen,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (hasPhoto) {
            Text(
                text = "ક્રોપ / એન્હાન્સ",
                fontFamily = GujaratiFontFamily,
                fontSize = 10.5.sp,
                color = HeaderDeepGreen,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(HeaderDeepGreen.copy(alpha = 0.08f))
                    .clickable { onEditCrop() }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EarNotchEditorCard(
    title: String,
    notchMap: Map<String, String>,
    onUpdate: (pos: String, cut: String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, HrmsExecBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = title,
                fontFamily = GujaratiFontFamily,
                fontSize = 13.sp,
                color = HeaderDeepGreen,
                fontWeight = FontWeight.Bold
            )
            LionCatalogs.earPositions.forEach { pos ->
                val currentCut = notchMap[pos] ?: "None"
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = LionCatalogs.earPositionLabels[pos] ?: pos,
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = HrmsExecSlateDark
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LionCatalogs.earCutTypes.forEach { cut ->
                            LionUniformChip(
                                label = LionCatalogs.earCutLabels[cut] ?: cut,
                                selected = currentCut == cut,
                                onClick = { onUpdate(pos, cut) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WhiskerCounterBox(
    label: String,
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = HrmsExecBg,
        border = BorderStroke(1.dp, HrmsExecBorder),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = label,
                fontFamily = GujaratiFontFamily,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = HeaderDeepGreen,
                maxLines = 1
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.dp, HeaderDeepGreen.copy(alpha = 0.30f), CircleShape)
                        .clickable { onChange((value - 1).coerceAtLeast(0)) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Remove,
                        contentDescription = "ઓછું કરો",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = "$value",
                    fontFamily = HeaderEnglishSansFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen,
                    style = LocalTextStyle.current.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = 20.dp)
                )
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(1.dp, HeaderDeepGreen.copy(alpha = 0.30f), CircleShape)
                        .clickable { onChange((value + 1).coerceAtMost(20)) },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "વધારો",
                        tint = HeaderDeepGreen,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiLionSelectorWrap(
    title: String,
    lions: List<LionProfileEntity>,
    selectedIds: Set<String>,
    onSelectionChange: (Set<String>) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = HeaderDeepGreen)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lions.forEach { l ->
                val picked = l.id in selectedIds
                LionUniformChip(
                    label = "${l.id} (${l.localName.ifBlank { "અનામી" }})",
                    selected = picked,
                    onClick = {
                        onSelectionChange(if (picked) selectedIds - l.id else selectedIds + l.id)
                    }
                )
            }
        }
    }
}
