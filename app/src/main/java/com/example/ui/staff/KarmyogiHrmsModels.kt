package com.example.ui.staff

import android.content.Context
import androidx.compose.ui.graphics.Color
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

// Official Karmyogi HRMS Color Palette
val KarmyogiForestGreen = Color(0xFF1B4332)
val KarmyogiHeritageGold = Color(0xFFB0892B)
val KarmyogiWarmIvory = Color(0xFFF6F5F0)
val KarmyogiCardWhite = Color(0xFFFFFFFF)
val KarmyogiBorder = Color(0xFFE2E0D8)
val KarmyogiTextPrimary = Color(0xFF172820)
val KarmyogiTextMuted = Color(0xFF5F6D66)
val KarmyogiStatusGreen = Color(0xFF15803D)
val KarmyogiStatusGreenBg = Color(0xFFE7F5EC)
val KarmyogiAmber = Color(0xFFD97706)
val KarmyogiBlue = Color(0xFF2563EB)
val KarmyogiTeal = Color(0xFF0F766E)
val KarmyogiRed = Color(0xFFDC2626)

enum class KarmyogiCadre(val code: String, val labelGu: String) {
    PERMANENT("PERMANENT", "કાયમી"),
    FIX_PAY("FIX_PAY", "ફિક્સ-પે");

    companion object {
        fun fromCode(code: String?): KarmyogiCadre =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PERMANENT
    }
}

enum class KarmyogiGender(val code: String, val labelGu: String) {
    MALE("MALE", "પુરુષ"),
    FEMALE("FEMALE", "સ્ત્રી");

    companion object {
        fun fromCode(code: String?): KarmyogiGender =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: MALE
    }
}

data class KarmyogiProfile(
    val cadre: KarmyogiCadre = KarmyogiCadre.PERMANENT,
    val gender: KarmyogiGender = KarmyogiGender.MALE,
    val isConfigured: Boolean = false
)

data class KarmyogiLeaveBalance(
    val cl: Int = 8,
    val rh: Int = 1,
    val el: Int = 142,
    val hpl: Int = 56
)

enum class KarmyogiLeaveCategory(val titleGu: String) {
    DAILY("દૈનિક રજા"),
    LONG_ACCUMULATED("લાંબી / સંચિત રજા"),
    SPECIAL("વિશેષ રજા"),
    FIX_PAY("ફિક્સ-પે રજા")
}

enum class KarmyogiBalanceBucket { NONE, CL, RH, EL, HPL }

data class KarmyogiLeaveOption(
    val code: String,
    val titleGu: String,
    val shortCode: String,
    val subtitleGu: String,
    val category: KarmyogiLeaveCategory,
    val dotColor: Color,
    val balanceBucket: KarmyogiBalanceBucket = KarmyogiBalanceBucket.NONE,
    val deductUnits: Int = 1,
    val permanentOnly: Boolean = false,
    val fixPayOnly: Boolean = false,
    val femaleOnly: Boolean = false,
    val maleOnly: Boolean = false
)

/**
 * GCS Leave Rules, 2002 catalog (filtered automatically by user's Cadre & Gender).
 */
val KARMYOGI_GCS_LEAVE_OPTIONS: List<KarmyogiLeaveOption> = listOf(
    // Daily
    KarmyogiLeaveOption(
        code = "CL",
        titleGu = "પરચુરણ રજા (CL)",
        shortCode = "CL",
        subtitleGu = "1 CL કપાશે • વાર્ષિક મર્યાદા મુજબ",
        category = KarmyogiLeaveCategory.DAILY,
        dotColor = KarmyogiHeritageGold,
        balanceBucket = KarmyogiBalanceBucket.CL
    ),
    KarmyogiLeaveOption(
        code = "RH",
        titleGu = "મરજિયાત રજા (RH)",
        shortCode = "RH",
        subtitleGu = "1 RH કપાશે • સરકારી યાદી મુજબ",
        category = KarmyogiLeaveCategory.DAILY,
        dotColor = KarmyogiAmber,
        balanceBucket = KarmyogiBalanceBucket.RH
    ),
    KarmyogiLeaveOption(
        code = "COMP",
        titleGu = "વળતર રજા (Compensatory Leave)",
        shortCode = "CO",
        subtitleGu = "રજાના દિવસે કરેલી ફરજ સામે",
        category = KarmyogiLeaveCategory.DAILY,
        dotColor = KarmyogiTeal
    ),
    KarmyogiLeaveOption(
        code = "OD",
        titleGu = "ફરજ પર રજા (On Duty Leave)",
        shortCode = "OD",
        subtitleGu = "સત્તાવાર તાલીમ / મીટિંગ / ફરજ",
        category = KarmyogiLeaveCategory.DAILY,
        dotColor = KarmyogiStatusGreen
    ),
    // Long / Accumulated (Permanent)
    KarmyogiLeaveOption(
        code = "EL",
        titleGu = "હક્ક રજા (EL)",
        shortCode = "EL",
        subtitleGu = "1 EL કપાશે • સંચિત ખાતામાંથી",
        category = KarmyogiLeaveCategory.LONG_ACCUMULATED,
        dotColor = KarmyogiBlue,
        balanceBucket = KarmyogiBalanceBucket.EL,
        permanentOnly = true
    ),
    KarmyogiLeaveOption(
        code = "HPL",
        titleGu = "અર્ધ-પગારી રજા (HPL)",
        shortCode = "HPL",
        subtitleGu = "1 HPL કપાશે • તબીબી/અંગત કારણ",
        category = KarmyogiLeaveCategory.LONG_ACCUMULATED,
        dotColor = KarmyogiTeal,
        balanceBucket = KarmyogiBalanceBucket.HPL,
        permanentOnly = true
    ),
    KarmyogiLeaveOption(
        code = "CML",
        titleGu = "રૂપાંતરિત રજા (Commuted Leave)",
        shortCode = "CML",
        subtitleGu = "આપમેળે 2× HPL કપાશે (તબીબી પ્રમાણપત્ર)",
        category = KarmyogiLeaveCategory.LONG_ACCUMULATED,
        dotColor = KarmyogiTeal,
        balanceBucket = KarmyogiBalanceBucket.HPL,
        deductUnits = 2,
        permanentOnly = true
    ),
    KarmyogiLeaveOption(
        code = "LND",
        titleGu = "જમા ન હોય તેવી રજા (LND)",
        shortCode = "LND",
        subtitleGu = "ભવિષ્યની HPL સામે મંજૂર રજા",
        category = KarmyogiLeaveCategory.LONG_ACCUMULATED,
        dotColor = KarmyogiBlue,
        permanentOnly = true
    ),
    KarmyogiLeaveOption(
        code = "LWP",
        titleGu = "બિન-પગારી રજા (EOL / LWP)",
        shortCode = "LWP",
        subtitleGu = "અસાધારણ / પગાર વગરની રજા",
        category = KarmyogiLeaveCategory.LONG_ACCUMULATED,
        dotColor = KarmyogiRed
    ),
    // Special
    KarmyogiLeaveOption(
        code = "MAT",
        titleGu = "પ્રસૂતિ રજા (Maternity Leave)",
        shortCode = "MAT",
        subtitleGu = "મહિલા કર્મચારી માટે (GCS 2002)",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiHeritageGold,
        femaleOnly = true
    ),
    KarmyogiLeaveOption(
        code = "MISC",
        titleGu = "ગર્ભપાત રજા (Miscarriage Leave)",
        shortCode = "MIS",
        subtitleGu = "મહિલા કર્મચારી માટે (તબીબી પ્રમાણપત્ર)",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiAmber,
        femaleOnly = true
    ),
    KarmyogiLeaveOption(
        code = "PAT",
        titleGu = "પિતૃત્વ રજા (Paternity Leave)",
        shortCode = "PAT",
        subtitleGu = "પુરુષ કર્મચારી માટે (GCS 2002)",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiBlue,
        maleOnly = true
    ),
    KarmyogiLeaveOption(
        code = "CAL",
        titleGu = "બાળ દત્તક રજા (Child Adoption)",
        shortCode = "CAL",
        subtitleGu = "નિયમ મુજબ બાળક દત્તક લેવા બદલ",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiTeal
    ),
    KarmyogiLeaveOption(
        code = "STD",
        titleGu = "અભ્યાસ રજા (Study Leave)",
        shortCode = "STD",
        subtitleGu = "સરકારી મંજૂરી સાથે ઉચ્ચ અભ્યાસ",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiBlue,
        permanentOnly = true
    ),
    KarmyogiLeaveOption(
        code = "SDL",
        titleGu = "ખાસ અશક્તતા રજા (Special Disability)",
        shortCode = "SDL",
        subtitleGu = "ફરજ દરમિયાન ઇજા / અશક્તતા",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiRed
    ),
    KarmyogiLeaveOption(
        code = "SPL",
        titleGu = "વિશેષ રજા (Special Leave)",
        shortCode = "SPL",
        subtitleGu = "સરકારી ઠરાવ મુજબ વિશેષ કિસ્સા",
        category = KarmyogiLeaveCategory.SPECIAL,
        dotColor = KarmyogiHeritageGold
    ),
    // Fix-Pay specific
    KarmyogiLeaveOption(
        code = "FPL",
        titleGu = "ફિક્સ-પે રજા (Fix Pay Leave)",
        shortCode = "FPL",
        subtitleGu = "ફિક્સ-પે કરાર મુજબ નિયત રજા",
        category = KarmyogiLeaveCategory.FIX_PAY,
        dotColor = KarmyogiHeritageGold,
        fixPayOnly = true
    ),
    KarmyogiLeaveOption(
        code = "FPM",
        titleGu = "ફિક્સ-પે તબીબી રજા (Fix Pay Medical)",
        shortCode = "FPM",
        subtitleGu = "તબીબી પ્રમાણપત્ર આધારિત રજા",
        category = KarmyogiLeaveCategory.FIX_PAY,
        dotColor = KarmyogiTeal,
        fixPayOnly = true
    )
)

fun filterLeaveOptionsForProfile(profile: KarmyogiProfile): List<KarmyogiLeaveOption> {
    return KARMYOGI_GCS_LEAVE_OPTIONS.filter { opt ->
        val cadreOk = when {
            opt.permanentOnly && profile.cadre != KarmyogiCadre.PERMANENT -> false
            opt.fixPayOnly && profile.cadre != KarmyogiCadre.FIX_PAY -> false
            else -> true
        }
        val genderOk = when {
            opt.femaleOnly && profile.gender != KarmyogiGender.FEMALE -> false
            opt.maleOnly && profile.gender != KarmyogiGender.MALE -> false
            else -> true
        }
        cadreOk && genderOk
    }
}

data class KarmyogiDayEntry(
    val dateIso: String,
    val statusCode: String, // P, A, WO, CL, RH, EL, HPL, CML, LWP, COMP, OD, MAT, MISC, PAT, CAL, STD, SDL, SPL, FPL, FPM
    val labelGu: String,
    val timestampDisplay: String = "",
    val notes: String = "",
    val gpsSummary: String = "",
    val deductedBucket: String = "",
    val deductedAmount: Int = 0
)

fun statusDotColor(statusCode: String): Color = when (statusCode.uppercase(Locale.ROOT)) {
    "P", "OD", "PRESENT" -> KarmyogiStatusGreen
    "CL", "MAT", "SPL", "FPL" -> KarmyogiHeritageGold
    "RH", "MISC" -> KarmyogiAmber
    "EL", "LND", "PAT", "STD" -> KarmyogiBlue
    "HPL", "CML", "COMP", "CAL", "FPM" -> KarmyogiTeal
    "LWP", "EOL", "A", "SDL" -> KarmyogiRed
    "WO" -> Color(0xFF94A3B8)
    else -> KarmyogiHeritageGold
}

fun statusDisplayLabelGu(statusCode: String): String = when (statusCode.uppercase(Locale.ROOT)) {
    "P", "PRESENT" -> "હાજર"
    "A" -> "ગેરહાજર"
    "WO" -> "સાપ્તાહિક રજા (WO)"
    "L" -> "રજા"
    else -> KARMYOGI_GCS_LEAVE_OPTIONS.firstOrNull {
        it.code.equals(statusCode, ignoreCase = true) || it.shortCode.equals(statusCode, ignoreCase = true)
    }?.titleGu ?: statusCode
}

/**
 * Checks if CL on [dateIso] would be adjacent (day before or day after) to EL / HPL / CML.
 * Per GCS Leave Rules, 2002, CL cannot be combined directly with EL/HPL.
 */
fun isClAdjacentToElOrHpl(
    dateIso: String,
    entries: Map<String, KarmyogiDayEntry>
): Boolean {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val parsed = runCatching { fmt.parse(dateIso) }.getOrNull() ?: return false
    val cal = Calendar.getInstance()
    cal.time = parsed
    cal.add(Calendar.DAY_OF_MONTH, -1)
    val prevIso = fmt.format(cal.time)
    cal.time = parsed
    cal.add(Calendar.DAY_OF_MONTH, 1)
    val nextIso = fmt.format(cal.time)

    val longCodes = setOf("EL", "HPL", "CML")
    val prevCode = entries[prevIso]?.statusCode?.uppercase(Locale.ROOT).orEmpty()
    val nextCode = entries[nextIso]?.statusCode?.uppercase(Locale.ROOT).orEmpty()
    return prevCode in longCodes || nextCode in longCodes
}

/**
 * Formats yyyy-MM-dd into official Gujarati display string, e.g. "બુધવાર, 30 ડિસેમ્બર, 2026".
 */
fun formatGujaratiFullDate(isoDate: String): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val date = runCatching { fmt.parse(isoDate) }.getOrNull() ?: return isoDate
    val cal = Calendar.getInstance().apply { time = date }
    val weekdayGu = when (cal.get(Calendar.DAY_OF_WEEK)) {
        Calendar.SUNDAY -> "રવિવાર"
        Calendar.MONDAY -> "સોમવાર"
        Calendar.TUESDAY -> "મંગળવાર"
        Calendar.WEDNESDAY -> "બુધવાર"
        Calendar.THURSDAY -> "ગુરુવાર"
        Calendar.FRIDAY -> "શુક્રવાર"
        Calendar.SATURDAY -> "શનિવાર"
        else -> ""
    }
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val monthGu = gujaratiMonthName(cal.get(Calendar.MONTH))
    val year = cal.get(Calendar.YEAR)
    return "$weekdayGu, $day $monthGu, $year"
}

fun gujaratiMonthName(zeroBasedMonth: Int): String = when (zeroBasedMonth) {
    0 -> "જાન્યુઆરી"
    1 -> "ફેબ્રુઆરી"
    2 -> "માર્ચ"
    3 -> "એપ્રિલ"
    4 -> "મે"
    5 -> "જૂન"
    6 -> "જુલાઈ"
    7 -> "ઓગસ્ટ"
    8 -> "સપ્ટેમ્બર"
    9 -> "ઓક્ટોબર"
    10 -> "નવેમ્બર"
    11 -> "ડિસેમ્બર"
    else -> ""
}

/**
 * Isolated offline-first SharedPreferences store for Karmyogi HRMS profile,
 * editable opening leave balances, and rich GCS status metadata per date.
 * Does NOT alter any existing Room table or Firebase collection (`khodiyarroundfieldapp`).
 */
class KarmyogiHrmsStore(context: Context, userKey: String) {
    private val prefs = context.getSharedPreferences(
        "karmyogi_hrms_prefs_${userKey.ifBlank { "default" }}",
        Context.MODE_PRIVATE
    )

    fun loadProfile(): KarmyogiProfile = KarmyogiProfile(
        cadre = KarmyogiCadre.fromCode(prefs.getString("cadre", null)),
        gender = KarmyogiGender.fromCode(prefs.getString("gender", null)),
        isConfigured = prefs.getBoolean("profile_configured", false)
    )

    fun saveProfile(profile: KarmyogiProfile) {
        prefs.edit()
            .putString("cadre", profile.cadre.code)
            .putString("gender", profile.gender.code)
            .putBoolean("profile_configured", true)
            .apply()
    }

    fun loadBalance(): KarmyogiLeaveBalance = KarmyogiLeaveBalance(
        cl = prefs.getInt("bal_cl", 8),
        rh = prefs.getInt("bal_rh", 1),
        el = prefs.getInt("bal_el", 142),
        hpl = prefs.getInt("bal_hpl", 56)
    )

    fun saveBalance(balance: KarmyogiLeaveBalance) {
        prefs.edit()
            .putInt("bal_cl", balance.cl.coerceAtLeast(0))
            .putInt("bal_rh", balance.rh.coerceAtLeast(0))
            .putInt("bal_el", balance.el.coerceAtLeast(0))
            .putInt("bal_hpl", balance.hpl.coerceAtLeast(0))
            .apply()
    }

    fun loadDayEntries(): Map<String, KarmyogiDayEntry> {
        val raw = prefs.getString("day_entries_json", null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            val result = mutableMapOf<String, KarmyogiDayEntry>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val dateKey = keys.next()
                val obj = root.optJSONObject(dateKey) ?: continue
                result[dateKey] = KarmyogiDayEntry(
                    dateIso = dateKey,
                    statusCode = obj.optString("statusCode", "P"),
                    labelGu = obj.optString("labelGu", "હાજર"),
                    timestampDisplay = obj.optString("timestampDisplay", ""),
                    notes = obj.optString("notes", ""),
                    gpsSummary = obj.optString("gpsSummary", ""),
                    deductedBucket = obj.optString("deductedBucket", ""),
                    deductedAmount = obj.optInt("deductedAmount", 0)
                )
            }
            result
        }.getOrDefault(emptyMap())
    }

    fun saveDayEntries(entries: Map<String, KarmyogiDayEntry>) {
        val root = JSONObject()
        entries.forEach { (dateIso, e) ->
            val obj = JSONObject().apply {
                put("statusCode", e.statusCode)
                put("labelGu", e.labelGu)
                put("timestampDisplay", e.timestampDisplay)
                put("notes", e.notes)
                put("gpsSummary", e.gpsSummary)
                put("deductedBucket", e.deductedBucket)
                put("deductedAmount", e.deductedAmount)
            }
            root.put(dateIso, obj)
        }
        prefs.edit().putString("day_entries_json", root.toString()).apply()
    }
}
