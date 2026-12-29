package com.example.ui.gpstracking

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.local.BeatBoundaryEntity
import com.example.data.local.StaffGpsLocationEntity
import com.example.data.local.StaffGpsStatusEntity
import com.example.ui.map.GisMapLayer
import com.example.ui.map.GisPillarItem
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GisTileCache
import com.example.util.GpsOutOfBeatEvent
import com.example.util.GpsStoppageEvent
import com.example.util.StaffGpsAnalyticsEngine
import org.json.JSONArray
import org.json.JSONObject

private const val STAFF_GPS_MAP_URL = "https://gis.local/assets/staff_gps_map.html"

data class StaffGpsPlaybackMarker(
    val lat: Double,
    val lng: Double,
    val label: String,
    val colorHex: String
)

@Stable
class StaffGpsMapController {
    internal var webView: WebView? = null
    internal var isReady: Boolean = false

    fun setLayer(layer: GisMapLayer) {
        evalJs("window.setStaffGpsLayer && window.setStaffGpsLayer(${JSONObject.quote(layer.key)});")
    }

    fun zoomIn() = evalJs("window.staffGpsZoomIn && window.staffGpsZoomIn();")
    fun zoomOut() = evalJs("window.staffGpsZoomOut && window.staffGpsZoomOut();")
    fun fitAll() = evalJs("window.staffGpsFitAll && window.staffGpsFitAll();")
    fun invalidateSize() = evalJs("window.staffGpsInvalidate && window.staffGpsInvalidate();")

    fun centerOn(lat: Double, lng: Double, zoom: Int = 15) {
        evalJs("window.staffGpsCenterOn && window.staffGpsCenterOn($lat, $lng, $zoom);")
    }

    fun updatePlaybackMarker(marker: StaffGpsPlaybackMarker?) {
        if (marker == null) {
            evalJs("window.clearPlaybackPoint && window.clearPlaybackPoint();")
        } else {
            evalJs(
                "window.updatePlaybackPoint && window.updatePlaybackPoint(" +
                    "${marker.lat}, ${marker.lng}, ${JSONObject.quote(marker.label)}, ${JSONObject.quote(marker.colorHex)});"
            )
        }
    }

    internal fun pushStateJson(json: String) {
        evalJs("window.updateStaffGpsState && window.updateStaffGpsState(${JSONObject.quote(json)});")
    }

    private fun evalJs(script: String) {
        val wv = webView ?: return
        if (!isReady) return
        wv.post { runCatching { wv.evaluateJavascript(script, null) } }
    }
}

@Composable
fun rememberStaffGpsMapController(): StaffGpsMapController = remember { StaffGpsMapController() }

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun StaffGpsLeafletMapView(
    controller: StaffGpsMapController,
    layer: GisMapLayer,
    statuses: List<StaffGpsStatusEntity>,
    locations: List<StaffGpsLocationEntity>,
    boundaries: List<BeatBoundaryEntity>,
    pillars: List<GisPillarItem>,
    stoppages: List<GpsStoppageEvent>,
    outOfBeatAlerts: List<GpsOutOfBeatEvent>,
    showBoundaries: Boolean,
    showRoutes: Boolean,
    showHeatmap: Boolean,
    playbackMarker: StaffGpsPlaybackMarker?,
    modifier: Modifier = Modifier,
    onStaffPinClick: (String) -> Unit = {}
) {
    val latestPinClick by rememberUpdatedState(onStaffPinClick)
    var mapReady by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val stateJson = remember(
        layer, statuses, locations, boundaries, pillars, stoppages, outOfBeatAlerts,
        showBoundaries, showRoutes, showHeatmap
    ) {
        buildStaffGpsMapJson(
            layer = layer,
            statuses = statuses,
            locations = locations,
            boundaries = boundaries,
            pillars = pillars,
            stoppages = stoppages,
            outOfBeatAlerts = outOfBeatAlerts,
            showBoundaries = showBoundaries,
            showRoutes = showRoutes,
            showHeatmap = showHeatmap
        )
    }
    val latestStateJson by rememberUpdatedState(stateJson)

    LaunchedEffect(mapReady, stateJson) {
        if (mapReady) controller.pushStateJson(stateJson)
    }

    LaunchedEffect(mapReady, layer) {
        if (mapReady) controller.setLayer(layer)
    }

    LaunchedEffect(mapReady, playbackMarker) {
        if (mapReady) controller.updatePlaybackMarker(playbackMarker)
    }

    DisposableEffect(Unit) {
        onDispose {
            controller.webView = null
            controller.isReady = false
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.removeJavascriptInterface("StaffGpsBridge")
                webViewRef?.destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(AndroidColor.rgb(20, 45, 32))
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
                            controller.isReady = true
                            mapReady = true
                            controller.pushStateJson(latestStateJson)
                            controller.invalidateSize()
                        }
                    }

                    @JavascriptInterface
                    fun onStaffPinClick(staffId: String) {
                        post { latestPinClick(staffId) }
                    }
                }, "StaffGpsBridge")

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        return GisTileCache.interceptRequest(
                            context = context.applicationContext,
                            uri = uri,
                            offlineCachingEnabled = true
                        )
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        controller.invalidateSize()
                    }
                }
                controller.webView = this
                webViewRef = this
                loadUrl(STAFF_GPS_MAP_URL)
            }
        },
        update = { wv -> controller.webView = wv }
    )
}

private fun buildStaffGpsMapJson(
    layer: GisMapLayer,
    statuses: List<StaffGpsStatusEntity>,
    locations: List<StaffGpsLocationEntity>,
    boundaries: List<BeatBoundaryEntity>,
    pillars: List<GisPillarItem>,
    stoppages: List<GpsStoppageEvent>,
    outOfBeatAlerts: List<GpsOutOfBeatEvent>,
    showBoundaries: Boolean,
    showRoutes: Boolean,
    showHeatmap: Boolean
): String {
    val now = System.currentTimeMillis()
    val root = JSONObject()
        .put("layer", layer.key)
        .put("showBoundaries", showBoundaries)
        .put("showRoutes", showRoutes)
        .put("showHeatmap", showHeatmap)

    // Boundaries
    val bArr = JSONArray()
    boundaries.forEach { b ->
        val pts = GeoFenceAndBoundaryEngine.decodePointsJson(b.pointsJson)
        if (pts.size < 3) return@forEach
        val ring = JSONArray()
        pts.forEach { p -> ring.put(JSONArray().put(p.lat).put(p.lng)) }
        bArr.put(
            JSONObject()
                .put("id", b.id)
                .put("name", b.beatName)
                .put("colorHex", b.colorHex.ifBlank { "#FACC15" })
                .put("polygons", JSONArray().put(ring))
        )
    }
    root.put("boundaries", bArr)

    // Pillars
    val pArr = JSONArray()
    pillars.forEach { p ->
        pArr.put(JSONObject().put("name", p.name).put("lat", p.lat).put("lng", p.lng))
    }
    root.put("pillars", pArr)

    // Routes grouped by staff
    val rArr = JSONArray()
    locations.filter { !it.isDriftFiltered }
        .sortedBy { it.timestamp }
        .groupBy { it.staffId }
        .forEach { (sid, pts) ->
            if (pts.isEmpty()) return@forEach
            val color = statuses.firstOrNull { it.staffId == sid }?.routeColorHex
                ?: StaffGpsAnalyticsEngine.pickRouteColorHex(sid)
            val arrPts = JSONArray()
            // Downsample gracefully only if huge (>400 pts) to keep WebView snappy
            val step = (pts.size / 400).coerceAtLeast(1)
            pts.forEachIndexed { idx, pt ->
                if (idx == 0 || idx == pts.lastIndex || idx % step == 0) {
                    arrPts.put(
                        JSONObject()
                            .put("lat", pt.latitude)
                            .put("lng", pt.longitude)
                            .put("time", StaffGpsAnalyticsEngine.formatIstTime(pt.timestamp))
                    )
                }
            }
            rArr.put(
                JSONObject()
                    .put("staffId", sid)
                    .put("staffName", StaffGpsAnalyticsEngine.stripMarkdownStars(pts.first().staffName))
                    .put("beatId", pts.first().beatId)
                    .put("colorHex", color)
                    .put("distanceKm", StaffGpsAnalyticsEngine.calculateDistanceKm(pts))
                    .put("points", arrPts)
            )
        }
    root.put("routes", rArr)

    // Staff live/last-known pins
    val sArr = JSONArray()
    statuses.forEach { s ->
        if (s.latitude == 0.0 && s.longitude == 0.0) return@forEach
        val ageMs = if (s.lastLocationAt > 0L) now - s.lastLocationAt else Long.MAX_VALUE
        val isLive = s.isTrackingActive && ageMs <= StaffGpsAnalyticsEngine.ACTIVE_ONLINE_THRESHOLD_MS
        val isStale = ageMs > StaffGpsAnalyticsEngine.STALE_THRESHOLD_MS
        sArr.put(
            JSONObject()
                .put("staffId", s.staffId)
                .put("staffName", StaffGpsAnalyticsEngine.stripMarkdownStars(s.staffName))
                .put("shortName", StaffGpsAnalyticsEngine.stripMarkdownStars(s.staffName).substringBefore(" ").take(10))
                .put("designation", s.designation)
                .put("beatId", s.beatId)
                .put("lat", s.latitude)
                .put("lng", s.longitude)
                .put("accuracy", s.accuracy.toDouble())
                .put("battery", s.batteryLevel)
                .put("timeLabel", StaffGpsAnalyticsEngine.formatIstTime(s.lastLocationAt))
                .put("colorHex", s.routeColorHex.ifBlank { StaffGpsAnalyticsEngine.pickRouteColorHex(s.staffId) })
                .put("isLive", isLive)
                .put("isStale", isStale)
        )
    }
    root.put("staffPins", sArr)

    // Heat points (grid-bucketed density so it stays crisp and lightweight offline)
    val hArr = JSONArray()
    if (showHeatmap && locations.isNotEmpty()) {
        val buckets = mutableMapOf<String, Pair<Pair<Double, Double>, Int>>()
        locations.filter { !it.isDriftFiltered }.forEach { pt ->
            val key = "${(pt.latitude * 2500).toInt()}_${(pt.longitude * 2500).toInt()}"
            val prev = buckets[key]
            buckets[key] = if (prev == null) (pt.latitude to pt.longitude) to 1
            else prev.first to (prev.second + 1)
        }
        val maxCnt = (buckets.values.maxOfOrNull { it.second } ?: 1).coerceAtLeast(1)
        buckets.values.take(300).forEach { (coord, cnt) ->
            hArr.put(
                JSONObject()
                    .put("lat", coord.first)
                    .put("lng", coord.second)
                    .put("weight", cnt.toDouble() / maxCnt.toDouble())
            )
        }
    }
    root.put("heatPoints", hArr)

    // Stoppages
    val stArr = JSONArray()
    stoppages.forEach { st ->
        stArr.put(
            JSONObject()
                .put("staffName", st.staffName)
                .put("lat", st.lat)
                .put("lng", st.lng)
                .put("durationMinutes", st.durationMinutes)
                .put("timeLabel", "${StaffGpsAnalyticsEngine.formatIstTime(st.startMillis)} - ${StaffGpsAnalyticsEngine.formatIstTime(st.endMillis)}")
        )
    }
    root.put("stoppages", stArr)

    // Out of beat alerts
    val oobArr = JSONArray()
    outOfBeatAlerts.forEach { al ->
        oobArr.put(
            JSONObject()
                .put("staffName", al.staffName)
                .put("lat", al.lat)
                .put("lng", al.lng)
                .put("beatName", al.nearestBeatName)
                .put("distanceMeters", al.distanceMeters)
        )
    }
    root.put("outOfBeatAlerts", oobArr)

    return root.toString()
}
