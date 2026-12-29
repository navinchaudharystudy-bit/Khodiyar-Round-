package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.forestDataStore by preferencesDataStore(name = "khodiyar_session_prefs")

data class SavedProfilePreset(
    val displayName: String,
    val mobileNumber: String,
    val role: UserRole,
    val assignedBeat: String
)

data class OfficerSession(
    val displayName: String = "",
    val role: UserRole = UserRole.OFFICER,
    val assignedBeat: String = "ખોડિયાર રાઉન્ડ (તમામ બીટ)",
    val mobileNumber: String = "",
    val foresterPhone: String = "",
    val rfoPhone: String = "",
    val controlRoomPhone: String = "",
    val darkMode: Boolean = false,
    val roleConfigured: Boolean = false,
    val localMode: Boolean = false,
    val lastSyncTimeMillis: Long = 0L,
    val foresterPinHash: String = "",
    val beatGuardPinHash: String = "",
    val localLoginPinHash: String = "",
    val offlineMapCachingEnabled: Boolean = true,
    val geminiApiKey: String = "",
    val isGeminiKeyConfigured: Boolean = false,
    val savedProfiles: List<SavedProfilePreset> = emptyList(),
    val accessLevel: String = "",
    val verificationStatus: String = "",
    val requestedAccessLevel: String = "",
    val userEmail: String = "",
    val creatorContactEmail: String = com.example.data.model.SUPER_ADMIN_EMAIL,
    val creatorContactPhone: String = ""
)

class UserSessionPreferences(private val context: Context) {
    companion object {
        const val LOCAL_MODE_UID = "local_device_officer"
    }

    private object Keys {
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val ROLE = stringPreferencesKey("role")
        val ASSIGNED_BEAT = stringPreferencesKey("assigned_beat")
        val MOBILE_NUMBER = stringPreferencesKey("mobile_number")
        val FORESTER_PHONE = stringPreferencesKey("forester_phone")
        val RFO_PHONE = stringPreferencesKey("rfo_phone")
        val CONTROL_ROOM_PHONE = stringPreferencesKey("control_room_phone")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val ROLE_CONFIGURED = booleanPreferencesKey("role_configured")
        val LOCAL_MODE = booleanPreferencesKey("local_mode")
        val LAST_SYNC = longPreferencesKey("last_sync_millis")
        val FORESTER_PIN_HASH = stringPreferencesKey("forester_pin_hash")
        val BEAT_GUARD_PIN_HASH = stringPreferencesKey("beat_guard_pin_hash")
        val LOCAL_LOGIN_PIN_HASH = stringPreferencesKey("local_login_pin_hash")
        val OFFLINE_MAP_CACHE = booleanPreferencesKey("offline_map_cache_enabled")
        val GEMINI_API_KEY = stringPreferencesKey("bagla_gemini_api_key")
        val SAVED_PROFILES_JSON = stringPreferencesKey("saved_staff_profiles_json")
        val ACCESS_LEVEL = stringPreferencesKey("rbac_access_level")
        val VERIFICATION_STATUS = stringPreferencesKey("rbac_verification_status")
        val REQUESTED_ACCESS_LEVEL = stringPreferencesKey("rbac_requested_access_level")
        val USER_EMAIL = stringPreferencesKey("rbac_user_email")
        val CREATOR_CONTACT_EMAIL = stringPreferencesKey("creator_contact_email")
        val CREATOR_CONTACT_PHONE = stringPreferencesKey("creator_contact_phone")
        val CACHED_ACCESS_USERS_JSON = stringPreferencesKey("rbac_cached_users_json")
    }

    val sessionFlow: Flow<OfficerSession> = context.forestDataStore.data.map { prefs ->
        val role = UserRole.safeValueOf(prefs[Keys.ROLE])
        val savedList = parseSavedProfiles(prefs[Keys.SAVED_PROFILES_JSON].orEmpty())
        val normalizedBeat = com.example.data.model.ForestCatalogs.normalizeBeatName(
            prefs[Keys.ASSIGNED_BEAT] ?: role.defaultBeat
        )
        OfficerSession(
            displayName = prefs[Keys.DISPLAY_NAME].orEmpty(),
            role = role,
            assignedBeat = normalizedBeat,
            mobileNumber = prefs[Keys.MOBILE_NUMBER].orEmpty(),
            foresterPhone = prefs[Keys.FORESTER_PHONE].orEmpty(),
            rfoPhone = prefs[Keys.RFO_PHONE].orEmpty(),
            controlRoomPhone = prefs[Keys.CONTROL_ROOM_PHONE].orEmpty(),
            darkMode = prefs[Keys.DARK_MODE] ?: false,
            roleConfigured = prefs[Keys.ROLE_CONFIGURED] ?: false,
            localMode = prefs[Keys.LOCAL_MODE] ?: false,
            lastSyncTimeMillis = prefs[Keys.LAST_SYNC] ?: 0L,
            foresterPinHash = prefs[Keys.FORESTER_PIN_HASH].orEmpty(),
            beatGuardPinHash = prefs[Keys.BEAT_GUARD_PIN_HASH].orEmpty(),
            localLoginPinHash = prefs[Keys.LOCAL_LOGIN_PIN_HASH].orEmpty(),
            offlineMapCachingEnabled = prefs[Keys.OFFLINE_MAP_CACHE] ?: true,
            geminiApiKey = "",
            isGeminiKeyConfigured = prefs[Keys.GEMINI_API_KEY].orEmpty().isNotBlank(),
            savedProfiles = savedList,
            accessLevel = prefs[Keys.ACCESS_LEVEL].orEmpty(),
            verificationStatus = prefs[Keys.VERIFICATION_STATUS].orEmpty(),
            requestedAccessLevel = prefs[Keys.REQUESTED_ACCESS_LEVEL].orEmpty(),
            userEmail = prefs[Keys.USER_EMAIL].orEmpty(),
            creatorContactEmail = prefs[Keys.CREATOR_CONTACT_EMAIL].orEmpty()
                .ifBlank { com.example.data.model.SUPER_ADMIN_EMAIL },
            creatorContactPhone = prefs[Keys.CREATOR_CONTACT_PHONE].orEmpty()
        )
    }

    suspend fun saveProfile(
        displayName: String,
        role: UserRole,
        assignedBeat: String,
        mobileNumber: String,
        foresterPhone: String,
        rfoPhone: String
    ) {
        val cleanName = displayName.trim()
        val cleanMobile = mobileNumber.trim()
        val cleanBeat = com.example.data.model.ForestCatalogs.normalizeBeatName(
            assignedBeat.trim().ifBlank { role.defaultBeat }
        )
        context.forestDataStore.edit { prefs ->
            prefs[Keys.DISPLAY_NAME] = cleanName
            prefs[Keys.ROLE] = role.name
            prefs[Keys.ASSIGNED_BEAT] = cleanBeat
            prefs[Keys.MOBILE_NUMBER] = cleanMobile
            prefs[Keys.FORESTER_PHONE] = foresterPhone.trim()
            prefs[Keys.RFO_PHONE] = rfoPhone.trim()
            prefs[Keys.ROLE_CONFIGURED] = true

            if (cleanName.length >= 2) {
                val existing = parseSavedProfiles(prefs[Keys.SAVED_PROFILES_JSON].orEmpty()).toMutableList()
                existing.removeAll { it.displayName.equals(cleanName, ignoreCase = true) }
                existing.add(0, SavedProfilePreset(cleanName, cleanMobile, role, cleanBeat))
                prefs[Keys.SAVED_PROFILES_JSON] = encodeSavedProfiles(existing.take(25))
            }
        }
    }

    private fun parseSavedProfiles(raw: String): List<SavedProfilePreset> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.optString("name").trim()
                    if (name.isBlank()) continue
                    add(
                        SavedProfilePreset(
                            displayName = name,
                            mobileNumber = o.optString("mobile"),
                            role = UserRole.safeValueOf(o.optString("role")),
                            assignedBeat = com.example.data.model.ForestCatalogs.normalizeBeatName(
                                o.optString("beat")
                            )
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeSavedProfiles(items: List<SavedProfilePreset>): String {
        val arr = JSONArray()
        items.forEach { p ->
            arr.put(
                JSONObject().apply {
                    put("name", p.displayName)
                    put("mobile", p.mobileNumber)
                    put("role", p.role.name)
                    put("beat", p.assignedBeat)
                }
            )
        }
        return arr.toString()
    }

    suspend fun saveRolePinHash(isForester: Boolean, pinHash: String) {
        context.forestDataStore.edit { prefs ->
            if (isForester) {
                prefs[Keys.FORESTER_PIN_HASH] = pinHash
            } else {
                prefs[Keys.BEAT_GUARD_PIN_HASH] = pinHash
            }
        }
    }

    suspend fun setOfflineMapCaching(enabled: Boolean) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.OFFLINE_MAP_CACHE] = enabled
        }
    }

    suspend fun setLocalMode(enabled: Boolean) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.LOCAL_MODE] = enabled
        }
    }

    suspend fun enterLocalModeWithSavedProfile(
        newPinHash: String? = null,
        displayName: String? = null,
        role: UserRole? = null,
        forceResetPin: Boolean = false
    ) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.LOCAL_MODE] = true
            if (!newPinHash.isNullOrBlank()) {
                if (forceResetPin || prefs[Keys.LOCAL_LOGIN_PIN_HASH].isNullOrBlank()) {
                    prefs[Keys.LOCAL_LOGIN_PIN_HASH] = newPinHash
                }
            }
            val cleanName = displayName?.trim().orEmpty()
            if (cleanName.isNotBlank()) {
                prefs[Keys.DISPLAY_NAME] = cleanName
            } else if (prefs[Keys.DISPLAY_NAME].isNullOrBlank()) {
                prefs[Keys.DISPLAY_NAME] = "વન અધિકારી"
            }
            if (role != null) {
                prefs[Keys.ROLE] = role.name
                prefs[Keys.ASSIGNED_BEAT] = role.defaultBeat
            }
            // Guarantee direct entry into Home Dashboard without getting stuck on a second setup/PIN loop
            prefs[Keys.ROLE_CONFIGURED] = true
        }
    }

    suspend fun enterInstantLocalMode() {
        enterLocalModeWithSavedProfile()
    }

    suspend fun resetLocalLoginPin(newPinHash: String) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.LOCAL_LOGIN_PIN_HASH] = newPinHash
        }
    }

    suspend fun setDarkMode(enabled: Boolean) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.DARK_MODE] = enabled
        }
    }

    suspend fun updateEmergencyContacts(
        foresterPhone: String,
        rfoPhone: String,
        controlRoomPhone: String? = null
    ) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.FORESTER_PHONE] = foresterPhone.trim()
            prefs[Keys.RFO_PHONE] = rfoPhone.trim()
            if (controlRoomPhone != null) {
                prefs[Keys.CONTROL_ROOM_PHONE] = controlRoomPhone.trim()
            }
        }
    }

    suspend fun updateLastSyncTime(millis: Long) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC] = millis
        }
    }

    suspend fun saveGeminiApiKey(apiKey: String) {
        context.forestDataStore.edit { prefs ->
            val trimmed = apiKey.trim()
            if (trimmed.isEmpty()) {
                prefs.remove(Keys.GEMINI_API_KEY)
            } else {
                val packed = com.example.util.AiKeyCryptoHelper.packForLocalCache(trimmed)
                if (packed.isNotBlank()) {
                    prefs[Keys.GEMINI_API_KEY] = packed
                } else {
                    prefs.remove(Keys.GEMINI_API_KEY)
                }
            }
        }
    }

    suspend fun getDecryptedGeminiApiKey(): String {
        val prefs = context.forestDataStore.data.first()
        val stored = prefs[Keys.GEMINI_API_KEY].orEmpty()
        if (stored.isBlank()) return ""
        val plain = com.example.util.AiKeyCryptoHelper.unpackFromLocalCache(stored)
        // Silently upgrade legacy plaintext DataStore entries to encrypted storage
        if (plain.isNotBlank() && !com.example.util.AiKeyCryptoHelper.isEncryptedLocalEntry(stored)) {
            saveGeminiApiKey(plain)
        }
        return plain
    }

    suspend fun saveAccessProfile(
        email: String,
        displayName: String,
        role: UserRole,
        assignedBeat: String,
        mobileNumber: String,
        requestedLevel: com.example.data.model.AccessLevel,
        accessLevel: com.example.data.model.AccessLevel,
        verificationStatus: String
    ) {
        val cleanName = displayName.trim()
        val cleanMobile = mobileNumber.trim()
        val cleanBeat = com.example.data.model.ForestCatalogs.normalizeBeatName(
            assignedBeat.trim().ifBlank { role.defaultBeat }
        )
        context.forestDataStore.edit { prefs ->
            prefs[Keys.USER_EMAIL] = email.trim()
            prefs[Keys.DISPLAY_NAME] = cleanName
            prefs[Keys.ROLE] = role.name
            prefs[Keys.ASSIGNED_BEAT] = cleanBeat
            prefs[Keys.MOBILE_NUMBER] = cleanMobile
            prefs[Keys.REQUESTED_ACCESS_LEVEL] = requestedLevel.wireKey
            prefs[Keys.ACCESS_LEVEL] = accessLevel.wireKey
            prefs[Keys.VERIFICATION_STATUS] = verificationStatus
            prefs[Keys.ROLE_CONFIGURED] = true

            if (cleanName.length >= 2) {
                val existing = parseSavedProfiles(prefs[Keys.SAVED_PROFILES_JSON].orEmpty()).toMutableList()
                existing.removeAll { it.displayName.equals(cleanName, ignoreCase = true) }
                existing.add(0, SavedProfilePreset(cleanName, cleanMobile, role, cleanBeat))
                prefs[Keys.SAVED_PROFILES_JSON] = encodeSavedProfiles(existing.take(25))
            }
        }
    }

    suspend fun updateAccessStatus(
        accessLevel: com.example.data.model.AccessLevel,
        verificationStatus: String
    ) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.ACCESS_LEVEL] = accessLevel.wireKey
            prefs[Keys.VERIFICATION_STATUS] = verificationStatus
        }
    }

    suspend fun saveCreatorContact(email: String, phone: String) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.CREATOR_CONTACT_EMAIL] = email.trim().ifBlank { com.example.data.model.SUPER_ADMIN_EMAIL }
            prefs[Keys.CREATOR_CONTACT_PHONE] = phone.trim()
        }
    }

    suspend fun saveCachedAccessUsersJson(json: String) {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.CACHED_ACCESS_USERS_JSON] = json
        }
    }

    suspend fun getCachedAccessUsersJson(): String {
        return context.forestDataStore.data.first()[Keys.CACHED_ACCESS_USERS_JSON].orEmpty()
    }

    suspend fun clearSessionOnSignOut() {
        context.forestDataStore.edit { prefs ->
            prefs[Keys.ROLE_CONFIGURED] = false
            prefs[Keys.LOCAL_MODE] = false
            prefs.remove(Keys.ACCESS_LEVEL)
            prefs.remove(Keys.VERIFICATION_STATUS)
            prefs.remove(Keys.REQUESTED_ACCESS_LEVEL)
            prefs.remove(Keys.USER_EMAIL)
        }
    }
}
