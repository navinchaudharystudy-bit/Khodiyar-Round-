package com.example.ui.monthlyreports

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.*
import com.example.data.preferences.OfficerSession
import com.example.ui.theme.NotoSansGujaratiFontFamily

private val HubDeepGreen = Color(0xFF143627)
private val HubGoldBorder = Color(0xFFB58D31)
private val HubCanvasBg = Color(0xFFF5F3EC)
private val HubCardBorder = Color(0xFFD6DDD4)
private val HubMutedText = Color(0xFF4A5C53)

private enum class OrientationFilter(val labelGu: String) {
    ALL("બધા (18)"),
    PORTRAIT("પોર્ટ્રેટ (4)"),
    LANDSCAPE("લેન્ડસ્કેપ (14)")
}

@Composable
fun MonthlyReportsHubScreen(
    session: OfficerSession,
    employees: List<EmployeeEntity>,
    attendance: List<AttendanceEntity>,
    patrols: List<PatrolSessionEntity>,
    wildlife: List<WildlifeSightingEntity>,
    waterPoints: List<WaterPointEntity>,
    incidents: List<IncidentEntity>,
    legacyExportContent: @Composable () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var selectedMonth by remember { mutableStateOf(MonthlyReportCatalog.currentMonthKey()) }
    var searchQuery by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(OrientationFilter.ALL) }
    var activeFormId by remember { mutableStateOf<String?>(null) }
    var showLegacyExport by remember { mutableStateOf(false) }
    var savedVersion by remember { mutableIntStateOf(0) }

    val savedIds = remember(selectedMonth, savedVersion) {
        MonthlyReportStore.listSavedFormIdsForMonth(context, selectedMonth)
    }

    if (showLegacyExport) {
        BackHandler { showLegacyExport = false }
        Column(modifier = Modifier.fillMaxSize().background(HubCanvasBg)) {
            Column(modifier = Modifier.fillMaxWidth().background(HubDeepGreen)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { showLegacyExport = false }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "પાછા", tint = Color.White)
                    }
                    Text(
                        text = "Excel / CSV ડેટા એક્સપોર્ટ",
                        color = Color.White,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                }
                Box(modifier = Modifier.fillMaxWidth().height(2.dp).background(HubGoldBorder))
            }
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                legacyExportContent()
            }
        }
        return
    }

    activeFormId?.let { formId ->
        val spec = MonthlyReportCatalog.formById(formId)
        MonthlyReportEditorScreen(
            spec = spec,
            monthKey = selectedMonth,
            session = session,
            employees = employees,
            attendance = attendance,
            patrols = patrols,
            wildlife = wildlife,
            waterPoints = waterPoints,
            incidents = incidents,
            onBack = { activeFormId = null },
            onSavedChanged = { savedVersion++ },
            onShowMessage = onShowMessage
        )
        return
    }

    val filteredForms = remember(filter, searchQuery) {
        MonthlyReportCatalog.ALL_FORMS.filter { form ->
            val matchOrient = when (filter) {
                OrientationFilter.ALL -> true
                OrientationFilter.PORTRAIT -> form.orientation == ReportOrientation.PORTRAIT
                OrientationFilter.LANDSCAPE -> form.orientation == ReportOrientation.LANDSCAPE
            }
            val q = searchQuery.trim()
            val matchQ = q.isBlank() ||
                form.title.contains(q, ignoreCase = true) ||
                form.shortTitle.contains(q, ignoreCase = true) ||
                form.number.toString() == q
            matchOrient && matchQ
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(HubCanvasBg)
    ) {
        // Deep Forest Green Header + 2.dp Heritage Gold Border
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(HubDeepGreen)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("mr_hub_back_btn")
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "પાછા જાવ",
                        tint = Color.White
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "માસિક રીપોર્ટ",
                        color = Color.White,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "ડુંગર દક્ષિણ રેન્જ, જુનાગઢ • ૧૮ અધિકૃત ફોર્મ (A4 ઝેરોક્ષ)",
                        color = Color(0xFFD6E4DC),
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = { showLegacyExport = true },
                    modifier = Modifier.testTag("mr_open_legacy_export_btn")
                ) {
                    Icon(
                        Icons.Filled.TableView,
                        contentDescription = "Excel / CSV એક્સપોર્ટ",
                        tint = Color(0xFFF3DC9B)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(HubGoldBorder)
            )
        }

        // Month selector bar
        Surface(
            color = Color.White,
            border = BorderStroke(0.5.dp, HubCardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { selectedMonth = MonthlyReportCatalog.shiftMonthKey(selectedMonth, -1) },
                    modifier = Modifier.testTag("mr_prev_month_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "પાછલો માસ", tint = HubDeepGreen)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = MonthlyReportCatalog.formatMonthLabelGu(selectedMonth),
                        color = HubDeepGreen,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "સેવ થયેલ ફોર્મ: ${MonthlyReportCatalog.toGujaratiDigits(savedIds.size.toString())} / ૧૮",
                        color = HubMutedText,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontSize = 11.sp
                    )
                }
                IconButton(
                    onClick = { selectedMonth = MonthlyReportCatalog.shiftMonthKey(selectedMonth, 1) },
                    modifier = Modifier.testTag("mr_next_month_btn")
                ) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "આગલો માસ", tint = HubDeepGreen)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "search_and_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text("ફોર્મ શોધો (દા.ત. ફોર્મ ૨૪, હાજરી, સિંહ)...", fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp)
                        },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = HubDeepGreen) },
                        trailingIcon = if (searchQuery.isNotBlank()) {
                            {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Filled.Close, contentDescription = "સાફ કરો")
                                }
                            }
                        } else null,
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = NotoSansGujaratiFontFamily, fontSize = 13.sp),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = HubDeepGreen,
                            unfocusedBorderColor = HubCardBorder
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("mr_search_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OrientationFilter.entries.forEach { item ->
                            val selected = filter == item
                            Surface(
                                onClick = { filter = item },
                                color = if (selected) HubDeepGreen else Color.White,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, if (selected) HubDeepGreen else HubCardBorder),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp)
                                    .testTag("mr_filter_${item.name}")
                            ) {
                                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 4.dp)) {
                                    Text(
                                        text = item.labelGu,
                                        color = if (selected) Color.White else HubDeepGreen,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(filteredForms, key = { it.id }) { form ->
                val isSaved = form.id in savedIds
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isSaved) HubGoldBorder else HubCardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activeFormId = form.id }
                        .testTag("mr_form_card_${form.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            color = if (form.orientation == ReportOrientation.PORTRAIT) Color(0xFFEAF2EC) else Color(0xFFF6EFE0),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = MonthlyReportCatalog.toGujaratiDigits(form.number.toString()),
                                    color = HubDeepGreen,
                                    fontFamily = NotoSansGujaratiFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = form.title,
                                color = HubDeepGreen,
                                fontFamily = NotoSansGujaratiFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = Color(0xFFF1F5F2),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = form.orientation.labelGu,
                                        color = HubMutedText,
                                        fontFamily = NotoSansGujaratiFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                if (form.pageCount > 1) {
                                    Surface(
                                        color = Color(0xFFFEF3C7),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "${MonthlyReportCatalog.toGujaratiDigits(form.pageCount.toString())} પાનાં",
                                            color = Color(0xFF92400E),
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                if (isSaved) {
                                    Surface(
                                        color = Color(0xFFDCFCE7),
                                        shape = RoundedCornerShape(6.dp)
                                    ) {
                                        Text(
                                            text = "સેવ થયેલ",
                                            color = Color(0xFF166534),
                                            fontFamily = NotoSansGujaratiFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                        Icon(
                            Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "ખોલો",
                            tint = HubMutedText
                        )
                    }
                }
            }

            item(key = "legacy_export_banner") {
                OutlinedButton(
                    onClick = { showLegacyExport = true },
                    border = BorderStroke(1.dp, HubDeepGreen),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("mr_legacy_csv_banner_btn")
                ) {
                    Icon(Icons.Filled.TableView, contentDescription = null, tint = HubDeepGreen, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "જૂનું Excel / CSV ડેટા એક્સપોર્ટ ખોલો",
                        color = HubDeepGreen,
                        fontFamily = NotoSansGujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
