package com.example.ui.map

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
import com.example.util.BoundaryPoint
import com.example.util.GisTileCache
import com.example.util.KmlGridCell
import com.example.util.PatrolObservation
import com.example.util.PatrolStayPoint
import com.example.util.SmartTrackPoint
import org.json.JSONArray
import org.json.JSONObject

enum class GisMapLayer(val key: String, val labelGu: String) {
    HYBRID("hybrid", "Google Satellite Hybrid"),
    TERRAIN("terrain", "Google Terrain"),
    OSM("osm", "OpenStreetMap")
}

data class GisBeatOverlay(
    val id: String,
    val name: String,
    val colorHex: String,
    val visible: Boolean,
    val polygons: List<List<BoundaryPoint>>,
    val lineStrings: List<List<BoundaryPoint>>,
    val buffer: List<BoundaryPoint>,
    val gridCells: List<KmlGridCell> = emptyList()
)

data class GisCustomLayerOverlay(
    val id: String,
    val name: String,
    val colorHex: String,
    val visible: Boolean,
    val placemarks: List<com.example.util.StyledGisPlacemark> = emptyList(),
    val lines: List<com.example.util.StyledGisLine> = emptyList(),
    val polygons: List<com.example.util.StyledGisPolygon> = emptyList()
)

data class GisPillarItem(
    val id: String,
    val name: String,
    val lat: Double,
    val lng: Double,
    val colorHex: String = "#FFFFFF"
)

data class GisMarkerItem(
    val id: String,
    val kind: String, // WATER, NAKA, WILDLIFE, FLORA, SOS, OBS
    val label: String,
    val lat: Double,
    val lng: Double,
    val colorHex: String,
    val isAlert: Boolean = false
)

data class GisLiveLocation(
    val lat: Double,
    val lng: Double,
    val accuracyMeters: Float = 0f,
    val altitudeMeters: Double = 0.0
)

data class GisReturnLine(
    val fromLat: Double,
    val fromLng: Double,
    val toLat: Double,
    val toLng: Double,
    val label: String = "Start"
)

data class GisActiveTrackOverlay(
    val points: List<SmartTrackPoint>,
    val stayPoints: List<PatrolStayPoint> = emptyList(),
    val observations: List<PatrolObservation> = emptyList()
)

data class GisReplayOverlay(
    val points: List<SmartTrackPoint>,
    val playedIndex: Int,
    val stayPoints: List<PatrolStayPoint> = emptyList(),
    val observations: List<PatrolObservation> = emptyList()
)

@Stable
class GisMapController {
    internal var webView: WebView? = null
    internal var isReady: Boolean = false
    private var pendingCenter: Triple<Double, Double, Int>? = null

    fun setLayer(layer: GisMapLayer) {
        evalJs("window.setGisLayer && window.setGisLayer(${JSONObject.quote(layer.key)});")
    }

    fun zoomIn() {
        evalJs("window.gisZoomIn && window.gisZoomIn();")
    }

    fun zoomOut() {
        evalJs("window.gisZoomOut && window.gisZoomOut();")
    }

    fun centerOn(lat: Double, lng: Double, zoom: Int = 16) {
        if (!isReady || webView == null) {
            pendingCenter = Triple(lat, lng, zoom)
            return
        }
        evalJs("window.gisCenterOn && window.gisCenterOn($lat, $lng, $zoom);")
    }

    internal fun flushPendingCenter() {
        val target = pendingCenter ?: return
        pendingCenter = null
        evalJs("window.gisCenterOn && window.gisCenterOn(${target.first}, ${target.second}, ${target.third});")
    }

    fun fitBounds(points: List<BoundaryPoint>) {
        if (points.isEmpty()) return
        val arr = JSONArray()
        points.forEach { p ->
            arr.put(JSONArray().put(p.lat).put(p.lng))
        }
        evalJs("window.gisFitBounds && window.gisFitBounds(${JSONObject.quote(arr.toString())});")
    }

    fun setMeasureMode(active: Boolean) {
        evalJs("window.setMeasureMode && window.setMeasureMode($active);")
    }

    fun startMeasureFrom(lat: Double, lng: Double) {
        evalJs("window.startMeasureFrom && window.startMeasureFrom($lat, $lng);")
    }

    fun undoMeasurePoint() {
        evalJs("window.undoMeasurePoint && window.undoMeasurePoint();")
    }

    fun clearMeasure() {
        evalJs("window.clearMeasure && window.clearMeasure();")
    }

    fun updateHeading(azimuthDeg: Float) {
        evalJs("window.updateHeading && window.updateHeading(${azimuthDeg});")
    }

    fun updateReplayProgress(index: Int) {
        evalJs("window.updateReplayProgress && window.updateReplayProgress($index);")
    }

    fun set3DMode(enabled: Boolean) {
        evalJs("window.set3DMode && window.set3DMode($enabled);")
    }

    fun invalidateSize() {
        evalJs("window.gisInvalidateSize && window.gisInvalidateSize();")
    }

    internal fun pushStateJson(json: String) {
        evalJs("window.updateGisState && window.updateGisState(${JSONObject.quote(json)});")
    }

    private fun evalJs(script: String) {
        val wv = webView ?: return
        if (!isReady) return
        wv.post {
            runCatching { wv.evaluateJavascript(script, null) }
        }
    }
}

@Composable
fun rememberGisMapController(): GisMapController {
    return remember { GisMapController() }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun GirnarLeafletMapView(
    controller: GisMapController,
    layer: GisMapLayer,
    beats: List<GisBeatOverlay>,
    markers: List<GisMarkerItem>,
    modifier: Modifier = Modifier,
    pillars: List<GisPillarItem> = emptyList(),
    customGisLayers: List<GisCustomLayerOverlay> = emptyList(),
    coveredGridIds: Set<String> = emptySet(),
    savedTracks: List<List<SmartTrackPoint>> = emptyList(),
    activeTrack: GisActiveTrackOverlay? = null,
    liveLocation: GisLiveLocation? = null,
    headingDegrees: Float = 0f,
    returnLine: GisReturnLine? = null,
    replay: GisReplayOverlay? = null,
    offlineCachingEnabled: Boolean = true,
    isOnline: Boolean = true,
    onMarkerClick: (String) -> Unit = {},
    onPillarClick: (String) -> Unit = {},
    onMapTap: (Double, Double) -> Unit = { _, _ -> },
    onMapLongPress: (Double, Double) -> Unit = { _, _ -> },
    onMeasureUpdated: (totalMeters: Double, pointCount: Int) -> Unit = { _, _ -> },
    onMeasureAreaUpdated: (totalMeters: Double, pointCount: Int, areaSqMeters: Double) -> Unit = { _, _, _ -> }
) {
    val latestMarkerClick by rememberUpdatedState(onMarkerClick)
    val latestPillarClick by rememberUpdatedState(onPillarClick)
    val latestMapTap by rememberUpdatedState(onMapTap)
    val latestMapLongPress by rememberUpdatedState(onMapLongPress)
    val latestMeasureUpdated by rememberUpdatedState(onMeasureUpdated)
    val latestMeasureAreaUpdated by rememberUpdatedState(onMeasureAreaUpdated)
    val latestCachingEnabled by rememberUpdatedState(offlineCachingEnabled)
    var mapReady by remember { mutableStateOf(false) }

    val stateJson = remember(
        layer, beats, markers, pillars, customGisLayers, coveredGridIds, savedTracks, activeTrack,
        liveLocation, returnLine, replay != null
    ) {
        buildMapStateJson(
            layer = layer,
            beats = beats,
            markers = markers,
            pillars = pillars,
            customGisLayers = customGisLayers,
            coveredGridIds = coveredGridIds,
            savedTracks = savedTracks,
            activeTrack = activeTrack,
            liveLocation = liveLocation,
            headingDegrees = headingDegrees,
            returnLine = returnLine,
            replay = replay
        )
    }
    val latestStateJson by rememberUpdatedState(stateJson)

    LaunchedEffect(mapReady, stateJson) {
        if (mapReady) {
            controller.pushStateJson(stateJson)
        }
    }

    LaunchedEffect(mapReady, headingDegrees) {
        if (mapReady) {
            controller.updateHeading(headingDegrees)
        }
    }

    LaunchedEffect(mapReady, replay?.playedIndex) {
        if (mapReady && replay != null) {
            controller.updateReplayProgress(replay.playedIndex)
        }
    }

    LaunchedEffect(mapReady, layer) {
        if (mapReady) {
            controller.setLayer(layer)
        }
    }

    LaunchedEffect(isOnline) {
        controller.webView?.settings?.cacheMode = if (isOnline) {
            WebSettings.LOAD_DEFAULT
        } else {
            WebSettings.LOAD_CACHE_ELSE_NETWORK
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            controller.webView = null
            controller.isReady = false
            runCatching {
                webViewRef?.stopLoading()
                webViewRef?.removeJavascriptInterface("AndroidGisBridge")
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
                setBackgroundColor(AndroidColor.rgb(26, 58, 42))

                setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN -> {
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                        }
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
                    cacheMode = if (isOnline) WebSettings.LOAD_DEFAULT else WebSettings.LOAD_CACHE_ELSE_NETWORK
                }

                addJavascriptInterface(object {
                    @JavascriptInterface
                    fun onMapReady() {
                        post {
                            controller.isReady = true
                            mapReady = true
                            controller.pushStateJson(latestStateJson)
                            controller.invalidateSize()
                            controller.flushPendingCenter()
                        }
                    }

                    @JavascriptInterface
                    fun onMarkerClick(markerId: String) {
                        post { latestMarkerClick(markerId) }
                    }

                    @JavascriptInterface
                    fun onPillarClick(pillarId: String) {
                        post { latestPillarClick(pillarId) }
                    }

                    @JavascriptInterface
                    fun onMapTap(lat: Double, lng: Double) {
                        post { latestMapTap(lat, lng) }
                    }

                    @JavascriptInterface
                    fun onMapLongPress(lat: Double, lng: Double) {
                        post { latestMapLongPress(lat, lng) }
                    }

                    @JavascriptInterface
                    fun onMeasureUpdated(totalMeters: Double, pointCount: Int) {
                        post {
                            latestMeasureUpdated(totalMeters, pointCount)
                            latestMeasureAreaUpdated(totalMeters, pointCount, 0.0)
                        }
                    }

                    @JavascriptInterface
                    fun onMeasureUpdatedWithArea(totalMeters: Double, pointCount: Int, areaSqMeters: Double) {
                        post {
                            latestMeasureUpdated(totalMeters, pointCount)
                            latestMeasureAreaUpdated(totalMeters, pointCount, areaSqMeters)
                        }
                    }
                }, "AndroidGisBridge")

                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val uri = request?.url ?: return null
                        return GisTileCache.interceptRequest(
                            context = context.applicationContext,
                            uri = uri,
                            offlineCachingEnabled = latestCachingEnabled
                        )
                    }

                    override fun onPageFinished(view: WebView?, url: String?) {
                        super.onPageFinished(view, url)
                        controller.invalidateSize()
                    }
                }

                controller.webView = this
                webViewRef = this
                loadUrl(GisTileCache.MAP_URL)
            }
        },
        update = { wv ->
            controller.webView = wv
        }
    )
}

private fun buildMapStateJson(
    layer: GisMapLayer,
    beats: List<GisBeatOverlay>,
    markers: List<GisMarkerItem>,
    pillars: List<GisPillarItem>,
    customGisLayers: List<GisCustomLayerOverlay>,
    coveredGridIds: Set<String>,
    savedTracks: List<List<SmartTrackPoint>>,
    activeTrack: GisActiveTrackOverlay?,
    liveLocation: GisLiveLocation?,
    headingDegrees: Float,
    returnLine: GisReturnLine?,
    replay: GisReplayOverlay?
): String {
    val root = JSONObject()
    root.put("layer", layer.key)

    val beatsArr = JSONArray()
    beats.forEach { beat ->
        val bObj = JSONObject()
        bObj.put("id", beat.id)
        bObj.put("name", beat.name)
        bObj.put("color", "#FACC15")
        bObj.put("visible", beat.visible)

        val polysArr = JSONArray()
        beat.polygons.forEach { poly -> polysArr.put(encodeBoundaryPoints(poly)) }
        bObj.put("polygons", polysArr)

        val linesArr = JSONArray()
        beat.lineStrings.forEach { ls -> linesArr.put(encodeBoundaryPoints(ls)) }
        bObj.put("lineStrings", linesArr)

        if (beat.buffer.size >= 3) {
            bObj.put("buffer", encodeBoundaryPoints(beat.buffer))
        }
        beatsArr.put(bObj)
    }
    root.put("beats", beatsArr)

    val pillarsArr = JSONArray()
    pillars.forEach { p ->
        pillarsArr.put(
            JSONObject()
                .put("id", p.id)
                .put("name", p.name)
                .put("lat", p.lat)
                .put("lng", p.lng)
                .put("color", p.colorHex)
        )
    }
    root.put("pillars", pillarsArr)

    val customArr = JSONArray()
    customGisLayers.forEach { cl ->
        if (!cl.visible) return@forEach
        val obj = JSONObject()
        obj.put("id", cl.id)
        obj.put("name", cl.name)
        obj.put("color", cl.colorHex)
        obj.put("visible", true)

        val pms = JSONArray()
        cl.placemarks.forEach { pm ->
            pms.put(
                JSONObject()
                    .put("id", pm.id)
                    .put("name", pm.name)
                    .put("description", pm.description)
                    .put("lat", pm.lat)
                    .put("lng", pm.lng)
                    .put("color", pm.colorHex)
                    .put("iconHint", pm.iconHint)
            )
        }
        obj.put("placemarks", pms)

        val lns = JSONArray()
        cl.lines.forEach { ln ->
            if (ln.points.size >= 2) {
                lns.put(
                    JSONObject()
                        .put("id", ln.id)
                        .put("name", ln.name)
                        .put("color", ln.colorHex)
                        .put("width", ln.width)
                        .put("points", encodeBoundaryPoints(ln.points))
                )
            }
        }
        obj.put("lines", lns)

        val pgs = JSONArray()
        cl.polygons.forEach { pg ->
            if (pg.points.size >= 3) {
                pgs.put(
                    JSONObject()
                        .put("id", pg.id)
                        .put("name", pg.name)
                        .put("strokeColor", pg.strokeColorHex)
                        .put("fillColor", pg.fillColorHex)
                        .put("points", encodeBoundaryPoints(pg.points))
                )
            }
        }
        obj.put("polygons", pgs)
        customArr.put(obj)
    }
    root.put("customLayers", customArr)

    val markersArr = JSONArray()
    markers.forEach { m ->
        markersArr.put(
            JSONObject()
                .put("id", m.id)
                .put("kind", m.kind)
                .put("label", m.label)
                .put("lat", m.lat)
                .put("lng", m.lng)
                .put("color", m.colorHex)
                .put("isAlert", m.isAlert)
        )
    }
    root.put("markers", markersArr)

    val savedArr = JSONArray()
    savedTracks.take(8).forEach { track ->
        if (track.size >= 2) {
            val step = (track.size / 120).coerceAtLeast(1)
            val tArr = JSONArray()
            var i = 0
            while (i < track.size) {
                tArr.put(JSONArray().put(track[i].lat).put(track[i].lng))
                i += step
            }
            val last = track.last()
            tArr.put(JSONArray().put(last.lat).put(last.lng))
            savedArr.put(tArr)
        }
    }
    root.put("savedTracks", savedArr)

    if (activeTrack != null) {
        val atObj = JSONObject()
        val ptsArr = JSONArray()
        activeTrack.points.forEach { p ->
            ptsArr.put(JSONArray().put(p.lat).put(p.lng))
        }
        atObj.put("points", ptsArr)
        atObj.put("stayPoints", encodeStayPoints(activeTrack.stayPoints))
        atObj.put("observations", encodeObservations(activeTrack.observations))
        root.put("activeTrack", atObj)
    }

    if (returnLine != null) {
        root.put(
            "returnLine",
            JSONObject()
                .put("from", JSONArray().put(returnLine.fromLat).put(returnLine.fromLng))
                .put("to", JSONArray().put(returnLine.toLat).put(returnLine.toLng))
                .put("label", returnLine.label)
        )
    }

    if (liveLocation != null && (liveLocation.lat != 0.0 || liveLocation.lng != 0.0)) {
        root.put(
            "liveLocation",
            JSONObject()
                .put("lat", liveLocation.lat)
                .put("lng", liveLocation.lng)
                .put("accuracy", liveLocation.accuracyMeters.toDouble())
                .put("heading", headingDegrees.toDouble())
        )
    }

    if (replay != null) {
        val rObj = JSONObject()
        val rPts = JSONArray()
        replay.points.forEach { p ->
            rPts.put(JSONArray().put(p.lat).put(p.lng))
        }
        rObj.put("points", rPts)
        rObj.put("playedIndex", replay.playedIndex)
        rObj.put("stayPoints", encodeStayPoints(replay.stayPoints))
        rObj.put("observations", encodeObservations(replay.observations))
        root.put("replay", rObj)
    }

    return root.toString()
}

private fun encodeBoundaryPoints(points: List<BoundaryPoint>): JSONArray {
    val arr = JSONArray()
    points.forEach { p -> arr.put(JSONArray().put(p.lat).put(p.lng)) }
    return arr
}

private fun encodeStayPoints(stays: List<PatrolStayPoint>): JSONArray {
    val arr = JSONArray()
    stays.forEach { st ->
        arr.put(
            JSONObject()
                .put("lat", st.lat)
                .put("lng", st.lng)
                .put("label", "સ્ટે (${st.durationMinutes} મિ.) ${st.startTime}–${st.endTime}")
        )
    }
    return arr
}

private fun encodeObservations(obs: List<PatrolObservation>): JSONArray {
    val arr = JSONArray()
    obs.forEach { o ->
        arr.put(
            JSONObject()
                .put("lat", o.lat)
                .put("lng", o.lng)
                .put("label", "[${o.timestamp}] ${o.category}: ${o.note}")
        )
    }
    return arr
}
