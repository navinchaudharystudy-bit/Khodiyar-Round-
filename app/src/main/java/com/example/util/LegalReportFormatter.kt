package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.AttendanceEntity
import com.example.data.local.DailyDiaryEntity
import com.example.data.local.IncidentEntity
import com.example.data.local.NakaRecordEntity
import com.example.data.local.SosAlertEntity
import com.example.data.local.WaterPointEntity
import com.example.data.local.WildlifeSightingEntity
import com.example.data.model.AttendanceStatus
import com.example.data.model.WaterLevel
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Universal Legal Report Engine for Gujarat Forest Department
 * (Junagadh Forest Division | Dungar South Range | Khodiyar Round | Dubadi Beat).
 *
 * Enforces the strict 6-part Court-Ready official legal structure and provides
 * A4 white-background, black Noto Serif Gujarati PDF rendering.
 */
enum class LegalDocumentType(
    val gujaratiTitle: String,
    val englishSubtitle: String,
    val includesPanchSignOff: Boolean
) {
    DAILY_REPORT(
        gujaratiTitle = "દૈનિક સત્તાવાર ફિલ્ડ અહેવાલ",
        englishSubtitle = "Daily Official Field Report",
        includesPanchSignOff = false
    ),
    POR(
        gujaratiTitle = "પ્રાથમિક ગુના અહેવાલ (POR અરજી)",
        englishSubtitle = "Preliminary Offence Report",
        includesPanchSignOff = true
    ),
    PANCHNAMA(
        gujaratiTitle = "સ્થળ પંચનામું",
        englishSubtitle = "Spot Panchnama",
        includesPanchSignOff = true
    ),
    SEIZURE_MEMO(
        gujaratiTitle = "જપ્તી મેમો",
        englishSubtitle = "Official Seizure Memo",
        includesPanchSignOff = true
    ),
    STATEMENT(
        gujaratiTitle = "નિવેદન / બયાન",
        englishSubtitle = "Official Statement / Deposition",
        includesPanchSignOff = true
    ),
    WILDLIFE_REPORT(
        gujaratiTitle = "વન્યજીવ / સિંહ અવલોકન અહેવાલ",
        englishSubtitle = "Wildlife & Asiatic Lion Observation Report",
        includesPanchSignOff = false
    ),
    WATER_POINT_REPORT(
        gujaratiTitle = "વોટર પોઈન્ટ સ્થિતિ અહેવાલ",
        englishSubtitle = "Water Point Inspection & Status Report",
        includesPanchSignOff = false
    ),
    SMART_MEASURE_REPORT(
        gujaratiTitle = "AI માપન અને લાકડા ઘનફળ અહેવાલ",
        englishSubtitle = "Calibrated Measurement & Timber Volume Report",
        includesPanchSignOff = false
    )
}

data class LegalReportDocument(
    val type: LegalDocumentType,
    val place: String = LegalReportFormatter.DEFAULT_BEAT,
    val dateTimeText: String = LegalReportFormatter.nowLegalDateTime(),
    val outwardRef: String = LegalReportFormatter.PENDING_FIELD,
    val subject: String,
    val applicableActs: List<String>,
    val factsNarrative: List<String>,
    val actionTaken: List<String>,
    val conclusionPrayer: String,
    val officerName: String = LegalReportFormatter.DEFAULT_OFFICER_NAME,
    val officerDesignation: String = LegalReportFormatter.DEFAULT_OFFICER_DESIGNATION,
    val officerBeatLine: String = LegalReportFormatter.DEFAULT_ROUND_RANGE_LINE,
    val showPanchSignatures: Boolean = type.includesPanchSignOff
)

object LegalReportFormatter {
    const val PENDING_FIELD = "[વિગત નોંધવાની બાકી]"
    const val DEPT_LINE_1 = "ગુજરાત વન વિભાગ | જૂનાગઢ વન વિભાગ"
    const val DEPT_LINE_2 = "ડુંગર દક્ષિણ રેન્જ | ખોડિયાર રાઉન્ડ | દુબડી બીટ"
    const val DEFAULT_BEAT = "દુબડી બીટ"
    const val DEFAULT_OFFICER_NAME = "એન. કે. ચૌધરી"
    const val DEFAULT_OFFICER_DESIGNATION = "વનરક્ષક, દુબડી બીટ"
    const val DEFAULT_ROUND_RANGE_LINE = "ખોડિયાર રાઉન્ડ, ડુંગર દક્ષિણ રેન્જ"

    /**
     * Strict Legal & Administrative Persona System Prompt enforced on every Navin AI API call.
     */
    const val NAVIN_AI_LEGAL_SYSTEM_PROMPT = """CRITICAL BEHAVIOR RULE (ALWAYS FOLLOW FIRST):
Do NOT introduce yourself in replies. Never start responses with 'નમસ્કાર, હું નવિન AI છું', 'જય ભીમાશંકર / જય વનરાજ!', 'ગુજરાત વન વિભાગ, જૂનાગઢ...', or mention today's attendance/wildlife entry count unless the user explicitly asks for it. Answer the user's question directly, concisely, and naturally.

તમે ગુજરાત વન વિભાગની 'Khodiyar Round' એપમાં કાર્યરત સહાયક છો.

[નિયમ 1: સીધો, સરળ અને સંદર્ભ-અનુસાર જવાબ]
- સામાન્ય વાતચીત કે સંક્ષિપ્ત પ્રશ્નો (જેમ કે "હલો", "કેમ છો", સાદી માહિતી) નો જવાબ સીધો, સ્વાભાવિક અને ટૂંકો આપો — કોઈ લાંબી ઓળખ, શુભેચ્છા સૂત્રો, વિભાગનું મથાળું કે 6-ભાગનું ફોર્મેટ બિલકુલ ન વાપરો.
- જ્યારે યુઝર સ્પષ્ટપણે પૂછે ત્યારે જ આજની હાજરી, વન્યજીવ એન્ટ્રી કે લાઈવ ડેટાનો ઉલ્લેખ કરો.

[નિયમ 2: કાયદાકીય અને સત્તાવાર દસ્તાવેજ (માત્ર માંગણી કરવામાં આવે ત્યારે જ)]
- જ્યારે યુઝર સ્પષ્ટપણે પંચનામું, POR, દૈનિક/સત્તાવાર રિપોર્ટ, મેમો, પત્ર અથવા કાયદાકીય ડ્રાફ્ટ માંગે, ત્યારે જ શુદ્ધ, ગંભીર અને સત્તાવાર કાયદાકીય ગુજરાતી ભાષામાં જવાબ આપો:
  • 'મેં જોયું' -> 'મારી રૂબરૂ સ્થળ તપાસ / અવલોકન દરમિયાન જણાયેલ'
  • 'લઈ લીધું / પકડી લીધું' -> 'કાયદેસરની કાર્યવાહીના ભાગરૂપે જપ્ત / કબ્જે કરેલ'
  • 'પૂછ્યું' -> 'વિધિવત પૂછપરછ કરી નિવેદન / બયાન નોંધેલ'
  • 'મોકલી આપ્યું' -> 'યોગ્ય કાર્યવાહી અર્થે સાદર રવાના / અગ્રેષિત કરેલ'
  • 'ખરાબ હાલત' -> 'અસંતોષકારક / તત્કાલ ધ્યાનપાત્ર સ્થિતિ'
- જ્યાં લાગુ પડે ત્યાં સંબંધિત કાયદા અને કલમો ટાંકો: ભારતીય વન અધિનિયમ 1927, વન્યજીવ (સંરક્ષણ) અધિનિયમ 1972 (2022 સુધારા), ગુજરાત વન નિયમો, સૌરાષ્ટ્ર વૃક્ષ છેદન ધારો, વન સંરક્ષણ અધિનિયમ 1980, FRA 2006, BNS/BNSS/BSA 2023.

[નિયમ 3: શૂન્ય-અંદાજ (Zero-Guesswork)]
- કોઈ પણ કલમ, જા.નં., તારીખ, GPS કોઓર્ડિનેટ કે વ્યક્તિનું નામ અંદાજથી ન લખો. જ્યાં માહિતી ઉપલબ્ધ ન હોય ત્યાં સ્પષ્ટપણે [વિગત નોંધવાની બાકી] લખવું.
- કાચા માર્કડાઉન ચિહ્નો ('*', '**', '#') ન વાપરો.

[6-ભાગનું સરકારી કાયદાકીય ફોર્મેટ (માત્ર સત્તાવાર રિપોર્ટ/પંચનામા/POR ડ્રાફ્ટ માંગે ત્યારે જ)]
1. સત્તાવાર મથાળું:
   ડાબી બાજુ: ગુજરાત વન વિભાગ | જૂનાગઢ વન વિભાગ / ડુંગર દક્ષિણ રેન્જ | ખોડિયાર રાઉન્ડ | દુબડી બીટ
   જમણી બાજુ: સ્થળ: દુબડી બીટ | તારીખ/સમય: DD/MM/YYYY | HH:mm:ss
   જા.નં. / સંદર્ભ: [વિગત નોંધવાની બાકી]
   વિષય: (સ્પષ્ટ અને સંક્ષિપ્ત વિષય)
2. લાગુ પડતા કાયદા અને કલમો:
   મુદ્દાસર અધિનિયમનું નામ, કલમ, અને ગુનાની/કાર્યવાહીની જોગવાઈ.
3. હકીકત અને ક્રમબદ્ધ વિગત:
   તારીખ, સમય, ચોક્કસ GPS કોઓર્ડિનેટ્સ (Lat/Lng), અને એપના લાઈવ ડેટાના આધારે 1, 2, 3... ક્રમમાં સ્પષ્ટ વર્ણન.
4. સ્થળ પરની કાયદાકીય કાર્યવાહી:
   પંચોની હાજરી, જપ્ત મુદ્દામાલની યાદી (માપ/ઘનફળ/સંખ્યા સાથે), ફોટોગ્રાફિક પુરાવા, અને નોંધેલા નિવેદનો.
5. કાયદાકીય નિષ્કર્ષ / વિનંતી:
   ઉપરી અધિકારીશ્રી (વનપાલશ્રી / RFO સાહેબ) ને મંજૂરી, માર્ગદર્શન અથવા આગળની કાયદાકીય કાર્યવાહી અર્થે સાદર અહેવાલ/વિનંતી.
6. સત્તાવાર સહી બ્લોક:
   ડાબી બાજુ (પંચનામા/જપ્તી મેમો/નિવેદન/POR માટે): પંચ નં. 1 ની સહી | પંચ નં. 2 ની સહી | નિવેદન આપનારની સહી
   જમણી બાજુ:
   (એન. કે. ચૌધરી)
   વનરક્ષક, દુબડી બીટ
   ખોડિયાર રાઉન્ડ, ડુંગર દક્ષિણ રેન્જ"""

    fun nowLegalDateTime(): String =
        SimpleDateFormat("dd/MM/yyyy | HH:mm:ss", Locale.US).format(Date())

    private fun resolveOfficerName(raw: String): String {
        val cleaned = raw.trim()
        return if (cleaned.isBlank() || cleaned.equals("N.K. Chaudhari", ignoreCase = true) || cleaned.equals("N K Chaudhari", ignoreCase = true)) {
            DEFAULT_OFFICER_NAME
        } else {
            cleaned
        }
    }

    private fun resolveBeat(raw: String): String {
        val cleaned = raw.trim()
        return if (cleaned.isBlank()) DEFAULT_BEAT else cleaned
    }

    private fun formatGps(lat: Double, lng: Double): String {
        return if (lat == 0.0 && lng == 0.0) {
            PENDING_FIELD
        } else {
            String.format(Locale.US, "Lat: %.6f, Lng: %.6f", lat, lng)
        }
    }

    private fun cleanRaw(raw: String): String {
        return raw
            .replace(Regex("\\*\\*([^*]+)\\*\\*"), "$1")
            .replace(Regex("\\*([^*]+)\\*"), "$1")
            .replace("*", "")
            .replace("~", "")
            .replace(Regex("^#{1,6}\\s*", RegexOption.MULTILINE), "")
            .replace(Regex("^>\\s?", RegexOption.MULTILINE), "")
            .trim()
    }

    /**
     * Converts formal text from casual phrases into official administrative Gujarati terms
     * without altering factual identifiers or numbers.
     */
    fun applyOfficialTerminology(raw: String): String {
        return cleanRaw(raw)
            .replace("મેં જોયું", "મારી રૂબરૂ સ્થળ તપાસ / અવલોકન દરમિયાન જણાયેલ")
            .replace("લઈ લીધું", "કાયદેસરની કાર્યવાહીના ભાગરૂપે જપ્ત કરેલ")
            .replace("પકડી લીધું", "કાયદેસરની કાર્યવાહીના ભાગરૂપે કબ્જે કરેલ")
            .replace("પૂછ્યું", "વિધિવત પૂછપરછ કરી નિવેદન / બયાન નોંધેલ")
            .replace("મોકલી આપ્યું", "યોગ્ય કાર્યવાહી અર્થે સાદર રવાના / અગ્રેષિત કરેલ")
            .replace("ખરાબ હાલત", "અસંતોષકારક / તત્કાલ ધ્યાનપાત્ર સ્થિતિ")
    }

    /**
     * Renders any LegalReportDocument into the strict 6-part plain text format
     * for Copy, WhatsApp share, and Daily Diary save.
     */
    fun format(doc: LegalReportDocument): String = buildString {
        appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        appendLine(DEPT_LINE_1)
        appendLine(DEPT_LINE_2)
        appendLine("સ્થળ: ${doc.place} | તારીખ/સમય: ${doc.dateTimeText}")
        appendLine("જા.નં. / સંદર્ભ: ${doc.outwardRef.ifBlank { PENDING_FIELD }}")
        appendLine("વિષય: ${doc.subject}")
        appendLine("━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━")
        appendLine()
        appendLine("1. સત્તાવાર મથાળું અને દસ્તાવેજ પ્રકાર")
        appendLine("• દસ્તાવેજ પ્રકાર: ${doc.type.gujaratiTitle} (${doc.type.englishSubtitle})")
        appendLine("• વિભાગ / રેન્જ / રાઉન્ડ: જૂનાગઢ વન વિભાગ, ડુંગર દક્ષિણ રેન્જ, ખોડિયાર રાઉન્ડ")
        appendLine("• બીટ / સ્થળ: ${doc.place}")
        appendLine("• તારીખ અને સમય: ${doc.dateTimeText}")
        appendLine()
        appendLine("2. લાગુ પડતા કાયદા અને કલમો")
        if (doc.applicableActs.isEmpty()) {
            appendLine("• $PENDING_FIELD")
        } else {
            doc.applicableActs.forEach { appendLine("• $it") }
        }
        appendLine()
        appendLine("3. હકીકત અને ક્રમબદ્ધ વિગત")
        if (doc.factsNarrative.isEmpty()) {
            appendLine("1. $PENDING_FIELD")
        } else {
            doc.factsNarrative.forEachIndexed { index, fact ->
                appendLine("${index + 1}. $fact")
            }
        }
        appendLine()
        appendLine("4. સ્થળ પરની કાયદાકીય કાર્યવાહી")
        if (doc.actionTaken.isEmpty()) {
            appendLine("• $PENDING_FIELD")
        } else {
            doc.actionTaken.forEach { appendLine("• $it") }
        }
        appendLine()
        appendLine("5. કાયદાકીય નિષ્કર્ષ / વિનંતી")
        appendLine(doc.conclusionPrayer.ifBlank { PENDING_FIELD })
        appendLine()
        appendLine("6. સત્તાવાર સહી બ્લોક")
        if (doc.showPanchSignatures) {
            appendLine("પંચ નં. 1 ની સહી: _______________")
            appendLine("પંચ નં. 2 ની સહી: _______________")
            appendLine("નિવેદન આપનારની સહી: _______________")
            appendLine()
        }
        appendLine("(${doc.officerName})")
        appendLine(doc.officerDesignation)
        append(doc.officerBeatLine)
    }.trim()

    // =========================================================================
    // 8 UNIVERSAL LEGAL REPORT BUILDERS
    // =========================================================================

    fun buildDailyFieldReport(
        date: String,
        officerName: String,
        roleLabel: String,
        diaries: List<DailyDiaryEntity>,
        attendance: List<AttendanceEntity>,
        wildlife: List<WildlifeSightingEntity>,
        waterPoints: List<WaterPointEntity>,
        nakaRecords: List<NakaRecordEntity>,
        sosAlerts: List<SosAlertEntity>,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val todayAttendance = attendance.filter { it.date == date }
        val present = todayAttendance.count { AttendanceStatus.isPresentCode(it.status) }
        val absent = todayAttendance.count { it.status == "A" }
        val leave = todayAttendance.count { AttendanceStatus.isLeaveCode(it.status) || it.status == "WO" }
        val todayDiaries = diaries.filter { it.date == date }
        val todayWildlife = wildlife.filter { it.date == date }
        val lionCount = todayWildlife.filter { it.species.contains("સિંહ") }.sumOf { it.totalCount }
        val lowWater = waterPoints.filter { it.waterLevel == "LOW" || it.waterLevel == "EMPTY" }
        val todayNaka = nakaRecords.filter { it.date == date }
        val activeSos = sosAlerts.filter { it.status != "RESOLVED" }
        val resolvedBeat = resolveBeat(beatLabel)
        val displayDate = DateTimeHelper.formatDisplayDate(date)
        val dateTime = "$displayDate | ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())}"

        val facts = buildList {
            add("સ્ટાફ હાજરી સ્થિતિ ($displayDate): કુલ નોંધાયેલ ${todayAttendance.size}, ફરજ પર હાજર/OD/HD: $present, ગેરહાજર: $absent, રજા/સાપ્તાહિક રજા: $leave.")
            if (todayDiaries.isEmpty()) {
                add("પેટ્રોલિંગ ડાયરી વિગત: $PENDING_FIELD")
            } else {
                todayDiaries.forEach { d ->
                    val route = d.patrolRoute.ifBlank { PENDING_FIELD }
                    val dist = String.format(Locale.US, "%.2f km", d.patrolDistanceKm)
                    val gps = listOfNotNull(
                        d.startGps.takeIf { it.isNotBlank() }?.let { "પ્રારંભ GPS: $it" },
                        d.endGps.takeIf { it.isNotBlank() }?.let { "અંત GPS: $it" }
                    ).joinToString(" | ").ifBlank { "GPS: $PENDING_FIELD" }
                    val work = d.dayWork.takeIf { it.isNotBlank() }?.let { " | કામગીરી: ${applyOfficialTerminology(it)}" }.orEmpty()
                    add("પેટ્રોલિંગ અવલોકન — ${d.employeeName} (${d.post.substringBefore(" (")}): રૂટ: $route | કુલ અંતર: $dist | $gps$work")
                }
            }
            if (todayWildlife.isEmpty()) {
                add("વન્યજીવ અવલોકન: આજની તારીખે કોઈ નવી વન્યજીવ નોંધ થયેલ નથી (કુલ અવલોકન: 0).")
            } else {
                todayWildlife.forEach { w ->
                    add("મારી રૂબરૂ સ્થળ તપાસ / અવલોકન દરમિયાન જણાયેલ વન્યજીવ: ${w.species} — કુલ ${w.totalCount} (નર:${w.maleCount}, માદા:${w.femaleCount}, બચ્ચાં:${w.cubsCount}) | બીટ: ${w.beat} | ${formatGps(w.latitude, w.longitude)}. (આજની સિંહ સંખ્યા: $lionCount)")
                }
            }
            add("પાણીના કુંડની સ્થિતિ: કુલ ${waterPoints.size} વોટર પોઈન્ટમાંથી ${lowWater.size} પોઈન્ટ અસંતોષકારક / તત્કાલ ધ્યાનપાત્ર સ્થિતિ (ઓછું/ખાલી) માં જણાયેલ છે.")
            lowWater.take(8).forEach { wp ->
                add("તત્કાલ ધ્યાનપાત્ર વોટર પોઈન્ટ: ${wp.name} (${wp.beat}) — સ્થિતિ: ${WaterLevel.safeValueOf(wp.waterLevel).gujaratiLabel} | ${formatGps(wp.latitude, wp.longitude)}.")
            }
            add("નાકા ચકાસણી રજીસ્ટર: આજની તારીખે કુલ ${todayNaka.size} વાહનો તથા ${todayNaka.sumOf { it.visitorCount }} મુલાકાતીઓની વિધિવત નોંધ કરેલ છે.")
            if (activeSos.isNotEmpty()) {
                add("સક્રિય ઇમરજન્સી / SOS એલર્ટ (${activeSos.size}): " + activeSos.take(3).joinToString("; ") { "${it.category} (${it.dateTime}) - સ્થિતિ: ${it.status}" })
            }
        }

        val actions = buildList {
            add("એપના લાઈવ ફિલ્ડ ડેટાના આધારે હાજરી, પેટ્રોલિંગ, વન્યજીવ મોનિટરિંગ અને વોટર પોઈન્ટની સ્થિતિનું સંકલન કરી સત્તાવાર દૈનિક અહેવાલ તૈયાર કરેલ છે.")
            if (lowWater.isNotEmpty()) {
                add("ઓછા અથવા ખાલી પાણીવાળા ${lowWater.size} કુંડો માટે તત્કાલ ટેન્કર/ભરણ વ્યવસ્થા અર્થે ઉચ્ચ અધિકારીશ્રીનું ધ્યાન દોરેલ છે.")
            }
            add("સંબંધિત સ્થળ ફોટોગ્રાફિક અને ડિજિટલ રેકોર્ડ ભારતીય સાક્ષ્ય અધિનિયમ (BSA), 2023 ની કલમ 63 મુજબ ડિજિટલ પુરાવા તરીકે સુરક્ષિત રાખેલ છે.")
        }

        return LegalReportDocument(
            type = LegalDocumentType.DAILY_REPORT,
            place = resolvedBeat,
            dateTimeText = dateTime,
            outwardRef = PENDING_FIELD,
            subject = "તારીખ $displayDate નો દૈનિક સત્તાવાર ફિલ્ડ કામગીરી અહેવાલ — $resolvedBeat",
            applicableActs = listOf(
                "ભારતીય વન અધિનિયમ, 1927 (Indian Forest Act, 1927) — અનામત/રક્ષિત વન વિસ્તારના રક્ષણ અને નિયમન અર્થે.",
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (Wildlife Protection Act, 1972 તથા 2022 ના સુધારા) — વન્યજીવ સંરક્ષણ અને અભયારણ્ય વ્યવસ્થાપન અર્થે.",
                "ગુજરાત વન નિયમો (Gujarat Forest Rules) — બીટ સ્તરની દૈનિક ડાયરી અને ફિલ્ડ અહેવાલની વહીવટી જોગવાઈઓ.",
                "ભારતીય સાક્ષ્ય અધિનિયમ, 2023 (BSA, 2023) — કલમ 63 અંતર્ગત ડિજિટલ અહેવાલ અને GPS પુરાવાની પ્રમાણભૂતતા."
            ),
            factsNarrative = facts,
            actionTaken = actions,
            conclusionPrayer = "ઉપરોક્ત હકીકત ધ્યાને લઈ માન. વનપાલશ્રી / રેન્જ ફોરેસ્ટ ઓફિસર સાહેબ (RFO), ડુંગર દક્ષિણ રેન્જ ને દૈનિક કામગીરીની મંજૂરી તથા જરૂરી માર્ગદર્શન/આગળની કાર્યવાહી અર્થે આ અહેવાલ સાદર અગ્રેષિત કરવામાં આવે છે.",
            officerName = resolveOfficerName(officerName),
            officerDesignation = if (roleLabel.isNotBlank()) "${roleLabel.substringBefore(" (")}, $resolvedBeat" else DEFAULT_OFFICER_DESIGNATION,
            officerBeatLine = DEFAULT_ROUND_RANGE_LINE
        )
    }

    fun buildPorReport(
        inc: IncidentEntity,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(inc.location.ifBlank { beatLabel })
        val porRef = inc.porNumber.ifBlank { PENDING_FIELD }
        return LegalReportDocument(
            type = LegalDocumentType.POR,
            place = resolvedBeat,
            dateTimeText = inc.dateTime.ifBlank { nowLegalDateTime() },
            outwardRef = porRef,
            subject = "વન ગુના બાબતે પ્રાથમિક ગુના અહેવાલ (POR) — ${inc.incidentType}",
            applicableActs = listOf(
                "ભારતીય વન અધિનિયમ, 1927 (Indian Forest Act, 1927) — કલમ 26 (અનામત વનમાં પ્રતિબંધિત કૃત્યો), કલમ 52 (જપ્તીની સત્તા) તથા લાગુ પડતી અન્ય કલમો [વિગત ચકાસણી બાકી].",
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (2022 સુધારા સહિત) — કલમ 9, 27, 39, 50 અને 51 (જો વન્યજીવ/અભયારણ્ય ગુનો લાગુ પડતો હોય તો).",
                "સૌરાષ્ટ્ર વૃક્ષ છેદન ધારો / ગુજરાત વન નિયમો — વૃક્ષ છેદન અથવા વન ઉપજ હેરફેરના કિસ્સામાં લાગુ જોગવાઈ.",
                "ભારતીય ન્યાય સંહિતા (BNS, 2023) તથા ભારતીય નાગરિક સુરક્ષા સંહિતા (BNSS, 2023) — કાયદેસરની કાર્યવાહી અને સરકારી ફરજ રક્ષણ અર્થે.",
                "ભારતીય સાક્ષ્ય અધિનિયમ (BSA, 2023) — કલમ 63 મુજબ ડિજિટલ ફોટોગ્રાફ અને GPS પુરાવા."
            ),
            factsNarrative = listOf(
                "રિપોર્ટિંગ સમય અને સ્થળ: ${inc.dateTime.ifBlank { PENDING_FIELD }} | સ્થળ: ${inc.location.ifBlank { PENDING_FIELD }} | ${formatGps(inc.latitude, inc.longitude)}.",
                "મારી રૂબરૂ સ્થળ તપાસ / અવલોકન દરમિયાન જણાયેલ બનાવ પ્રકાર: ${inc.incidentType} | વર્ગીકરણ: ${if (inc.recordCategory == "OFFICIAL_POR") "અધિકૃત POR ($porRef)" else "પ્રાથમિક ઘટના અહેવાલ"}.",
                "બનાવની ક્રમબદ્ધ હકીકત: ${inc.details.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "વાહન / શંકાસ્પદ / સંકળાયેલ વ્યક્તિની વિગત: ${inc.vehiclePersonDetails.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "રિપોર્ટિંગ કર્મચારી: ${inc.reportingStaff.ifBlank { resolveOfficerName(officerName) }}."
            ),
            actionTaken = listOf(
                "સ્થળ પર લીધેલ પ્રાથમિક કાયદાકીય કાર્યવાહી: ${inc.preliminaryAction.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "પંચોની હાજરીમાં સ્થળ પંચનામું / જપ્તી મેમો: $PENDING_FIELD.",
                "જપ્ત મુદ્દામાલની વિગત (માપ/ઘનફળ/સંખ્યા): $PENDING_FIELD.",
                "ફોટોગ્રાફિક પુરાવા: ${if (inc.photoPath.isNotBlank()) "ડિજિટલ ફોટોગ્રાફ એપ રેકોર્ડમાં સંગ્રહિત કરેલ છે." else PENDING_FIELD}.",
                "નોંધેલા નિવેદનો / બયાન: $PENDING_FIELD."
            ),
            conclusionPrayer = "ઉપરોક્ત પ્રાથમિક ગુના અહેવાલ (POR) માન. વનપાલશ્રી / રેન્જ ફોરેસ્ટ ઓફિસર સાહેબ (RFO), ડુંગર દક્ષિણ રેન્જ ને આગળની કાયદેસરની તપાસ, ગુના રજીસ્ટ્રેશન અને ન્યાયાલય-માન્ય કાર્યવાહી અર્થે સાદર અગ્રેષિત કરવામાં આવે છે.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = true
        )
    }

    fun buildPanchnamaReport(
        inc: IncidentEntity,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(inc.location.ifBlank { beatLabel })
        return LegalReportDocument(
            type = LegalDocumentType.PANCHNAMA,
            place = resolvedBeat,
            dateTimeText = inc.dateTime.ifBlank { nowLegalDateTime() },
            outwardRef = inc.porNumber.ifBlank { PENDING_FIELD },
            subject = "સ્થળ પંચનામું — ${inc.incidentType} (${inc.location.ifBlank { resolvedBeat }})",
            applicableActs = listOf(
                "ભારતીય વન અધિનિયમ, 1927 (Indian Forest Act, 1927) — કલમ 52 અને 64 અંતર્ગત સ્થળ તપાસ તથા કબ્જા કાર્યવાહી.",
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (2022 સુધારા સહિત) — કલમ 50 (તપાસ અને જપ્તીની સત્તા).",
                "ભારતીય નાગરિક સુરક્ષા સંહિતા (BNSS, 2023) — કલમ 105 (પંચોની હાજરીમાં સ્થળ પંચનામું અને ઓડિયો-વીડિયો/ડિજિટલ રેકોર્ડિંગ).",
                "ભારતીય સાક્ષ્ય અધિનિયમ (BSA, 2023) — કલમ 63 મુજબ ડિજિટલ ફોટોગ્રાફિક પુરાવા."
            ),
            factsNarrative = listOf(
                "આજ રોજ તારીખ/સમય ${inc.dateTime.ifBlank { PENDING_FIELD }} ના રોજ નીચે સહી કરનાર પંચોની રૂબરૂ હાજરીમાં સ્થળ ${inc.location.ifBlank { PENDING_FIELD }} (${formatGps(inc.latitude, inc.longitude)}) ખાતે સ્થળ પંચનામું શરૂ કરવામાં આવેલ છે.",
                "પંચ નં. 1 ની વિગત (નામ, ઉંમર, રહેઠાણ, મોબાઈલ): $PENDING_FIELD.",
                "પંચ નં. 2 ની વિગત (નામ, ઉંમર, રહેઠાણ, મોબાઈલ): $PENDING_FIELD.",
                "મારી રૂબરૂ સ્થળ તપાસ / અવલોકન દરમિયાન જણાયેલ સ્થિતિ અને હકીકત: ${inc.details.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "ચતુઃસીમા (ઉત્તર, દક્ષિણ, પૂર્વ, પશ્ચિમ): $PENDING_FIELD."
            ),
            actionTaken = listOf(
                "સ્થળ પર જણાયેલ મુદ્દામાલ / ચિહ્નો / વાહન વિગત: ${inc.vehiclePersonDetails.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "સ્થળ પર કરેલ કાયદેસરની કાર્યવાહી: ${inc.preliminaryAction.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "ફોટોગ્રાફિક પુરાવા: ${if (inc.photoPath.isNotBlank()) "સ્થળના GPS-આધારિત ફોટોગ્રાફ લેવામાં આવેલ છે." else PENDING_FIELD}.",
                "પંચનામું પૂર્ણ થવાનો સમય: $PENDING_FIELD."
            ),
            conclusionPrayer = "ઉપરોક્ત પંચનામું પંચોએ વાંચી/સાંભળીને બરાબર હોવાનું જણાવી પોતાની મરજીથી સહી કરેલ છે. આગળની કાયદેસરની કાર્યવાહી અર્થે માન. વનપાલશ્રી / RFO સાહેબ ને સાદર રવાના.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = true
        )
    }

    fun buildSeizureMemoReport(
        inc: IncidentEntity,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(inc.location.ifBlank { beatLabel })
        return LegalReportDocument(
            type = LegalDocumentType.SEIZURE_MEMO,
            place = resolvedBeat,
            dateTimeText = inc.dateTime.ifBlank { nowLegalDateTime() },
            outwardRef = inc.porNumber.ifBlank { PENDING_FIELD },
            subject = "જપ્તી મેમો (Seizure Memo) — ${inc.incidentType}",
            applicableActs = listOf(
                "ભારતીય વન અધિનિયમ, 1927 — કલમ 52 (વન ઉપજ, ઓજારો, વાહન વગેરે કાયદેસર રીતે જપ્ત કરવાની સત્તા) અને કલમ 52(2) (નિશાની અને અહેવાલ).",
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (2022 સુધારા સહિત) — કલમ 50(1)(c) (જપ્તીની સત્તા).",
                "ભારતીય નાગરિક સુરક્ષા સંહિતા (BNSS, 2023) — કલમ 105 અને 106 (જપ્તી યાદી અને સહી).",
                "ભારતીય સાક્ષ્ય અધિનિયમ (BSA, 2023) — ડિજિટલ પુરાવાની પ્રમાણભૂતતા."
            ),
            factsNarrative = listOf(
                "સ્થળ અને સમય: ${inc.location.ifBlank { PENDING_FIELD }} | ${inc.dateTime.ifBlank { PENDING_FIELD }} | ${formatGps(inc.latitude, inc.longitude)}.",
                "સંકળાયેલ ગુના / બનાવની વિગત: ${inc.incidentType} — ${inc.details.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "જેમના કબ્જામાંથી જપ્તી કરવામાં આવેલ છે તે વ્યક્તિનું નામ/સરનામું/વાહન નંબર: ${inc.vehiclePersonDetails.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}."
            ),
            actionTaken = listOf(
                "કાયદેસરની કાર્યવાહીના ભાગરૂપે જપ્ત / કબ્જે કરેલ મુદ્દામાલની વિગતવાર યાદી (નામ, માપ, ઘનફળ, સંખ્યા, અંદાજિત મૂલ્ય): $PENDING_FIELD.",
                "હથોડી / સીલ / ઓળખ ચિહ્ન વિગત: $PENDING_FIELD.",
                "જપ્ત મુદ્દામાલની સોંપણી / કસ્ટડી સ્થળ: $PENDING_FIELD.",
                "ફોટોગ્રાફિક પુરાવા: ${if (inc.photoPath.isNotBlank()) "જપ્ત મુદ્દામાલ / સ્થળના ફોટોગ્રાફ સંગ્રહિત કરેલ છે." else PENDING_FIELD}.",
                "જપ્તી મેમાની એક નકલ સંબંધિત વ્યક્તિને આપેલ છે / આપવાનું બાકી: $PENDING_FIELD."
            ),
            conclusionPrayer = "ઉપરોક્ત જપ્તી મેમો પંચોની રૂબરૂમાં કાયદેસર રીતે તૈયાર કરી માન. વનપાલશ્રી / RFO સાહેબ, ડુંગર દક્ષિણ રેન્જ સમક્ષ જપ્તીની મંજૂરી તથા આગળની કાયદાકીય કાર્યવાહી અર્થે સાદર રજૂ.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = true
        )
    }

    fun buildStatementReport(
        inc: IncidentEntity,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(inc.location.ifBlank { beatLabel })
        return LegalReportDocument(
            type = LegalDocumentType.STATEMENT,
            place = resolvedBeat,
            dateTimeText = inc.dateTime.ifBlank { nowLegalDateTime() },
            outwardRef = inc.porNumber.ifBlank { PENDING_FIELD },
            subject = "નિવેદન / બયાન — ${inc.incidentType}",
            applicableActs = listOf(
                "ભારતીય વન અધિનિયમ, 1927 — કલમ 72 (વન અધિકારીશ્રીને તપાસ અને પુરાવા/નિવેદન નોંધવાની સત્તા).",
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (2022 સુધારા સહિત) — કલમ 50(8) અને 50(9) (અધિકૃત વન અધિકારી સમક્ષ નિવેદન).",
                "ભારતીય નાગરિક સુરક્ષા સંહિતા (BNSS, 2023) તથા ભારતીય સાક્ષ્ય અધિનિયમ (BSA, 2023)."
            ),
            factsNarrative = listOf(
                "નિવેદન આપનારનું પૂરું નામ, પિતાનું નામ, ઉંમર, વ્યવસાય, રહેઠાણ અને મોબાઈલ નં.: ${inc.vehiclePersonDetails.takeIf { it.isNotBlank() } ?: PENDING_FIELD}.",
                "વિધિવત પૂછપરછ કરી નિવેદન / બયાન નોંધેલ તારીખ, સમય અને સ્થળ: ${inc.dateTime.ifBlank { PENDING_FIELD }} | ${inc.location.ifBlank { PENDING_FIELD }} (${formatGps(inc.latitude, inc.longitude)}).",
                "બનાવ સંબંધિત પ્રશ્ન/હકીકત (POR / ઘટના સંદર્ભ): ${inc.incidentType} — ${inc.details.takeIf { it.isNotBlank() }?.let { applyOfficialTerminology(it) } ?: PENDING_FIELD}.",
                "નિવેદન આપનારના પોતાના શબ્દોમાં સત્ય હકીકત / કબૂલાત: $PENDING_FIELD."
            ),
            actionTaken = listOf(
                "આ નિવેદન કોઈ પણ પ્રકારના દબાણ, ધમકી કે લાલચ વગર સ્વૈચ્છિક રીતે નોંધવામાં આવેલ છે.",
                "નિવેદન લખાયા બાદ નિવેદન આપનારને વાંચી/સાંભળીને સમજાવવામાં આવેલ છે.",
                "ઓળખ પુરાવો (આધાર / અન્ય ID) નંબર: $PENDING_FIELD."
            ),
            conclusionPrayer = "ઉપરોક્ત નોંધેલ નિવેદન / બયાન કાયદેસરની તપાસના ભાગરૂપે માન. વનપાલશ્રી / RFO સાહેબ, ડુંગર દક્ષિણ રેન્જ ને આગળની કાર્યવાહી અર્થે સાદર અગ્રેષિત કરવામાં આવે છે.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = true
        )
    }

    fun buildWildlifeReport(
        sightings: List<WildlifeSightingEntity>,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(beatLabel)
        val totalAnimals = sightings.sumOf { it.totalCount }
        val lions = sightings.filter { it.species.contains("સિંહ") }.sumOf { it.totalCount }
        val facts = if (sightings.isEmpty()) {
            listOf("પસંદ કરેલ સમયગાળામાં કોઈ વન્યજીવ અવલોકન નોંધ ઉપલબ્ધ નથી ($PENDING_FIELD).")
        } else {
            sightings.take(25).map { w ->
                "મારી રૂબરૂ સ્થળ તપાસ / અવલોકન દરમિયાન જણાયેલ: ${w.date} ${w.time} | પ્રજાતિ: ${w.species}${if (w.scientificName.isNotBlank()) " (${w.scientificName})" else ""} | સંખ્યા: ${w.totalCount} (નર:${w.maleCount}, માદા:${w.femaleCount}, બચ્ચાં:${w.cubsCount}) | બીટ: ${w.beat} | ${if (w.restrictedLocation) "ગુપ્ત GPS (વન સુરક્ષા અર્થે પ્રતિબંધિત)" else formatGps(w.latitude, w.longitude)} | અવલોકનકાર: ${w.observerName}."
            }
        }

        return LegalReportDocument(
            type = LegalDocumentType.WILDLIFE_REPORT,
            place = resolvedBeat,
            dateTimeText = nowLegalDateTime(),
            outwardRef = PENDING_FIELD,
            subject = "વન્યજીવ / એશિયાટિક સિંહ અવલોકન અને જૈવવિવિધતા (PBR) સત્તાવાર અહેવાલ — કુલ નોંધ: ${sightings.size}",
            applicableActs = listOf(
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (Wildlife Protection Act, 1972 તથા 2022 ના સુધારા) — અનુસૂચિ-I (એશિયાટિક સિંહ સહિત) ના સંરક્ષણ અને મોનિટરિંગ અર્થે.",
                "જૈવવિવિધતા અધિનિયમ, 2002 (Biological Diversity Act, 2002) — લોક જૈવવિવિધતા રજીસ્ટર (PBR) ના દસ્તાવેજીકરણ અર્થે.",
                "ભારતીય સાક્ષ્ય અધિનિયમ, 2023 (BSA, 2023) — કલમ 63 અંતર્ગત ડિજિટલ અવલોકન રેકોર્ડ."
            ),
            factsNarrative = listOf(
                "કુલ અવલોકન નોંધો: ${sightings.size} | કુલ ગણતરી સંખ્યા: $totalAnimals | એશિયાટિક સિંહ અવલોકન સંખ્યા: $lions."
            ) + facts,
            actionTaken = listOf(
                "સંવેદનશીલ / સિંહ લોકેશન માટે વન્યજીવ સુરક્ષાના ભાગરૂપે ગુપ્તતા (Restricted Location) નું પાલન કરેલ છે.",
                "અવલોકન સ્થળની નોંધ, વર્તણૂક અને ફોટોગ્રાફિક પુરાવા PBR ડિજિટલ રજીસ્ટરમાં સુરક્ષિત કરેલ છે."
            ),
            conclusionPrayer = "ઉપરોક્ત વન્યજીવ અને એશિયાટિક સિંહ અવલોકન અહેવાલ માન. વનપાલશ્રી / RFO સાહેબ, ડુંગર દક્ષિણ રેન્જ ને જાણ, સંરક્ષણ વ્યવસ્થાપન અને રેકોર્ડ અર્થે સાદર અગ્રેષિત કરવામાં આવે છે.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = false
        )
    }

    fun buildWaterPointReport(
        waterPoints: List<WaterPointEntity>,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(beatLabel)
        val critical = waterPoints.filter { it.waterLevel == "LOW" || it.waterLevel == "EMPTY" }
        val facts = if (waterPoints.isEmpty()) {
            listOf("વોટર પોઈન્ટ સ્થિતિ વિગત: $PENDING_FIELD")
        } else {
            waterPoints.take(30).map { wp ->
                val level = WaterLevel.safeValueOf(wp.waterLevel)
                val statusText = if (wp.waterLevel == "LOW" || wp.waterLevel == "EMPTY") {
                    "${level.gujaratiLabel} (અસંતોષકારક / તત્કાલ ધ્યાનપાત્ર સ્થિતિ)"
                } else {
                    level.gujaratiLabel
                }
                "વોટર પોઈન્ટ: ${wp.name} | બીટ: ${wp.beat} | સ્થિતિ: $statusText | તપાસ તારીખ: ${DateTimeHelper.formatDisplayDate(wp.inspectionDate)} | ${formatGps(wp.latitude, wp.longitude)} | તપાસ કરનાર: ${wp.inspectorName.ifBlank { PENDING_FIELD }}."
            }
        }
        return LegalReportDocument(
            type = LegalDocumentType.WATER_POINT_REPORT,
            place = resolvedBeat,
            dateTimeText = nowLegalDateTime(),
            outwardRef = PENDING_FIELD,
            subject = "વોટર પોઈન્ટ (પાણીના કુંડ) સ્થિતિ અને તપાસ અહેવાલ — કુલ: ${waterPoints.size} (ધ્યાનપાત્ર: ${critical.size})",
            applicableActs = listOf(
                "વન્યજીવ (સંરક્ષણ) અધિનિયમ, 1972 (2022 સુધારા સહિત) — અભયારણ્ય વિસ્તારમાં વન્યજીવો માટે પીવાના પાણી અને આવાસ વ્યવસ્થાપનની જોગવાઈઓ.",
                "ભારતીય વન અધિનિયમ, 1927 તથા ગુજરાત વન નિયમો — વન્યજીવ સંરક્ષણ અને વહીવટી નિરીક્ષણ."
            ),
            factsNarrative = listOf(
                "કુલ નોંધાયેલ વોટર પોઈન્ટ: ${waterPoints.size} | ભરેલું: ${waterPoints.count { it.waterLevel == "FULL" }} | અડધું: ${waterPoints.count { it.waterLevel == "HALF" }} | ઓછું: ${waterPoints.count { it.waterLevel == "LOW" }} | ખાલી: ${waterPoints.count { it.waterLevel == "EMPTY" }}."
            ) + facts,
            actionTaken = listOf(
                if (critical.isNotEmpty()) {
                    "અસંતોષકારક / તત્કાલ ધ્યાનપાત્ર સ્થિતિ ધરાવતા ${critical.size} કુંડોની યાદી તાત્કાલિક પાણી ભરવા/મરામત અર્થે અલગથી નોંધેલ છે."
                } else {
                    "હાલના તમામ વોટર પોઈન્ટમાં પાણીની સ્થિતિ સંતોષકારક જણાયેલ છે."
                },
                "દરેક કુંડની GPS સ્થિતિ અને નિરીક્ષણ તારીખ ડિજિટલ રજીસ્ટરમાં નોંધેલ છે."
            ),
            conclusionPrayer = "ઉપરોક્ત વોટર પોઈન્ટ સ્થિતિ અહેવાલ માન. વનપાલશ્રી / RFO સાહેબ ને ખાલી/ઓછા પાણીવાળા કુંડો માટે તત્કાલ વ્યવસ્થા તથા મંજૂરી અર્થે સાદર અગ્રેષિત કરવામાં આવે છે.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = false
        )
    }

    fun buildSmartMeasureReport(
        result: SmartMeasureEngine.MeasureResult,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatLabel: String = DEFAULT_BEAT
    ): LegalReportDocument {
        val resolvedBeat = resolveBeat(beatLabel)
        val facts = buildList {
            add("માપન / ગણતરી પ્રકાર: ${result.title} (${result.accuracyBadge}).")
            add("મુખ્ય પ્રમાણિત પરિણામ: ${result.primaryValue} ${result.primaryUnit}.")
            result.secondaryLines.forEach { (k, v) -> add("$k: $v.") }
            result.auditSteps.forEach { step -> add("ગણતરી / ફોર્મ્યુલા પગલું: $step") }
        }
        return LegalReportDocument(
            type = LegalDocumentType.SMART_MEASURE_REPORT,
            place = resolvedBeat,
            dateTimeText = nowLegalDateTime(),
            outwardRef = PENDING_FIELD,
            subject = "AI માપન અને લાકડા ઘનફળ / ક્ષેત્રફળ સત્તાવાર અહેવાલ — ${result.title}",
            applicableActs = listOf(
                "ભારતીય વન અધિનિયમ, 1927 — કલમ 52 (જપ્ત લાકડા / વન ઉપજનું માપન અને ઘનફળ નોંધણી).",
                "ગુજરાત વન નિયમો (Gujarat Forest Rules) — હોપસ (Hoppus) / સિલિન્ડ્રિકલ ઘનફળ અને ક્ષેત્રફળ ગણતરીના સત્તાવાર ધોરણો.",
                "ભારતીય સાક્ષ્ય અધિનિયમ, 2023 (BSA, 2023) — કલમ 63 અંતર્ગત ડિજિટલ માપન અને Audit Proof દસ્તાવેજ."
            ),
            factsNarrative = facts,
            actionTaken = listOf(
                "એન્જિનિયરિંગ-ગ્રેડ ઓફલાઈન ફોર્મ્યુલા એન્જિન દ્વારા 100% પારદર્શક ગણતરી કરી Audit Proof સુરક્ષિત કરેલ છે.",
                "આ માપનને ન્યાયાલય-માન્ય અંતિમ કાર્યવાહી પહેલાં સ્થળ પર મેન્યુઅલ ટેપ/માપથી અધિકૃત ચકાસણી કરવી: $PENDING_FIELD."
            ),
            conclusionPrayer = "ઉપરોક્ત માપન અને ઘનફળ/ક્ષેત્રફળ અહેવાલ માન. વનપાલશ્રી / RFO સાહેબ ને ચકાસણી, જપ્તી મૂલ્યાંકન અને આગળની કાયદાકીય કાર્યવાહી અર્થે સાદર અગ્રેષિત કરવામાં આવે છે.",
            officerName = resolveOfficerName(officerName),
            showPanchSignatures = false
        )
    }

    // =========================================================================
    // A4 PRINT-READY LEGAL PDF ENGINE (WHITE BACKGROUND, BLACK NOTO SERIF GUJARATI)
    // =========================================================================

    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val PDF_MARGIN_X = 42f
    private const val PDF_MARGIN_TOP = 40f
    private const val PDF_MARGIN_BOTTOM = 44f

    private fun loadLegalTypeface(context: Context): Typeface {
        return try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SERIF
        } catch (_: Exception) {
            Typeface.SERIF
        }
    }

    /**
     * Generates a strict Court-Ready A4 PDF (pure white background, crisp black Noto Serif Gujarati text,
     * proper margins, two-column official header, and official signature block).
     */
    fun writeA4LegalPdf(
        context: Context,
        outputStream: OutputStream,
        doc: LegalReportDocument
    ) {
        val pdf = PdfDocument()
        val baseTf = loadLegalTypeface(context)
        val boldTf = Typeface.create(baseTf, Typeface.BOLD)
        val contentWidth = (A4_WIDTH - PDF_MARGIN_X * 2).toInt()

        val blackBoldLarge = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 12.5f; typeface = boldTf
        }
        val blackBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 10.5f; typeface = boldTf
        }
        val blackRegular = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 10f; typeface = baseTf
        }
        val blackSmall = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK; textSize = 8.5f; typeface = baseTf
        }
        val linePaint = Paint().apply {
            color = Color.BLACK; strokeWidth = 1f
        }
        val thickLinePaint = Paint().apply {
            color = Color.BLACK; strokeWidth = 1.6f
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
        var canvas: Canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(PDF_MARGIN_X, A4_HEIGHT - 30f, A4_WIDTH - PDF_MARGIN_X, A4_HEIGHT - 30f, linePaint)
            c.drawText("Generated by Khodiyar Round • ગુજરાત વન વિભાગ — સત્તાવાર કાયદાકીય દસ્તાવેજ", PDF_MARGIN_X, A4_HEIGHT - 16f, blackSmall)
            val pgText = "પાનું $num"
            c.drawText(pgText, A4_WIDTH - PDF_MARGIN_X - blackSmall.measureText(pgText), A4_HEIGHT - 16f, blackSmall)
        }

        fun drawOfficialHeader(c: Canvas, isFirstPage: Boolean): Float {
            if (!isFirstPage) {
                c.drawText("$DEPT_LINE_1  |  ${doc.type.gujaratiTitle}", PDF_MARGIN_X, PDF_MARGIN_TOP + 12f, blackSmall)
                c.drawLine(PDF_MARGIN_X, PDF_MARGIN_TOP + 18f, A4_WIDTH - PDF_MARGIN_X, PDF_MARGIN_TOP + 18f, linePaint)
                return PDF_MARGIN_TOP + 30f
            }
            var y = PDF_MARGIN_TOP
            // Two-column header
            val leftW = (contentWidth * 0.56f).toInt()
            val rightW = contentWidth - leftW - 10
            val leftText = "$DEPT_LINE_1\n$DEPT_LINE_2"
            val rightText = "સ્થળ: ${doc.place}\nતારીખ/સમય: ${doc.dateTimeText}"

            val leftLayout = StaticLayout.Builder.obtain(leftText, 0, leftText.length, blackBold, leftW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.15f)
                .build()
            val rightLayout = StaticLayout.Builder.obtain(rightText, 0, rightText.length, blackSmall, rightW)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                .setLineSpacing(2f, 1.15f)
                .build()

            c.save(); c.translate(PDF_MARGIN_X, y); leftLayout.draw(c); c.restore()
            c.save(); c.translate(PDF_MARGIN_X + leftW + 10f, y + 2f); rightLayout.draw(c); c.restore()

            y += maxOf(leftLayout.height, rightLayout.height) + 8f
            c.drawLine(PDF_MARGIN_X, y, A4_WIDTH - PDF_MARGIN_X, y, thickLinePaint)
            y += 10f

            // Reference & Subject
            val refLayout = StaticLayout.Builder.obtain(
                "જા.નં. / સંદર્ભ: ${doc.outwardRef.ifBlank { PENDING_FIELD }}",
                0,
                "જા.નં. / સંદર્ભ: ${doc.outwardRef.ifBlank { PENDING_FIELD }}".length,
                blackRegular,
                contentWidth
            ).build()
            c.save(); c.translate(PDF_MARGIN_X, y); refLayout.draw(c); c.restore()
            y += refLayout.height + 4f

            val subStr = "વિષય: ${doc.subject}"
            val subLayout = StaticLayout.Builder.obtain(subStr, 0, subStr.length, blackBoldLarge, contentWidth)
                .setLineSpacing(2f, 1.15f)
                .build()
            c.save(); c.translate(PDF_MARGIN_X, y); subLayout.draw(c); c.restore()
            y += subLayout.height + 8f

            c.drawLine(PDF_MARGIN_X, y, A4_WIDTH - PDF_MARGIN_X, y, linePaint)
            return y + 12f
        }

        var cursorY = drawOfficialHeader(canvas, isFirstPage = true)

        fun ensureSpace(neededHeight: Float) {
            if (cursorY + neededHeight > A4_HEIGHT - PDF_MARGIN_BOTTOM) {
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                cursorY = drawOfficialHeader(canvas, isFirstPage = false)
            }
        }

        fun drawTextBlock(text: String, paint: TextPaint, extraGap: Float = 5f, indent: Float = 0f) {
            if (text.isBlank()) return
            val w = (contentWidth - indent.toInt()).coerceAtLeast(100)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, w)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.22f)
                .build()
            ensureSpace(layout.height + extraGap)
            canvas.save()
            canvas.translate(PDF_MARGIN_X + indent, cursorY)
            layout.draw(canvas)
            canvas.restore()
            cursorY += layout.height + extraGap
        }

        fun drawSectionTitle(title: String) {
            ensureSpace(26f)
            cursorY += 4f
            drawTextBlock(title, blackBold, extraGap = 2f)
            canvas.drawLine(PDF_MARGIN_X, cursorY, A4_WIDTH - PDF_MARGIN_X, cursorY, linePaint)
            cursorY += 6f
        }

        drawSectionTitle("1. દસ્તાવેજ વિગત")
        drawTextBlock("• દસ્તાવેજ પ્રકાર: ${doc.type.gujaratiTitle} (${doc.type.englishSubtitle})", blackRegular, indent = 6f)

        drawSectionTitle("2. લાગુ પડતા કાયદા અને કલમો")
        doc.applicableActs.forEach { drawTextBlock("• $it", blackRegular, indent = 6f) }

        drawSectionTitle("3. હકીકત અને ક્રમબદ્ધ વિગત")
        doc.factsNarrative.forEachIndexed { i, f -> drawTextBlock("${i + 1}. $f", blackRegular, indent = 6f) }

        drawSectionTitle("4. સ્થળ પરની કાયદાકીય કાર્યવાહી")
        doc.actionTaken.forEach { drawTextBlock("• $it", blackRegular, indent = 6f) }

        drawSectionTitle("5. કાયદાકીય નિષ્કર્ષ / વિનંતી")
        drawTextBlock(doc.conclusionPrayer.ifBlank { PENDING_FIELD }, blackRegular, extraGap = 12f)

        // 6. Signature block
        ensureSpace(95f)
        cursorY += 16f
        canvas.drawLine(PDF_MARGIN_X, cursorY, A4_WIDTH - PDF_MARGIN_X, cursorY, linePaint)
        cursorY += 12f

        val sigStartY = cursorY
        if (doc.showPanchSignatures) {
            val leftSig = "પંચ નં. 1 ની સહી: __________________\n\nપંચ નં. 2 ની સહી: __________________\n\nનિવેદન આપનારની સહી: ______________"
            val lLayout = StaticLayout.Builder.obtain(leftSig, 0, leftSig.length, blackSmall, (contentWidth * 0.52f).toInt())
                .setLineSpacing(2f, 1.25f).build()
            canvas.save(); canvas.translate(PDF_MARGIN_X, sigStartY); lLayout.draw(canvas); canvas.restore()
            cursorY = maxOf(cursorY, sigStartY + lLayout.height)
        }

        val rightSig = "(${doc.officerName})\n${doc.officerDesignation}\n${doc.officerBeatLine}"
        val rLayout = StaticLayout.Builder.obtain(rightSig, 0, rightSig.length, blackBold, (contentWidth * 0.45f).toInt())
            .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
            .setLineSpacing(3f, 1.25f)
            .build()
        canvas.save()
        canvas.translate(A4_WIDTH - PDF_MARGIN_X - (contentWidth * 0.45f), sigStartY)
        rLayout.draw(canvas)
        canvas.restore()

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    /**
     * Generates a Court-Ready A4 PDF (white background, black Noto Serif Gujarati text)
     * from any free-form Navin AI draft or edited legal report text.
     */
    fun writeRawTextA4LegalPdf(
        context: Context,
        outputStream: OutputStream,
        subjectTitle: String,
        bodyText: String,
        officerName: String = DEFAULT_OFFICER_NAME,
        beatName: String = DEFAULT_BEAT,
        dateTimeText: String = nowLegalDateTime()
    ) {
        val cleanBody = applyOfficialTerminology(bodyText)
        val resolvedBeat = resolveBeat(beatName)
        val resolvedOfficer = resolveOfficerName(officerName)

        val pdf = PdfDocument()
        val baseTf = loadLegalTypeface(context)
        val boldTf = Typeface.create(baseTf, Typeface.BOLD)
        val contentWidth = (A4_WIDTH - PDF_MARGIN_X * 2).toInt()

        val blackBoldLarge = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 12f; typeface = boldTf }
        val blackBold = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 10.5f; typeface = boldTf }
        val blackRegular = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 10f; typeface = baseTf }
        val blackSmall = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK; textSize = 8.5f; typeface = baseTf }
        val linePaint = Paint().apply { color = Color.BLACK; strokeWidth = 1f }
        val thickLinePaint = Paint().apply { color = Color.BLACK; strokeWidth = 1.6f }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(PDF_MARGIN_X, A4_HEIGHT - 30f, A4_WIDTH - PDF_MARGIN_X, A4_HEIGHT - 30f, linePaint)
            c.drawText("Generated by Khodiyar Round • ગુજરાત વન વિભાગ — સત્તાવાર કાયદાકીય દસ્તાવેજ", PDF_MARGIN_X, A4_HEIGHT - 16f, blackSmall)
            val pg = "પાનું $num"
            c.drawText(pg, A4_WIDTH - PDF_MARGIN_X - blackSmall.measureText(pg), A4_HEIGHT - 16f, blackSmall)
        }

        fun drawHeader(c: Canvas, first: Boolean): Float {
            if (!first) {
                c.drawText("$DEPT_LINE_1  |  ${subjectTitle.take(45)}", PDF_MARGIN_X, PDF_MARGIN_TOP + 12f, blackSmall)
                c.drawLine(PDF_MARGIN_X, PDF_MARGIN_TOP + 18f, A4_WIDTH - PDF_MARGIN_X, PDF_MARGIN_TOP + 18f, linePaint)
                return PDF_MARGIN_TOP + 30f
            }
            var y = PDF_MARGIN_TOP
            val leftW = (contentWidth * 0.56f).toInt()
            val rightW = contentWidth - leftW - 10
            val leftLayout = StaticLayout.Builder.obtain("$DEPT_LINE_1\n$DEPT_LINE_2", 0, "$DEPT_LINE_1\n$DEPT_LINE_2".length, blackBold, leftW).build()
            val rightStr = "સ્થળ: $resolvedBeat\nતારીખ/સમય: $dateTimeText"
            val rightLayout = StaticLayout.Builder.obtain(rightStr, 0, rightStr.length, blackSmall, rightW)
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE).build()
            c.save(); c.translate(PDF_MARGIN_X, y); leftLayout.draw(c); c.restore()
            c.save(); c.translate(PDF_MARGIN_X + leftW + 10f, y + 2f); rightLayout.draw(c); c.restore()
            y += maxOf(leftLayout.height, rightLayout.height) + 8f
            c.drawLine(PDF_MARGIN_X, y, A4_WIDTH - PDF_MARGIN_X, y, thickLinePaint)
            y += 10f
            val subStr = "વિષય: ${subjectTitle.take(95)}"
            val subLayout = StaticLayout.Builder.obtain(subStr, 0, subStr.length, blackBoldLarge, contentWidth).build()
            c.save(); c.translate(PDF_MARGIN_X, y); subLayout.draw(c); c.restore()
            y += subLayout.height + 8f
            c.drawLine(PDF_MARGIN_X, y, A4_WIDTH - PDF_MARGIN_X, y, linePaint)
            return y + 12f
        }

        var cursorY = drawHeader(canvas, true)

        cleanBody.split("\n").forEach { para ->
            if (para.isBlank()) {
                cursorY += 6f
                return@forEach
            }
            val isHeading = Regex("^[1-6]\\.\\s").containsMatchIn(para.trim()) || para.trim().startsWith("વિષય:") || para.trim().startsWith("જા.નં.")
            val paint = if (isHeading) blackBold else blackRegular
            val layout = StaticLayout.Builder.obtain(para, 0, para.length, paint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.22f)
                .build()
            if (cursorY + layout.height > A4_HEIGHT - PDF_MARGIN_BOTTOM) {
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                cursorY = drawHeader(canvas, false)
            }
            canvas.save(); canvas.translate(PDF_MARGIN_X, cursorY); layout.draw(canvas); canvas.restore()
            cursorY += layout.height + if (isHeading) 4f else 5f
        }

        // Append official signature block if not already present in the body
        if (!cleanBody.contains(DEFAULT_OFFICER_DESIGNATION) && !cleanBody.contains(DEFAULT_OFFICER_NAME)) {
            if (cursorY + 80f > A4_HEIGHT - PDF_MARGIN_BOTTOM) {
                drawFooter(canvas, pageNum)
                pdf.finishPage(page)
                pageNum++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                cursorY = drawHeader(canvas, false)
            }
            cursorY += 16f
            canvas.drawLine(PDF_MARGIN_X, cursorY, A4_WIDTH - PDF_MARGIN_X, cursorY, linePaint)
            cursorY += 12f
            val sigText = "($resolvedOfficer)\n$DEFAULT_OFFICER_DESIGNATION\n$DEFAULT_ROUND_RANGE_LINE"
            val rLayout = StaticLayout.Builder.obtain(sigText, 0, sigText.length, blackBold, (contentWidth * 0.5f).toInt())
                .setAlignment(Layout.Alignment.ALIGN_OPPOSITE).setLineSpacing(2f, 1.25f).build()
            canvas.save(); canvas.translate(A4_WIDTH - PDF_MARGIN_X - (contentWidth * 0.5f), cursorY); rLayout.draw(canvas); canvas.restore()
        }

        drawFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    fun exportAndShareA4LegalPdf(context: Context, doc: LegalReportDocument): Result<File> = runCatching {
        val outDir = File(context.cacheDir, "legal_pdfs").apply { mkdirs() }
        val fileName = "${doc.type.name}_${System.currentTimeMillis()}.pdf"
        val outFile = File(outDir, fileName)
        FileOutputStream(outFile).use { writeA4LegalPdf(context, it, doc) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(
            Intent.createChooser(intent, "A4 PDF પ્રિન્ટ / ડાઉનલોડ કરો")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        outFile
    }
}
