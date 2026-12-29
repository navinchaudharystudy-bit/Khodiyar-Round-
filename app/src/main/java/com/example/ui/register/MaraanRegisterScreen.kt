package com.example.ui.register

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.EmptyFieldState
import com.example.ui.theme.GujaratiFontFamily
import com.example.util.DateTimeHelper

@Composable
fun MaraanRegisterScreen(
    entries: List<MaraanEntry>,
    customOptions: Map<String, List<String>>,
    defaultBeat: String,
    actorName: String,
    onAddOption: (String, String) -> Unit,
    onSave: (MaraanEntry) -> Unit,
    onDelete: (String) -> Unit,
    onOpenMapView: (focusPinId: String?) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<MaraanEntry?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }

    val totalCattle = remember(entries) { entries.sumOf { it.livestockCount } }
    val filtered = remember(entries, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) entries else entries.filter { e ->
            e.applicantName.lowercase().contains(q) ||
                e.village.lowercase().contains(q) ||
                e.livestockType.lowercase().contains(q) ||
                e.predatorSpecies.lowercase().contains(q)
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    RegisterHelpers.writeOfficialRegisterPdf(
                        context = context,
                        outputStream = out,
                        registerTitle = "મારણ રજિસ્ટર (Maraan Register)",
                        subtitle = "કુલ એન્ટ્રી: ${filtered.size} | કુલ માલઢોર: ${filtered.sumOf { it.livestockCount }}",
                        rowsText = filtered.map { e ->
                            "ક્રમ #${e.serialNo}: ${e.applicantName} (${e.village}) — ${e.date}" to
                                "રેંજ/રાઉન્ડ/બીટ: ${e.range} / ${e.round} / ${e.beat} | વિસ્તાર: ${e.area}\nમાલઢોર: ${e.livestockType} (${e.livestockCount}) — ${e.livestockDetails}\nવન્યપ્રાણી: ${e.predatorSpecies} | સમય: ${e.time} | GPS: ${e.gpsLocation.ifBlank { "N/A" }}"
                        }
                    )
                }
            }.onSuccess { Toast.makeText(context, "PDF રિપોર્ટ સેવ થઈ ગયો ✓", Toast.LENGTH_SHORT).show() }
        }
    }

    val excelLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    RegisterHelpers.writeExcelCsv(
                        outputStream = out,
                        headers = listOf("ક્રમ", "રેંજ", "રાઉન્ડ", "બીટ", "અરજદાર", "ગામ", "વિસ્તાર", "માલઢોર પ્રકાર", "સંખ્યા", "વિગત", "વન્યપ્રાણી", "તારીખ", "સમય", "GPS"),
                        rows = filtered.map {
                            listOf(it.serialNo.toString(), it.range, it.round, it.beat, it.applicantName, it.village, it.area, it.livestockType, it.livestockCount.toString(), it.livestockDetails, it.predatorSpecies, it.date, it.time, it.gpsLocation)
                        }
                    )
                }
            }.onSuccess { Toast.makeText(context, "Excel (.csv) ફાઈલ સેવ થઈ ગઈ ✓", Toast.LENGTH_SHORT).show() }
        }
    }

    BackHandler { if (showForm) showForm = false else onBack() }

    if (showForm) {
        val nextSerial = (entries.maxOfOrNull { it.serialNo } ?: 0) + 1
        MaraanEntryForm(
            initial = editing,
            nextSerial = nextSerial,
            customOptions = customOptions,
            defaultBeat = defaultBeat,
            actorName = actorName,
            onAddOption = onAddOption,
            onCancel = { showForm = false },
            onSave = { onSave(it); showForm = false }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = "મારણ રજિસ્ટર",
            subtitle = "માલઢોર નુકસાન / મારણ સત્તાવાર નોંધ",
            accentColor = RegMaraanColor,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                RegisterCounterStrip(
                    stats = listOf(
                        "કુલ એન્ટ્રી" to entries.size.toString(),
                        "કુલ માલઢોર" to totalCattle.toString()
                    ),
                    accentColor = RegMaraanColor,
                    onAddClick = { editing = null; showForm = true }
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("અરજદાર, ગામ કે વન્યપ્રાણી શોધો...", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RegMaraanColor) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = RegMaraanColor),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onOpenMapView(null) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RegMaraanColor),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 50.dp).testTag("maraan_map_view_btn")
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = "મેપ વ્યુ", tint = RegMaraanColor)
                    }
                    Button(
                        onClick = { showReportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RegMaraanColor),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Filled.Assessment, contentDescription = "રિપોર્ટ બનાવો", tint = RegRoyalGoldSoft)
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyFieldState(Icons.Filled.Description, "કોઈ મારણ એન્ટ્રી નથી", "નવી મારણ એન્ટ્રી ઉમેરવા '+ નવી એન્ટ્રી' દબાવો.")
                }
            } else {
                items(filtered, key = { it.id }) { e ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, RegMaraanColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("ક્રમ #${e.serialNo} • ${e.applicantName}", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = RegMaraanColor)
                                Text("${e.date} ${e.time}", style = RegTabularStyle.copy(fontSize = 11.sp), color = Color(0xFF64748B))
                            }
                            Text("ગામ: ${e.village} | વિસ્તાર: ${e.area} | ${e.beat}", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = Color(0xFF334155))
                            Text("માલઢોર: ${e.livestockType} (${e.livestockCount}) • દ્વારા: ${e.predatorSpecies}", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = RegMaraanColor)
                            if (e.livestockDetails.isNotBlank()) Text(e.livestockDetails, fontFamily = GujaratiFontFamily, fontSize = 11.5.sp, color = Color(0xFF475569))
                            if (e.gpsLocation.isNotBlank()) Text("GPS: ${e.gpsLocation}", style = RegTabularStyle.copy(fontSize = 11.sp), color = Color(0xFF15803D))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { editing = e; showForm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegMaraanColor)
                                    Spacer(Modifier.width(4.dp))
                                    Text("સુધારો", fontFamily = GujaratiFontFamily, color = RegMaraanColor)
                                }
                                TextButton(onClick = { onDelete(e.id) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFB91C1C))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ડિલીટ", fontFamily = GujaratiFontFamily, color = Color(0xFFB91C1C))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showReportDialog) {
        RegisterReportPickerDialog(
            title = "મારણ રજિસ્ટર રિપોર્ટ",
            onDismiss = { showReportDialog = false },
            onPickPdf = { pdfLauncher.launch("GFD_Maraan_Register_${DateTimeHelper.todayIso()}.pdf") },
            onPickExcel = { excelLauncher.launch("GFD_Maraan_Register_${DateTimeHelper.todayIso()}.csv") }
        )
    }
}

@Composable
private fun MaraanEntryForm(
    initial: MaraanEntry?,
    nextSerial: Int,
    customOptions: Map<String, List<String>>,
    defaultBeat: String,
    actorName: String,
    onAddOption: (String, String) -> Unit,
    onCancel: () -> Unit,
    onSave: (MaraanEntry) -> Unit
) {
    val context = LocalContext.current
    val serial = initial?.serialNo ?: nextSerial
    var range by remember { mutableStateOf(initial?.range ?: "ડુંગર દક્ષિણ રેંજ") }
    var round by remember { mutableStateOf(initial?.round ?: "ખોડિયાર રાઉન્ડ") }
    var beat by remember { mutableStateOf(initial?.beat?.ifBlank { defaultBeat } ?: defaultBeat.ifBlank { "ખોડિયાર બીટ" }) }
    var applicant by remember { mutableStateOf(initial?.applicantName.orEmpty()) }
    var village by remember { mutableStateOf(initial?.village.orEmpty()) }
    var area by remember { mutableStateOf(initial?.area.orEmpty()) }
    var livestockType by remember { mutableStateOf(initial?.livestockType ?: "ગાય") }
    var livestockCount by remember { mutableStateOf((initial?.livestockCount ?: 1).toString()) }
    var livestockDetails by remember { mutableStateOf(initial?.livestockDetails.orEmpty()) }
    var predator by remember { mutableStateOf(initial?.predatorSpecies ?: "એશિયાટીક સિંહ") }
    var date by remember { mutableStateOf(initial?.date?.ifBlank { DateTimeHelper.todayIso() } ?: DateTimeHelper.todayIso()) }
    var time by remember { mutableStateOf(initial?.time?.ifBlank { DateTimeHelper.currentTime() } ?: DateTimeHelper.currentTime()) }
    var gps by remember { mutableStateOf(initial?.gpsLocation.orEmpty()) }

    val livestockOpts = RegisterHelpers.DEFAULT_LIVESTOCK + customOptions["livestock"].orEmpty()
    val predatorOpts = RegisterHelpers.DEFAULT_SPECIES + customOptions["species"].orEmpty()

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = if (initial == null) "નવી મારણ એન્ટ્રી (ક્રમ #$serial)" else "મારણ એન્ટ્રી સુધારો (#$serial)",
            accentColor = RegMaraanColor,
            onBack = onCancel
        )
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RegisterTextField("ક્રમ (ઓટો-નંબર)", serial.toString(), {}, readOnly = true, numeric = true)
            RegisterDropdownWithAdd("રેંજ", range, RegisterHelpers.DEFAULT_RANGES + customOptions["ranges"].orEmpty(), { range = it }, { onAddOption("ranges", it) })
            RegisterDropdownWithAdd("રાઉન્ડ", round, RegisterHelpers.DEFAULT_ROUNDS + customOptions["rounds"].orEmpty(), { round = it }, { onAddOption("rounds", it) })
            RegisterDropdownWithAdd("બીટ", beat, RegisterHelpers.DEFAULT_BEATS + customOptions["beats"].orEmpty(), { beat = it }, { onAddOption("beats", it) })
            RegisterTextField("અરજદારનું નામ", applicant, { applicant = it })
            RegisterTextField("ગામ", village, { village = it })
            RegisterTextField("વિસ્તાર", area, { area = it })
            RegisterDropdownWithAdd("માલઢોરનો પ્રકાર", livestockType, livestockOpts, { livestockType = it }, { onAddOption("livestock", it) })
            RegisterDropdownWithAdd("માલઢોરની સંખ્યા", livestockCount, (1..20).map { it.toString() }, { livestockCount = it })
            RegisterTextField("માલઢોરની વિગત (દા.ત. ગાય-01 ઉં.વ.-5)", livestockDetails, { livestockDetails = it }, singleLine = false, minLines = 2)
            RegisterDropdownWithAdd("કયા વન્યપ્રાણી દ્વારા?", predator, predatorOpts, { predator = it }, { onAddOption("species", it) })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RegisterTextField("તારીખ", date, { date = it }, Modifier.weight(1f), numeric = true)
                RegisterTextField("સમય", time, { time = it }, Modifier.weight(1f), numeric = true)
            }
            RegisterGpsField("GPS સ્થાન", gps, { gps = it })
            Spacer(Modifier.height(16.dp))
        }
        RegisterFormFooter(
            saveLabel = "+ સેવ કરો",
            accentColor = RegMaraanColor,
            onCancel = onCancel,
            onSave = {
                if (applicant.isBlank()) {
                    Toast.makeText(context, "અરજદારનું નામ લખો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                onSave(
                    (initial ?: MaraanEntry()).copy(
                        serialNo = serial, range = range, round = round, beat = beat,
                        applicantName = applicant.trim(), village = village.trim(), area = area.trim(),
                        livestockType = livestockType, livestockCount = livestockCount.toIntOrNull()?.coerceAtLeast(1) ?: 1,
                        livestockDetails = livestockDetails.trim(), predatorSpecies = predator,
                        date = date, time = time, gpsLocation = gps.trim(),
                        createdBy = initial?.createdBy?.ifBlank { actorName } ?: actorName
                    )
                )
            }
        )
    }
}
