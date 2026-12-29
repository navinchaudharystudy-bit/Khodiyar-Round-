package com.example.ui.measure

import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import com.example.util.SmartMeasureEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val CalcBorder = HeaderRoyalGold.copy(alpha = 0.42f)
private val CalcBgSoft = Color(0xFFF5F1E1)
private val CalcDanger = Color(0xFFB91C1C)
private val CalcPrimaryBorder = HeaderRoyalGold.copy(alpha = 0.6f)

// ============================================================================
// 1. DUAL-ANGLE CLINOMETER (TREE / POLE HEIGHT + 3-READING AVERAGE)
// ============================================================================
@Composable
fun DualAngleClinometerSection(
    tilt: PhoneTiltState,
    onResult: (SmartMeasureEngine.MeasureResult) -> Unit,
    onMessage: (String) -> Unit
) {
    var distanceText by remember { mutableStateOf("15") }
    var baseAngleText by remember { mutableStateOf("-6.0") }
    var topAngleText by remember { mutableStateOf("42.0") }
    var avgMode by remember { mutableStateOf(false) }
    var savedReadings by remember { mutableStateOf<List<SmartMeasureEngine.ClinometerReading>>(emptyList()) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, CalcBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "વૃક્ષ / થાંભલાની ઊંચાઈ",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (avgMode) HeaderDeepGreen else CalcBgSoft,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier
                        .heightIn(min = 40.dp)
                        .clickable {
                            avgMode = !avgMode
                            if (!avgMode) savedReadings = emptyList()
                        }
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Text(
                            text = if (avgMode) "3-રીડિંગ ✓" else "3-રીડિંગ મોડ",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (avgMode) HeroPillGoldBg else HeaderDeepGreen
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = HeaderDeepGreen,
                border = BorderStroke(1.2.dp, HeaderRoyalGold),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Filled.Explore, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                        Text(
                            text = "લાઈવ પિચ ખૂણો:",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = HeroPillGoldBg
                    ) {
                        Text(
                            text = "${SmartMeasureEngine.fmt(tilt.elevationDeg.toDouble(), 1)}°",
                            fontFamily = HeaderEnglishSansFamily,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = HeaderDeepGreen,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = distanceText,
                onValueChange = { distanceText = it },
                label = { Text("વૃક્ષથી આડું અંતર (મીટર)", fontFamily = GujaratiFontFamily) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("clino_distance_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = baseAngleText,
                        onValueChange = { baseAngleText = it },
                        label = { Text("તળિયું (Base°)", fontFamily = GujaratiFontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { baseAngleText = SmartMeasureEngine.fmt(tilt.elevationDeg.toDouble(), 1) },
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = CalcBgSoft),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("તળિયું કેપ્ચર", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                    }
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = topAngleText,
                        onValueChange = { topAngleText = it },
                        label = { Text("ટોચ (Top°)", fontFamily = GujaratiFontFamily) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = { topAngleText = SmartMeasureEngine.fmt(tilt.elevationDeg.toDouble(), 1) },
                        border = BorderStroke(1.dp, HeaderRoyalGold),
                        colors = ButtonDefaults.outlinedButtonColors(containerColor = CalcBgSoft),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Text("ટોચ કેપ્ચર", fontFamily = GujaratiFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                    }
                }
            }

            if (avgMode && savedReadings.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = HeroPillGoldBg.copy(alpha = 0.25f),
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        savedReadings.forEach { r ->
                            Text(
                                text = "રીડિંગ ${r.index}: ${SmartMeasureEngine.fmt(r.heightM, 2)} m (B:${SmartMeasureEngine.fmt(r.baseAngleDeg, 1)}° T:${SmartMeasureEngine.fmt(r.topAngleDeg, 1)}°)",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 11.5.sp,
                                color = HeaderDeepGreen
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    val d = distanceText.trim().toDoubleOrNull()
                    val b = baseAngleText.trim().toDoubleOrNull()
                    val t = topAngleText.trim().toDoubleOrNull()
                    if (d == null || b == null || t == null) {
                        onMessage("કૃપા કરીને અંતર અને બંને ખૂણા સાચા દાખલ કરો.")
                        return@Button
                    }
                    val res = SmartMeasureEngine.calculateDualAngleHeight(d, b, t)
                    if (res == null) {
                        onMessage("ખૂણો -89.5° થી +89.5° વચ્ચે હોવો જોઈએ અને અંતર > 0.")
                        return@Button
                    }
                    if (avgMode) {
                        val hVal = res.primaryValue.toDoubleOrNull() ?: 0.0
                        val next = (savedReadings + SmartMeasureEngine.ClinometerReading(
                            index = savedReadings.size + 1,
                            distanceM = d,
                            baseAngleDeg = b,
                            topAngleDeg = t,
                            heightM = hVal
                        )).takeLast(3)
                        savedReadings = next
                        SmartMeasureEngine.calculateAverageClinometer(next)?.let(onResult)
                    } else {
                        onResult(res)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, CalcPrimaryBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("clino_calculate_btn")
            ) {
                Icon(Icons.Filled.Calculate, contentDescription = null, tint = HeroPillGoldBg)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (avgMode) "રીડિંગ ઉમેરો & સરેરાશ (${savedReadings.size}/3)" else "ઊંચાઈ ગણો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

// ============================================================================
// 2. OFFICIAL TIMBER VOLUME (HOPPUS QUARTER GIRTH + MULTI-LOG REGISTER)
// ============================================================================
@Composable
fun TimberVolumeSection(
    logs: List<SmartMeasureEngine.TimberLogEntry>,
    onAddLog: (SmartMeasureEngine.TimberLogEntry) -> Unit,
    onDeleteLog: (Int) -> Unit,
    onClearLogs: () -> Unit,
    onResult: (SmartMeasureEngine.MeasureResult) -> Unit,
    onMessage: (String) -> Unit
) {
    var labelText by remember { mutableStateOf("") }
    var girthText by remember { mutableStateOf("") }
    var lengthText by remember { mutableStateOf("") }
    var useMeters by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, CalcBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "લાકડાનું ઘનફળ (CFT / CMT)",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = HeaderDeepGreen
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !useMeters,
                        onClick = { useMeters = false },
                        label = { Text("ઈંચ/ફૂટ", fontFamily = GujaratiFontFamily, fontSize = 11.sp) }
                    )
                    FilterChip(
                        selected = useMeters,
                        onClick = { useMeters = true },
                        label = { Text("મીટર", fontFamily = GujaratiFontFamily, fontSize = 11.sp) }
                    )
                }
            }

            OutlinedTextField(
                value = labelText,
                onValueChange = { labelText = it },
                label = { Text("ગોળાનું નામ / નંબર (વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = girthText,
                    onValueChange = { girthText = it },
                    label = { Text(if (useMeters) "ઘેરાવો (m)" else "ઘેરાવો (in)", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("timber_girth_input")
                )
                OutlinedTextField(
                    value = lengthText,
                    onValueChange = { lengthText = it },
                    label = { Text(if (useMeters) "લંબાઈ (m)" else "લંબાઈ (ft)", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("timber_length_input")
                )
            }

            Button(
                onClick = {
                    val g = girthText.trim().toDoubleOrNull()
                    val l = lengthText.trim().toDoubleOrNull()
                    if (g == null || l == null || g <= 0.0 || l <= 0.0) {
                        onMessage("કૃપા કરીને ઘેરાવો અને લંબાઈ સાચા દાખલ કરો.")
                        return@Button
                    }
                    val nextId = (logs.maxOfOrNull { it.id } ?: 0) + 1
                    val entry = SmartMeasureEngine.createTimberLog(
                        id = nextId,
                        label = labelText.trim(),
                        girthValue = g,
                        girthInMeters = useMeters,
                        lengthValue = l,
                        lengthInMeters = useMeters
                    ) ?: return@Button
                    val updated = logs + entry
                    onAddLog(entry)
                    labelText = ""
                    girthText = ""
                    lengthText = ""
                    SmartMeasureEngine.summarizeTimberRegister(updated)?.let(onResult)
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("timber_add_log_btn")
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, tint = HeroPillGoldBg)
                Spacer(Modifier.width(8.dp))
                Text("ગોળો ઉમેરો & ગણો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }

            if (logs.isNotEmpty()) {
                HorizontalDivider(color = CalcBorder)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "ગોળા રજીસ્ટર (${logs.size} નંગ)",
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = HeaderDeepGreen,
                        fontSize = 13.sp
                    )
                    TextButton(onClick = onClearLogs) {
                        Text("બધું સાફ કરો", fontFamily = GujaratiFontFamily, color = CalcDanger, fontSize = 12.sp)
                    }
                }
                logs.forEach { log ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CalcBgSoft,
                        border = BorderStroke(0.8.dp, CalcBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${log.id}. ${log.label}",
                                    fontFamily = GujaratiFontFamily,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = HeaderDeepGreen
                                )
                                Text(
                                    text = "G:${SmartMeasureEngine.fmt(log.girthIn, 1)}\" • L:${SmartMeasureEngine.fmt(log.lengthFt, 1)}'  →  ${SmartMeasureEngine.fmt(log.hoppusCft, 3)} CFT | ${SmartMeasureEngine.fmt(log.hoppusCbm, 4)} CBM",
                                    fontFamily = HeaderEnglishSansFamily,
                                    fontSize = 11.sp,
                                    color = Color(0xFF334155)
                                )
                            }
                            IconButton(onClick = { onDeleteLog(log.id) }) {
                                Icon(Icons.Filled.DeleteOutline, contentDescription = "કાઢો", tint = CalcDanger)
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = HeaderDeepGreen,
                    border = BorderStroke(1.2.dp, HeaderRoyalGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val sumCft = logs.sumOf { it.hoppusCft }
                    val sumH = logs.sumOf { it.hoppusCbm }
                    val sumT = logs.sumOf { it.trueCbm }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "કુલ ગોળા",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                            Text(
                                text = "${logs.size}",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 22.sp,
                                color = HeroPillGoldBg
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "કુલ ઘનફળ: ${SmartMeasureEngine.fmt(sumCft, 3)} CFT",
                                fontFamily = HeaderEnglishSansFamily,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                color = Color.White
                            )
                            Text(
                                text = "${SmartMeasureEngine.fmt(sumH, 4)} CMT (Hoppus) • ${SmartMeasureEngine.fmt(sumT, 4)} CMT (True)",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 10.5.sp,
                                color = HeroPillGoldBg
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 3. GUJARAT REVENUE LAND AREA (HERON'S FORMULA + 16/24 GUNTHA VIGHA)
// ============================================================================
@Composable
fun LandAreaHeronSection(
    onResult: (SmartMeasureEngine.MeasureResult) -> Unit,
    onMessage: (String) -> Unit
) {
    var aText by remember { mutableStateOf("40") }
    var bText by remember { mutableStateOf("35") }
    var cText by remember { mutableStateOf("50") }
    var sidesInFeet by remember { mutableStateOf(true) }
    var vighaGuntha by remember { mutableIntStateOf(16) }
    var triangles by remember { mutableStateOf<List<SmartMeasureEngine.TriangleSides>>(emptyList()) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, CalcBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "જમીન / પ્લોટ ક્ષેત્રફળ",
                fontFamily = GujaratiFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = HeaderDeepGreen
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = sidesInFeet,
                    onClick = { sidesInFeet = true },
                    label = { Text("ફૂટ (ft)", fontFamily = GujaratiFontFamily, fontSize = 11.sp) }
                )
                FilterChip(
                    selected = !sidesInFeet,
                    onClick = { sidesInFeet = false },
                    label = { Text("મીટર (m)", fontFamily = GujaratiFontFamily, fontSize = 11.sp) }
                )
                Spacer(Modifier.weight(1f))
                FilterChip(
                    selected = vighaGuntha == 16,
                    onClick = { vighaGuntha = 16 },
                    label = { Text("16 ગુંઠા", fontFamily = GujaratiFontFamily, fontSize = 11.sp) }
                )
                FilterChip(
                    selected = vighaGuntha == 24,
                    onClick = { vighaGuntha = 24 },
                    label = { Text("24 ગુંઠા", fontFamily = GujaratiFontFamily, fontSize = 11.sp) }
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = aText, onValueChange = { aText = it },
                    label = { Text("બાજુ a", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = bText, onValueChange = { bText = it },
                    label = { Text("બાજુ b", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = cText, onValueChange = { cText = it },
                    label = { Text("વિકર્ણ c", fontFamily = GujaratiFontFamily) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val a = aText.trim().toDoubleOrNull()
                        val b = bText.trim().toDoubleOrNull()
                        val c = cText.trim().toDoubleOrNull()
                        if (a == null || b == null || c == null || SmartMeasureEngine.triangleAreaHeron(a, b, c) == null) {
                            onMessage("અમાન્ય ત્રિકોણ! કોઈ પણ બે બાજુનો સરવાળો ત્રીજીથી મોટો હોવો જોઈએ.")
                            return@Button
                        }
                        val next = triangles + SmartMeasureEngine.TriangleSides(triangles.size + 1, a, b, c)
                        triangles = next
                        SmartMeasureEngine.calculateLandAreaResult(next, sidesInFeet, vighaGuntha)?.let(onResult)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("land_add_triangle_btn")
                ) {
                    Text("ત્રિકોણ ઉમેરો & ગણો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                if (triangles.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { triangles = emptyList() },
                        border = BorderStroke(1.dp, CalcDanger),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("સાફ", fontFamily = GujaratiFontFamily, color = CalcDanger)
                    }
                }
            }
            if (triangles.isNotEmpty()) {
                val totalSqM = triangles.sumOf { t ->
                    val raw = SmartMeasureEngine.triangleAreaHeron(t.a, t.b, t.c) ?: 0.0
                    if (sidesInFeet) raw * 0.09290304 else raw
                }
                val sqFt = totalSqM * 10.7639104167
                val guntha = sqFt / 1089.0
                val acre = guntha / 40.0
                val hectare = totalSqM / 10000.0
                val vigha = guntha / vighaGuntha.coerceAtLeast(1)

                // Auto-conversion strip: ગુંઠા | હેક્ટર | એકર | વીઘા | ચો.મી.
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CalcBgSoft,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "ઓટો-કન્વર્ઝન (${triangles.size} ત્રિકોણ):",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = HeaderDeepGreen
                        )
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                "ગુંઠા" to SmartMeasureEngine.fmt(guntha, 2),
                                "હેક્ટર" to SmartMeasureEngine.fmt(hectare, 4),
                                "એકર" to SmartMeasureEngine.fmt(acre, 3),
                                "વીઘા" to SmartMeasureEngine.fmt(vigha, 2),
                                "ચો.મી." to SmartMeasureEngine.fmt(totalSqM, 1)
                            ).forEach { (lbl, valTxt) ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color.White,
                                    border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 2.dp)
                                    ) {
                                        Text(lbl, fontFamily = GujaratiFontFamily, fontSize = 10.sp, color = Color(0xFF475569), maxLines = 1)
                                        Text(valTxt, fontFamily = HeaderEnglishSansFamily, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = HeaderDeepGreen, maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
                triangles.forEach { t ->
                    Text(
                        text = "ત્રિકોણ ${t.id}: a=${t.a}, b=${t.b}, c=${t.c} ${if (sidesInFeet) "ft" else "m"}",
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 11.5.sp,
                        color = HeaderDeepGreen
                    )
                }
            }
        }
    }
}

// ============================================================================
// 4. WATER TANK / CHECKDAM / SOIL-SAND VOLUME & CAPACITY
// ============================================================================
@Composable
fun WaterCheckdamVolumeSection(
    onResult: (SmartMeasureEngine.MeasureResult) -> Unit,
    onMessage: (String) -> Unit
) {
    var shape by remember { mutableStateOf(SmartMeasureEngine.TankShape.RECTANGULAR) }
    var inFeet by remember { mutableStateOf(false) }
    var d1 by remember { mutableStateOf("4") }
    var d2 by remember { mutableStateOf("3") }
    var d3 by remember { mutableStateOf("1.5") }
    var botL by remember { mutableStateOf("2.5") }
    var botW by remember { mutableStateOf("2") }

    val u = if (inFeet) "ft" else "m"

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, CalcBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "કુંડ / ચેકડેમ ક્ષમતા",
                fontFamily = GujaratiFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = HeaderDeepGreen
            )
            SmartMeasureEngine.TankShape.entries.forEach { s ->
                val sel = shape == s
                val simpleLabel = when (s) {
                    SmartMeasureEngine.TankShape.RECTANGULAR -> "લંબચોરસ"
                    SmartMeasureEngine.TankShape.CYLINDRICAL -> "ગોળ / નળાકાર"
                    SmartMeasureEngine.TankShape.TRAPEZOIDAL -> "ટ્રેપેઝોઈડલ ચેકડેમ"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) HeaderDeepGreen else CalcBgSoft,
                    border = BorderStroke(1.dp, if (sel) HeaderRoyalGold else CalcBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { shape = s }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = simpleLabel,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            color = if (sel) HeroPillGoldBg else HeaderDeepGreen
                        )
                        if (sel) {
                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = HeroPillGoldBg, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = !inFeet, onClick = { inFeet = false }, label = { Text("મીટર (m)", fontFamily = GujaratiFontFamily) })
                FilterChip(selected = inFeet, onClick = { inFeet = true }, label = { Text("ફૂટ (ft)", fontFamily = GujaratiFontFamily) })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = d1, onValueChange = { d1 = it },
                    label = {
                        Text(
                            when (shape) {
                                SmartMeasureEngine.TankShape.CYLINDRICAL -> "વ્યાસ ($u)"
                                SmartMeasureEngine.TankShape.TRAPEZOIDAL -> "ઉપર લંબાઈ ($u)"
                                else -> "લંબાઈ ($u)"
                            },
                            fontFamily = GujaratiFontFamily, fontSize = 11.5.sp
                        )
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.weight(1f)
                )
                if (shape != SmartMeasureEngine.TankShape.CYLINDRICAL) {
                    OutlinedTextField(
                        value = d2, onValueChange = { d2 = it },
                        label = { Text(if (shape == SmartMeasureEngine.TankShape.TRAPEZOIDAL) "ઉપર પહોળાઈ ($u)" else "પહોળાઈ ($u)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = d3, onValueChange = { d3 = it },
                    label = { Text("ઊંડાઈ ($u)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true, modifier = Modifier.weight(1f)
                )
            }
            if (shape == SmartMeasureEngine.TankShape.TRAPEZOIDAL) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = botL, onValueChange = { botL = it },
                        label = { Text("નીચે લંબાઈ ($u)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = botW, onValueChange = { botW = it },
                        label = { Text("નીચે પહોળાઈ ($u)", fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
            }
            // Live preview strip showing લિટર પાણી | ઘન મીટર | બ્રાસ
            val previewRes = remember(shape, d1, d2, d3, botL, botW, inFeet) {
                SmartMeasureEngine.calculateWaterOrSoilVolume(
                    shape = shape,
                    dim1 = d1.trim().toDoubleOrNull() ?: 0.0,
                    dim2 = d2.trim().toDoubleOrNull() ?: 0.0,
                    dim3 = d3.trim().toDoubleOrNull() ?: 0.0,
                    botL = botL.trim().toDoubleOrNull() ?: 0.0,
                    botW = botW.trim().toDoubleOrNull() ?: 0.0,
                    inputInFeet = inFeet
                )
            }
            previewRes?.let { pv ->
                val litersVal = pv.secondaryLines.firstOrNull { it.first.contains("લિટર") || it.first.contains("પાણી") }?.second.orEmpty()
                val brassVal = pv.secondaryLines.firstOrNull { it.first.contains("Brass") || it.first.contains("બ્રાસ") }?.second.orEmpty()
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = CalcBgSoft,
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            "લિટર પાણી" to litersVal.ifBlank { "-" },
                            "ઘન મીટર" to "${pv.primaryValue} m³",
                            "બ્રાસ" to brassVal.ifBlank { "-" }
                        ).forEach { (lbl, v) ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White,
                                border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                ) {
                                    Text(lbl, fontFamily = GujaratiFontFamily, fontSize = 10.5.sp, color = Color(0xFF475569))
                                    Text(v, fontFamily = HeaderEnglishSansFamily, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold, color = HeaderDeepGreen, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val v = SmartMeasureEngine.calculateWaterOrSoilVolume(
                        shape = shape,
                        dim1 = d1.trim().toDoubleOrNull() ?: 0.0,
                        dim2 = d2.trim().toDoubleOrNull() ?: 0.0,
                        dim3 = d3.trim().toDoubleOrNull() ?: 0.0,
                        botL = botL.trim().toDoubleOrNull() ?: 0.0,
                        botW = botW.trim().toDoubleOrNull() ?: 0.0,
                        inputInFeet = inFeet
                    )
                    if (v == null) onMessage("કૃપા કરીને બધા માપ 0 કરતાં વધારે દાખલ કરો.")
                    else onResult(v)
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, CalcPrimaryBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("volume_calculate_btn")
            ) {
                Icon(Icons.Filled.WaterDrop, contentDescription = null, tint = HeroPillGoldBg)
                Spacer(Modifier.width(8.dp))
                Text("ક્ષમતા / બ્રાસ ગણો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }
        }
    }
}

// ============================================================================
// 5. PDF / TEXT TABLE EXTRACTOR (NUMBERS, UNITS & COLUMN SUMS)
// ============================================================================
@Composable
fun TablePdfExtractorSection(
    onResult: (SmartMeasureEngine.MeasureResult) -> Unit,
    onMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var uploadedFileLabel by remember { mutableStateOf("") }
    var summary by remember { mutableStateOf<SmartMeasureEngine.ExtractedTableSummary?>(null) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val fileName = uri.lastPathSegment?.substringAfterLast('/').orEmpty().ifBlank { "દસ્તાવેજ" }
            uploadedFileLabel = fileName
            if (mime.contains("pdf", ignoreCase = true) || fileName.endsWith(".pdf", ignoreCase = true)) {
                val pagesCount = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                            val renderer = PdfRenderer(pfd)
                            val count = renderer.pageCount
                            renderer.close()
                            count
                        } ?: 0
                    }.getOrDefault(0)
                }
                if (pagesCount > 0) {
                    onMessage("PDF લોડ થઈ ($pagesCount પાના). હવે PDF માંથી લખાણ પેસ્ટ કરીને 'માપ & સરવાળો કાઢો' દબાવો.")
                } else {
                    onMessage("PDF વાંચી શકાઈ નથી.")
                }
            } else {
                val text = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                    }.getOrDefault("")
                }
                if (text.isNotBlank()) {
                    inputText = text.take(8000)
                    onMessage("ફાઈલમાંથી લખાણ લોડ થઈ ગયું.")
                } else {
                    onMessage("ફાઈલમાં લખાણ મળ્યું નથી.")
                }
            }
        }
    }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
            }
            if (loaded != null) {
                uploadedFileLabel = "ફોટો (${loaded.width}×${loaded.height})"
                onMessage("ફોટો પસંદ થયો. જો ટેબલમાં સંખ્યા હોય તો નીચે લખાણ પેસ્ટ કરીને સરવાળો કાઢો.")
            } else {
                onMessage("ફોટો લોડ થઈ શક્યો નથી.")
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White,
        border = BorderStroke(1.dp, CalcBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "ટેબલ / PDF એક્સટ્રેક્ટર",
                fontFamily = GujaratiFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = HeaderDeepGreen
            )
            // PDF / Photo upload buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { openDocLauncher.launch(arrayOf("application/pdf", "text/plain", "text/csv")) },
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CalcBgSoft),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("table_upload_pdf_btn")
                ) {
                    Icon(Icons.Filled.UploadFile, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("PDF અપલોડ", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = {
                        pickPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    colors = ButtonDefaults.outlinedButtonColors(containerColor = CalcBgSoft),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("table_upload_photo_btn")
                ) {
                    Icon(Icons.Filled.PhotoLibrary, contentDescription = null, tint = HeaderDeepGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("ફોટો અપલોડ", fontFamily = GujaratiFontFamily, color = HeaderDeepGreen, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
            if (uploadedFileLabel.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = CalcBgSoft,
                    border = BorderStroke(0.8.dp, HeaderRoyalGold.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "પસંદ કરેલ ફાઈલ: $uploadedFileLabel",
                        fontFamily = GujaratiFontFamily,
                        fontSize = 11.5.sp,
                        color = HeaderDeepGreen,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                label = { Text("અહીં લખાણ / PDF ટેક્સ્ટ પેસ્ટ કરો (દા.ત. સાગ 12.5 CFT, માટી 4.2 Brass)", fontFamily = GujaratiFontFamily) },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = {
                    val res = SmartMeasureEngine.extractMeasurementsFromText(inputText)
                    summary = res
                    if (res.rows.isNotEmpty()) {
                        onResult(
                            SmartMeasureEngine.MeasureResult(
                                title = "ટેબલ એક્સટ્રેક્શન સારાંશ",
                                primaryValue = SmartMeasureEngine.fmt(res.totalNumericSum, 2),
                                primaryUnit = "(${res.rows.size} એન્ટ્રી)",
                                secondaryLines = res.unitTotals.entries.map { (k, v) ->
                                    "કુલ $k" to "${SmartMeasureEngine.fmt(v, 3)} $k"
                                },
                                accuracyBadge = "✓ ચોક્કસ ગણિતિક પરિણામ",
                                isExactMath = true,
                                auditSteps = res.rows.take(25).map { r ->
                                    "${r.id}. ${r.label} → ${SmartMeasureEngine.fmt(r.value, 3)} ${r.unit}"
                                },
                                modeTag = "TABLE_EXTRACT"
                            )
                        )
                    } else {
                        onMessage("આ લખાણમાંથી કોઈ માપ કે સંખ્યા મળી નથી.")
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                border = BorderStroke(1.dp, CalcPrimaryBorder),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Icon(Icons.Filled.TableChart, contentDescription = null, tint = HeroPillGoldBg)
                Spacer(Modifier.width(8.dp))
                Text("માપ & સરવાળો કાઢો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold)
            }

            summary?.let { s ->
                if (s.rows.isNotEmpty()) {
                    HorizontalDivider(color = CalcBorder)
                    s.rows.forEach { r ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(CalcBgSoft, RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${r.id}. ${r.label}", fontFamily = GujaratiFontFamily, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            Text(
                                "${SmartMeasureEngine.fmt(r.value, 2)} ${r.unit}",
                                fontFamily = HeaderEnglishSansFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = HeaderDeepGreen
                            )
                        }
                    }
                }
            }
        }
    }
}
