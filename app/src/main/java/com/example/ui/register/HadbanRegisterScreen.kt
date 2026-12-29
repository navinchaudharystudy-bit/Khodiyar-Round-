package com.example.ui.register

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.GujaratiFontFamily
import com.example.util.DateTimeHelper
import java.io.File

@Composable
fun HadbanRegisterScreen(
    entries: List<BoundaryPillarEntry>,
    customOptions: Map<String, List<String>>,
    defaultBeat: String,
    actorName: String,
    onAddOption: (String, String) -> Unit,
    onSave: (BoundaryPillarEntry) -> Unit,
    onDelete: (String) -> Unit,
    onOpenMapView: (focusPinId: String?) -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var search by remember { mutableStateOf("") }
    var filterCondition by remember { mutableStateOf<PillarCondition?>(null) }
    var showFilterRow by remember { mutableStateOf(false) }
    var showMapView by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<BoundaryPillarEntry?>(null) }
    var showForm by remember { mutableStateOf(false) }

    val damagedCount = remember(entries) { entries.count { it.condition != PillarCondition.GOOD } }
    val filtered = remember(entries, search, filterCondition) {
        val q = search.trim().lowercase()
        entries.filter { e ->
            if (filterCondition != null && e.condition != filterCondition) return@filter false
            if (q.isBlank()) return@filter true
            e.pillarNumber.lowercase().contains(q) ||
                e.beat.lowercase().contains(q) ||
                e.compartmentNo.lowercase().contains(q) ||
                e.remarks.lowercase().contains(q)
        }
    }

    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    RegisterHelpers.writeOfficialRegisterPdf(
                        context = context,
                        outputStream = out,
                        registerTitle = "હદબાણ રજિસ્ટર (Boundary Pillar Register)",
                        subtitle = "કુલ પિલર: ${filtered.size} | ક્ષતિગ્રસ્ત/ગાયબ: ${filtered.count { it.condition != PillarCondition.GOOD }}",
                        rowsText = filtered.mapIndexed { idx, e ->
                            "${idx + 1}. પિલર નં. ${e.pillarNumber.ifBlank { "-" }} (${e.condition.badgeEmoji} ${e.condition.labelGu})" to
                                "રેંજ: ${e.range} | રાઉન્ડ: ${e.round} | બીટ: ${e.beat} | કંપાર્ટમેન્ટ: ${e.compartmentNo}\nપ્રકાર: ${e.boundaryType} | GPS: ${e.gpsText().ifBlank { "N/A" }}\nનોંધ: ${e.remarks.ifBlank { "-" }}"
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
                        headers = listOf("પિલર નં.", "રેંજ", "રાઉન્ડ", "બીટ", "કંપાર્ટમેન્ટ", "પ્રકાર", "સ્થિતિ", "GPS", "નોંધ"),
                        rows = filtered.map {
                            listOf(it.pillarNumber, it.range, it.round, it.beat, it.compartmentNo, it.boundaryType, it.condition.labelGu, it.gpsText(), it.remarks)
                        }
                    )
                }
            }.onSuccess { Toast.makeText(context, "Excel (.csv) ફાઈલ સેવ થઈ ગઈ ✓", Toast.LENGTH_SHORT).show() }
        }
    }

    BackHandler {
        when {
            showForm -> showForm = false
            showMapView -> showMapView = false
            else -> onBack()
        }
    }

    if (showForm) {
        HadbanEntryForm(
            initial = editingEntry,
            customOptions = customOptions,
            defaultBeat = defaultBeat,
            actorName = actorName,
            onAddOption = onAddOption,
            onCancel = { showForm = false },
            onSave = { entry ->
                onSave(entry)
                showForm = false
            }
        )
        return
    }

    if (showMapView) {
        LaunchedEffect(Unit) {
            showMapView = false
            onOpenMapView(null)
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = "હદબાણ રજિસ્ટર",
            subtitle = "Boundary Pillar Register • સત્તાવાર રેકોર્ડ",
            accentColor = RegHadbanColor,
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
                        "કુલ પિલર રેકોર્ડ" to entries.size.toString(),
                        "ક્ષતિગ્રસ્ત / ગાયબ" to damagedCount.toString()
                    ),
                    accentColor = RegHadbanColor,
                    onAddClick = {
                        editingEntry = null
                        showForm = true
                    }
                )
            }

            item {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("પિલર નં., બીટ કે કંપાર્ટમેન્ટ શોધો...", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = RegHadbanColor) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White,
                        unfocusedContainerColor = Color.White,
                        focusedBorderColor = RegHadbanColor,
                        unfocusedBorderColor = Color(0xFFCBD5E1)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { showFilterRow = !showFilterRow },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RegHadbanColor),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegHadbanColor)
                        Spacer(Modifier.width(4.dp))
                        Text("ફિલ્ટર", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RegHadbanColor)
                    }
                    OutlinedButton(
                        onClick = { onOpenMapView(null) },
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RegHadbanColor),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("hadban_map_view_btn")
                    ) {
                        Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegHadbanColor)
                        Spacer(Modifier.width(4.dp))
                        Text("મેપ વ્યુ", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RegHadbanColor)
                    }
                    Button(
                        onClick = { showReportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RegHadbanColor),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegRoyalGoldSoft)
                        Spacer(Modifier.width(4.dp))
                        Text("રિપોર્ટ", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }

            if (showFilterRow) {
                item {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = filterCondition == null,
                            onClick = { filterCondition = null },
                            label = { Text("બધા", fontFamily = GujaratiFontFamily) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                        PillarCondition.entries.forEach { cond ->
                            FilterChip(
                                selected = filterCondition == cond,
                                onClick = { filterCondition = if (filterCondition == cond) null else cond },
                                label = { Text("${cond.badgeEmoji} ${cond.labelGu}", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = Icons.Filled.LocationOn,
                        title = "કોઈ હદબાણ પિલર રેકોર્ડ નથી",
                        subtitle = "નવો પિલર ઉમેરવા '+ નવી એન્ટ્રી' બટન દબાવો."
                    )
                }
            } else {
                items(filtered, key = { it.id }) { e ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, e.condition.color.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "પિલર નં.: ${e.pillarNumber.ifBlank { "-" }}",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = RegHadbanColor
                                )
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = e.condition.color.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "${e.condition.badgeEmoji} ${e.condition.labelGu}",
                                        fontFamily = GujaratiFontFamily,
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = e.condition.color,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                            Text(
                                text = "${e.beat} • ${e.compartmentNo} • ${e.boundaryType}",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 12.sp,
                                color = Color(0xFF334155)
                            )
                            if (e.gpsText().isNotBlank()) {
                                Text(
                                    text = "GPS: ${e.gpsText()}",
                                    style = RegTabularStyle.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold),
                                    color = Color(0xFF15803D)
                                )
                            }
                            if (e.photoPath.isNotBlank() && File(e.photoPath).exists()) {
                                Box(modifier = Modifier.size(64.dp)) {
                                    PhotoPreviewThumb(e.photoPath, e.pillarNumber)
                                }
                            }
                            if (e.remarks.isNotBlank()) {
                                Text(e.remarks, fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = Color(0xFF475569))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(onClick = { editingEntry = e; showForm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegHadbanColor)
                                    Spacer(Modifier.width(4.dp))
                                    Text("સુધારો", fontFamily = GujaratiFontFamily, color = RegHadbanColor)
                                }
                                if (e.gpsText().isNotBlank()) {
                                    TextButton(onClick = { onOpenMapView("HADBAN_${e.id}") }, modifier = Modifier.heightIn(min = 48.dp)) {
                                        Icon(Icons.Filled.Map, contentDescription = null, modifier = Modifier.size(16.dp), tint = RegHadbanColor)
                                        Spacer(Modifier.width(4.dp))
                                        Text("મેપ", fontFamily = GujaratiFontFamily, color = RegHadbanColor)
                                    }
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
            title = "હદબાણ રજિસ્ટર રિપોર્ટ",
            onDismiss = { showReportDialog = false },
            onPickPdf = { pdfLauncher.launch("GFD_Hadban_Register_${DateTimeHelper.todayIso()}.pdf") },
            onPickExcel = { excelLauncher.launch("GFD_Hadban_Register_${DateTimeHelper.todayIso()}.csv") }
        )
    }
}

@Composable
private fun HadbanEntryForm(
    initial: BoundaryPillarEntry?,
    customOptions: Map<String, List<String>>,
    defaultBeat: String,
    actorName: String,
    onAddOption: (String, String) -> Unit,
    onCancel: () -> Unit,
    onSave: (BoundaryPillarEntry) -> Unit
) {
    val context = LocalContext.current
    var range by remember { mutableStateOf(initial?.range ?: "ડુંગર દક્ષિણ રેંજ") }
    var round by remember { mutableStateOf(initial?.round ?: "ખોડિયાર રાઉન્ડ") }
    var beat by remember { mutableStateOf(initial?.beat?.ifBlank { defaultBeat } ?: defaultBeat.ifBlank { "ખોડિયાર બીટ" }) }
    var compartment by remember { mutableStateOf(initial?.compartmentNo ?: "") }
    var pillarNo by remember { mutableStateOf(initial?.pillarNumber ?: "") }
    var boundaryType by remember { mutableStateOf(initial?.boundaryType ?: "કાયમી પિલર") }
    var condition by remember { mutableStateOf(initial?.condition ?: PillarCondition.GOOD) }
    var gpsText by remember { mutableStateOf(initial?.gpsText().orEmpty()) }
    var lat by remember { mutableStateOf(initial?.latitude) }
    var lng by remember { mutableStateOf(initial?.longitude) }
    var photoPath by remember { mutableStateOf(initial?.photoPath.orEmpty()) }
    var remarks by remember { mutableStateOf(initial?.remarks.orEmpty()) }

    val compOpts = RegisterHelpers.DEFAULT_COMPARTMENTS + customOptions["compartments"].orEmpty()
    val bTypeOpts = RegisterHelpers.DEFAULT_BOUNDARY_TYPES + customOptions["boundary_types"].orEmpty()

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = if (initial == null) "નવી હદબાણ એન્ટ્રી" else "હદબાણ એન્ટ્રી સુધારો",
            accentColor = RegHadbanColor,
            onBack = onCancel
        )
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RegisterSectionHeader("૧. હદબાણ વિગત")
            RegisterDropdownWithAdd("રેંજ (Range)", range, RegisterHelpers.DEFAULT_RANGES + customOptions["ranges"].orEmpty(), { range = it }, { onAddOption("ranges", it) })
            RegisterDropdownWithAdd("રાઉન્ડ (Round)", round, RegisterHelpers.DEFAULT_ROUNDS + customOptions["rounds"].orEmpty(), { round = it }, { onAddOption("rounds", it) })
            RegisterDropdownWithAdd("બીટ (Beat)", beat, RegisterHelpers.DEFAULT_BEATS + customOptions["beats"].orEmpty(), { beat = it }, { onAddOption("beats", it) })
            RegisterDropdownWithAdd("કંપાર્ટમેન્ટ નં. / સર્વે નં.", compartment, compOpts, { compartment = it }, { onAddOption("compartments", it) })
            RegisterTextField("પિલર નંબર", pillarNo, { pillarNo = it }, numeric = false, placeholder = "દા.ત. BP-104")
            RegisterDropdownWithAdd("હદબાણનો પ્રકાર", boundaryType, bTypeOpts, { boundaryType = it }, { onAddOption("boundary_types", it) })

            RegisterSectionHeader("૨. પિલરની વર્તમાન સ્થિતિ")
            PillarCondition.entries.forEach { cond ->
                Surface(
                    onClick = { condition = cond },
                    shape = RoundedCornerShape(10.dp),
                    color = if (condition == cond) cond.color.copy(alpha = 0.14f) else Color.White,
                    border = BorderStroke(1.dp, if (condition == cond) cond.color else Color(0xFFCBD5E1)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = condition == cond, onClick = { condition = cond })
                        Text("${cond.badgeEmoji} ${cond.labelGu}", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold, color = RegHadbanColor)
                    }
                }
            }

            RegisterSectionHeader("૩. પિલર GPS લોકેશન")
            RegisterGpsField("GPS લોકેશન", gpsText, { txt ->
                gpsText = txt
                val pts = txt.split(",").mapNotNull { it.trim().toDoubleOrNull() }
                if (pts.size >= 2) { lat = pts[0]; lng = pts[1] }
            }) { la, ln -> lat = la; lng = ln }

            RegisterSectionHeader("૪. પિલર ફોટોગ્રાફ")
            RegisterPhotoField("ફોટો (કેમેરા / ગેલેરી)", photoPath, "hadban") { photoPath = it }

            RegisterSectionHeader("૫. નોંધ / રીમાર્ક્સ")
            RegisterTextField("નોંધ / રીમાર્ક્સ", remarks, { remarks = it }, singleLine = false, minLines = 2)
            Spacer(Modifier.height(16.dp))
        }
        RegisterFormFooter(
            accentColor = RegHadbanColor,
            onCancel = onCancel,
            onSave = {
                if (pillarNo.isBlank()) {
                    Toast.makeText(context, "કૃપા કરીને પિલર નંબર લખો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                onSave(
                    (initial ?: BoundaryPillarEntry()).copy(
                        range = range, round = round, beat = beat,
                        compartmentNo = compartment, pillarNumber = pillarNo.trim(),
                        boundaryType = boundaryType, condition = condition,
                        latitude = lat, longitude = lng, photoPath = photoPath,
                        remarks = remarks.trim(), createdBy = initial?.createdBy?.ifBlank { actorName } ?: actorName
                    )
                )
            }
        )
    }
}
