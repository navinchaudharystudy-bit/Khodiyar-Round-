package com.example.data.model

const val SUPER_ADMIN_EMAIL = "navinbhaichaudhary108@gmail.com"
const val SUPER_ADMIN_DISPLAY_NAME = "N.K. Chaudhari"
const val DEFAULT_CREATOR_GUJARATI_NAME = "નવીનભાઈ કાનાભાઈ ચૌધરી"
const val DEFAULT_CREATOR_DESIGNATION = "વનરક્ષક (Forest Guard)"
const val DEFAULT_CREATOR_POSTING = "દુબડી બીટ, ખોડિયાર રાઉન્ડ, ડુંગર દક્ષિણ રેન્જ, ગિરનાર અભયારણ્ય, જૂનાગઢ ડિવિઝન."
const val DEFAULT_CREATOR_NATIVE = "રાણેસરી (થરાદ), બનાસકાંઠા, ગુજરાત."
const val DEFAULT_CREATOR_PURPOSE = "ગુજરાત વન વિભાગના ફિલ્ડ સ્ટાફ માટે ઓફલાઈન-ફર્સ્ટ, ડિજિટલ અને સચોટ કામગીરીનું માધ્યમ."

enum class AccessLevel(
    val wireKey: String,
    val gujaratiTitle: String,
    val shortLabel: String,
    val description: String,
    val hierarchyRank: Int,
    val defaultPin: String
) {
    SUPER_ADMIN(
        wireKey = "super_admin",
        gujaratiTitle = "સુપર એડમિન",
        shortLabel = "સુપર એડમિન",
        description = "$SUPER_ADMIN_DISPLAY_NAME • 100% સંપૂર્ણ નિયંત્રણ, વેરિફાય, એડિટ, ડિલીટ અને પાસવર્ડ મેનેજમેન્ટ",
        hierarchyRank = 0,
        defaultPin = "1111"
    ),
    OFFICER(
        wireKey = "officer",
        gujaratiTitle = "અધિકારી",
        shortLabel = "અધિકારી",
        description = "તમામ ડેટા જોવા, મેનેજ કરવા અને ડાયરી/હાજરી/POR મંજૂર કરવા",
        hierarchyRank = 1,
        defaultPin = "2222"
    ),
    ADMIN(
        wireKey = "admin",
        gujaratiTitle = "એડમિન / વનપાલ",
        shortLabel = "એડમિન / વનપાલ",
        description = "તમામ ડેટા જોવા, મેનેજ કરવા અને ડાયરી/હાજરી/POR મંજૂર કરવા",
        hierarchyRank = 2,
        defaultPin = "2222"
    ),
    STAFF(
        wireKey = "staff",
        gujaratiTitle = "વનરક્ષક",
        shortLabel = "વનરક્ષક",
        description = "ફિલ્ડ ડેટા ઉમેરવા, જોવા અને એડિટ કરવા (મંજૂરી/ડિલીટ વગર)",
        hierarchyRank = 3,
        defaultPin = "3333"
    ),
    VERIFIED_MEMBER(
        wireKey = "verified_member",
        gujaratiTitle = "સ્ટાફ",
        shortLabel = "સ્ટાફ",
        description = "બધો મંજૂર ડેટા વાંચવો અને ફક્ત પોતાના રેકોર્ડ એડિટ કરવા",
        hierarchyRank = 4,
        defaultPin = "4444"
    ),
    READ_ONLY(
        wireKey = "read_only",
        gujaratiTitle = "ફક્ત વાચન સભ્ય",
        shortLabel = "ફક્ત વાચન",
        description = "ફક્ત મંજૂર ડેટા જોઈ શકશે (કોઈ ફેરફાર કે ઉમેરો નહીં)",
        hierarchyRank = 5,
        defaultPin = "5555"
    ),
    PENDING(
        wireKey = "pending",
        gujaratiTitle = "વેરિફિકેશન બાકી",
        shortLabel = "બાકી",
        description = "સુપર એડમિનની મંજૂરી બાદ જ ડેટા દેખાશે",
        hierarchyRank = 6,
        defaultPin = "6666"
    );

    companion object {
        val userSelectableRoles: List<AccessLevel> = listOf(
            SUPER_ADMIN,
            OFFICER,
            ADMIN,
            STAFF,
            VERIFIED_MEMBER,
            READ_ONLY
        )

        val adminAssignableRoles: List<AccessLevel> = listOf(
            OFFICER,
            ADMIN,
            STAFF,
            VERIFIED_MEMBER,
            READ_ONLY
        )

        fun fromWireKey(raw: String?): AccessLevel {
            val clean = raw?.trim()?.lowercase().orEmpty()
            return entries.firstOrNull { it.wireKey == clean || it.name.equals(clean, ignoreCase = true) }
                ?: PENDING
        }
    }
}

/**
 * Dynamic sub-option entry for વનરક્ષક (Beat Guards / Naka Guard) and સ્ટાફ (Tracker / Shramyogi / Labour).
 */
data class RoleSubOption(
    val id: String,
    val label: String,
    val pinHash: String
)

/**
 * Firestore-synced dynamic configuration for sub-role options, PIN hashes, and હોદો dropdown items.
 */
data class DynamicRoleConfig(
    val vanrakshakOptions: List<RoleSubOption> = RolePasswordPolicy.defaultVanrakshakSubOptions(),
    val staffOptions: List<RoleSubOption> = RolePasswordPolicy.defaultStaffSubOptions(),
    val hodoOptions: List<String> = RolePasswordPolicy.DEFAULT_HODO_OPTIONS
) {
    fun optionsFor(level: AccessLevel): List<RoleSubOption> = when (level) {
        AccessLevel.STAFF -> vanrakshakOptions
        AccessLevel.VERIFIED_MEMBER -> staffOptions
        else -> emptyList()
    }
}

object RolePasswordPolicy {
    const val SETTINGS_COLLECTION = "settings"
    const val ROLE_PASSWORDS_DOC_ID = "rolePasswords"
    const val FIELD_VANRAKSHAK_SUB_ROLES_JSON = "vanrakshakSubRolesJson"
    const val FIELD_STAFF_SUB_ROLES_JSON = "staffSubRolesJson"
    const val FIELD_HODO_OPTIONS_JSON = "hodoOptionsJson"
    const val MIN_PIN_LENGTH = 4
    const val MAX_PIN_LENGTH = 20
    const val WRONG_PIN_ERROR_GU = "ખોટો પાસવર્ડ છે, ફરી પ્રયાસ કરો"

    val DEFAULT_HODO_OPTIONS: List<String> = listOf(
        "વનપાલ",
        "વનરક્ષક",
        "ટ્રેકર",
        "શ્રમયોગી",
        "મજૂર"
    )

    fun hasSubOptions(level: AccessLevel): Boolean {
        return level == AccessLevel.STAFF || level == AccessLevel.VERIFIED_MEMBER
    }

    fun sha256Hex(raw: String): String {
        val bytes = java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.trim().toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun defaultVanrakshakSubOptions(): List<RoleSubOption> = listOf(
        RoleSubOption("dubadi_beatguard", "દુબડી બીટગાર્ડ", sha256Hex("4444")),
        RoleSubOption("samudri_beatguard", "સામુદ્રી બીટગાર્ડ", sha256Hex("5555")),
        RoleSubOption("vichhuda_beatguard", "વિછુડા બીટગાર્ડ", sha256Hex("6666")),
        RoleSubOption("naka_guard", "નાકા ગાર્ડ", sha256Hex("7777"))
    )

    fun defaultStaffSubOptions(): List<RoleSubOption> = listOf(
        RoleSubOption("tracker", "ટ્રેકર", sha256Hex("8888")),
        RoleSubOption("shramyogi", "શ્રમયોગી", sha256Hex("9999")),
        RoleSubOption("labour", "લેબર", sha256Hex("1010"))
    )

    fun defaultHashes(): Map<String, String> = mapOf(
        AccessLevel.SUPER_ADMIN.wireKey to sha256Hex(AccessLevel.SUPER_ADMIN.defaultPin),
        AccessLevel.OFFICER.wireKey to sha256Hex(AccessLevel.OFFICER.defaultPin),
        AccessLevel.ADMIN.wireKey to sha256Hex(AccessLevel.ADMIN.defaultPin),
        AccessLevel.STAFF.wireKey to sha256Hex(AccessLevel.STAFF.defaultPin),
        AccessLevel.VERIFIED_MEMBER.wireKey to sha256Hex(AccessLevel.VERIFIED_MEMBER.defaultPin),
        AccessLevel.READ_ONLY.wireKey to sha256Hex(AccessLevel.READ_ONLY.defaultPin),
        "role6" to sha256Hex("6666")
    )

    fun canManagePasswords(actor: AccessLevel): Boolean {
        return actor == AccessLevel.SUPER_ADMIN ||
            actor == AccessLevel.OFFICER ||
            actor == AccessLevel.ADMIN
    }

    fun manageableRolesFor(actor: AccessLevel): List<AccessLevel> = when (actor) {
        AccessLevel.SUPER_ADMIN -> AccessLevel.userSelectableRoles
        AccessLevel.OFFICER, AccessLevel.ADMIN -> AccessLevel.adminAssignableRoles
        else -> emptyList()
    }

    fun canChangePasswordOf(actor: AccessLevel, target: AccessLevel): Boolean {
        return when (actor) {
            AccessLevel.SUPER_ADMIN -> target in AccessLevel.userSelectableRoles
            AccessLevel.OFFICER, AccessLevel.ADMIN -> target != AccessLevel.SUPER_ADMIN && target in AccessLevel.adminAssignableRoles
            else -> false
        }
    }

    const val ERR_CANNOT_CHANGE_SUPER_ADMIN_PIN = "તમને સુપર એડમિનનો પાસવર્ડ બદલવાની સત્તા નથી."
    const val ERR_ONLY_SUPER_ADMIN_CAN_REMOVE = "ફક્ત સુપર એડમિન જ એકાઉન્ટ દૂર કરી શકે છે."
}

data class AccessPermissions(
    val canRead: Boolean,
    val canCreate: Boolean,
    val canEditOwn: Boolean,
    val canEditAll: Boolean,
    val canApprove: Boolean,
    val canDelete: Boolean,
    val canManageUsers: Boolean
)

data class UserAccessRecord(
    val uid: String,
    val email: String,
    val displayName: String,
    val requestedRole: AccessLevel = AccessLevel.STAFF,
    val accessLevel: AccessLevel = AccessLevel.PENDING,
    val verificationStatus: String = STATUS_PENDING,
    val mobileNumber: String = "",
    val assignedBeat: String = "દુબડી બીટ",
    val designation: String = "",
    val remarks: String = "",
    val lastLoginAtMillis: Long = 0L,
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val isRemovedOrBlocked: Boolean
        get() = verificationStatus.equals(STATUS_REMOVED, ignoreCase = true) ||
            verificationStatus.equals(STATUS_BLOCKED, ignoreCase = true)

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_APPROVED = "approved"
        const val STATUS_REJECTED = "rejected"
        const val STATUS_REMOVED = "removed"
        const val STATUS_BLOCKED = "blocked"
    }
}

object RbacPolicy {

    fun isSuperAdminEmail(email: String?): Boolean {
        return email?.trim()?.equals(SUPER_ADMIN_EMAIL, ignoreCase = true) == true
    }

    fun permissionsFor(level: AccessLevel): AccessPermissions = when (level) {
        AccessLevel.SUPER_ADMIN -> AccessPermissions(
            canRead = true,
            canCreate = true,
            canEditOwn = true,
            canEditAll = true,
            canApprove = true,
            canDelete = true,
            canManageUsers = true
        )
        AccessLevel.OFFICER, AccessLevel.ADMIN -> AccessPermissions(
            canRead = true,
            canCreate = true,
            canEditOwn = true,
            canEditAll = true,
            canApprove = true,
            canDelete = true,
            canManageUsers = false
        )
        AccessLevel.STAFF -> AccessPermissions(
            canRead = true,
            canCreate = true,
            canEditOwn = true,
            canEditAll = true,
            canApprove = false,
            canDelete = false,
            canManageUsers = false
        )
        AccessLevel.VERIFIED_MEMBER -> AccessPermissions(
            canRead = true,
            canCreate = true,
            canEditOwn = true,
            canEditAll = false,
            canApprove = false,
            canDelete = false,
            canManageUsers = false
        )
        AccessLevel.READ_ONLY -> AccessPermissions(
            canRead = true,
            canCreate = false,
            canEditOwn = false,
            canEditAll = false,
            canApprove = false,
            canDelete = false,
            canManageUsers = false
        )
        AccessLevel.PENDING -> AccessPermissions(
            canRead = false,
            canCreate = false,
            canEditOwn = false,
            canEditAll = false,
            canApprove = false,
            canDelete = false,
            canManageUsers = false
        )
    }

    fun resolveEffectiveLevel(
        email: String?,
        storedAccessLevel: String?,
        verificationStatus: String?,
        legacyRole: UserRole,
        isLocalMode: Boolean
    ): AccessLevel {
        if (isSuperAdminEmail(email)) return AccessLevel.SUPER_ADMIN
        if (isLocalMode) {
            if (!storedAccessLevel.isNullOrBlank()) {
                val parsed = AccessLevel.fromWireKey(storedAccessLevel)
                if (parsed != AccessLevel.PENDING) return parsed
            }
            return when (legacyRole) {
                UserRole.OFFICER -> AccessLevel.OFFICER
                UserRole.FORESTER -> AccessLevel.ADMIN
                UserRole.LABOUR -> AccessLevel.STAFF
                else -> AccessLevel.STAFF
            }
        }
        val status = verificationStatus?.trim()?.lowercase().orEmpty()
        if (status == UserAccessRecord.STATUS_APPROVED) {
            val parsed = AccessLevel.fromWireKey(storedAccessLevel)
            return if (parsed == AccessLevel.PENDING) AccessLevel.READ_ONLY else parsed
        }
        return AccessLevel.PENDING
    }

    fun canEditRecord(
        level: AccessLevel,
        currentUid: String,
        recordOwnerUid: String,
        matchesOwnName: Boolean = false
    ): Boolean {
        val perms = permissionsFor(level)
        if (perms.canEditAll) return true
        if (!perms.canEditOwn) return false
        if (currentUid.isNotBlank() && recordOwnerUid.isNotBlank() && currentUid == recordOwnerUid) {
            return true
        }
        return matchesOwnName
    }

    fun mapAccessLevelToUserRole(level: AccessLevel, selectedBeat: String): UserRole = when (level) {
        AccessLevel.SUPER_ADMIN, AccessLevel.ADMIN -> UserRole.FORESTER
        AccessLevel.OFFICER -> UserRole.OFFICER
        AccessLevel.STAFF -> when {
            selectedBeat.contains("સામુદ્રી") -> UserRole.BEAT_2_GUARD
            selectedBeat.contains("વિછૂડા") || selectedBeat.contains("વિછુડા") -> UserRole.BEAT_3_GUARD
            selectedBeat.contains("નાકા") -> UserRole.NAKA_GUARD
            else -> UserRole.BEAT_1_GUARD
        }
        AccessLevel.VERIFIED_MEMBER -> when {
            selectedBeat.contains("લેબર") || selectedBeat.contains("મજૂર") -> UserRole.LABOUR
            else -> UserRole.TRACKER
        }
        AccessLevel.READ_ONLY -> UserRole.LABOUR
        AccessLevel.PENDING -> UserRole.LABOUR
    }
}
