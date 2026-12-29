package com.example.util

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sqrt
import kotlin.math.tan

object SmartMeasureEngine {

    /** IEEE-754 double machine epsilon (equivalent to JS Number.EPSILON). */
    const val EPSILON: Double = 2.220446049250313E-16

    fun roundTo(value: Double, decimals: Int = 4): Double {
        if (!value.isFinite()) return 0.0
        val adjusted = if (abs(value) < EPSILON * 16.0) 0.0 else value
        return runCatching {
            BigDecimal.valueOf(adjusted).setScale(decimals, RoundingMode.HALF_UP).toDouble()
        }.getOrDefault(adjusted)
    }

    fun fmt(value: Double, decimals: Int = 2): String {
        val r = roundTo(value, decimals)
        return String.format(Locale.US, "%.${decimals}f", r)
    }

    // -------------------------------------------------------------------------
    // 1. REFERENCE OBJECTS & 4-POINT PERSPECTIVE HOMOGRAPHY
    // -------------------------------------------------------------------------

    enum class ReferenceObject(
        val label: String,
        val shortLabel: String,
        val widthMm: Double,
        val heightMm: Double,
        val isCustom: Boolean = false
    ) {
        ATM_CARD("ATM / ID કાર્ડ (85.6 × 53.98 mm)", "ATM/ID કાર્ડ", 85.6, 53.98),
        A4_PAPER("A4 કાગળ (210 × 297 mm)", "A4 કાગળ", 210.0, 297.0),
        RULER_15CM("15 cm ફૂટપટ્ટી (150 mm)", "15 cm ફૂટપટ્ટી", 150.0, 15.0),
        RULER_30CM("30 cm ફૂટપટ્ટી (300 mm)", "30 cm ફૂટપટ્ટી", 300.0, 30.0),
        CUSTOM_METER("1 મીટર લાકડી / માણસની ઊંચાઈ", "મેન્યુઅલ", 1000.0, 50.0, isCustom = true)
    }

    data class Point2D(val x: Double, val y: Double)

    data class MeasureResult(
        val title: String,
        val primaryValue: String,
        val primaryUnit: String,
        val secondaryLines: List<Pair<String, String>>,
        val accuracyBadge: String,
        val isExactMath: Boolean,
        val auditSteps: List<String>,
        val modeTag: String
    ) {
        fun toPlainSummary(): String = buildString {
            appendLine("$title")
            appendLine("મુખ્ય પરિણામ: $primaryValue $primaryUnit")
            appendLine("ચોકસાઈ: $accuracyBadge")
            secondaryLines.forEach { (k, v) -> appendLine("• $k: $v") }
            if (auditSteps.isNotEmpty()) {
                appendLine()
                appendLine("--- ગણતરી (Audit Proof) ---")
                auditSteps.forEachIndexed { idx, s -> appendLine("${idx + 1}. $s") }
            }
        }
    }

    /**
     * Computes 3×3 projective homography matrix H mapping 4 source quad corners (TL, TR, BR, BL)
     * to a flat top-down rectangle of (dstWidth, dstHeight).
     * Returns null if points are collinear or degenerate.
     */
    fun solveHomography(
        src: List<Point2D>,
        dstWidth: Double,
        dstHeight: Double
    ): DoubleArray? {
        if (src.size != 4 || dstWidth <= EPSILON || dstHeight <= EPSILON) return null
        val dst = listOf(
            Point2D(0.0, 0.0),
            Point2D(dstWidth, 0.0),
            Point2D(dstWidth, dstHeight),
            Point2D(0.0, dstHeight)
        )
        val a = Array(8) { DoubleArray(8) }
        val b = DoubleArray(8)
        for (i in 0 until 4) {
            val sx = src[i].x
            val sy = src[i].y
            val dx = dst[i].x
            val dy = dst[i].y
            val r1 = i * 2
            val r2 = r1 + 1
            a[r1][0] = sx; a[r1][1] = sy; a[r1][2] = 1.0
            a[r1][6] = -dx * sx; a[r1][7] = -dx * sy
            b[r1] = dx

            a[r2][3] = sx; a[r2][4] = sy; a[r2][5] = 1.0
            a[r2][6] = -dy * sx; a[r2][7] = -dy * sy
            b[r2] = dy
        }
        val h = solveLinear8x8(a, b) ?: return null
        return doubleArrayOf(h[0], h[1], h[2], h[3], h[4], h[5], h[6], h[7], 1.0)
    }

    private fun solveLinear8x8(a: Array<DoubleArray>, b: DoubleArray): DoubleArray? {
        val n = 8
        for (col in 0 until n) {
            var pivotRow = col
            var maxVal = abs(a[col][col])
            for (row in col + 1 until n) {
                val v = abs(a[row][col])
                if (v > maxVal) {
                    maxVal = v
                    pivotRow = row
                }
            }
            if (maxVal < 1e-12) return null
            if (pivotRow != col) {
                val tmpRow = a[col]; a[col] = a[pivotRow]; a[pivotRow] = tmpRow
                val tmpB = b[col]; b[col] = b[pivotRow]; b[pivotRow] = tmpB
            }
            val pivot = a[col][col]
            for (j in col until n) a[col][j] /= pivot
            b[col] /= pivot
            for (row in 0 until n) {
                if (row != col) {
                    val factor = a[row][col]
                    for (j in col until n) a[row][j] -= factor * a[col][j]
                    b[row] -= factor * b[col]
                }
            }
        }
        return b
    }

    fun applyHomography(h: DoubleArray, p: Point2D): Point2D? {
        val denom = h[6] * p.x + h[7] * p.y + h[8]
        if (abs(denom) < 1e-12) return null
        return Point2D(
            x = (h[0] * p.x + h[1] * p.y + h[2]) / denom,
            y = (h[3] * p.x + h[4] * p.y + h[5]) / denom
        )
    }

    fun calculateCalibratedPhotoMeasurement(
        refObject: ReferenceObject,
        customRefMm: Double,
        refStart: Point2D,
        refEnd: Point2D,
        targetStart: Point2D,
        targetEnd: Point2D,
        perspectiveQuad: List<Point2D>? = null
    ): MeasureResult? {
        val actualRefMm = if (refObject.isCustom) customRefMm else refObject.widthMm
        if (actualRefMm <= EPSILON) return null

        val usingHomography = perspectiveQuad != null && perspectiveQuad.size == 4
        val homography = if (usingHomography) {
            solveHomography(perspectiveQuad!!, actualRefMm, refObject.heightMm.coerceAtLeast(10.0))
        } else null

        val targetMm: Double
        val steps = mutableListOf<String>()
        if (homography != null) {
            val p1 = applyHomography(homography, targetStart) ?: return null
            val p2 = applyHomography(homography, targetEnd) ?: return null
            targetMm = hypot(p2.x - p1.x, p2.y - p1.y)
            steps.add("રેફરન્સ વસ્તુ: ${refObject.label} (${fmt(actualRefMm, 2)} × ${fmt(refObject.heightMm, 2)} mm)")
            steps.add("4-પોઈન્ટ Homography મેટ્રિક્સથી ત્રાસો ફોટો ટોપ-ડાઉન (સપાટ) કર્યો.")
            steps.add("સપાટ કરેલા લક્ષ્ય બિંદુઓ: (${fmt(p1.x, 1)}, ${fmt(p1.y, 1)}) → (${fmt(p2.x, 1)}, ${fmt(p2.y, 1)}) mm")
            steps.add("√[(Δx)² + (Δy)²] = ${fmt(targetMm, 3)} mm")
        } else {
            val refPx = hypot(refEnd.x - refStart.x, refEnd.y - refStart.y)
            val targetPx = hypot(targetEnd.x - targetStart.x, targetEnd.y - targetStart.y)
            if (refPx < 1.0) return null
            val mmPerPx = actualRefMm / refPx
            targetMm = targetPx * mmPerPx
            steps.add("રેફરન્સ વસ્તુ: ${refObject.label} (${fmt(actualRefMm, 2)} mm)")
            steps.add("રેફરન્સ પિક્સેલ લંબાઈ: ${fmt(refPx, 2)} px")
            steps.add("સ્કેલ ફેક્ટર = ${fmt(actualRefMm, 2)} / ${fmt(refPx, 2)} = ${fmt(mmPerPx, 6)} mm/px")
            steps.add("લક્ષ્ય પિક્સેલ લંબાઈ: ${fmt(targetPx, 2)} px × ${fmt(mmPerPx, 6)} = ${fmt(targetMm, 3)} mm")
        }

        val targetCm = targetMm / 10.0
        val targetM = targetMm / 1000.0
        val targetIn = targetMm / 25.4
        val targetFt = targetIn / 12.0

        return MeasureResult(
            title = if (usingHomography) "કેલિબ્રેટેડ માપન (4-પોઈન્ટ Homography)" else "કેલિબ્રેટેડ ફોટો માપન",
            primaryValue = fmt(targetCm, 2),
            primaryUnit = "cm",
            secondaryLines = listOf(
                "મિલિમીટર (mm)" to "${fmt(targetMm, 1)} mm",
                "મીટર (m)" to "${fmt(targetM, 4)} m",
                "ઈંચ (in)" to "${fmt(targetIn, 2)} in",
                "ફૂટ (ft)" to "${fmt(targetFt, 3)} ft",
                "રેફરન્સ" to refObject.shortLabel
            ),
            accuracyBadge = "±1% થી ±2% (કેલિબ્રેટેડ)",
            isExactMath = false,
            auditSteps = steps,
            modeTag = "PHOTO"
        )
    }

    // -------------------------------------------------------------------------
    // 2. DUAL-ANGLE CLINOMETER (TREE / POLE HEIGHT)
    // -------------------------------------------------------------------------

    data class ClinometerReading(
        val index: Int,
        val distanceM: Double,
        val baseAngleDeg: Double,
        val topAngleDeg: Double,
        val heightM: Double
    )

    fun calculateDualAngleHeight(
        distanceM: Double,
        baseAngleDeg: Double,
        topAngleDeg: Double
    ): MeasureResult? {
        if (distanceM <= EPSILON || baseAngleDeg <= -89.5 || baseAngleDeg >= 89.5 ||
            topAngleDeg <= -89.5 || topAngleDeg >= 89.5
        ) return null
        val baseRad = Math.toRadians(baseAngleDeg)
        val topRad = Math.toRadians(topAngleDeg)
        val tanBase = tan(baseRad)
        val tanTop = tan(topRad)
        val heightM = abs(distanceM * (tanTop - tanBase))
        val heightFt = heightM * 3.280839895

        return MeasureResult(
            title = "વૃક્ષ / થાંભલાની ઊંચાઈ (Dual-Angle)",
            primaryValue = fmt(heightM, 2),
            primaryUnit = "મીટર",
            secondaryLines = listOf(
                "ફૂટ (ft)" to "${fmt(heightFt, 2)} ft",
                "આડું અંતર" to "${fmt(distanceM, 2)} m",
                "તળિયાનો ખૂણો (Base)" to "${fmt(baseAngleDeg, 1)}°",
                "ટોચનો ખૂણો (Top)" to "${fmt(topAngleDeg, 1)}°"
            ),
            accuracyBadge = "✓ ચોક્કસ ગણિતિક પરિણામ",
            isExactMath = true,
            auditSteps = listOf(
                "સૂત્ર: Height = Distance × (tan(topRad) - tan(baseRad))",
                "topRad = ${fmt(topAngleDeg, 2)}° × π/180 = ${fmt(topRad, 6)} rad → tan = ${fmt(tanTop, 6)}",
                "baseRad = ${fmt(baseAngleDeg, 2)}° × π/180 = ${fmt(baseRad, 6)} rad → tan = ${fmt(tanBase, 6)}",
                "તફાવત = ${fmt(tanTop, 6)} - ${fmt(tanBase, 6)} = ${fmt(tanTop - tanBase, 6)}",
                "ઊંચાઈ = ${fmt(distanceM, 2)} × |${fmt(tanTop - tanBase, 6)}| = ${fmt(heightM, 4)} m (${fmt(heightFt, 2)} ft)"
            ),
            modeTag = "CLINOMETER"
        )
    }

    fun calculateAverageClinometer(readings: List<ClinometerReading>): MeasureResult? {
        if (readings.isEmpty()) return null
        val avgHeight = readings.map { it.heightM }.average()
        val avgFt = avgHeight * 3.280839895
        val spread = if (readings.size > 1) {
            (readings.maxOf { it.heightM } - readings.minOf { it.heightM }) / 2.0
        } else 0.0
        val steps = buildList {
            readings.forEach { r ->
                add("રીડિંગ ${r.index}: D=${fmt(r.distanceM, 2)}m, Base=${fmt(r.baseAngleDeg, 1)}°, Top=${fmt(r.topAngleDeg, 1)}° → ${fmt(r.heightM, 3)} m")
            }
            add("સરેરાશ (Average) = (${readings.joinToString(" + ") { fmt(it.heightM, 3) }}) / ${readings.size} = ${fmt(avgHeight, 4)} m")
            add("તફાવત ફેલાવો (Spread) = ±${fmt(spread, 3)} m")
        }
        return MeasureResult(
            title = "વૃક્ષ ઊંચાઈ (${readings.size}-રીડિંગ સરેરાશ)",
            primaryValue = fmt(avgHeight, 2),
            primaryUnit = "મીટર",
            secondaryLines = listOf(
                "ફૂટ (ft)" to "${fmt(avgFt, 2)} ft",
                "રીડિંગ સંખ્યા" to "${readings.size}",
                "રીડિંગ તફાવત" to "±${fmt(spread, 2)} m"
            ),
            accuracyBadge = "✓ ચોક્કસ ગણિતિક પરિણામ",
            isExactMath = true,
            auditSteps = steps,
            modeTag = "CLINOMETER_AVG"
        )
    }

    // -------------------------------------------------------------------------
    // 3. OFFICIAL TIMBER VOLUME (HOPPUS QUARTER GIRTH + TRUE CYLINDRICAL)
    // -------------------------------------------------------------------------

    data class TimberLogEntry(
        val id: Int,
        val label: String,
        val girthIn: Double,
        val lengthFt: Double,
        val girthM: Double,
        val lengthM: Double,
        val hoppusCft: Double,
        val hoppusCbm: Double,
        val trueCbm: Double
    )

    fun createTimberLog(
        id: Int,
        label: String,
        girthValue: Double,
        girthInMeters: Boolean,
        lengthValue: Double,
        lengthInMeters: Boolean
    ): TimberLogEntry? {
        if (girthValue <= EPSILON || lengthValue <= EPSILON) return null
        val girthM = if (girthInMeters) girthValue else girthValue * 0.0254
        val girthIn = if (girthInMeters) girthValue / 0.0254 else girthValue
        val lengthM = if (lengthInMeters) lengthValue else lengthValue * 0.3048
        val lengthFt = if (lengthInMeters) lengthValue / 0.3048 else lengthValue

        val qgIn = girthIn / 4.0
        val hoppusCft = (qgIn * qgIn * lengthFt) / 144.0
        val qgM = girthM / 4.0
        val hoppusCbm = qgM * qgM * lengthM
        val radiusM = girthM / (2.0 * PI)
        val trueCbm = PI * radiusM * radiusM * lengthM

        return TimberLogEntry(
            id = id,
            label = label.ifBlank { "ગોળો #$id" },
            girthIn = roundTo(girthIn, 4),
            lengthFt = roundTo(lengthFt, 4),
            girthM = roundTo(girthM, 4),
            lengthM = roundTo(lengthM, 4),
            hoppusCft = roundTo(hoppusCft, 6),
            hoppusCbm = roundTo(hoppusCbm, 6),
            trueCbm = roundTo(trueCbm, 6)
        )
    }

    fun summarizeTimberRegister(logs: List<TimberLogEntry>): MeasureResult? {
        if (logs.isEmpty()) return null
        val totalCft = logs.sumOf { it.hoppusCft }
        val totalHoppusCbm = logs.sumOf { it.hoppusCbm }
        val totalTrueCbm = logs.sumOf { it.trueCbm }
        val last = logs.last()
        val steps = buildList {
            add("Hoppus (Quarter Girth) ઈંચ/ફૂટ: CFT = ((Girth_in / 4)² × Length_ft) / 144")
            add("Hoppus મીટર: CBM = ((Girth_m / 4)² × Length_m)")
            add("True Cylindrical: CBM = π × (Girth_m / (2π))² × Length_m")
            add("છેલ્લો ગોળો (${last.label}): G=${fmt(last.girthIn, 2)} in (${fmt(last.girthM, 3)} m), L=${fmt(last.lengthFt, 2)} ft (${fmt(last.lengthM, 3)} m)")
            add("→ ${fmt(last.hoppusCft, 4)} CFT | ${fmt(last.hoppusCbm, 4)} CBM (Hoppus) | ${fmt(last.trueCbm, 4)} CBM (True)")
            if (logs.size > 1) {
                add("કુલ ${logs.size} ગોળાનો સરવાળો: ${fmt(totalCft, 4)} CFT | ${fmt(totalHoppusCbm, 4)} CBM")
            }
        }
        return MeasureResult(
            title = "લાકડાનું ઘનફળ (Hoppus સ્ટાન્ડર્ડ)",
            primaryValue = fmt(totalCft, 3),
            primaryUnit = "CFT",
            secondaryLines = listOf(
                "Hoppus CBM" to "${fmt(totalHoppusCbm, 4)} m³",
                "True Cylindrical CBM" to "${fmt(totalTrueCbm, 4)} m³",
                "કુલ ગોળા" to "${logs.size}",
                "બ્રાસ (Brass)" to "${fmt(totalCft / 100.0, 4)} Brass"
            ),
            accuracyBadge = "✓ ચોક્કસ ગણિતિક પરિણામ",
            isExactMath = true,
            auditSteps = steps,
            modeTag = "TIMBER"
        )
    }

    // -------------------------------------------------------------------------
    // 4. GUJARAT REVENUE LAND / NURSERY / PLOT AREA (HERON'S FORMULA)
    // -------------------------------------------------------------------------

    data class TriangleSides(val id: Int, val a: Double, val b: Double, val c: Double)

    fun triangleAreaHeron(a: Double, b: Double, c: Double): Double? {
        if (a <= EPSILON || b <= EPSILON || c <= EPSILON) return null
        if (a + b <= c + EPSILON || a + c <= b + EPSILON || b + c <= a + EPSILON) return null
        val s = (a + b + c) / 2.0
        val inside = s * (s - a) * (s - b) * (s - c)
        if (inside < 0.0) return null
        return sqrt(inside)
    }

    fun calculateLandAreaResult(
        triangles: List<TriangleSides>,
        sidesInFeet: Boolean,
        vighaGuntha: Int // 16 or 24
    ): MeasureResult? {
        if (triangles.isEmpty()) return null
        var totalSqM = 0.0
        val steps = mutableListOf<String>()
        triangles.forEachIndexed { idx, t ->
            val rawArea = triangleAreaHeron(t.a, t.b, t.c) ?: return null
            val areaSqM = if (sidesInFeet) rawArea * 0.09290304 else rawArea
            totalSqM += areaSqM
            val s = (t.a + t.b + t.c) / 2.0
            val unit = if (sidesInFeet) "ft" else "m"
            steps.add(
                "ત્રિકોણ ${idx + 1}: a=${fmt(t.a, 2)}, b=${fmt(t.b, 2)}, c=${fmt(t.c, 2)} $unit | s=${fmt(s, 3)} | √[s(s-a)(s-b)(s-c)] = ${fmt(areaSqM, 3)} sq.m"
            )
        }
        val sqFt = totalSqM * 10.763910416709722
        val guntha = sqFt / 1089.0
        val acre = guntha / 40.0
        val hectare = totalSqM / 10000.0
        val vigha = guntha / vighaGuntha.coerceAtLeast(1)

        steps.add("કુલ ક્ષેત્રફળ = ${fmt(totalSqM, 3)} sq.m = ${fmt(sqFt, 2)} sq.ft")
        steps.add("ગુંઠા = ${fmt(sqFt, 2)} / 1089 = ${fmt(guntha, 4)} ગુંઠા")
        steps.add("એકર = ${fmt(guntha, 4)} / 40 = ${fmt(acre, 4)} એકર | હેક્ટર = ${fmt(hectare, 5)} ha")
        steps.add("વીઘા ($vighaGuntha ગુંઠા) = ${fmt(guntha, 4)} / $vighaGuntha = ${fmt(vigha, 4)} વીઘા")

        return MeasureResult(
            title = "જમીન / પ્લોટ ક્ષેત્રફળ (Heron's)",
            primaryValue = fmt(guntha, 3),
            primaryUnit = "ગુંઠા",
            secondaryLines = listOf(
                "વીઘા ($vighaGuntha ગુંઠા)" to "${fmt(vigha, 4)} વીઘા",
                "ચો.મી. (sq.m)" to "${fmt(totalSqM, 2)} m²",
                "ચો.ફૂટ (sq.ft)" to "${fmt(sqFt, 2)} ft²",
                "એકર (Acre)" to "${fmt(acre, 4)} Acre",
                "હેક્ટર (Ha)" to "${fmt(hectare, 5)} ha"
            ),
            accuracyBadge = "✓ ચોક્કસ ગણિતિક પરિણામ",
            isExactMath = true,
            auditSteps = steps,
            modeTag = "LAND_AREA"
        )
    }

    // -------------------------------------------------------------------------
    // 5. WATER TANK / CHECKDAM / SOIL-SAND VOLUME & CAPACITY
    // -------------------------------------------------------------------------

    enum class TankShape(val label: String) {
        RECTANGULAR("લંબચોરસ (Rectangular)"),
        CYLINDRICAL("નળાકાર (Cylinder)"),
        TRAPEZOIDAL("ટ્રેપેઝોઇડલ ચેકડેમ / ખાડો")
    }

    fun calculateWaterOrSoilVolume(
        shape: TankShape,
        dim1: Double, // Rect: L, Cyl: diameter, Trap: topL
        dim2: Double, // Rect: W, Cyl: unused,   Trap: topW
        dim3: Double, // Rect: D, Cyl: depth,    Trap: depth
        botL: Double = 0.0,
        botW: Double = 0.0,
        inputInFeet: Boolean
    ): MeasureResult? {
        if (dim1 <= EPSILON || dim3 <= EPSILON) return null
        val factor = if (inputInFeet) 0.3048 else 1.0
        val u = if (inputInFeet) "ft" else "m"

        val m1 = dim1 * factor
        val m2 = dim2 * factor
        val m3 = dim3 * factor
        val bL = botL * factor
        val bW = botW * factor

        val volCbm: Double
        val steps = mutableListOf<String>()

        when (shape) {
            TankShape.RECTANGULAR -> {
                if (dim2 <= EPSILON) return null
                volCbm = m1 * m2 * m3
                steps.add("સૂત્ર: V = લંબાઈ × પહોળાઈ × ઊંડાઈ")
                steps.add("V = ${fmt(dim1, 2)}×${fmt(dim2, 2)}×${fmt(dim3, 2)} $u = ${fmt(volCbm, 4)} m³")
            }
            TankShape.CYLINDRICAL -> {
                val r = m1 / 2.0
                volCbm = PI * r * r * m3
                steps.add("સૂત્ર: V = π × r² × ઊંડાઈ (વ્યાસ=${fmt(dim1, 2)} $u)")
                steps.add("r = ${fmt(r, 4)} m → V = π × (${fmt(r, 4)})² × ${fmt(m3, 4)} = ${fmt(volCbm, 4)} m³")
            }
            TankShape.TRAPEZOIDAL -> {
                if (dim2 <= EPSILON || botL <= EPSILON || botW <= EPSILON) return null
                val topArea = m1 * m2
                val botArea = bL * bW
                val midArea = ((m1 + bL) / 2.0) * ((m2 + bW) / 2.0)
                // Prismoidal formula (exact for frustum of rectangular pyramid / checkdam pit)
                volCbm = (m3 / 6.0) * (topArea + 4.0 * midArea + botArea)
                steps.add("સૂત્ર (Prismoidal): V = (h / 6) × (A_top + 4×A_mid + A_bot)")
                steps.add("A_top = ${fmt(topArea, 3)} m², A_mid = ${fmt(midArea, 3)} m², A_bot = ${fmt(botArea, 3)} m²")
                steps.add("V = (${fmt(m3, 3)}/6) × (${fmt(topArea + 4.0 * midArea + botArea, 3)}) = ${fmt(volCbm, 4)} m³")
            }
        }

        val liters = volCbm * 1000.0
        val cft = liters / 28.3168
        val brass = cft / 100.0
        steps.add("લિટર = ${fmt(volCbm, 4)} × 1,000 = ${fmt(liters, 1)} L")
        steps.add("CFT = ${fmt(liters, 1)} / 28.3168 = ${fmt(cft, 3)} CFT")
        steps.add("બ્રાસ (Brass) = ${fmt(cft, 3)} / 100 = ${fmt(brass, 4)} Brass (1 Brass = 100 CFT = 2.8317 CBM)")

        return MeasureResult(
            title = "${shape.label} ક્ષમતા",
            primaryValue = fmt(volCbm, 3),
            primaryUnit = "CBM (m³)",
            secondaryLines = listOf(
                "પાણી ક્ષમતા" to "${fmt(liters, 0)} લિટર",
                "CFT" to "${fmt(cft, 2)} CFT",
                "બ્રાસ (Brass)" to "${fmt(brass, 3)} Brass"
            ),
            accuracyBadge = "✓ ચોક્કસ ગણિતિક પરિણામ",
            isExactMath = true,
            auditSteps = steps,
            modeTag = "VOLUME"
        )
    }

    // -------------------------------------------------------------------------
    // 6. PDF / TEXT TABLE EXTRACTOR (MEASUREMENTS, UNITS & COLUMN SUMS)
    // -------------------------------------------------------------------------

    data class ExtractedMeasureRow(
        val id: Int,
        val label: String,
        val value: Double,
        val unit: String
    )

    data class ExtractedTableSummary(
        val rows: List<ExtractedMeasureRow>,
        val unitTotals: Map<String, Double>,
        val totalNumericSum: Double
    )

    private val measureRegex = Regex("""([0-9]+(?:\.[0-9]+)?)\s*(mm|cm|m|km|in|ft|cft|cbm|m3|m³|sq\.?m|sq\.?ft|ha|acre|guntha|vigha|brass|kg|g|l|liter|litre|લિટર|મીટર|ફૂટ|ગુંઠા|વીઘા|બ્રાસ|નંગ|pcs)?""", RegexOption.IGNORE_CASE)

    fun extractMeasurementsFromText(rawText: String): ExtractedTableSummary {
        val rows = mutableListOf<ExtractedMeasureRow>()
        val totals = linkedMapOf<String, Double>()
        var nextId = 1

        rawText.lines().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@forEach
            val matches = measureRegex.findAll(trimmed).toList()
            matches.forEach { m ->
                val num = m.groupValues[1].toDoubleOrNull() ?: return@forEach
                val unitRaw = m.groupValues[2].trim().ifBlank { "નંગ" }
                val normUnit = normalizeExtractedUnit(unitRaw)
                val labelSnippet = trimmed.replace(m.value, "").trim(' ', '-', ':', ',', '|', '•').take(40)
                    .ifBlank { "લાઈન #$nextId" }
                rows.add(ExtractedMeasureRow(nextId++, labelSnippet, num, normUnit))
                totals[normUnit] = (totals[normUnit] ?: 0.0) + num
            }
        }
        return ExtractedTableSummary(
            rows = rows,
            unitTotals = totals,
            totalNumericSum = rows.sumOf { it.value }
        )
    }

    private fun normalizeExtractedUnit(u: String): String = when (u.lowercase(Locale.US)) {
        "m3", "m³", "cbm" -> "CBM"
        "cft" -> "CFT"
        "liter", "litre", "l", "લિટર" -> "L"
        "brass", "બ્રાસ" -> "Brass"
        "guntha", "ગુંઠા" -> "ગુંઠા"
        "vigha", "વીઘા" -> "વીઘા"
        "ft", "ફૂટ" -> "ft"
        "m", "મીટર" -> "m"
        "cm" -> "cm"
        "mm" -> "mm"
        "in" -> "in"
        "pcs", "નંગ" -> "નંગ"
        else -> u
    }
}

/**
 * Offline Persistent History Store (SharedPreferences JSON — equivalent to IndexedDB).
 */
object SmartMeasureHistoryStore {
    private const val PREF_NAME = "smart_measure_history_prefs"
    private const val KEY_ITEMS = "history_json"
    private const val MAX_ITEMS = 100

    data class HistoryRecord(
        val id: String,
        val timestampText: String,
        val title: String,
        val primaryDisplay: String,
        val accuracyBadge: String,
        val auditProofText: String,
        val modeTag: String
    )

    fun saveRecord(context: Context, result: SmartMeasureEngine.MeasureResult) {
        runCatching {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val existing = loadRecords(context).toMutableList()
            val now = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.US).format(Date())
            val rec = HistoryRecord(
                id = System.currentTimeMillis().toString(),
                timestampText = now,
                title = result.title,
                primaryDisplay = "${result.primaryValue} ${result.primaryUnit}",
                accuracyBadge = result.accuracyBadge,
                auditProofText = result.toPlainSummary(),
                modeTag = result.modeTag
            )
            existing.add(0, rec)
            val arr = JSONArray()
            existing.take(MAX_ITEMS).forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("ts", r.timestampText)
                        put("title", r.title)
                        put("primary", r.primaryDisplay)
                        put("badge", r.accuracyBadge)
                        put("proof", r.auditProofText)
                        put("mode", r.modeTag)
                    }
                )
            }
            prefs.edit().putString(KEY_ITEMS, arr.toString()).apply()
        }
    }

    fun loadRecords(context: Context): List<HistoryRecord> {
        return runCatching {
            val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_ITEMS, "").orEmpty()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        HistoryRecord(
                            id = o.optString("id"),
                            timestampText = o.optString("ts"),
                            title = o.optString("title"),
                            primaryDisplay = o.optString("primary"),
                            accuracyBadge = o.optString("badge"),
                            auditProofText = o.optString("proof"),
                            modeTag = o.optString("mode")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun deleteRecord(context: Context, id: String) {
        runCatching {
            val filtered = loadRecords(context).filterNot { it.id == id }
            val arr = JSONArray()
            filtered.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("ts", r.timestampText)
                        put("title", r.title)
                        put("primary", r.primaryDisplay)
                        put("badge", r.accuracyBadge)
                        put("proof", r.auditProofText)
                        put("mode", r.modeTag)
                    }
                )
            }
            context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit().putString(KEY_ITEMS, arr.toString()).apply()
        }
    }
}
