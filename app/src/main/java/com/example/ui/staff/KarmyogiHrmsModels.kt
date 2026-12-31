package com.example.ui.staff

import android.content.Context
import android.util.Log
import androidx.compose.ui.graphics.Color
import com.example.data.remote.FirebaseSafeAccess
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

// Official Karmyogi HRMS Color Palette
val KarmyogiForestGreen = Color(0xFF1B4332)
val KarmyogiHeritageGold = Color(0xFFB0892B)
val KarmyogiRustRed = Color(0xFF8C2D19)
val KarmyogiWarmIvory = Color(0xFFF6F5F0)
val KarmyogiCardWhite = Color(0xFFFFFFFF)
val KarmyogiBorder = Color(0xFFE2E0D8)
val KarmyogiTextPrimary = Color(0xFF172820)
val KarmyogiTextMuted = Color(0xFF5F6D66)
val KarmyogiStatusGreen = Color(0xFF15803D)
val KarmyogiStatusGreenBg = Color(0xFFE7F5EC)
val KarmyogiRustRedBg = Color(0xFFFBECE8)
val KarmyogiAmber = Color(0xFFD97706)
val KarmyogiBlue = Color(0xFF2563EB)
val KarmyogiTeal = Color(0xFF0F766E)
val KarmyogiRed = Color(0xFFDC2626)

val KARMYOGI_QUICK_PUNCH_REASONS = listOf(
    "ફિલ્ડ પેટ્રોલિંગ",
    "નાકા મુલાકાત",
    "કચેરી કામ",
    "બીટ તપાસ",
    "વન્યજીવ નિરીક્ષણ",
    "જમવાનો સમય",
    "ફરજ પૂર્ણ"
)

enum class KarmyogiCadre(val code: String, val labelGu: String, val fullLabelGu: String) {
    PERMANENT("PERMANENT", "કાયમી", "કાયમી (Regular)"),
    FIX_PAY("FIX_PAY", "ફિક્સ-પે", "ફિક્સ-પે (5 વર્ષ કરારબદ્ધ)"),
    CONTRACT("CONTRACT", "કોન્ટ્રાક્ટ બેઝ", "કોન્ટ્રાક્ટ બેઝ (Contract Based)");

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
    val fullName: String = "",
    val designation: String = "વનરક્ષક",
    val hrmsId: String = "",
    val mobileNumber: String = "",
    val division: String = "જૂનાગઢ વન વિભાગ",
    val rangeName: String = "ડુંગર દક્ષિણ રેન્જ",
    val roundName: String = "ખોડિયાર રાઉન્ડ",
    val beatName: String = "દુબડી બીટ",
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

val KARMYOGI_GCS_LEAVE_OPTIONS: List<KarmyogiLeaveOption> = listOf(
    KarmyogiLeaveOption("CL", "પરચુરણ રજા (CL)", "CL", "1 CL કપાશે • વાર્ષિક મર્યાદા મુજબ", KarmyogiLeaveCategory.DAILY, KarmyogiHeritageGold, KarmyogiBalanceBucket.CL),
    KarmyogiLeaveOption("HL", "અડધા દિવસની રજા (HL / Half Day Leave)", "HL", "0.5 દિવસ • સવારનો અથવા બપોરનો ભાગ", KarmyogiLeaveCategory.DAILY, KarmyogiAmber, KarmyogiBalanceBucket.NONE),
    KarmyogiLeaveOption("RH", "મરજિયાત રજા (RH)", "RH", "1 RH કપાશે • સરકારી યાદી મુજબ", KarmyogiLeaveCategory.DAILY, KarmyogiAmber, KarmyogiBalanceBucket.RH),
    KarmyogiLeaveOption("COMP", "વળતર રજા (Compensatory Leave)", "CO", "રજાના દિવસે કરેલી ફરજ સામે", KarmyogiLeaveCategory.DAILY, KarmyogiTeal),
    KarmyogiLeaveOption("OD", "ફરજ પર રજા (On Duty Leave)", "OD", "સત્તાવાર તાલીમ / મીટિંગ / ફરજ", KarmyogiLeaveCategory.DAILY, KarmyogiStatusGreen),
    KarmyogiLeaveOption("EL", "હક્ક રજા (EL)", "EL", "1 EL કપાશે • સંચિત ખાતામાંથી", KarmyogiLeaveCategory.LONG_ACCUMULATED, KarmyogiBlue, KarmyogiBalanceBucket.EL, permanentOnly = true),
    KarmyogiLeaveOption("HPL", "અર્ધ-પગારી રજા (HPL)", "HPL", "1 HPL કપાશે • તબીબી/અંગત કારણ", KarmyogiLeaveCategory.LONG_ACCUMULATED, KarmyogiTeal, KarmyogiBalanceBucket.HPL, permanentOnly = true),
    KarmyogiLeaveOption("CML", "રૂપાંતરિત રજા (Commuted Leave)", "CML", "આપમેળે 2× HPL કપાશે (તબીબી પ્રમાણપત્ર)", KarmyogiLeaveCategory.LONG_ACCUMULATED, KarmyogiTeal, KarmyogiBalanceBucket.HPL, deductUnits = 2, permanentOnly = true),
    KarmyogiLeaveOption("LND", "જમા ન હોય તેવી રજા (LND)", "LND", "ભવિષ્યની HPL સામે મંજૂર રજા", KarmyogiLeaveCategory.LONG_ACCUMULATED, KarmyogiBlue, permanentOnly = true),
    KarmyogiLeaveOption("LWP", "બિન-પગારી રજા (EOL / LWP)", "LWP", "અસાધારણ / પગાર વગરની રજા", KarmyogiLeaveCategory.LONG_ACCUMULATED, KarmyogiRed),
    KarmyogiLeaveOption("MAT", "પ્રસૂતિ રજા (Maternity Leave)", "MAT", "મહિલા કર્મચારી માટે (GCS 2002)", KarmyogiLeaveCategory.SPECIAL, KarmyogiHeritageGold, femaleOnly = true),
    KarmyogiLeaveOption("MISC", "ગર્ભપાત રજા (Miscarriage Leave)", "MIS", "મહિલા કર્મચારી માટે (તબીબી પ્રમાણપત્ર)", KarmyogiLeaveCategory.SPECIAL, KarmyogiAmber, femaleOnly = true),
    KarmyogiLeaveOption("PAT", "પિતૃત્વ રજા (Paternity Leave)", "PAT", "પુરુષ કર્મચારી માટે (GCS 2002)", KarmyogiLeaveCategory.SPECIAL, KarmyogiBlue, maleOnly = true),
    KarmyogiLeaveOption("CAL", "બાળ દત્તક રજા (Child Adoption)", "CAL", "નિયમ મુજબ બાળક દત્તક લેવા બદલ", KarmyogiLeaveCategory.SPECIAL, KarmyogiTeal),
    KarmyogiLeaveOption("STD", "અભ્યાસ રજા (Study Leave)", "STD", "સરકારી મંજૂરી સાથે ઉચ્ચ અભ્યાસ", KarmyogiLeaveCategory.SPECIAL, KarmyogiBlue, permanentOnly = true),
    KarmyogiLeaveOption("SDL", "ખાસ અશક્તતા રજા (Special Disability)", "SDL", "ફરજ દરમિયાન ઇજા / અશક્તતા", KarmyogiLeaveCategory.SPECIAL, KarmyogiRed),
    KarmyogiLeaveOption("SPL", "વિશેષ રજા (Special Leave)", "SPL", "સરકારી ઠરાવ મુજબ વિશેષ કિસ્સા", KarmyogiLeaveCategory.SPECIAL, KarmyogiHeritageGold),
    KarmyogiLeaveOption("FPL", "ફિક્સ-પે રજા (Fix Pay Leave)", "FPL", "ફિક્સ-પે કરાર મુજબ નિયત રજા", KarmyogiLeaveCategory.FIX_PAY, KarmyogiHeritageGold, fixPayOnly = true),
    KarmyogiLeaveOption("FPM", "ફિક્સ-પે તબીબી રજા (Fix Pay Medical)", "FPM", "તબીબી પ્રમાણપત્ર આધારિત રજા", KarmyogiLeaveCategory.FIX_PAY, KarmyogiTeal, fixPayOnly = true)
)

fun filterLeaveOptionsForProfile(profile: KarmyogiProfile): List<KarmyogiLeaveOption> =
    KARMYOGI_GCS_LEAVE_OPTIONS.filter { opt ->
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

/** Single Punch In / Punch Out movement event with dual-timestamp audit trail. */
data class KarmyogiPunchEvent(
    val id: String = UUID.randomUUID().toString(),
    val type: String, // "IN" or "OUT"
    val timestampMillis: Long = System.currentTimeMillis(),
    val timeDisplay: String = "",
    val selectedTime: String = "",
    val actualPunchTime: String = "",
    val actualPunchMillis: Long = timestampMillis,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val gpsSummary: String = "",
    val reason: String = ""
) {
    val effectiveSelectedTime: String get() = selectedTime.ifBlank { timeDisplay }
    val effectiveActualPunchTime: String get() = actualPunchTime.ifBlank { timeDisplay }
}

data class KarmyogiDayEntry(
    val dateIso: String,
    val statusCode: String, // P, A, WO, CL, RH, EL, HPL, CML, LWP, ...
    val labelGu: String,
    val timestampDisplay: String = "",
    val notes: String = "",
    val gpsSummary: String = "",
    val deductedBucket: String = "",
    val deductedAmount: Int = 0
)

/** Live Admin Tracking record synced from Firestore `karmyogi_punch_status`. */
data class KarmyogiLiveStaffRecord(
    val docId: String,
    val ownerUid: String,
    val dateIso: String,
    val displayName: String,
    val designation: String,
    val hrmsId: String,
    val mobileNumber: String,
    val division: String,
    val rangeName: String,
    val roundName: String,
    val beatName: String,
    val currentStatus: String, // "IN", "OUT", "LEAVE", "WO"
    val leaveLabel: String,
    val lastPunchTime: String,
    val lastSelectedTime: String = "",
    val lastActualPunchTime: String = "",
    val lastGpsSummary: String,
    val totalActiveMinutes: Int,
    val punches: List<KarmyogiPunchEvent>,
    val updatedAtMillis: Long
) {
    val effectiveLastSelectedTime: String
        get() = lastSelectedTime.ifBlank {
            punches.maxByOrNull { it.timestampMillis }?.effectiveSelectedTime.orEmpty().ifBlank { lastPunchTime }
        }
    val effectiveLastActualPunchTime: String
        get() = lastActualPunchTime.ifBlank {
            punches.maxByOrNull { it.timestampMillis }?.effectiveActualPunchTime.orEmpty().ifBlank { lastPunchTime }
        }
}

fun computeTotalActiveMinutes(
    events: List<KarmyogiPunchEvent>,
    nowMillis: Long = System.currentTimeMillis(),
    includeOpenSession: Boolean = true
): Int {
    if (events.isEmpty()) return 0
    val sorted = events.sortedBy { it.timestampMillis }
    var totalMillis = 0L
    var activeStart: Long? = null
    for (ev in sorted) {
        if (ev.type.equals("IN", ignoreCase = true)) {
            if (activeStart == null) activeStart = ev.timestampMillis
        } else if (ev.type.equals("OUT", ignoreCase = true)) {
            val start = activeStart
            if (start != null && ev.timestampMillis >= start) {
                totalMillis += (ev.timestampMillis - start)
            }
            activeStart = null
        }
    }
    if (includeOpenSession && activeStart != null && nowMillis >= activeStart) {
        totalMillis += (nowMillis - activeStart)
    }
    return (totalMillis / 60_000L).toInt().coerceAtLeast(0)
}

fun formatDurationGu(totalMinutes: Int): String {
    val safe = totalMinutes.coerceAtLeast(0)
    val hrs = safe / 60
    val mins = safe % 60
    return when {
        hrs == 0 -> "$mins મિનિટ"
        mins == 0 -> "$hrs કલાક"
        else -> "$hrs કલાક $mins મિનિટ"
    }
}

fun formatHourMinuteAmPm(hour24: Int, minute: Int): String {
    val amPm = if (hour24 < 12) "AM" else "PM"
    val hour12 = when (val h = hour24 % 12) {
        0 -> 12
        else -> h
    }
    return String.format(Locale.US, "%02d:%02d %s", hour12, minute.coerceIn(0, 59), amPm)
}

fun formatMillisAmPm(millis: Long): String {
    val cal = Calendar.getInstance().apply { timeInMillis = millis }
    return formatHourMinuteAmPm(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
}

fun buildTodayMillisFromHourMinute(dateIso: String, hour24: Int, minute: Int): Long {
    val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val parsed = runCatching { fmt.parse(dateIso) }.getOrNull()
    val cal = Calendar.getInstance().apply {
        if (parsed != null) time = parsed
        set(Calendar.HOUR_OF_DAY, hour24.coerceIn(0, 23))
        set(Calendar.MINUTE, minute.coerceIn(0, 59))
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    return cal.timeInMillis
}

fun punchesToJsonString(events: List<KarmyogiPunchEvent>): String {
    val arr = JSONArray()
    events.forEach { ev ->
        arr.put(JSONObject().apply {
            put("id", ev.id)
            put("type", ev.type)
            put("timestampMillis", ev.timestampMillis)
            put("timeDisplay", ev.effectiveSelectedTime)
            put("selectedTime", ev.effectiveSelectedTime)
            put("actualPunchTime", ev.effectiveActualPunchTime)
            put("actualPunchMillis", ev.actualPunchMillis)
            put("latitude", ev.latitude)
            put("longitude", ev.longitude)
            put("gpsSummary", ev.gpsSummary)
            put("reason", ev.reason)
        })
    }
    return arr.toString()
}

fun punchesFromJsonString(raw: String?): List<KarmyogiPunchEvent> {
    if (raw.isNullOrBlank()) return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        val out = mutableListOf<KarmyogiPunchEvent>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ts = o.optLong("timestampMillis", 0L)
            val fallbackTime = o.optString("timeDisplay", "")
            val selTime = o.optString("selectedTime", "").ifBlank { fallbackTime }
            val actTime = o.optString("actualPunchTime", "").ifBlank { fallbackTime }
            val actMillis = o.optLong("actualPunchMillis", ts).takeIf { it > 0L } ?: ts
            out += KarmyogiPunchEvent(
                id = o.optString("id").ifBlank { UUID.randomUUID().toString() },
                type = o.optString("type", "IN"),
                timestampMillis = ts,
                timeDisplay = selTime,
                selectedTime = selTime,
                actualPunchTime = actTime,
                actualPunchMillis = actMillis,
                latitude = o.optDouble("latitude", 0.0),
                longitude = o.optDouble("longitude", 0.0),
                gpsSummary = o.optString("gpsSummary", ""),
                reason = o.optString("reason", "")
            )
        }
        out.sortedBy { it.timestampMillis }
    }.getOrDefault(emptyList())
}

fun statusDotColor(statusCode: String): Color = when (statusCode.uppercase(Locale.ROOT)) {
    "P", "OD", "PRESENT", "IN" -> KarmyogiStatusGreen
    "CL", "MAT", "SPL", "FPL", "LEAVE" -> KarmyogiHeritageGold
    "RH", "MISC", "HL", "HD" -> KarmyogiAmber
    "EL", "LND", "PAT", "STD" -> KarmyogiBlue
    "HPL", "CML", "COMP", "CAL", "FPM" -> KarmyogiTeal
    "LWP", "EOL", "A", "SDL", "OUT" -> KarmyogiRustRed
    "WO" -> Color(0xFF94A3B8)
    else -> KarmyogiHeritageGold
}

fun statusDisplayLabelGu(statusCode: String): String = when (statusCode.uppercase(Locale.ROOT)) {
    "P", "PRESENT" -> "હાજર"
    "A" -> "ગેરહાજર"
    "WO" -> "સાપ્તાહિક રજા (WO)"
    "HD", "HL" -> "અડધા દિવસની રજા (HL)"
    "L" -> "રજા"
    else -> KARMYOGI_GCS_LEAVE_OPTIONS.firstOrNull {
        it.code.equals(statusCode, ignoreCase = true) || it.shortCode.equals(statusCode, ignoreCase = true)
    }?.titleGu ?: statusCode
}

fun isClAdjacentToElOrHpl(dateIso: String, entries: Map<String, KarmyogiDayEntry>): Boolean {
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
    return "$weekdayGu, $day ${gujaratiMonthName(cal.get(Calendar.MONTH))}, ${cal.get(Calendar.YEAR)}"
}

fun gujaratiMonthName(zeroBasedMonth: Int): String = when (zeroBasedMonth) {
    0 -> "જાન્યુઆરી"; 1 -> "ફેબ્રુઆરી"; 2 -> "માર્ચ"; 3 -> "એપ્રિલ"
    4 -> "મે"; 5 -> "જૂન"; 6 -> "જુલાઈ"; 7 -> "ઓગસ્ટ"
    8 -> "સપ્ટેમ્બર"; 9 -> "ઓક્ટોબર"; 10 -> "નવેમ્બર"; 11 -> "ડિસેમ્બર"
    else -> ""
}

/**
 * Isolated offline-first SharedPreferences store for Karmyogi HRMS profile,
 * leave balances, calendar entries, and Multi Punch In/Out daily logs.
 */
class KarmyogiHrmsStore(context: Context, userKey: String) {
    private val prefs = context.getSharedPreferences(
        "karmyogi_hrms_prefs_${userKey.ifBlank { "default" }}",
        Context.MODE_PRIVATE
    )

    fun loadProfile(defaultName: String = "", defaultBeat: String = "દુબડી બીટ"): KarmyogiProfile =
        KarmyogiProfile(
            fullName = prefs.getString("full_name", null).orEmpty().ifBlank { defaultName },
            designation = prefs.getString("designation", null).orEmpty().ifBlank { "વનરક્ષક" },
            hrmsId = prefs.getString("hrms_id", null).orEmpty(),
            mobileNumber = prefs.getString("mobile_number", null).orEmpty(),
            division = prefs.getString("division", null).orEmpty().ifBlank { "જૂનાગઢ વન વિભાગ" },
            rangeName = prefs.getString("range_name", null).orEmpty().ifBlank { "ડુંગર દક્ષિણ રેન્જ" },
            roundName = prefs.getString("round_name", null).orEmpty().ifBlank { "ખોડિયાર રાઉન્ડ" },
            beatName = prefs.getString("beat_name", null).orEmpty().ifBlank { defaultBeat.ifBlank { "દુબડી બીટ" } },
            cadre = KarmyogiCadre.fromCode(prefs.getString("cadre", null)),
            gender = KarmyogiGender.fromCode(prefs.getString("gender", null)),
            isConfigured = prefs.getBoolean("profile_configured", false)
        )

    fun saveProfile(profile: KarmyogiProfile) {
        prefs.edit()
            .putString("full_name", profile.fullName.trim())
            .putString("designation", profile.designation.trim())
            .putString("hrms_id", profile.hrmsId.trim())
            .putString("mobile_number", profile.mobileNumber.trim())
            .putString("division", profile.division.trim())
            .putString("range_name", profile.rangeName.trim())
            .putString("round_name", profile.roundName.trim())
            .putString("beat_name", profile.beatName.trim())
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
            root.put(dateIso, JSONObject().apply {
                put("statusCode", e.statusCode)
                put("labelGu", e.labelGu)
                put("timestampDisplay", e.timestampDisplay)
                put("notes", e.notes)
                put("gpsSummary", e.gpsSummary)
                put("deductedBucket", e.deductedBucket)
                put("deductedAmount", e.deductedAmount)
            })
        }
        prefs.edit().putString("day_entries_json", root.toString()).apply()
    }

    fun loadPunchesForDate(dateIso: String): List<KarmyogiPunchEvent> =
        punchesFromJsonString(prefs.getString("punches_$dateIso", null))

    fun savePunchesForDate(dateIso: String, events: List<KarmyogiPunchEvent>) {
        prefs.edit().putString("punches_$dateIso", punchesToJsonString(events)).apply()
    }
}

/**
 * Non-destructive real-time Firestore sync for `karmyogi_punch_status/{dateIso}_{ownerUid}`.
 * Never deletes or modifies any existing `khodiyarroundfieldapp` operational collections.
 */
object KarmyogiLiveSyncRepository {
    private const val COLLECTION = "karmyogi_punch_status"
    private const val TAG = "KarmyogiLiveSync"

    fun pushTodayStatus(
        context: Context,
        ownerUid: String,
        dateIso: String,
        profile: KarmyogiProfile,
        currentStatus: String,
        leaveLabel: String,
        punches: List<KarmyogiPunchEvent>
    ) {
        if (ownerUid.isBlank() || ownerUid.startsWith("local_")) return
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: return
        val authUid = FirebaseSafeAccess.authOrNull(context)?.currentUser?.uid
        if (authUid.isNullOrBlank() || authUid != ownerUid) return

        val docId = "${dateIso}_${ownerUid}".replace(Regex("[^a-zA-Z0-9_\\-\\.]"), "_")
        val lastPunch = punches.maxByOrNull { it.timestampMillis }
        val activeMinutes = computeTotalActiveMinutes(punches, includeOpenSession = (currentStatus == "IN"))

        val payload = hashMapOf(
            "ownerUid" to ownerUid,
            "dateIso" to dateIso,
            "displayName" to profile.fullName.ifBlank { "સ્ટાફ સભ્ય" }.take(160),
            "designation" to profile.designation.take(120),
            "hrmsId" to profile.hrmsId.take(80),
            "mobileNumber" to profile.mobileNumber.take(30),
            "division" to profile.division.take(120),
            "rangeName" to profile.rangeName.take(120),
            "roundName" to profile.roundName.take(120),
            "beatName" to profile.beatName.take(120),
            "currentStatus" to currentStatus,
            "leaveLabel" to leaveLabel.take(160),
            "lastPunchTime" to lastPunch?.effectiveSelectedTime.orEmpty().take(40),
            "lastSelectedTime" to lastPunch?.effectiveSelectedTime.orEmpty().take(40),
            "lastActualPunchTime" to lastPunch?.effectiveActualPunchTime.orEmpty().take(40),
            "lastGpsSummary" to lastPunch?.gpsSummary.orEmpty().take(200),
            "totalActiveMinutes" to activeMinutes,
            "punchesJson" to punchesToJsonString(punches).take(58000),
            "updatedAtMillis" to System.currentTimeMillis()
        )

        db.collection(COLLECTION).document(docId)
            .set(payload, SetOptions.merge())
            .addOnFailureListener { e ->
                Log.w(TAG, "Push live punch status failed: ${e.message}")
            }
    }

    fun listenTodayAllStaff(
        context: Context,
        dateIso: String,
        onResult: (List<KarmyogiLiveStaffRecord>) -> Unit,
        onError: (String) -> Unit
    ): ListenerRegistration? {
        val db = FirebaseSafeAccess.firestoreOrNull(context) ?: run {
            onError("ઓફલાઈન મોડ: Firebase જોડાયેલ નથી.")
            return null
        }
        return db.collection(COLLECTION)
            .whereEqualTo("dateIso", dateIso)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Live listener error: ${error.message}")
                    onError("લાઈવ ડેટા લોડ કરવામાં સમસ્યા આવી.")
                    return@addSnapshotListener
                }
                val list = snapshot?.documents?.mapNotNull { doc ->
                    runCatching {
                        KarmyogiLiveStaffRecord(
                            docId = doc.id,
                            ownerUid = doc.getString("ownerUid").orEmpty(),
                            dateIso = doc.getString("dateIso").orEmpty(),
                            displayName = doc.getString("displayName").orEmpty().ifBlank { "સ્ટાફ સભ્ય" },
                            designation = doc.getString("designation").orEmpty(),
                            hrmsId = doc.getString("hrmsId").orEmpty(),
                            mobileNumber = doc.getString("mobileNumber").orEmpty(),
                            division = doc.getString("division").orEmpty(),
                            rangeName = doc.getString("rangeName").orEmpty(),
                            roundName = doc.getString("roundName").orEmpty(),
                            beatName = doc.getString("beatName").orEmpty(),
                            currentStatus = doc.getString("currentStatus").orEmpty().ifBlank { "OUT" },
                            leaveLabel = doc.getString("leaveLabel").orEmpty(),
                            lastPunchTime = doc.getString("lastPunchTime").orEmpty(),
                            lastSelectedTime = doc.getString("lastSelectedTime").orEmpty(),
                            lastActualPunchTime = doc.getString("lastActualPunchTime").orEmpty(),
                            lastGpsSummary = doc.getString("lastGpsSummary").orEmpty(),
                            totalActiveMinutes = (doc.getLong("totalActiveMinutes") ?: 0L).toInt(),
                            punches = punchesFromJsonString(doc.getString("punchesJson")),
                            updatedAtMillis = doc.getLong("updatedAtMillis") ?: 0L
                        )
                    }.getOrNull()
                }?.sortedByDescending { it.updatedAtMillis }.orEmpty()
                onResult(list)
            }
    }
}
