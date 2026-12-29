package com.example.ui.smartgps

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.example.data.local.PatrolSessionEntity
import com.example.ui.earth.EarthPinCategory
import com.example.ui.theme.GujaratiFontFamily
import com.example.ui.theme.HeaderDeepGreen
import com.example.ui.theme.HeaderEnglishSansFamily
import com.example.ui.theme.HeaderRoyalGold
import com.example.ui.theme.HeroPillGoldBg
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

enum class SmartGpsTab(val labelGu: String) {
    LIVE_3D_MAP("લાઈવ 3D નકશો"),
    TRACKING_24X7("24×7 ટ્રેકિંગ & સિંક"),
    HISTORY_REPLAY_STATS("ઇતિહાસ, રિપ્લે & આંકડા")
}

data class ParsedPatrolPoint(
    val lat: Double,
    val lng: Double,
    val timestampMs: Long,
    val altitudeM: Double? = null,
    val speedKmh: Double = 0.0
)

object SmartGpsFormatAndExport {
    private const val SQ_M_PER_GUJARAT_VIGHA = 1618.7425
    private const val SQ_M_PER_HECTARE = 10_000.0

    fun formatDuration(seconds: Long): String {
        val s = seconds.coerceAtLeast(0L)
        val h = s / 3600L
        val m = (s % 3600L) / 60L
        val sec = s % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, sec)
    }

    fun formatAreaGujarati(areaSqM: Double): String {
        val vigha = areaSqM / SQ_M_PER_GUJARAT_VIGHA
        val ha = areaSqM / SQ_M_PER_HECTARE
        return String.format(Locale.US, "%.0f sq.m  •  %.2f વીઘા  •  %.2f હેક્ટર", areaSqM, vigha, ha)
    }

    fun formatCoord7(v: Double?): String =
        if (v == null || v == 0.0) "N/A" else String.format(Locale.US, "%.7f", v)

    fun formatAlt(v: Double?): String =
        if (v == null || v == 0.0) "N/A" else String.format(Locale.US, "%.0f m", v)

    fun formatAcc(v: Float?): String =
        if (v == null || v <= 0f) "N/A" else String.format(Locale.US, "±%.0f m", v)

    fun formatTimeShort(ts: Long): String =
        if (ts <= 0L) "N/A" else SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))

    fun formatDateTime(ts: Long): String =
        if (ts <= 0L) "N/A" else SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(Date(ts))

    fun copyText(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        return r * 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
    }

    fun bearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val f1 = Math.toRadians(lat1)
        val f2 = Math.toRadians(lat2)
        val dl = Math.toRadians(lng2 - lng1)
        val y = sin(dl) * cos(f2)
        val x = cos(f1) * sin(f2) - sin(f1) * cos(f2) * cos(dl)
        return (((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0)).toFloat()
    }

    fun parseRoutePoints(patrol: PatrolSessionEntity): List<ParsedPatrolPoint> {
        fun extractFromJsonArray(arr: JSONArray): List<ParsedPatrolPoint> {
            val raw = mutableListOf<ParsedPatrolPoint>()
            var lastValidAlt: Double? = null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                if (obj != null) {
                    val lat = when {
                        obj.has("lat") -> obj.optDouble("lat", 0.0)
                        obj.has("latitude") -> obj.optDouble("latitude", 0.0)
                        else -> 0.0
                    }
                    val lng = when {
                        obj.has("lng") -> obj.optDouble("lng", 0.0)
                        obj.has("lon") -> obj.optDouble("lon", 0.0)
                        obj.has("longitude") -> obj.optDouble("longitude", 0.0)
                        else -> 0.0
                    }
                    if (lat == 0.0 || lng == 0.0 || lat.isNaN() || lng.isNaN()) continue
                    val acc = when {
                        obj.has("accuracy") && !obj.isNull("accuracy") -> obj.optDouble("accuracy", 0.0)
                        obj.has("acc") && !obj.isNull("acc") -> obj.optDouble("acc", 0.0)
                        else -> 0.0
                    }
                    // Exclude wild GPS drift points (>25m) from distance/charts when others exist
                    if (acc > 25.0 && arr.length() > 2) continue
                    val ts = when {
                        obj.has("timestamp") -> obj.optLong("timestamp", 0L)
                        obj.has("ts") -> obj.optLong("ts", 0L)
                        obj.has("timestampMillis") -> obj.optLong("timestampMillis", 0L)
                        obj.has("time") -> obj.optLong("time", 0L)
                        else -> 0L
                    }
                    val altRaw = when {
                        obj.has("alt") && !obj.isNull("alt") -> obj.optDouble("alt", 0.0)
                        obj.has("altitude") && !obj.isNull("altitude") -> obj.optDouble("altitude", 0.0)
                        obj.has("altitudeM") && !obj.isNull("altitudeM") -> obj.optDouble("altitudeM", 0.0)
                        obj.has("elevation") && !obj.isNull("elevation") -> obj.optDouble("elevation", 0.0)
                        else -> 0.0
                    }
                    val effectiveAlt = if (altRaw != 0.0 && !altRaw.isNaN()) {
                        lastValidAlt = altRaw
                        altRaw
                    } else {
                        lastValidAlt
                    }
                    val speedRaw = when {
                        obj.has("speedKmh") && !obj.isNull("speedKmh") -> obj.optDouble("speedKmh", 0.0)
                        obj.has("speed") && !obj.isNull("speed") -> obj.optDouble("speed", 0.0)
                        else -> 0.0
                    }
                    raw.add(ParsedPatrolPoint(lat, lng, ts, effectiveAlt, speedRaw.coerceAtLeast(0.0)))
                    continue
                }
                val item = arr.optJSONArray(i) ?: continue
                if (item.length() >= 2) {
                    val lat = item.optDouble(0, 0.0)
                    val lng = item.optDouble(1, 0.0)
                    if (lat == 0.0 || lng == 0.0 || lat.isNaN() || lng.isNaN()) continue
                    val ts = if (item.length() >= 3) item.optLong(2, 0L) else 0L
                    val altRaw = if (item.length() >= 4 && !item.isNull(3)) item.optDouble(3, 0.0) else 0.0
                    val effectiveAlt = if (altRaw != 0.0 && !altRaw.isNaN()) {
                        lastValidAlt = altRaw
                        altRaw
                    } else {
                        lastValidAlt
                    }
                    val speedRaw = if (item.length() >= 5 && !item.isNull(4)) item.optDouble(4, 0.0) else 0.0
                    raw.add(ParsedPatrolPoint(lat, lng, ts, effectiveAlt, speedRaw.coerceAtLeast(0.0)))
                }
            }
            return raw
        }

        return runCatching {
            var raw = if (patrol.routePoints.isNotBlank()) {
                extractFromJsonArray(JSONArray(patrol.routePoints))
            } else emptyList()

            if (raw.isEmpty() && patrol.smartDataJson.isNotBlank()) {
                val smartObj = JSONObject(patrol.smartDataJson)
                val tpArr = smartObj.optJSONArray("trackPoints") ?: smartObj.optJSONArray("points")
                if (tpArr != null) {
                    raw = extractFromJsonArray(tpArr)
                }
            }

            // Compute Haversine segment speeds when missing or zero, keeping valid timestamps
            raw.mapIndexed { idx, pt ->
                if (idx == 0) pt else {
                    val prev = raw[idx - 1]
                    if (pt.speedKmh > 0.1) pt else {
                        val dtSec = if (pt.timestampMs > prev.timestampMs) {
                            ((pt.timestampMs - prev.timestampMs) / 1000.0).coerceAtLeast(1.0)
                        } else 3.0
                        val distM = haversineMeters(prev.lat, prev.lng, pt.lat, pt.lng)
                        val kmh = (distM / dtSec) * 3.6
                        pt.copy(speedKmh = kmh.coerceIn(0.0, 120.0))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    fun exportRouteGpxAndShare(context: Context, patrol: PatrolSessionEntity): Boolean {
        return try {
            val pts = parseRoutePoints(patrol)
            if (pts.isEmpty()) return false
            val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val xml = buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("""<gpx version="1.1" creator="KhodiyarRoundFieldApp" xmlns="http://www.topografix.com/GPX/1/1">""")
                appendLine("  <trk>")
                appendLine("    <name>${escapeXml("${patrol.beat} - ${patrol.date}")}</name>")
                appendLine("    <trkseg>")
                pts.forEach { p ->
                    append("""      <trkpt lat="${p.lat}" lon="${p.lng}">""")
                    p.altitudeM?.let { append("<ele>$it</ele>") }
                    if (p.timestampMs > 0L) append("<time>${iso.format(Date(p.timestampMs))}</time>")
                    appendLine("</trkpt>")
                }
                appendLine("    </trkseg>")
                appendLine("  </trk>")
                appendLine("</gpx>")
            }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeId = patrol.id.ifBlank { "patrol_${System.currentTimeMillis()}" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "GFD_$safeId.gpx").apply { writeText(xml) }
            shareExportedFile(context, file, "application/gpx+xml", "GPX રૂટ શેર કરો: ${patrol.beat}")
            true
        } catch (_: Exception) {
            false
        }
    }

    fun exportRouteKmlAndShare(context: Context, patrol: PatrolSessionEntity): Boolean {
        return try {
            val pts = parseRoutePoints(patrol)
            if (pts.isEmpty()) return false
            val coords = pts.joinToString("\n        ") { p -> "${p.lng},${p.lat},${p.altitudeM ?: 0.0}" }
            val kml = buildString {
                appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
                appendLine("""<kml xmlns="http://www.opengis.net/kml/2.2">""")
                appendLine("  <Document>")
                appendLine("    <name>${escapeXml("Khodiyar Patrol: ${patrol.beat} (${patrol.date})")}</name>")
                appendLine("    <Placemark>")
                appendLine("      <name>${escapeXml("${patrol.employeeName} • ${String.format(Locale.US, "%.2f km", patrol.distanceKm)}")}</name>")
                appendLine("      <LineString><tessellate>1</tessellate><coordinates>")
                appendLine("        $coords")
                appendLine("      </coordinates></LineString>")
                appendLine("    </Placemark>")
                appendLine("  </Document>")
                appendLine("</kml>")
            }
            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val safeId = patrol.id.ifBlank { "patrol_${System.currentTimeMillis()}" }.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val file = File(dir, "GFD_$safeId.kml").apply { writeText(kml) }
            shareExportedFile(context, file, "application/vnd.google-earth.kml+xml", "KML રૂટ શેર કરો: ${patrol.beat}")
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sharePatrolWhatsApp(context: Context, summaryText: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, summaryText)
        }
        val wa = Intent(intent).setPackage("com.whatsapp")
        runCatching { context.startActivity(wa) }.onFailure {
            runCatching { context.startActivity(Intent.createChooser(intent, "WhatsApp / શેર")) }
        }
    }

    private fun shareExportedFile(context: Context, file: File, mime: String, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

@Composable
internal fun QuickMapPinDialog(
    lat: Double,
    lng: Double,
    altitude: Double?,
    onSave: (category: EarthPinCategory, title: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        EarthPinCategory.WATERHOLE to "વોટર પોઈન્ટ",
        EarthPinCategory.LION_WILDLIFE to "સિંહ / વન્યજીવ",
        EarthPinCategory.FIRE_ALERT to "POR / ગુનો",
        EarthPinCategory.CAMP_NAKA to "નાકા",
        EarthPinCategory.BOUNDARY_PILLAR to "નોંધ"
    )
    var selected by remember { mutableStateOf(options.first()) }
    var title by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, HeaderRoyalGold)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "નકશા પર પિન ઉમેરો",
                    fontFamily = GujaratiFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = HeaderDeepGreen
                )
                Text(
                    text = "Lat: ${SmartGpsFormatAndExport.formatCoord7(lat)} | Lng: ${SmartGpsFormatAndExport.formatCoord7(lng)} | Alt: ${SmartGpsFormatAndExport.formatAlt(altitude)}",
                    style = TextStyle(fontFamily = HeaderEnglishSansFamily, fontSize = 10.5.sp, color = Color(0xFF475569), fontFeatureSettings = "tnum")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            pair.forEach { pairItem ->
                                val isSel = selected.first == pairItem.first && selected.second == pairItem.second
                                FilterChip(
                                    selected = isSel,
                                    onClick = { selected = pairItem },
                                    label = { Text(pairItem.second, fontFamily = GujaratiFontFamily, fontSize = 11.5.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("શીર્ષક (વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("વિગત / નોંધ", fontFamily = GujaratiFontFamily) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("રદ કરો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = {
                            onSave(selected.first, title.ifBlank { selected.second }, note)
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("પિન સાચવો", fontFamily = GujaratiFontFamily, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun QuickPatrolObservationDialog(
    onSave: (category: String, note: String) -> Unit,
    onOpenGpsCamera: () -> Unit,
    onDismiss: () -> Unit
) {
    val cats = listOf("વન્યજીવ / સિંહ", "વોટર પોઈન્ટ", "POR / ગુનો", "નાકા", "સામાન્ય નોંધ")
    var selectedCat by remember { mutableStateOf(cats.first()) }
    var note by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, HeaderRoyalGold)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("અવલોકન / GPS ફોટો ઉમેરો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = HeaderDeepGreen)
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenGpsCamera()
                    },
                    border = BorderStroke(1.dp, HeaderRoyalGold),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.PhotoCamera, contentDescription = null, tint = HeaderDeepGreen)
                    Spacer(Modifier.width(6.dp))
                    Text("GPS કેમેરા ખોલીને ફોટો લો", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = HeaderDeepGreen)
                }
                HorizontalDivider(color = Color(0xFFE2E8F0))
                cats.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        pair.forEach { cat ->
                            FilterChip(
                                selected = selectedCat == cat,
                                onClick = { selectedCat = cat },
                                label = { Text(cat, fontFamily = GujaratiFontFamily, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("અવલોકનની નોંધ", fontFamily = GujaratiFontFamily) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text("રદ કરો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = {
                            onSave(selectedCat, note.ifBlank { selectedCat })
                            onDismiss()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("નોંધ ઉમેરો", fontFamily = GujaratiFontFamily, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PatrolStopAutoDiaryDialog(
    beatName: String,
    elapsedSeconds: Long,
    distanceKm: Double,
    observationCount: Int,
    onConfirmEnd: (notes: String, addToDiary: Boolean, shareWhatsApp: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var notes by remember { mutableStateOf("") }
    var addToDiary by remember { mutableStateOf(true) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.dp, HeaderRoyalGold)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("પેટ્રોલિંગ પૂર્ણ કરો & ઓટો-ડાયરી", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = HeaderDeepGreen)
                Surface(color = Color(0xFFF8FAFC), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, Color(0xFFE2E8F0))) {
                    Text(
                        text = "બીટ: $beatName\nસમયગાળો: ${SmartGpsFormatAndExport.formatDuration(elapsedSeconds)}  |  અંતર: ${String.format(Locale.US, "%.2f km", distanceKm)}\nઅવલોકન સંખ્યા: $observationCount",
                        style = TextStyle(fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color(0xFF1E293B), fontFeatureSettings = "tnum"),
                        modifier = Modifier.fillMaxWidth().padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("સારાંશ નોંધ (વૈકલ્પિક)", fontFamily = GujaratiFontFamily) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("દૈનિક ડાયરીમાં આપમેળે સેવ કરો", fontFamily = GujaratiFontFamily, fontSize = 12.5.sp, color = Color(0xFF1E293B))
                    Switch(checked = addToDiary, onCheckedChange = { addToDiary = it })
                }
                Button(
                    onClick = { onConfirmEnd(notes, addToDiary, true) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("બંધ કરો + ડાયરી + WhatsApp", fontFamily = GujaratiFontFamily, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                        Text("ચાલુ રાખો", fontFamily = GujaratiFontFamily)
                    }
                    Button(
                        onClick = { onConfirmEnd(notes, addToDiary, false) },
                        colors = ButtonDefaults.buttonColors(containerColor = HeaderDeepGreen),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Text("માત્ર બંધ કરો", fontFamily = GujaratiFontFamily, color = Color.White)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SmartGpsAmoledOverlay(
    elapsedSeconds: Long,
    distanceKm: Double,
    accuracyMeters: Float?,
    isTracking: Boolean,
    onExit: () -> Unit
) {
    Dialog(
        onDismissRequest = onExit,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onExit)
                .testTag("smart_gps_amoled_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isTracking) "● બેટરી સેવર / પોકેટ મોડ" else "● પોકેટ મોડ",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 12.sp,
                    color = Color(0xFF4ADE80).copy(alpha = 0.75f)
                )
                Text(
                    text = "${SmartGpsFormatAndExport.formatDuration(elapsedSeconds)}  •  ${String.format(Locale.US, "%.2f km", distanceKm)}  •  GPS ${SmartGpsFormatAndExport.formatAcc(accuracyMeters)}",
                    style = TextStyle(
                        fontFamily = HeaderEnglishSansFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = HeroPillGoldBg.copy(alpha = 0.78f),
                        fontFeatureSettings = "tnum"
                    ),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "બહાર નીકળવા સ્ક્રીન પર ટૅપ કરો",
                    fontFamily = GujaratiFontFamily,
                    fontSize = 11.5.sp,
                    color = Color.White.copy(alpha = 0.42f)
                )
            }
        }
    }
}
