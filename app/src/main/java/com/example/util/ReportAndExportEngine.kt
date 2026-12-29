package com.example.util

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.*
import com.example.data.model.AttendanceStatus
import com.example.data.model.BiodiversityCatalogs
import com.example.data.model.BiodiversityCategory
import com.example.data.model.ForestCatalogs
import com.example.data.model.StaffType
import com.example.data.model.WaterLevel
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object ReportAndExportEngine {

    fun formatDistanceKm(km: Double): String {
        if (km <= 0.0) return "0.0"
        val rounded1 = String.format(Locale.US, "%.1f", km)
        val rounded2 = String.format(Locale.US, "%.2f", km)
        return if (rounded2.endsWith("0")) rounded1 else rounded2
    }

    fun formatDiaryTimeRange(startTime: String, endTime: String, fallbackDutyTime: String = ""): String {
        val s = startTime.trim()
        val e = endTime.trim()
        return when {
            s.isNotBlank() && e.isNotBlank() -> "$s થી $e"
            s.isNotBlank() -> s
            e.isNotBlank() -> e
            else -> fallbackDutyTime.trim()
        }
    }

    fun stripMarkdownFormatting(text: String): String {
        if (text.isEmpty()) return text
        // Preserve URLs untouched while stripping raw *, **, ~ markdown tokens
        val urlRegex = Regex("https?://\\S+")
        val urls = mutableListOf<String>()
        val protected = urlRegex.replace(text) { match ->
            val token = "@@URL_${urls.size}@@"
            urls.add(match.value)
            token
        }
        var cleaned = protected
            .replace("**", "")
            .replace("*", "")
            .replace("~", "")
            // Remove underscore markdown wrappers (e.g., _text_) without breaking normal words/ids
            .replace(Regex("(?<=\\s|^)_([^_\\n]+)_(?=\\s|$|[.,:;!?])"), "$1")
        urls.forEachIndexed { idx, url ->
            cleaned = cleaned.replace("@@URL_${idx}@@", url)
        }
        return cleaned
    }

    fun cleanOfficialRoleAndBeat(roleLabel: String, beatLabel: String): String {
        val cleanRole = roleLabel
            .substringBefore(" (")
            .trim()
            .ifBlank { "વનપાલ" }
        val cleanBeat = beatLabel
            .substringBefore(" (")
            .trim()
        return if (cleanBeat.isNotBlank() && !cleanRole.contains(cleanBeat, ignoreCase = true)) {
            "$cleanRole • $cleanBeat"
        } else {
            cleanRole
        }
    }

    fun generateOfficialGujaratiReport(
        date: String,
        officerName: String,
        roleLabel: String,
        diaries: List<DailyDiaryEntity>,
        attendance: List<AttendanceEntity>,
        wildlife: List<WildlifeSightingEntity>,
        waterPoints: List<WaterPointEntity>,
        nakaRecords: List<NakaRecordEntity>,
        sosAlerts: List<SosAlertEntity>,
        beatLabel: String = ""
    ): String {
        val legalDoc = LegalReportFormatter.buildDailyFieldReport(
            date = date,
            officerName = officerName,
            roleLabel = roleLabel,
            diaries = diaries,
            attendance = attendance,
            wildlife = wildlife,
            waterPoints = waterPoints,
            nakaRecords = nakaRecords,
            sosAlerts = sosAlerts,
            beatLabel = beatLabel
        )
        return stripMarkdownFormatting(LegalReportFormatter.format(legalDoc))
    }

    fun generateSingleDiaryWhatsAppMessage(diary: DailyDiaryEntity): String {
        val timeRange = formatDiaryTimeRange(diary.patrolStartTime, diary.patrolEndTime, diary.dutyTime)
        val status = com.example.data.model.DiaryWorkflowStatus.safeValueOf(diary.workflowStatus)
        return stripMarkdownFormatting(
            buildString {
                appendLine("🇮🇳 ગુજરાત વન વિભાગ — દૈનિક ફિલ્ડ ડાયરી")
                appendLine("🌿 ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય, જુનાગઢ")
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                appendLine("📅 તારીખ: ${DateTimeHelper.formatDisplayDate(diary.date)}")
                appendLine("👮 કર્મચારી: ${diary.employeeName} (${diary.post.substringBefore(" (")})")
                if (timeRange.isNotBlank()) appendLine("🕒 સમય: $timeRange")
                if (diary.patrolRoute.isNotBlank()) appendLine("🥾 રૂટ: ${diary.patrolRoute}")
                appendLine("📏 અંતર: ${formatDistanceKm(diary.patrolDistanceKm)} km")
                if (diary.dayWork.isNotBlank()) appendLine("📝 કામગીરી: ${diary.dayWork}")
                if (diary.wildlifeObservation.isNotBlank()) appendLine("🦁 વન્યજીવ: ${diary.wildlifeObservation}")
                if (diary.waterPointStatus.isNotBlank()) appendLine("💧 પાણી કુંડ: ${diary.waterPointStatus}")
                if (diary.fireLineWork.isNotBlank()) appendLine("🔥 ફાયર લાઇન: ${diary.fireLineWork}")
                if (diary.otherNotes.isNotBlank()) appendLine("📌 અન્ય નોંધ: ${diary.otherNotes}")
                appendLine("📋 સ્થિતિ: ${status.gujaratiLabel}")
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                append("પ્રતિ: માન. વનપાલશ્રી, ખોડિયાર રાઉન્ડ.")
            }
        )
    }

    fun generateSosGujaratiMessage(
        category: String,
        staffName: String,
        roleLabel: String,
        dateTime: String,
        lat: Double,
        lng: Double,
        notes: String
    ): String = stripMarkdownFormatting(
        buildString {
            appendLine("🚨 SOS ઇમરજન્સી એલર્ટ - ખોડિયાર રાઉન્ડ 🚨")
            appendLine("ગુજરાત વન વિભાગ | ગિરનાર અભયારણ્ય, જુનાગઢ")
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            appendLine("🔴 ઇમરજન્સી પ્રકાર: $category")
            appendLine("🕒 તારીખ અને સમય: $dateTime")
            appendLine("👮 રિપોર્ટ કરનાર: $staffName (${roleLabel.substringBefore(" (")})")
            if (lat != 0.0 || lng != 0.0) {
                val coords = String.format(Locale.US, "%.6f, %.6f", lat, lng)
                appendLine("📍 GPS લોકેશન: $coords")
                appendLine("🗺️ નકશો: https://maps.google.com/?q=$lat,$lng")
            } else {
                appendLine("📍 GPS લોકેશન: ઉપલબ્ધ નથી")
            }
            if (notes.isNotBlank()) {
                appendLine("📝 વિગત: $notes")
            }
            appendLine("━━━━━━━━━━━━━━━━━━━━")
            append("તાત્કાલિક સહાય અને માર્ગદર્શન માટે વિનંતી.")
        }
    )

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, stripMarkdownFormatting(text)))
    }

    fun openWhatsAppShare(context: Context, message: String) {
        val cleanMessage = stripMarkdownFormatting(message)
        val whatsAppIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            `package` = "com.whatsapp"
            putExtra(Intent.EXTRA_TEXT, cleanMessage)
        }
        try {
            context.startActivity(whatsAppIntent)
        } catch (_: Exception) {
            val fallback = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, cleanMessage)
            }
            context.startActivity(Intent.createChooser(fallback, "રિપોર્ટ શેર કરો"))
        }
    }

    fun openWhatsAppChat(context: Context, phoneNumber: String, message: String = "") {
        val digits = phoneNumber.filter { it.isDigit() }
        if (digits.isBlank()) return
        val waNumber = when {
            digits.length == 10 -> "91$digits"
            digits.startsWith("0") && digits.length == 11 -> "91${digits.drop(1)}"
            else -> digits
        }
        val encoded = if (message.isNotBlank()) "?text=${Uri.encode(message)}" else ""
        val uri = Uri.parse("https://wa.me/$waNumber$encoded")
        val waIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            `package` = "com.whatsapp"
        }
        try {
            context.startActivity(waIntent)
        } catch (_: Exception) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            }
        }
    }

    fun generateDailyAttendanceWhatsAppReport(
        date: String,
        officerName: String,
        employees: List<EmployeeEntity>,
        attendance: List<AttendanceEntity>
    ): String {
        val activeStaff = employees.filter { it.status == "ACTIVE" }
        val todayMap = attendance.filter { it.date == date }.associateBy { it.employeeId }
        val presentList = activeStaff.filter { AttendanceStatus.isPresentCode(todayMap[it.id]?.status) }
        val absentList = activeStaff.filter { todayMap[it.id]?.status == "A" }
        val leaveList = activeStaff.filter { AttendanceStatus.isLeaveCode(todayMap[it.id]?.status) }
        val woList = activeStaff.filter { todayMap[it.id]?.status == "WO" }
        val pendingList = activeStaff.filter { todayMap[it.id] == null }

        val displayDate = DateTimeHelper.formatDisplayDate(date)
        val groupedByBeat = activeStaff.groupBy {
            it.effectiveBeat().substringBefore(" (").ifBlank { "અન્ય બીટ" }
        }

        return stripMarkdownFormatting(
            buildString {
                appendLine("🇮🇳 ગુજરાત વન વિભાગ")
                appendLine("🌿 ખોડિયાર રાઉન્ડ - દૈનિક હાજરી રિપોર્ટ ($displayDate)")
                appendLine("જુનાગઢ વિભાગ • ડુંગર દક્ષિણ રેન્જ, ગિરનાર અભયારણ્ય")
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                appendLine("👮 રિપોર્ટ મોકલનાર: ${officerName.ifBlank { "વનપાલશ્રી" }}")
                appendLine("👥 કુલ સ્ટાફ: ${activeStaff.size} | હાજર: ${presentList.size} | ગેરહાજર: ${absentList.size} | રજા: ${leaveList.size} | WO: ${woList.size}")
                if (pendingList.isNotEmpty()) {
                    appendLine("⏳ હાજરી બાકી: ${pendingList.size}")
                }
                appendLine("━━━━━━━━━━━━━━━━━━━━")

                groupedByBeat.entries.forEach { (beatName, staffInBeat) ->
                    appendLine()
                    appendLine("📍 $beatName (${staffInBeat.size}):")
                    staffInBeat.forEachIndexed { idx, emp ->
                        val rec = todayMap[emp.id]
                        val code = rec?.status.orEmpty()
                        val statusEmoji = when {
                            AttendanceStatus.isPresentCode(code) -> "✅"
                            code == "A" -> "🔴"
                            AttendanceStatus.isLeaveCode(code) -> "🟡"
                            code == "WO" -> "⚪"
                            else -> "⏳"
                        }
                        val statusLabel = AttendanceStatus.displayHistoryLabel(code)
                        val post = emp.effectiveDesignation().substringBefore(" (")
                        val duty = ForestCatalogs.parseDuties(rec?.dutyAllocation?.ifBlank { emp.assignedDuty }.orEmpty())
                            .joinToString(", ")
                        append("${idx + 1}. $statusEmoji ${emp.name} ($post) — $statusLabel")
                        if (duty.isNotBlank() && AttendanceStatus.isPresentCode(code)) {
                            append("\n    📌 $duty")
                        }
                        appendLine()
                    }
                }
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                append("પ્રતિ: માન. વનપાલશ્રી, ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય.")
            }
        )
    }

    fun buildMonthlyMusterRollTable(
        employees: List<EmployeeEntity>,
        attendance: List<AttendanceEntity>,
        yearMonth: String
    ): Pair<List<String>, List<List<String>>> {
        val monthDays = DateTimeHelper.daysInMonth(yearMonth)
        val maxDay = monthDays.size
        val dayHeaders = (1..31).map { it.toString() }
        val headers = listOf("ક્રમ", "ID/બકલ", "કર્મચારી નામ", "પોસ્ટ / હોદ્દો", "બીટ", "કેટેગરી") +
            dayHeaders +
            listOf("P", "A", "CL", "EL", "ML", "WO", "કુલ હાજર", "અંદાજિત બિલ (₹)")

        val sortedStaff = employees.sortedWith(compareBy({ it.status != "ACTIVE" }, { it.staffType }, { it.name }))
        val rows = sortedStaff.mapIndexed { idx, emp ->
            val empMonthMap = attendance
                .filter { it.employeeId == emp.id && it.date.startsWith(yearMonth) }
                .associateBy { it.date }
            val stats = DateTimeHelper.calculateMonthlyAttendance(attendance, emp.id, yearMonth)
            val dayCells = (1..31).map { day ->
                if (day > maxDay) {
                    "-"
                } else {
                    val iso = String.format(Locale.US, "%s-%02d", yearMonth, day)
                    empMonthMap[iso]?.status ?: ""
                }
            }
            val estWageText = if (emp.staffType == StaffType.TEMPORARY.name && emp.dailyWageRate > 0.0) {
                String.format(Locale.US, "₹%.0f", stats.estimatedWage(emp.dailyWageRate))
            } else {
                "-"
            }
            val effectivePresentText = if (stats.halfDays > 0) {
                String.format(Locale.US, "%.1f", stats.effectiveMusterDays)
            } else {
                stats.effectiveMusterDays.toInt().toString()
            }
            listOf(
                (idx + 1).toString(),
                emp.employeeCode.ifBlank { "-" },
                emp.name,
                emp.effectiveDesignation(),
                emp.effectiveBeat(),
                StaffType.safeValueOf(emp.staffType).shortLabel
            ) + dayCells + listOf(
                stats.presentDays.toString(),
                stats.absentDays.toString(),
                stats.clDays.toString(),
                stats.elDays.toString(),
                stats.mlDays.toString(),
                stats.woDays.toString(),
                effectivePresentText,
                estWageText
            )
        }
        return headers to rows
    }

    fun writeMonthlyMusterRollPdf(
        context: Context,
        outputStream: OutputStream,
        yearMonth: String,
        officerName: String,
        employees: List<EmployeeEntity>,
        attendance: List<AttendanceEntity>
    ) {
        val pdf = PdfDocument()
        // Landscape A4
        val pageWidth = 842
        val pageHeight = 595
        val margin = 20f
        val tableWidth = pageWidth - margin * 2

        val gujaratiTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val bannerPaint = Paint().apply { color = Color.rgb(20, 59, 39) }
        val headerRowPaint = Paint().apply { color = Color.rgb(33, 84, 56) }
        val altRowPaint = Paint().apply { color = Color.rgb(242, 247, 243) }
        val borderPaint = Paint().apply {
            color = Color.rgb(180, 198, 184)
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 13.5f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 243, 220)
            textSize = 9f
            typeface = gujaratiTypeface
        }
        val thPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 6.2f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val cellPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 34, 27)
            textSize = 6.0f
            typeface = gujaratiTypeface
        }
        val codePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 5.6f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val signPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 59, 39)
            textSize = 9.5f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val legendPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(55, 72, 60)
            textSize = 7.5f
            typeface = gujaratiTypeface
        }

        // Column widths summing to 802f (Landscape A4 842 - 40 margins)
        val colNo = 18f
        val colName = 96f
        val colPost = 62f
        val colBeat = 50f
        val dayColW = 14.5f // 31 * 14.5 = 449.5
        val colTotal = 21f // P, A, CL, EL, ML, WO => 126f
        val totalSpan = colNo + colName + colPost + colBeat + (31 * dayColW) + (6 * colTotal) // 801.5f

        val monthLabel = DateTimeHelper.gujaratiMonthLabel(yearMonth)
        val maxDay = DateTimeHelper.daysInMonth(yearMonth).size
        val sortedStaff = employees.sortedWith(compareBy({ it.status != "ACTIVE" }, { it.staffType }, { it.name }))

        val rowHeight = 20f
        val headerHeight = 22f
        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawPageHeader(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 62f, bannerPaint)
            c.drawRect(0f, 62f, pageWidth.toFloat(), 64f, Paint().apply { color = Color.rgb(180, 138, 45) })
            c.drawText("ગુજરાત વન વિભાગ, જૂનાગઢ ડિવિઝન, ડુંગર દક્ષિણ રેન્જ, ખોડિયાર રાઉન્ડ", margin, 21f, subPaint)
            c.drawText("માસિક મસ્ટર રોલ / હાજરી પત્રક — $monthLabel", margin, 40f, titlePaint)
            c.drawText(
                "તૈયાર કરનાર: ${officerName.ifBlank { "વનપાલશ્રી" }}  •  તારીખ: ${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())}  •  કુલ સ્ટાફ: ${sortedStaff.size}",
                margin,
                54f,
                subPaint
            )
        }

        fun drawTableHeader(c: Canvas, topY: Float) {
            var x = margin
            c.drawRect(margin, topY, margin + totalSpan, topY + headerHeight, headerRowPaint)
            fun th(label: String, w: Float) {
                c.drawRect(x, topY, x + w, topY + headerHeight, borderPaint)
                c.drawText(label, x + w / 2f, topY + 13.5f, thPaint)
                x += w
            }
            th("ક્ર.", colNo)
            th("કર્મચારી નામ", colName)
            th("પોસ્ટ", colPost)
            th("બીટ", colBeat)
            for (d in 1..31) th(d.toString(), dayColW)
            th("P", colTotal)
            th("A", colTotal)
            th("CL", colTotal)
            th("EL", colTotal)
            th("ML", colTotal)
            th("WO", colTotal)
        }

        drawPageHeader(canvas)
        var y = 74f
        drawTableHeader(canvas, y)
        y += headerHeight

        sortedStaff.forEachIndexed { idx, emp ->
            if (y + rowHeight > pageHeight - 78f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawPageHeader(canvas)
                y = 74f
                drawTableHeader(canvas, y)
                y += headerHeight
            }
            if (idx % 2 == 1) {
                canvas.drawRect(margin, y, margin + totalSpan, y + rowHeight, altRowPaint)
            }
            val empMonthMap = attendance
                .filter { it.employeeId == emp.id && it.date.startsWith(yearMonth) }
                .associateBy { it.date }
            val stats = DateTimeHelper.calculateMonthlyAttendance(attendance, emp.id, yearMonth)

            var x = margin
            fun textCell(txt: String, w: Float, center: Boolean = false) {
                canvas.drawRect(x, y, x + w, y + rowHeight, borderPaint)
                cellPaint.textAlign = if (center) Paint.Align.CENTER else Paint.Align.LEFT
                val drawX = if (center) x + w / 2f else x + 2.5f
                canvas.drawText(txt, drawX, y + 12.5f, cellPaint)
                x += w
            }

            textCell((idx + 1).toString(), colNo, center = true)
            textCell(emp.name.take(18), colName)
            textCell(emp.effectiveDesignation().substringBefore(" (").take(12), colPost)
            textCell(emp.effectiveBeat().substringBefore(" (").take(10), colBeat)

            for (d in 1..31) {
                canvas.drawRect(x, y, x + dayColW, y + rowHeight, borderPaint)
                if (d <= maxDay) {
                    val iso = String.format(Locale.US, "%s-%02d", yearMonth, d)
                    val code = empMonthMap[iso]?.status.orEmpty()
                    if (code.isNotBlank()) {
                        val colorInt = AttendanceStatus.badgeColorHex(code).toInt()
                        codePaint.color = colorInt
                        canvas.drawText(code, x + dayColW / 2f, y + 12.5f, codePaint)
                    }
                } else {
                    codePaint.color = Color.rgb(170, 178, 172)
                    canvas.drawText("-", x + dayColW / 2f, y + 12.5f, codePaint)
                }
                x += dayColW
            }

            fun numCell(value: Int, colorHex: Long) {
                canvas.drawRect(x, y, x + colTotal, y + rowHeight, borderPaint)
                codePaint.color = colorHex.toInt()
                canvas.drawText(value.toString(), x + colTotal / 2f, y + 12.5f, codePaint)
                x += colTotal
            }
            numCell(stats.presentDays, AttendanceStatus.P.colorHex)
            numCell(stats.absentDays, AttendanceStatus.A.colorHex)
            numCell(stats.clDays, AttendanceStatus.CL.colorHex)
            numCell(stats.elDays, AttendanceStatus.EL.colorHex)
            numCell(stats.mlDays, AttendanceStatus.ML.colorHex)
            numCell(stats.woDays, AttendanceStatus.WO.colorHex)

            y += rowHeight
        }

        // Grand Totals Footer Row
        var sumP = 0
        var sumA = 0
        var sumCL = 0
        var sumEL = 0
        var sumML = 0
        var sumWO = 0
        sortedStaff.forEach { emp ->
            val st = DateTimeHelper.calculateMonthlyAttendance(attendance, emp.id, yearMonth)
            sumP += st.presentDays
            sumA += st.absentDays
            sumCL += st.clDays
            sumEL += st.elDays
            sumML += st.mlDays
            sumWO += st.woDays
        }
        if (y + rowHeight <= pageHeight - 72f) {
            canvas.drawRect(margin, y, margin + totalSpan, y + rowHeight, Paint().apply { color = Color.rgb(241, 245, 249) })
            val labelSpan = colNo + colName + colPost + colBeat + (31 * dayColW)
            canvas.drawRect(margin, y, margin + labelSpan, y + rowHeight, borderPaint)
            val totLabelPaint = TextPaint(cellPaint).apply {
                color = Color.rgb(20, 69, 47)
                typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
                textSize = 6.5f
            }
            canvas.drawText("કુલ સરવાળો (${sortedStaff.size} સ્ટાફ):", margin + labelSpan - 6f, y + 12.5f, totLabelPaint)
            var tx = margin + labelSpan
            listOf(
                sumP to Color.rgb(20, 69, 47),
                sumA to Color.rgb(153, 27, 27),
                sumCL to Color.rgb(71, 85, 105),
                sumEL to Color.rgb(71, 85, 105),
                sumML to Color.rgb(71, 85, 105),
                sumWO to Color.rgb(71, 85, 105)
            ).forEach { (v, col) ->
                canvas.drawRect(tx, y, tx + colTotal, y + rowHeight, borderPaint)
                codePaint.color = col
                canvas.drawText(v.toString(), tx + colTotal / 2f, y + 12.5f, codePaint)
                tx += colTotal
            }
            y += rowHeight
        }

        // Legend & official signature block on final page
        val footerTop = (y + 18f).coerceAtLeast(pageHeight - 64f).coerceAtMost(pageHeight - 54f)
        canvas.drawText(
            "સંકેત: P = હાજર  |  A = ગેરહાજર  |  CL = પરચુરણ રજા  |  EL = અર્જિત રજા  |  ML = મેડિકલ રજા  |  WO = સાપ્તાહિક આરામ",
            margin,
            footerTop,
            legendPaint
        )
        val signLineY = (pageHeight - 28f)
        val signPaintLine = Paint().apply { color = Color.rgb(20, 69, 47); strokeWidth = 0.8f }
        canvas.drawLine(pageWidth - margin - 180f, signLineY, pageWidth - margin, signLineY, signPaintLine)
        canvas.drawText("વનપાલશ્રીની સહી", pageWidth - margin - 128f, signLineY + 13f, signPaint)
        canvas.drawText("Generated by Khodiyar Round • ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય (પાનું $pageNum)", margin, signLineY + 13f, legendPaint)

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    fun openPhoneDialer(context: Context, phoneNumber: String) {
        val clean = phoneNumber.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (clean.isBlank()) return
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
        context.startActivity(intent)
    }

    fun copyPhotoUriToInternalStorage(context: Context, uri: Uri): String? {
        return try {
            val dir = File(context.filesDir, "field_photos")
            if (!dir.exists()) dir.mkdirs()
            val outFile = File(dir, "photo_${UUID.randomUUID().toString().take(12)}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            outFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    // --- Native PDF Export with Bundled Noto Sans Gujarati Font ---
    fun writePdfReport(
        context: Context,
        outputStream: OutputStream,
        title: String,
        subtitle: String,
        headers: List<String>,
        rows: List<List<String>>,
        bodyParagraph: String = ""
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 36f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val gujaratiTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val headerBgPaint = Paint().apply { color = Color.rgb(20, 59, 39) }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 243, 220)
            textSize = 10.5f
            typeface = gujaratiTypeface
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 35, 28)
            textSize = 10.5f
            typeface = gujaratiTypeface
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 59, 39)
            textSize = 10.5f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.rgb(200, 206, 200)
            strokeWidth = 1f
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas: Canvas = page.canvas

        fun drawBanner(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 76f, headerBgPaint)
            c.drawText("ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ (ગિરનાર અભયારણ્ય)", margin, 28f, subPaint)
            c.drawText(title, margin, 50f, titlePaint)
            c.drawText(subtitle, margin, 67f, subPaint)
        }

        drawBanner(canvas)
        var y = 96f

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > pageHeight - 40f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                drawBanner(canvas)
                y = 96f
            }
        }

        if (bodyParagraph.isNotBlank()) {
            val cleanBody = stripMarkdownFormatting(bodyParagraph)
            val layout = StaticLayout.Builder.obtain(
                cleanBody, 0, cleanBody.length, bodyPaint, contentWidth
            ).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(4f, 1f).build()
            for (i in 0 until layout.lineCount) {
                val lineHeight = (layout.getLineBottom(i) - layout.getLineTop(i)).toFloat()
                ensureSpace(lineHeight + 6f)
                val lineText = cleanBody.substring(layout.getLineStart(i), layout.getLineEnd(i)).trimEnd('\n')
                canvas.drawText(lineText, margin, y - layout.getLineAscent(i), bodyPaint)
                y += lineHeight + 2f
            }
            y += 12f
        }

        if (headers.isNotEmpty() && rows.isNotEmpty()) {
            ensureSpace(30f)
            val headerLine = headers.joinToString("  |  ")
            canvas.drawText(headerLine.take(90), margin, y, boldPaint)
            y += 8f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 14f

            rows.forEachIndexed { idx, row ->
                val text = "${idx + 1}. " + row.joinToString(" • ")
                val layout = StaticLayout.Builder.obtain(
                    text, 0, text.length, bodyPaint, contentWidth
                ).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
                ensureSpace(layout.height + 10f)
                canvas.save()
                canvas.translate(margin, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 6f
                canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
                y += 8f
            }
        }

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    internal fun sanitizeSpreadsheetCell(value: String): String {
        if (value.isEmpty()) return value
        val first = value.first()
        val isSignedNumber = (first == '-' || first == '+') && value.toDoubleOrNull() != null
        return if (!isSignedNumber && (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r')) {
            "'$value"
        } else {
            value
        }
    }

    // --- UTF-8 BOM CSV Export ---
    fun writeCsvReport(
        outputStream: OutputStream,
        headers: List<String>,
        rows: List<List<String>>
    ) {
        fun esc(v: String): String = "\"${sanitizeSpreadsheetCell(v).replace("\"", "\"\"")}\""
        val sb = StringBuilder()
        sb.append('\uFEFF') // UTF-8 BOM so Excel renders Gujarati natively
        sb.appendLine(headers.joinToString(",") { esc(it) })
        rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { esc(it) })
        }
        outputStream.write(sb.toString().toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    // --- Genuine OOXML Excel (.xlsx) Export with 100% Gujarati Unicode Support ---
    fun writeXlsxReport(
        outputStream: OutputStream,
        sheetName: String,
        headers: List<String>,
        rows: List<List<String>>
    ) {
        fun xmlEscape(s: String): String = s
            .replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), "")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        fun colLetter(index: Int): String {
            var n = index
            val sb = StringBuilder()
            while (n >= 0) {
                sb.insert(0, ('A'.code + (n % 26)).toChar())
                n = n / 26 - 1
            }
            return sb.toString()
        }

        val safeSheet = sheetName.replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(28).ifBlank { "Report" }
        val allRows = listOf(headers) + rows

        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            allRows.forEachIndexed { rowIdx, cells ->
                val r = rowIdx + 1
                append("""<row r="$r">""")
                cells.forEachIndexed { colIdx, value ->
                    val ref = "${colLetter(colIdx)}$r"
                    val style = if (rowIdx == 0) """ s="1"""" else ""
                    val safeCell = sanitizeSpreadsheetCell(value)
                    append("""<c r="$ref" t="inlineStr"$style><is><t>${xmlEscape(safeCell)}</t></is></c>""")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${xmlEscape(safeSheet)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF143B27"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""

        ZipOutputStream(outputStream).use { zip ->
            fun add(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            add("[Content_Types].xml", contentTypes)
            add("_rels/.rels", rootRels)
            add("xl/workbook.xml", workbook)
            add("xl/_rels/workbook.xml.rels", workbookRels)
            add("xl/styles.xml", styles)
            add("xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    /**
     * Official Gujarat Forest Department Monthly Muster Roll Excel (.xlsx) Export
     * Includes official header banner rows, table headers, data rows, grand totals, and 'વનપાલશ્રીની સહી'.
     */
    fun writeOfficialMusterRollXlsx(
        outputStream: OutputStream,
        sheetName: String,
        yearMonth: String,
        officerName: String,
        headers: List<String>,
        rows: List<List<String>>
    ) {
        val monthLabel = DateTimeHelper.gujaratiMonthLabel(yearMonth)
        val todayDisplay = DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())
        val baseOffset = 6 + 31 // 6 staff cols + 31 day cols = index 37 is P
        val sumP = rows.sumOf { it.getOrNull(baseOffset)?.toIntOrNull() ?: 0 }
        val sumA = rows.sumOf { it.getOrNull(baseOffset + 1)?.toIntOrNull() ?: 0 }
        val sumCL = rows.sumOf { it.getOrNull(baseOffset + 2)?.toIntOrNull() ?: 0 }
        val sumEL = rows.sumOf { it.getOrNull(baseOffset + 3)?.toIntOrNull() ?: 0 }
        val sumML = rows.sumOf { it.getOrNull(baseOffset + 4)?.toIntOrNull() ?: 0 }
        val sumWO = rows.sumOf { it.getOrNull(baseOffset + 5)?.toIntOrNull() ?: 0 }

        val topRows = listOf(
            listOf("ગુજરાત વન વિભાગ, જૂનાગઢ ડિવિઝન, ડુંગર દક્ષિણ રેન્જ, ખોડિયાર રાઉન્ડ"),
            listOf("માસિક મસ્ટર રોલ / હાજરી પત્રક — $monthLabel"),
            listOf("તૈયાર કરનાર: ${officerName.ifBlank { "વનપાલશ્રી" }} | તારીખ: $todayDisplay | કુલ સ્ટાફ: ${rows.size}"),
            emptyList()
        )
        val totalRow = List(baseOffset - 1) { "" } + listOf("કુલ સરવાળો:") + listOf(
            sumP.toString(),
            sumA.toString(),
            sumCL.toString(),
            sumEL.toString(),
            sumML.toString(),
            sumWO.toString(),
            (sumP).toString(),
            ""
        )
        val footerRows = listOf(
            totalRow,
            emptyList(),
            listOf("સંકેત: P = હાજર | A = ગેરહાજર | CL = પરચુરણ રજા | EL = અર્જિત રજા | ML = મેડિકલ રજા | WO = સાપ્તાહિક આરામ"),
            emptyList(),
            listOf("વનપાલશ્રીની સહી: ________________________    ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય")
        )
        val allCombined = topRows + listOf(headers) + rows + footerRows

        fun xmlEscape(s: String): String = s
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

        fun colLetter(index: Int): String {
            var n = index
            val sb = StringBuilder()
            while (n >= 0) {
                sb.insert(0, ('A'.code + (n % 26)).toChar())
                n = n / 26 - 1
            }
            return sb.toString()
        }

        val safeSheet = sheetName.replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(28).ifBlank { "MusterRoll" }
        val sheetXml = buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            allCombined.forEachIndexed { rowIdx, cells ->
                val r = rowIdx + 1
                append("""<row r="$r">""")
                val style = when (rowIdx) {
                    0, 1, 4 -> """ s="1""""
                    allCombined.size - 5 -> """ s="2""""
                    else -> ""
                }
                cells.forEachIndexed { colIdx, value ->
                    if (value.isNotEmpty()) {
                        val ref = "${colLetter(colIdx)}$r"
                        val safeCell = sanitizeSpreadsheetCell(value)
                        append("""<c r="$ref" t="inlineStr"$style><is><t>${xmlEscape(safeCell)}</t></is></c>""")
                    }
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }

        val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""".replace("spreadsheetml.relationships+xml", "package.relationships+xml")

        val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

        val workbook = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${xmlEscape(safeSheet)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

        val workbookRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

        val styles = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="3">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF14452F"/><name val="Calibri"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF14452F"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF1F5F9"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="3">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""

        ZipOutputStream(outputStream).use { zip ->
            fun add(path: String, xml: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(xml.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            add("[Content_Types].xml", contentTypes)
            add("_rels/.rels", rootRels)
            add("xl/workbook.xml", workbook)
            add("xl/_rels/workbook.xml.rels", workbookRels)
            add("xl/styles.xml", styles)
            add("xl/worksheets/sheet1.xml", sheetXml)
        }
    }

    // --- People's Biodiversity Register (PBR) Filtering & Official Exports ---

    fun filterBiodiversityRecords(
        records: List<WildlifeSightingEntity>,
        category: BiodiversityCategory?,
        beatFilter: String,
        monthFilter: String,
        searchQuery: String
    ): List<WildlifeSightingEntity> {
        val query = searchQuery.trim().lowercase()
        val monthNum = if (monthFilter != "બધા મહિના") {
            BiodiversityCatalogs.monthNumberForGujarati(monthFilter)
        } else null

        return records.filter { item ->
            val itemCat = BiodiversityCategory.safeFromCode(item.entryCategory)
            val matchesCat = category == null || itemCat == category
            val matchesBeat = beatFilter == "બધા" || item.beat.equals(beatFilter, ignoreCase = true)
            val matchesMonth = if (monthFilter == "બધા મહિના") {
                true
            } else {
                val inFlowering = item.floweringMonths.contains(monthFilter, ignoreCase = true)
                val inFruiting = item.fruitingMonths.contains(monthFilter, ignoreCase = true)
                val inDate = monthNum != null && item.date.length >= 7 && item.date.substring(5, 7) == monthNum
                inFlowering || inFruiting || inDate
            }
            val matchesQuery = if (query.isBlank()) {
                true
            } else {
                item.species.lowercase().contains(query) ||
                    item.englishName.lowercase().contains(query) ||
                    item.scientificName.lowercase().contains(query) ||
                    item.location.lowercase().contains(query) ||
                    item.fieldIdMarks.lowercase().contains(query) ||
                    item.medicinalValue.lowercase().contains(query) ||
                    item.ecologicalUse.lowercase().contains(query) ||
                    item.wildlifeUse.lowercase().contains(query) ||
                    item.seasonality.lowercase().contains(query) ||
                    item.leavesDesc.lowercase().contains(query) ||
                    item.habitat.lowercase().contains(query) ||
                    item.indirectSigns.lowercase().contains(query) ||
                    item.behaviour.lowercase().contains(query) ||
                    item.notes.lowercase().contains(query)
            }
            matchesCat && matchesBeat && matchesMonth && matchesQuery
        }
    }

    fun buildPbrExcelTable(records: List<WildlifeSightingEntity>): Pair<List<String>, List<List<String>>> {
        val headers = listOf(
            "ક્રમ",
            "કેટેગરી",
            "ગુજરાતી નામ / પ્રજાતિ",
            "અંગ્રેજી નામ (English Name)",
            "વૈજ્ઞાનિક નામ (Scientific Name)",
            "સુરક્ષા / સ્થિતિ બેજ",
            "ઓળખની ચાવી (Field ID Marks)",
            "તારીખ",
            "સમય",
            "બીટ",
            "સ્થળ",
            "GPS (Latitude, Longitude)",
            "સંખ્યા (કુલ / નર-માદા-બચ્ચાં)",
            "અંદાજિત ઉંમર અને શારીરિક સ્થિતિ",
            "વર્તણૂક, રહેઠાણ અને નિશાનીઓ",
            "પાન / થડ-છાલ / ફૂલ / ફળની ઓળખ",
            "ફૂલ-ફળ મહિના અને ઋતુ",
            "ઔષધીય, ઇકોલોજીકલ અને વન્યજીવ ઉપયોગીતા",
            "સંરક્ષણ સ્થિતિ",
            "ચકાસણી સ્થિતિ",
            "નોંધ / AI અવલોકન",
            "નોંધનાર કર્મચારી"
        )
        val rows = records.mapIndexed { index, w ->
            val cat = BiodiversityCategory.safeFromCode(w.entryCategory)
            val gpsText = if (w.latitude != 0.0 || w.longitude != 0.0) {
                String.format(Locale.US, "%.5f, %.5f", w.latitude, w.longitude)
            } else {
                "-"
            }
            val countText = if (cat.isFlora) {
                "નમૂના: ${w.totalCount.coerceAtLeast(1)}"
            } else {
                "કુલ ${w.totalCount} (નર:${w.maleCount}, માદા:${w.femaleCount}, બચ્ચાં:${w.cubsCount})"
            }
            val ageCond = listOf(w.estimatedAge, w.physicalCondition).filter { it.isNotBlank() }.joinToString(" | ").ifBlank { "-" }
            val faunaInfo = listOf(
                w.behaviour.takeIf { it.isNotBlank() }?.let { "વર્તણૂક: $it" },
                w.habitat.takeIf { it.isNotBlank() }?.let { "રહેઠાણ: $it" },
                w.indirectSigns.takeIf { it.isNotBlank() }?.let { "નિશાની: $it" }
            ).filterNotNull().joinToString(" | ").ifBlank { "-" }

            val floraParts = listOf(
                w.leavesDesc.takeIf { it.isNotBlank() }?.let { "પાન: $it" },
                w.trunkBarkDesc.takeIf { it.isNotBlank() }?.let { "થડ/છાલ: $it" },
                w.flowerDesc.takeIf { it.isNotBlank() }?.let { "ફૂલ: $it" },
                w.fruitSeedDesc.takeIf { it.isNotBlank() }?.let { "ફળ/બીજ: $it" }
            ).filterNotNull().joinToString(" | ").ifBlank { "-" }

            val phenology = listOf(
                w.seasonality.takeIf { it.isNotBlank() }?.let { "ઋતુ: $it" },
                w.floweringMonths.takeIf { it.isNotBlank() }?.let { "ફૂલ: $it" },
                w.fruitingMonths.takeIf { it.isNotBlank() }?.let { "ફળ: $it" }
            ).filterNotNull().joinToString(" | ").ifBlank { "-" }

            val uses = listOf(
                w.medicinalValue.takeIf { it.isNotBlank() }?.let { "ઔષધીય: $it" },
                w.ecologicalUse.takeIf { it.isNotBlank() }?.let { "ઇકોલોજીકલ: $it" },
                w.wildlifeUse.takeIf { it.isNotBlank() }?.let { "વન્યજીવ: $it" }
            ).filterNotNull().joinToString(" | ").ifBlank { "-" }

            val badgeText = com.example.data.model.PbrSafetyBadge.safeFromCode(w.safetyBadge).gujaratiLabel
            val verifyText = if (w.verificationStatus == "VERIFIED") {
                "પ્રમાણિત${if (w.verifiedBy.isNotBlank()) " (${w.verifiedBy})" else ""}"
            } else {
                "ચકાસણી બાકી"
            }

            listOf(
                (index + 1).toString(),
                cat.gujaratiTitle,
                w.species,
                w.englishName.ifBlank { "-" },
                w.scientificName.ifBlank { "-" },
                badgeText,
                w.fieldIdMarks.ifBlank { "-" },
                DateTimeHelper.formatDisplayDate(w.date),
                w.time.ifBlank { "-" },
                w.beat,
                w.location.ifBlank { "-" },
                gpsText,
                countText,
                ageCond,
                faunaInfo,
                floraParts,
                phenology,
                uses,
                w.conservationStatus.ifBlank { "-" },
                verifyText,
                listOf(w.notes, w.aiAnalysis).filter { it.isNotBlank() }.joinToString(" | ").ifBlank { "-" },
                w.observerName
            )
        }
        return headers to rows
    }

    fun writePbrBiodiversityPdfReport(
        context: Context,
        outputStream: OutputStream,
        records: List<WildlifeSightingEntity>,
        categoryLabel: String,
        beatFilter: String,
        monthFilter: String,
        officerName: String
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val gujaratiTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val headerBgPaint = Paint().apply { color = Color.rgb(20, 59, 39) }
        val cardBgPaint = Paint().apply { color = Color.rgb(244, 248, 244) }
        val cardBorderPaint = Paint().apply {
            color = Color.rgb(183, 214, 191)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14.5f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(216, 243, 220)
            textSize = 10f
            typeface = gujaratiTypeface
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 59, 39)
            textSize = 11.5f
            typeface = Typeface.create(gujaratiTypeface, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(25, 35, 28)
            textSize = 9.5f
            typeface = gujaratiTypeface
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(75, 92, 80)
            textSize = 8.5f
            typeface = gujaratiTypeface
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawHeader(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 82f, headerBgPaint)
            c.drawText("ગુજરાત વન વિભાગ • ગિરનાર વન્યજીવ અભયારણ્ય (ખોડિયાર રાઉન્ડ)", margin, 24f, subPaint)
            c.drawText("લોક જૈવવિવિધતા રજીસ્ટર (People's Biodiversity Register - PBR)", margin, 46f, titlePaint)
            c.drawText(
                "કેટેગરી: $categoryLabel • બીટ: $beatFilter • મહિનો: $monthFilter • તારીખ: ${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())}",
                margin,
                66f,
                subPaint
            )
        }

        drawHeader(canvas)
        var y = 98f

        fun newPage() {
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            drawHeader(canvas)
            y = 98f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 34f) {
                newPage()
            }
        }

        // Summary block
        val floraCount = records.count { BiodiversityCategory.safeFromCode(it.entryCategory).isFlora }
        val faunaCount = records.size - floraCount
        canvas.drawText(
            "તૈયાર કરનાર: ${officerName.ifBlank { "વન અધિકારી" }}   |   કુલ નોંધ: ${records.size} (પ્રાણીસૃષ્ટિ: $faunaCount, વનસ્પતિ: $floraCount)",
            margin,
            y,
            headingPaint
        )
        y += 18f

        records.forEachIndexed { idx, w ->
            val cat = BiodiversityCategory.safeFromCode(w.entryCategory)
            val gpsStr = if (w.latitude != 0.0 || w.longitude != 0.0) {
                String.format(Locale.US, "%.5f° N, %.5f° E", w.latitude, w.longitude)
            } else "GPS નોંધાયેલ નથી"

            val badgeLabel = com.example.data.model.PbrSafetyBadge.safeFromCode(w.safetyBadge).gujaratiLabel
            val verifyLabel = if (w.verificationStatus == "VERIFIED") {
                "✓ પ્રમાણિત${if (w.verifiedBy.isNotBlank()) " (${w.verifiedBy})" else ""}"
            } else {
                "ચકાસણી બાકી"
            }
            val detailText = buildString {
                if (w.englishName.isNotBlank()) appendLine("અંગ્રેજી નામ: ${w.englishName}")
                if (w.scientificName.isNotBlank()) appendLine("વૈજ્ઞાનિક નામ: ${w.scientificName}")
                appendLine("સ્થિતિ બેજ: $badgeLabel • ચકાસણી: $verifyLabel")
                if (w.fieldIdMarks.isNotBlank()) appendLine("ઓળખની ચાવી: ${w.fieldIdMarks}")
                if (w.seasonality.isNotBlank()) appendLine("ઋતુ: ${w.seasonality}")
                appendLine("તારીખ: ${DateTimeHelper.formatDisplayDate(w.date)} ${w.time} • બીટ: ${w.beat} • સ્થળ: ${w.location.ifBlank { "-" }}")
                appendLine("GPS કોઓર્ડિનેટ્સ: $gpsStr • નોંધનાર: ${w.observerName}")
                if (cat.isFlora) {
                    if (w.leavesDesc.isNotBlank()) appendLine("પાન: ${w.leavesDesc}")
                    if (w.trunkBarkDesc.isNotBlank()) appendLine("થડ અને છાલ: ${w.trunkBarkDesc}")
                    if (w.flowerDesc.isNotBlank()) appendLine("ફૂલ: ${w.flowerDesc}")
                    if (w.fruitSeedDesc.isNotBlank()) appendLine("ફળ અને બીજ: ${w.fruitSeedDesc}")
                    if (w.floweringMonths.isNotBlank()) appendLine("ફૂલ આવવાનો સમય: ${w.floweringMonths}")
                    if (w.fruitingMonths.isNotBlank()) appendLine("ફળ આવવાનો સમય: ${w.fruitingMonths}")
                    if (w.medicinalValue.isNotBlank()) appendLine("ઔષધીય ઉપયોગ: ${w.medicinalValue}")
                    if (w.ecologicalUse.isNotBlank()) appendLine("ઇકોલોજીકલ ઉપયોગ: ${w.ecologicalUse}")
                    if (w.wildlifeUse.isNotBlank()) appendLine("વન્યજીવો માટે ખોરાક/આશ્રય: ${w.wildlifeUse}")
                    if (w.conservationStatus.isNotBlank()) appendLine("સંરક્ષણ સ્થિતિ: ${w.conservationStatus}")
                } else {
                    appendLine("સંખ્યા: કુલ ${w.totalCount} (નર: ${w.maleCount}, માદા: ${w.femaleCount}, બચ્ચાં: ${w.cubsCount})")
                    if (w.estimatedAge.isNotBlank() || w.physicalCondition.isNotBlank()) {
                        appendLine("ઉંમર: ${w.estimatedAge.ifBlank { "-" }} • શારીરિક સ્થિતિ: ${w.physicalCondition.ifBlank { "-" }}")
                    }
                    if (w.behaviour.isNotBlank()) appendLine("વર્તણૂક: ${w.behaviour}")
                    if (w.habitat.isNotBlank()) appendLine("રહેઠાણ: ${w.habitat}")
                    if (w.indirectSigns.isNotBlank()) appendLine("નિશાનીઓ: ${w.indirectSigns}")
                    if (w.medicinalValue.isNotBlank()) appendLine("ઔષધીય ઉપયોગ: ${w.medicinalValue}")
                    if (w.ecologicalUse.isNotBlank()) appendLine("ઇકોલોજીકલ ઉપયોગ: ${w.ecologicalUse}")
                }
                if (w.notes.isNotBlank()) append("નોંધ: ${w.notes}")
            }.trimEnd()

            val detailLayout = StaticLayout.Builder.obtain(
                detailText, 0, detailText.length, bodyPaint, contentWidth - 16
            ).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2.5f, 1f).build()

            val photoEntries = listOf(
                "મુખ્ય/આખું દ્રશ્ય" to w.photoPath,
                "પાન" to w.leafPhotoPath,
                "થડ/છાલ" to w.trunkPhotoPath,
                "ફૂલ" to w.flowerPhotoPath,
                "ફળ/બીજ" to w.fruitPhotoPath
            ).filter { (_, p) -> p.isNotBlank() && File(p).exists() }

            val thumbRowHeight = if (photoEntries.isNotEmpty()) 94f else 0f
            val blockHeight = 28f + detailLayout.height + thumbRowHeight + 16f

            ensureSpace(blockHeight)

            val cardTop = y
            val cardBottom = y + blockHeight - 6f
            canvas.drawRoundRect(margin, cardTop, pageWidth - margin, cardBottom, 8f, 8f, cardBgPaint)
            canvas.drawRoundRect(margin, cardTop, pageWidth - margin, cardBottom, 8f, 8f, cardBorderPaint)

            val entryTitle = "${idx + 1}. [${cat.gujaratiTitle}] ${w.species}"
            canvas.drawText(entryTitle, margin + 8f, y + 17f, headingPaint)

            canvas.save()
            canvas.translate(margin + 8f, y + 24f)
            detailLayout.draw(canvas)
            canvas.restore()

            if (photoEntries.isNotEmpty()) {
                val photoTop = y + 28f + detailLayout.height
                val thumbSize = 74f
                val gap = 10f
                photoEntries.take(5).forEachIndexed { pIdx, (label, path) ->
                    val left = margin + 8f + pIdx * (thumbSize + gap)
                    val bmp = decodeThumbnailForPdf(path, 220)
                    if (bmp != null) {
                        val dst = Rect(
                            left.toInt(),
                            photoTop.toInt(),
                            (left + thumbSize).toInt(),
                            (photoTop + thumbSize).toInt()
                        )
                        canvas.drawBitmap(bmp, null, dst, null)
                        bmp.recycle()
                        canvas.drawText(label, left, photoTop + thumbSize + 10f, mutedPaint)
                    }
                }
            }

            y = cardBottom + 10f
        }

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    private fun decodeThumbnailForPdf(path: String, maxDim: Int): Bitmap? {
        return runCatching {
            val optsBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, optsBounds)
            var sample = 1
            while (optsBounds.outWidth / sample > maxDim || optsBounds.outHeight / sample > maxDim) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(path, opts)
        }.getOrNull()
    }
}
