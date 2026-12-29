package com.example.ui.register

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.util.DateTimeHelper
import java.io.File

private enum class ObsSubView {
    LIST, ENTRY_FORM, PROFILE_LIST, PROFILE_FORM
}

@Composable
fun WildlifeObsRegisterScreen(
    session: OfficerSession,
    entries: List<WildlifeObservationEntry>,
    profiles: List<WildlifeProfileEntry>,
    customOptions: Map<String, List<String>>,
    onSaveEntry: (WildlifeObservationEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onSaveProfile: (WildlifeProfileEntry) -> Unit,
    onAddOption: (key: String, value: String) -> Unit,
    onOpenMapView: (focusPinId: String?) -> Unit = {},
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var subView by remember { mutableStateOf(ObsSubView.LIST) }
    var editingEntry by remember { mutableStateOf<WildlifeObservationEntry?>(null) }
    var editingProfile by remember { mutableStateOf<WildlifeProfileEntry?>(null) }

    var showFilterDialog by remember { mutableStateOf(false) }
    var filterSpecies by remember { mutableStateOf("બધા") }
    var filterBeat by remember { mutableStateOf("બધા") }
    var filterQuery by remember { mutableStateOf("") }

    var showReportDialog by remember { mutableStateOf(false) }
    var pendingSinglePdfEntry by remember { mutableStateOf<WildlifeObservationEntry?>(null) }

    BackHandler {
        when (subView) {
            ObsSubView.LIST -> onBack()
            ObsSubView.ENTRY_FORM -> {
                editingEntry = null
                subView = ObsSubView.LIST
            }
            ObsSubView.PROFILE_LIST -> subView = ObsSubView.LIST
            ObsSubView.PROFILE_FORM -> {
                editingProfile = null
                subView = ObsSubView.PROFILE_LIST
            }
        }
    }

    val filteredEntries = remember(entries, filterSpecies, filterBeat, filterQuery) {
        entries.filter { e ->
            val matchSpecies = filterSpecies == "બધા" || e.species == filterSpecies
            val matchBeat = filterBeat == "બધા" || e.beat == filterBeat
            val q = filterQuery.trim().lowercase()
            val matchQ = q.isBlank() ||
                e.species.lowercase().contains(q) ||
                e.area.lowercase().contains(q) ||
                e.beat.lowercase().contains(q) ||
                e.description.lowercase().contains(q) ||
                e.profileName.lowercase().contains(q)
            matchSpecies && matchBeat && matchQ
        }
    }

    val pdfAllLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val rows = filteredEntries.map { e ->
                        val head = "${e.date} (${e.weekday}) ${e.time} • ${e.species} — કુલ: ${e.totalCount}"
                        val matrixLine = e.ageMatrix.filter { it.rowTotal > 0 }.joinToString(" | ") {
                            "${it.ageLabel}: નર ${it.male}, માદા ${it.female}, અજાણ્યું ${it.unknown}"
                        }.ifBlank { "નર ${e.totalMale} | માદા ${e.totalFemale} | અજાણ્યું ${e.totalUnknown}" }
                        val body = buildString {
                            appendLine("રેંજ: ${e.range} • રાઉન્ડ: ${e.round} • બીટ: ${e.beat} • વિસ્તાર: ${e.area}")
                            appendLine("વર્તન: ${e.behavior}" + if (e.profileName.isNotBlank()) " • પ્રોફાઈલ: ${e.profileName}" else "")
                            if (e.gpsLocation.isNotBlank()) appendLine("GPS: ${e.gpsLocation}")
                            appendLine("વય/જાતિ: $matrixLine")
                            if (e.description.isNotBlank()) append("વિગત: ${e.description}")
                        }.trim()
                        head to body
                    }
                    RegisterHelpers.writeOfficialRegisterPdf(
                        context = context,
                        outputStream = out,
                        registerTitle = "વન્યપ્રાણી અવલોકન રજિસ્ટર",
                        subtitle = "કુલ અવલોકન: ${filteredEntries.size} • કુલ વન્યપ્રાણી: ${filteredEntries.sumOf { it.totalCount }}",
                        rowsText = rows
                    )
                }
            }.onSuccess {
                onShowMessage("વન્યપ્રાણી અવલોકન PDF રિપોર્ટ સેવ થયો.")
            }.onFailure {
                onShowMessage("PDF સેવ કરવામાં ભૂલ આવી.")
            }
        }
    }

    val pdfSingleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val e = pendingSinglePdfEntry
        pendingSinglePdfEntry = null
        if (uri != null && e != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val matrixText = e.ageMatrix.joinToString("\n") {
                        "• ${it.ageLabel} વર્ષ — નર: ${it.male}, માદા: ${it.female}, અજાણ્યું: ${it.unknown} (કુલ: ${it.rowTotal})"
                    }
                    val body = buildString {
                        appendLine("તારીખ / વાર / સમય: ${e.date} (${e.weekday}) ${e.time}")
                        appendLine("રેંજ: ${e.range} | રાઉન્ડ: ${e.round} | બીટ: ${e.beat}")
                        appendLine("વિસ્તાર: ${e.area}")
                        appendLine("પ્રજાતિ: ${e.species} | વર્તન: ${e.behavior}")
                        if (e.profileName.isNotBlank()) appendLine("વન્યપ્રાણી પ્રોફાઈલ: ${e.profileName}")
                        if (e.gpsLocation.isNotBlank()) appendLine("GPS: ${e.gpsLocation}")
                        if (e.description.isNotBlank()) appendLine("નોંધ / વિગત: ${e.description}")
                        appendLine("\nવય અને જાતિ કોષ્ટક (કુલ: ${e.totalCount}):")
                        append(matrixText)
                    }.trim()
                    RegisterHelpers.writeOfficialRegisterPdf(
                        context = context,
                        outputStream = out,
                        registerTitle = "વન્યપ્રાણી અવલોકન રજિસ્ટર (એકલ નોંધ)",
                        subtitle = "${e.species} • ${e.date} ${e.time}",
                        rowsText = listOf("સત્તાવાર અવલોકન વિગત" to body)
                    )
                }
            }.onSuccess {
                onShowMessage("એકલ અવલોકન PDF સેવ થઈ.")
            }.onFailure {
                onShowMessage("PDF સેવ કરવામાં ભૂલ આવી.")
            }
        }
    }

    val excelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val headers = listOf(
                        "તારીખ", "વાર", "સમય", "રેંજ", "રાઉન્ડ", "બીટ", "વિસ્તાર",
                        "પ્રજાતિ", "વર્તન", "પ્રોફાઈલ", "કુલ નર", "કુલ માદા", "કુલ અજાણ્યું",
                        "કુલ સંખ્યા", "GPS", "વિગત"
                    )
                    val rows = filteredEntries.map { e ->
                        listOf(
                            e.date, e.weekday, e.time, e.range, e.round, e.beat, e.area,
                            e.species, e.behavior, e.profileName,
                            e.totalMale.toString(), e.totalFemale.toString(), e.totalUnknown.toString(),
                            e.totalCount.toString(), e.gpsLocation, e.description
                        )
                    }
                    RegisterHelpers.writeExcelCsv(out, headers, rows)
                }
            }.onSuccess {
                onShowMessage("Excel Sheet (.csv) સેવ થઈ.")
            }.onFailure {
                onShowMessage("Excel સેવ કરવામાં ભૂલ આવી.")
            }
        }
    }

    when (subView) {
        ObsSubView.ENTRY_FORM -> {
            WildlifeObsFormScreen(
                initial = editingEntry,
                session = session,
                profiles = profiles,
                customOptions = customOptions,
                onAddOption = onAddOption,
                onCancel = {
                    editingEntry = null
                    subView = ObsSubView.LIST
                },
                onSave = { saved ->
                    onSaveEntry(saved)
                    editingEntry = null
                    subView = ObsSubView.LIST
                    onShowMessage("વન્યપ્રાણી અવલોકન સેવ થયું.")
                }
            )
            return
        }

        ObsSubView.PROFILE_LIST -> {
            WildlifeProfileListScreen(
                profiles = profiles,
                onBack = { subView = ObsSubView.LIST },
                onAdd = {
                    editingProfile = null
                    subView = ObsSubView.PROFILE_FORM
                },
                onEdit = { p ->
                    editingProfile = p
                    subView = ObsSubView.PROFILE_FORM
                }
            )
            return
        }

        ObsSubView.PROFILE_FORM -> {
            WildlifeProfileFormScreen(
                initial = editingProfile,
                session = session,
                customOptions = customOptions,
                onAddOption = onAddOption,
                onCancel = {
                    editingProfile = null
                    subView = ObsSubView.PROFILE_LIST
                },
                onSave = { saved ->
                    onSaveProfile(saved)
                    editingProfile = null
                    subView = ObsSubView.PROFILE_LIST
                    onShowMessage("વન્યપ્રાણી પ્રોફાઈલ સેવ થઈ.")
                }
            )
            return
        }

        ObsSubView.LIST -> Unit
    }

    val totalAnimals = remember(filteredEntries) { filteredEntries.sumOf { it.totalCount } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RegBgLight)
    ) {
        RegisterTopHeader(
            title = "વન્યપ્રાણી અવલોકન રજિસ્ટર",
            subtitle = "ગુજરાત વન વિભાગ • વન્યજીવ નોંધણી",
            accentColor = RegObsColor,
            onBack = onBack,
            rightAction = {
                IconButton(
                    onClick = { onOpenMapView(null) },
                    modifier = Modifier.testTag("wildlife_obs_map_view_btn")
                ) {
                    Icon(Icons.Filled.Map, contentDescription = "મેપ વ્યુ", tint = RegRoyalGoldSoft)
                }
            }
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                RegisterCounterStrip(
                    stats = listOf(
                        "કુલ અવલોકન" to filteredEntries.size.toString(),
                        "કુલ વન્યપ્રાણી" to totalAnimals.toString()
                    ),
                    accentColor = RegObsColor,
                    addLabel = "નવી એન્ટ્રી",
                    onAddClick = {
                        editingEntry = null
                        subView = ObsSubView.ENTRY_FORM
                    }
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { showFilterDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RegObsColor),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = if (filterSpecies != "બધા" || filterBeat != "બધા" || filterQuery.isNotBlank()) {
                                RegObsColor.copy(alpha = 0.12f)
                            } else Color.White,
                            contentColor = RegObsColor
                        ),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("ફિલ્ટર", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { subView = ObsSubView.PROFILE_LIST },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RegDeepGreen),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.White, contentColor = RegDeepGreen),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.25f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Pets, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("વન્યપ્રાણી પ્રોફાઈલ", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                        onClick = { showReportDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RegDeepGreen),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                        modifier = Modifier.weight(1.1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = null, tint = RegRoyalGoldSoft, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("રિપોર્ટ બનાવો", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            if (filteredEntries.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = Icons.Filled.Visibility,
                        title = "કોઈ વન્યપ્રાણી અવલોકન નોંધ નથી",
                        subtitle = "નવું અવલોકન ઉમેરવા '+ નવી એન્ટ્રી' બટન દબાવો.",
                        buttonLabel = "+ નવી એન્ટ્રી",
                        onButtonClick = {
                            editingEntry = null
                            subView = ObsSubView.ENTRY_FORM
                        }
                    )
                }
            } else {
                items(filteredEntries, key = { it.id }) { item ->
                    ObservationCard(
                        entry = item,
                        onShare = {
                            RegisterHelpers.shareText(context, formatObservationShareText(item))
                        },
                        onPdf = {
                            pendingSinglePdfEntry = item
                            pdfSingleLauncher.launch("wildlife_obs_${item.date}_${item.id.take(5)}.pdf")
                        },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("વન્યપ્રાણી અવલોકન", formatObservationShareText(item)))
                            Toast.makeText(context, "અવલોકન વિગત કોપી થઈ ગઈ.", Toast.LENGTH_SHORT).show()
                        },
                        onEdit = {
                            editingEntry = item
                            subView = ObsSubView.ENTRY_FORM
                        },
                        onMapView = {
                            if (parseValidLatLngText(item.gpsLocation) != null) {
                                onOpenMapView("OBS_${item.id}")
                            } else {
                                onShowMessage("આ નોંધમાં માન્ય GPS લોકેશન નથી.")
                            }
                        },
                        onDelete = {
                            onDeleteEntry(item.id)
                            onShowMessage("અવલોકન ડિલીટ થયું.")
                        }
                    )
                }
            }
        }
    }

    if (showReportDialog) {
        RegisterReportPickerDialog(
            title = "અવલોકન રિપોર્ટ બનાવો",
            onDismiss = { showReportDialog = false },
            onPickPdf = { pdfAllLauncher.launch("wildlife_observation_register_${DateTimeHelper.todayIso()}.pdf") },
            onPickExcel = { excelLauncher.launch("wildlife_observation_register_${DateTimeHelper.todayIso()}.csv") }
        )
    }

    if (showFilterDialog) {
        val allSpecies = (listOf("બધા") + RegisterHelpers.DEFAULT_SPECIES + customOptions["species"].orEmpty() + entries.map { it.species }).distinct()
        val allBeats = (listOf("બધા") + RegisterHelpers.DEFAULT_BEATS + customOptions["beat"].orEmpty() + entries.map { it.beat }.filter { it.isNotBlank() }).distinct()
        AlertDialog(
            onDismissRequest = { showFilterDialog = false },
            containerColor = RegCreamWhite,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text("અવલોકન ફિલ્ટર", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RegisterTextField(
                        label = "શોધો (વિસ્તાર, પ્રોફાઈલ, નોંધ)",
                        value = filterQuery,
                        onValueChange = { filterQuery = it }
                    )
                    RegisterDropdownWithAdd(
                        label = "પ્રજાતિ",
                        selected = filterSpecies,
                        options = allSpecies,
                        onSelect = { filterSpecies = it }
                    )
                    RegisterDropdownWithAdd(
                        label = "બીટ",
                        selected = filterBeat,
                        options = allBeats,
                        onSelect = { filterBeat = it }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { showFilterDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = RegObsColor),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("લાગુ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        filterSpecies = "બધા"
                        filterBeat = "બધા"
                        filterQuery = ""
                        showFilterDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("રીસેટ", fontFamily = GujaratiFontFamily, color = RegDeepGreen)
                }
            }
        )
    }
}

private fun formatObservationShareText(e: WildlifeObservationEntry): String = buildString {
    appendLine("ગુજરાત વન વિભાગ — વન્યપ્રાણી અવલોકન રજિસ્ટર")
    appendLine("તારીખ: ${e.date} (${e.weekday}) • સમય: ${e.time}")
    appendLine("રેંજ: ${e.range} | રાઉન્ડ: ${e.round} | બીટ: ${e.beat}")
    if (e.area.isNotBlank()) appendLine("વિસ્તાર: ${e.area}")
    appendLine("પ્રજાતિ: ${e.species} | વર્તન: ${e.behavior}")
    if (e.profileName.isNotBlank()) appendLine("પ્રોફાઈલ: ${e.profileName}")
    appendLine("કુલ સંખ્યા: ${e.totalCount} (નર ${e.totalMale}, માદા ${e.totalFemale}, અજાણ્યું ${e.totalUnknown})")
    val nonZero = e.ageMatrix.filter { it.rowTotal > 0 }
    if (nonZero.isNotEmpty()) {
        nonZero.forEach {
            appendLine("  • ${it.ageLabel}: નર ${it.male}, માદા ${it.female}, અજાણ્યું ${it.unknown}")
        }
    }
    if (e.gpsLocation.isNotBlank()) appendLine("GPS: ${e.gpsLocation}")
    if (e.description.isNotBlank()) appendLine("વિગત: ${e.description}")
}.trim()

@Composable
private fun ObservationCard(
    entry: WildlifeObservationEntry,
    onShare: () -> Unit,
    onPdf: () -> Unit,
    onCopy: () -> Unit,
    onEdit: () -> Unit,
    onMapView: () -> Unit,
    onDelete: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.55f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.species,
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = RegObsColor
                    )
                    Text(
                        text = "${entry.date} (${entry.weekday}) • ${entry.time}",
                        style = RegTabularStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                        color = Color(0xFF475569)
                    )
                }
                Surface(
                    color = RegObsColor,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "કુલ: ${entry.totalCount}",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = listOf(entry.range, entry.round, entry.beat, entry.area)
                    .filter { it.isNotBlank() }.joinToString(" • "),
                fontFamily = GujaratiFontFamily,
                fontSize = 12.sp,
                color = RegDeepGreen,
                fontWeight = FontWeight.Medium
            )

            if (entry.behavior.isNotBlank() || entry.profileName.isNotBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (entry.behavior.isNotBlank()) {
                        Surface(color = RegCreamWhite, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = entry.behavior,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                color = RegDeepGreen,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (entry.profileName.isNotBlank()) {
                        Surface(color = RegObsColor.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "પ્રોફાઈલ: ${entry.profileName}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RegObsColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            if (entry.gpsLocation.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(Icons.Filled.LocationOn, contentDescription = null, tint = RegDeepGreen, modifier = Modifier.size(14.dp))
                    Text(
                        text = entry.gpsLocation,
                        style = RegTabularStyle.copy(fontSize = 11.5.sp),
                        color = Color(0xFF334155)
                    )
                }
            }

            // Compact Age / Sex table
            val nonZeroRows = entry.ageMatrix.filter { it.rowTotal > 0 }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .border(0.8.dp, RegRoyalGold.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RegDeepGreen)
                        .padding(horizontal = 8.dp, vertical = 5.dp)
                ) {
                    Text("વય (વર્ષ)", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = RegRoyalGoldSoft, modifier = Modifier.weight(1.3f))
                    Text("નર", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                    Text("માદા", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                    Text("અજાણ્યું", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.95f))
                    Text("કુલ", fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = RegRoyalGoldSoft, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                }
                nonZeroRows.forEachIndexed { idx, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (idx % 2 == 0) Color.White else RegCreamWhite.copy(alpha = 0.6f))
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(row.ageLabel, fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = RegDeepGreen, modifier = Modifier.weight(1.3f))
                        Text(row.male.toString(), style = RegTabularStyle.copy(fontSize = 11.sp), textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                        Text(row.female.toString(), style = RegTabularStyle.copy(fontSize = 11.sp), textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                        Text(row.unknown.toString(), style = RegTabularStyle.copy(fontSize = 11.sp), textAlign = TextAlign.Center, modifier = Modifier.weight(0.95f))
                        Text(row.rowTotal.toString(), style = RegTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), color = RegObsColor, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RegCreamWhite)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text("કુલ સંખ્યા", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RegDeepGreen, modifier = Modifier.weight(1.3f))
                    Text(entry.totalMale.toString(), style = RegTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                    Text(entry.totalFemale.toString(), style = RegTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, modifier = Modifier.weight(0.8f))
                    Text(entry.totalUnknown.toString(), style = RegTabularStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold), textAlign = TextAlign.Center, modifier = Modifier.weight(0.95f))
                    Text(entry.totalCount.toString(), style = RegTabularStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold), color = RegDeepGreen, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                }
            }

            if (entry.description.isNotBlank()) {
                Text(
                    text = entry.description,
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    color = Color(0xFF334155)
                )
            }

            if (entry.photoPath.isNotBlank() && File(entry.photoPath).exists()) {
                Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))) {
                    PhotoPreviewThumb(entry.photoPath, entry.species)
                }
            }

            HorizontalDivider(color = Color(0xFFE2E8F0))

            // 6 Action Icons: Share, PDF, Copy, Edit, Map/View, Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onShare) {
                    Icon(Icons.Filled.Share, contentDescription = "શેર કરો", tint = RegDeepGreen, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onPdf) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = "PDF", tint = RegRescueColor, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onCopy) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "કોપી કરો", tint = RegMaraanColor, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "એડિટ કરો", tint = RegObsColor, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = onMapView) {
                    Icon(Icons.Filled.Map, contentDescription = "નકશામાં જુઓ", tint = RegDeepGreen, modifier = Modifier.size(20.dp))
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "ડિલીટ કરો", tint = Color(0xFFB91C1C), modifier = Modifier.size(20.dp))
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = RegCreamWhite,
            title = { Text("નોંધ ડિલીટ કરવી છે?", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen) },
            text = { Text("${entry.species} (${entry.date}) ની અવલોકન નોંધ કાયમ માટે દૂર થશે.", fontFamily = GujaratiFontFamily) },
            confirmButton = {
                Button(
                    onClick = { confirmDelete = false; onDelete() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ડિલીટ", fontFamily = GujaratiFontFamily, color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = RegDeepGreen)
                }
            }
        )
    }
}

@Composable
private fun WildlifeObsFormScreen(
    initial: WildlifeObservationEntry?,
    session: OfficerSession,
    profiles: List<WildlifeProfileEntry>,
    customOptions: Map<String, List<String>>,
    onAddOption: (String, String) -> Unit,
    onCancel: () -> Unit,
    onSave: (WildlifeObservationEntry) -> Unit
) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(initial?.date?.ifBlank { DateTimeHelper.todayIso() } ?: DateTimeHelper.todayIso()) }
    var time by remember { mutableStateOf(initial?.time?.ifBlank { DateTimeHelper.currentTime() } ?: DateTimeHelper.currentTime()) }
    val weekday = remember(date) { RegisterHelpers.gujaratiWeekday(date).ifBlank { initial?.weekday.orEmpty() } }
    var range by remember { mutableStateOf(initial?.range ?: "ડુંગર દક્ષિણ રેંજ") }
    var round by remember { mutableStateOf(initial?.round ?: "ખોડિયાર રાઉન્ડ") }
    var beat by remember { mutableStateOf(initial?.beat?.ifBlank { session.assignedBeat } ?: session.assignedBeat) }
    var area by remember { mutableStateOf(initial?.area.orEmpty()) }
    var behavior by remember { mutableStateOf(initial?.behavior ?: "સામાન્ય હલનચલન") }
    var species by remember { mutableStateOf(initial?.species ?: "એશિયાટીક સિંહ") }
    var selectedProfileId by remember { mutableStateOf(initial?.profileId.orEmpty()) }
    var selectedProfileName by remember { mutableStateOf(initial?.profileName.orEmpty()) }
    var description by remember { mutableStateOf(initial?.description.orEmpty()) }
    var gpsLocation by remember { mutableStateOf(initial?.gpsLocation.orEmpty()) }
    var photoPath by remember { mutableStateOf(initial?.photoPath.orEmpty()) }

    val ageMatrix = remember {
        val base = initial?.ageMatrix ?: OBS_AGE_BUCKETS.map { AgeSexRow(it) }
        mutableStateListOf<AgeSexRow>().apply { addAll(base) }
    }

    val totalMale by remember { derivedStateOf { ageMatrix.sumOf { it.male } } }
    val totalFemale by remember { derivedStateOf { ageMatrix.sumOf { it.female } } }
    val totalUnknown by remember { derivedStateOf { ageMatrix.sumOf { it.unknown } } }
    val grandTotal by remember { derivedStateOf { ageMatrix.sumOf { it.rowTotal } } }

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = if (initial == null) "નવું વન્યપ્રાણી અવલોકન" else "અવલોકન સુધારો",
            subtitle = "વય અને જાતિ કોષ્ટક સાથે સત્તાવાર નોંધ",
            accentColor = RegObsColor,
            onBack = onCancel
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RegisterSectionHeader("તારીખ, સમય અને સ્થળ", RegObsColor)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RegisterTextField(
                    label = "તારીખ (yyyy-MM-dd)",
                    value = date,
                    onValueChange = { date = it },
                    modifier = Modifier.weight(1.2f)
                )
                RegisterTextField(
                    label = "સમય",
                    value = time,
                    onValueChange = { time = it },
                    modifier = Modifier.weight(0.9f)
                )
            }
            RegisterTextField(
                label = "વાર (ઓટો-ફિલ)",
                value = weekday,
                onValueChange = {},
                readOnly = true
            )
            RegisterDropdownWithAdd(
                label = "રેંજ",
                selected = range,
                options = RegisterHelpers.DEFAULT_RANGES + customOptions["range"].orEmpty(),
                onSelect = { range = it },
                onAddOption = { onAddOption("range", it) }
            )
            RegisterDropdownWithAdd(
                label = "રાઉન્ડ",
                selected = round,
                options = RegisterHelpers.DEFAULT_ROUNDS + customOptions["round"].orEmpty(),
                onSelect = { round = it },
                onAddOption = { onAddOption("round", it) }
            )
            RegisterDropdownWithAdd(
                label = "બીટ",
                selected = beat,
                options = RegisterHelpers.DEFAULT_BEATS + customOptions["beat"].orEmpty(),
                onSelect = { beat = it },
                onAddOption = { onAddOption("beat", it) }
            )
            RegisterTextField(label = "વિસ્તાર / લોકેશન", value = area, onValueChange = { area = it })

            RegisterSectionHeader("પ્રજાતિ, વર્તન અને પ્રોફાઈલ", RegObsColor)
            RegisterDropdownWithAdd(
                label = "વર્તન (Behavior)",
                selected = behavior,
                options = RegisterHelpers.DEFAULT_BEHAVIORS + customOptions["behavior"].orEmpty(),
                onSelect = { behavior = it },
                onAddOption = { onAddOption("behavior", it) }
            )
            RegisterDropdownWithAdd(
                label = "પ્રજાતિ (Species)",
                selected = species,
                options = RegisterHelpers.DEFAULT_SPECIES + customOptions["species"].orEmpty(),
                onSelect = { species = it },
                onAddOption = { onAddOption("species", it) }
            )

            // Optional wildlife profile selector
            val profileOptions = listOf("કોઈ નહીં") + profiles.map { "${it.nameOrId} (${it.speciesType})" }
            val currentProfileLabel = if (selectedProfileId.isBlank()) "કોઈ નહીં" else {
                profiles.firstOrNull { it.id == selectedProfileId }?.let { "${it.nameOrId} (${it.speciesType})" } ?: selectedProfileName
            }
            RegisterDropdownWithAdd(
                label = "વન્યપ્રાણી પ્રોફાઈલ સિલેક્ટ કરો",
                selected = currentProfileLabel,
                options = profileOptions,
                onSelect = { picked ->
                    if (picked == "કોઈ નહીં") {
                        selectedProfileId = ""
                        selectedProfileName = ""
                    } else {
                        val matched = profiles.firstOrNull { "${it.nameOrId} (${it.speciesType})" == picked }
                        selectedProfileId = matched?.id.orEmpty()
                        selectedProfileName = matched?.nameOrId.orEmpty()
                    }
                }
            )

            RegisterTextField(
                label = "અવલોકન વિગત / નોંધ",
                value = description,
                onValueChange = { description = it },
                singleLine = false,
                minLines = 2
            )

            RegisterGpsField(value = gpsLocation, onValueChange = { gpsLocation = it })
            RegisterPhotoField(
                label = "અવલોકન ફોટો",
                photoPath = photoPath,
                subFolder = "wildlife_obs",
                onPhotoSelected = { photoPath = it }
            )

            RegisterSectionHeader("વય અને જાતિ કોષ્ટક (6×3)", RegObsColor)
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.2.dp, RegRoyalGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(RegObsColor)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("વય (વર્ષ)", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = RegRoyalGoldSoft, modifier = Modifier.weight(1.2f))
                        Text("નર", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text("માદા", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text("અજાણ્યું", fontFamily = GujaratiFontFamily, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(1.0f))
                    }
                    ageMatrix.forEachIndexed { idx, row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (idx % 2 == 0) Color.White else RegCreamWhite.copy(alpha = 0.55f))
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = row.ageLabel,
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = RegDeepGreen,
                                modifier = Modifier.weight(1.2f)
                            )
                            MatrixNumberCell(
                                value = row.male,
                                onChange = { ageMatrix[idx] = row.copy(male = it) },
                                modifier = Modifier.weight(0.9f)
                            )
                            MatrixNumberCell(
                                value = row.female,
                                onChange = { ageMatrix[idx] = row.copy(female = it) },
                                modifier = Modifier.weight(0.9f)
                            )
                            MatrixNumberCell(
                                value = row.unknown,
                                onChange = { ageMatrix[idx] = row.copy(unknown = it) },
                                modifier = Modifier.weight(1.0f)
                            )
                        }
                        if (idx < ageMatrix.lastIndex) {
                            HorizontalDivider(color = Color(0xFFE2E8F0))
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(RegDeepGreen)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "કુલ સંખ્યા",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = RegRoyalGoldSoft,
                            modifier = Modifier.weight(1.2f)
                        )
                        Text(totalMale.toString(), style = RegTabularStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text(totalFemale.toString(), style = RegTabularStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold), color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.weight(0.9f))
                        Text("$totalUnknown  ($grandTotal)", style = RegTabularStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold), color = RegRoyalGoldSoft, textAlign = TextAlign.Center, modifier = Modifier.weight(1.0f))
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
        }

        RegisterFormFooter(
            saveLabel = "સેવ કરો",
            accentColor = RegObsColor,
            onCancel = onCancel,
            onSave = {
                if (species.isBlank()) {
                    Toast.makeText(context, "કૃપા કરીને પ્રજાતિ પસંદ કરો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                onSave(
                    (initial ?: WildlifeObservationEntry()).copy(
                        date = date.trim(),
                        time = time.trim(),
                        weekday = weekday,
                        range = range,
                        round = round,
                        beat = beat,
                        area = area.trim(),
                        behavior = behavior,
                        species = species,
                        profileId = selectedProfileId,
                        profileName = selectedProfileName,
                        description = description.trim(),
                        gpsLocation = gpsLocation.trim(),
                        photoPath = photoPath,
                        ageMatrix = ageMatrix.toList(),
                        createdBy = initial?.createdBy?.ifBlank { session.displayName } ?: session.displayName
                    )
                )
            }
        )
    }
}

@Composable
private fun MatrixNumberCell(
    value: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 42.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(RegBgLight)
            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        BasicTextField(
            value = if (value == 0) "" else value.toString(),
            onValueChange = { raw ->
                val digits = raw.filter { it.isDigit() }.take(4)
                onChange(digits.toIntOrNull() ?: 0)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            textStyle = RegTabularStyle.copy(
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = RegDeepGreen,
                textAlign = TextAlign.Center
            ),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                    if (value == 0) {
                        Text("0", style = RegTabularStyle.copy(fontSize = 13.sp, color = Color(0xFF94A3B8)))
                    }
                    inner()
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun WildlifeProfileListScreen(
    profiles: List<WildlifeProfileEntry>,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (WildlifeProfileEntry) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = "વન્યપ્રાણી પ્રોફાઈલ",
            subtitle = "વ્યક્તિગત ઓળખ, માઈક્રોચિપ અને ઈતિહાસ",
            accentColor = RegObsColor,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                RegisterCounterStrip(
                    stats = listOf("કુલ પ્રોફાઈલ" to profiles.size.toString()),
                    accentColor = RegObsColor,
                    addLabel = "નવી પ્રોફાઈલ",
                    onAddClick = onAdd
                )
            }
            if (profiles.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = Icons.Filled.Pets,
                        title = "કોઈ વન્યપ્રાણી પ્રોફાઈલ નથી",
                        subtitle = "ઓળખાયેલા સિંહ/દીપડા કે અન્ય વન્યપ્રાણીની પ્રોફાઈલ બનાવો.",
                        buttonLabel = "+ નવી પ્રોફાઈલ",
                        onButtonClick = onAdd
                    )
                }
            } else {
                items(profiles, key = { it.id }) { p ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEdit(p) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val thumb = p.photoPaths.firstOrNull { File(it).exists() }
                            if (thumb != null) {
                                Box(modifier = Modifier.size(58.dp).clip(RoundedCornerShape(10.dp))) {
                                    PhotoPreviewThumb(thumb, p.nameOrId)
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(58.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(RegObsColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Filled.Pets, contentDescription = null, tint = RegObsColor)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(p.nameOrId, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = RegDeepGreen)
                                Text(
                                    "${p.speciesType} • ${p.sex}" + if (p.approxAge.isNotBlank()) " • ઉંમર: ${p.approxAge}" else "",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.sp,
                                    color = RegObsColor
                                )
                                if (p.microchipNo.isNotBlank()) {
                                    Text("ચિપ: ${p.microchipNo}", style = RegTabularStyle.copy(fontSize = 11.sp), color = Color(0xFF475569))
                                }
                                if (p.alwaysInGroup) {
                                    Text("ગ્રુપમાં રહે છે: ${p.companions.ifBlank { "હા" }}", fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = RegDeepGreen)
                                }
                            }
                            Icon(Icons.Filled.Edit, contentDescription = "એડિટ કરો", tint = RegObsColor)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WildlifeProfileFormScreen(
    initial: WildlifeProfileEntry?,
    session: OfficerSession,
    customOptions: Map<String, List<String>>,
    onAddOption: (String, String) -> Unit,
    onCancel: () -> Unit,
    onSave: (WildlifeProfileEntry) -> Unit
) {
    val context = LocalContext.current
    var nameOrId by remember { mutableStateOf(initial?.nameOrId.orEmpty()) }
    var speciesType by remember { mutableStateOf(initial?.speciesType ?: "એશિયાટીક સિંહ") }
    var approxAge by remember { mutableStateOf(initial?.approxAge.orEmpty()) }
    var sex by remember { mutableStateOf(initial?.sex ?: "નર") }
    var microchipNo by remember { mutableStateOf(initial?.microchipNo.orEmpty()) }
    var idMarks by remember { mutableStateOf(initial?.idMarks.orEmpty()) }
    var history by remember { mutableStateOf(initial?.history.orEmpty()) }
    var medicalHistory by remember { mutableStateOf(initial?.medicalHistory.orEmpty()) }
    var alwaysInGroup by remember { mutableStateOf(initial?.alwaysInGroup ?: false) }
    var companions by remember { mutableStateOf(initial?.companions.orEmpty()) }
    val photoPaths = remember { mutableStateListOf<String>().apply { addAll(initial?.photoPaths.orEmpty()) } }

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = if (initial == null) "નવી વન્યપ્રાણી પ્રોફાઈલ" else "પ્રોફાઈલ સુધારો",
            subtitle = "વ્યક્તિગત ઓળખ અને મેડિકલ ઈતિહાસ",
            accentColor = RegObsColor,
            onBack = onCancel
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RegisterTextField(label = "નામ અથવા ID (દા.ત. KHO-LION-04)", value = nameOrId, onValueChange = { nameOrId = it })
            RegisterDropdownWithAdd(
                label = "પ્રજાતિ",
                selected = speciesType,
                options = RegisterHelpers.DEFAULT_SPECIES + customOptions["species"].orEmpty(),
                onSelect = { speciesType = it },
                onAddOption = { onAddOption("species", it) }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RegisterTextField(label = "અંદાજિત ઉંમર", value = approxAge, onValueChange = { approxAge = it }, modifier = Modifier.weight(1f))
                RegisterDropdownWithAdd(
                    label = "જાતિ",
                    selected = sex,
                    options = listOf("નર", "માદા", "અજાણ્યું"),
                    onSelect = { sex = it },
                    modifier = Modifier.weight(1f)
                )
            }
            RegisterTextField(label = "માઈક્રોચિપ નંબર", value = microchipNo, onValueChange = { microchipNo = it })
            RegisterTextField(label = "ઓળખ ચિહ્નો (કાન, દાગ, પૂંછડી વગેરે)", value = idMarks, onValueChange = { idMarks = it }, singleLine = false, minLines = 2)
            RegisterTextField(label = "ઈતિહાસ / વિસ્તાર નોંધ", value = history, onValueChange = { history = it }, singleLine = false, minLines = 2)
            RegisterTextField(label = "મેડિકલ ઈતિહાસ / સારવાર", value = medicalHistory, onValueChange = { medicalHistory = it }, singleLine = false, minLines = 2)

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = RegCreamWhite),
                border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.6f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "આ પ્રાણી હંમેશા ગ્રુપમાં જોવા મળે છે?",
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = RegDeepGreen,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = alwaysInGroup,
                            onCheckedChange = { alwaysInGroup = it },
                            colors = SwitchDefaults.colors(checkedTrackColor = RegObsColor)
                        )
                    }
                    if (alwaysInGroup) {
                        RegisterTextField(
                            label = "સાથી પ્રાણીઓની વિગત",
                            value = companions,
                            onValueChange = { companions = it }
                        )
                    }
                }
            }

            RegisterPhotoField(
                label = "પ્રોફાઈલ ફોટો ઉમેરો",
                photoPath = "",
                subFolder = "wildlife_profiles",
                onPhotoSelected = { newPath ->
                    if (newPath.isNotBlank() && !photoPaths.contains(newPath)) photoPaths.add(newPath)
                }
            )
            if (photoPaths.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    photoPaths.forEachIndexed { idx, p ->
                        if (File(p).exists()) {
                            Box(modifier = Modifier.size(78.dp)) {
                                Box(modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))) {
                                    PhotoPreviewThumb(p, "ફોટો ${idx + 1}")
                                }
                                IconButton(
                                    onClick = { photoPaths.remove(p) },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Icon(Icons.Filled.Cancel, contentDescription = "ફોટો દૂર કરો", tint = Color(0xFFB91C1C), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        RegisterFormFooter(
            saveLabel = "સેવ કરો",
            accentColor = RegObsColor,
            onCancel = onCancel,
            onSave = {
                if (nameOrId.isBlank()) {
                    Toast.makeText(context, "કૃપા કરીને પ્રાણીનું નામ અથવા ID લખો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                onSave(
                    (initial ?: WildlifeProfileEntry()).copy(
                        nameOrId = nameOrId.trim(),
                        speciesType = speciesType,
                        approxAge = approxAge.trim(),
                        sex = sex,
                        microchipNo = microchipNo.trim(),
                        idMarks = idMarks.trim(),
                        history = history.trim(),
                        medicalHistory = medicalHistory.trim(),
                        alwaysInGroup = alwaysInGroup,
                        companions = companions.trim(),
                        photoPaths = photoPaths.toList(),
                        createdBy = initial?.createdBy?.ifBlank { session.displayName } ?: session.displayName
                    )
                )
            }
        )
    }
}
