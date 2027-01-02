package com.example.ui.monthlyreports

import android.text.Html

/**
 * Generates pure crisp White (`#FFFFFF`) A4 HTML with sharp Black (`#000000`) text and
 * `1px solid #000` grid borders — engineered for direct Government Xerox printing.
 * Form 24 produces 3 separate Landscape A4 pages (`પાના નંબર – ૧ / ૨ / ૩`).
 */
object MonthlyReportHtmlBuilder {

    private fun esc(raw: String): String =
        Html.escapeHtml(raw).replace("\n", "<br/>")

    private fun baseCss(isLandscape: Boolean, compactFontPx: Int): String {
        val pageSize = if (isLandscape) "A4 landscape" else "A4 portrait"
        return """
            <style>
              @page { size: $pageSize; margin: 7mm; }
              * { box-sizing: border-box; }
              html, body {
                margin: 0;
                padding: 0;
                background: #FFFFFF;
                color: #000000;
                font-family: 'Noto Sans Gujarati', 'Roboto', sans-serif;
                font-size: ${compactFontPx}px;
                line-height: 1.32;
              }
              .page {
                width: 100%;
                padding: 12px 14px;
                background: #FFFFFF;
                page-break-after: always;
              }
              .page:last-child { page-break-after: auto; }
              .gov-title {
                text-align: center;
                font-weight: 800;
                font-size: ${compactFontPx + 3}px;
                margin: 0 0 2px 0;
                color: #000000;
              }
              .gov-sub {
                text-align: center;
                font-weight: 700;
                font-size: ${compactFontPx + 1}px;
                margin: 0 0 8px 0;
                color: #000000;
              }
              .meta-row {
                display: flex;
                justify-content: space-between;
                align-items: baseline;
                margin: 4px 0 8px 0;
                font-weight: 600;
                gap: 10px;
              }
              table.grid {
                width: 100%;
                border-collapse: collapse;
                table-layout: fixed;
                margin-top: 6px;
              }
              table.grid th, table.grid td {
                border: 1px solid #000000;
                padding: 3px 3px;
                vertical-align: middle;
                word-wrap: break-word;
                overflow-wrap: anywhere;
                text-align: center;
                color: #000000;
              }
              table.grid th {
                font-weight: 700;
                background: #FFFFFF;
              }
              table.grid td.left, table.grid th.left { text-align: left; }
              table.grid tr.total-row td {
                font-weight: 800;
                border-top: 1.5px solid #000000;
                border-bottom: 1.5px solid #000000;
              }
              .letter-body {
                margin: 14px 4px;
                line-height: 1.85;
                font-size: ${compactFontPx + 2}px;
                text-align: justify;
              }
              .blank-line {
                display: inline-block;
                min-width: 90px;
                border-bottom: 1px solid #000000;
                padding: 0 4px;
                font-weight: 700;
                text-align: center;
              }
              .sign-block {
                margin-top: 26px;
                display: flex;
                justify-content: space-between;
                align-items: flex-end;
                font-weight: 700;
              }
              .sign-right { text-align: center; min-width: 200px; }
              .narrative-box {
                margin-top: 8px;
                border: 1px solid #000000;
                padding: 6px 8px;
                min-height: 36px;
              }
              .note-line {
                margin-top: 8px;
                font-size: ${compactFontPx}px;
                font-weight: 600;
              }
            </style>
        """.trimIndent()
    }

    /** Returns one standalone HTML document per A4 page (3 separate HTMLs for Form 24). */
    fun buildPageHtmls(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): List<String> {
        val isLandscape = spec.orientation == ReportOrientation.LANDSCAPE
        val sections = buildPageSections(doc, spec)
        return sections.mapIndexed { idx, body ->
            val fontPx = fontSizeFor(spec.id, idx)
            "<!DOCTYPE html><html lang='gu'><head><meta charset='utf-8'/>${baseCss(isLandscape, fontPx)}</head><body><div class='page'>$body</div></body></html>"
        }
    }

    /** Returns a single combined HTML document with CSS page breaks for Android PrintManager Xerox. */
    fun buildCombinedPrintHtml(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val isLandscape = spec.orientation == ReportOrientation.LANDSCAPE
        val fontPx = fontSizeFor(spec.id, 0)
        val sections = buildPageSections(doc, spec).joinToString("") { "<div class='page'>$it</div>" }
        return "<!DOCTYPE html><html lang='gu'><head><meta charset='utf-8'/>${baseCss(isLandscape, fontPx)}</head><body>$sections</body></html>"
    }

    private fun fontSizeFor(formId: String, pageIdx: Int): Int = when (formId) {
        "staff_attendance", "rojamdar_attendance" -> 7
        "lion_observation_25col" -> 8
        "form_24" -> if (pageIdx == 1) 7 else 8
        "patrak_3_case_disposal", "patrak_4_joint_patrol" -> 8
        "patrak_1_wildlife", "patrak_2_lion_water" -> 9
        "peshkadmi_kheriyat", "jungle_kheriyat" -> 12
        "sinh_gam_sampark" -> 9
        else -> 10
    }

    private fun buildPageSections(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): List<String> {
        return when (spec.id) {
            "peshkadmi_kheriyat" -> listOf(renderPeshkadmiKheriyat(doc))
            "jungle_kheriyat" -> listOf(renderJungleKheriyat(doc, spec))
            "danga_chakasni" -> listOf(renderDangaChakasni(doc, spec))
            "sinh_gam_sampark" -> listOf(renderSinhGamSampark(doc, spec))
            "form_24" -> listOf(
                renderForm24Page1(doc, spec),
                renderForm24Page2(doc, spec),
                renderForm24Page3(doc, spec)
            )
            "lion_observation_25col" -> listOf(renderLion25Col(doc, spec))
            "staff_attendance", "rojamdar_attendance" -> listOf(renderAttendance(doc, spec))
            "patrak_3_case_disposal" -> listOf(renderPatrak3(doc, spec))
            "night_duty_sheet" -> listOf(renderNightDuty(doc, spec))
            else -> spec.tables.map { tSpec ->
                val data = doc.tables.firstOrNull { it.id == tSpec.id }
                renderGenericTable(doc, spec, tSpec, data?.rows.orEmpty())
            }
        }
    }

    private fun renderPeshkadmiKheriyat(doc: MonthlyReportDocument): String {
        val officer = doc.fields["officerName"].orEmpty().ifBlank { doc.senderName }
        val beat = doc.fields["beatName"].orEmpty().ifBlank { doc.beatName }
        val month = doc.fields["monthName"].orEmpty().ifBlank { doc.monthLabel }
        val place = doc.fields["place"].orEmpty().ifBlank { doc.roundName }
        return """
            <div class='gov-title'>પેશકદમી/બાંધકામ અંગેનો ખેરીયત રીપોર્ટ</div>
            <div class='meta-row' style='margin-top:14px;'>
              <div>પ્રેષક :-<br/>${esc(officer.ifBlank { "________________" })}<br/>${esc(doc.senderDesignation.ifBlank { "વનરક્ષક" })}</div>
              <div>તા. ${esc(doc.dateStr.ifBlank { "____/____/____" })}</div>
            </div>
            <div style='margin-top:16px; line-height:1.6; font-weight:600;'>
              પ્રતિ,<br/>
              રેન્જ ફોરેસ્ટ ઓફિસર<br/>
              ડુંગર દક્ષિણ રેન્જ,<br/>
              જુનાગઢ.
            </div>
            <div style='margin-top:18px; font-weight:700;'>
              વિષય :- માહે ${esc(month.ifBlank { "____________" })} ના અંતે પેશકદમી/બાંધકામ અંગેનો ખેરીયત રીપોર્ટ મોકલવા બાબત.
            </div>
            <div class='letter-body'>
              આથી હું નીચે સહી કરનાર <span class='blank-line'>${esc(officer)}</span>, રાઉન્ડ <span class='blank-line'>${esc(doc.roundName)}</span>, બીટ <span class='blank-line'>${esc(beat)}</span>, ડુંગર દક્ષિણ રેન્જ, જુનાગઢ પ્રમાણપત્ર આપું છું કે મારા કાર્યક્ષેત્રના જંગલ વિસ્તારમાં માહે <span class='blank-line'>${esc(month)}</span> દરમ્યાન કોઈપણ પ્રકારની નવી પેશકદમી કે ગેરકાયદેસર બાંધકામ થયેલ નથી. જેની આપ સાહેબને જાણ થવા વિનંતી છે.
            </div>
            <div class='sign-block' style='margin-top:60px;'>
              <div>મુકામ :- ${esc(place)}<br/>તારીખ :- ${esc(doc.dateStr)}</div>
              <div class='sign-right'>સહી<br/><br/>( ${esc(officer.ifBlank { "____________" })} )<br/>${esc(doc.senderDesignation.ifBlank { "વનરક્ષક" })}, ${esc(doc.roundName)}<br/>ડુંગર દક્ષિણ રેન્જ, જુનાગઢ.</div>
            </div>
        """.trimIndent()
    }

    private fun renderJungleKheriyat(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables.first()
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val officer = doc.fields["officerName"].orEmpty().ifBlank { doc.senderName }
        val desig = doc.fields["designation"].orEmpty().ifBlank { doc.senderDesignation }
        val status = doc.fields["offenseStatus"].orEmpty().ifBlank { "નથી" }
        val place = doc.fields["place"].orEmpty().ifBlank { doc.roundName }
        val fDate = doc.fields["footerDate"].orEmpty().ifBlank { doc.dateStr }
        val bodyRows = rows.joinToString("") { r ->
            "<tr><td style='width:8%;height:26px;'>${esc(r.getOrNull(0).orEmpty())}</td><td style='width:24%;'>${esc(r.getOrNull(1).orEmpty())}</td><td style='width:28%;'>${esc(r.getOrNull(2).orEmpty())}</td><td class='left' style='width:40%;'>${esc(r.getOrNull(3).orEmpty())}</td></tr>"
        }
        return """
            <div class='gov-title'>જંગલ ખેરીયત રીપોર્ટ</div>
            <div class='meta-row'>
              <div>ક્રમાંક :- ${esc(doc.kramank.ifBlank { "ઈલબ/અ/   /  -" })}</div>
              <div>તા. ${esc(fDate)}</div>
            </div>
            <div class='letter-body' style='margin:10px 2px;'>
              આથી પ્રમાણપત્ર આપવામાં આવે છે કે શ્રી <span class='blank-line'>${esc(officer)}</span>, હોદ્દો <span class='blank-line'>${esc(desig)}</span>, ${esc(doc.roundName)} ના કાર્યક્ષેત્રમાં માહે <span class='blank-line'>${esc(doc.monthLabel)}</span> દરમ્યાન આર્ટીકલ-૬ (એમ/એન) મુજબ જંગલ નિરીક્ષણ કરવામાં આવેલ છે અને નીચે દર્શાવ્યા સિવાય કોઈ ગુન્હાહિત કૃત્ય બનેલ <span class='blank-line'>${esc(status)}</span>.
            </div>
            <table class='grid'>
              <thead><tr><th>અ.નં.</th><th>પ્રથમ ગુન્હા રીપોર્ટ નંબર</th><th>રાઉન્ડ ગુન્હા નંબર/સ્થળ</th><th>ગુન્હાનો પ્રકાર/મુદ્દામાલની વિગત</th></tr></thead>
              <tbody>$bodyRows</tbody>
            </table>
            <div class='sign-block' style='margin-top:24px;'>
              <div>મુકામ :- ${esc(place)}<br/>તારીખ :- ${esc(fDate)}</div>
              <div class='sign-right'>સહી<br/><br/>( ${esc(officer.ifBlank { "____________" })} )<br/>${esc(desig)}, ${esc(doc.roundName)}<br/>ડુંગર દક્ષિણ રેન્જ, જુનાગઢ.</div>
            </div>
        """.trimIndent()
    }

    private fun renderDangaChakasni(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val t1Spec = spec.tables[0]
        val t2Spec = spec.tables[1]
        val t3Spec = spec.tables[2]
        val r1 = doc.tables.firstOrNull { it.id == t1Spec.id }?.rows.orEmpty()
        val r2 = doc.tables.firstOrNull { it.id == t2Spec.id }?.rows.orEmpty()
        val r3 = doc.tables.firstOrNull { it.id == t3Spec.id }?.rows.orEmpty()
        val sums2 = MonthlyReportCatalog.computeColumnSums(t2Spec, r2)
        return """
            <div class='gov-title'>વન્યપ્રાણી સુરક્ષા અંગે દંગા ચકાસણીનું રોજકામ</div>
            <div class='meta-row'>
              <div>ક્રમાંક :- ${esc(doc.kramank.ifBlank { "અ/વપસ/   /  -" })}</div>
              <div>તા. ${esc(doc.dateStr)}</div>
            </div>
            <div class='meta-row'>
              <div>સ્થળ :- ${esc(doc.fields["place"].orEmpty())}</div>
              <div>ગામ :- ${esc(doc.fields["village"].orEmpty())}</div>
              <div>તાલુકો :- ${esc(doc.fields["taluka"].orEmpty())}</div>
            </div>
            <div style='font-weight:700; margin-top:6px;'>${esc(t1Spec.title)}</div>
            <table class='grid'>
              <thead><tr>${t1Spec.columns.joinToString("") { "<th>${esc(it)}</th>" }}</tr></thead>
              <tbody>${r1.joinToString("") { row -> "<tr>${t1Spec.columns.indices.joinToString("") { c -> "<td style='height:22px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}</tbody>
            </table>
            <div style='font-weight:700; margin-top:8px;'>${esc(t2Spec.title)}</div>
            <table class='grid'>
              <thead><tr>${t2Spec.columns.joinToString("") { "<th>${esc(it)}</th>" }}</tr></thead>
              <tbody>
                ${r2.joinToString("") { row -> "<tr>${t2Spec.columns.indices.joinToString("") { c -> "<td style='height:22px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                <tr class='total-row'>${t2Spec.columns.indices.joinToString("") { c -> "<td>${esc(if (c == 0) "કુલ: ${MonthlyReportCatalog.formatSum(sums2[0] ?: 0.0)}" else MonthlyReportCatalog.formatSum(sums2[c] ?: 0.0))}</td>" }}</tr>
              </tbody>
            </table>
            <div class='narrative-box'><b>કામ ની વિગત ટુંકમાં :-</b> ${esc(doc.fields["workDetails"].orEmpty())}</div>
            <div class='narrative-box'><b>જે સ્થળે દંગાવાસીઓ કામ કરતા હોય તે માલીક/સંસ્થા નું નામ સરનામું તથા ફોન નંબર :-</b> ${esc(doc.fields["ownerDetails"].orEmpty())}</div>
            <div class='narrative-box'><b>દંગા ચકાસણી દરમ્યાન મળી આવેલ વન્યપ્રાણી તથા તેના અવશેષ તેમજ હથિયાર ની ટુંક માં વિગત :-</b> ${esc(doc.fields["wildlifeWeaponsDetails"].orEmpty())}</div>
            <div style='font-weight:700; margin-top:10px;'>${esc(t3Spec.title)}</div>
            <table class='grid'>
              <thead><tr>${t3Spec.columns.joinToString("") { "<th>${esc(it)}</th>" }}</tr></thead>
              <tbody>${r3.joinToString("") { row -> "<tr>${t3Spec.columns.indices.joinToString("") { c -> "<td style='height:26px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}</tbody>
            </table>
        """.trimIndent()
    }

    private fun renderSinhGamSampark(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables.first()
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val headers = listOf(
            "અનું.", "રાઉન્ડનું નામ", "સંપર્ક કરેલ ગામનું નામ", "સંપર્ક ની તારીખ",
            "સંપર્ક કરેલ વ્યકિત આગેવાનનું નામ", "સંપર્ક કરેલ કર્મચારીનું નામ", "રીમાર્કસ"
        )
        return """
            <div class='gov-title'>સિંહના રક્ષણ અંગે સંપર્ક કરેલ ગામોનું પત્રક</div>
            <div class='meta-row'>
              <div>ક્રમાંક :- ${esc(doc.kramank.ifBlank { "અ/વપસ/   /  -" })}</div>
              <div>માસ :- ${esc(doc.monthLabel)}</div>
              <div>રેન્જ :- ${esc(doc.rangeName)}</div>
            </div>
            <table class='grid'>
              <thead>
                <tr>${headers.joinToString("") { "<th>${esc(it)}</th>" }}</tr>
                <tr>${(1..7).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row ->
            "<tr>${(0..6).joinToString("") { c -> "<td style='height:20px;' class='${if (c == 2 || c == 4 || c == 5) "left" else ""}'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>"
        }}
              </tbody>
            </table>
            <div class='sign-block' style='margin-top:16px;'>
              <div>તારીજ :- ${esc(doc.fields["footerDate"].orEmpty().ifBlank { doc.dateStr })}<br/>કુલ ગામ :- ${esc(doc.fields["totalVillages"].orEmpty())}<br/>કુલ વ્યકિત :- ${esc(doc.fields["totalPersons"].orEmpty())}</div>
              <div class='sign-right'>રાઉન્ડ ફોરેસ્ટર<br/>${esc(doc.roundName)}<br/>ડુંગર દક્ષિણ રેન્જ, જુનાગઢ.</div>
            </div>
        """.trimIndent()
    }

    private fun renderForm24Page1(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables[0]
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val totalRow = "<tr class='total-row'><td colspan='4'>કુલ :-</td>" +
            (4..15).joinToString("") { c -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>" } +
            "<td></td></tr>"
        return """
            <div class='gov-title'>ફોર્મ નંબર :- ૨૪ (જુનું ફોર્મ નંબર : ૯) — પાના નંબર – ૧</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div><div>તા. ${esc(doc.fromDate)} થી ${esc(doc.toDate)}</div></div>
            <table class='grid'>
              <thead>
                <tr>
                  <th rowspan='2' style='width:3%;'>અ.નં.</th>
                  <th rowspan='2' style='width:7%;'>રાઉન્ડનું નામ</th>
                  <th rowspan='2' style='width:9%;'>ડેપોનું નામ / રાઉન્ડ ગુન્હા નંબર</th>
                  <th rowspan='2' style='width:4%;'>વર્ષ</th>
                  <th colspan='6'>શરૂઆતની સિલક</th>
                  <th colspan='6'>માસ દરમ્યાન જમા</th>
                  <th rowspan='2' style='width:8%;'>રીમાર્કસ/નોંધ</th>
                </tr>
                <tr>
                  <th>સાગી ઈ. ઘ.મી.</th><th>પંચરાઉ ઈ. ઘ.મી.</th><th>જલાઉ ક્વી.</th><th>વાંસ નંગ</th><th>કોલસા બોરી</th><th>અન્ય</th>
                  <th>સાગી ઈ. ઘ.મી.</th><th>પંચરાઉ ઈ. ઘ.મી.</th><th>જલાઉ ક્વી.</th><th>વાંસ નંગ</th><th>કોલસા બોરી</th><th>અન્ય</th>
                </tr>
                <tr>${(1..17).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${(0 until 17).joinToString("") { c -> "<td style='height:22px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalRow
              </tbody>
            </table>
        """.trimIndent()
    }

    private fun renderForm24Page2(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables[1]
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val totalRow = "<tr class='total-row'><td colspan='2'>કુલ :-</td>" +
            (2..19).joinToString("") { c -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>" } +
            "<td colspan='2'></td></tr>"
        return """
            <div class='gov-title'>ફોર્મ નંબર :- ૨૪ (જુનું ફોર્મ નંબર : ૯) — પાના નંબર – ૨</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead>
                <tr>
                  <th rowspan='2' style='width:3%;'>અ.નં.</th>
                  <th rowspan='2' style='width:6%;'>રાઉન્ડનું નામ</th>
                  <th colspan='6'>કુલ જમા</th>
                  <th colspan='6'>માસ દરમ્યાન નિકાલ</th>
                  <th colspan='6'>આખરની સિલક</th>
                  <th rowspan='2'>નોંધ</th>
                  <th rowspan='2'>રીમાર્કસ</th>
                </tr>
                <tr>
                  <th>સાગી</th><th>પંચરાઉ</th><th>જલાઉ</th><th>વાંસ</th><th>કોલસા</th><th>અન્ય</th>
                  <th>સાગી</th><th>પંચરાઉ</th><th>જલાઉ</th><th>વાંસ</th><th>કોલસા</th><th>અન્ય</th>
                  <th>સાગી</th><th>પંચરાઉ</th><th>જલાઉ</th><th>વાંસ</th><th>કોલસા</th><th>અન્ય</th>
                </tr>
                <tr>${(1..22).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${(0 until 22).joinToString("") { c -> "<td style='height:22px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalRow
              </tbody>
            </table>
        """.trimIndent()
    }

    private fun renderForm24Page3(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables[2]
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val totalRow = "<tr class='total-row'><td colspan='2'>કુલ :-</td>" +
            (2..8).joinToString("") { c -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>" } +
            "<td></td></tr>"
        return """
            <div class='gov-title'>ફોર્મ નંબર :- ૨૪ (જુનું ફોર્મ નંબર : ૯) — પાના નંબર – ૩</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead>
                <tr>
                  <th>અ.નં.</th><th>રાઉન્ડનું નામ</th><th>સાગી ઈમારતી ઘ.મી.</th><th>પંચરાઉ ઈમારતી ઘ.મી.</th>
                  <th>જલાઉ ક્વી.</th><th>વાંસ નંગ</th><th>કોલસા બોરી</th><th>અન્ય</th>
                  <th>હરાજીમાં ઉપજેલ રકમ</th><th>દાવે માલ પડતર રહેવાના કારણો</th>
                </tr>
                <tr>${(1..10).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${(0 until 10).joinToString("") { c -> "<td style='height:24px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalRow
              </tbody>
            </table>
            <div class='sign-block'><div></div><div class='sign-right'>રાઉન્ડ ફોરેસ્ટર / રેન્જ ફોરેસ્ટ ઓફિસર<br/>${esc(doc.rangeName)}</div></div>
        """.trimIndent()
    }

    private fun renderLion25Col(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables.first()
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val totalRow = "<tr class='total-row'><td colspan='4'>કુલ :-</td>" +
            (4..23).joinToString("") { c -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>" } +
            "<td></td></tr>"
        return """
            <div class='gov-title'>સિંહ અવલોકન અંગેની વિગત દર્શાવતું પત્રક : જુનાગઢ વન વિભાગ, જુનાગઢ.</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>રાઉન્ડ :- ${esc(doc.roundName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead>
                <tr>
                  <th rowspan='2'>તારીખ</th><th rowspan='2'>રેન્જ</th><th rowspan='2'>રાઉન્ડ</th><th rowspan='2'>બીટ</th>
                  <th colspan='3'>બચ્ચા</th><th colspan='3'>જુવે.</th><th colspan='2'>સબ એડ.</th>
                  <th colspan='2'>થ્રી પ્લસ</th><th colspan='2'>પ્રાઈમ લુઝ</th><th colspan='2'>પોસ્ટ પ્રા.</th>
                  <th colspan='2'>વૃદ્ધ</th><th colspan='4'>કુલ</th><th rowspan='2'>રીમાર્કસ</th>
                </tr>
                <tr>
                  <th>M</th><th>F</th><th>U</th><th>M</th><th>F</th><th>U</th><th>M</th><th>F</th>
                  <th>M</th><th>F</th><th>M</th><th>F</th><th>M</th><th>F</th><th>M</th><th>F</th>
                  <th>M</th><th>F</th><th>U</th><th>કુલ</th>
                </tr>
                <tr>${(1..25).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${(0 until 25).joinToString("") { c -> "<td style='height:22px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalRow
              </tbody>
            </table>
        """.trimIndent()
    }

    private fun renderAttendance(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables.first()
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val colCount = tSpec.columns.size
        val totalRow = "<tr class='total-row'><td colspan='35'>કુલ :-</td>" +
            (35..38).joinToString("") { c -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>" } +
            "<td></td></tr>"
        return """
            <div class='gov-title'>${esc(spec.title)}</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>રાઉન્ડ :- ${esc(doc.roundName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead>
                <tr>
                  <th rowspan='2' style='width:2.5%;'>અનું.</th>
                  <th rowspan='2' style='width:9%;'>કર્મચારીનું નામ</th>
                  <th rowspan='2' style='width:6%;'>હોદ્દો</th>
                  <th rowspan='2' style='width:6%;'>રાઉન્ડ/બીટ</th>
                  <th colspan='31'>તારીખ (૧ થી ૩૧)</th>
                  <th rowspan='2'>હાજર દિવસ</th>
                  <th rowspan='2'>રજાના દિવસ</th>
                  <th rowspan='2'>ગેરહાજર દિવસ</th>
                  <th rowspan='2'>કુલ દિવસ</th>
                  <th rowspan='2' style='width:5%;'>રીમાર્કસ</th>
                </tr>
                <tr>${(1..31).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${(0 until colCount).joinToString("") { c -> "<td class='${if (c == 1) "left" else ""}' style='height:20px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalRow
              </tbody>
            </table>
            <div class='sign-block'><div>તારીખ :- ${esc(doc.dateStr)}</div><div class='sign-right'>રાઉન્ડ ફોરેસ્ટર<br/>${esc(doc.roundName)}</div></div>
        """.trimIndent()
    }

    private fun renderPatrak3(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables.first()
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val totalRow = "<tr class='total-row'><td>કુલ</td>" +
            (1..12).joinToString("") { c -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>" } +
            "<td></td></tr>"
        return """
            <div class='gov-title'>${esc(spec.title)}</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>રાઉન્ડ :- ${esc(doc.roundName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead>
                <tr>
                  <th rowspan='2'>અ.નં.</th>
                  <th colspan='3'>શરૂઆતમાં પડતર</th>
                  <th colspan='3'>માસ દરમ્યાન નોંધાયેલ</th>
                  <th colspan='3'>નિકાલ થયેલ</th>
                  <th colspan='3'>આખરે પડતર</th>
                  <th rowspan='2'>નોંધ</th>
                </tr>
                <tr>
                  <th>ખાતા</th><th>કોર્ટ</th><th>કુલ</th>
                  <th>ખાતા</th><th>કોર્ટ</th><th>કુલ</th>
                  <th>ખાતા</th><th>કોર્ટ</th><th>કુલ</th>
                  <th>ખાતા</th><th>કોર્ટ</th><th>કુલ</th>
                </tr>
                <tr>${(1..14).joinToString("") { "<th>$it</th>" }}</tr>
              </thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${(0 until 14).joinToString("") { c -> "<td style='height:22px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalRow
              </tbody>
            </table>
        """.trimIndent()
    }

    private fun renderNightDuty(doc: MonthlyReportDocument, spec: MonthlyReportFormSpec): String {
        val tSpec = spec.tables.first()
        val rows = doc.tables.firstOrNull { it.id == tSpec.id }?.rows.orEmpty()
        val timingNote = doc.fields["timingNote"].orEmpty()
            .ifBlank { "નોંધ :- નાઈટ ડ્યુટીનો સમય સાંજે ૦૬:૦૦ થી સવારે ૦૬:૦૦ / રાત્રે ૧૧:૦૦ થી ૦૪:૦૦ કલાક સુધી." }
        return """
            <div class='gov-title'>નાઈટ ડ્યુટી દર્શાવતું પત્રક</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>રાઉન્ડ :- ${esc(doc.roundName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead><tr>${tSpec.columns.joinToString("") { "<th>${esc(it)}</th>" }}</tr></thead>
              <tbody>${rows.joinToString("") { row -> "<tr>${tSpec.columns.indices.joinToString("") { c -> "<td class='${if (c == 1 || c == 3) "left" else ""}' style='height:24px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}</tbody>
            </table>
            <div class='note-line'>${esc(timingNote)}</div>
            <div class='sign-block'><div>તારીખ :- ${esc(doc.dateStr)}</div><div class='sign-right'>રાઉન્ડ ફોરેસ્ટર<br/>${esc(doc.roundName)}</div></div>
        """.trimIndent()
    }

    private fun renderGenericTable(
        doc: MonthlyReportDocument,
        spec: MonthlyReportFormSpec,
        tSpec: MonthlyTableSpec,
        rows: List<List<String>>
    ): String {
        val sums = MonthlyReportCatalog.computeColumnSums(tSpec, rows)
        val totalHtml = if (tSpec.hasTotalRow) {
            "<tr class='total-row'>" + tSpec.columns.indices.joinToString("") { c ->
                when {
                    c == 0 -> "<td>કુલ :-</td>"
                    c in tSpec.numericSumCols -> "<td>${MonthlyReportCatalog.formatSum(sums[c] ?: 0.0)}</td>"
                    else -> "<td></td>"
                }
            } + "</tr>"
        } else ""
        return """
            <div class='gov-title'>${esc(spec.title)}</div>
            <div class='meta-row'><div>રેન્જ :- ${esc(doc.rangeName)}</div><div>રાઉન્ડ :- ${esc(doc.roundName)}</div><div>માસ :- ${esc(doc.monthLabel)}</div></div>
            <table class='grid'>
              <thead><tr>${tSpec.columns.joinToString("") { "<th>${esc(it)}</th>" }}</tr></thead>
              <tbody>
                ${rows.joinToString("") { row -> "<tr>${tSpec.columns.indices.joinToString("") { c -> "<td class='${if (tSpec.columns[c].contains("વિગત") || tSpec.columns[c].contains("નામ") || tSpec.columns[c].contains("સ્થળ")) "left" else ""}' style='height:24px;'>${esc(row.getOrNull(c).orEmpty())}</td>" }}</tr>" }}
                $totalHtml
              </tbody>
            </table>
            <div class='sign-block'><div>તારીખ :- ${esc(doc.dateStr)}</div><div class='sign-right'>રાઉન્ડ ફોરેસ્ટર<br/>${esc(doc.roundName)}</div></div>
        """.trimIndent()
    }
}
