package com.example.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/**
 * Serves bundled local Leaflet GIS assets via https://gis.local/assets/
 * and caches online map tiles (Google Satellite Hybrid, Google Terrain, OSM)
 * locally in cacheDir/gis_tiles/ for fast offline reuse inside WebView.
 */
object GisTileCache {

    const val LOCAL_ORIGIN = "https://gis.local"
    const val MAP_URL = "$LOCAL_ORIGIN/assets/gis_map.html"

    private const val TILE_DIR_NAME = "gis_tiles"
    private const val MAX_CACHE_BYTES = 150L * 1024L * 1024L // 150 MB cap for full offline patrol support
    private const val TRIM_INTERVAL_WRITES = 60
    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 7000

    private val writeCounter = AtomicInteger(0)

    private fun tileDir(context: Context): File {
        return File(context.cacheDir, TILE_DIR_NAME).apply { mkdirs() }
    }

    fun isNetworkAvailable(context: Context): Boolean {
        return runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return@runCatching false
            val network = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(network) ?: return@runCatching false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        }.getOrDefault(false)
    }

    fun getCachedTileCount(context: Context): Int {
        val dir = File(context.cacheDir, TILE_DIR_NAME)
        if (!dir.exists()) return 0
        return dir.listFiles()?.count { it.isFile && it.length() > 0L } ?: 0
    }

    fun getCachedSizeMb(context: Context): Double {
        val dir = File(context.cacheDir, TILE_DIR_NAME)
        if (!dir.exists()) return 0.0
        val bytes = dir.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
        return bytes / (1024.0 * 1024.0)
    }

    fun clearTileCache(context: Context) {
        runCatching {
            val dir = File(context.cacheDir, TILE_DIR_NAME)
            if (dir.exists()) {
                dir.listFiles()?.forEach { it.delete() }
            }
        }
    }

    /**
     * Pre-downloads satellite/terrain/OSM tiles around a center point (zooms 13..15)
     * so field patrols can view maps seamlessly with internet completely turned off.
     */
    suspend fun prefetchAreaTiles(
        context: Context,
        centerLat: Double,
        centerLng: Double,
        layerKey: String = "hybrid",
        onProgress: (downloaded: Int, total: Int) -> Unit = { _, _ -> }
    ): Pair<Int, Int> = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable(context)) return@withContext 0 to 0
        val dir = tileDir(context)
        val targets = buildList {
            for (z in 13..15) {
                val (cx, cy) = latLngToTileXY(centerLat, centerLng, z)
                val radius = if (z == 15) 2 else 1
                for (dx in -radius..radius) {
                    for (dy in -radius..radius) {
                        val x = cx + dx
                        val y = cy + dy
                        val url = when (layerKey) {
                            "terrain" -> "https://mt1.google.com/vt/lyrs=p&x=$x&y=$y&z=$z"
                            "osm" -> "https://tile.openstreetmap.org/$z/$x/$y.png"
                            else -> "https://mt1.google.com/vt/lyrs=y&x=$x&y=$y&z=$z"
                        }
                        add(url)
                    }
                }
            }
        }
        val total = targets.size
        var success = 0
        targets.forEachIndexed { idx, urlStr ->
            val uri = Uri.parse(urlStr)
            val key = buildTileCacheKey(uri)
            if (key != null) {
                val file = File(dir, "$key.tile")
                if (file.exists() && file.length() > 64L) {
                    success++
                } else {
                    val ok = fetchTileToFile(context, urlStr, file)
                    if (ok) success++
                }
            }
            onProgress(idx + 1, total)
        }
        success to total
    }

    private fun latLngToTileXY(lat: Double, lng: Double, zoom: Int): Pair<Int, Int> {
        val n = 1 shl zoom
        val safeLat = lat.coerceIn(-85.0511, 85.0511)
        val x = floor((lng + 180.0) / 360.0 * n).toInt()
        val latRad = Math.toRadians(safeLat)
        val y = floor((1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n).toInt()
        return x.coerceIn(0, n - 1) to y.coerceIn(0, n - 1)
    }

    private fun fetchTileToFile(context: Context, urlString: String, targetFile: File): Boolean {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "GujaratForestGirnarGIS/1.0 (Android)")
            }
            if (conn.responseCode !in 200..299) return false
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 64) return false
            val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(targetFile)
            if (writeCounter.incrementAndGet() % TRIM_INTERVAL_WRITES == 0) {
                trimCacheIfNeeded(context)
            }
            true
        } catch (_: Throwable) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    fun interceptRequest(
        context: Context,
        uri: Uri,
        offlineCachingEnabled: Boolean = true
    ): WebResourceResponse? {
        val host = uri.host.orEmpty().lowercase()

        // 1. Serve local bundled HTML / Leaflet JS / CSS from assets/
        if (host == "gis.local") {
            val path = uri.path.orEmpty().removePrefix("/")
            if (!path.startsWith("assets/")) return null
            val assetPath = path.removePrefix("assets/")
            if (assetPath.contains("..")) return null
            return runCatching {
                val mime = when {
                    assetPath.endsWith(".html") -> "text/html"
                    assetPath.endsWith(".js") -> "application/javascript"
                    assetPath.endsWith(".css") -> "text/css"
                    assetPath.endsWith(".png") -> "image/png"
                    assetPath.endsWith(".svg") -> "image/svg+xml"
                    else -> "application/octet-stream"
                }
                val stream = context.assets.open(assetPath)
                WebResourceResponse(mime, "UTF-8", stream)
            }.getOrNull()
        }

        // 2. Cache & serve Google / OSM map tiles
        val cacheKey = buildTileCacheKey(uri) ?: return null
        val file = File(tileDir(context), "$cacheKey.tile")

        if (file.exists() && file.length() > 64L) {
            return runCatching {
                val mime = detectImageMime(file)
                WebResourceResponse(mime, null, FileInputStream(file))
            }.getOrNull()
        }

        // Fast-fail when offline so Leaflet never stalls waiting for a network timeout
        if (!isNetworkAvailable(context)) {
            return WebResourceResponse("image/png", null, 404, "Offline", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        }

        // Try downloading online tile and saving atomically to cache
        return downloadAndCacheTile(context, uri.toString(), file, offlineCachingEnabled)
    }

    private fun buildTileCacheKey(uri: Uri): String? {
        val host = uri.host.orEmpty().lowercase()
        val path = uri.path.orEmpty()
        return when {
            host.contains("google.com") && path.contains("/vt") -> {
                val lyrs = uri.getQueryParameter("lyrs") ?: "y"
                val x = uri.getQueryParameter("x") ?: return null
                val y = uri.getQueryParameter("y") ?: return null
                val z = uri.getQueryParameter("z") ?: return null
                "g_${lyrs}_${z}_${x}_${y}".replace(Regex("[^a-zA-Z0-9_]"), "")
            }
            host.contains("tile.openstreetmap.org") -> {
                val segs = uri.pathSegments
                if (segs.size < 3) return null
                val z = segs[0]
                val x = segs[1]
                val y = segs[2].removeSuffix(".png")
                "osm_${z}_${x}_${y}".replace(Regex("[^a-zA-Z0-9_]"), "")
            }
            host.contains("tile.opentopomap.org") -> {
                val segs = uri.pathSegments
                if (segs.size < 3) return null
                val z = segs[0]
                val x = segs[1]
                val y = segs[2].removeSuffix(".png")
                "topo_${z}_${x}_${y}".replace(Regex("[^a-zA-Z0-9_]"), "")
            }
            host.contains("server.arcgisonline.com") && path.contains("/tile/") -> {
                val idx = uri.pathSegments.indexOf("tile")
                if (idx < 0 || uri.pathSegments.size < idx + 4) return null
                val layerTag = if (path.contains("World_Imagery")) "esri_img"
                else if (path.contains("World_Boundaries_and_Places")) "esri_lbl"
                else if (path.contains("World_Topo_Map")) "esri_topo"
                else "esri"
                val z = uri.pathSegments[idx + 1]
                val y = uri.pathSegments[idx + 2]
                val x = uri.pathSegments[idx + 3]
                "${layerTag}_${z}_${x}_${y}".replace(Regex("[^a-zA-Z0-9_]"), "")
            }
            else -> null
        }
    }

    private fun downloadAndCacheTile(
        context: Context,
        urlString: String,
        targetFile: File,
        saveToDisk: Boolean
    ): WebResourceResponse? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "GujaratForestGirnarGIS/1.0 (Android)")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return WebResourceResponse("image/png", null, 404, "Offline/Unavailable", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.size < 64) {
                return WebResourceResponse("image/png", null, 404, "Empty Tile", emptyMap(), ByteArrayInputStream(ByteArray(0)))
            }
            if (saveToDisk) {
                runCatching {
                    val tmp = File(targetFile.parentFile, "${targetFile.name}.tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(targetFile)
                    if (writeCounter.incrementAndGet() % TRIM_INTERVAL_WRITES == 0) {
                        trimCacheIfNeeded(context)
                    }
                }
            }
            val mime = detectImageMime(bytes)
            WebResourceResponse(mime, null, ByteArrayInputStream(bytes))
        } catch (_: Throwable) {
            // Gracefully return 404 when offline so Leaflet doesn't hang
            WebResourceResponse("image/png", null, 404, "Offline", emptyMap(), ByteArrayInputStream(ByteArray(0)))
        } finally {
            conn?.disconnect()
        }
    }

    private fun trimCacheIfNeeded(context: Context) {
        runCatching {
            val dir = tileDir(context)
            val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() }.orEmpty()
            var total = files.sumOf { it.length() }
            if (total <= MAX_CACHE_BYTES) return
            for (f in files) {
                if (total <= (MAX_CACHE_BYTES * 0.75).toLong()) break
                val sz = f.length()
                if (f.delete()) total -= sz
            }
        }
    }

    private fun detectImageMime(file: File): String {
        val header = ByteArray(4)
        FileInputStream(file).use { it.read(header) }
        return detectImageMime(header)
    }

    private fun detectImageMime(bytes: ByteArray): String {
        return if (bytes.size >= 3 &&
            (bytes[0].toInt() and 0xFF) == 0xFF &&
            (bytes[1].toInt() and 0xFF) == 0xD8
        ) {
            "image/jpeg"
        } else if (bytes.size >= 4 &&
            (bytes[0].toInt() and 0xFF) == 0x89 &&
            bytes[1].toInt() == 0x50
        ) {
            "image/png"
        } else {
            "image/jpeg"
        }
    }
}
