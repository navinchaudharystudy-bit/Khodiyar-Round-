package com.example.ui.register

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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.OfficerSession
import com.example.ui.components.EmptyFieldState
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.GujaratiFontFamily
import com.example.util.DateTimeHelper
import java.io.File

private val CUSTOM_PALETTE_HEX = listOf(
    0xFF0B3624L,
    0xFF881337L,
    0xFF0F4C5CL,
    0xFFB45309L,
    0xFF1E3A8AL,
    0xFF4C1D95L
)

private val CUSTOM_ICON_KEYS = listOf("LIST", "TREE", "WATER", "ALERT", "SHIELD", "PETS")

fun registerIconForKey(key: String): ImageVector = when (key) {
    "TREE" -> Icons.Filled.Park
    "WATER" -> Icons.Filled.WaterDrop
    "ALERT" -> Icons.Filled.Warning
    "SHIELD" -> Icons.Filled.Shield
    "PETS" -> Icons.Filled.Pets
    else -> Icons.Filled.Assignment
}

@Composable
fun CustomRegisterBuilderScreen(
    session: OfficerSession,
    onCancel: () -> Unit,
    onCreate: (CustomRegisterDef) -> Unit
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var colorHex by remember { mutableStateOf(CUSTOM_PALETTE_HEX.first()) }
    var iconKey by remember { mutableStateOf(CUSTOM_ICON_KEYS.first()) }
    val fields = remember { mutableStateListOf<CustomRegisterField>() }

    var showAddFieldDialog by remember { mutableStateOf(false) }

    BackHandler { onCancel() }

    val accent = Color(colorHex)

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = "નવું રજિસ્ટર બનાવો",
            subtitle = "તમારી જરૂરિયાત મુજબ કસ્ટમ ફિલ્ડ ઉમેરો",
            accentColor = accent,
            onBack = onCancel
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RegisterTextField(
                label = "રજિસ્ટરનું નામ (દા.ત. વૃક્ષારોપણ રજિસ્ટર)",
                value = name,
                onValueChange = { name = it }
            )

            RegisterSectionHeader("રંગ પસંદ કરો", accent)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CUSTOM_PALETTE_HEX.forEach { hex ->
                    val selected = hex == colorHex
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) RegRoyalGold else Color.White,
                                shape = CircleShape
                            )
                            .clickable { colorHex = hex }
                    ) {
                        if (selected) {
                            Icon(Icons.Filled.Check, contentDescription = "પસંદ કરેલ રંગ", tint = RegRoyalGoldSoft)
                        }
                    }
                }
            }

            RegisterSectionHeader("આઈકન પસંદ કરો", accent)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CUSTOM_ICON_KEYS.forEach { key ->
                    val selected = key == iconKey
                    Surface(
                        onClick = { iconKey = key },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accent else Color.White,
                        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) RegRoyalGold else Color(0xFFCBD5E1)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = registerIconForKey(key),
                                contentDescription = key,
                                tint = if (selected) RegRoyalGoldSoft else accent
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                RegisterSectionHeader("રજિસ્ટરના ફિલ્ડ (${fields.size})", accent)
                Button(
                    onClick = { showAddFieldDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = RegRoyalGoldSoft, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("નવું ફીલ્ડ ઉમેરો", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
            }

            if (fields.isEmpty()) {
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = RegCreamWhite),
                    border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "ઉપરના '+ નવું ફીલ્ડ ઉમેરો' બટનથી Text, Number, Date/Time, Dropdown, GPS, Photo અથવા Yes/No ફીલ્ડ ઉમેરો.",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 12.5.sp,
                        color = RegDeepGreen,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                fields.forEachIndexed { idx, field ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${idx + 1}. ${field.label}",
                                    fontFamily = GujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.5.sp,
                                    color = RegDeepGreen
                                )
                                Text(
                                    text = field.type.labelGu + if (field.dropdownOptions.isNotEmpty()) " • ${field.dropdownOptions.joinToString(", ")}" else "",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 11.5.sp,
                                    color = Color(0xFF475569)
                                )
                            }
                            IconButton(onClick = { fields.removeAt(idx) }) {
                                Icon(Icons.Filled.Delete, contentDescription = "ફીલ્ડ દૂર કરો", tint = Color(0xFFB91C1C))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }

        RegisterFormFooter(
            saveLabel = "રજિસ્ટર બનાવો",
            accentColor = accent,
            onCancel = onCancel,
            onSave = {
                val cleanName = name.trim()
                if (cleanName.isBlank()) {
                    Toast.makeText(context, "કૃપા કરીને રજિસ્ટરનું નામ લખો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                if (fields.isEmpty()) {
                    Toast.makeText(context, "ઓછામાં ઓછું એક ફીલ્ડ ઉમેરો.", Toast.LENGTH_SHORT).show()
                    return@RegisterFormFooter
                }
                onCreate(
                    CustomRegisterDef(
                        name = cleanName,
                        colorHex = colorHex,
                        iconKey = iconKey,
                        fields = fields.toList(),
                        createdBy = session.displayName
                    )
                )
            }
        )
    }

    if (showAddFieldDialog) {
        var fLabel by remember { mutableStateOf("") }
        var fType by remember { mutableStateOf(CustomFieldType.TEXT) }
        var fOptionsRaw by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddFieldDialog = false },
            containerColor = RegCreamWhite,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text("નવું ફીલ્ડ ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RegisterTextField(label = "ફીલ્ડનું નામ", value = fLabel, onValueChange = { fLabel = it })
                    RegisterDropdownWithAdd(
                        label = "ફીલ્ડનો પ્રકાર",
                        selected = fType.labelGu,
                        options = CustomFieldType.entries.map { it.labelGu },
                        onSelect = { lbl ->
                            fType = CustomFieldType.entries.firstOrNull { it.labelGu == lbl } ?: CustomFieldType.TEXT
                        }
                    )
                    if (fType == CustomFieldType.DROPDOWN) {
                        RegisterTextField(
                            label = "વિકલ્પો (અલ્પવિરામથી અલગ લખો)",
                            value = fOptionsRaw,
                            onValueChange = { fOptionsRaw = it },
                            placeholder = "હા, ના, અન્ય",
                            singleLine = false,
                            minLines = 2
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val lbl = fLabel.trim()
                        if (lbl.isBlank()) {
                            Toast.makeText(context, "ફીલ્ડનું નામ લખો.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val opts = if (fType == CustomFieldType.DROPDOWN) {
                            fOptionsRaw.split(",").map { it.trim() }.filter { it.isNotBlank() }
                        } else emptyList()
                        fields.add(CustomRegisterField(label = lbl, type = fType, dropdownOptions = opts))
                        showAddFieldDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddFieldDialog = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = RegDeepGreen)
                }
            }
        )
    }
}

@Composable
fun CustomRegisterRunnerScreen(
    def: CustomRegisterDef,
    session: OfficerSession,
    entries: List<CustomRegisterEntry>,
    onSaveEntry: (CustomRegisterEntry) -> Unit,
    onDeleteEntry: (String) -> Unit,
    onDeleteRegister: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val accent = Color(def.colorHex)
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<CustomRegisterEntry?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showReportDialog by remember { mutableStateOf(false) }
    var confirmDeleteReg by remember { mutableStateOf(false) }

    BackHandler {
        if (showForm) {
            editing = null
            showForm = false
        } else {
            onBack()
        }
    }

    val filtered = remember(entries, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) entries
        else entries.filter { e -> e.values.values.any { it.lowercase().contains(q) } }
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val rows = filtered.mapIndexed { idx, e ->
                        val head = "નોંધ #${idx + 1}"
                        val body = def.fields.joinToString("\n") { f ->
                            val v = e.values[f.id].orEmpty()
                            "${f.label}: ${if (f.type == CustomFieldType.PHOTO && v.isNotBlank()) "ફોટો સામેલ" else v}"
                        }
                        head to body
                    }
                    RegisterHelpers.writeOfficialRegisterPdf(
                        context = context,
                        outputStream = out,
                        registerTitle = def.name,
                        subtitle = "કુલ નોંધ: ${filtered.size}",
                        rowsText = rows
                    )
                }
            }.onSuccess { onShowMessage("PDF રિપોર્ટ સેવ થયો.") }
                .onFailure { onShowMessage("PDF સેવ કરવામાં ભૂલ આવી.") }
        }
    }

    val excelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    val headers = def.fields.map { it.label }
                    val rows = filtered.map { e ->
                        def.fields.map { f ->
                            val v = e.values[f.id].orEmpty()
                            if (f.type == CustomFieldType.PHOTO && v.isNotBlank()) "ફોટો સામેલ" else v
                        }
                    }
                    RegisterHelpers.writeExcelCsv(out, headers, rows)
                }
            }.onSuccess { onShowMessage("Excel Sheet (.csv) સેવ થઈ.") }
                .onFailure { onShowMessage("Excel સેવ કરવામાં ભૂલ આવી.") }
        }
    }

    if (showForm) {
        val values = remember(editing) {
            mutableStateMapOf<String, String>().apply {
                def.fields.forEach { f ->
                    val existing = editing?.values?.get(f.id)
                    put(
                        f.id,
                        when {
                            existing != null -> existing
                            f.type == CustomFieldType.DATE_TIME -> "${DateTimeHelper.todayIso()} ${DateTimeHelper.currentTime()}"
                            f.type == CustomFieldType.YES_NO -> "ના"
                            f.type == CustomFieldType.DROPDOWN -> f.dropdownOptions.firstOrNull().orEmpty()
                            else -> ""
                        }
                    )
                }
            }
        }

        Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
            RegisterTopHeader(
                title = if (editing == null) "નવી એન્ટ્રી — ${def.name}" else "સુધારો — ${def.name}",
                subtitle = "કસ્ટમ રજિસ્ટર ફોર્મ",
                accentColor = accent,
                onBack = { editing = null; showForm = false }
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                def.fields.forEach { f ->
                    val cur = values[f.id].orEmpty()
                    when (f.type) {
                        CustomFieldType.TEXT -> RegisterTextField(
                            label = f.label,
                            value = cur,
                            onValueChange = { values[f.id] = it }
                        )
                        CustomFieldType.NUMBER -> RegisterTextField(
                            label = f.label,
                            value = cur,
                            onValueChange = { values[f.id] = it },
                            numeric = true
                        )
                        CustomFieldType.DATE_TIME -> RegisterTextField(
                            label = f.label,
                            value = cur,
                            onValueChange = { values[f.id] = it }
                        )
                        CustomFieldType.DROPDOWN -> RegisterDropdownWithAdd(
                            label = f.label,
                            selected = cur,
                            options = f.dropdownOptions.ifEmpty { listOf("અન્ય") },
                            onSelect = { values[f.id] = it }
                        )
                        CustomFieldType.GPS -> RegisterGpsField(
                            label = f.label,
                            value = cur,
                            onValueChange = { values[f.id] = it }
                        )
                        CustomFieldType.PHOTO -> RegisterPhotoField(
                            label = f.label,
                            photoPath = cur,
                            subFolder = "custom_${def.id}",
                            onPhotoSelected = { values[f.id] = it }
                        )
                        CustomFieldType.YES_NO -> Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(f.label, fontFamily = GujaratiFontFamily, fontWeight = FontWeight.SemiBold, color = RegDeepGreen, modifier = Modifier.weight(1f))
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(if (cur == "હા") "હા" else "ના", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = accent)
                                    Switch(
                                        checked = cur == "હા",
                                        onCheckedChange = { values[f.id] = if (it) "હા" else "ના" },
                                        colors = SwitchDefaults.colors(checkedTrackColor = accent)
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
            RegisterFormFooter(
                saveLabel = "સેવ કરો",
                accentColor = accent,
                onCancel = { editing = null; showForm = false },
                onSave = {
                    val saved = (editing ?: CustomRegisterEntry(registerId = def.id)).copy(
                        values = values.toMap(),
                        createdBy = editing?.createdBy?.ifBlank { session.displayName } ?: session.displayName
                    )
                    onSaveEntry(saved)
                    editing = null
                    showForm = false
                    onShowMessage("નોંધ સેવ થઈ.")
                }
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(RegBgLight)) {
        RegisterTopHeader(
            title = def.name,
            subtitle = "કસ્ટમ રજિસ્ટર • ${def.fields.size} ફીલ્ડ",
            accentColor = accent,
            onBack = onBack,
            rightAction = {
                IconButton(onClick = { confirmDeleteReg = true }) {
                    Icon(Icons.Filled.DeleteOutline, contentDescription = "રજિસ્ટર ડિલીટ કરો", tint = RegRoyalGoldSoft)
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
                    stats = listOf("કુલ નોંધ" to filtered.size.toString()),
                    accentColor = accent,
                    addLabel = "નવી એન્ટ્રી",
                    onAddClick = { editing = null; showForm = true }
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RegisterTextField(
                        label = "શોધો...",
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { showReportDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = RegDeepGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 52.dp)
                    ) {
                        Icon(Icons.Filled.Description, contentDescription = "રિપોર્ટ", tint = RegRoyalGoldSoft, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyFieldState(
                        icon = registerIconForKey(def.iconKey),
                        title = "કોઈ નોંધ ઉપલબ્ધ નથી",
                        subtitle = "નવી એન્ટ્રી ઉમેરવા '+ નવી એન્ટ્રી' બટન દબાવો.",
                        buttonLabel = "+ નવી એન્ટ્રી",
                        onButtonClick = { editing = null; showForm = true }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { e ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            def.fields.forEach { f ->
                                val v = e.values[f.id].orEmpty()
                                if (v.isNotBlank()) {
                                    if (f.type == CustomFieldType.PHOTO && File(v).exists()) {
                                        Text(f.label, fontFamily = GujaratiFontFamily, fontSize = 11.sp, color = Color(0xFF64748B))
                                        Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(10.dp))) {
                                            PhotoPreviewThumb(v, f.label)
                                        }
                                    } else {
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            Text(
                                                text = "${f.label}: ",
                                                fontFamily = GujaratiFontFamily,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = accent,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = v,
                                                fontFamily = GujaratiFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFF1E293B),
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(color = Color(0xFFE2E8F0))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                TextButton(onClick = { editing = e; showForm = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = accent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("એડિટ", fontFamily = GujaratiFontFamily, color = accent, fontWeight = FontWeight.Bold)
                                }
                                TextButton(
                                    onClick = { onDeleteEntry(e.id); onShowMessage("નોંધ ડિલીટ થઈ.") },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color(0xFFB91C1C))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ડિલીટ", fontFamily = GujaratiFontFamily, color = Color(0xFFB91C1C), fontWeight = FontWeight.Bold)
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
            title = "${def.name} — રિપોર્ટ",
            onDismiss = { showReportDialog = false },
            onPickPdf = { pdfLauncher.launch("custom_register_${def.id}.pdf") },
            onPickExcel = { excelLauncher.launch("custom_register_${def.id}.csv") }
        )
    }

    if (confirmDeleteReg) {
        AlertDialog(
            onDismissRequest = { confirmDeleteReg = false },
            containerColor = RegCreamWhite,
            title = { Text("રજિસ્ટર ડિલીટ કરવું છે?", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = RegDeepGreen) },
            text = { Text("'${def.name}' અને તેની બધી નોંધો દૂર થશે.", fontFamily = GujaratiFontFamily) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmDeleteReg = false
                        onDeleteRegister()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB91C1C)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("ડિલીટ કરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteReg = false }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("રદ કરો", fontFamily = GujaratiFontFamily, color = RegDeepGreen)
                }
            }
        )
    }
}
