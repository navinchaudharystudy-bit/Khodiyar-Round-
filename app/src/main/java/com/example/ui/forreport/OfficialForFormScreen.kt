package com.example.ui.forreport

import android.Manifest
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.task.IndianDateUtil
import com.example.ui.tasks.OfficialPageHeader
import com.example.ui.theme.NotoSansGujaratiFontFamily
import com.example.util.LocationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

/**
 * Single shared 11-point Official Gujarat Forest Department Form
 * ("વન ગુનાનો પ્રથમ અહેવાલ - સ્થળ પ્રત") used identically for BOTH
 * `પ્રાથમિક ઘટના` and `મંડળી અધિકૃત FOR` so there is zero UI mismatch.
 */
@Composable
fun OfficialForFormScreen(
    initialRecord: OfficialForRecord,
    onBack: () -> Unit,
    onSave: (OfficialForRecord) -> Unit,
    onPreviewAndExport: (OfficialForRecord) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rec by remember(initialRecord.id) { mutableStateOf(initialRecord) }
    var isCapturingGps by remember { mutableStateOf(false) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var activePageTab by remember { mutableIntStateOf(0) } // 0 = પાનું 1, 1 = પાનું 2

    BackHandler { onBack() }

    val suspectPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = copyUriToInternalPng(context, uri, "for_suspect_${rec.id}_${System.currentTimeMillis()}.jpg")
                if (saved != null) {
                    rec = rec.copy(suspectPhotoPath = saved)
                    onShowMessage("તહોમતદાર ફોટો જોડાઈ ગયો.")
                } else {
                    onShowMessage("ફોટો વાંચવામાં ભૂલ આવી.")
                }
            }
        }
    }

    val signatureImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = copyUriToInternalPng(context, uri, "for_sig_${rec.id}_${System.currentTimeMillis()}.png")
                if (saved != null) {
                    rec = rec.copy(signaturePath = saved)
                    onShowMessage("સહી ઈમેજ ઉમેરાઈ ગઈ.")
                } else {
                    onShowMessage("સહી ઈમેજ વાંચવામાં ભૂલ આવી.")
                }
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) {
            scope.launch {
                isCapturingGps = true
                val loc = LocationHelper.getCurrentLocation(context)
                isCapturingGps = false
                if (loc != null) {
                    val gpsStr = String.format(Locale.US, "%.6f, %.6f", loc.latitude, loc.longitude)
                    rec = rec.copy(latitude = loc.latitude, longitude = loc.longitude, gpsPoint = gpsStr)
                    onShowMessage("લાઈવ GPS નોંધાઈ ગયું: $gpsStr")
                } else {
                    onShowMessage("GPS સિગ્નલ મળ્યું નથી. ખુલ્લા આકાશ નીચે ફરી પ્રયાસ કરો.")
                }
            }
        } else {
            onShowMessage("GPS મેળવવા માટે લોકેશન પરવાનગી આપો.")
        }
    }

    fun triggerLiveGps() {
        if (LocationHelper.hasLocationPermission(context)) {
            scope.launch {
                isCapturingGps = true
                val loc = LocationHelper.getCurrentLocation(context)
                isCapturingGps = false
                if (loc != null) {
                    val gpsStr = String.format(Locale.US, "%.6f, %.6f", loc.latitude, loc.longitude)
                    rec = rec.copy(latitude = loc.latitude, longitude = loc.longitude, gpsPoint = gpsStr)
                    onShowMessage("લાઈવ GPS નોંધાઈ ગયું: $gpsStr")
                } else {
                    onShowMessage("GPS સિગ્નલ મળ્યું નથી. ખુલ્લા આકાશ નીચે ફરી પ્રયાસ કરો.")
                }
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ForCanvasBg)
    ) {
        // Unified Sticky Header (Zero dead space below status bar)
        OfficialPageHeader(
            title = if (rec.isOfficialFor) "મંડળી અધિકૃત FOR" else "પ્રાથમિક ઘટના",
            subtitle = FOR_HEADER_SUBTITLE,
            onBack = onBack,
            backTestTag = "for_form_back_btn"
        )

        // Page 1 / Page 2 Switcher Pill
        Surface(
            color = ForCardWhite,
            border = BorderStroke(1.dp, ForCardBorder),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ForPagePill(
                    label = "પાનું 1 (મુદ્દા ૧-૬)",
                    selected = activePageTab == 0,
                    onClick = { activePageTab = 0 },
                    tag = "for_form_page1_tab",
                    modifier = Modifier.weight(1f)
                )
                ForPagePill(
                    label = "પાનું 2 (મુદ્દા ૭-૧૧)",
                    selected = activePageTab == 1,
                    onClick = { activePageTab = 1 },
                    tag = "for_form_page2_tab",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 20.dp + navBottom),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Official Reference Strip
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ForCardWhite,
                    border = BorderStroke(1.dp, ForCardBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "વન ગુનાનો પ્રથમ અહેવાલ (સ્થળ પ્રત)",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.5.sp,
                                color = ForDeepForest
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (rec.isOfficialFor) ForDeepForest else ForPendingBg
                            ) {
                                Text(
                                    text = if (rec.isOfficialFor) "અધિકૃત FOR" else "પ્રાથમિક ઘટના",
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    color = if (rec.isOfficialFor) Color.White else ForPendingText,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "$FOR_REF_LINE_1  |  $FOR_REF_LINE_2",
                            fontFamily = NotoSansGujaratiFontFamily,
                            fontSize = 10.5.sp,
                            color = ForMutedText
                        )
                    }
                }
            }

            if (activePageTab == 0) {
                // Top Metadata Strip
                item {
                    ForFormCard("ટોચની વિગત (Metadata Strip)") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("બીટ", rec.headerBeat, { rec = rec.copy(headerBeat = it) }, Modifier.weight(1f))
                            ForField("રાઉન્ડ", rec.headerRound, { rec = rec.copy(headerRound = it) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("રેંજ", rec.headerRange, { rec = rec.copy(headerRange = it) }, Modifier.weight(1f))
                            ForField("વિભાગ", rec.headerDivision, { rec = rec.copy(headerDivision = it) }, Modifier.weight(1f))
                        }
                        ForField("ગુના નંબર", rec.gunaNumber, { rec = rec.copy(gunaNumber = it) }, placeholder = "દા.ત. 12/2027")
                    }
                }

                // (૧) અ.નં. | તારીખ | ગુનો બન્યાનો સમય
                item {
                    ForFormCard("(૧) અ.નં., તારીખ અને સમય") {
                        ForField("અ.નં.", rec.serialNo, { rec = rec.copy(serialNo = it) })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                ForLabel("તારીખ (DD/MM/YYYY)")
                                OutlinedTextField(
                                    value = rec.dateDmy,
                                    onValueChange = { rec = rec.copy(dateDmy = IndianDateUtil.maskDmyInput(it)) },
                                    singleLine = true,
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            val cal = IndianDateUtil.parseDmyToCalendar(rec.dateDmy)
                                            DatePickerDialog(
                                                context,
                                                { _, y, m, d ->
                                                    rec = rec.copy(dateDmy = String.format(Locale.US, "%02d/%02d/%04d", d, m + 1, y))
                                                },
                                                cal.get(Calendar.YEAR),
                                                cal.get(Calendar.MONTH),
                                                cal.get(Calendar.DAY_OF_MONTH)
                                            ).show()
                                        }) {
                                            Icon(Icons.Outlined.CalendarToday, contentDescription = "તારીખ પસંદ કરો", tint = ForHeaderGreen)
                                        }
                                    },
                                    textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.5.sp, color = ForDeepForest),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                ForLabel("ગુનો બન્યાનો સમય")
                                OutlinedTextField(
                                    value = rec.offenceTime,
                                    onValueChange = { rec = rec.copy(offenceTime = it) },
                                    singleLine = true,
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            val cal = Calendar.getInstance()
                                            TimePickerDialog(
                                                context,
                                                { _, h, min ->
                                                    val amPm = if (h >= 12) "PM" else "AM"
                                                    val h12 = when { h == 0 -> 12; h > 12 -> h - 12; else -> h }
                                                    rec = rec.copy(offenceTime = String.format(Locale.US, "%02d:%02d %s", h12, min, amPm))
                                                },
                                                cal.get(Calendar.HOUR_OF_DAY),
                                                cal.get(Calendar.MINUTE),
                                                false
                                            ).show()
                                        }) {
                                            Icon(Icons.Outlined.Schedule, contentDescription = "સમય પસંદ કરો", tint = ForHeaderGreen)
                                        }
                                    },
                                    textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.5.sp, color = ForDeepForest),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                // (૨) સ્થાનિક ગુના નંબર અને વિસ્તારની વિગત (2-column grid)
                item {
                    ForFormCard("(૨) સ્થાનિક ગુના નંબર અને વિસ્તારની વિગત") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("જિલ્લો", rec.district, { rec = rec.copy(district = it) }, Modifier.weight(1f))
                            ForField("બીટનું નામ", rec.beatName, { rec = rec.copy(beatName = it) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("રાઉન્ડનું નામ", rec.roundName, { rec = rec.copy(roundName = it) }, Modifier.weight(1f))
                            ForField("રાઉન્ડ ગુના નંબર", rec.roundGunaNo, { rec = rec.copy(roundGunaNo = it) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("રેંજનું નામ", rec.rangeName, { rec = rec.copy(rangeName = it) }, Modifier.weight(1f))
                            ForField("રેંજ ગુના નંબર", rec.rangeGunaNo, { rec = rec.copy(rangeGunaNo = it) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("વિભાગનું નામ", rec.divisionName, { rec = rec.copy(divisionName = it) }, Modifier.weight(1f))
                            ForField("વિભાગીય ગુના નંબર", rec.divisionalGunaNo, { rec = rec.copy(divisionalGunaNo = it) }, Modifier.weight(1f))
                        }
                    }
                }

                // (૩) ગુનાનું સ્થળ + લાઈવ GPS
                item {
                    ForFormCard("(૩) ગુનાનું સ્થળ અને GPS") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("કં.નં. / સર્વે નં.", rec.compSurveyNo, { rec = rec.copy(compSurveyNo = it) }, Modifier.weight(1f))
                            ForField("બીટ", rec.locBeat, { rec = rec.copy(locBeat = it) }, Modifier.weight(1f))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField("રાઉન્ડ", rec.locRound, { rec = rec.copy(locRound = it) }, Modifier.weight(1f))
                            ForField("રેંજ", rec.locRange, { rec = rec.copy(locRange = it) }, Modifier.weight(1f))
                        }
                        ForField("G.P.S પોઈન્ટ", rec.gpsPoint, { rec = rec.copy(gpsPoint = it) })
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ForField(
                                "અક્ષાંસ (Lat)",
                                if (rec.latitude != 0.0) String.format(Locale.US, "%.6f", rec.latitude) else "",
                                { raw -> rec = rec.copy(latitude = raw.toDoubleOrNull() ?: 0.0) },
                                Modifier.weight(1f)
                            )
                            ForField(
                                "રેખાંશ (Lng)",
                                if (rec.longitude != 0.0) String.format(Locale.US, "%.6f", rec.longitude) else "",
                                { raw -> rec = rec.copy(longitude = raw.toDoubleOrNull() ?: 0.0) },
                                Modifier.weight(1f)
                            )
                        }
                        Button(
                            onClick = { triggerLiveGps() },
                            enabled = !isCapturingGps,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = ForHeaderGreen, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("for_capture_gps_btn")
                        ) {
                            if (isCapturingGps) {
                                CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("GPS મેળવાઈ રહ્યું છે...", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold)
                            } else {
                                Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("📍 લાઈવ GPS લો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // (૪) ગુનાની ટૂંકમાં વિગત (Spacious 2-col checkbox grid on mobile; exact 4-col table on A4 PDF/PNG)
                item {
                    ForFormCard("(૪) ગુનાની ટૂંકમાં વિગત") {
                        val mobileRows = remember { FOR_OFFENCE_GRID_ROWS.flatten().chunked(2) }
                        mobileRows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { item ->
                                    val checked = rec.offenceTypes.contains(item)
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (checked) ForDeepForest.copy(alpha = 0.08f) else ForCanvasBg.copy(alpha = 0.5f),
                                        border = BorderStroke(1.dp, if (checked) ForDeepForest else ForCardBorder),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                val updated = if (checked) rec.offenceTypes - item else rec.offenceTypes + item
                                                rec = rec.copy(offenceTypes = updated)
                                            }
                                            .testTag("for_offence_cb_$item")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (checked) Icons.Filled.CheckBox else Icons.Outlined.CheckBoxOutlineBlank,
                                                contentDescription = item,
                                                tint = if (checked) ForDeepForest else ForMutedText,
                                                modifier = Modifier.size(19.dp)
                                            )
                                            Text(
                                                text = item,
                                                fontFamily = NotoSansGujaratiFontFamily,
                                                fontWeight = if (checked) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 13.sp,
                                                color = ForDeepForest,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (rowItems.size < 2) Spacer(Modifier.weight((2 - rowItems.size).toFloat()))
                            }
                        }
                    }
                }

                // (૫) કાયદો અને કલમ/નિયમ (Bordered Govt Table)
                item {
                    ForFormCard("(૫) કાયદો અને કલમ / નિયમ") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ForDeepForest.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                                .clip(RoundedCornerShape(10.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(ForDeepForest.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text("કાયદો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = ForDeepForest, modifier = Modifier.weight(0.42f))
                                Text("કલમ અને નિયમ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = ForDeepForest, modifier = Modifier.weight(0.58f))
                            }
                            ForLawTableRow("ભા.વ.અ. - ૧૯૨૭", rec.lawIfa1927Section) { rec = rec.copy(lawIfa1927Section = it) }
                            ForLawTableRow("વ.પ્રા.સં.અ. - ૧૯૭૨", rec.lawWpa1972Section) { rec = rec.copy(lawWpa1972Section = it) }
                            ForLawTableRow("અન્ય", rec.lawOtherSection) { rec = rec.copy(lawOtherSection = it) }
                        }
                    }
                }

                // (૬) ગુનાનું વર્ણન
                item {
                    ForFormCard("(૬) ગુનાનું વર્ણન") {
                        ForMultilineField(
                            value = rec.description,
                            onValueChange = { rec = rec.copy(description = it) },
                            placeholder = "બનાવની સંપૂર્ણ વિગત અહીં લખો...",
                            minLines = 5
                        )
                    }
                }

                item {
                    OutlinedButton(
                        onClick = { activePageTab = 1 },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.2.dp, ForDeepForest),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("આગળ — પાનું 2 (મુદ્દા ૭ થી ૧૧ અને સહી) →", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, color = ForDeepForest)
                    }
                }
            } else {
                // PAGE 2: (૭) થી (૧૧) અને સહી
                item {
                    ForFormCard("(૭) માહિતી કેવી રીતે મળી") {
                        ForMultilineField(
                            value = rec.howInfoReceived,
                            onValueChange = { rec = rec.copy(howInfoReceived = it) },
                            placeholder = "માહિતીનો સ્ત્રોત / પેટ્રોલિંગ દરમિયાન / બાતમીદાર દ્વારા...",
                            minLines = 3
                        )
                    }
                }

                // (૮) તહોમતદારનું નામ/સરનામુ/ફોટોગ્રાફ
                item {
                    ForFormCard("(૮) તહોમતદારનું નામ / સરનામુ / ફોટોગ્રાફ (શક્ય હોય તો)") {
                        ForField("તહોમતદારનું નામ", rec.suspectName, { rec = rec.copy(suspectName = it) })
                        ForMultilineField(
                            value = rec.suspectAddress,
                            onValueChange = { rec = rec.copy(suspectAddress = it) },
                            placeholder = "સરનામું / ગામ / તાલુકો / જિલ્લો...",
                            minLines = 2
                        )
                        val suspectBmp = remember(rec.suspectPhotoPath) { loadBitmapPreview(rec.suspectPhotoPath) }
                        if (suspectBmp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, ForCardBorder, RoundedCornerShape(10.dp))
                            ) {
                                Image(
                                    bitmap = suspectBmp.asImageBitmap(),
                                    contentDescription = "તહોમતદાર ફોટો",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { rec = rec.copy(suspectPhotoPath = "") },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(4.dp)
                                        .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "ફોટો હટાવો", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                suspectPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ForHeaderGreen),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Outlined.PhotoCamera, contentDescription = null, tint = ForHeaderGreen, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (suspectBmp != null) "ફોટો બદલો" else "તહોમતદારનો ફોટો ઉમેરો",
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                color = ForHeaderGreen
                            )
                        }
                    }
                }

                item {
                    ForFormCard("(૯) તહોમતદારની વ્યવસ્થા શું થઈ") {
                        ForMultilineField(
                            value = rec.suspectArrangement,
                            onValueChange = { rec = rec.copy(suspectArrangement = it) },
                            placeholder = "જામીન પર / નોટિસ / રજૂ કરેલ વિગત...",
                            minLines = 3
                        )
                    }
                }

                item {
                    ForFormCard("(૧૦) મુદ્દામાલ હોય તો વ્યવસ્થા શું થઈ") {
                        ForMultilineField(
                            value = rec.muddamalArrangement,
                            onValueChange = { rec = rec.copy(muddamalArrangement = it) },
                            placeholder = "જપ્ત કરેલ મુદ્દામાલ અને સાચવણી વિગત...",
                            minLines = 3
                        )
                    }
                }

                item {
                    ForFormCard("(૧૧) ગુનો નોંધ્યા પછી કરેલ કાર્યવાહી") {
                        ForMultilineField(
                            value = rec.actionAfterRegistration,
                            onValueChange = { rec = rec.copy(actionAfterRegistration = it) },
                            placeholder = "પંચનામું / નિવેદન / આગળની તપાસ...",
                            minLines = 4
                        )
                    }
                }

                // Official Signature Footer
                item {
                    ForFormCard("ગુનો નોંધનાર સહી અને હોદ્દો") {
                        val sigBmp = remember(rec.signaturePath) { loadBitmapPreview(rec.signaturePath) }
                        if (sigBmp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(100.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.White)
                                    .border(1.dp, ForCardBorder, RoundedCornerShape(10.dp))
                            ) {
                                Image(
                                    bitmap = sigBmp.asImageBitmap(),
                                    contentDescription = "ગુનો નોંધનાર સહી",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(6.dp)
                                )
                                IconButton(
                                    onClick = { rec = rec.copy(signaturePath = "") },
                                    modifier = Modifier.align(Alignment.TopEnd)
                                ) {
                                    Icon(Icons.Filled.Close, contentDescription = "સહી હટાવો", tint = ForDeepForest, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showSignaturePad = true },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ForDeepForest),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("for_draw_signature_btn")
                            ) {
                                Icon(Icons.Outlined.Draw, contentDescription = null, tint = ForDeepForest, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("સહી દોરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold, color = ForDeepForest, maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = {
                                    signatureImageLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, ForHeaderGreen),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = ForHeaderGreen, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("સહી અપલોડ", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.SemiBold, color = ForHeaderGreen, maxLines = 1)
                            }
                        }
                        ForField(
                            label = "નામ / હોદ્દો",
                            value = rec.officerNameDesignation,
                            onValueChange = { rec = rec.copy(officerNameDesignation = it) }
                        )
                    }
                }
            }
        }

        // Sticky Bottom Action Bar
        Surface(
            color = ForCardWhite,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, ForCardBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = { onPreviewAndExport(rec) },
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.2.dp, ForHeaderGreen),
                    modifier = Modifier
                        .weight(0.42f)
                        .heightIn(min = 48.dp)
                        .testTag("for_form_preview_btn")
                ) {
                    Icon(Icons.Outlined.Description, contentDescription = null, tint = ForHeaderGreen, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("PDF / PNG", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, color = ForHeaderGreen, maxLines = 1)
                }
                Button(
                    onClick = {
                        onSave(rec.copy(updatedAtMillis = System.currentTimeMillis()))
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ForDeepForest, contentColor = Color.White),
                    modifier = Modifier
                        .weight(0.58f)
                        .heightIn(min = 48.dp)
                        .testTag("for_form_save_btn")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("સેવ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }

    if (showSignaturePad) {
        ForSignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSaveBitmap = { bmp ->
                showSignaturePad = false
                scope.launch {
                    val path = saveBitmapToInternalPng(context, bmp, "for_sig_pad_${rec.id}_${System.currentTimeMillis()}.png")
                    if (path != null) {
                        rec = rec.copy(signaturePath = path)
                        onShowMessage("સહી સેવ થઈ ગઈ.")
                    }
                }
            }
        )
    }
}

@Composable
private fun ForPagePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) ForDeepForest else Color.Transparent,
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
            Text(
                text = label,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.5.sp,
                color = if (selected) Color.White else ForDeepForest,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ForFormCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ForCardWhite,
        border = BorderStroke(1.dp, ForCardBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                fontFamily = NotoSansGujaratiFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.5.sp,
                color = ForDeepForest
            )
            HorizontalDivider(thickness = 1.dp, color = ForCardBorder)
            content()
        }
    }
}

@Composable
private fun ForLabel(text: String) {
    Text(
        text = text,
        fontFamily = NotoSansGujaratiFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        color = ForMutedText,
        modifier = Modifier.padding(bottom = 3.dp)
    )
}

@Composable
private fun ForField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = ""
) {
    Column(modifier = modifier) {
        ForLabel(label)
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            placeholder = if (placeholder.isNotBlank()) {
                { Text(placeholder, fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.sp, color = ForMutedText.copy(alpha = 0.65f)) }
            } else null,
            textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.5.sp, color = ForDeepForest),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun ForMultilineField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    minLines: Int = 3
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        minLines = minLines,
        maxLines = 8,
        placeholder = { Text(placeholder, fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp, color = ForMutedText.copy(alpha = 0.65f)) },
        textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.5.sp, lineHeight = 20.sp, color = ForDeepForest),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun ForLawTableRow(lawLabel: String, sectionValue: String, onValueChange: (String) -> Unit) {
    HorizontalDivider(thickness = 1.dp, color = ForCardBorder)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = lawLabel,
            fontFamily = NotoSansGujaratiFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = ForDeepForest,
            modifier = Modifier.weight(0.42f)
        )
        OutlinedTextField(
            value = sectionValue,
            onValueChange = onValueChange,
            singleLine = true,
            placeholder = { Text("કલમ / નિયમ", fontFamily = NotoSansGujaratiFontFamily, fontSize = 11.5.sp, color = ForMutedText.copy(alpha = 0.6f)) },
            textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 12.5.sp, color = ForDeepForest),
            shape = RoundedCornerShape(8.dp),
            modifier = Modifier.weight(0.58f)
        )
    }
}

@Composable
private fun ForSignaturePadDialog(
    onDismiss: () -> Unit,
    onSaveBitmap: (Bitmap) -> Unit
) {
    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasWidth by remember { mutableFloatStateOf(600f) }
    var canvasHeight by remember { mutableFloatStateOf(280f) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = ForCardWhite,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "ગુનો નોંધનારની સહી દોરો",
                    fontFamily = NotoSansGujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = ForDeepForest
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(1.5.dp, ForDeepForest.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentStroke = listOf(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentStroke = currentStroke + change.position
                                },
                                onDragEnd = {
                                    if (currentStroke.size >= 2) strokes.add(currentStroke)
                                    currentStroke = emptyList()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        canvasWidth = size.width
                        canvasHeight = size.height
                        val drawStroke: (List<Offset>) -> Unit = { pts ->
                            if (pts.size >= 2) {
                                val p = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    pts.drop(1).forEach { lineTo(it.x, it.y) }
                                }
                                drawPath(
                                    path = p,
                                    color = Color(0xFF0F172A),
                                    style = Stroke(width = 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                        strokes.forEach(drawStroke)
                        drawStroke(currentStroke)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TextButton(onClick = { strokes.clear(); currentStroke = emptyList() }) {
                        Text("સાફ કરો", fontFamily = NotoSansGujaratiFontFamily, color = ForMutedText)
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) {
                        Text("રદ કરો", fontFamily = NotoSansGujaratiFontFamily, color = ForMutedText)
                    }
                    Button(
                        onClick = {
                            if (strokes.isEmpty()) return@Button
                            val w = canvasWidth.toInt().coerceAtLeast(300)
                            val h = canvasHeight.toInt().coerceAtLeast(150)
                            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                            val c = android.graphics.Canvas(bmp)
                            c.drawColor(android.graphics.Color.TRANSPARENT)
                            val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                                color = android.graphics.Color.parseColor("#0F172A")
                                style = AndroidPaint.Style.STROKE
                                strokeWidth = 6f
                                strokeCap = AndroidPaint.Cap.ROUND
                                strokeJoin = AndroidPaint.Join.ROUND
                            }
                            strokes.forEach { pts ->
                                if (pts.size >= 2) {
                                    val path = AndroidPath().apply {
                                        moveTo(pts.first().x, pts.first().y)
                                        pts.drop(1).forEach { lineTo(it.x, it.y) }
                                    }
                                    c.drawPath(path, paint)
                                }
                            }
                            onSaveBitmap(bmp)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ForDeepForest, contentColor = Color.White),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("સહી સેવ કરો", fontFamily = NotoSansGujaratiFontFamily, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

internal fun loadBitmapPreview(path: String): Bitmap? {
    if (path.isBlank()) return null
    val f = File(path)
    if (!f.exists() || !f.canRead()) return null
    return runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, opts)
        var sample = 1
        while (opts.outWidth / sample > 900 || opts.outHeight / sample > 900) sample *= 2
        BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = sample })
    }.getOrNull()
}

private suspend fun copyUriToInternalPng(context: Context, uri: Uri, filename: String): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.filesDir, "for_media").apply { mkdirs() }
            val outFile = File(outDir, filename)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            } ?: return@runCatching null
            outFile.absolutePath
        }.getOrNull()
    }

private suspend fun saveBitmapToInternalPng(context: Context, bmp: Bitmap, filename: String): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.filesDir, "for_media").apply { mkdirs() }
            val outFile = File(outDir, filename)
            FileOutputStream(outFile).use { out ->
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bmp.recycle()
            outFile.absolutePath
        }.getOrNull()
    }
