package com.example.data.remote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.Log
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream

const val FIRESTORE_HARD_TIMEOUT_MS = 15_000L
const val FIRESTORE_SAFE_DOC_BYTES = 900_000 // Safe buffer under Firestore's 1 MiB limit
const val FIRESTORE_TIMEOUT_MESSAGE_GU =
    "સિંક ટાઈમઆઉટ થયું — નેટવર્ક અથવા Firestore Rules ચેક કરો [DEADLINE_EXCEEDED]"

class FirestoreTimeoutException(
    message: String = FIRESTORE_TIMEOUT_MESSAGE_GU,
    cause: Throwable? = null
) : RuntimeException(message, cause)

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

/**
 * Runs a Firestore suspend call with a hard timeout (Android equivalent of JS Promise.race).
 * Converts TimeoutCancellationException into FirestoreTimeoutException so callers handle it
 * as a timeout error instead of silently swallowing coroutine cancellation.
 */
suspend fun <T> withFirestoreTimeout(
    timeoutMs: Long = FIRESTORE_HARD_TIMEOUT_MS,
    block: suspend () -> T
): T {
    return try {
        withTimeout(timeoutMs) { block() }
    } catch (e: TimeoutCancellationException) {
        throw FirestoreTimeoutException(FIRESTORE_TIMEOUT_MESSAGE_GU, e)
    }
}

fun extractFirestoreErrorCode(exception: Throwable): String {
    val causes = generateSequence(exception) { it.cause }
    if (causes.any { it is FirestoreTimeoutException || it is TimeoutCancellationException }) {
        return "DEADLINE_EXCEEDED"
    }
    val firestoreErr = causes.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
    if (firestoreErr != null) {
        return firestoreErr.code.name
    }
    if (causes.any { it is FirebaseNetworkException }) {
        return "UNAVAILABLE"
    }
    val msg = exception.message.orEmpty().uppercase()
    return when {
        "PERMISSION_DENIED" in msg || "PERMISSION-DENIED" in msg -> "PERMISSION_DENIED"
        "UNAUTHENTICATED" in msg -> "UNAUTHENTICATED"
        "NOT_FOUND" in msg || "NOT-FOUND" in msg -> "NOT_FOUND"
        "UNAVAILABLE" in msg || "NETWORK" in msg || "HOST" in msg -> "UNAVAILABLE"
        "DEADLINE_EXCEEDED" in msg || "DEADLINE-EXCEEDED" in msg || "TIMEOUT" in msg -> "DEADLINE_EXCEEDED"
        "FAILED_PRECONDITION" in msg || "FAILED-PRECONDITION" in msg -> "FAILED_PRECONDITION"
        "INVALID_ARGUMENT" in msg || "INVALID-ARGUMENT" in msg -> "INVALID_ARGUMENT"
        "RESOURCE_EXHAUSTED" in msg || "RESOURCE-EXHAUSTED" in msg -> "RESOURCE_EXHAUSTED"
        "ALREADY_EXISTS" in msg || "ALREADY-EXISTS" in msg -> "ALREADY_EXISTS"
        "GOOGLE SIGN-IN REQUIRED" in msg -> "UNAUTHENTICATED"
        else -> exception.javaClass.simpleName.ifBlank { "UNKNOWN" }
    }
}

fun isAuthOrPermissionError(code: String): Boolean =
    code == "UNAUTHENTICATED" || code == "PERMISSION_DENIED"

fun isTimeoutError(exception: Throwable): Boolean {
    val causes = generateSequence(exception) { it.cause }
    return causes.any { it is FirestoreTimeoutException || it is TimeoutCancellationException }
}

fun formatFirestoreErrorGujarati(
    exception: Throwable,
    moduleLabel: String? = null
): String {
    val code = extractFirestoreErrorCode(exception)
    return formatFirestoreCodeGujarati(code, moduleLabel, exception.localizedMessage)
}

fun formatFirestoreCodeGujarati(
    code: String,
    moduleLabel: String? = null,
    rawDetail: String? = null
): String {
    val prefix = if (!moduleLabel.isNullOrBlank()) "$moduleLabel: " else ""
    return when (code.uppercase()) {
        "PERMISSION_DENIED" ->
            "${prefix}ક્લાઉડ પરવાનગી નકારાઈ [PERMISSION_DENIED]. Firestore Rules અથવા Google લોગિન તપાસો."
        "UNAUTHENTICATED" ->
            "${prefix}Google લોગિન સત્ર સમાપ્ત થયું છે [UNAUTHENTICATED]. કૃપા કરીને ફરીથી Google લોગિન કરો."
        "UNAVAILABLE" ->
            "${prefix}ક્લાઉડ સર્વર સાથે સંપર્ક નથી થયો [UNAVAILABLE]. ઇન્ટરનેટ ચકાસી ફરી પ્રયાસ કરો."
        "DEADLINE_EXCEEDED" ->
            "${prefix}સિંક ટાઈમઆઉટ થયું — નેટવર્ક અથવા Firestore Rules ચેક કરો [DEADLINE_EXCEEDED]."
        "NOT_FOUND" ->
            "${prefix}ફાયરસ્ટોર ડેટાબેઝ/દસ્તાવેજ ઉપલબ્ધ નથી [NOT_FOUND]."
        "FAILED_PRECONDITION" ->
            "${prefix}ડેટાબેઝ શરત/ઇન્ડેક્સ પૂર્ણ નથી [FAILED_PRECONDITION]."
        "RESOURCE_EXHAUSTED" ->
            "${prefix}ક્લાઉડ મર્યાદા/ક્વોટા હાલ પૂરો થયો છે [RESOURCE_EXHAUSTED]. થોડીવાર પછી પ્રયાસ કરો."
        "INVALID_ARGUMENT" ->
            "${prefix}અમાન્ય ડેટા ફોર્મેટ અથવા 1 MB સાઈઝ લિમિટ [INVALID_ARGUMENT]."
        "ALREADY_EXISTS" ->
            "${prefix}રેકોર્ડ પહેલેથી ક્લાઉડમાં હાજર છે [ALREADY_EXISTS]."
        "ABORTED", "CANCELLED" ->
            "${prefix}સિંક પ્રક્રિયા અટકી ગઈ [$code]. ફરી પ્રયાસ કરો."
        else -> {
            val detail = rawDetail?.trim()?.take(100).orEmpty()
            if (detail.isNotBlank()) "${prefix}ક્લાઉડ ભૂલ [$code]: $detail"
            else "${prefix}ક્લાઉડ ભૂલ [$code]. લોકલ ડેટા સુરક્ષિત છે."
        }
    }
}

/**
 * Sanitizes a Firestore document map before upload:
 * - Removes null, "undefined", and literal "null" values
 * - Replaces NaN/Infinity numeric values with 0.0
 * - Compresses large embedded Base64 images so documents stay well under 1 MB
 * - Enforces [maxBytes] (900 KB default) by truncating oversized non-essential string fields
 */
fun sanitizeFirestorePayload(
    raw: Map<String, Any?>,
    maxBytes: Int = FIRESTORE_SAFE_DOC_BYTES
): Map<String, Any> {
    val clean = LinkedHashMap<String, Any>()
    for ((key, value) in raw) {
        val sanitized = sanitizeValue(value) ?: continue
        clean[key] = sanitized
    }

    val protectedKeys = setOf(
        "ownerUid", "createdAt", "updatedAt", "date", "status",
        "workflowStatus", "employeeId", "waterPointId", "entryCategory", "recordCategory"
    )

    var totalBytes = estimatePayloadBytes(clean)
    var pass = 0
    while (totalBytes > maxBytes && pass < 6) {
        pass++
        // Find longest mutable string field and shrink it safely
        val longestKey = clean.entries
            .filter { (k, v) -> k !in protectedKeys && v is String && v.length > 500 }
            .maxByOrNull { (_, v) -> (v as String).length }
            ?.key ?: break
        val current = clean[longestKey] as? String ?: break
        val trimmed = if (looksLikeBase64OrDataUri(current)) {
            compressBase64ImageIfPossible(current, maxTargetBytes = 40_000)
        } else {
            val targetLen = (current.length * 0.65).toInt().coerceAtLeast(256)
            current.take(targetLen)
        }
        if (trimmed.length >= current.length) {
            clean[longestKey] = current.take(1_000)
        } else {
            clean[longestKey] = trimmed
        }
        totalBytes = estimatePayloadBytes(clean)
    }

    return clean
}

private fun sanitizeValue(value: Any?): Any? {
    return when (value) {
        null -> null
        is FieldValue -> value
        is Double -> if (value.isFinite()) value else 0.0
        is Float -> if (value.isFinite()) value.toDouble() else 0.0
        is String -> {
            val trimmed = value.trim()
            if (trimmed.equals("undefined", ignoreCase = true)) {
                ""
            } else if (trimmed.length > 80_000 && looksLikeBase64OrDataUri(trimmed)) {
                compressBase64ImageIfPossible(trimmed, maxTargetBytes = 55_000)
            } else {
                value
            }
        }
        is Map<*, *> -> {
            val nested = LinkedHashMap<String, Any>()
            for ((k, v) in value) {
                if (k !is String) continue
                val sv = sanitizeValue(v) ?: continue
                nested[k] = sv
            }
            nested
        }
        is List<*> -> value.mapNotNull { sanitizeValue(it) }
        else -> value
    }
}

private fun looksLikeBase64OrDataUri(s: String): Boolean {
    if (s.startsWith("data:image/", ignoreCase = true) && s.contains(";base64,", ignoreCase = true)) {
        return true
    }
    if (s.length > 50_000 && !s.contains(' ') && !s.startsWith("{") && !s.startsWith("[")) {
        return s.take(64).all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' || it == '\n' || it == '\r' }
    }
    return false
}

fun compressBase64ImageIfPossible(raw: String, maxTargetBytes: Int = 55_000): String {
    return runCatching {
        val hasPrefix = raw.startsWith("data:image/", ignoreCase = true) && raw.contains(";base64,", ignoreCase = true)
        val prefix = if (hasPrefix) raw.substringBefore(";base64,") + ";base64," else ""
        val b64Body = if (hasPrefix) raw.substringAfter(";base64,") else raw
        val rawBytes = Base64.decode(b64Body, Base64.DEFAULT)
        val original = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return ""

        val maxSide = 480
        val scale = minOf(maxSide.toFloat() / original.width, maxSide.toFloat() / original.height, 1f)
        val targetW = (original.width * scale).toInt().coerceAtLeast(1)
        val targetH = (original.height * scale).toInt().coerceAtLeast(1)
        val scaled = if (scale < 1f) Bitmap.createScaledBitmap(original, targetW, targetH, true) else original

        var quality = 70
        var outBytes: ByteArray
        do {
            val baos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            outBytes = baos.toByteArray()
            quality -= 15
        } while (outBytes.size > maxTargetBytes && quality >= 25)

        if (scaled !== original) scaled.recycle()
        original.recycle()

        if (outBytes.size > maxTargetBytes * 2) ""
        else prefix + Base64.encodeToString(outBytes, Base64.NO_WRAP)
    }.getOrDefault("")
}

private fun estimatePayloadBytes(map: Map<String, Any>): Int {
    var sum = 64
    for ((k, v) in map) {
        sum += k.toByteArray(Charsets.UTF_8).size + 8
        sum += estimateValueBytes(v)
    }
    return sum
}

private fun estimateValueBytes(v: Any?): Int {
    return when (v) {
        null -> 0
        is String -> v.toByteArray(Charsets.UTF_8).size + 4
        is Number, is Boolean -> 8
        is Map<*, *> -> {
            var s = 16
            for ((mk, mv) in v) {
                s += mk.toString().length + estimateValueBytes(mv) + 4
            }
            s
        }
        is List<*> -> v.sumOf { estimateValueBytes(it) + 4 } + 8
        else -> 32
    }
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it is FirestoreTimeoutException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val auth = FirebaseSafeAccess.authOrNullNoContext()
    val currentUser = auth?.currentUser

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val code = extractFirestoreErrorCode(rootError)
    val errorInfoJson = JSONObject().apply {
        put("code", code)
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
