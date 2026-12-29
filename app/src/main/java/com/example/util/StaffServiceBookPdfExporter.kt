package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.model.AttendanceStatus
import com.example.data.model.ForestCatalogs
import com.example.data.model.StaffType
import java.io.OutputStream
import java.util.Locale

object StaffServiceBookPdfExporter {
    const val ANNUAL_CL_LIMIT = 12
    const val ANNUAL_EL_LIMIT = 30
    const val ANNUAL_ML_LIMIT = 20

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

    fun writeServiceBookPdf(
        context: Context,
        outputStream: OutputStream,
        employee: EmployeeEntity,
        allAttendance: List<AttendanceEntity>,
        selectedMonth: String,
        officerName: String
    ) {
        val pdf = PdfDocument()
        val gujFont = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }
        val boldFont = Typeface.create(gujFont, Typeface.BOLD)

        val forestGreen = Color.rgb(20, 69, 47)   // #14452F
        val goldColor = Color.rgb(212, 175, 55)   // #D4AF37
        val lightGreenBg = Color.rgb(237, 245, 240)
        val goldSoftBg = Color.rgb(251, 243, 213)
        val borderGray = Color.rgb(190, 204, 195)
        val mutedText = Color.rgb(74, 88, 79)
        val darkText = Color.rgb(22, 33, 26)

        val bannerPaint = Paint().apply { color = forestGreen }
        val goldPaint = Paint().apply { color = goldColor }
        val cardFillPaint = Paint().apply { color = Color.rgb(248, 250, 248) }
        val altRowPaint = Paint().apply { color = lightGreenBg }
        val goldSoftPaint = Paint().apply { color = goldSoftBg }
        val borderPaint = Paint().apply {
            color = borderGray
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = boldFont
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(226, 240, 231)
            textSize = 9.2f
            typeface = gujFont
        }
        val goldLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldColor
            textSize = 9.5f
            typeface = boldFont
        }
        val sectionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = forestGreen
            textSize = 10.5f
            typeface = boldFont
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = mutedText
            textSize = 8.4f
            typeface = gujFont
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 8.8f
            typeface = boldFont
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = darkText
            textSize = 8.3f
            typeface = gujFont
        }
        val badgeTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7.8f
            typeface = boldFont
            textAlign = Paint.Align.CENTER
        }
        val signPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = forestGreen
            textSize = 9.8f
            typeface = boldFont
        }

        val currentYear = DateTimeHelper.currentYear()
        val empAttendance = allAttendance
            .filter { it.employeeId == employee.id }
            .sortedByDescending { it.date }
        val yearlyLeaves = DateTimeHelper.calculateYearlyLeaveBalance(empAttendance, employee.id, currentYear)
        val monthStats = DateTimeHelper.calculateMonthlyAttendance(empAttendance, employee.id, selectedMonth)
        val isPermanent = employee.staffType == StaffType.PERMANENT.name
        val transfers = employee.employmentHistory.lines().map { it.trim() }.filter { it.isNotBlank() }.reversed()

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = 0f

        fun drawHeader(c: Canvas, isFirstPage: Boolean) {
            val headerH = if (isFirstPage) 82f else 54f
            c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), headerH, bannerPaint)
            c.drawRect(0f, headerH, PAGE_WIDTH.toFloat(), headerH + 3.5f, goldPaint)
            if (isFirstPage) {
                c.drawText("ગુજરાત વન વિભાગ", MARGIN, 24f, goldLabelPaint)
                c.drawText("કર્મચારી સર્વિસ બુક / રેકોર્ડ પત્રક", MARGIN, 45f, titlePaint)
                c.drawText(
                    "જુનાગઢ વિભાગ  •  ડુંગર દક્ષિણ રેન્જ  •  ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય",
                    MARGIN,
                    63f,
                    subtitlePaint
                )
                c.drawText(
                    "તૈયાર કર્યા તારીખ: ${DateTimeHelper.formatDisplayDate(DateTimeHelper.todayIso())}  •  અધિકારી: ${officerName.ifBlank { "વનપાલશ્રી" }}",
                    MARGIN,
                    76f,
                    subtitlePaint
                )
            } else {
                c.drawText("ગુજરાત વન વિભાગ — સર્વિસ બુક (ચાલુ): ${employee.name}", MARGIN, 28f, titlePaint)
                c.drawText("ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય  •  પાનું $pageNum", MARGIN, 44f, subtitlePaint)
            }
            y = headerH + 18f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > PAGE_HEIGHT - 64f) {
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                drawHeader(canvas, isFirstPage = false)
            }
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(34f)
            canvas.drawRect(MARGIN, y, MARGIN + 4f, y + 14f, goldPaint)
            canvas.drawText(title, MARGIN + 10f, y + 11.5f, sectionTitlePaint)
            y += 20f
        }

        fun drawKeyValueGrid(pairs: List<Pair<String, String>>) {
            val rowH = 19f
            val cardTop = y
            val totalH = ((pairs.size + 1) / 2) * rowH + 12f
            ensureSpace(totalH + 8f)
            val rect = RectF(MARGIN, cardTop, MARGIN + CONTENT_WIDTH, cardTop + totalH)
            canvas.drawRoundRect(rect, 6f, 6f, cardFillPaint)
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)

            val halfW = CONTENT_WIDTH / 2f
            var rowY = cardTop + 17f
            var idx = 0
            while (idx < pairs.size) {
                val (k1, v1) = pairs[idx]
                canvas.drawText(k1, MARGIN + 10f, rowY, labelPaint)
                canvas.drawText(v1.take(28), MARGIN + 96f, rowY, valuePaint)
                if (idx + 1 < pairs.size) {
                    val (k2, v2) = pairs[idx + 1]
                    canvas.drawText(k2, MARGIN + halfW + 10f, rowY, labelPaint)
                    canvas.drawText(v2.take(26), MARGIN + halfW + 96f, rowY, valuePaint)
                }
                rowY += rowH
                idx += 2
            }
            y = cardTop + totalH + 14f
        }

        drawHeader(canvas, isFirstPage = true)

        // Employee name banner bar
        val nameRect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 36f)
        canvas.drawRoundRect(nameRect, 6f, 6f, goldSoftPaint)
        canvas.drawRoundRect(nameRect, 6f, 6f, Paint().apply {
            color = goldColor; style = Paint.Style.STROKE; strokeWidth = 1f
        })
        val empNamePaint = TextPaint(titlePaint).apply { color = forestGreen; textSize = 13.5f }
        canvas.drawText(employee.name, MARGIN + 12f, y + 17f, empNamePaint)
        val statusTxt = if (employee.status == "ACTIVE") "સક્રિય (ACTIVE)" else "નિષ્ક્રિય (INACTIVE)"
        canvas.drawText(
            "${employee.effectiveDesignation()}  •  ${employee.effectiveBeat()}  •  ${StaffType.safeValueOf(employee.staffType).shortLabel}  •  $statusTxt",
            MARGIN + 12f,
            y + 30f,
            labelPaint
        )
        y += 48f

        // Section 1: Identity & Service Dates
        drawSectionHeader("૧. કર્મચારીની ઓળખ અને નોકરીની વિગતો")
        drawKeyValueGrid(
            listOf(
                "બકલ / ID:" to employee.employeeCode.ifBlank { "-" },
                "મોબાઈલ નં.:" to employee.mobileNumber.ifBlank { "-" },
                "ખાતામાં જોડાયા:" to DateTimeHelper.displayDateOrDash(employee.joinDate),
                "બીટમાં જોડાયા:" to DateTimeHelper.displayDateOrDash(employee.currentBeatJoinDate.ifBlank { employee.joinDate }),
                "નિવૃત્તિ તારીખ:" to DateTimeHelper.displayDateOrDash(employee.retirementDate),
                "બ્લડ ગ્રુપ:" to employee.bloodGroup.ifBlank { "-" },
                "કુલ નોકરી સમય:" to DateTimeHelper.calculateServiceDurationGujarati(employee.joinDate),
                "નિવૃત્તિ બાકી:" to DateTimeHelper.calculateRetirementRemainingGujarati(employee.retirementDate),
                "ઇમરજન્સી નામ:" to employee.emergencyContactName.ifBlank { "-" },
                "ઇમરજન્સી ફોન:" to employee.emergencyContactPhone.ifBlank { "-" }
            )
        )

        // Section 2: Duties
        val dutyList = ForestCatalogs.parseDuties(employee.assignedDuty)
        if (dutyList.isNotEmpty()) {
            drawSectionHeader("૨. ફાળવેલ કામગીરી")
            val dutyText = dutyList.joinToString("  •  ")
            val dutyRect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 26f)
            canvas.drawRoundRect(dutyRect, 6f, 6f, cardFillPaint)
            canvas.drawRoundRect(dutyRect, 6f, 6f, borderPaint)
            canvas.drawText(dutyText.take(92), MARGIN + 10f, y + 16.5f, bodyPaint)
            y += 38f
        }

        // Section 3: Leave Balance (Permanent) OR Muster Summary (Temporary)
        if (isPermanent) {
            drawSectionHeader("૩. $currentYear રજાઓનો હિસાબ (વાર્ષિક મર્યાદા સામે વપરાયેલ / બાકી)")
            ensureSpace(56f)
            val boxes = listOf(
                Triple("CL (પરચુરણ)", "${yearlyLeaves.clDays} / $ANNUAL_CL_LIMIT", "બાકી: ${(ANNUAL_CL_LIMIT - yearlyLeaves.clDays).coerceAtLeast(0)}"),
                Triple("EL (અર્જિત)", "${yearlyLeaves.elDays} / $ANNUAL_EL_LIMIT", "બાકી: ${(ANNUAL_EL_LIMIT - yearlyLeaves.elDays).coerceAtLeast(0)}"),
                Triple("ML (મેડિકલ)", "${yearlyLeaves.mlDays} / $ANNUAL_ML_LIMIT", "બાકી: ${(ANNUAL_ML_LIMIT - yearlyLeaves.mlDays).coerceAtLeast(0)}")
            )
            val boxColors = listOf(
                Color.rgb(20, 69, 47),
                Color.rgb(30, 41, 59),
                Color.rgb(180, 138, 45)
            )
            val gap = 10f
            val boxW = (CONTENT_WIDTH - gap * 2) / 3f
            val boxH = 48f
            boxes.forEachIndexed { idx, (label, usedText, remText) ->
                val left = MARGIN + idx * (boxW + gap)
                val r = RectF(left, y, left + boxW, y + boxH)
                val c = boxColors[idx]
                canvas.drawRoundRect(r, 6f, 6f, Paint().apply {
                    color = Color.argb(26, Color.red(c), Color.green(c), Color.blue(c))
                })
                canvas.drawRoundRect(r, 6f, 6f, Paint().apply {
                    color = c; style = Paint.Style.STROKE; strokeWidth = 0.9f
                })
                val headP = TextPaint(labelPaint).apply { color = c; typeface = boldFont; textAlign = Paint.Align.CENTER }
                val bigP = TextPaint(valuePaint).apply { color = c; textSize = 12f; textAlign = Paint.Align.CENTER }
                val subP = TextPaint(labelPaint).apply { color = darkText; typeface = boldFont; textAlign = Paint.Align.CENTER }
                canvas.drawText(label, left + boxW / 2f, y + 13f, headP)
                canvas.drawText("વપરાયેલ: $usedText", left + boxW / 2f, y + 29f, bigP.apply { textSize = 10f })
                canvas.drawText(remText, left + boxW / 2f, y + 42f, subP)
            }
            y += boxH + 16f
        } else {
            drawSectionHeader("૩. માસિક મસ્ટર રોલ સારાંશ (${DateTimeHelper.gujaratiMonthLabel(selectedMonth)})")
            val daysTxt = monthStats.effectiveMusterDays.let {
                if (it % 1.0 == 0.0) it.toInt().toString() else String.format(Locale.US, "%.1f", it)
            }
            val wageStr = if (employee.dailyWageRate > 0.0) {
                "₹${String.format(Locale.US, "%.0f", employee.dailyWageRate)} / દિવસ"
            } else "નોંધાયેલ નથી"
            val billStr = if (employee.dailyWageRate > 0.0) {
                "₹${String.format(Locale.US, "%.0f", monthStats.estimatedWage(employee.dailyWageRate))}"
            } else "-"
            drawKeyValueGrid(
                listOf(
                    "હાજર દિવસો (P):" to "$daysTxt દિવસ",
                    "ગેરહાજર (A):" to "${monthStats.absentDays} દિવસ",
                    "દૈનિક વેતન દર:" to wageStr,
                    "અંદાજિત માસિક બિલ:" to billStr
                )
            )
        }

        // Section 4: Transfer / Service History
        drawSectionHeader("૪. બદલી અને નોકરી ઇતિહાસ (Transfer History)")
        if (transfers.isEmpty()) {
            ensureSpace(24f)
            canvas.drawText("હજી કોઈ બદલી કે સ્થિતિ ફેરફારની નોંધ નથી.", MARGIN + 6f, y + 12f, labelPaint)
            y += 24f
        } else {
            transfers.take(12).forEachIndexed { idx, line ->
                ensureSpace(20f)
                val rowRect = RectF(MARGIN, y, MARGIN + CONTENT_WIDTH, y + 17f)
                if (idx % 2 == 0) canvas.drawRect(rowRect, altRowPaint)
                canvas.drawRect(rowRect, borderPaint)
                canvas.drawText("• ${line.take(94)}", MARGIN + 8f, y + 11.8f, bodyPaint)
                y += 17f
            }
            y += 12f
        }

        // Section 5: Recent Attendance History Table (last 30 records)
        drawSectionHeader("૫. તાજેતરનો હાજરી ઇતિહાસ (છેલ્લી ${empAttendance.take(30).size} નોંધ)")
        val colDateW = 78f
        val colDutyW = CONTENT_WIDTH - colDateW - 122f
        val colStatusW = 122f
        val tblHeaderH = 20f
        val tblRowH = 18f

        fun drawAttTableHeader() {
            canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + tblHeaderH, bannerPaint)
            val thP = TextPaint(labelPaint).apply { color = Color.WHITE; typeface = boldFont }
            canvas.drawText("તારીખ", MARGIN + 8f, y + 13.5f, thP)
            canvas.drawText("ફાળવેલ કામગીરી", MARGIN + colDateW + 8f, y + 13.5f, thP)
            canvas.drawText("હાજરી સ્થિતિ", MARGIN + colDateW + colDutyW + 8f, y + 13.5f, thP)
            y += tblHeaderH
        }

        if (empAttendance.isEmpty()) {
            ensureSpace(24f)
            canvas.drawText("હજી કોઈ હાજરી નોંધાયેલ નથી.", MARGIN + 6f, y + 12f, labelPaint)
            y += 24f
        } else {
            ensureSpace(tblHeaderH + tblRowH)
            drawAttTableHeader()
            empAttendance.take(30).forEachIndexed { idx, rec ->
                if (y + tblRowH > PAGE_HEIGHT - 64f) {
                    pdf.finishPage(page)
                    pageNum++
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    drawHeader(canvas, isFirstPage = false)
                    drawAttTableHeader()
                }
                if (idx % 2 == 1) {
                    canvas.drawRect(MARGIN, y, MARGIN + CONTENT_WIDTH, y + tblRowH, altRowPaint)
                }
                canvas.drawRect(MARGIN, y, MARGIN + colDateW, y + tblRowH, borderPaint)
                canvas.drawRect(MARGIN + colDateW, y, MARGIN + colDateW + colDutyW, y + tblRowH, borderPaint)
                canvas.drawRect(MARGIN + colDateW + colDutyW, y, MARGIN + CONTENT_WIDTH, y + tblRowH, borderPaint)

                canvas.drawText(DateTimeHelper.formatDisplayDate(rec.date), MARGIN + 8f, y + 12.5f, bodyPaint)
                val dutyClean = ForestCatalogs.parseDuties(rec.dutyAllocation).joinToString(", ").ifBlank { "-" }
                canvas.drawText(dutyClean.take(54), MARGIN + colDateW + 8f, y + 12.5f, bodyPaint)

                val stColor = AttendanceStatus.badgeColorHex(rec.status).toInt()
                badgeTextPaint.color = stColor
                canvas.drawText(
                    AttendanceStatus.displayHistoryLabel(rec.status),
                    MARGIN + colDateW + colDutyW + colStatusW / 2f,
                    y + 12.5f,
                    badgeTextPaint
                )
                y += tblRowH
            }
        }

        // Signature block on final page
        val signLineY = (y + 38f).coerceAtLeast(PAGE_HEIGHT - 54f).coerceAtMost(PAGE_HEIGHT - 36f)
        val linePaint = Paint().apply { color = forestGreen; strokeWidth = 1f }
        canvas.drawLine(PAGE_WIDTH - MARGIN - 168f, signLineY, PAGE_WIDTH - MARGIN, signLineY, linePaint)
        canvas.drawText("વનપાલશ્રીની સહી", PAGE_WIDTH - MARGIN - 122f, signLineY + 14f, signPaint)
        canvas.drawText(
            "ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય  •  પાનું $pageNum",
            MARGIN,
            signLineY + 14f,
            labelPaint
        )

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }
}
