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
fun RescueRegisterScreen(
    entries: List<RescueEntry>,
    customOptions: Map<String, List<String>>,
    defaultBeat: String,
    actorName: String,
    onAddOption: (String, String) -> Unit,
    onSave: (RescueEntry) -> Unit,
    onDelete: (String) -> Unit,
    onOpenMapView: (focusPinId: String?) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<RescueEntry?>(null) }
    var showReportDialog by remember { mutableStateOf(false) }

    val filtered = remember(entries, search) {
        val q = search.trim().lowercase()
        if (q.isBlank()) entries else entries.filter { e ->
            e.species.lowercase().contains(q) ||
                e.captureLocation.lowercase().contains(q) ||
                e.beat.lowercase().contains(q) ||
                e.staffInvolved.lowercase().contains(q)
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    RegisterHelpers.writeOfficialRegisterPdf(
                        context = context,
                        outputStream = out,
                        registerTitle = "વન્યપ્રાણી રેસ્ક્યુ રજિસ્ટર",
                        subtitle = "કુલ રેસ્ક્યુ એન્ટ્રી: ${filtered.size}",
                        rowsText = filtered.mapIndexed { idx, e ->
                            "${idx + 1}. ${e.species} (${e.totalAnimals}) — ${e.date} ${e.time}" to
                                "પકડ સ્થળ: ${e.captureLocation} (${e.beat}) | GPS: ${e.captureGps.ifBlank { "N/A" }}\nકારણ: ${e.captureReason} | પદ્ધતિ: ${e.captureMethod}\nસ્ટાફ: ${e.staffInvolved} | વાહન: ${e.vehicleNumber}\nછોડ્યા સ્થળ: ${e.releaseLocation} (${e.releaseDate} ${e.releaseTime}) | GPS: ${e.releaseGps.ifBlank { "N/A" }}"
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
                        headers = listOf("તારીખ", "સમય", "બીટ", "વન્યપ્રાણી", "સંખ્યા", "પકડ સ્થળ", "GPS", "કારણ", "સ્ટાફ", "વાહન", "છોડ્યા તારીખ", "છોડ્યા સ્થળ", "છોડ્યા GPS"),
                        rows = filtered.map {
                            listOf(it.date, it.time, it.beat, it.species, it.totalAnimals.toString(), it.captureLocation, it.captureGps, it.captureReason, it.staffInvolved, it.vehicleNumber, it.releaseDate, it.releaseLocation, it.releaseGps)
                        }
                    )
                }
            }.onSuccess { Toast.makeText(context, "Excel (.csv) ફાઈલ સેવ થઈ ગઈ ✓", Toast.LENGTH_SHORT).show() }
        }
    }

    BackHandler { if (showForm) showForm = false else onBack() }

    if (showForm) {
        RescueEntryForm(
            initial = editing,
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
            title = "વન્યપ્રાણી રેસ્ક્યુ રજિસ્ટર",
            subtitle = "પકડ & છોડવાની સંપૂર્ણ વિગત",
            accentColor = RegRescueColor,
            onBack = onBack
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                RegisterCounterStrip(
                    stats = listOf("કુલ એન્ટ્રી" to entries.size.toString()),
                    accentColor = RegRescueColor,
                    onAddClick = { editing = null; showForm = true }
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("વન્યપ્રાણી, સ્થળ કે સ્ટાફ શોધો...", fontFamily = GujaratiFontFamily, fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RegRescueColor) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White, focusedBorderColor = RegRescueColor),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { onOpenMapView(null) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, RegRescueColor),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        modifier = Modifier.heightIn(min = 50.dp).testTag("rescue_map_view_btn")
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = "મેપ વ્યુ", tint = RegRescueColor)
                    }
                    Button(
                        onClick = { showReportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RegRescueColor),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Filled.Assessment, contentDescription = "રિપોર્ટ બનાવો", tint = RegRoyalGoldSoft)
                    }
                }
            }
            if (filtered.isEmpty()) {
                item {
                    EmptyFieldState(Icons.Filled.MedicalServices, "કોઈ રેસ્ક્યુ એન્ટ્રી નથી", "નવો રેસ્ક્યુ રેકોર્ડ ઉમેરવા '+ નવી એન્ટ્રી' દબાવો.")
                }
            } else {
                items(filtered, key = { it.id }) { e ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, RegRescueColor.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${e.species} (${e.totalAnimals})", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = RegRescueColor)
                                Text("${e.date} • ${e.time}", style = RegTabularStyle.copy(fontSize = 11.sp), color = Color(0xFF64748B))
                            }
                            Text("પકડ: ${e.captureLocation} • ${e.beat}", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = Color(0xFF334155))
                            if (e.releaseLocation.isNotBlank()) {
                                Text("છોડ્યા: ${e.releaseLocation} (${e.releaseDate})", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = Color(0xFF15803D))
                            }
                            e.animalRows.forEach { row ->
                                if (row.microchipNo.isNotBlank() || row.ageYears.isNotBlank()) {
                                    Text(
                                        "• ${row.sex} (${row.count}) | ઉં.વ.: ${row.ageYears.ifBlank { "-" }} | ચિપ: ${row.microchipNo.ifBlank { "-" }}",
                                        style = RegTabularStyle.copy(fontSize = 11.sp),
                                        color = Color(0xFF475569)
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { editing = e; showForm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegRescueColor)
                                    Spacer(Modifier.width(4.dp))
                                    Text("સુધારો", fontFamily = GujaratiFontFamily, color = RegRescueColor)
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
            title = "રેસ્ક્યુ રજિસ્ટર રિપોર્ટ",
            onDismiss = { showReportDialog = false },
            onPickPdf = { pdfLauncher.launch("GFD_Rescue_Register_${DateTimeHelper.todayIso()}.pdf") },
            onPickExcel = { excelLauncher.launch("GFD_Rescue_Register_${DateTimeHelper.todayIso()}.csv") }
        )
    }
}

@Composable
private fun RescueEntryForm(
    initial: RescueEntry?,
    customOptions: Map<String, List<String>>,
    defaultBeat: String,
    actorName: String,
    onAddOption: (String, String) -> Unit,
    onCancel: () -> Unit,
    onSave: (RescueEntry) -> Unit
) {
    val context = LocalContext.current
    var date by remember { mutableStateOf(initial?.date?.ifBlank { DateTimeHelper.todayIso() } ?: DateTimeHelper.todayIso()) }
    var time by remember { mutableStateOf(initial?.time?.ifBlank { DateTimeHelper.currentTime() } ?: DateTimeHelper.currentTime()) }
    var range by remember { mutableStateOf(initial?.range ?: "ડુંગર દક્ષિણ રેંજ") }
    var round by remember { mutableStateOf(initial?.round ?: "ખોડિયાર રાઉન્ડ") }
    var beat by remember { mutableStateOf(initial?.beat?.ifBlank { defaultBeat } ?: defaultBeat.ifBlank { "ખોડિયાર બીટ" }) }
    var captureLoc by remember { mutableStateOf(initial?.captureLocation.orEmpty()) }
    var species by remember { mutableStateOf(initial?.species ?: "એશિયાટીક સિંહ") }
    var animalRows by remember { mutableStateOf(initial?.animalRows ?: listOf(RescueAnimalRow())) }
    var reason by remember { mutableStateOf(initial?.captureReason.orEmpty()) }
    var captureGps by remember { mutableStateOf(initial?.captureGps.orEmpty()) }
    var method by remember { mutableStateOf(initial?.captureMethod.orEmpty()) }
    var staff by remember { mutableStateOf(initial?.staffInvolved ?: actorName) }
    var vehicle by remember { mutableStateOf(initial?.vehicleNumber.orEmpty()) }
    var actionAfter by remember { mutableStateOf(initial?.actionAfterCapture.orEmpty()) }
    var medical by remember { mutableStateOf(initial?.medicalDetails.orEmpty()) }
    var relDate by remember { mutableStateOf(initial?.releaseDate.orEmpty()) }
    var relTime by remember { mutableStateOf(initial?.releaseTime.orEmpty()) }
    var relLoc by remember { mutableStateOf(initial?.releaseLocation.orEmpty()) }
    var relGps by remember { mutableStateOf(initial?.releaseGps.orEmpty()) }

    val speciesOpts = RegisterHelpers.DEFAULT_SPECIES + customOptions["species"].orEmpty()

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = if (initial == null) "નવી રેસ્ક્યુ એન્ટ્રી" else "રેસ્ક્યુ એન્ટ્રી સુધારો",
            accentColor = RegRescueColor,
            onBack = onCancel
        )
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RegisterSectionHeader("ભાગ-1: વન્યપ્રાણી પકડ્યાની વિગત", RegRescueColor)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RegisterTextField("તારીખ", date, { date = it }, Modifier.weight(1f), numeric = true)
                RegisterTextField("સમય", time, { time = it }, Modifier.weight(1f), numeric = true)
            }
            RegisterDropdownWithAdd("રેંજ", range, RegisterHelpers.DEFAULT_RANGES + customOptions["ranges"].orEmpty(), { range = it }, { onAddOption("ranges", it) })
            RegisterDropdownWithAdd("રાઉન્ડ", round, RegisterHelpers.DEFAULT_ROUNDS + customOptions["rounds"].orEmpty(), { round = it }, { onAddOption("rounds", it) })
            RegisterDropdownWithAdd("બીટ", beat, RegisterHelpers.DEFAULT_BEATS + customOptions["beats"].orEmpty(), { beat = it }, { onAddOption("beats", it) })
            RegisterTextField("પકડ્યાનું સ્થળ", captureLoc, { captureLoc = it })
            RegisterDropdownWithAdd("વન્યપ્રાણી", species, speciesOpts, { species = it }, { onAddOption("species", it) })

            RegisterSectionHeader("વન્યપ્રાણીની મલ્ટીપલ એન્ટ્રી (Dynamic Rows)", RegRescueColor)
            animalRows.forEachIndexed { idx, row ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = RegCreamWhite),
                    border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.6f))
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("વન્યપ્રાણી #${idx + 1}", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = RegRescueColor)
                            if (animalRows.size > 1) {
                                IconButton(onClick = { animalRows = animalRows.filterIndexed { i, _ -> i != idx } }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "રો કાઢી નાખો", tint = Color(0xFFB91C1C))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.weight(1f)) {
                                RegisterDropdownWithAdd("જાતિ", row.sex, listOf("નર", "માદા", "અજાણ્યું"), { s ->
                                    animalRows = animalRows.mapIndexed { i, r -> if (i == idx) r.copy(sex = s) else r }
                                })
                            }
                            RegisterTextField("સંખ્યા", row.count.toString(), { c ->
                                val n = c.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                animalRows = animalRows.mapIndexed { i, r -> if (i == idx) r.copy(count = n) else r }
                            }, Modifier.weight(0.7f), numeric = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RegisterTextField("ઉં.વ.", row.ageYears, { a ->
                                animalRows = animalRows.mapIndexed { i, r -> if (i == idx) r.copy(ageYears = a) else r }
                            }, Modifier.weight(0.7f), numeric = true)
                            RegisterTextField("માઈક્રોચીપ નં.", row.microchipNo, { m ->
                                animalRows = animalRows.mapIndexed { i, r -> if (i == idx) r.copy(microchipNo = m) else r }
                            }, Modifier.weight(1.3f), numeric = true)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = { animalRows = animalRows + RescueAnimalRow() },
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, RegRescueColor),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = RegRescueColor)
                Spacer(Modifier.width(6.dp))
                Text("નવી રો ઉમેરો (+)", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegRescueColor)
            }

            RegisterTextField("પકડવાનું કારણ", reason, { reason = it })
            RegisterGpsField("GPS (પકડ સ્થળ)", captureGps, { captureGps = it })
            RegisterTextField("પકડવાની પદ્ધતિ", method, { method = it })
            RegisterTextField("જોડાયેલ સ્ટાફ", staff, { staff = it })
            RegisterTextField("વપરાયેલ વાહન નં.", vehicle, { vehicle = it })
            RegisterTextField("પકડ્યા બાદ શું કામગીરી કરી?", actionAfter, { actionAfter = it }, singleLine = false, minLines = 2)
            RegisterTextField("તબીબી વિગત (દવા, ઈજા વગેરે)", medical, { medical = it }, singleLine = false, minLines = 2)

            RegisterSectionHeader("ભાગ-2: વન્યપ્રાણી છોડ્યાની વિગત", RegDeepGreen)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RegisterTextField("છોડ્યાની તારીખ", relDate, { relDate = it }, Modifier.weight(1f), numeric = true)
                RegisterTextField("છોડ્યાનો સમય", relTime, { relTime = it }, Modifier.weight(1f), numeric = true)
            }
            RegisterTextField("છોડ્યાનું સ્થળ", relLoc, { relLoc = it })
            RegisterGpsField("છોડ્યાના સ્થળના GPS", relGps, { relGps = it })
            Spacer(Modifier.height(16.dp))
        }
        RegisterFormFooter(
            saveLabel = "+ સેવ કરો",
            accentColor = RegRescueColor,
            onCancel = onCancel,
            onSave = {
                if (captureLoc.isBlank()) {
                    Toast.makeText(context, "પકડ્યાનું સ્થળ લખો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                onSave(
                    (initial ?: RescueEntry()).copy(
                        date = date, time = time, range = range, round = round, beat = beat,
                        captureLocation = captureLoc.trim(), species = species, animalRows = animalRows,
                        captureReason = reason.trim(), captureGps = captureGps.trim(),
                        captureMethod = method.trim(), staffInvolved = staff.trim(),
                        vehicleNumber = vehicle.trim(), actionAfterCapture = actionAfter.trim(),
                        medicalDetails = medical.trim(), releaseDate = relDate.trim(),
                        releaseTime = relTime.trim(), releaseLocation = relLoc.trim(),
                        releaseGps = relGps.trim(), createdBy = initial?.createdBy?.ifBlank { actorName } ?: actorName
                    )
                )
            }
        )
    }
}
