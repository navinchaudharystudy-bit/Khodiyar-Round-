package com.example.ui.monthlyreports

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class ReportOrientation(val labelGu: String, val labelEn: String) {
    PORTRAIT("પોર્ટ્રેટ A4", "PORTRAIT"),
    LANDSCAPE("લેન્ડસ્કેપ A4", "LANDSCAPE")
}

data class MonthlyTableSpec(
    val id: String,
    val title: String = "",
    val columns: List<String>,
    val defaultRowCount: Int = 10,
    val fixedRows: List<List<String>> = emptyList(),
    val numericSumCols: List<Int> = emptyList(),
    val hasTotalRow: Boolean = false
)

data class MonthlyReportFormSpec(
    val id: String,
    val number: Int,
    val title: String,
    val shortTitle: String,
    val orientation: ReportOrientation,
    val pageCount: Int = 1,
    val defaultKramankPrefix: String = "",
    val tables: List<MonthlyTableSpec> = emptyList(),
    val extraFieldLabels: List<Pair<String, String>> = emptyList(),
    val notes: String = ""
)

data class MonthlyTableData(
    val id: String,
    val rows: List<List<String>>
)

data class MonthlyReportDocument(
    val monthKey: String, // YYYY-MM
    val formId: String,
    val kramank: String = "",
    val roundName: String = "ખોડિયાર રાઉન્ડ",
    val beatName: String = "",
    val rangeName: String = "ડુંગર દક્ષિણ રેન્જ, જુનાગઢ",
    val dateStr: String = "",
    val fromDate: String = "",
    val toDate: String = "",
    val monthLabel: String = "",
    val senderName: String = "",
    val senderDesignation: String = "વનરક્ષક",
    val fields: Map<String, String> = emptyMap(),
    val tables: List<MonthlyTableData> = emptyList(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

object MonthlyReportCatalog {

    const val RANGE_TITLE = "ડુંગર દક્ષિણ રેન્જ, જુનાગઢ"

    val GUJARATI_MONTHS = listOf(
        "જાન્યુઆરી", "ફેબ્રુઆરી", "માર્ચ", "એપ્રિલ", "મે", "જૂન",
        "જુલાઈ", "ઓગસ્ટ", "સપ્ટેમ્બર", "ઓક્ટોબર", "નવેમ્બર", "ડિસેમ્બર"
    )

    fun toGujaratiDigits(input: String): String {
        val gu = charArrayOf('૦', '૧', '૨', '૩', '૪', '૫', '૬', '૭', '૮', '૯')
        return buildString {
            input.forEach { ch ->
                if (ch in '0'..'9') append(gu[ch - '0']) else append(ch)
            }
        }
    }

    fun fromGujaratiDigits(input: String): String {
        return buildString {
            input.forEach { ch ->
                when (ch) {
                    in '૦'..'૯' -> append((ch - '૦'))
                    else -> append(ch)
                }
            }
        }
    }

    fun currentMonthKey(): String =
        SimpleDateFormat("yyyy-MM", Locale.US).format(Calendar.getInstance().time)

    fun shiftMonthKey(monthKey: String, deltaMonths: Int): String {
        val parts = monthKey.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val m = (parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, deltaMonths)
        }
        return SimpleDateFormat("yyyy-MM", Locale.US).format(cal.time)
    }

    fun formatMonthLabelGu(monthKey: String): String {
        val parts = monthKey.split("-")
        val y = parts.getOrNull(0) ?: "2026"
        val m = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        return "${GUJARATI_MONTHS[m]} ${toGujaratiDigits(y)}"
    }

    fun monthBoundsDmy(monthKey: String): Pair<String, String> {
        val parts = monthKey.split("-")
        val y = parts.getOrNull(0)?.toIntOrNull() ?: Calendar.getInstance().get(Calendar.YEAR)
        val m = ((parts.getOrNull(1)?.toIntOrNull() ?: 1) - 1).coerceIn(0, 11)
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, y)
            set(Calendar.MONTH, m)
            set(Calendar.DAY_OF_MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val mm = String.format(Locale.US, "%02d", m + 1)
        return "01/$mm/$y" to String.format(Locale.US, "%02d/$mm/$y", maxDay)
    }

    private fun dateColumns1To31(): List<String> = (1..31).map { it.toString() }

    private fun attendanceColumns(): List<String> =
        listOf("અનું.", "કર્મચારીનું નામ", "હોદ્દો", "રાઉન્ડ/બીટ") +
            dateColumns1To31() +
            listOf("હાજર દિવસ", "રજાના દિવસ", "ગેરહાજર દિવસ", "કુલ દિવસ", "રીમાર્કસ")

    private fun emptyGrid(rows: Int, cols: Int, autoSerial: Boolean = true): List<List<String>> =
        List(rows) { r ->
            List(cols) { c ->
                if (autoSerial && c == 0) (r + 1).toString() else ""
            }
        }

    // Exact 18 official forms (Form 24 contains 3 separate Landscape pages = 20 printable A4 pages)
    val ALL_FORMS: List<MonthlyReportFormSpec> = listOf(
        // ==================== [A] PORTRAIT A4 FORMS ====================
        MonthlyReportFormSpec(
            id = "peshkadmi_kheriyat",
            number = 1,
            title = "પેશકદમી/બાંધકામ અંગેનો ખેરીયત રીપોર્ટ",
            shortTitle = "પેશકદમી ખેરીયત",
            orientation = ReportOrientation.PORTRAIT,
            defaultKramankPrefix = "પ્રેષક :-",
            extraFieldLabels = listOf(
                "officerName" to "અધિકારી / વનરક્ષકનું નામ",
                "beatName" to "બીટનું નામ",
                "monthName" to "માહે (દા.ત. ડિસેમ્બર ૨૦૨૬)",
                "place" to "મુકામ"
            )
        ),
        MonthlyReportFormSpec(
            id = "jungle_kheriyat",
            number = 2,
            title = "જંગલ ખેરીયત રીપોર્ટ",
            shortTitle = "જંગલ ખેરીયત",
            orientation = ReportOrientation.PORTRAIT,
            defaultKramankPrefix = "ઈલબ/અ/   /  -",
            tables = listOf(
                MonthlyTableSpec(
                    id = "offense_table",
                    title = "નોંધાયેલ ગુન્હાની વિગત",
                    columns = listOf(
                        "અ.નં.",
                        "પ્રથમ ગુન્હા રીપોર્ટ નંબર",
                        "રાઉન્ડ ગુન્હા નંબર/સ્થળ",
                        "ગુન્હાનો પ્રકાર/મુદ્દામાલની વિગત"
                    ),
                    defaultRowCount = 12
                )
            ),
            extraFieldLabels = listOf(
                "officerName" to "નામ (શ્રી ...)",
                "designation" to "હોદ્દો",
                "offenseStatus" to "ગુન્હાહિત કૃત્ય બનેલ છે / નથી",
                "place" to "મુકામ",
                "footerDate" to "તારીખ"
            )
        ),
        MonthlyReportFormSpec(
            id = "danga_chakasni",
            number = 3,
            title = "વન્યપ્રાણી સુરક્ષા અંગે દંગા ચકાસણીનું રોજકામ",
            shortTitle = "દંગા ચકાસણી રોજકામ",
            orientation = ReportOrientation.PORTRAIT,
            defaultKramankPrefix = "અ/વપસ/   /  -",
            tables = listOf(
                MonthlyTableSpec(
                    id = "mukadam_table",
                    title = "મુખ્ય કારકુન મુકાદમ ની વિગત",
                    columns = listOf(
                        "અનં", "નામ", "પિતા નું નામ", "જાતિ", "રહેવાસી", "તાલુકો", "જીલ્લો", "રાજ્ય"
                    ),
                    defaultRowCount = 6
                ),
                MonthlyTableSpec(
                    id = "jhupda_table",
                    title = "ઝુંપડા અને કામ કરતા માણસોની સંખ્યા",
                    columns = listOf(
                        "ઝુંપડાની સંખ્યા", "પુરૂષ", "સ્ત્રી", "બાળકો", "કુલ"
                    ),
                    defaultRowCount = 3,
                    numericSumCols = listOf(0, 1, 2, 3, 4),
                    hasTotalRow = true
                ),
                MonthlyTableSpec(
                    id = "sign_table",
                    title = "ઉપર મુજબ ના દંગા ની તપાસ કરવામાં આવેલી છે.",
                    columns = listOf(
                        "અધિકારી નું નામ", "હોદ્દો", "સહિ", "સ્ટાફનું નામ", "હોદ્દો", "સહિ"
                    ),
                    defaultRowCount = 5
                )
            ),
            extraFieldLabels = listOf(
                "place" to "સ્થળ",
                "village" to "ગામ",
                "taluka" to "તાલુકો",
                "workDetails" to "કામ ની વિગત ટુંકમાં",
                "ownerDetails" to "જે સ્થળે દંગાવાસીઓ કામ કરતા હોય તે માલીક/સંસ્થા નું નામ સરનામું તથા ફોન નંબર -",
                "wildlifeWeaponsDetails" to "દંગા ચકાસણી દરમ્યાન મળી આવેલ વન્યપ્રાણી તથા તેના અવશેષ તેમજ હથિયાર ની ટુંક માં વિગત"
            )
        ),
        MonthlyReportFormSpec(
            id = "sinh_gam_sampark",
            number = 4,
            title = "સિંહના રક્ષણ અંગે સંપર્ક કરેલ ગામોનું પત્રક",
            shortTitle = "સિંહ રક્ષણ ગામ સંપર્ક",
            orientation = ReportOrientation.PORTRAIT,
            defaultKramankPrefix = "અ/વપસ/   /  -",
            tables = listOf(
                MonthlyTableSpec(
                    id = "villages_25",
                    columns = listOf(
                        "અનું. (૧)",
                        "રાઉન્ડનું નામ (૨)",
                        "સંપર્ક કરેલ ગામનું નામ (૩)",
                        "સંપર્ક ની તારીખ (૪)",
                        "સંપર્ક કરેલ વ્યકિત આગેવાનનું નામ (૫)",
                        "સંપર્ક કરેલ કર્મચારીનું નામ (૬)",
                        "રીમાર્કસ (૭)"
                    ),
                    defaultRowCount = 25
                )
            ),
            extraFieldLabels = listOf(
                "footerDate" to "તારીજ :-",
                "totalVillages" to "કુલ ગામ :-",
                "totalPersons" to "કુલ વ્યકિત :-"
            )
        ),

        // ==================== [B] LANDSCAPE A4 FORMS ====================
        MonthlyReportFormSpec(
            id = "patrak_1_wildlife",
            number = 5,
            title = "પત્રક–૧ (વન્યપ્રાણી સંરક્ષણ મીટીંગ તથા અન્ય ચકાસણીઓ)",
            shortTitle = "પત્રક–૧ (મીટીંગ/ચકાસણી)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "p1_main",
                    columns = listOf(
                        "(૧) અ.નં.",
                        "(૨) મીટીંગની વિગત",
                        "(૩) સંખ્યા/વિગત",
                        "(૪) તપાસેલ ગેરકાયદેસર વિજ જોડાણની વિગત",
                        "(૫) સંખ્યા/વિગત",
                        "(૬) યોજનાકીય માહિતી આપવા પત્રો લખવાની કામગીરી",
                        "(૭) સંખ્યા/વિગત",
                        "(૮) ચકાસવામાં આવેલ દંગાઓની વિગત",
                        "(૯) સંખ્યા/વિગત",
                        "(૧૦) ચકાસવામાં આવેલ વન્યપ્રાણીઓના પીવાના પાણીની વિગત",
                        "(૧૧) સંખ્યા/વિગત"
                    ),
                    fixedRows = listOf(
                        listOf("૧", "૧ ગામની સંખ્યા", "", "તપાસ કરેલ ગામની સંખ્યા", "", "સરપંચશ્રીઓને પત્ર લખવામાં આવેલ હોય તેવા ગામ અને પત્રોની સંખ્યા", "", "ચકાસેલ દંગાની સંખ્યા", "", "નદીની સંખ્યા", ""),
                        listOf("૨", "૨ સરપંચ સાથે મીટીંગની સંખ્યા", "", "તપાસ કરેલ ખાતેદારોની સંખ્યા", "", "", "", "ચકાસેલ તંબુઓ / ઝુંપડાઓની સંખ્યા", "", "નાળાની સંખ્યા", ""),
                        listOf("૩", "૩ સામુહીક મીટીંગની સંખ્યા તથા હાજર રહેલ ગ્રામજનોની સંખ્યા", "", "અનિયમિતતા ની સંખ્યા", "", "", "", "શંકાસ્પદ તંબુઓ / ઝુંપડાઓની સંખ્યા", "", "કુદરતી પાણીના પોઈન્ટની સંખ્યા", ""),
                        listOf("૪", "૪ ઈડીસી પ્રમુખ સાથે મીટીંગની સંખ્યા", "", "જ્યાં અનિયમિતતા જોવા મળેલ હોય તેવા ખાતેદારનું નામ", "", "", "", "શંકાસ્પદ લોકોની સંખ્યા", "", "કૃત્રિમ પાણીના પોઈન્ટની સંખ્યા", ""),
                        listOf("૫", "૫ મીટીંગ દરમ્યાન આપવામાં આવેલ માહિતી", "", "કરેલ કાર્યવાહી", "", "", "", "ચકાસેલ રેલ્વે સ્ટેશનની સંખ્યા", "", "કૃત્રિમ જળાશયોની સંખ્યા", ""),
                        listOf("૬", "", "", "", "", "", "", "ચકાસેલ બસ સ્ટેન્ડની સંખ્યા", "", "શંકાસ્પદ જણાયેલ સ્થળોની સંખ્યા અને વિગત", ""),
                        listOf("૭", "", "", "", "", "", "", "ચકાસેલ ખાણની સંખ્યા", "", "", ""),
                        listOf("૮", "", "", "", "", "", "", "ચકાસેલ ભોયરાની સંખ્યા", "", "", "")
                    )
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "patrak_2_lion_water",
            number = 6,
            title = "પત્રક–૨ (એશિયાઈ સિંહ અવલોકન, પાણી સુવિધા & વન્યપ્રાણી મિત્રો)",
            shortTitle = "પત્રક–૨ (સિંહ/પાણી/કુવા)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "p2_main",
                    columns = listOf(
                        "(૧) અ.નં.",
                        "(૨) ખરેખર જોવા મળેલ એશિયાઈ સિંહના અવલોકની સંખ્યા અને વિગત",
                        "(૩) સંખ્યા/વિગત",
                        "(૪) પીવાના પાણીની સુવિધા",
                        "(૫) સંખ્યા/વિગત",
                        "(૬) વન્યપ્રાણી મિત્રો દ્વારા અસુરક્ષિત કુવા સુરક્ષિત કરવાની કામગીરી",
                        "(૭) સંખ્યા/વિગત",
                        "(૮) ૧૯૭૨ અધિનિયમ હેઠળ નોંધાયેલ ગુન્હાની વિગત",
                        "(૯) સંખ્યા/વિગત"
                    ),
                    fixedRows = listOf(
                        listOf("૧", "૧ નર", "", "કુદરતી", "", "", "", "", ""),
                        listOf("૨", "૨ માદા", "", "ટેન્કર", "", "", "", "", ""),
                        listOf("૩", "૩ પાઠડા", "", "રોજમદાર", "", "", "", "", ""),
                        listOf("૪", "૪ બચ્ચા", "", "પવન ચક્કી", "", "", "", "", ""),
                        listOf("૫", "૫ કુલ", "", "ડીઝલ એન્જીન", "", "", "", "", ""),
                        listOf("૬", "૬ અવલોકન ની સંખ્યા", "", "અન્ય", "", "", "", "", ""),
                        listOf("૭", "", "", "કુલ પાણીના પોઈન્ટ", "", "", "", "", "")
                    )
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "form_24",
            number = 7,
            title = "ફોર્મ નંબર :- ૨૪ (જુનું ફોર્મ નંબર : ૯)",
            shortTitle = "ફોર્મ નંબર ૨૪ (૩ પાનાં)",
            orientation = ReportOrientation.LANDSCAPE,
            pageCount = 3,
            tables = listOf(
                MonthlyTableSpec(
                    id = "f24_p1",
                    title = "પાના નંબર – ૧",
                    columns = listOf(
                        "અ.નં.(૧)", "રાઉન્ડનું નામ(૨)", "ડેપોનું નામ/રાઉન્ડ ગુન્હા નંબર(૩)", "વર્ષ(૪)",
                        "સાગી ઈમારતી ઘ.મી.(૫)", "પંચરાઉ ઈમારતી ઘ.મી.(૬)", "જલાઉ ક્વી.(૭)",
                        "વાંસ નંગ(૮)", "કોલસા બોરી(૯)", "અન્ય(૧૦)",
                        "સાગી ઈમારતી ઘ.મી.(૧૧)", "પંચરાઉ ઈમારતી ઘ.મી.(૧૨)", "જલાઉ ક્વી.(૧૩)",
                        "વાંસ નંગ(૧૪)", "કોલસા બોરી(૧૫)", "અન્ય(૧૬)",
                        "રીમાર્કસ/નોંધ(૧૭)"
                    ),
                    defaultRowCount = 8,
                    numericSumCols = listOf(4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
                    hasTotalRow = true
                ),
                MonthlyTableSpec(
                    id = "f24_p2",
                    title = "પાના નંબર – ૨",
                    columns = listOf(
                        "અ.નં.(૧)", "રાઉન્ડનું નામ(૨)",
                        "સાગી ઈ. ઘ.મી.(૩)", "પંચરાઉ ઈ. ઘ.મી.(૪)", "જલાઉ ક્વી.(૫)",
                        "વાંસ નંગ(૬)", "કોલસા બોરી(૭)", "અન્ય(૮)",
                        "સાગી ઈ. ઘ.મી.(૯)", "પંચરાઉ ઈ. ઘ.મી.(૧૦)", "જલાઉ ક્વી.(૧૧)",
                        "વાંસ નંગ(૧૨)", "કોલસા બોરી(૧૩)", "અન્ય(૧૪)",
                        "સાગી ઈ. ઘ.મી.(૧૫)", "પંચરાઉ ઈ. ઘ.મી.(૧૬)", "જલાઉ ક્વી.(૧૭)",
                        "વાંસ નંગ(૧૮)", "કોલસા બોરી(૧૯)", "અન્ય(૨૦)",
                        "નોંધ(૨૧)", "રીમાર્કસ(૨૨)"
                    ),
                    defaultRowCount = 8,
                    numericSumCols = (2..19).toList(),
                    hasTotalRow = true
                ),
                MonthlyTableSpec(
                    id = "f24_p3",
                    title = "પાના નંબર – ૩",
                    columns = listOf(
                        "અ.નં.(૧)", "રાઉન્ડનું નામ(૨)", "સાગી ઈમારતી ઘ.મી.(૩)", "પંચરાઉ ઈમારતી ઘ.મી.(૪)",
                        "જલાઉ ક્વી.(૫)", "વાંસ નંગ(૬)", "કોલસા બોરી(૭)", "અન્ય(૮)",
                        "હરાજીમાં ઉપજેલ રકમ(૯)", "દાવે માલ પડતર રહેવાના કારણો(૧૦)"
                    ),
                    defaultRowCount = 8,
                    numericSumCols = listOf(2, 3, 4, 5, 6, 7, 8),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "lion_observation_25col",
            number = 8,
            title = "સિંહ અવલોકન અંગેની વિગત દર્શાવતું પત્રક : જુનાગઢ વન વિભાગ, જુનાગઢ.",
            shortTitle = "સિંહ અવલોકન પત્રક (૨૫ કોલમ)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "lion_obs_25",
                    columns = listOf(
                        "તારીખ(૧)", "રેન્જ(૨)", "રાઉન્ડ(૩)", "બીટ(૪)",
                        "બચ્ચા M(૫)", "બચ્ચા F(૬)", "બચ્ચા U(૭)",
                        "જુવે. M(૮)", "જુવે. F(૯)", "જુવે. U(૧૦)",
                        "સબ એડ. M(૧૧)", "સબ એડ. F(૧૨)",
                        "થ્રી પ્લસ M(૧૩)", "થ્રી પ્લસ F(૧૪)",
                        "પ્રાઈમ લુઝ M(૧૫)", "પ્રાઈમ લુઝ F(૧૬)",
                        "પોસ્ટ પ્રા. M(૧૭)", "પોસ્ટ પ્રા. F(૧૮)",
                        "વૃદ્ધ M(૧૯)", "વૃદ્ધ F(૨૦)",
                        "કુલ M(૨૧)", "કુલ F(૨૨)", "કુલ U(૨૩)", "કુલ(૨૪)",
                        "રીમાર્કસ(૨૫)"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = (4..23).toList(),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "staff_attendance",
            number = 9,
            title = "સ્ટાફ હાજરી પત્રક",
            shortTitle = "સ્ટાફ હાજરી (૧–૩૧)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "staff_att_grid",
                    columns = attendanceColumns(),
                    defaultRowCount = 8,
                    numericSumCols = listOf(35, 36, 37, 38),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "rojamdar_attendance",
            number = 10,
            title = "રોજમદાર હાજરી પત્રક",
            shortTitle = "રોજમદાર હાજરી (૧–૩૧)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "rojamdar_att_grid",
                    columns = attendanceColumns(),
                    defaultRowCount = 8,
                    numericSumCols = listOf(35, 36, 37, 38),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "patrak_1_lion_meetings",
            number = 11,
            title = "પત્રક–૧ (લાયન લેન્ડસ્કેપ / બૃહદગીર ગ્રામ્ય કક્ષાની મીટીંગો)",
            shortTitle = "પત્રક–૧ (ગ્રામ્ય મીટીંગો)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "ll_p1",
                    columns = listOf(
                        "અ.નં.", "તારીખ", "મીટીંગનું સ્થળ", "અધિકારી/કર્મચારીની સંખ્યા",
                        "ગ્રામજનોની સંખ્યા", "મીટીંગ દરમ્યાન થયેલ કાર્યવાહીની ટૂંકી વિગત"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = listOf(3, 4),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "patrak_2_wildlife_offenses",
            number = 12,
            title = "પત્રક–૨ (વન્યપ્રાણી સંરક્ષણ હેઠળ નોંધાયેલ ગુન્હાઓ)",
            shortTitle = "પત્રક–૨ (નોંધાયેલ ગુન્હાઓ)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "ll_p2",
                    columns = listOf(
                        "અ.નં.", "ગુન્હા નંબર તારીખ સાથે", "સિંહને લગત", "અન્ય જીવોને લગત",
                        "કુલ ગુન્હા", "પકડાયેલ ગુન્હેગારની સંખ્યા", "ગુન્હા અંગે થયેલ કાર્યવાહી"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = listOf(2, 3, 4, 5),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "patrak_3_case_disposal",
            number = 13,
            title = "પત્રક–૩ (ગુન્હા કેસોના નિકાલ અંગેની કાર્યવાહી)",
            shortTitle = "પત્રક–૩ (કેસ નિકાલ)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "ll_p3",
                    columns = listOf(
                        "અ.નં.",
                        "શરૂઆતમાં પડતર - ખાતા", "શરૂઆતમાં પડતર - કોર્ટ", "શરૂઆતમાં પડતર - કુલ",
                        "માસ દરમ્યાન નોંધાયેલ - ખાતા", "માસ દરમ્યાન નોંધાયેલ - કોર્ટ", "માસ દરમ્યાન નોંધાયેલ - કુલ",
                        "નિકાલ થયેલ - ખાતા", "નિકાલ થયેલ - કોર્ટ", "નિકાલ થયેલ - કુલ",
                        "આખરે પડતર - ખાતા", "આખરે પડતર - કોર્ટ", "આખરે પડતર - કુલ",
                        "નોંધ"
                    ),
                    defaultRowCount = 8,
                    numericSumCols = (1..12).toList(),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "patrak_4_joint_patrol",
            number = 14,
            title = "પત્રક–૪ (વન/પોલીસ/PGVCL/અન્ય સંયુક્ત પેટ્રોલીંગ)",
            shortTitle = "પત્રક–૪ (સંયુક્ત પેટ્રોલીંગ)",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "ll_p4",
                    columns = listOf(
                        "અ.નં.", "તારીખ", "રેન્જ/રાઉન્ડ/બીટ", "સંયુક્ત પેટ્રોલીંગનું સ્થળ",
                        "વન વિભાગ સ્ટાફ", "પોલીસ સ્ટાફ", "PGVCL સ્ટાફ", "અન્ય સ્ટાફ",
                        "કુલ સ્ટાફ", "તપાસેલ વાહન/સ્થળ", "શંકાસ્પદ બનાવ", "નોંધાયેલ ગુન્હા",
                        "કરેલ કાર્યવાહી", "રીમાર્કસ"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = listOf(4, 5, 6, 7, 8, 9, 10, 11),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "night_duty_sheet",
            number = 15,
            title = "નાઈટ ડ્યુટી દર્શાવતું પત્રક",
            shortTitle = "નાઈટ ડ્યુટી પત્રક",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "nd_table",
                    columns = listOf(
                        "અ.નં.", "અધિકારી/કર્મચારીનું નામ", "હોદ્દો", "નાઈટ ડ્યુટી ની વિગત", "રીમાર્કસ"
                    ),
                    defaultRowCount = 12
                )
            ),
            extraFieldLabels = listOf(
                "timingNote" to "ફૂટર સમય નોંધ"
            )
        ),
        MonthlyReportFormSpec(
            id = "electric_short_patrol",
            number = 16,
            title = "ગેરકાયદેસર ઈલેક્ટ્રીક શોર્ટ પેટ્રોલીંગ / કોમ્બીંગ મંથલી અહેવાલ",
            shortTitle = "ઈલેક્ટ્રીક શોર્ટ પેટ્રોલીંગ",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "elec_patrol",
                    columns = listOf(
                        "અ.નં.", "તારીખ", "રાઉન્ડ/બીટ", "તપાસેલ ગામ/સ્થળ",
                        "તપાસેલ ખાતેદારોની સંખ્યા", "અનિયમિતતાની સંખ્યા", "જપ્ત સાધન/મુદ્દામાલ",
                        "કરેલ કાર્યવાહી", "રીમાર્કસ"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = listOf(4, 5),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "night_patrol_combing",
            number = 17,
            title = "નાઈટ પેટ્રોલીંગ / કોમ્બીંગ મંથલી અહેવાલ",
            shortTitle = "નાઈટ પેટ્રોલીંગ/કોમ્બીંગ",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "night_combing",
                    columns = listOf(
                        "અ.નં.", "તારીખ", "રાઉન્ડ/બીટ", "પેટ્રોલીંગ વિસ્તાર/રૂટ",
                        "હાજર સ્ટાફની સંખ્યા", "સમય (થી - સુધી)", "મળી આવેલ શંકાસ્પદ બાબત",
                        "કરેલ કાર્યવાહી", "રીમાર્કસ"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = listOf(4),
                    hasTotalRow = true
                )
            )
        ),
        MonthlyReportFormSpec(
            id = "open_well_parapet",
            number = 18,
            title = "ખુલ્લા કુવા ફરતે પારાપેટ વોલ બાંધકામ મંથલી અહેવાલ",
            shortTitle = "ખુલ્લા કુવા પારાપેટ વોલ",
            orientation = ReportOrientation.LANDSCAPE,
            tables = listOf(
                MonthlyTableSpec(
                    id = "well_parapet",
                    columns = listOf(
                        "અ.નં.", "રેન્જ/રાઉન્ડ/બીટ", "ગામનું નામ", "ખેડૂત/ખાતેદારનું નામ",
                        "સર્વે નંબર", "કુવાની ઊંડાઈ (મી.)", "પારાપેટ વોલની સ્થિતિ",
                        "મંજૂર રકમ (રૂ.)", "ચૂકવેલ રકમ (રૂ.)", "રીમાર્કસ"
                    ),
                    defaultRowCount = 10,
                    numericSumCols = listOf(7, 8),
                    hasTotalRow = true
                )
            )
        )
    )

    fun formById(id: String): MonthlyReportFormSpec =
        ALL_FORMS.firstOrNull { it.id == id } ?: ALL_FORMS.first()

    fun createBlankDocument(
        spec: MonthlyReportFormSpec,
        monthKey: String,
        defaultRound: String = "ખોડિયાર રાઉન્ડ",
        defaultBeat: String = "",
        defaultOfficer: String = "",
        defaultDesignation: String = "વનરક્ષક"
    ): MonthlyReportDocument {
        val (fromD, toD) = monthBoundsDmy(monthKey)
        val mLabel = formatMonthLabelGu(monthKey)
        val today = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Calendar.getInstance().time)
        val initialFields = buildMap {
            put("officerName", defaultOfficer)
            put("designation", defaultDesignation)
            put("beatName", defaultBeat)
            put("monthName", mLabel)
            put("place", defaultRound.ifBlank { "ખોડિયાર રાઉન્ડ" })
            put("footerDate", today)
            put("offenseStatus", "નથી")
            put("timingNote", "નોંધ :- નાઈટ ડ્યુટીનો સમય સાંજે ૦૬:૦૦ થી સવારે ૦૬:૦૦ / રાત્રે ૧૧:૦૦ થી ૦૪:૦૦ કલાક સુધી.")
        }
        val tables = spec.tables.map { t ->
            val rows = if (t.fixedRows.isNotEmpty()) {
                t.fixedRows
            } else {
                emptyGrid(t.defaultRowCount, t.columns.size, autoSerial = t.id != "jhupda_table" && t.id != "sign_table" && t.id != "lion_obs_25")
            }
            MonthlyTableData(id = t.id, rows = rows)
        }
        return MonthlyReportDocument(
            monthKey = monthKey,
            formId = spec.id,
            kramank = spec.defaultKramankPrefix,
            roundName = defaultRound.ifBlank { "ખોડિયાર રાઉન્ડ" },
            beatName = defaultBeat,
            rangeName = RANGE_TITLE,
            dateStr = today,
            fromDate = fromD,
            toDate = toD,
            monthLabel = mLabel,
            senderName = defaultOfficer,
            senderDesignation = defaultDesignation,
            fields = initialFields,
            tables = tables
        )
    }

    /** Compute real-time numeric sums (`કુલ :-`) handling both ASCII & Gujarati digits. */
    fun computeColumnSums(tableSpec: MonthlyTableSpec, rows: List<List<String>>): Map<Int, Double> {
        if (!tableSpec.hasTotalRow || tableSpec.numericSumCols.isEmpty()) return emptyMap()
        val sums = mutableMapOf<Int, Double>()
        tableSpec.numericSumCols.forEach { col ->
            var sum = 0.0
            rows.forEach { row ->
                val raw = row.getOrNull(col)?.trim().orEmpty()
                val normalized = fromGujaratiDigits(raw).replace(",", "")
                val v = normalized.toDoubleOrNull()
                if (v != null && v.isFinite()) sum += v
            }
            sums[col] = sum
        }
        return sums
    }

    fun formatSum(v: Double): String {
        if (v == 0.0) return "0"
        return if (v % 1.0 == 0.0) String.format(Locale.US, "%.0f", v)
        else String.format(Locale.US, "%.2f", v)
    }
}
