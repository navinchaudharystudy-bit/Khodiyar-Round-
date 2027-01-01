package com.example.data.patrol

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * Single scheduled patrol date entry for a forest round.
 */
data class PatrolScheduleEntry(
    val id: String = UUID.randomUUID().toString(),
    val dateIso: String, // YYYY-MM-DD
    val displayDateGu: String, // e.g., "05 જાન્યુઆરી, 2027"
    val dayOfWeekGu: String, // e.g., "મંગળવાર"
    val patrolTypeLabel: String, // e.g., "પગપાળા બીટ પેટ્રોલિંગ (Day)"
    val isNight: Boolean = false,
    val roundName: String = DEFAULT_PATROL_ROUND,
    val source: String = "MANUAL" // "PDF", "EXCEL", "MANUAL", "DEFAULT"
)

/**
 * Ringing alarm settings for morning (09:00 AM) and evening/night (08:00 PM) reminders.
 */
data class PatrolAlarmSettings(
    val morningEnabled: Boolean = true,
    val morningHour: Int = 9,
    val morningMinute: Int = 0,
    val eveningEnabled: Boolean = true,
    val eveningHour: Int = 20,
    val eveningMinute: Int = 0,
    val ringtoneLabel: String = "વન રક્ષક એલાર્મ રિંગ",
    val volumePercent: Int = 100,
    val ringOnPatrolDays: Boolean = true,
    val alarmsActive: Boolean = false
)

/**
 * Full offline persisted state for the Monthly Patrol Schedule & Alarm Reminder module.
 */
data class PatrolScheduleState(
    val monthLabel: String = "જાન્યુઆરી ૨૦૨૭",
    val uploadedFileName: String = "",
    val uploadedFileSizeLabel: String = "",
    val uploadSuccess: Boolean = false,
    val selectedRound: String = DEFAULT_PATROL_ROUND,
    val entries: List<PatrolScheduleEntry> = emptyList(),
    val settings: PatrolAlarmSettings = PatrolAlarmSettings()
)

const val DEFAULT_PATROL_ROUND = "ખોડિયાર રાઉન્ડ"

val RANGE_PATROL_ROUNDS = listOf(
    "ખોડિયાર રાઉન્ડ",
    "ડુંગર દક્ષિણ રાઉન્ડ",
    "સાસણ રાઉન્ડ",
    "કાનાલુસ રાઉન્ડ",
    "જૂનાગઢ પશ્ચિમ રાઉન્ડ",
    "ગિરનાર રાઉન્ડ"
)

val PATROL_TYPE_OPTIONS = listOf(
    "પગપાળા બીટ પેટ્રોલિંગ (Day)" to false,
    "વાહન પેટ્રોલિંગ (Day)" to false,
    "નાઈટ ગશ્ત (Night)" to true,
    "સંયુક્ત હદ પેટ્રોલિંગ" to false
)

object PatrolDateFormatterGu {
    private val monthNamesGu = arrayOf(
        "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
        "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
    )

    private val dayNamesGu = arrayOf(
        "રવિવાર", "સોમવાર", "મંગળવાર", "બુધવાર", "ગુરુવાર", "શુક્રવાર", "શનિવાર"
    )

    private val gujaratiDigits = charArrayOf('૦', '૧', '૨', '૩', '૪', '૫', '૬', '૭', '૮', '૯')

    fun toGujaratiDigits(number: Int): String = number.toString().map { ch ->
        if (ch in '0'..'9') gujaratiDigits[ch - '0'] else ch
    }.joinToString("")

    fun formatDateParts(dateIso: String): Pair<String, String> {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(dateIso) ?: return@runCatching dateIso to ""
            val cal = Calendar.getInstance().apply { time = date }
            val day = String.format(Locale.US, "%02d", cal.get(Calendar.DAY_OF_MONTH))
            val month = monthNamesGu.getOrElse(cal.get(Calendar.MONTH)) { "" }
            val year = cal.get(Calendar.YEAR)
            val dow = dayNamesGu.getOrElse(cal.get(Calendar.DAY_OF_WEEK) - 1) { "" }
            "$day $month, $year" to dow
        }.getOrDefault(dateIso to "")
    }

    fun formatMonthLabel(dateIso: String): String {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(dateIso) ?: return@runCatching "જાન્યુઆરી ૨૦૨૭"
            val cal = Calendar.getInstance().apply { time = date }
            val month = monthNamesGu.getOrElse(cal.get(Calendar.MONTH)) { "" }
            val year = toGujaratiDigits(cal.get(Calendar.YEAR))
            "$month $year"
        }.getOrDefault("જાન્યુઆરી ૨૦૨૭")
    }

    fun buildDefaultEntriesForRound(roundName: String): List<PatrolScheduleEntry> {
        val raw = listOf(
            Triple("2027-01-05", "પગપાળા બીટ પેટ્રોલિંગ (Day)", false),
            Triple("2027-01-11", "વાહન પેટ્રોલિંગ (Day)", false),
            Triple("2027-01-18", "નાઈટ ગશ્ત (Night)", true),
            Triple("2027-01-24", "સંયુક્ત હદ પેટ્રોલિંગ", false)
        )
        return raw.mapIndexed { idx, (iso, type, isNight) ->
            val (display, dow) = formatDateParts(iso)
            PatrolScheduleEntry(
                id = "default_${roundName.hashCode()}_$idx",
                dateIso = iso,
                displayDateGu = display,
                dayOfWeekGu = dow,
                patrolTypeLabel = type,
                isNight = isNight,
                roundName = roundName,
                source = "DEFAULT"
            )
        }
    }

    fun formatAlarmTimeSummary(settings: PatrolAlarmSettings): String {
        val parts = mutableListOf<String>()
        if (settings.morningEnabled) {
            parts.add(formatHourMin12(settings.morningHour, settings.morningMinute))
        }
        if (settings.eveningEnabled) {
            parts.add(formatHourMin12(settings.eveningHour, settings.eveningMinute))
        }
        return if (parts.isEmpty()) "એલાર્મ બંધ" else "${parts.joinToString(" & ")} એલાર્મ સેટ"
    }

    private fun formatHourMin12(hour24: Int, minute: Int): String {
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", hour12, minute, amPm)
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes <= 0L -> "—"
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }
}
