package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.local.FloraFieldObservationEntity
import com.example.data.local.FloraPhotoEntity
import com.example.data.local.FloraResearchProfileEntity
import com.example.data.model.BiodiversityCatalogs
import com.example.data.model.FloraDeepResearchPayload
import com.example.data.model.FloraPhenologyCalendar
import com.example.data.model.FloraPhenologyEvent
import com.example.data.model.FloraPhotoCategory
import com.example.data.model.FloraPhotoSourceType
import java.io.File
import java.io.OutputStream
import java.util.Locale

object FloraEncyclopediaExporter {

    fun buildFloraEncyclopediaExcelTable(
        profiles: List<FloraResearchProfileEntity>,
        observations: List<FloraFieldObservationEntity>,
        photos: List<FloraPhotoEntity>
    ): Pair<List<String>, List<List<String>>> {
        val headers = listOf(
            "Unique Tree ID", "ગુજરાતી નામ", "English Name", "Scientific Name",
            "સ્થાનિક નામ", "હિન્દી નામ", "સંસ્કૃત નામ", "Family", "Genus", "Species", "Subspecies",
            "Synonyms", "Native/Introduced", "વૃક્ષનો પ્રકાર", "ઊંચાઈ", "થડ વ્યાસ", "Girth",
            "સરેરાશ ઉંમર", "મહત્તમ આયુષ્ય", "મૂળ રચના", "થડ રચના", "છાલ", "પાંદડાં આકાર",
            "પાંદડાં કદ", "પાંદડાં ગોઠવણી", "ફૂલ રચના", "ફળ રચના", "બીજ રચના", "વૃદ્ધિ દર",
            "ભારત વિતરણ", "ગુજરાત વિતરણ", "સૌરાષ્ટ્ર વિતરણ", "ગીર/ગીરનાર ઉપલબ્ધતા",
            "કુદરતી રહેઠાણ", "જંગલ પ્રકાર", "જમીન પ્રકાર", "જમીન pH", "વરસાદ", "તાપમાન",
            "ઊંચાઈ (Altitude)", "પાણી જરૂરિયાત", "દુષ્કાળ સહનશક્તિ",
            "ફૂલ મહિના", "ફળ મહિના", "પાનખર મહિના", "નવાં પાન મહિના",
            "Carbon Sequestration", "ધોવાણ નિયંત્રણ", "જમીન ફળદ્રુપતા", "પરાગનયન",
            "મધમાખી મહત્ત્વ", "પતંગિયા મહત્ત્વ", "પક્ષી ઉપયોગ", "સસ્તન ઉપયોગ",
            "આયુર્વેદિક ઉપયોગ", "પરંપરાગત ઉપયોગ", "લાકડાનો ઉપયોગ", "આર્થિક મહત્ત્વ", "ઔષધીય સંદર્ભો",
            "IUCN Status", "CITES Status", "દુર્લભ/સ્થાનિક", "Endemic Status", "મુખ્ય જોખમો",
            "રોગ/જીવાત", "કુદરતી પુનઃઉત્પાદન", "સંરક્ષણ પદ્ધતિ", "પુનઃવનીકરણ ઉપયોગિતા",
            "ફિલ્ડ અવલોકન સંખ્યા", "અધિકૃત ફોટા", "સંદર્ભ ફોટા", "ચકાસણી સ્થિતિ", "છેલ્લું અપડેટ"
        )

        val rows = profiles.map { p ->
            val cal = FloraPhenologyCalendar.fromJson(p.phenologyJson)
            fun monthsLabel(months: Set<Int>): String =
                if (months.isEmpty()) "અજ્ઞાત"
                else months.sorted().joinToString(", ") { BiodiversityCatalogs.gujaratiMonths[it - 1] }

            val treeObs = observations.filter { it.treeId == p.id }
            val treePhotos = photos.filter { it.treeId == p.id }
            val officialCount = treePhotos.count { it.photoSourceType == FloraPhotoSourceType.OFFICIAL_FIELD.code }
            val refCount = treePhotos.count { it.photoSourceType == FloraPhotoSourceType.REFERENCE.code }

            listOf(
                p.id, p.gujaratiName, p.englishName, p.scientificName,
                p.localName, p.hindiName, p.sanskritName, p.family, p.genus, p.speciesEpithet, p.subspecies,
                p.synonyms, p.nativeStatus, p.treeType, p.heightRange, p.trunkDiameter, p.girth,
                p.avgAge, p.maxLifespan, p.rootStructure, p.trunkStructure, p.barkDesc, p.leafShape,
                p.leafSize, p.leafArrangement, p.flowerStructure, p.fruitStructure, p.seedStructure, p.growthRate,
                p.indiaDistribution, p.gujaratDistribution, p.saurashtraDistribution,
                p.girGirnarAvailability + if (!p.girGirnarLocalVerified) " (ચકાસણી બાકી)" else "",
                p.naturalHabitat, p.forestType, p.soilType, p.soilPh, p.rainfallReq, p.tempTolerance,
                p.altitudeRange, p.waterReq, p.droughtTolerance,
                monthsLabel(cal.floweringMonths), monthsLabel(cal.fruitingMonths),
                monthsLabel(cal.leafFallMonths), monthsLabel(cal.newLeavesMonths),
                p.carbonSequestration, p.erosionControl, p.soilFertility, p.pollinationValue,
                p.beeImportance, p.butterflyImportance, p.birdUse, p.mammalUse,
                p.ayurvedicUse, p.traditionalUse, p.timberUse, p.economicImportance, p.medicinalReferences,
                p.iucnStatus, p.citesStatus, p.rarityStatus, p.endemicStatus, p.mainThreats,
                p.diseasesPests, p.naturalRegeneration, p.conservationMethods, p.afforestationUse,
                treeObs.size.toString(), officialCount.toString(), refCount.toString(),
                p.researchVerifiedStatus, p.researchLastUpdated
            ).map { it.ifBlank { "-" } }
        }
        return headers to rows
    }

    fun writeSingleTreePdf(
        context: Context,
        outputStream: OutputStream,
        profile: FloraResearchProfileEntity,
        photos: List<FloraPhotoEntity>,
        observations: List<FloraFieldObservationEntity>
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 30f
        val contentWidth = (pageWidth - margin * 2).toInt()

        val gujTypeface = try {
            ResourcesCompat.getFont(context, R.font.noto_serif_gujarati) ?: Typeface.SANS_SERIF
        } catch (_: Exception) {
            Typeface.SANS_SERIF
        }

        val headerBg = Paint().apply { color = Color.rgb(11, 54, 36) }
        val goldLine = Paint().apply { color = Color.rgb(180, 138, 45); strokeWidth = 2f }
        val sectionBg = Paint().apply { color = Color.rgb(236, 245, 239) }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(235, 209, 126)
            textSize = 9.5f
            typeface = gujTypeface
        }
        val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(11, 54, 36)
            textSize = 11f
            typeface = Typeface.create(gujTypeface, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9f
            typeface = gujTypeface
        }

        var pageNum = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas

        fun drawPageHeader(c: Canvas) {
            c.drawRect(0f, 0f, pageWidth.toFloat(), 76f, headerBg)
            c.drawLine(0f, 76f, pageWidth.toFloat(), 76f, goldLine)
            c.drawText("ગુજરાત વન વિભાગ • Digital Botanical Encyclopedia (PBR Flora)", margin, 23f, subPaint)
            val fullTitle = "${profile.gujaratiName} ${if (profile.englishName.isNotBlank()) "(${profile.englishName})" else ""}".trim()
            val safeTitle = if (fullTitle.length > 52) fullTitle.take(49) + "..." else fullTitle
            c.drawText(safeTitle, margin, 44f, titlePaint)
            val subLine = "${profile.scientificName.ifBlank { "વૈજ્ઞાનિક નામ બાકી" }} • ID: ${profile.id.take(28)}"
            c.drawText(if (subLine.length > 72) subLine.take(69) + "..." else subLine, margin, 64f, subPaint)
        }

        fun drawPageFooter(c: Canvas, num: Int) {
            c.drawText("Generated by Khodiyar Round", margin, pageHeight - 12f, bodyPaint)
            c.drawText("પાનું $num", pageWidth - margin - 44f, pageHeight - 12f, bodyPaint)
        }

        drawPageHeader(canvas)
        var y = 94f

        fun newPage() {
            drawPageFooter(canvas, pageNum)
            pdf.finishPage(page)
            pageNum++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            drawPageHeader(canvas)
            y = 94f
        }

        fun ensureSpace(needed: Float) {
            if (y + needed > pageHeight - 34f) newPage()
        }

        fun drawSectionHeader(title: String) {
            ensureSpace(26f)
            canvas.drawRect(margin, y, pageWidth - margin, y + 20f, sectionBg)
            canvas.drawText(title, margin + 8f, y + 14f, headingPaint)
            y += 28f
        }

        fun drawWrapped(text: String) {
            if (text.isBlank()) return
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, bodyPaint, contentWidth - 12)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(2f, 1.05f)
                .build()
            val h = layout.height.toFloat() + 6f
            ensureSpace(h)
            canvas.save()
            canvas.translate(margin + 6f, y)
            layout.draw(canvas)
            canvas.restore()
            y += h
        }

        fun drawPair(label: String, value: String) {
            if (value.isNotBlank()) drawWrapped("$label: $value")
        }

        // A. Identity
        drawSectionHeader("A. વૈજ્ઞાનિક ઓળખ (Botanical Identity)")
        drawPair("ગુજરાતી / English", "${profile.gujaratiName} / ${profile.englishName.ifBlank { "-" }}")
        drawPair("વૈજ્ઞાનિક નામ", profile.scientificName)
        drawPair("સ્થાનિક / હિન્દી / સંસ્કૃત", listOf(profile.localName, profile.hindiName, profile.sanskritName).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("Family / Genus / Species", "${profile.family.ifBlank { "-" }} / ${profile.genus.ifBlank { "-" }} / ${profile.speciesEpithet.ifBlank { "-" }}")
        drawPair("Synonyms", profile.synonyms)
        drawPair("Native / Introduced", profile.nativeStatus)
        drawPair("Taxonomic Classification", profile.taxonomicClassification)

        // B. Morphology
        drawSectionHeader("B. બાહ્ય લક્ષણો (Detailed Morphology)")
        drawPair("પ્રકાર અને ઊંચાઈ", listOf(profile.treeType, profile.heightRange).filter { it.isNotBlank() }.joinToString(" • "))
        drawPair("થડ વ્યાસ / Girth", listOf(profile.trunkDiameter, profile.girth).filter { it.isNotBlank() }.joinToString(" • "))
        drawPair("ઉંમર / આયુષ્ય", listOf(profile.avgAge, profile.maxLifespan).filter { it.isNotBlank() }.joinToString(" • "))
        drawPair("મૂળ / થડ / છાલ", listOf(profile.rootStructure, profile.trunkStructure, profile.barkDesc).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("પાંદડાં", listOf(profile.leafShape, profile.leafSize, profile.leafArrangement).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("ફૂલ / ફળ / બીજ", listOf(profile.flowerStructure, profile.fruitStructure, profile.seedStructure).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("વૃદ્ધિ દર", profile.growthRate)

        // C. Habitat
        drawSectionHeader("C. રહેઠાણ અને વિતરણ (Habitat & Distribution)")
        drawPair("ભારત", profile.indiaDistribution)
        drawPair("ગુજરાત / સૌરાષ્ટ્ર", listOf(profile.gujaratDistribution, profile.saurashtraDistribution).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("ગીર / ગીરનાર ઉપલબ્ધતા", profile.girGirnarAvailability + if (!profile.girGirnarLocalVerified) " (સ્થાનિક ચકાસણી બાકી)" else " (પ્રમાણિત)")
        drawPair("રહેઠાણ / જંગલ પ્રકાર", listOf(profile.naturalHabitat, profile.forestType).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("જમીન / pH / વરસાદ", listOf(profile.soilType, profile.soilPh, profile.rainfallReq).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("તાપમાન / ઊંચાઈ / પાણી", listOf(profile.tempTolerance, profile.altitudeRange, profile.waterReq, profile.droughtTolerance).filter { it.isNotBlank() }.joinToString(" | "))

        // D. Seasonal Calendar
        drawSectionHeader("D. 12 મહિનાનું ઋતુચક્ર (Phenology Calendar)")
        val cal = FloraPhenologyCalendar.fromJson(profile.phenologyJson)
        FloraPhenologyEvent.entries.forEach { ev ->
            val ms = cal.monthsFor(ev)
            val txt = if (ms.isEmpty()) "અજ્ઞાત" else ms.sorted().joinToString(", ") { BiodiversityCatalogs.gujaratiMonths[it - 1] }
            drawPair(ev.gujaratiLabel, txt)
        }

        // E & F. Ecological & Medicinal
        drawSectionHeader("E. પર્યાવરણીય મહત્ત્વ (Ecological Importance)")
        drawPair("Carbon / ધોવાણ / ફળદ્રુપતા", listOf(profile.carbonSequestration, profile.erosionControl, profile.soilFertility).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("પરાગનયન / મધમાખી / પતંગિયા", listOf(profile.pollinationValue, profile.beeImportance, profile.butterflyImportance).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("પક્ષી અને સસ્તન ઉપયોગ", listOf(profile.birdUse, profile.mammalUse, profile.wildlifeRelations).filter { it.isNotBlank() }.joinToString(" | "))

        drawSectionHeader("F. ઔષધીય અને આર્થિક મહત્ત્વ")
        drawPair("આયુર્વેદિક / પરંપરાગત", listOf(profile.ayurvedicUse, profile.traditionalUse).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("ભાગોનો ઉપયોગ", listOf(profile.leafUse, profile.barkUse, profile.rootUse, profile.flowerUse, profile.fruitSeedUse).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("લાકડું / આર્થિક", listOf(profile.timberUse, profile.economicImportance).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("વૈજ્ઞાનિક સંદર્ભો", profile.medicinalReferences)

        // G. Conservation
        drawSectionHeader("G. સંરક્ષણ અને જોખમો (Conservation & Threats)")
        drawPair("IUCN / CITES", "${profile.iucnStatus.ifBlank { "ચકાસણી બાકી" }} | CITES: ${profile.citesStatus.ifBlank { "ચકાસણી બાકી" }}")
        drawPair("દુર્લભ / Endemic", listOf(profile.rarityStatus, profile.endemicStatus).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("જોખમો / રોગ-જીવાત", listOf(profile.mainThreats, profile.diseasesPests).filter { it.isNotBlank() }.joinToString(" | "))
        drawPair("પુનઃઉત્પાદન / સંરક્ષણ / પુનઃવનીકરણ", listOf(profile.naturalRegeneration, profile.conservationMethods, profile.afforestationUse).filter { it.isNotBlank() }.joinToString(" | "))

        // Research References
        val research = FloraDeepResearchPayload.fromJson(profile.aiResearchJson)
        if (research != null) {
            drawSectionHeader("AI Deep Research & વૈજ્ઞાનિક સંદર્ભો (${research.lastUpdatedDate})")
            drawWrapped(research.officialVsEstimatedNote)
            research.references.forEachIndexed { idx, ref ->
                drawWrapped("${idx + 1}. ${ref.sourceName} [${ref.verifiedStatus}] ${ref.publicationYear} ${ref.referenceUrl}")
            }
            if (research.researchPapers.isNotEmpty()) {
                drawPair("Research Papers", research.researchPapers.joinToString("; "))
            }
        }

        // Field Observations
        drawSectionHeader("ફિલ્ડ અવલોકનો (${observations.size})")
        if (observations.isEmpty()) {
            drawWrapped("હજુ સુધી કોઈ ફિલ્ડ અવલોકન નોંધાયું નથી.")
        } else {
            observations.forEachIndexed { idx, o ->
                val gps = if (o.latitude != 0.0 || o.longitude != 0.0) {
                    String.format(Locale.US, "%.5f, %.5f", o.latitude, o.longitude)
                } else "GPS નથી"
                drawWrapped("${idx + 1}. ${DateTimeHelper.formatDisplayDate(o.date)} ${o.time} | બીટ: ${o.beat} | સંખ્યા: ${o.treeCount} (${o.treeCondition}) | GPS: $gps | અવલોકનકાર: ${o.observerName}")
                if (o.locationDesc.isNotBlank() || o.remarks.isNotBlank()) {
                    drawWrapped("   સ્થળ: ${o.locationDesc} • નોંધ: ${o.remarks}")
                }
            }
        }

        // Embedded Field Photos (up to 6)
        val localPhotos = photos.filter { it.imagePath.isNotBlank() && File(it.imagePath).exists() }.take(6)
        if (localPhotos.isNotEmpty()) {
            drawSectionHeader("ફોટો ગેલેરી (${localPhotos.size} નમૂના ફોટા)")
            var col = 0
            var rowMaxH = 0f
            localPhotos.forEach { ph ->
                val bmp = runCatching {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(ph.imagePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    var sample = 1
                    while (bounds.outWidth / sample > 600 || bounds.outHeight / sample > 600) {
                        sample *= 2
                    }
                    BitmapFactory.decodeFile(ph.imagePath, BitmapFactory.Options().apply { inSampleSize = sample })
                }.getOrNull() ?: return@forEach
                val cellW = (contentWidth - 16) / 2
                val cellH = 128
                if (col == 0) ensureSpace(cellH + 34f)
                val left = margin + col * (cellW + 16f)
                val top = y
                // Preserve natural aspect ratio inside cell bounds
                val scale = minOf(cellW.toFloat() / bmp.width.toFloat(), cellH.toFloat() / bmp.height.toFloat())
                val drawW = (bmp.width * scale).toInt().coerceAtLeast(1)
                val drawH = (bmp.height * scale).toInt().coerceAtLeast(1)
                val dx = left.toInt() + (cellW - drawW) / 2
                val dy = top.toInt() + (cellH - drawH) / 2
                canvas.drawBitmap(bmp, null, Rect(dx, dy, dx + drawW, dy + drawH), null)
                bmp.recycle()
                val catTitle = FloraPhotoCategory.safeFromCode(ph.photoCategory).gujaratiTitle
                val srcLabel = if (ph.photoSourceType == FloraPhotoSourceType.REFERENCE.code) "સંદર્ભ" else "ફિલ્ડ"
                canvas.drawText("$catTitle ($srcLabel)", left, top + cellH + 12f, bodyPaint)
                rowMaxH = maxOf(rowMaxH, cellH + 26f)
                col++
                if (col == 2) {
                    y += rowMaxH
                    col = 0
                    rowMaxH = 0f
                }
            }
            if (col != 0) y += rowMaxH
        }

        drawPageFooter(canvas, pageNum)
        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }
}
