package com.example.data.repository

import android.content.Context
import com.example.data.model.AccessLevel
import com.example.data.model.DynamicRoleConfig
import com.example.data.model.RolePasswordPolicy
import com.example.data.model.RoleSubOption
import com.example.data.remote.FirebaseSafeAccess
import com.example.data.remote.SafeFirestoreWrite
import com.example.data.remote.SecurityAuditLogger
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Manages SHA-256 hashed role PINs/passwords, sub-role options (વનરક્ષક/સ્ટાફ),
 * and dynamic હોદો dropdown options stored in Firestore `settings/rolePasswords`,
 * synced in real time across devices with offline SharedPreferences cache and default fallbacks.
 */
class RolePasswordRepository(
    private val context: Context
) {
    private val prefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private fun firestoreOrNull(): FirebaseFirestore? = FirebaseSafeAccess.firestoreOrNull(context)

    fun loadCachedHashes(): Map<String, String> {
        val defaults = RolePasswordPolicy.defaultHashes().toMutableMap()
        val raw = prefs.getString(KEY_HASHES_JSON, null).orEmpty()
        if (raw.isNotBlank()) {
            runCatching {
                val obj = JSONObject(raw)
                obj.keys().forEach { key ->
                    val v = obj.optString(key).trim()
                    if (v.length == 64) defaults[key] = v
                }
            }
        }
        return defaults
    }

    private fun saveCachedHashes(map: Map<String, String>) {
        val obj = JSONObject()
        map.forEach { (k, v) ->
            if (v.isNotBlank()) obj.put(k, v)
        }
        prefs.edit().putString(KEY_HASHES_JSON, obj.toString()).apply()
    }

    fun loadCachedRoleConfig(): DynamicRoleConfig {
        val vanRaw = prefs.getString(KEY_VANRAKSHAK_SUB_ROLES_JSON, null)
        val staffRaw = prefs.getString(KEY_STAFF_SUB_ROLES_JSON, null)
        val hodoRaw = prefs.getString(KEY_HODO_OPTIONS_JSON, null)
        return DynamicRoleConfig(
            vanrakshakOptions = parseSubOptionsJson(vanRaw) ?: RolePasswordPolicy.defaultVanrakshakSubOptions(),
            staffOptions = parseSubOptionsJson(staffRaw) ?: RolePasswordPolicy.defaultStaffSubOptions(),
            hodoOptions = parseStringListJson(hodoRaw) ?: RolePasswordPolicy.DEFAULT_HODO_OPTIONS
        )
    }

    private fun saveCachedRoleConfig(config: DynamicRoleConfig) {
        prefs.edit()
            .putString(KEY_VANRAKSHAK_SUB_ROLES_JSON, encodeSubOptionsJson(config.vanrakshakOptions))
            .putString(KEY_STAFF_SUB_ROLES_JSON, encodeSubOptionsJson(config.staffOptions))
            .putString(KEY_HODO_OPTIONS_JSON, encodeStringListJson(config.hodoOptions))
            .apply()
    }

    private fun parseSubOptionsJson(raw: String?): List<RoleSubOption>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<RoleSubOption>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id").trim()
                val label = obj.optString("label").trim()
                val pinHash = obj.optString("pinHash").trim()
                if (id.isNotEmpty() && label.isNotEmpty() && pinHash.length == 64) {
                    list.add(RoleSubOption(id = id, label = label, pinHash = pinHash))
                }
            }
            list.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun encodeSubOptionsJson(list: List<RoleSubOption>): String {
        val arr = JSONArray()
        list.forEach { opt ->
            val obj = JSONObject()
                .put("id", opt.id)
                .put("label", opt.label)
                .put("pinHash", opt.pinHash)
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun parseStringListJson(raw: String?): List<String>? {
        if (raw.isNullOrBlank()) return null
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<String>()
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty() && item !in list) list.add(item)
            }
            list.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun encodeStringListJson(list: List<String>): String {
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        return arr.toString()
    }

    private fun extractRoleConfigFromSnapshot(data: Map<String, Any>, fallback: DynamicRoleConfig): DynamicRoleConfig {
        val van = parseSubOptionsJson(data[RolePasswordPolicy.FIELD_VANRAKSHAK_SUB_ROLES_JSON] as? String)
            ?: fallback.vanrakshakOptions
        val staff = parseSubOptionsJson(data[RolePasswordPolicy.FIELD_STAFF_SUB_ROLES_JSON] as? String)
            ?: fallback.staffOptions
        val hodo = parseStringListJson(data[RolePasswordPolicy.FIELD_HODO_OPTIONS_JSON] as? String)
            ?: fallback.hodoOptions
        return DynamicRoleConfig(
            vanrakshakOptions = van,
            staffOptions = staff,
            hodoOptions = hodo
        )
    }

    suspend fun fetchHashes(): Map<String, String> {
        val merged = loadCachedHashes().toMutableMap()
        val db = firestoreOrNull() ?: return merged
        return try {
            val snap = db.collection(RolePasswordPolicy.SETTINGS_COLLECTION)
                .document(RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID)
                .get()
                .await()
            if (snap.exists()) {
                val data = snap.data.orEmpty()
                data.forEach { (k, v) ->
                    if (k in ALLOWED_ROLE_KEYS && v is String && v.length == 64) {
                        merged[k] = v
                    }
                }
                saveCachedHashes(merged)
                val updatedConfig = extractRoleConfigFromSnapshot(data, loadCachedRoleConfig())
                saveCachedRoleConfig(updatedConfig)
            }
            merged
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            merged
        }
    }

    suspend fun fetchRoleConfig(): DynamicRoleConfig {
        val fallback = loadCachedRoleConfig()
        val db = firestoreOrNull() ?: return fallback
        return try {
            val snap = db.collection(RolePasswordPolicy.SETTINGS_COLLECTION)
                .document(RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID)
                .get()
                .await()
            if (snap.exists()) {
                val updated = extractRoleConfigFromSnapshot(snap.data.orEmpty(), fallback)
                saveCachedRoleConfig(updated)
                updated
            } else {
                fallback
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fallback
        }
    }

    fun observeHashes(): Flow<Map<String, String>> = callbackFlow {
        val initial = loadCachedHashes()
        trySend(initial)

        val db = firestoreOrNull()
        if (db == null) {
            close()
            return@callbackFlow
        }
        val listener = db.collection(RolePasswordPolicy.SETTINGS_COLLECTION)
            .document(RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                if (snap != null && snap.exists()) {
                    val data = snap.data.orEmpty()
                    val merged = loadCachedHashes().toMutableMap()
                    data.forEach { (k, v) ->
                        if (k in ALLOWED_ROLE_KEYS && v is String && v.length == 64) {
                            merged[k] = v
                        }
                    }
                    saveCachedHashes(merged)
                    trySend(merged)
                }
            }
        awaitClose { listener.remove() }
    }

    fun observeRoleConfig(): Flow<DynamicRoleConfig> = callbackFlow {
        trySend(loadCachedRoleConfig())

        val db = firestoreOrNull()
        if (db == null) {
            close()
            return@callbackFlow
        }
        val listener = db.collection(RolePasswordPolicy.SETTINGS_COLLECTION)
            .document(RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID)
            .addSnapshotListener { snap, error ->
                if (error != null) return@addSnapshotListener
                if (snap != null && snap.exists()) {
                    val updated = extractRoleConfigFromSnapshot(snap.data.orEmpty(), loadCachedRoleConfig())
                    saveCachedRoleConfig(updated)
                    trySend(updated)
                }
            }
        awaitClose { listener.remove() }
    }

    /**
     * Checks input PIN against the latest SHA-256 hash (Firestore when online, cached/default offline).
     */
    suspend fun verifyPin(role: AccessLevel, inputPin: String): Boolean {
        val clean = inputPin.trim()
        if (clean.isEmpty()) return false
        val hashes = fetchHashes()
        val expectedHash = hashes[role.wireKey]
            ?: RolePasswordPolicy.sha256Hex(role.defaultPin)
        val inputHash = RolePasswordPolicy.sha256Hex(clean)
        return inputHash.equals(expectedHash, ignoreCase = true)
    }

    /**
     * Checks input PIN for a specific sub-option under વનરક્ષક (STAFF) or સ્ટાફ (VERIFIED_MEMBER).
     */
    suspend fun verifySubOptionPin(
        parentLevel: AccessLevel,
        optionId: String,
        inputPin: String
    ): Boolean {
        val clean = inputPin.trim()
        if (clean.isEmpty()) return false
        val config = fetchRoleConfig()
        val target = config.optionsFor(parentLevel).firstOrNull { it.id == optionId } ?: return false
        val inputHash = RolePasswordPolicy.sha256Hex(clean)
        return inputHash.equals(target.pinHash, ignoreCase = true)
    }

    /**
     * Updates a role's SHA-256 password hash in `settings/rolePasswords` using SafeFirestoreWrite.
     * Strictly enforces hierarchy permissions on both client and Firestore rules.
     */
    suspend fun updateRolePassword(
        actorLevel: AccessLevel,
        targetLevel: AccessLevel,
        newPin: String,
        changedBy: String = actorLevel.gujaratiTitle
    ): Result<Unit> {
        if (targetLevel == AccessLevel.SUPER_ADMIN && actorLevel != AccessLevel.SUPER_ADMIN) {
            return Result.failure(
                IllegalAccessException(RolePasswordPolicy.ERR_CANNOT_CHANGE_SUPER_ADMIN_PIN)
            )
        }
        if (!RolePasswordPolicy.canChangePasswordOf(actorLevel, targetLevel)) {
            return Result.failure(
                IllegalAccessException("તમને '${targetLevel.gujaratiTitle}' નો પાસવર્ડ બદલવાનો અધિકાર નથી.")
            )
        }
        val cleanPin = newPin.trim()
        if (cleanPin.length < RolePasswordPolicy.MIN_PIN_LENGTH) {
            return Result.failure(
                IllegalArgumentException("પાસવર્ડ (PIN) ઓછામાં ઓછા ${RolePasswordPolicy.MIN_PIN_LENGTH} અક્ષર/અંકનો હોવો જોઈએ.")
            )
        }
        if (cleanPin.length > RolePasswordPolicy.MAX_PIN_LENGTH) {
            return Result.failure(
                IllegalArgumentException("પાસવર્ડ વધુમાં વધુ ${RolePasswordPolicy.MAX_PIN_LENGTH} અક્ષરનો હોવો જોઈએ.")
            )
        }

        val newHash = RolePasswordPolicy.sha256Hex(cleanPin)
        val updatedCache = loadCachedHashes().toMutableMap()
        updatedCache[targetLevel.wireKey] = newHash
        saveCachedHashes(updatedCache)

        val db = firestoreOrNull() ?: return Result.success(Unit)
        val payload = hashMapOf<String, Any?>(
            targetLevel.wireKey to newHash,
            "updatedBy" to changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(120),
            "updatedAtMillis" to System.currentTimeMillis()
        )
        val res = SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = RolePasswordPolicy.SETTINGS_COLLECTION,
            docId = RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID,
            rawData = payload,
            isCreate = false,
            moduleLabel = "પાસવર્ડ મેનેજમેન્ટ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (res.isSuccess) {
            SecurityAuditLogger.logEvent(
                context = context,
                action = "PASSWORD_CHANGE",
                actorLevel = actorLevel,
                changedBy = changedBy,
                targetRole = targetLevel.wireKey,
                summary = "'${targetLevel.gujaratiTitle}' નો પાસવર્ડ (PIN) બદલવામાં આવ્યો."
            )
        }
        return res
    }

    /**
     * Admin (SUPER_ADMIN / OFFICER / ADMIN) adds or updates a sub-option under વનરક્ષક or સ્ટાફ.
     */
    suspend fun upsertSubOption(
        actorLevel: AccessLevel,
        parentLevel: AccessLevel,
        optionId: String?,
        label: String,
        pin: String?,
        changedBy: String = actorLevel.gujaratiTitle
    ): Result<DynamicRoleConfig> {
        if (!RolePasswordPolicy.canManagePasswords(actorLevel)) {
            return Result.failure(IllegalAccessException("ફક્ત સુપર એડમિન, અધિકારી અથવા વનપાલ જ આ ફેરફાર કરી શકે છે."))
        }
        if (!RolePasswordPolicy.hasSubOptions(parentLevel)) {
            return Result.failure(IllegalArgumentException("આ ભૂમિકા માટે સબ-ઓપ્શન માન્ય નથી."))
        }
        val cleanLabel = label.trim()
        if (cleanLabel.length < 2) {
            return Result.failure(IllegalArgumentException("કૃપા કરીને ઓછામાં ઓછા 2 અક્ષરનું નામ દાખલ કરો."))
        }

        val currentConfig = loadCachedRoleConfig()
        val currentList = currentConfig.optionsFor(parentLevel).toMutableList()
        val existingIdx = if (!optionId.isNullOrBlank()) currentList.indexOfFirst { it.id == optionId } else -1

        val cleanPin = pin?.trim().orEmpty()
        if (existingIdx == -1 && cleanPin.length < RolePasswordPolicy.MIN_PIN_LENGTH) {
            return Result.failure(
                IllegalArgumentException("નવા ઓપ્શન માટે ઓછામાં ઓછો ${RolePasswordPolicy.MIN_PIN_LENGTH} અંકનો PIN દાખલ કરો.")
            )
        }
        if (cleanPin.isNotEmpty() && (cleanPin.length < RolePasswordPolicy.MIN_PIN_LENGTH || cleanPin.length > RolePasswordPolicy.MAX_PIN_LENGTH)) {
            return Result.failure(
                IllegalArgumentException("PIN ${RolePasswordPolicy.MIN_PIN_LENGTH} થી ${RolePasswordPolicy.MAX_PIN_LENGTH} અક્ષર/અંકનો હોવો જોઈએ.")
            )
        }

        val updatedOption = if (existingIdx >= 0) {
            val prev = currentList[existingIdx]
            prev.copy(
                label = cleanLabel,
                pinHash = if (cleanPin.isNotEmpty()) RolePasswordPolicy.sha256Hex(cleanPin) else prev.pinHash
            )
        } else {
            val generatedId = "opt_${UUID.randomUUID().toString().take(8)}"
            RoleSubOption(
                id = generatedId,
                label = cleanLabel,
                pinHash = RolePasswordPolicy.sha256Hex(cleanPin)
            )
        }

        if (existingIdx >= 0) currentList[existingIdx] = updatedOption else currentList.add(updatedOption)

        val updatedConfig = if (parentLevel == AccessLevel.STAFF) {
            currentConfig.copy(vanrakshakOptions = currentList)
        } else {
            currentConfig.copy(staffOptions = currentList)
        }
        saveCachedRoleConfig(updatedConfig)

        val db = firestoreOrNull() ?: return Result.success(updatedConfig)
        val fieldName = if (parentLevel == AccessLevel.STAFF) {
            RolePasswordPolicy.FIELD_VANRAKSHAK_SUB_ROLES_JSON
        } else {
            RolePasswordPolicy.FIELD_STAFF_SUB_ROLES_JSON
        }
        val payload = hashMapOf<String, Any?>(
            fieldName to encodeSubOptionsJson(currentList),
            "updatedBy" to changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(120),
            "updatedAtMillis" to System.currentTimeMillis()
        )
        val writeRes = SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = RolePasswordPolicy.SETTINGS_COLLECTION,
            docId = RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID,
            rawData = payload,
            isCreate = false,
            moduleLabel = "સબ-ઓપ્શન મેનેજમેન્ટ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (writeRes.isSuccess) {
            val actDesc = if (existingIdx >= 0) {
                if (cleanPin.isNotEmpty()) "નામ અને PIN બદલ્યા" else "નામ સુધાર્યું"
            } else {
                "નવો ઓપ્શન ઉમેર્યો"
            }
            SecurityAuditLogger.logEvent(
                context = context,
                action = "SUB_OPTION_UPDATE",
                actorLevel = actorLevel,
                changedBy = changedBy,
                targetRole = parentLevel.wireKey,
                summary = "${parentLevel.gujaratiTitle} → '$cleanLabel' ($actDesc)."
            )
        }
        return writeRes.map { updatedConfig }
    }

    /**
     * Admin (SUPER_ADMIN / OFFICER / ADMIN) deletes a sub-option (keeping at least 1 option active).
     */
    suspend fun deleteSubOption(
        actorLevel: AccessLevel,
        parentLevel: AccessLevel,
        optionId: String,
        changedBy: String = actorLevel.gujaratiTitle
    ): Result<DynamicRoleConfig> {
        if (!RolePasswordPolicy.canManagePasswords(actorLevel)) {
            return Result.failure(IllegalAccessException("ફક્ત સુપર એડમિન, અધિકારી અથવા વનપાલ જ આ ફેરફાર કરી શકે છે."))
        }
        val currentConfig = loadCachedRoleConfig()
        val currentList = currentConfig.optionsFor(parentLevel)
        if (currentList.size <= 1) {
            return Result.failure(IllegalArgumentException("ઓછામાં ઓછો 1 ઓપ્શન રાખવો ફરજિયાત છે."))
        }
        val removedLabel = currentList.firstOrNull { it.id == optionId }?.label.orEmpty()
        val nextList = currentList.filterNot { it.id == optionId }
        val updatedConfig = if (parentLevel == AccessLevel.STAFF) {
            currentConfig.copy(vanrakshakOptions = nextList)
        } else {
            currentConfig.copy(staffOptions = nextList)
        }
        saveCachedRoleConfig(updatedConfig)

        val db = firestoreOrNull() ?: return Result.success(updatedConfig)
        val fieldName = if (parentLevel == AccessLevel.STAFF) {
            RolePasswordPolicy.FIELD_VANRAKSHAK_SUB_ROLES_JSON
        } else {
            RolePasswordPolicy.FIELD_STAFF_SUB_ROLES_JSON
        }
        val payload = hashMapOf<String, Any?>(
            fieldName to encodeSubOptionsJson(nextList),
            "updatedBy" to changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(120),
            "updatedAtMillis" to System.currentTimeMillis()
        )
        val writeRes = SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = RolePasswordPolicy.SETTINGS_COLLECTION,
            docId = RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID,
            rawData = payload,
            isCreate = false,
            moduleLabel = "સબ-ઓપ્શન મેનેજમેન્ટ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (writeRes.isSuccess) {
            SecurityAuditLogger.logEvent(
                context = context,
                action = "SUB_OPTION_DELETE",
                actorLevel = actorLevel,
                changedBy = changedBy,
                targetRole = parentLevel.wireKey,
                summary = "${parentLevel.gujaratiTitle} → '$removedLabel' ઓપ્શન દૂર કર્યો."
            )
        }
        return writeRes.map { updatedConfig }
    }

    /**
     * Admin (SUPER_ADMIN / OFFICER / ADMIN) saves updated list of હોદો dropdown options to Firestore.
     */
    suspend fun updateHodoOptions(
        actorLevel: AccessLevel,
        options: List<String>,
        changedBy: String = actorLevel.gujaratiTitle
    ): Result<DynamicRoleConfig> {
        if (!RolePasswordPolicy.canManagePasswords(actorLevel)) {
            return Result.failure(IllegalAccessException("ફક્ત સુપર એડમિન, અધિકારી અથવા વનપાલ જ હોદો યાદી બદલી શકે છે."))
        }
        val cleaned = options.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleaned.isEmpty()) {
            return Result.failure(IllegalArgumentException("ઓછામાં ઓછો 1 હોદો રાખવો ફરજિયાત છે."))
        }
        val updatedConfig = loadCachedRoleConfig().copy(hodoOptions = cleaned)
        saveCachedRoleConfig(updatedConfig)

        val db = firestoreOrNull() ?: return Result.success(updatedConfig)
        val payload = hashMapOf<String, Any?>(
            RolePasswordPolicy.FIELD_HODO_OPTIONS_JSON to encodeStringListJson(cleaned),
            "updatedBy" to changedBy.trim().ifBlank { actorLevel.gujaratiTitle }.take(120),
            "updatedAtMillis" to System.currentTimeMillis()
        )
        val writeRes = SafeFirestoreWrite.safeFirestoreWrite(
            context = context,
            db = db,
            collection = RolePasswordPolicy.SETTINGS_COLLECTION,
            docId = RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID,
            rawData = payload,
            isCreate = false,
            moduleLabel = "હોદો મેનેજમેન્ટ",
            useMerge = true,
            includeOwnerUidOnMerge = false
        )
        if (writeRes.isSuccess) {
            SecurityAuditLogger.logEvent(
                context = context,
                action = "HODO_UPDATE",
                actorLevel = actorLevel,
                changedBy = changedBy,
                summary = "'હોદો' ડ્રોપડાઉન યાદી અપડેટ કરી (${cleaned.size} ઓપ્શન્સ)."
            )
        }
        return writeRes.map { updatedConfig }
    }

    /**
     * Seeds default SHA-256 role password hashes and sub-role/hodo defaults if missing.
     * Should only be invoked by Super Admin sessions.
     */
    suspend fun seedDefaultsIfMissing(actorLevel: AccessLevel) {
        if (actorLevel != AccessLevel.SUPER_ADMIN) return
        val db = firestoreOrNull() ?: return
        try {
            val snap = db.collection(RolePasswordPolicy.SETTINGS_COLLECTION)
                .document(RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID)
                .get()
                .await()
            val payload = HashMap<String, Any?>()
            if (!snap.exists()) {
                RolePasswordPolicy.defaultHashes().forEach { (k, v) -> payload[k] = v }
                payload[RolePasswordPolicy.FIELD_VANRAKSHAK_SUB_ROLES_JSON] =
                    encodeSubOptionsJson(RolePasswordPolicy.defaultVanrakshakSubOptions())
                payload[RolePasswordPolicy.FIELD_STAFF_SUB_ROLES_JSON] =
                    encodeSubOptionsJson(RolePasswordPolicy.defaultStaffSubOptions())
                payload[RolePasswordPolicy.FIELD_HODO_OPTIONS_JSON] =
                    encodeStringListJson(RolePasswordPolicy.DEFAULT_HODO_OPTIONS)
                payload["updatedAtMillis"] = System.currentTimeMillis()
                SafeFirestoreWrite.safeFirestoreWrite(
                    context = context,
                    db = db,
                    collection = RolePasswordPolicy.SETTINGS_COLLECTION,
                    docId = RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID,
                    rawData = payload,
                    isCreate = true,
                    moduleLabel = "પાસવર્ડ સેટિંગ્સ",
                    useMerge = true,
                    includeOwnerUidOnMerge = false
                )
            } else {
                val data = snap.data.orEmpty()
                if (!data.containsKey(AccessLevel.OFFICER.wireKey)) {
                    payload[AccessLevel.OFFICER.wireKey] = RolePasswordPolicy.sha256Hex(AccessLevel.OFFICER.defaultPin)
                }
                if (!data.containsKey(RolePasswordPolicy.FIELD_VANRAKSHAK_SUB_ROLES_JSON)) {
                    payload[RolePasswordPolicy.FIELD_VANRAKSHAK_SUB_ROLES_JSON] =
                        encodeSubOptionsJson(RolePasswordPolicy.defaultVanrakshakSubOptions())
                }
                if (!data.containsKey(RolePasswordPolicy.FIELD_STAFF_SUB_ROLES_JSON)) {
                    payload[RolePasswordPolicy.FIELD_STAFF_SUB_ROLES_JSON] =
                        encodeSubOptionsJson(RolePasswordPolicy.defaultStaffSubOptions())
                }
                if (!data.containsKey(RolePasswordPolicy.FIELD_HODO_OPTIONS_JSON)) {
                    payload[RolePasswordPolicy.FIELD_HODO_OPTIONS_JSON] =
                        encodeStringListJson(RolePasswordPolicy.DEFAULT_HODO_OPTIONS)
                }
                if (payload.isNotEmpty()) {
                    payload["updatedAtMillis"] = System.currentTimeMillis()
                    SafeFirestoreWrite.safeFirestoreWrite(
                        context = context,
                        db = db,
                        collection = RolePasswordPolicy.SETTINGS_COLLECTION,
                        docId = RolePasswordPolicy.ROLE_PASSWORDS_DOC_ID,
                        rawData = payload,
                        isCreate = false,
                        moduleLabel = "પાસવર્ડ સેટિંગ્સ",
                        useMerge = true,
                        includeOwnerUidOnMerge = false
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Non-fatal: defaults stay active locally until online
        }
    }

    companion object {
        private const val PREFS_NAME = "role_passwords_cache_prefs"
        private const val KEY_HASHES_JSON = "hashes_json"
        private const val KEY_VANRAKSHAK_SUB_ROLES_JSON = "vanrakshak_sub_roles_json"
        private const val KEY_STAFF_SUB_ROLES_JSON = "staff_sub_roles_json"
        private const val KEY_HODO_OPTIONS_JSON = "hodo_options_json"

        val ALLOWED_ROLE_KEYS = setOf(
            AccessLevel.SUPER_ADMIN.wireKey,
            AccessLevel.OFFICER.wireKey,
            AccessLevel.ADMIN.wireKey,
            AccessLevel.STAFF.wireKey,
            AccessLevel.VERIFIED_MEMBER.wireKey,
            AccessLevel.READ_ONLY.wireKey,
            "role6"
        )
    }
}
