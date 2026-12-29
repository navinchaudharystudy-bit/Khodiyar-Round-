package com.example.ui.register

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.ui.components.PhotoPreviewThumb
import com.example.ui.theme.GujaratiFontFamily
import com.example.util.GisTileCache
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.abs

private const val REGISTER_MAP_URL = "https://gis.local/assets/register_map.html"

enum class RegisterMapFilter(val key: String, val labelGu: String, val color: Color) {
    ALL("ALL", "બધા", RegDeepGreen),
    HADBAN("HADBAN", "હદબાણ", Color(0xFF0B3624)),
    RESCUE("RESCUE", "રેસ્ક્યુ", Color(0xFFC62828)),
    MARAAN("MARAAN", "મારણ", Color(0xFF16425B)),
    OBS("OBS", "અવલોકન", Color(0xFFD97706))
}

data class RegisterMapPin(
    val id: String,
    val registerKey: String, // HADBAN, RESCUE, MARAAN, OBS
    val registerLabel: String,
    val title: String,
    val statusBadge: String = "",
    val isDamaged: Boolean = false,
    val dateTime: String = "",
    val beat: String = "",
    val lat: Double,
    val lng: Double,
    val detailsText: String = "",
    val photoPath: String = ""
) {
    fun gpsText(): String = String.format(Locale.US, "%.6f, %.6f", lat, lng)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("registerKey", registerKey)
        put("registerLabel", registerLabel)
        put("title", title)
        put("statusBadge", statusBadge)
        put("isDamaged", isDamaged)
        put("dateTime", dateTime)
        put("beat", beat)
        put("lat", lat)
        put("lng", lng)
    }
}

fun parseValidLatLng(lat: Double?, lng: Double?): Pair<Double, Double>? {
    if (lat == null || lng == null) return null
    if (lat.isNaN() || lng.isNaN() || !lat.isFinite() || !lng.isFinite()) return null
    if (abs(lat) > 90.0 || abs(lng) > 180.0) return null
    if (lat == 0.0 && lng == 0.0) return null
    return lat to lng
}

fun parseValidLatLngText(raw: String?): Pair<Double, Double>? {
    if (raw.isNullOrBlank()) return null
    val nums = Regex("""-?\d+(?:\.\d+)?""")
        .findAll(raw)
        .mapNotNull { it.value.toDoubleOrNull() }
        .toList()
    if (nums.size < 2) return null
    return parseValidLatLng(nums[0], nums[1])
}

fun buildRegisterMapPins(snapshot: RegistersSnapshot): List<RegisterMapPin> = buildList {
    snapshot.hadban.forEach { e ->
        val coord = parseValidLatLng(e.latitude, e.longitude) ?: return@forEach
        val damaged = e.condition != PillarCondition.GOOD
        add(
            RegisterMapPin(
                id = "HADBAN_${e.id}",
                registerKey = "HADBAN",
                registerLabel = "હદબાણ રજિસ્ટર",
                title = "પિલર નં.: ${e.pillarNumber.ifBlank { "-" }}",
                statusBadge = "${e.condition.badgeEmoji} ${e.condition.labelGu}",
                isDamaged = damaged,
                dateTime = e.boundaryType,
                beat = listOf(e.range, e.round, e.beat, e.compartmentNo).filter { it.isNotBlank() }.joinToString(" • "),
                lat = coord.first,
                lng = coord.second,
                detailsText = buildString {
                    appendLine("રેંજ: ${e.range} | રાઉન્ડ: ${e.round} | બીટ: ${e.beat}")
                    if (e.compartmentNo.isNotBlank()) appendLine("કંપાર્ટમેન્ટ: ${e.compartmentNo}")
                    appendLine("પ્રકાર: ${e.boundaryType}")
                    appendLine("સ્થિતિ: ${e.condition.badgeEmoji} ${e.condition.labelGu}")
                    if (e.remarks.isNotBlank()) append("નોંધ: ${e.remarks}")
                }.trim(),
                photoPath = e.photoPath
            )
        )
    }

    snapshot.rescue.forEach { e ->
        val capCoord = parseValidLatLngText(e.captureGps)
        if (capCoord != null) {
            add(
                RegisterMapPin(
                    id = "RESCUE_CAP_${e.id}",
                    registerKey = "RESCUE",
                    registerLabel = "વન્યપ્રાણી રેસ્ક્યુ (પકડ)",
                    title = "${e.species} (${e.totalAnimals})",
                    statusBadge = e.captureReason.ifBlank { "રેસ્ક્યુ નોંધ" },
                    dateTime = listOf(e.date, e.time).filter { it.isNotBlank() }.joinToString(" "),
                    beat = listOf(e.beat, e.captureLocation).filter { it.isNotBlank() }.joinToString(" • "),
                    lat = capCoord.first,
                    lng = capCoord.second,
                    detailsText = buildString {
                        appendLine("પ્રજાતિ: ${e.species} | કુલ સંખ્યા: ${e.totalAnimals}")
                        appendLine("પકડ સ્થળ: ${e.captureLocation} (${e.beat})")
                        if (e.captureReason.isNotBlank()) appendLine("કારણ: ${e.captureReason}")
                        if (e.captureMethod.isNotBlank()) appendLine("પદ્ધતિ: ${e.captureMethod}")
                        if (e.staffInvolved.isNotBlank()) appendLine("સ્ટાફ: ${e.staffInvolved}")
                        if (e.releaseLocation.isNotBlank()) append("છોડ્યા સ્થળ: ${e.releaseLocation} (${e.releaseDate})")
                    }.trim()
                )
            )
        }
        val relCoord = parseValidLatLngText(e.releaseGps)
        if (relCoord != null && (capCoord == null || relCoord != capCoord)) {
            add(
                RegisterMapPin(
                    id = "RESCUE_REL_${e.id}",
                    registerKey = "RESCUE",
                    registerLabel = "વન્યપ્રાણી રેસ્ક્યુ (છોડ્યા)",
                    title = "${e.species} (${e.totalAnimals}) — મુક્તિ",
                    dateTime = listOf(e.releaseDate, e.releaseTime).filter { it.isNotBlank() }.joinToString(" "),
                    beat = listOf(e.beat, e.releaseLocation).filter { it.isNotBlank() }.joinToString(" • "),
                    lat = relCoord.first,
                    lng = relCoord.second,
                    detailsText = "પ્રજાતિ: ${e.species} (${e.totalAnimals})\nછોડ્યા સ્થળ: ${e.releaseLocation}\nતારીખ: ${e.releaseDate} ${e.releaseTime}"
                )
            )
        }
    }

    snapshot.maraan.forEach { e ->
        val coord = parseValidLatLngText(e.gpsLocation) ?: return@forEach
        add(
            RegisterMapPin(
                id = "MARAAN_${e.id}",
                registerKey = "MARAAN",
                registerLabel = "મારણ રજિસ્ટર",
                title = "ક્રમ #${e.serialNo}: ${e.livestockType} (${e.livestockCount})",
                statusBadge = e.predatorSpecies,
                dateTime = listOf(e.date, e.time).filter { it.isNotBlank() }.joinToString(" "),
                beat = listOf(e.village, e.beat, e.area).filter { it.isNotBlank() }.joinToString(" • "),
                lat = coord.first,
                lng = coord.second,
                detailsText = buildString {
                    appendLine("અરજદાર: ${e.applicantName}")
                    appendLine("ગામ: ${e.village} | વિસ્તાર: ${e.area}")
                    appendLine("માલઢોર: ${e.livestockType} (${e.livestockCount})")
                    if (e.livestockDetails.isNotBlank()) appendLine("વિગત: ${e.livestockDetails}")
                    append("વન્યપ્રાણી: ${e.predatorSpecies}")
                }.trim()
            )
        )
    }

    snapshot.wildlifeObs.forEach { e ->
        val coord = parseValidLatLngText(e.gpsLocation) ?: return@forEach
        add(
            RegisterMapPin(
                id = "OBS_${e.id}",
                registerKey = "OBS",
                registerLabel = "વન્યપ્રાણી અવલોકન",
                title = "${e.species} (કુલ: ${e.totalCount})",
                statusBadge = e.behavior,
                dateTime = listOf(e.date, e.weekday.takeIf { it.isNotBlank() }?.let { "($it)" }, e.time)
                    .filterNotNull().filter { it.isNotBlank() }.joinToString(" "),
                beat = listOf(e.beat, e.area).filter { it.isNotBlank() }.joinToString(" • "),
                lat = coord.first,
                lng = coord.second,
                detailsText = buildString {
                    appendLine("પ્રજાતિ: ${e.species} | વર્તન: ${e.behavior}")
                    if (e.profileName.isNotBlank()) appendLine("પ્રોફાઈલ: ${e.profileName}")
                    appendLine("સંખ્યા: કુલ ${e.totalCount} (નર ${e.totalMale}, માદા ${e.totalFemale}, અજાણ્યું ${e.totalUnknown})")
                    appendLine("વિસ્તાર: ${e.beat} ${e.area}")
                    if (e.description.isNotBlank()) append("નોંધ: ${e.description}")
                }.trim(),
                photoPath = e.photoPath
            )
        )
    }
}

fun openGoogleMapsDirections(context: Context, lat: Double, lng: Double) {
    val safe = parseValidLatLng(lat, lng) ?: return
    val navUri = Uri.parse("google.navigation:q=${safe.first},${safe.second}")
    val navIntent = Intent(Intent.ACTION_VIEW, navUri).apply { setPackage("com.google.android.apps.maps") }
    runCatching {
        context.startActivity(navIntent)
    }.onFailure {
        val webUri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${safe.first},${safe.second}")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, webUri)) }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun RegisterMapViewScreen(
    snapshot: RegistersSnapshot,
    initialFilter: RegisterMapFilter = RegisterMapFilter.ALL,
    focusPinId: String? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(initialFilter) }
    var activeLayer by remember { mutableStateOf("hybrid") }
    var mapReady by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var selectedPin by remember { mutableStateOf<RegisterMapPin?>(null) }
    var isLocating by remember { mutableStateOf(false) }

    val allPins = remember(snapshot) { buildRegisterMapPins(snapshot) }
    val pinsJson = remember(allPins) {
        JSONArray().apply { allPins.forEach { put(it.toJson()) } }.toString()
    }
    val visibleCount = remember(allPins, activeFilter) {
        if (activeFilter == RegisterMapFilter.ALL) allPins.size
        else allPins.count { it.registerKey == activeFilter.key }
    }

    val latestAllPins by rememberUpdatedState(allPins)
    val latestPinsJson by rememberUpdatedState(pinsJson)
    val latestFilter by rememberUpdatedState(activeFilter)
    val latestFocusPinId by rememberUpdatedState(focusPinId)

    fun evalJs(script: String) {
        val wv = webViewRef ?: return
        wv.post { runCatching { wv.evaluateJavascript(script, null) } }
    }

    fun triggerMyLocation() {
        isLocating = true
        RegisterHelpers.fetchHighAccuracyGps(
            context = context,
            onResult = { lat, lng, acc ->
                isLocating = false
                if (parseValidLatLng(lat, lng) != null) {
                    evalJs("window.setMyLocation && window.setMyLocation($lat, $lng);")
                    Toast.makeText(context, "તમારું લોકેશન મળ્યું (±${acc.toInt()}m)", Toast.LENGTH_SHORT).show()
                }
            },
            onFailure = { msg ->
                isLocating = false
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        )
    }

    val locPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val ok = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (ok) triggerMyLocation()
        else Toast.makeText(context, "લોકેશન પરવાનગી આપો.", Toast.LENGTH_SHORT).show()
    }

    BackHandler {
        if (selectedPin != null) selectedPin = null else onBack()
    }

    // Re-sync pins and force delayed invalidateSize() whenever map becomes ready or filter/data updates
    LaunchedEffect(mapReady, pinsJson) {
        if (mapReady) {
            evalJs(
                "window.updateRegisterMap && window.updateRegisterMap(" +
                    "${JSONObject.quote(pinsJson)}, ${JSONObject.quote(activeFilter.key)}, true, " +
                    "${if (focusPinId != null) JSONObject.quote(focusPinId) else "null"});"
            )
            delay(180L)
            evalJs("window.registerMapInvalidate && window.registerMapInvalidate();")
            delay(150L)
            evalJs("window.registerMapInvalidate && window.registerMapInvalidate();")
        }
    }

    LaunchedEffect(mapReady, activeFilter) {
        if (mapReady) {
            evalJs("window.setRegisterFilter && window.setRegisterFilter(${JSONObject.quote(activeFilter.key)});")
        }
    }

    LaunchedEffect(mapReady, activeLayer) {
        if (mapReady) {
            evalJs("window.setRegisterLayer && window.setRegisterLayer(${JSONObject.quote(activeLayer)});")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.removeJavascriptInterface("RegisterMapBridge")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(RegDeepGreen)
    ) {
        RegisterTopHeader(
            title = "રજિસ્ટર મેપ વ્યુ",
            subtitle = "Google Satellite Hybrid • $visibleCount પિન",
            accentColor = RegDeepGreen,
            onBack = onBack,
            rightAction = {
                Surface(
                    onClick = { activeLayer = if (activeLayer == "hybrid") "osm" else "hybrid" },
                    shape = RoundedCornerShape(10.dp),
                    color = RegRoyalGold,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .heightIn(min = 40.dp)
                        .testTag("register_map_layer_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            imageVector = if (activeLayer == "hybrid") Icons.Filled.Layers else Icons.Filled.SatelliteAlt,
                            contentDescription = "લેયર બદલો",
                            tint = RegDeepGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (activeLayer == "hybrid") "સેટેલાઈટ" else "OSM",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = RegDeepGreen
                        )
                    }
                }
            }
        )

        // Filter bar: બધા | હદબાણ | રેસ્ક્યુ | મારણ | અવલોકન
        Surface(color = RegCreamWhite, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RegisterMapFilter.entries.forEach { filter ->
                    val count = if (filter == RegisterMapFilter.ALL) allPins.size
                    else allPins.count { it.registerKey == filter.key }
                    val selected = activeFilter == filter
                    Surface(
                        onClick = { activeFilter = filter },
                        shape = RoundedCornerShape(20.dp),
                        color = if (selected) filter.color else Color.White,
                        border = BorderStroke(1.2.dp, if (selected) RegRoyalGold else filter.color.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("map_filter_${filter.key.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) RegRoyalGoldSoft else filter.color)
                            )
                            Text(
                                text = "${filter.labelGu} ($count)",
                                fontFamily = GujaratiFontFamily,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) Color.White else RegDeepGreen,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Full-height Leaflet map container with guaranteed minHeight 420.dp
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .heightIn(min = 420.dp)
                .background(RegDeepGreen)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        setBackgroundColor(AndroidColor.rgb(11, 54, 36))
                        setOnTouchListener { v, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN ->
                                    v.parent?.requestDisallowInterceptTouchEvent(true)
                                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                    v.parent?.requestDisallowInterceptTouchEvent(false)
                            }
                            false
                        }
                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            databaseEnabled = false
                            setSupportZoom(false)
                            builtInZoomControls = false
                            displayZoomControls = false
                            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            cacheMode = WebSettings.LOAD_DEFAULT
                        }
                        addJavascriptInterface(object {
                            @JavascriptInterface
                            fun onMapReady() {
                                post {
                                    mapReady = true
                                    evalJs(
                                        "window.updateRegisterMap && window.updateRegisterMap(" +
                                            "${JSONObject.quote(latestPinsJson)}, ${JSONObject.quote(latestFilter.key)}, true, " +
                                            "${if (latestFocusPinId != null) JSONObject.quote(latestFocusPinId) else "null"});"
                                    )
                                    postDelayed({ evalJs("window.registerMapInvalidate && window.registerMapInvalidate();") }, 150L)
                                    postDelayed({ evalJs("window.registerMapInvalidate && window.registerMapInvalidate();") }, 300L)
                                }
                            }

                            @JavascriptInterface
                            fun onViewDetail(pinId: String) {
                                post {
                                    selectedPin = latestAllPins.firstOrNull { it.id == pinId }
                                }
                            }

                            @JavascriptInterface
                            fun onOpenDirections(lat: Double, lng: Double) {
                                post {
                                    openGoogleMapsDirections(context, lat, lng)
                                }
                            }

                            @JavascriptInterface
                            fun onLayerFallback(layerKey: String) {
                                post {
                                    activeLayer = layerKey
                                    Toast.makeText(context, "ઓપનસ્ટ્રીટમેપ (OSM) ફોલબેક ચાલુ કર્યું.", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }, "RegisterMapBridge")

                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val uri = request?.url ?: return null
                                return GisTileCache.interceptRequest(
                                    context = ctx.applicationContext,
                                    uri = uri,
                                    offlineCachingEnabled = true
                                )
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.postDelayed({
                                    evalJs("window.registerMapInvalidate && window.registerMapInvalidate();")
                                }, 150L)
                                view?.postDelayed({
                                    evalJs("window.registerMapInvalidate && window.registerMapInvalidate();")
                                }, 300L)
                            }
                        }

                        webViewRef = this
                        loadUrl(REGISTER_MAP_URL)
                    }
                },
                update = { wv -> webViewRef = wv }
            )

            // Right-side map controls: ◎ (My Location), +, -, Fit-All
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MapControlButton(
                    icon = Icons.Filled.GpsFixed,
                    contentDescription = "મારું લોકેશન",
                    isLoading = isLocating,
                    testTag = "map_my_location_btn",
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        if (granted) triggerMyLocation()
                        else locPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    }
                )
                MapControlButton(
                    icon = Icons.Filled.Add,
                    contentDescription = "ઝૂમ ઈન",
                    testTag = "map_zoom_in_btn",
                    onClick = { evalJs("window.registerMapZoomIn && window.registerMapZoomIn();") }
                )
                MapControlButton(
                    icon = Icons.Filled.Remove,
                    contentDescription = "ઝૂમ આઉટ",
                    testTag = "map_zoom_out_btn",
                    onClick = { evalJs("window.registerMapZoomOut && window.registerMapZoomOut();") }
                )
                MapControlButton(
                    icon = Icons.Filled.CenterFocusStrong,
                    contentDescription = "બધા પિન ફિટ કરો",
                    testTag = "map_fit_all_btn",
                    onClick = { evalJs("window.registerMapFitAll && window.registerMapFitAll();") }
                )
            }

            // Bottom legend / status pill respecting navigation bars
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RegDeepGreen.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, RegRoyalGold),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .windowInsetsPadding(WindowInsets.navigationBars)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (visibleCount == 0) {
                        Text(
                            text = "કોઈ GPS પિન નથી • ગિરનાર અભ્યારણ (21.5049, 70.4785)",
                            fontFamily = GujaratiFontFamily,
                            fontSize = 11.sp,
                            color = RegRoyalGoldSoft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        LegendDot("હદબાણ", Color(0xFF0B3624), border = Color.White)
                        LegendDot("રેસ્ક્યુ", Color(0xFFC62828))
                        LegendDot("મારણ", Color(0xFF16425B))
                        LegendDot("અવલોકન", Color(0xFFD97706))
                    }
                }
            }
        }
    }

    // In-app detail dialog when tapping "વિગત જુઓ" in popup
    selectedPin?.let { pin ->
        val pinColor = when (pin.registerKey) {
            "HADBAN" -> RegHadbanColor
            "RESCUE" -> Color(0xFFC62828)
            "MARAAN" -> Color(0xFF16425B)
            else -> Color(0xFFD97706)
        }
        AlertDialog(
            onDismissRequest = { selectedPin = null },
            containerColor = RegCreamWhite,
            shape = RoundedCornerShape(18.dp),
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(color = pinColor, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = pin.registerLabel,
                            fontFamily = GujaratiFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = pin.title,
                        fontFamily = GujaratiFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = RegDeepGreen
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (pin.statusBadge.isNotBlank()) {
                        Text(
                            text = pin.statusBadge,
                            fontFamily = GujaratiFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            color = if (pin.isDamaged) Color(0xFFDC2626) else pinColor
                        )
                    }
                    if (pin.dateTime.isNotBlank()) {
                        Text("તારીખ / સમય: ${pin.dateTime}", fontFamily = GujaratiFontFamily, fontSize = 12.sp, color = Color(0xFF334155))
                    }
                    if (pin.detailsText.isNotBlank()) {
                        Text(pin.detailsText, fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color(0xFF1E293B))
                    }
                    Surface(
                        color = Color.White,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, RegRoyalGold.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "GPS: ${pin.gpsText()}",
                            style = RegTabularStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = RegDeepGreen,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    if (pin.photoPath.isNotBlank() && File(pin.photoPath).exists()) {
                        Box(modifier = Modifier.size(120.dp).clip(RoundedCornerShape(10.dp))) {
                            PhotoPreviewThumb(pin.photoPath, pin.title)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { openGoogleMapsDirections(context, pin.lat, pin.lng) },
                    colors = ButtonDefaults.buttonColors(containerColor = RegDeepGreen),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Directions, contentDescription = null, tint = RegRoyalGoldSoft, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Google Maps રસ્તો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        RegisterHelpers.shareText(
                            context,
                            "${pin.registerLabel}\n${pin.title}\n${pin.detailsText}\nGPS: ${pin.gpsText()}\nhttps://maps.google.com/?q=${pin.lat},${pin.lng}"
                        )
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("શેર કરો", fontFamily = GujaratiFontFamily, color = RegDeepGreen, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun MapControlButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    testTag: String,
    isLoading: Boolean = false,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = RegDeepGreen.copy(alpha = 0.94f),
        border = BorderStroke(1.3.dp, RegRoyalGold),
        shadowElevation = 5.dp,
        modifier = Modifier
            .size(48.dp)
            .testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            if (isLoading) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = RegRoyalGoldSoft, strokeWidth = 2.dp)
            } else {
                Icon(icon, contentDescription = contentDescription, tint = RegRoyalGoldSoft, modifier = Modifier.size(21.dp))
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color, border: Color = RegRoyalGoldSoft) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
                .padding(0.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = color,
                border = BorderStroke(1.dp, border),
                modifier = Modifier.fillMaxSize()
            ) {}
        }
        Text(
            text = label,
            fontFamily = GujaratiFontFamily,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1
        )
    }
}
