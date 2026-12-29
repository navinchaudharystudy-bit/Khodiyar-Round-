package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import com.example.data.model.DEFAULT_CREATOR_DESIGNATION
import com.example.data.model.DEFAULT_CREATOR_GUJARATI_NAME
import com.example.data.model.DEFAULT_CREATOR_NATIVE
import com.example.data.model.DEFAULT_CREATOR_POSTING
import com.example.data.model.DEFAULT_CREATOR_PURPOSE
import com.example.data.model.SUPER_ADMIN_EMAIL
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.remote.SafeFirestoreWrite
import com.example.data.remote.extractFirestoreErrorCode
import com.example.data.remote.formatFirestoreCodeGujarati
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.UUID

enum class SocialPlatform(
    val wireKey: String,
    val label: String,
    val gujaratiHint: String,
    val brandHex: Long,
    val placeholder: String
) {
    INSTAGRAM(
        wireKey = "instagram",
        label = "Instagram",
        gujaratiHint = "@username અથવા લિંક",
        brandHex = 0xFFE1306C,
        placeholder = "https://instagram.com/your_id"
    ),
    FACEBOOK(
        wireKey = "facebook",
        label = "Facebook",
        gujaratiHint = "પેજ/પ્રોફાઈલ લિંક અથવા ID",
        brandHex = 0xFF1877F2,
        placeholder = "https://facebook.com/your_id"
    ),
    YOUTUBE(
        wireKey = "youtube",
        label = "YouTube",
        gujaratiHint = "@channel અથવા લિંક",
        brandHex = 0xFFFF0000,
        placeholder = "https://youtube.com/@your_channel"
    ),
    X(
        wireKey = "x",
        label = "X (Twitter)",
        gujaratiHint = "@handle અથવા લિંક",
        brandHex = 0xFF111827,
        placeholder = "https://x.com/your_handle"
    ),
    LINKEDIN(
        wireKey = "linkedin",
        label = "LinkedIn",
        gujaratiHint = "પ્રોફાઈલ લિંક અથવા ID",
        brandHex = 0xFF0A66C2,
        placeholder = "https://linkedin.com/in/your_id"
    ),
    TELEGRAM(
        wireKey = "telegram",
        label = "Telegram",
        gujaratiHint = "@channel/username અથવા લિંક",
        brandHex = 0xFF229ED9,
        placeholder = "https://t.me/your_channel"
    ),
    WHATSAPP_CHANNEL(
        wireKey = "whatsapp_channel",
        label = "WhatsApp Channel",
        gujaratiHint = "ચેનલ લિંક અથવા નંબર",
        brandHex = 0xFF25D366,
        placeholder = "https://whatsapp.com/channel/..."
    );

    fun toLaunchUrl(rawInput: String): String? {
        val clean = rawInput.trim()
        if (clean.isEmpty()) return null
        if (clean.startsWith("https://", ignoreCase = true) ||
            clean.startsWith("http://", ignoreCase = true)
        ) {
            return clean
        }
        val handle = clean.removePrefix("@").trim()
        if (handle.isEmpty()) return null
        return when (this) {
            INSTAGRAM -> "https://instagram.com/$handle"
            FACEBOOK -> "https://facebook.com/$handle"
            YOUTUBE -> "https://youtube.com/@$handle"
            X -> "https://x.com/$handle"
            LINKEDIN -> "https://www.linkedin.com/in/$handle"
            TELEGRAM -> "https://t.me/$handle"
            WHATSAPP_CHANNEL -> {
                val digits = handle.filter { it.isDigit() }
                if (digits.length >= 10) {
                    val normalized = if (digits.length == 10) "91$digits" else digits
                    "https://wa.me/$normalized"
                } else {
                    "https://whatsapp.com/channel/$handle"
                }
            }
        }
    }

    companion object {
        fun fromWireKey(key: String?): SocialPlatform? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.wireKey.equals(key.trim(), ignoreCase = true) }
        }
    }
}

data class CreatorSocialLink(
    val id: String = UUID.randomUUID().toString(),
    val platform: SocialPlatform,
    val handleOrUrl: String
) {
    fun launchUrl(): String? = platform.toLaunchUrl(handleOrUrl)
}

data class CreatorProfileData(
    val gujaratiName: String = DEFAULT_CREATOR_GUJARATI_NAME,
    val designation: String = DEFAULT_CREATOR_DESIGNATION,
    val posting: String = DEFAULT_CREATOR_POSTING,
    val nativePlace: String = DEFAULT_CREATOR_NATIVE,
    val purpose: String = DEFAULT_CREATOR_PURPOSE,
    val email: String = SUPER_ADMIN_EMAIL,
    val phone: String = "",
    val photoBase64: String = "",
    val socialLinks: List<CreatorSocialLink> = emptyList(),
    val updatedAtMillis: Long = 0L
)

data class AppFeedbackItem(
    val id: String,
    val senderName: String,
    val beatName: String,
    val senderEmail: String,
    val message: String,
    val createdAtMillis: Long,
    val ownerUid: String = ""
)

/**
 * Manages the Super Admin editable Creator Profile / Contact & Help Center (`settings/creatorProfile`)
 * and user-submitted feedback (`appFeedback`) with offline SharedPreferences cache and real-time sync.
 */
class CreatorProfileRepository(
    private val context: Context
) {
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun firestoreOrNull(): FirebaseFirestore? = FirebaseSafeAccess.firestoreOrNull(context)

    fun loadCachedProfile(
        fallbackEmail: String = SUPER_ADMIN_EMAIL,
        fallbackPhone: String = ""
    ): CreatorProfileData {
        val raw = prefs.getString(KEY_PROFILE_JSON, null).orEmpty()
        if (raw.isBlank()) {
            return CreatorProfileData(
                email = fallbackEmail.ifBlank { SUPER_ADMIN_EMAIL },
                phone = fallbackPhone
            )
        }
        return runCatching {
            val obj = JSONObject(raw)
            CreatorProfileData(
                gujaratiName = obj.optString("gujaratiName").ifBlank { DEFAULT_CREATOR_GUJARATI_NAME },
                designation = obj.optString("designation").ifBlank { DEFAULT_CREATOR_DESIGNATION },
                posting = obj.optString("posting").ifBlank { DEFAULT_CREATOR_POSTING },
                nativePlace = obj.optString("nativePlace").ifBlank { DEFAULT_CREATOR_NATIVE },
                purpose = obj.optString("purpose").ifBlank { DEFAULT_CREATOR_PURPOSE },
                email = obj.optString("email").ifBlank { fallbackEmail.ifBlank { SUPER_ADMIN_EMAIL } },
                phone = obj.optString("phone").ifBlank { fallbackPhone },
                photoBase64 = obj.optString("photoBase64"),
                socialLinks = parseSocialLinksJson(obj.optString("socialLinksJson")),
                updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
            )
        }.getOrElse {
            CreatorProfileData(
                email = fallbackEmail.ifBlank { SUPER_ADMIN_EMAIL },
                phone = fallbackPhone
            )
        }
    }

    private fun cacheProfile(profile: CreatorProfileData) {
        val obj = JSONObject().apply {
            put("gujaratiName", profile.gujaratiName)
            put("designation", profile.designation)
            put("posting", profile.posting)
            put("nativePlace", profile.nativePlace)
            put("purpose", profile.purpose)
            put("email", profile.email)
            put("phone", profile.phone)
            put("photoBase64", profile.photoBase64)
            put("socialLinksJson", encodeSocialLinksJson(profile.socialLinks))
            put("updatedAtMillis", profile.updatedAtMillis)
        }
        prefs.edit().putString(KEY_PROFILE_JSON, obj.toString()).apply()
    }

    fun observeProfile(
        fallbackEmail: String = SUPER_ADMIN_EMAIL,
        fallbackPhone: String = ""
    ): Flow<CreatorProfileData> = callbackFlow {
        val initial = loadCachedProfile(fallbackEmail, fallbackPhone)
        trySend(initial)

        val db = firestoreOrNull()
        if (db == null) {
            close()
            return@callbackFlow
        }

        val listener = db.collection(SETTINGS_COLLECTION)
            .document(CREATOR_PROFILE_DOC_ID)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                if (snap != null && snap.exists()) {
                    val data = snap.data.orEmpty()
                    val profile = CreatorProfileData(
                        gujaratiName = (data["gujaratiName"] as? String).orEmpty()
                            .ifBlank { DEFAULT_CREATOR_GUJARATI_NAME },
                        designation = (data["designation"] as? String).orEmpty()
                            .ifBlank { DEFAULT_CREATOR_DESIGNATION },
                        posting = (data["posting"] as? String).orEmpty()
                            .ifBlank { DEFAULT_CREATOR_POSTING },
                        nativePlace = (data["nativePlace"] as? String).orEmpty()
                            .ifBlank { DEFAULT_CREATOR_NATIVE },
                        purpose = (data["purpose"] as? String).orEmpty()
                            .ifBlank { DEFAULT_CREATOR_PURPOSE },
                        email = (data["email"] as? String).orEmpty()
                            .ifBlank { fallbackEmail.ifBlank { SUPER_ADMIN_EMAIL } },
                        phone = (data["phone"] as? String).orEmpty(),
                        photoBase64 = (data["photoBase64"] as? String).orEmpty(),
                        socialLinks = parseSocialLinksJson(data["socialLinksJson"] as? String),
                        updatedAtMillis = (data["updatedAtMillis"] as? Number)?.toLong() ?: 0L
                    )
                    cacheProfile(profile)
                    trySend(profile)
                }
            }
        awaitClose { listener.remove() }
    }

    suspend fun saveProfile(
        isSuperAdmin: Boolean,
        profile: CreatorProfileData
    ): Result<Unit> {
        if (!isSuperAdmin) {
            return Result.failure(
                IllegalAccessException("ફક્ત સુપર એડમિન જ પ્રોફાઈલ માહિતી બદલી શકે છે.")
            )
        }
        val stamped = profile.copy(
            gujaratiName = profile.gujaratiName.trim().ifBlank { DEFAULT_CREATOR_GUJARATI_NAME }.take(160),
            designation = profile.designation.trim().ifBlank { DEFAULT_CREATOR_DESIGNATION }.take(240),
            posting = profile.posting.trim().ifBlank { DEFAULT_CREATOR_POSTING }.take(600),
            nativePlace = profile.nativePlace.trim().ifBlank { DEFAULT_CREATOR_NATIVE }.take(300),
            purpose = profile.purpose.trim().ifBlank { DEFAULT_CREATOR_PURPOSE }.take(800),
            email = profile.email.trim().ifBlank { SUPER_ADMIN_EMAIL }.take(240),
            phone = profile.phone.trim().take(40),
            photoBase64 = profile.photoBase64.trim(),
            socialLinks = profile.socialLinks.filter { it.handleOrUrl.isNotBlank() },
            updatedAtMillis = System.currentTimeMillis()
        )
        if (stamped.photoBase64.length > MAX_PHOTO_BASE64_LEN) {
            return Result.failure(IllegalArgumentException("ફોટોની સાઈઝ ખૂબ મોટી છે. કૃપા કરીને બીજો ફોટો પસંદ કરો."))
        }

        // Update offline cache immediately
        cacheProfile(stamped)

        val db = firestoreOrNull() ?: return Result.success(Unit)
        val payload = hashMapOf<String, Any?>(
            "gujaratiName" to stamped.gujaratiName,
            "designation" to stamped.designation,
            "posting" to stamped.posting,
            "nativePlace" to stamped.nativePlace,
            "purpose" to stamped.purpose,
            "email" to stamped.email,
            "phone" to stamped.phone,
            "photoBase64" to stamped.photoBase64,
            "socialLinksJson" to encodeSocialLinksJson(stamped.socialLinks),
            "updatedAtMillis" to stamped.updatedAtMillis
        )
        return SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = SETTINGS_COLLECTION,
            docId = CREATOR_PROFILE_DOC_ID,
            rawData = payload,
            isCreate = false,
            moduleLabel = "એપ નિર્માતા પ્રોફાઈલ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
    }

    suspend fun submitFeedback(
        senderName: String,
        beatName: String,
        senderEmail: String,
        message: String
    ): Result<Unit> {
        val cleanMessage = message.trim()
        if (cleanMessage.isEmpty()) {
            return Result.failure(IllegalArgumentException("કૃપા કરીને તમારી સમસ્યા અથવા સૂચન લખો."))
        }
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી."))

        val docId = "fb_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        val payload = hashMapOf<String, Any?>(
            "senderName" to senderName.trim().ifBlank { "વન કર્મચારી" }.take(160),
            "beatName" to beatName.trim().ifBlank { "ખોડિયાર રાઉન્ડ" }.take(160),
            "senderEmail" to senderEmail.trim().take(240),
            "message" to cleanMessage.take(3900),
            "createdAtMillis" to System.currentTimeMillis()
        )
        return SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = FEEDBACK_COLLECTION,
            docId = docId,
            rawData = payload,
            isCreate = true,
            moduleLabel = "સમસ્યા / સૂચન",
            useMerge = false
        )
    }

    fun observeFeedback(isSuperAdmin: Boolean): Flow<List<AppFeedbackItem>> = callbackFlow {
        if (!isSuperAdmin) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val db = firestoreOrNull()
        if (db == null) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }
        val listener = db.collection(FEEDBACK_COLLECTION)
            .orderBy("createdAtMillis", Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                val items = snap?.documents.orEmpty().mapNotNull { doc ->
                    val data = doc.data ?: return@mapNotNull null
                    val msg = (data["message"] as? String).orEmpty().trim()
                    if (msg.isEmpty()) return@mapNotNull null
                    AppFeedbackItem(
                        id = doc.id,
                        senderName = (data["senderName"] as? String).orEmpty().ifBlank { "વન કર્મચારી" },
                        beatName = (data["beatName"] as? String).orEmpty(),
                        senderEmail = (data["senderEmail"] as? String).orEmpty(),
                        message = msg,
                        createdAtMillis = (data["createdAtMillis"] as? Number)?.toLong() ?: 0L,
                        ownerUid = (data["ownerUid"] as? String).orEmpty()
                    )
                }
                trySend(items)
            }
        awaitClose { listener.remove() }
    }

    suspend fun deleteFeedback(isSuperAdmin: Boolean, feedbackId: String): Result<Unit> {
        if (!isSuperAdmin) {
            return Result.failure(IllegalAccessException("ફક્ત સુપર એડમિન જ સૂચન ડિલીટ કરી શકે છે."))
        }
        val db = firestoreOrNull()
            ?: return Result.failure(IllegalStateException("ક્લાઉડ ડેટાબેઝ ઉપલબ્ધ નથી."))
        return try {
            db.collection(FEEDBACK_COLLECTION).document(feedbackId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val code = extractFirestoreErrorCode(e)
            Result.failure(Exception(formatFirestoreCodeGujarati(code, "સૂચન ડિલીટ", e.localizedMessage), e))
        }
    }

    companion object {
        const val SETTINGS_COLLECTION = "settings"
        const val CREATOR_PROFILE_DOC_ID = "creatorProfile"
        const val FEEDBACK_COLLECTION = "appFeedback"
        private const val PREFS_NAME = "creator_profile_cache_prefs"
        private const val KEY_PROFILE_JSON = "creator_profile_json"
        private const val MAX_PHOTO_BASE64_LEN = 380_000

        fun encodeSocialLinksJson(links: List<CreatorSocialLink>): String {
            val arr = JSONArray()
            links.forEach { link ->
                val clean = link.handleOrUrl.trim()
                if (clean.isNotEmpty()) {
                    arr.put(
                        JSONObject().apply {
                            put("id", link.id)
                            put("platform", link.platform.wireKey)
                            put("handleOrUrl", clean)
                        }
                    )
                }
            }
            return arr.toString()
        }

        fun parseSocialLinksJson(raw: String?): List<CreatorSocialLink> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                val out = mutableListOf<CreatorSocialLink>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val platform = SocialPlatform.fromWireKey(obj.optString("platform")) ?: continue
                    val handle = obj.optString("handleOrUrl").trim()
                    if (handle.isEmpty()) continue
                    val id = obj.optString("id").ifBlank { "${platform.wireKey}_$i" }
                    out.add(CreatorSocialLink(id = id, platform = platform, handleOrUrl = handle))
                }
                out
            }.getOrDefault(emptyList())
        }

        /**
         * Safely compresses an image selected via the zero-permission Android Photo Picker
         * into a compact JPEG Base64 string (<= 240 KB raw bytes) so it syncs reliably inside
         * `settings/creatorProfile` offline & online without needing Storage permissions or buckets.
         */
        suspend fun compressPickedImageToBase64(context: Context, uri: Uri): Result<String> =
            withContext(Dispatchers.IO) {
                try {
                    val cr = context.contentResolver
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                        return@withContext Result.failure(IllegalArgumentException("ફોટો વાંચી શકાયો નથી."))
                    }

                    val targetMax = 384
                    var sample = 1
                    while (bounds.outWidth / sample > targetMax * 2 || bounds.outHeight / sample > targetMax * 2) {
                        sample *= 2
                    }

                    val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
                    val rawBmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                        ?: return@withContext Result.failure(IllegalArgumentException("ફોટો લોડ થઈ શક્યો નથી."))

                    // Apply EXIF rotation when present
                    val rotationDeg = runCatching {
                        cr.openInputStream(uri)?.use { stream ->
                            when (ExifInterface(stream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )) {
                                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                else -> 0f
                            }
                        } ?: 0f
                    }.getOrDefault(0f)

                    val orientedBmp = if (rotationDeg != 0f) {
                        val matrix = Matrix().apply { postRotate(rotationDeg) }
                        val rotated = Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
                        if (rotated != rawBmp) rawBmp.recycle()
                        rotated
                    } else rawBmp

                    val maxDim = maxOf(orientedBmp.width, orientedBmp.height)
                    val scaledBmp = if (maxDim > targetMax) {
                        val scale = targetMax.toFloat() / maxDim.toFloat()
                        val w = (orientedBmp.width * scale).toInt().coerceAtLeast(1)
                        val h = (orientedBmp.height * scale).toInt().coerceAtLeast(1)
                        val s = Bitmap.createScaledBitmap(orientedBmp, w, h, true)
                        if (s != orientedBmp) orientedBmp.recycle()
                        s
                    } else orientedBmp

                    var quality = 78
                    var bytes: ByteArray
                    do {
                        val baos = ByteArrayOutputStream()
                        scaledBmp.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                        bytes = baos.toByteArray()
                        quality -= 10
                    } while (bytes.size > 240_000 && quality >= 35)

                    scaledBmp.recycle()
                    val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
                    if (encoded.length > MAX_PHOTO_BASE64_LEN) {
                        Result.failure(IllegalArgumentException("ફોટો સાઈઝ ખૂબ મોટી છે."))
                    } else {
                        Result.success(encoded)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }

        fun decodeBase64ToBitmap(base64: String): Bitmap? {
            if (base64.isBlank()) return null
            return runCatching {
                val cleaned = base64.substringAfter("base64,", base64)
                val bytes = Base64.decode(cleaned, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }.getOrNull()
        }
    }
}
