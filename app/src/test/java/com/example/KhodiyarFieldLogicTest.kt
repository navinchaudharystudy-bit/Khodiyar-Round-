package com.example

import com.example.data.local.*
import com.example.data.model.UserRole
import com.example.data.remote.GeminiWildlifeAnalyzer
import com.example.util.BoundaryPoint
import com.example.util.DateTimeHelper
import com.example.util.GeoFenceAndBoundaryEngine
import com.example.util.GeoFenceZoneStatus
import com.example.util.GpsCoordinate
import com.example.util.LocationHelper
import com.example.util.PinSecurityHelper
import com.example.util.ReportAndExportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

class KhodiyarFieldLogicTest {

    @Test
    fun monthlyAttendanceCalculation_handlesAllSixStatusesAndPercentage() {
        val records = listOf(
            AttendanceEntity("a1", "u1", "emp1", "રમેશ", "2026-04-01", "P", beat = "બીટ-1"),
            AttendanceEntity("a2", "u1", "emp1", "રમેશ", "2026-04-02", "P", beat = "બીટ-1"),
            AttendanceEntity("a3", "u1", "emp1", "રમેશ", "2026-04-03", "OD", beat = "બીટ-1"),
            AttendanceEntity("a4", "u1", "emp1", "રમેશ", "2026-04-04", "HD", beat = "બીટ-1"),
            AttendanceEntity("a5", "u1", "emp1", "રમેશ", "2026-04-05", "A", beat = "બીટ-1"),
            AttendanceEntity("a6", "u1", "emp1", "રમેશ", "2026-04-06", "L", beat = "બીટ-1"),
            AttendanceEntity("a7", "u1", "emp1", "રમેશ", "2026-04-07", "WO", beat = "બીટ-1"),
            // Different month & employee should be ignored
            AttendanceEntity("a8", "u1", "emp1", "રમેશ", "2026-03-31", "P", beat = "બીટ-1"),
            AttendanceEntity("a9", "u1", "emp2", "મહેશ", "2026-04-01", "A", beat = "બીટ-2")
        )

        val stats = DateTimeHelper.calculateMonthlyAttendance(records, "emp1", "2026-04")
        assertEquals(2, stats.presentDays)
        assertEquals(1, stats.odDays)
        assertEquals(1, stats.halfDays)
        assertEquals(1, stats.absentDays)
        assertEquals(1, stats.leaveDays)
        assertEquals(1, stats.woDays)
        assertEquals(7, stats.totalMarked)
        // Working days = P(2) + HD(1) + A(1) + L(1) + OD(1) = 6
        // Effective present = P(2) + OD(1) + HD(0.5) = 3.5 -> 58.333...%
        assertEquals(58.33, stats.attendancePercentage, 0.05)
    }

    @Test
    fun haversineDistance_calculatesAccurateMetersInGirnar() {
        val p1 = GpsCoordinate(21.52220, 70.51400)
        val p2 = GpsCoordinate(21.53120, 70.51400)
        val meters = LocationHelper.calculateDistanceMeters(p1, p2)
        assertTrue("Expected ~1000m, got $meters", meters in 980.0..1020.0)
        assertEquals(0.0, LocationHelper.calculateDistanceMeters(p1, p1), 0.001)
    }

    @Test
    fun roleBasedAccessControl_enforcesStrictPermissions() {
        assertTrue(UserRole.FORESTER.canManageStaff)
        assertTrue(UserRole.FORESTER.canApproveDiary)
        assertTrue(UserRole.FORESTER.canManageAllBeats)
        assertTrue(UserRole.FORESTER.canManagePorOfficial)
        assertTrue(UserRole.FORESTER.canManageBackup)

        assertFalse(UserRole.BEAT_1_GUARD.canManageStaff)
        assertFalse(UserRole.BEAT_1_GUARD.canAccessNaka)
        assertTrue(UserRole.BEAT_1_GUARD.canRecordWildlife)
        assertTrue(UserRole.BEAT_1_GUARD.canViewRestrictedWildlifeGps)

        assertTrue(UserRole.NAKA_GUARD.canAccessNaka)
        assertFalse(UserRole.NAKA_GUARD.canRecordWildlife)
        assertFalse(UserRole.NAKA_GUARD.canViewRestrictedWildlifeGps)

        assertFalse(UserRole.LABOUR.canManageStaff)
        assertFalse(UserRole.LABOUR.canRecordWildlife)
        assertFalse(UserRole.LABOUR.canRunPatrolTracker)
    }

    @Test
    fun gujaratiOfficialReportAndSosMessage_containExpectedSections() {
        val report = ReportAndExportEngine.generateOfficialGujaratiReport(
            date = "2026-04-10",
            officerName = "શ્રી પટેલ",
            roleLabel = "વનપાલ",
            diaries = listOf(
                DailyDiaryEntity(
                    id = "d1",
                    ownerUid = "u1",
                    date = "2026-04-10",
                    post = "બીટ-1 વન રક્ષક",
                    employeeName = "અમિતભાઈ",
                    patrolRoute = "ખોડિયાર-દાતાર",
                    patrolDistanceKm = 6.45,
                    dayWork = "ફૂટ પેટ્રોલિંગ"
                )
            ),
            attendance = listOf(
                AttendanceEntity("a1", "u1", "e1", "અમિતભાઈ", "2026-04-10", "P", beat = "બીટ-1")
            ),
            wildlife = listOf(
                WildlifeSightingEntity(
                    id = "w1",
                    ownerUid = "u1",
                    species = "એશિયાટિક સિંહ",
                    maleCount = 1,
                    femaleCount = 2,
                    cubsCount = 1,
                    totalCount = 4,
                    date = "2026-04-10",
                    beat = "બીટ-1",
                    location = "ખોડિયાર નેસ",
                    observerName = "અમિતભાઈ"
                )
            ),
            waterPoints = listOf(
                WaterPointEntity(
                    id = "wp1",
                    ownerUid = "u1",
                    name = "કુંડ-૧",
                    beat = "બીટ-1",
                    waterLevel = "LOW",
                    inspectionDate = "2026-04-10"
                )
            ),
            nakaRecords = listOf(
                NakaRecordEntity(
                    id = "n1",
                    ownerUid = "u1",
                    date = "2026-04-10",
                    vehicleNumber = "GJ-11-AB-1234",
                    vehicleType = "કાર / જીપ",
                    visitorCount = 5
                )
            ),
            sosAlerts = emptyList()
        )

        assertTrue(report.contains("ગુજરાત વન વિભાગ"))
        assertTrue(report.contains("ખોડિયાર રાઉન્ડ"))
        assertTrue(report.contains("સિંહ સંખ્યા: 4"))
        assertTrue(report.contains("કુંડ-૧"))
        assertTrue(report.contains("કુલ મુલાકાતીઓ: 5"))

        val sos = ReportAndExportEngine.generateSosGujaratiMessage(
            category = "જંગલમાં આગ",
            staffName = "અમિતભાઈ",
            roleLabel = "બીટ-1 ગાર્ડ",
            dateTime = "2026-04-10 14:30",
            lat = 21.5222,
            lng = 70.5140,
            notes = "પૂર્વ ઢોળાવ પર ધુમાડો"
        )
        assertTrue(sos.contains("SOS ઇમરજન્સી એલર્ટ"))
        assertTrue(sos.contains("જંગલમાં આગ"))
        assertTrue(sos.contains("https://maps.google.com/?q=21.5222,70.514"))
    }

    @Test
    fun csvAndXlsxExporters_produceValidUtf8AndOoxmlOutputs() {
        val headers = listOf("તારીખ", "કર્મચારી", "સ્થિતિ")
        val rows = listOf(listOf("2026-04-10", "અમિતભાઈ", "P"))

        val csvOut = ByteArrayOutputStream()
        ReportAndExportEngine.writeCsvReport(csvOut, headers, rows)
        val csvText = csvOut.toString("UTF-8")
        assertTrue(csvText.startsWith("\uFEFF"))
        assertTrue(csvText.contains("\"તારીખ\",\"કર્મચારી\",\"સ્થિતિ\""))
        assertTrue(csvText.contains("\"અમિતભાઈ\""))

        val xlsxOut = ByteArrayOutputStream()
        ReportAndExportEngine.writeXlsxReport(xlsxOut, "હાજરી_રિપોર્ટ", headers, rows)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(xlsxOut.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        assertTrue(entries.containsKey("[Content_Types].xml"))
        assertTrue(entries.containsKey("xl/workbook.xml"))
        assertTrue(entries.containsKey("xl/worksheets/sheet1.xml"))
        assertTrue(entries.containsKey("xl/styles.xml"))
        val sheetXml = entries["xl/worksheets/sheet1.xml"] ?: ""
        assertTrue(sheetXml.contains("અમિતભાઈ"))
        assertTrue(sheetXml.contains("તારીખ"))
    }

    @Test
    fun spreadsheetFormulaSanitization_neutralizesFormulasWhilePreservingCoordinates() {
        assertEquals("'=HYPERLINK(\"http://example.com\",\"Click\")", ReportAndExportEngine.sanitizeSpreadsheetCell("=HYPERLINK(\"http://example.com\",\"Click\")"))
        assertEquals("'+cmd|' /C calc'!A0", ReportAndExportEngine.sanitizeSpreadsheetCell("+cmd|' /C calc'!A0"))
        assertEquals("'@SUM(A1:A10)", ReportAndExportEngine.sanitizeSpreadsheetCell("@SUM(A1:A10)"))
        assertEquals("'-2+3", ReportAndExportEngine.sanitizeSpreadsheetCell("-2+3"))
        // Valid signed numeric values and Gujarati strings remain unchanged
        assertEquals("-21.5222", ReportAndExportEngine.sanitizeSpreadsheetCell("-21.5222"))
        assertEquals("ખોડિયાર રાઉન્ડ", ReportAndExportEngine.sanitizeSpreadsheetCell("ખોડિયાર રાઉન્ડ"))
    }

    @Test
    fun pinSecurityHelper_hashesWithSaltAndVerifiesCorrectly() {
        assertEquals(8, UserRole.entries.size)
        assertEquals(UserRole.OFFICER, UserRole.entries.first())
        UserRole.entries.forEach { role ->
            assertTrue("Role $role must require PIN", PinSecurityHelper.requiresPin(role))
        }
        assertTrue(PinSecurityHelper.isForesterPinTier(UserRole.OFFICER))
        assertTrue(PinSecurityHelper.isForesterPinTier(UserRole.FORESTER))
        assertFalse(PinSecurityHelper.isForesterPinTier(UserRole.BEAT_1_GUARD))

        assertEquals("દુબડી બીટ ગાર્ડ (વન રક્ષક)", UserRole.BEAT_1_GUARD.gujaratiTitle)
        assertEquals("સામુદ્રી બીટ ગાર્ડ (વન રક્ષક)", UserRole.BEAT_2_GUARD.gujaratiTitle)
        assertEquals("વિછૂડા બીટ ગાર્ડ (વન રક્ષક)", UserRole.BEAT_3_GUARD.gujaratiTitle)
        assertEquals("દુબડી બીટ", com.example.data.model.ForestCatalogs.normalizeBeatName("બીટ-1"))
        assertEquals("સામુદ્રી બીટ", com.example.data.model.ForestCatalogs.normalizeBeatName("બીટ-2"))
        assertEquals("વિછૂડા બીટ", com.example.data.model.ForestCatalogs.normalizeBeatName("બીટ-3"))

        assertTrue(PinSecurityHelper.isValidPinFormat("4829"))
        assertFalse(PinSecurityHelper.isValidPinFormat("482"))
        assertFalse(PinSecurityHelper.isValidPinFormat("48a9"))

        val hash1 = PinSecurityHelper.hashPin("4829")
        val hash2 = PinSecurityHelper.hashPin("4829")
        assertTrue(hash1 != hash2) // Random per-PIN salt
        assertTrue(PinSecurityHelper.verifyPin("4829", hash1))
        assertTrue(PinSecurityHelper.verifyPin("4829", hash2))
        assertFalse(PinSecurityHelper.verifyPin("0000", hash1))
        assertFalse(PinSecurityHelper.verifyPin("4829", ""))
    }

    @Test
    fun geoFenceEngine_parsesGeoJsonAndEvaluates100mRevenueBuffer() {
        // ~1km x 1km square beat polygon around Girnar (lat ~21.52..21.53, lng ~70.51..70.52)
        val geoJson = """
            {
              "type": "FeatureCollection",
              "features": [{
                "type": "Feature",
                "geometry": {
                  "type": "Polygon",
                  "coordinates": [[
                    [70.5100, 21.5200],
                    [70.5200, 21.5200],
                    [70.5200, 21.5300],
                    [70.5100, 21.5300],
                    [70.5100, 21.5200]
                  ]]
                }
              }]
            }
        """.trimIndent()

        val parsed = GeoFenceAndBoundaryEngine.parseBoundaryFile(geoJson, "beat1.geojson")
        assertTrue(parsed.isSuccess)
        val pts = parsed.getOrThrow()
        assertTrue(pts.size >= 4)

        val entity = BeatBoundaryEntity(
            id = "b1",
            ownerUid = "u1",
            beatName = "બીટ-1",
            colorHex = "#00897B",
            pointsJson = GeoFenceAndBoundaryEngine.encodePointsJson(pts)
        )

        // 1. Center of polygon (~550m from all borders) -> INSIDE_SAFE
        val centerEval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(21.5250, 70.5150, listOf(entity))
        assertEquals(GeoFenceZoneStatus.INSIDE_SAFE, centerEval.status)
        assertFalse(centerEval.isRevenueAlert)

        // 2. Just 45m inside south edge (21.5204) -> BORDER_BUFFER_100M (Revenue Alert!)
        val bufferEval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(21.5204, 70.5150, listOf(entity))
        assertEquals(GeoFenceZoneStatus.BORDER_BUFFER_100M, bufferEval.status)
        assertTrue(bufferEval.isRevenueAlert)

        // 3. Outside polygon in revenue area (21.5190) -> REVENUE_OUTSIDE (Revenue Alert!)
        val outsideEval = GeoFenceAndBoundaryEngine.evaluatePointAgainstBoundaries(21.5190, 70.5150, listOf(entity))
        assertEquals(GeoFenceZoneStatus.REVENUE_OUTSIDE, outsideEval.status)
        assertTrue(outsideEval.isRevenueAlert)

        // 4. Outward 100m buffer expands polygon beyond original bounds
        val expanded = GeoFenceAndBoundaryEngine.buildOutwardBufferPolygon(pts.take(4), 100.0)
        assertEquals(4, expanded.size)
        assertTrue(expanded.maxOf { it.lat } > pts.maxOf { it.lat })
        assertTrue(expanded.minOf { it.lat } < pts.minOf { it.lat })
    }

    @Test
    fun geoFenceEngine_parsesKmlCoordinatesSafely() {
        val kml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <kml xmlns="http://www.opengis.net/kml/2.2">
              <Document>
                <Placemark>
                  <Polygon><outerBoundaryIs><LinearRing>
                    <coordinates>
                      70.5100,21.5200,0 70.5200,21.5200,0 70.5200,21.5300,0 70.5100,21.5300,0
                    </coordinates>
                  </LinearRing></outerBoundaryIs></Polygon>
                </Placemark>
              </Document>
            </kml>
        """.trimIndent()
        val parsed = GeoFenceAndBoundaryEngine.parseBoundaryFile(kml, "beat2.kml")
        assertTrue(parsed.isSuccess)
        assertEquals(4, parsed.getOrThrow().size)
    }

    @Test
    fun biodiversityRegister_filtersByCategoryBeatMonthAndExportsPbrExcel() {
        val tree = WildlifeSightingEntity(
            id = "t1",
            ownerUid = "u1",
            species = "ગરમાળો",
            scientificName = "Cassia fistula",
            entryCategory = "TREES",
            beat = "બીટ-1",
            date = "2026-04-12",
            floweringMonths = "એપ્રિલ, મે",
            fruitingMonths = "જુલાઈ, ઓગસ્ટ",
            medicinalValue = "પાચન તંત્ર માટે ઉપયોગી",
            conservationStatus = "સામાન્ય",
            observerName = "રમેશભાઈ"
        )
        val bird = WildlifeSightingEntity(
            id = "b1",
            ownerUid = "u1",
            species = "સફેદ પીઠ ગીધ",
            scientificName = "Gyps bengalensis",
            entryCategory = "BIRDS",
            beat = "બીટ-2",
            date = "2026-03-18",
            indirectSigns = "માળો / દર",
            observerName = "સુરેશભાઈ"
        )
        val list = listOf(tree, bird)

        val onlyTrees = ReportAndExportEngine.filterBiodiversityRecords(
            records = list,
            category = com.example.data.model.BiodiversityCategory.TREES,
            beatFilter = "બધા",
            monthFilter = "બધા મહિના",
            searchQuery = ""
        )
        assertEquals(1, onlyTrees.size)
        assertEquals("t1", onlyTrees.first().id)

        // Month filter matches flowering month ("મે") even though entry date is April
        val mayFlowering = ReportAndExportEngine.filterBiodiversityRecords(
            records = list,
            category = null,
            beatFilter = "બધા",
            monthFilter = "મે",
            searchQuery = "cassia"
        )
        assertEquals(1, mayFlowering.size)
        assertEquals("ગરમાળો", mayFlowering.first().species)

        val (headers, rows) = ReportAndExportEngine.buildPbrExcelTable(list)
        assertTrue(headers.contains("વૈજ્ઞાનિક નામ (Scientific Name)"))
        assertEquals(2, rows.size)

        val out = ByteArrayOutputStream()
        ReportAndExportEngine.writeXlsxReport(out, "જૈવવિવિધતા_PBR", headers, rows)
        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zis ->
            var e = zis.nextEntry
            while (e != null) {
                entries[e.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                e = zis.nextEntry
            }
        }
        val sheetXml = entries["xl/worksheets/sheet1.xml"] ?: ""
        assertTrue(sheetXml.contains("Cassia fistula"))
        assertTrue(sheetXml.contains("Gyps bengalensis"))
    }

    @Test
    fun geminiWildlifeObservation_formatsGujaratiSummaryWithDisclaimerAndKeyException() {
        val obs = com.example.data.remote.WildlifeAiObservation(
            probableSpecies = "એશિયાટિક સિંહ",
            scientificName = "Panthera leo persica",
            categoryCode = "ANIMALS",
            visibleFeatures = "સોનેરી કેશવાળી",
            pugmarkDescription = "નદી કાંઠે તાજા પગલાં",
            confidenceLevel = "ઊંચો વિશ્વાસ",
            furtherInspectionSuggestions = "પગમાર્ક નોંધો",
            habitatAndBehaviour = "ગિરનાર જંગલ વિસ્તાર"
        )
        val summary = obs.toFormattedGujaratiSummary()
        assertTrue(summary.contains("એશિયાટિક સિંહ"))
        assertTrue(summary.contains("Panthera leo persica"))
        assertTrue(summary.contains("સોનેરી કેશવાળી"))
        assertTrue(summary.contains(com.example.data.remote.WildlifeAiObservation.AI_DISCLAIMER_GUJARATI))

        val ex = com.example.data.remote.MissingGeminiApiKeyException(
            "Gemini API Key સેટ કરેલ નથી. કૃપા કરીને વનપાલ (Super Admin) ને સેટિંગ્સમાંથી API Key સેવ કરવા વિનંતી કરો."
        )
        assertTrue(ex.message.orEmpty().contains("વનપાલ"))
        assertEquals("gemini-3.5-flash-lite", GeminiWildlifeAnalyzer.MODEL_ID)
        assertEquals(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent",
            GeminiWildlifeAnalyzer.BASE_URL
        )
    }

    @Test
    fun lionBiometricCatalogAndShareHelpers_workAccurately() {
        val nextId = LionCatalogs.suggestNextLionId(listOf("GR-KH-01", "GR-KH-04", "OTHER-99"))
        assertEquals("GR-KH-05", nextId)
        assertEquals("GR-KH-01", LionCatalogs.suggestNextLionId(emptyList()))

        val encoded = LionCatalogs.encodeEarNotches(
            mapOf("Top" to "V-cut", "Middle" to "None", "Tip" to "Tear")
        )
        assertEquals("Top=V-cut;Tip=Tear", encoded)
        val decoded = LionCatalogs.decodeEarNotches(encoded)
        assertEquals("V-cut", decoded["Top"])
        assertEquals("None", decoded["Middle"])
        assertEquals("Tear", decoded["Tip"])
        val formatted = LionCatalogs.formatEarNotchesGujarati(encoded)
        assertTrue(formatted.contains("V-કટ"))
        assertTrue(formatted.contains("ચીરો"))

        assertFalse(LionCatalogs.isVetAlertHealth("તંદુરસ્ત"))
        assertTrue(LionCatalogs.isVetAlertHealth("લંગડાપણું"))
        assertTrue(LionCatalogs.isVetAlertHealth("સામાન્ય ઈજા"))

        val profile = LionProfileEntity(
            id = "GR-KH-05",
            localName = "ખોડિયાર નર",
            prideId = "P-KH-1",
            healthStatus = "સામાન્ય ઈજા",
            leftEarNotchMap = encoded,
            whiskerLeftRowA = 3,
            whiskerLeftRowB = 4,
            radioCollarId = "COL-77",
            collarBatteryPercent = 82
        )
        val sighting = LionSightingEntity(
            id = "ls1",
            lionId = "GR-KH-05",
            date = "2026-04-12",
            time = "06:45",
            beat = "બીટ-1",
            latitude = 21.522200,
            longitude = 70.514000,
            behaviour = "વિચરણ",
            predationType = "સાબર",
            isRevenueAlert = true
        )
        val share = com.example.util.LionDossierPdfExporter.buildWhatsAppLionShareText(profile, sighting)
        assertTrue(share.contains("GR-KH-05"))
        assertTrue(share.contains("ખોડિયાર નર"))
        assertTrue(share.contains("COL-77 (82%)"))
        assertTrue(share.contains("સામાન્ય ઈજા"))
        assertTrue(share.contains("૧૦૦ મીટર રેવન્યુ એરિયા એલર્ટ"))
        assertTrue(share.contains("https://maps.google.com/?q=21.522200,70.514000"))
    }

    @Test
    fun authErrorFormatter_returnsGujaratiWithExactErrorCodes() {
        val unauth = com.example.ui.auth.formatAuthErrorGujarati("auth/unauthorized-domain")
        assertTrue(unauth.contains("auth/unauthorized-domain"))
        assertTrue(unauth.contains("4-digit PIN"))

        val net = com.example.ui.auth.formatAuthErrorGujarati("ERROR_NETWORK_REQUEST_FAILED")
        assertTrue(net.contains("ERROR_NETWORK_REQUEST_FAILED"))
        assertTrue(net.contains("ઇન્ટરનેટ"))

        val dev = com.example.ui.auth.formatAuthErrorGujarati("DEVELOPER_ERROR", "10: SHA-1 mismatch")
        assertTrue(dev.contains("DEVELOPER_ERROR"))
        assertTrue(dev.contains("SHA-1"))

        val custom = com.example.ui.auth.formatAuthErrorGujarati("ERROR_CUSTOM_99", "Service busy")
        assertTrue(custom.contains("ERROR_CUSTOM_99"))
        assertTrue(custom.contains("Service busy"))

        val opNotAllowed = com.example.ui.auth.formatAuthErrorGujarati("ERROR_OPERATION_NOT_ALLOWED")
        assertTrue(opNotAllowed.contains("ERROR_OPERATION_NOT_ALLOWED"))
        assertTrue(opNotAllowed.contains("4-digit PIN"))

        val cancelled = com.example.ui.auth.formatAuthErrorGujarati("GET_CREDENTIAL_CANCELLED")
        assertTrue(cancelled.contains("GET_CREDENTIAL_CANCELLED"))
        assertTrue(cancelled.contains("બ્રાઉઝર"))

        val noCred = com.example.ui.auth.formatAuthErrorGujarati("NO_CREDENTIAL")
        assertTrue(noCred.contains("NO_CREDENTIAL"))
        assertTrue(noCred.contains("4-digit PIN"))

        val notInit = com.example.ui.auth.formatAuthErrorGujarati("FIREBASE_NOT_INITIALIZED")
        assertTrue(notInit.contains("FIREBASE_NOT_INITIALIZED"))
        assertTrue(notInit.contains("ઓફલાઇન"))

        val certHash = com.example.ui.auth.formatAuthErrorGujarati(
            "ERROR_INVALID_CERT_HASH",
            "There was an error while trying to get your package certificate hash."
        )
        assertTrue(certHash.contains("ERROR_INVALID_CERT_HASH"))
        assertTrue(certHash.contains("SHA-1"))
        assertTrue(certHash.contains("SHA-256"))
        assertTrue(com.example.ui.auth.isCertificateMismatchError(certHash))
        assertTrue(com.example.ui.auth.isCertificateMismatchError(cancelled))
        assertFalse(com.example.ui.auth.isCertificateMismatchError(net))
        assertEquals(
            "0A:FF:10",
            com.example.ui.auth.formatDigestHex(byteArrayOf(0x0A.toByte(), 0xFF.toByte(), 0x10.toByte()))
        )
    }

    @Test
    fun pinLoginValidation_handlesSetupAndReturningUsersSafely() {
        assertEquals(
            "કૃપા કરીને બરાબર 4 અંકનો PIN દાખલ કરો.",
            com.example.ui.auth.validatePinLoginInput("12", "12", hasExistingPin = false)
        )
        assertEquals(
            "બંને PIN મેળ ખાતા નથી. ફરીથી દાખલ કરો.",
            com.example.ui.auth.validatePinLoginInput("1234", "5678", hasExistingPin = false)
        )
        assertEquals(
            null,
            com.example.ui.auth.validatePinLoginInput("4829", "4829", hasExistingPin = false)
        )
        assertEquals(
            null,
            com.example.ui.auth.validatePinLoginInput("4829", "", hasExistingPin = true)
        )
    }

    @Test
    fun hrmsDateAndServiceDurationCalculations_areAccurate() {
        assertEquals("2020-05-15", DateTimeHelper.parseFlexibleDateToIso("15/05/2020"))
        assertEquals("2020-05-05", DateTimeHelper.parseFlexibleDateToIso("5/5/2020"))
        assertEquals("2026-12-22", DateTimeHelper.parseFlexibleDateToIso("2026-12-22"))
        assertEquals("", DateTimeHelper.parseFlexibleDateToIso("32/13/2025"))
        assertEquals("15/05/2020", DateTimeHelper.formatDisplayDate("2020-05-15"))

        val service = DateTimeHelper.calculateServiceDurationGujarati("2020-01-10", "2026-04-20")
        assertEquals("6 વર્ષ, 3 મહિના, 10 દિવસ", service)

        val retireRemain = DateTimeHelper.calculateRetirementRemainingGujarati("2030-06-15", "2026-04-15")
        assertEquals("4 વર્ષ, 2 મહિના, 0 દિવસ બાકી", retireRemain)

        val retired = DateTimeHelper.calculateRetirementRemainingGujarati("2025-01-01", "2026-04-15")
        assertEquals("નિવૃત્ત", retired)
    }

    @Test
    fun hrmsDutiesAndAttendanceLabels_andYearlyLeavesWork() {
        assertEquals("હાજર (P)", com.example.data.model.AttendanceStatus.displayHistoryLabel("P"))
        assertEquals("CL / પરચુરણ રજા", com.example.data.model.AttendanceStatus.displayHistoryLabel("CL"))
        assertEquals("EL / અર્જિત રજા", com.example.data.model.AttendanceStatus.displayHistoryLabel("EL"))
        assertEquals("મેડિકલ / ખાસ રજા (ML)", com.example.data.model.AttendanceStatus.displayHistoryLabel("ML"))

        val encoded = com.example.data.model.ForestCatalogs.encodeDuties(
            listOf("લાયન ટ્રેકિંગ (Lion Tracking)", "બોરવેલ સમારકામ", "લાયન ટ્રેકિંગ (Lion Tracking)")
        )
        assertEquals(
            listOf("લાયન ટ્રેકિંગ (Lion Tracking)", "બોરવેલ સમારકામ"),
            com.example.data.model.ForestCatalogs.parseDuties(encoded)
        )

        val records = listOf(
            AttendanceEntity("1", "u", "e1", "રાજેશભાઈ", "2026-01-05", "P", "લાયન ટ્રેકિંગ (Lion Tracking)"),
            AttendanceEntity("2", "u", "e1", "રાજેશભાઈ", "2026-02-10", "CL"),
            AttendanceEntity("3", "u", "e1", "રાજેશભાઈ", "2026-03-12", "EL"),
            AttendanceEntity("4", "u", "e1", "રાજેશભાઈ", "2026-04-15", "ML"),
            AttendanceEntity("5", "u", "e1", "રાજેશભાઈ", "2026-04-16", "CL"),
            AttendanceEntity("6", "u", "e1", "રાજેશભાઈ", "2025-11-01", "CL")
        )
        val yearly = DateTimeHelper.calculateYearlyLeaveBalance(records, "e1", "2026")
        assertEquals(2, yearly.clDays)
        assertEquals(1, yearly.elDays)
        assertEquals(1, yearly.mlDays)
        assertEquals(4, yearly.totalLeaves)
    }

    @Test
    fun hrmsMusterRollTableAndWhatsAppReport_includeAllColumnsAndDetails() {
        val permEmp = com.example.data.local.EmployeeEntity(
            id = "e1",
            ownerUid = "u",
            name = "મહેશભાઈ પરમાર",
            staffType = "PERMANENT",
            designation = "વન રક્ષક (Beat Guard)",
            assignedBeat = "બીટ-1",
            employeeCode = "FG-101",
            assignedDuty = "પેટ્રોલિંગ (દિવસ / રાત્રિ)"
        )
        val tempEmp = com.example.data.local.EmployeeEntity(
            id = "e2",
            ownerUid = "u",
            name = "કાનજીભાઈ ટ્રેકર",
            staffType = "TEMPORARY",
            designation = "ટ્રેકર",
            assignedBeat = "બીટ-2",
            dailyWageRate = 450.0,
            assignedDuty = "લાયન ટ્રેકિંગ (Lion Tracking)"
        )
        val records = listOf(
            AttendanceEntity("a1", "u", "e1", permEmp.name, "2026-04-01", "P", "પેટ્રોલિંગ (દિવસ / રાત્રિ)"),
            AttendanceEntity("a2", "u", "e1", permEmp.name, "2026-04-02", "CL"),
            AttendanceEntity("a3", "u", "e2", tempEmp.name, "2026-04-01", "P", "લાયન ટ્રેકિંગ (Lion Tracking)"),
            AttendanceEntity("a4", "u", "e2", tempEmp.name, "2026-04-02", "P", "લાયન ટ્રેકિંગ (Lion Tracking)")
        )

        val (headers, rows) = ReportAndExportEngine.buildMonthlyMusterRollTable(
            employees = listOf(permEmp, tempEmp),
            attendance = records,
            yearMonth = "2026-04"
        )
        assertTrue(headers.contains("1"))
        assertTrue(headers.contains("31"))
        assertTrue(headers.contains("અંદાજિત બિલ (₹)"))
        assertEquals(2, rows.size)
        val tempRow = rows.first { it[2] == "કાનજીભાઈ ટ્રેકર" }
        assertEquals("₹900", tempRow.last())

        val waReport = ReportAndExportEngine.generateDailyAttendanceWhatsAppReport(
            date = "2026-04-01",
            officerName = "વનપાલશ્રી",
            employees = listOf(permEmp, tempEmp),
            attendance = records
        )
        assertTrue(waReport.contains("મહેશભાઈ પરમાર"))
        assertTrue(waReport.contains("લાયન ટ્રેકિંગ"))
        assertTrue(waReport.contains("01/04/2026"))
    }

    @Test
    fun firestoreErrorHandler_extractsCodesAndFormatsGujaratiMessages() {
        assertEquals(
            "PERMISSION_DENIED",
            com.example.data.remote.extractFirestoreErrorCode(
                IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions.")
            )
        )
        assertEquals(
            "UNAUTHENTICATED",
            com.example.data.remote.extractFirestoreErrorCode(
                IllegalStateException("Google Sign-In required before cloud operations.")
            )
        )
        assertEquals(
            "UNAVAILABLE",
            com.example.data.remote.extractFirestoreErrorCode(
                IllegalStateException("Unable to resolve host firestore.googleapis.com")
            )
        )
        assertTrue(com.example.data.remote.isAuthOrPermissionError("PERMISSION_DENIED"))
        assertTrue(com.example.data.remote.isAuthOrPermissionError("UNAUTHENTICATED"))
        assertFalse(com.example.data.remote.isAuthOrPermissionError("UNAVAILABLE"))

        val permMsg = com.example.data.remote.formatFirestoreCodeGujarati("PERMISSION_DENIED", "સ્ટાફ")
        assertTrue(permMsg.contains("સ્ટાફ:"))
        assertTrue(permMsg.contains("[PERMISSION_DENIED]"))

        val netMsg = com.example.data.remote.formatFirestoreCodeGujarati("UNAVAILABLE", "ક્લાઉડ રિસ્ટોર")
        assertTrue(netMsg.contains("ક્લાઉડ રિસ્ટોર:"))
        assertTrue(netMsg.contains("[UNAVAILABLE]"))
    }
}
