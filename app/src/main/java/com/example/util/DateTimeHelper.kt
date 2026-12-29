package com.example.util

import com.example.data.local.AttendanceEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class MonthlyAttendanceStats(
    val presentDays: Int,
    val halfDays: Int,
    val absentDays: Int,
    val leaveDays: Int,
    val odDays: Int,
    val woDays: Int,
    val totalMarked: Int,
    val attendancePercentage: Double,
    val clDays: Int = 0,
    val elDays: Int = 0,
    val mlDays: Int = 0
) {
    val effectiveMusterDays: Double
        get() = presentDays + odDays + (halfDays * 0.5)

    fun estimatedWage(dailyWageRate: Double): Double =
        if (dailyWageRate > 0.0) effectiveMusterDays * dailyWageRate else 0.0
}

data class YearlyLeaveBalance(
    val clDays: Int,
    val elDays: Int,
    val mlDays: Int,
    val legacyLDays: Int,
    val totalLeaves: Int
)

object DateTimeHelper {
    private val isoDateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    private val yearMonthFmt = SimpleDateFormat("yyyy-MM", Locale.US)
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.US)
    private val dateTimeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    private val gujaratiDateFmt = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }

    fun todayIso(): String = isoDateFmt.format(Date())
    fun currentYearMonth(): String = yearMonthFmt.format(Date())
    fun currentYear(): String = todayIso().take(4)
    fun currentTime(): String = timeFmt.format(Date())
    fun nowDateTime(): String = dateTimeFmt.format(Date())

    fun formatDisplayDate(iso: String): String {
        val trimmed = iso.trim()
        if (trimmed.isBlank()) return ""
        return try {
            val normalized = parseFlexibleDateToIso(trimmed)
            val parsed = if (normalized.isNotBlank()) isoDateFmt.parse(normalized) else null
            if (parsed != null) gujaratiDateFmt.format(parsed) else trimmed
        } catch (_: Exception) {
            trimmed
        }
    }

    fun displayDateOrDash(raw: String): String = formatDisplayDate(raw).ifBlank { "-" }

    fun parseFlexibleDateToIso(input: String): String {
        val trimmed = input.trim()
        if (trimmed.isBlank()) return ""
        return try {
            when {
                Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed) -> {
                    val d = isoDateFmt.parse(trimmed) ?: return ""
                    isoDateFmt.format(d)
                }
                Regex("^\\d{1,2}/\\d{1,2}/\\d{4}$").matches(trimmed) -> {
                    val parts = trimmed.split("/")
                    val normalized = String.format(
                        Locale.US,
                        "%02d/%02d/%04d",
                        parts[0].toInt(),
                        parts[1].toInt(),
                        parts[2].toInt()
                    )
                    val d = gujaratiDateFmt.parse(normalized) ?: return ""
                    isoDateFmt.format(d)
                }
                Regex("^\\d{1,2}-\\d{1,2}-\\d{4}$").matches(trimmed) -> {
                    val parts = trimmed.split("-")
                    val normalized = String.format(
                        Locale.US,
                        "%02d/%02d/%04d",
                        parts[0].toInt(),
                        parts[1].toInt(),
                        parts[2].toInt()
                    )
                    val d = gujaratiDateFmt.parse(normalized) ?: return ""
                    isoDateFmt.format(d)
                }
                else -> ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    fun formatMillisToIso(millis: Long): String = isoDateFmt.format(Date(millis))

    fun formatMillisToDisplayDate(millis: Long): String = gujaratiDateFmt.format(Date(millis))

    private fun calendarDiffYmd(startIso: String, endIso: String): Triple<Int, Int, Int>? {
        val sIso = parseFlexibleDateToIso(startIso)
        val eIso = parseFlexibleDateToIso(endIso)
        if (sIso.isBlank() || eIso.isBlank()) return null
        val startDate = isoDateFmt.parse(sIso) ?: return null
        val endDate = isoDateFmt.parse(eIso) ?: return null
        if (endDate.before(startDate)) return null

        val startCal = Calendar.getInstance().apply { time = startDate }
        val endCal = Calendar.getInstance().apply { time = endDate }

        var years = endCal.get(Calendar.YEAR) - startCal.get(Calendar.YEAR)
        var months = endCal.get(Calendar.MONTH) - startCal.get(Calendar.MONTH)
        var days = endCal.get(Calendar.DAY_OF_MONTH) - startCal.get(Calendar.DAY_OF_MONTH)

        if (days < 0) {
            months -= 1
            val prevMonthCal = (endCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
            days += prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        }
        if (months < 0) {
            years -= 1
            months += 12
        }
        return Triple(years.coerceAtLeast(0), months.coerceAtLeast(0), days.coerceAtLeast(0))
    }

    private fun formatYmdGujarati(years: Int, months: Int, days: Int): String =
        "$years વર્ષ, $months મહિના, $days દિવસ"

    fun calculateServiceDurationGujarati(joinIso: String, refIso: String = todayIso()): String {
        val sIso = parseFlexibleDateToIso(joinIso)
        if (sIso.isBlank()) return "નોંધાયેલ નથી"
        val diff = calendarDiffYmd(sIso, refIso) ?: return "ભવિષ્યની તારીખ"
        return formatYmdGujarati(diff.first, diff.second, diff.third)
    }

    fun calculateRetirementRemainingGujarati(retirementIso: String, refIso: String = todayIso()): String {
        val rIso = parseFlexibleDateToIso(retirementIso)
        if (rIso.isBlank()) return "નોંધાયેલ નથી"
        val diff = calendarDiffYmd(refIso, rIso) ?: return "નિવૃત્ત"
        return if (diff.first == 0 && diff.second == 0 && diff.third == 0) {
            "આજે નિવૃત્તિ"
        } else {
            "${formatYmdGujarati(diff.first, diff.second, diff.third)} બાકી"
        }
    }

    fun calculateDaysBetweenLabel(fromRaw: String, toRaw: String): String {
        val diff = calendarDiffYmd(fromRaw, toRaw) ?: return "-"
        val (y, m, d) = diff
        return when {
            y > 0 && m > 0 -> "$y વર્ષ, $m મહિના"
            y > 0 -> "$y વર્ષ"
            m > 0 && d > 0 -> "$m મહિના, $d દિવસ"
            m > 0 -> "$m મહિના"
            else -> "$d દિવસ"
        }
    }

    fun formatTimestamp(millis: Long): String {
        if (millis <= 0L) return "ક્યારેય નહીં"
        return dateTimeFmt.format(Date(millis))
    }

    fun daysInMonth(yearMonth: String): List<String> {
        return try {
            val parts = yearMonth.split("-")
            val year = parts[0].toInt()
            val month = parts[1].toInt() - 1
            val cal = Calendar.getInstance()
            cal.set(year, month, 1)
            val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            (1..maxDay).map { day ->
                String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun shiftMonth(yearMonth: String, deltaMonths: Int): String {
        return try {
            val parts = yearMonth.split("-")
            val cal = Calendar.getInstance()
            cal.set(parts[0].toInt(), parts[1].toInt() - 1, 1)
            cal.add(Calendar.MONTH, deltaMonths)
            yearMonthFmt.format(cal.time)
        } catch (_: Exception) {
            currentYearMonth()
        }
    }

    fun gujaratiMonthLabel(yearMonth: String): String {
        val months = listOf(
            "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
            "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
        )
        return try {
            val parts = yearMonth.split("-")
            val mIdx = (parts[1].toInt() - 1).coerceIn(0, 11)
            "${months[mIdx]} ${parts[0]}"
        } catch (_: Exception) {
            yearMonth
        }
    }

    fun calculateMonthlyAttendance(
        records: List<AttendanceEntity>,
        employeeId: String,
        yearMonth: String
    ): MonthlyAttendanceStats {
        val monthRecords = records.filter { it.employeeId == employeeId && it.date.startsWith(yearMonth) }
        val p = monthRecords.count { it.status == "P" }
        val hd = monthRecords.count { it.status == "HD" }
        val a = monthRecords.count { it.status == "A" }
        val cl = monthRecords.count { it.status == "CL" }
        val el = monthRecords.count { it.status == "EL" }
        val ml = monthRecords.count { it.status == "ML" }
        val legacyL = monthRecords.count { it.status == "L" }
        val l = cl + el + ml + legacyL
        val od = monthRecords.count { it.status == "OD" }
        val wo = monthRecords.count { it.status == "WO" }
        val workingDays = p + hd + a + l + od
        val effectivePresent = p + od + (hd * 0.5)
        val pct = if (workingDays > 0) (effectivePresent / workingDays) * 100.0 else 0.0
        return MonthlyAttendanceStats(
            presentDays = p,
            halfDays = hd,
            absentDays = a,
            leaveDays = l,
            odDays = od,
            woDays = wo,
            totalMarked = monthRecords.size,
            attendancePercentage = pct,
            clDays = cl,
            elDays = el,
            mlDays = ml
        )
    }

    fun calculateYearlyLeaveBalance(
        records: List<AttendanceEntity>,
        employeeId: String,
        year: String = currentYear()
    ): YearlyLeaveBalance {
        val yearRecords = records.filter { it.employeeId == employeeId && it.date.startsWith("$year-") }
        val cl = yearRecords.count { it.status == "CL" }
        val el = yearRecords.count { it.status == "EL" }
        val ml = yearRecords.count { it.status == "ML" }
        val legacyL = yearRecords.count { it.status == "L" }
        return YearlyLeaveBalance(
            clDays = cl,
            elDays = el,
            mlDays = ml,
            legacyLDays = legacyL,
            totalLeaves = cl + el + ml + legacyL
        )
    }
}
