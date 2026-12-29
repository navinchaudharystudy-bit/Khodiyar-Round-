package com.example.data.remote

import com.google.firebase.firestore.FieldValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed interface RestCallResult<out T> {
    data class Success<T>(val data: T) : RestCallResult<T>
    data class Failure(val code: String, val message: String, val httpStatus: Int = 0) : RestCallResult<Nothing>
}

/**
 * Direct HTTPS REST API v1 client for Cloud Firestore.
 * Used as an automatic, fast fallback when the native gRPC/SDK channel stalls
 * with DEADLINE_EXCEEDED or UNAVAILABLE on mobile networks / WebView / APK builds.
 * Never touches or locks the local Firestore offline cache.
 */
object FirestoreRestFallback {
    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000

    private fun baseDocumentsUrl(projectId: String, databaseId: String): String {
        val encProj = URLEncoder.encode(projectId, "UTF-8")
        val encDb = if (databaseId == "(default)") "(default)" else URLEncoder.encode(databaseId, "UTF-8")
        return "https://firestore.googleapis.com/v1/projects/$encProj/databases/$encDb/documents"
    }

    private fun nowIsoUtc(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }

    suspend fun upsertDocument(
        projectId: String,
        databaseId: String,
        idToken: String,
        docPath: String,
        fields: Map<String, Any>,
        moduleLabel: String,
        useUpdateMask: Boolean = false
    ): RestCallResult<Unit> = withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val safeFields = sanitizeFirestorePayload(fields)
                val serverTsKeys = safeFields.filterValues { it is FieldValue }.keys.toList()
                val regularFields = safeFields.filterValues { it !is FieldValue }
                if (serverTsKeys.isEmpty() && regularFields.isEmpty()) {
                    return@withContext RestCallResult.Success(Unit)
                }

                val useCommitApi = serverTsKeys.isNotEmpty()
                val (urlStr, method, body) = if (useCommitApi) {
                    val docName = "projects/$projectId/databases/$databaseId/documents/$docPath"
                    val writeObj = JSONObject().apply {
                        put(
                            "update",
                            JSONObject().apply {
                                put("name", docName)
                                put("fields", encodeFieldsMap(regularFields))
                            }
                        )
                        if (useUpdateMask) {
                            put(
                                "updateMask",
                                JSONObject().apply {
                                    put("fieldPaths", JSONArray(regularFields.keys.toList()))
                                }
                            )
                        }
                        put(
                            "updateTransforms",
                            JSONArray().apply {
                                serverTsKeys.forEach { fieldKey ->
                                    put(
                                        JSONObject().apply {
                                            put("fieldPath", fieldKey)
                                            put("setToServerValue", "REQUEST_TIME")
                                        }
                                    )
                                }
                            }
                        )
                    }
                    Triple(
                        "${baseDocumentsUrl(projectId, databaseId)}:commit",
                        "POST",
                        JSONObject().put("writes", JSONArray().put(writeObj))
                    )
                } else {
                    val encodedPath = docPath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                    val maskQuery = if (useUpdateMask && regularFields.isNotEmpty()) {
                        "?" + regularFields.keys.joinToString("&") { key ->
                            "updateMask.fieldPaths=" + URLEncoder.encode(key, "UTF-8")
                        }
                    } else {
                        ""
                    }
                    Triple(
                        "${baseDocumentsUrl(projectId, databaseId)}/$encodedPath$maskQuery",
                        "PATCH",
                        JSONObject().put("fields", encodeFieldsMap(regularFields))
                    )
                }

                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = method
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    doOutput = true
                    setRequestProperty("Authorization", "Bearer $idToken")
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                }
                conn.outputStream.use { out ->
                    out.write(body.toString().toByteArray(Charsets.UTF_8))
                }
                val status = conn.responseCode
                val responseText = readResponseBody(conn, isError = status !in 200..299)
                if (status in 200..299) {
                    RestCallResult.Success(Unit)
                } else {
                    val (code, detail) = parseRestError(status, responseText)
                    android.util.Log.e("FirestoreRest", "REST $method $docPath failed ($status $code): $detail")
                    RestCallResult.Failure(code, formatFirestoreCodeGujarati(code, moduleLabel, detail), status)
                }
            } catch (e: Exception) {
                val code = extractFirestoreErrorCode(e)
                RestCallResult.Failure(code, formatFirestoreErrorGujarati(e, moduleLabel))
            } finally {
                conn?.disconnect()
            }
        }
    }

    suspend fun getDocument(
        projectId: String,
        databaseId: String,
        idToken: String,
        docPath: String,
        moduleLabel: String
    ): RestCallResult<Map<String, Any?>?> = withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val encodedPath = docPath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                val urlStr = "${baseDocumentsUrl(projectId, databaseId)}/$encodedPath"
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Authorization", "Bearer $idToken")
                    setRequestProperty("Accept", "application/json")
                }
                val status = conn.responseCode
                val responseText = readResponseBody(conn, isError = status !in 200..299)
                when {
                    status in 200..299 -> {
                        val json = JSONObject(responseText)
                        val fieldsJson = json.optJSONObject("fields")
                        RestCallResult.Success(decodeFieldsMap(fieldsJson))
                    }
                    status == 404 -> RestCallResult.Success(null)
                    else -> {
                        val (code, detail) = parseRestError(status, responseText)
                        RestCallResult.Failure(code, formatFirestoreCodeGujarati(code, moduleLabel, detail), status)
                    }
                }
            } catch (e: Exception) {
                val code = extractFirestoreErrorCode(e)
                RestCallResult.Failure(code, formatFirestoreErrorGujarati(e, moduleLabel))
            } finally {
                conn?.disconnect()
            }
        }
    }

    suspend fun listCollection(
        projectId: String,
        databaseId: String,
        idToken: String,
        collectionPath: String,
        moduleLabel: String
    ): RestCallResult<List<Pair<String, Map<String, Any?>>>> = withFirestoreTimeout(FIRESTORE_HARD_TIMEOUT_MS) {
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                val encodedPath = collectionPath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8") }
                val urlStr = "${baseDocumentsUrl(projectId, databaseId)}/$encodedPath?pageSize=200"
                conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    setRequestProperty("Authorization", "Bearer $idToken")
                    setRequestProperty("Accept", "application/json")
                }
                val status = conn.responseCode
                val responseText = readResponseBody(conn, isError = status !in 200..299)
                when {
                    status in 200..299 -> {
                        val root = JSONObject(responseText)
                        val docsArr = root.optJSONArray("documents") ?: JSONArray()
                        val list = mutableListOf<Pair<String, Map<String, Any?>>>()
                        for (i in 0 until docsArr.length()) {
                            val d = docsArr.optJSONObject(i) ?: continue
                            val docName = d.optString("name")
                            val docId = docName.substringAfterLast("/")
                            val fieldsMap = decodeFieldsMap(d.optJSONObject("fields"))
                            if (docId.isNotBlank()) list.add(docId to fieldsMap)
                        }
                        RestCallResult.Success(list)
                    }
                    status == 404 -> RestCallResult.Success(emptyList())
                    else -> {
                        val (code, detail) = parseRestError(status, responseText)
                        RestCallResult.Failure(code, formatFirestoreCodeGujarati(code, moduleLabel, detail), status)
                    }
                }
            } catch (e: Exception) {
                val code = extractFirestoreErrorCode(e)
                RestCallResult.Failure(code, formatFirestoreErrorGujarati(e, moduleLabel))
            } finally {
                conn?.disconnect()
            }
        }
    }

    private fun readResponseBody(conn: HttpURLConnection, isError: Boolean): String {
        val stream = (if (isError) conn.errorStream else conn.inputStream) ?: return ""
        return BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
    }

    private fun parseRestError(httpStatus: Int, responseText: String): Pair<String, String> {
        return runCatching {
            val errObj = JSONObject(responseText).optJSONObject("error")
            val rawStatus = errObj?.optString("status").orEmpty().ifBlank {
                when (httpStatus) {
                    401 -> "UNAUTHENTICATED"
                    403 -> "PERMISSION_DENIED"
                    404 -> "NOT_FOUND"
                    429 -> "RESOURCE_EXHAUSTED"
                    400 -> "INVALID_ARGUMENT"
                    409 -> "ALREADY_EXISTS"
                    503 -> "UNAVAILABLE"
                    504 -> "DEADLINE_EXCEEDED"
                    else -> "HTTP_$httpStatus"
                }
            }
            val msg = errObj?.optString("message").orEmpty().take(120)
            rawStatus to msg
        }.getOrDefault("HTTP_$httpStatus" to responseText.take(120))
    }

    private fun encodeFieldsMap(map: Map<String, Any>): JSONObject {
        val out = JSONObject()
        for ((k, v) in map) {
            val enc = encodeValue(v) ?: continue
            out.put(k, enc)
        }
        return out
    }

    private fun encodeValue(v: Any?): JSONObject? {
        return when (v) {
            null -> null
            is FieldValue -> JSONObject().put("timestampValue", nowIsoUtc())
            is Boolean -> JSONObject().put("booleanValue", v)
            is Int -> JSONObject().put("integerValue", v.toString())
            is Long -> JSONObject().put("integerValue", v.toString())
            is Double -> JSONObject().put("doubleValue", if (v.isFinite()) v else 0.0)
            is Float -> JSONObject().put("doubleValue", if (v.isFinite()) v.toDouble() else 0.0)
            is String -> JSONObject().put("stringValue", v)
            is Map<*, *> -> {
                val nested = JSONObject()
                for ((mk, mv) in v) {
                    if (mk !is String) continue
                    val enc = encodeValue(mv) ?: continue
                    nested.put(mk, enc)
                }
                JSONObject().put("mapValue", JSONObject().put("fields", nested))
            }
            is List<*> -> {
                val arr = JSONArray()
                v.forEach { item ->
                    encodeValue(item)?.let { arr.put(it) }
                }
                JSONObject().put("arrayValue", JSONObject().put("values", arr))
            }
            else -> JSONObject().put("stringValue", v.toString())
        }
    }

    private fun decodeFieldsMap(fields: JSONObject?): Map<String, Any?> {
        if (fields == null) return emptyMap()
        val out = LinkedHashMap<String, Any?>()
        val keys = fields.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            out[key] = decodeValue(fields.optJSONObject(key))
        }
        return out
    }

    private fun decodeValue(obj: JSONObject?): Any? {
        if (obj == null) return null
        return when {
            obj.has("stringValue") -> obj.optString("stringValue")
            obj.has("integerValue") -> obj.optString("integerValue").toLongOrNull() ?: 0L
            obj.has("doubleValue") -> obj.optDouble("doubleValue", 0.0)
            obj.has("booleanValue") -> obj.optBoolean("booleanValue", false)
            obj.has("timestampValue") -> obj.optString("timestampValue")
            obj.has("nullValue") -> null
            obj.has("mapValue") -> decodeFieldsMap(obj.optJSONObject("mapValue")?.optJSONObject("fields"))
            obj.has("arrayValue") -> {
                val arr = obj.optJSONObject("arrayValue")?.optJSONArray("values") ?: JSONArray()
                (0 until arr.length()).map { decodeValue(arr.optJSONObject(it)) }
            }
            else -> null
        }
    }
}
