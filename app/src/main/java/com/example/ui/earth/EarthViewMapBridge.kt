package com.example.ui.earth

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
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.example.util.GisTileCache
import org.json.JSONArray
import org.json.JSONObject

private const val EARTH_MAP_URL = "https://gis.local/assets/earth_view_map.html"

data class EarthRulerState(
    val distanceMeters: Double = 0.0,
    val areaSqMeters: Double = 0.0,
    val pointCount: Int = 0,
    val isPolygon: Boolean = false
)

@Stable
class EarthViewMapController {
    internal var webView: WebView? = null
    internal var isReady: Boolean = false

    fun setLayer(layer: EarthLayerType) =
        evalJs("window.setEarthLayer && window.setEarthLayer(${JSONObject.quote(layer.key)});")

    fun setTilt3D(enabled: Boolean) =
        evalJs("window.setEarthTilt3D && window.setEarthTilt3D($enabled);")

    fun setBearing(degrees: Float) =
        evalJs("window.setEarthBearing && window.setEarthBearing($degrees);")

    fun resetNorth() =
        evalJs("window.resetEarthNorth && window.resetEarthNorth();")

    fun zoomIn() = evalJs("window.earthZoomIn && window.earthZoomIn();")
    fun zoomOut() = evalJs("window.earthZoomOut && window.earthZoomOut();")
    fun invalidateSize() = evalJs("window.earthInvalidate && window.earthInvalidate();")

    fun flyTo(lat: Double, lng: Double, zoom: Int = 16) =
        evalJs("window.earthFlyTo && window.earthFlyTo($lat, $lng, $zoom);")

    fun setRulerMode(enabled: Boolean) =
        evalJs("window.setEarthRulerMode && window.setEarthRulerMode($enabled);")

    fun setRulerPolygon(isPolygon: Boolean) =
        evalJs("window.setEarthRulerPolygon && window.setEarthRulerPolygon($isPolygon);")

    fun undoRulerPoint() =
        evalJs("window.undoEarthRulerPoint && window.undoEarthRulerPoint();")

    fun clearRuler() =
        evalJs("window.clearEarthRuler && window.clearEarthRuler();")

    fun setDropPinMode(enabled: Boolean) =
        evalJs("window.setEarthDropPinMode && window.setEarthDropPinMode($enabled);")

    fun updateLiveLocation(lat: Double, lng: Double, accuracyMeters: Float, headingDegrees: Float) =
        evalJs("window.updateEarthLiveLocation && window.updateEarthLiveLocation($lat, $lng, $accuracyMeters, $headingDegrees);")

    fun pushPins(pins: List<EarthPin>) {
        val arr = JSONArray()
        pins.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("lat", p.lat)
                put("lng", p.lng)
                put("title", p.title)
                put("emoji", p.category.emoji)
                put("color", p.category.colorHex)
            })
        }
        evalJs("window.setEarthPins && window.setEarthPins(${JSONObject.quote(arr.toString())});")
    }

    fun pushActiveTrack(points: List<EarthTrackPoint>) {
        val arr = JSONArray()
        points.forEach { pt ->
            arr.put(JSONObject().apply {
                put("lat", pt.lat)
                put("lng", pt.lng)
            })
        }
        evalJs("window.setEarthActiveTrack && window.setEarthActiveTrack(${JSONObject.quote(arr.toString())});")
    }

    fun pushSavedTrackOverlay(track: EarthPatrolTrack?, fitBounds: Boolean = true) {
        if (track == null) {
            evalJs("window.setEarthSavedTrack && window.setEarthSavedTrack('', false);")
            return
        }
        val arr = JSONArray()
        track.points.forEach { pt ->
            arr.put(JSONObject().apply {
                put("lat", pt.lat)
                put("lng", pt.lng)
            })
        }
        evalJs("window.setEarthSavedTrack && window.setEarthSavedTrack(${JSONObject.quote(arr.toString())}, $fitBounds);")
    }

    fun pushGeoOverlays(overlays: List<EarthOverlayLayer>, fitBounds: Boolean = false) {
        val arr = JSONArray()
        overlays.forEach { ov ->
            val polyArr = JSONArray()
            ov.polygons.forEach { ring ->
                val r = JSONArray()
                ring.forEach { (lat, lng) ->
                    r.put(JSONObject().put("lat", lat).put("lng", lng))
                }
                polyArr.put(r)
            }
            val lineArr = JSONArray()
            ov.lines.forEach { line ->
                val l = JSONArray()
                line.forEach { (lat, lng) ->
                    l.put(JSONObject().put("lat", lat).put("lng", lng))
                }
                lineArr.put(l)
            }
            arr.put(JSONObject().apply {
                put("id", ov.id)
                put("name", ov.name)
                put("color", ov.colorHex)
                put("visible", ov.visible)
                put("polygons", polyArr)
                put("lines", lineArr)
            })
        }
        evalJs("window.setEarthGeoOverlays && window.setEarthGeoOverlays(${JSONObject.quote(arr.toString())}, $fitBounds);")
    }

    fun setProviderAndStyle(provider: String, style: String) {
        evalJs(
            "window.setGpsMapProviderStyle && window.setGpsMapProviderStyle(" +
                "${JSONObject.quote(provider)}, ${JSONObject.quote(style)});"
        )
    }

    fun pushGpsTrackerOverlay(configJson: String) {
        evalJs("window.setGpsTrackerOverlay && window.setGpsTrackerOverlay(${JSONObject.quote(configJson)});")
    }

    fun pushGpsMarkersAndConnections(configJson: String) {
        evalJs("window.setGpsMarkersAndConnections && window.setGpsMarkersAndConnections(${JSONObject.quote(configJson)});")
    }

    private fun evalJs(script: String) {
        val wv = webView ?: return
        if (!isReady) return
        wv.post { runCatching { wv.evaluateJavascript(script, null) } }
    }
}

@Composable
fun rememberEarthViewMapController(): EarthViewMapController = remember { EarthViewMapController() }

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun EarthViewLeafletMap(
    controller: EarthViewMapController,
    modifier: Modifier = Modifier,
    onMapReady: () -> Unit = {},
    onPinClick: (String) -> Unit = {},
    onLiveLocationClick: (Double, Double) -> Unit = { _, _ -> },
    onLongPressDropPin: (Double, Double) -> Unit = { _, _ -> },
    onDropPinPicked: (Double, Double) -> Unit = { _, _ -> },
    onRulerUpdated: (EarthRulerState) -> Unit = {},
    onScaleChanged: (String) -> Unit = {}
) {
    val readyState by rememberUpdatedState(onMapReady)
    val pinClickState by rememberUpdatedState(onPinClick)
    val liveClickState by rememberUpdatedState(onLiveLocationClick)
    val longPressState by rememberUpdatedState(onLongPressDropPin)
    val dropPickState by rememberUpdatedState(onDropPinPicked)
    val rulerState by rememberUpdatedState(onRulerUpdated)
    val scaleState by rememberUpdatedState(onScaleChanged)

    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            controller.isReady = false
            controller.webView = null
            webViewRef?.apply {
                removeJavascriptInterface("EarthBridge")
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                setBackgroundColor(AndroidColor.parseColor("#E2E8F0"))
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
                setOnTouchListener { v, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE, MotionEvent.ACTION_POINTER_DOWN ->
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            v.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface
                        fun onMapReady() {
                            post {
                                controller.isReady = true
                                controller.invalidateSize()
                                readyState()
                                postDelayed({ controller.invalidateSize() }, 300L)
                            }
                        }

                        @JavascriptInterface
                        fun onPinClick(pinId: String) {
                            post { pinClickState(pinId) }
                        }

                        @JavascriptInterface
                        fun onLiveLocationClick(lat: Double, lng: Double) {
                            post { liveClickState(lat, lng) }
                        }

                        @JavascriptInterface
                        fun onMapLongPress(lat: Double, lng: Double) {
                            post { longPressState(lat, lng) }
                        }

                        @JavascriptInterface
                        fun onDropPinPick(lat: Double, lng: Double) {
                            post { dropPickState(lat, lng) }
                        }

                        @JavascriptInterface
                        fun onRulerUpdated(distMeters: Double, areaSqM: Double, count: Int, isPolygon: Boolean) {
                            post { rulerState(EarthRulerState(distMeters, areaSqM, count, isPolygon)) }
                        }

                        @JavascriptInterface
                        fun onScaleChanged(label: String) {
                            post { scaleState(label) }
                        }
                    },
                    "EarthBridge"
                )
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView,
                        request: WebResourceRequest
                    ): WebResourceResponse? {
                        return GisTileCache.interceptRequest(ctx, request.url, offlineCachingEnabled = true)
                    }
                }
                controller.webView = this
                webViewRef = this
                loadUrl(EARTH_MAP_URL)
            }
        }
    )
}
