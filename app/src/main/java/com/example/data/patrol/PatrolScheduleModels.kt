package com.example.data.patrol

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

/**
 * Single scheduled patrol date entry for a forest round.
 * Supports rich metadata extracted from single or multiple Range Patrol PDFs
 * (Detailed Order PDF + Summary/Tariz PDF) and manual user edits.
 */
data class PatrolScheduleEntry(
    val id: String = UUID.randomUUID().toString(),
    val dateIso: String, // YYYY-MM-DD
    val displayDateGu: String, // e.g., "05 જાન્યુઆરી, 2027"
    val dayOfWeekGu: String, // e.g., "મંગળવાર"
    val patrolTypeLabel: String, // e.g., "પગપાળા બીટ પેટ્રોલિંગ (Day)"
    val isNight: Boolean = false,
    val roundName: String = DEFAULT_PATROL_ROUND,
    val source: String = "MANUAL", // "GEMINI_PDF", "PDF", "EXCEL", "MANUAL", "DEFAULT"
    val teamCode: String = "", // e.g., "S-2"
    val beats: List<String> = emptyList(), // e.g., ["દુબડી", "સામુદ્રી", "વિછુડા"]
    val staffNames: List<String> = emptyList(), // Actual staff printed in PDF
    val timeWindow: String = "", // e.g., "રાત્રે 11:00 થી 04:00"
    val startEndLocation: String = "", // e.g., "પ્લાસવા ડેપો"
    val specialNotes: String = "",
    val manuallyEdited: Boolean = false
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
    val monthYear: String = "", // Dynamic YYYY-MM (e.g. "2027-01")
    val monthLabel: String = "જાન્યુઆરી ૨૦૨૭",
    val uploadedFileName: String = "",
    val uploadedFileSizeLabel: String = "",
    val uploadedFiles: List<String> = emptyList(),
    val uploadSuccess: Boolean = false,
    val selectedRound: String = DEFAULT_PATROL_ROUND,
    val entries: List<PatrolScheduleEntry> = emptyList(),
    val settings: PatrolAlarmSettings = PatrolAlarmSettings(),
    val hasSkippedManualEdits: Boolean = false
)

data class PatrolMergeResult(
    val mergedEntries: List<PatrolScheduleEntry>,
    val addedCount: Int,
    val mergedCount: Int,
    val skippedManualCount: Int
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

/**
 * Smart Deduplication & Merge Engine keyed by `dateIso` + normalized `roundName`.
 * - Preserves non-empty fields across multiple PDFs (e.g., Tariz summary + Detailed order).
 * - Protects entries with `manuallyEdited = true` unless `forceOverwriteManual = true`.
 */
object PatrolScheduleMergeEngine {

    fun uniqueKey(entry: PatrolScheduleEntry): String =
        "${entry.dateIso.trim()}|${normalizeRoundKey(entry.roundName)}"

    fun normalizeRoundKey(roundName: String): String {
        val clean = roundName.trim().lowercase(Locale.ROOT)
            .replace("ખોડીયાર", "ખોડિયાર")
            .replace("રાઉન્ડ", "")
            .replace("round", "")
            .trim()
        return clean.ifBlank { "ખોડિયાર" }
    }

    fun mergeEntries(
        existing: List<PatrolScheduleEntry>,
        incoming: List<PatrolScheduleEntry>,
        forceOverwriteManual: Boolean = false
    ): PatrolMergeResult {
        val map = LinkedHashMap<String, PatrolScheduleEntry>()
        existing.forEach { entry ->
            map[uniqueKey(entry)] = entry
        }

        var added = 0
        var merged = 0
        var skippedManual = 0

        incoming.forEach { inc ->
            if (inc.dateIso.isBlank()) return@forEach
            val key = uniqueKey(inc)
            val prev = map[key]
            if (prev == null) {
                map[key] = inc
                added++
            } else if (prev.manuallyEdited && !forceOverwriteManual) {
                // Respect user edits until user explicitly taps Re-sync.
                skippedManual++
            } else {
                map[key] = smartMerge(prev, inc, resetManualFlag = forceOverwriteManual)
                merged++
            }
        }

        return PatrolMergeResult(
            mergedEntries = map.values.sortedBy { it.dateIso },
            addedCount = added,
            mergedCount = merged,
            skippedManualCount = skippedManual
        )
    }

    private fun smartMerge(
        prev: PatrolScheduleEntry,
        inc: PatrolScheduleEntry,
        resetManualFlag: Boolean
    ): PatrolScheduleEntry {
        val mergedBeats = mergeDistinctStrings(prev.beats, inc.beats)
        val mergedStaff = if (resetManualFlag && inc.staffNames.isNotEmpty()) {
            inc.staffNames.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        } else {
            mergeDistinctStrings(prev.staffNames, inc.staffNames)
        }
        val mergedType = when {
            inc.patrolTypeLabel.isNotBlank() &&
                (prev.patrolTypeLabel.isBlank() || prev.source == "DEFAULT" || resetManualFlag ||
                    (prev.patrolTypeLabel == "પગપાળા બીટ પેટ્રોલિંગ (Day)" && inc.isNight)) -> inc.patrolTypeLabel
            else -> prev.patrolTypeLabel
        }
        val mergedSource = when {
            inc.source == "GEMINI_PDF" -> "GEMINI_PDF"
            prev.source == "GEMINI_PDF" -> "GEMINI_PDF"
            inc.source.isNotBlank() && prev.source == "DEFAULT" -> inc.source
            else -> prev.source.ifBlank { inc.source }
        }
        val mergedNotes = combineNotes(prev.specialNotes, inc.specialNotes, preferIncoming = resetManualFlag)

        return prev.copy(
            displayDateGu = inc.displayDateGu.ifBlank { prev.displayDateGu },
            dayOfWeekGu = inc.dayOfWeekGu.ifBlank { prev.dayOfWeekGu },
            patrolTypeLabel = mergedType,
            isNight = prev.isNight || inc.isNight || mergedType.contains("Night", ignoreCase = true) ||
                mergedType.contains("નાઈટ") || mergedType.contains("રાત્રિ"),
            roundName = prev.roundName.ifBlank { inc.roundName },
            source = mergedSource,
            teamCode = if (resetManualFlag) inc.teamCode.ifBlank { prev.teamCode } else prev.teamCode.ifBlank { inc.teamCode },
            beats = mergedBeats,
            staffNames = mergedStaff,
            timeWindow = if (resetManualFlag) inc.timeWindow.ifBlank { prev.timeWindow } else prev.timeWindow.ifBlank { inc.timeWindow },
            startEndLocation = if (resetManualFlag) inc.startEndLocation.ifBlank { prev.startEndLocation } else prev.startEndLocation.ifBlank { inc.startEndLocation },
            specialNotes = mergedNotes,
            manuallyEdited = if (resetManualFlag) false else prev.manuallyEdited
        )
    }

    private fun mergeDistinctStrings(first: List<String>, second: List<String>): List<String> {
        val seen = LinkedHashSet<String>()
        val result = mutableListOf<String>()
        (first + second).forEach { raw ->
            val trimmed = raw.trim()
            if (trimmed.isNotBlank()) {
                val key = trimmed.lowercase(Locale.ROOT)
                if (seen.add(key)) {
                    result.add(trimmed)
                }
            }
        }
        return result
    }

    private fun combineNotes(existing: String, incoming: String, preferIncoming: Boolean): String {
        val a = existing.trim()
        val b = incoming.trim()
        return when {
            a.isBlank() -> b
            b.isBlank() -> a
            preferIncoming -> b
            a.equals(b, ignoreCase = true) || a.contains(b, ignoreCase = true) -> a
            b.contains(a, ignoreCase = true) -> b
            else -> "$a • $b"
        }
    }

    fun firestoreDocId(entry: PatrolScheduleEntry): String {
        val safeRound = when {
            normalizeRoundKey(entry.roundName).contains("ખોડિયાર") ||
                normalizeRoundKey(entry.roundName).contains("khodiyar") -> "khodiyar_round"
            else -> entry.roundName.trim().lowercase(Locale.US)
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .ifBlank { "round_${entry.roundName.hashCode().and(0x7FFFFFFF)}" }
        }
        return "${entry.dateIso.trim()}_$safeRound"
    }
}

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

    fun monthYearFromIso(dateIso: String): String {
        val trimmed = dateIso.trim()
        return if (trimmed.length >= 7 && trimmed[4] == '-') trimmed.substring(0, 7) else ""
    }

    fun currentMonthYear(): String {
        val cal = Calendar.getInstance()
        return String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun formatMonthLabelFromMonthYear(monthYear: String): String {
        val parts = monthYear.trim().split("-")
        if (parts.size < 2) return formatMonthLabel("$monthYear-01")
        val year = parts[0].toIntOrNull() ?: return "જાન્યુઆરી ૨૦૨૭"
        val monthIdx = (parts[1].toIntOrNull() ?: return "જાન્યુઆરી ૨૦૨૭") - 1
        val monthName = monthNamesGu.getOrElse(monthIdx) { return "જાન્યુઆરી ૨૦૨૭" }
        return "$monthName ${toGujaratiDigits(year)}"
    }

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
        val my = monthYearFromIso(dateIso)
        if (my.isNotBlank()) return formatMonthLabelFromMonthYear(my)
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(dateIso) ?: return@runCatching formatMonthLabelFromMonthYear(currentMonthYear())
            val cal = Calendar.getInstance().apply { time = date }
            val month = monthNamesGu.getOrElse(cal.get(Calendar.MONTH)) { "" }
            val year = toGujaratiDigits(cal.get(Calendar.YEAR))
            "$month $year"
        }.getOrDefault(formatMonthLabelFromMonthYear(currentMonthYear()))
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
