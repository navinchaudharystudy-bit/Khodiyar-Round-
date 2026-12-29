package com.example.ui.footprint

import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.data.local.*
import com.example.data.model.AccessLevel
import com.example.ui.gpscamera.GpsCameraStore
import com.example.ui.gpscamera.GpsMediaType
import com.example.util.DateTimeHelper
import com.example.util.DigitalDiaryHelper
import com.example.util.ReportAndExportEngine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class FootprintDateFilter(val labelGu: String) {
    TODAY("આજ"),
    THIS_WEEK("આ અઠવાડિયું"),
    THIS_MONTH("આ મહિનો"),
    ALL("બધું")
}

enum class FootprintSection(
    val titleGu: String,
    val subtitleGu: String,
    val shortTabGu: String,
    val icon: ImageVector
) {
    OVERVIEW(
        "ડિજિટલ ફૂટપ્રિન્ટ",
        "તમારી તમામ ફિલ્ડ કામગીરી, નોંધ, GPS ટ્રેક અને પુરાવાનો સુરક્ષિત ડિજિટલ રેકોર્ડ",
        "ઓવરવ્યુ",
        Icons.Filled.Fingerprint
    ),
    DIGITAL_DIARY(
        "ડિજિટલ ડાયરી",
        "ઓટો-સિંક + મેન્યુઅલ નોંધ, ફોટા/PDF અને પિન",
        "ડિજિટલ ડાયરી",
        Icons.Filled.EditNote
    ),
    TIMELINE(
        "દૈનિક ટાઈમલાઈન",
        "હાજરી, પેટ્રોલિંગ, ફોટા, ડાયરી અને વન્યજીવ લોગ",
        "ટાઈમલાઈન",
        Icons.Filled.Timeline
    ),
    PATROL_HISTORY(
        "GPS પેટ્રોલિંગ ટ્રેક",
        "સેવ થયેલ રૂટ, અંતર, ઝડપ અને GPX/KML એક્સપોર્ટ",
        "GPS ટ્રેક",
        Icons.Filled.Route
    ),
    EVIDENCE_VAULT(
        "GPS પુરાવા ગેલેરી",
        "વોટરમાર્ક ફોટા, GPS કોઓર્ડિનેટ્સ અને SHA-256 હેશ",
        "પુરાવા ગેલેરી",
        Icons.Filled.VerifiedUser
    ),
    WILDLIFE_WATER(
        "વન્યજીવ & વોટરહોલ",
        "સિંહ દર્શન, પગમાર્ક, પાણી કુંડ, નાકા અને વનસ્પતિ",
        "વન્યજીવ/બીટ",
        Icons.Filled.Pets
    ),
    AUDIT_PDF(
        "ઓડિટ & PDF રિપોર્ટ્સ",
        "સત્તાવાર ગુજરાત વન વિભાગ A4 PDF અને WhatsApp સારાંશ",
        "PDF રિપોર્ટ",
        Icons.Filled.PictureAsPdf
    )
}

enum class FootprintEventKind(val labelGu: String, val accentColor: Color, val icon: ImageVector) {
    ATTENDANCE("હાજરી", Color(0xFF15803D), Icons.Filled.HowToReg),
    PATROL("GPS પેટ્રોલિંગ", Color(0xFF0B3624), Icons.Filled.Route),
    GPS_EVIDENCE("GPS પુરાવો", Color(0xFF334155), Icons.Filled.PhotoCamera),
    DAILY_DIARY("દૈનિક ડાયરી", Color(0xFFB4870E), Icons.Filled.MenuBook),
    DIGITAL_DIARY("ડિજિટલ ડાયરી", Color(0xFF0F766E), Icons.Filled.EditNote),
    WILDLIFE("વન્યજીવ / PBR", Color(0xFF92400E), Icons.Filled.Pets),
    WATER("વોટર પોઈન્ટ", Color(0xFF0369A1), Icons.Filled.WaterDrop),
    NAKA("નાકા નોંધ", Color(0xFF475569), Icons.Filled.DirectionsCar),
    INCIDENT("POR / ઘટના", Color(0xFFB91C1C), Icons.Filled.Gavel)
}

data class FootprintTimelineEvent(
    val id: String,
    val dateIso: String,
    val timeText: String,
    val sortMillis: Long,
    val kind: FootprintEventKind,
    val title: String,
    val detail: String,
    val actorName: String,
    val beat: String
)

data class FootprintEvidenceItem(
    val id: String,
    val title: String,
    val sourceLabel: String,
    val dateIso: String,
    val timeText: String,
    val beat: String,
    val officerName: String,
    val localPath: String,
    val isPdf: Boolean,
    val isVideo: Boolean,
    val hasGps: Boolean,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val sha256Hex: String,
    val proofCode: String,
    val timestampMs: Long
) {
    val shortSha256: String
        get() = if (sha256Hex.length >= 12) sha256Hex.take(12).uppercase(Locale.US) else sha256Hex.uppercase(Locale.US)

    fun formatLatLng(): String {
        if (!hasGps) return "GPS N/A"
        return String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
    }
}

data class FootprintKpiSummary(
    val totalNotesCount: Int,
    val digitalNotesCount: Int,
    val dailyNotesCount: Int,
    val patrolKm: Double,
    val patrolCount: Int,
    val evidenceCount: Int,
    val wildlifeAndBeatCount: Int
)

data class FootprintDataset(
    val dateFilter: FootprintDateFilter,
    val staffFilterLabel: String,
    val isAdminAuditView: Boolean,
    val availableStaff: List<String>,
    val digitalDiaries: List<DigitalDiaryEntity>,
    val dailyDiaries: List<DailyDiaryEntity>,
    val attendance: List<AttendanceEntity>,
    val patrols: List<PatrolSessionEntity>,
    val wildlife: List<WildlifeSightingEntity>,
    val waterPoints: List<WaterPointEntity>,
    val nakaRecords: List<NakaRecordEntity>,
    val incidents: List<IncidentEntity>,
    val documents: List<ForestDocumentEntity>,
    val timelineEvents: List<FootprintTimelineEvent>,
    val evidenceItems: List<FootprintEvidenceItem>,
    val kpi: FootprintKpiSummary
)

object DigitalFootprintEngine {

    const val ALL_STAFF_KEY = "ALL_STAFF"

    fun canAuditAllStaff(accessLevel: AccessLevel, canManageAllBeats: Boolean): Boolean {
        return accessLevel == AccessLevel.SUPER_ADMIN ||
            accessLevel == AccessLevel.OFFICER ||
            accessLevel == AccessLevel.ADMIN ||
            canManageAllBeats
    }

    fun isDateInFilter(rawDate: String, filter: FootprintDateFilter): Boolean {
        if (filter == FootprintDateFilter.ALL) return true
        val normalized = normalizeIsoDate(rawDate)
        if (normalized.isBlank()) return false
        val todayIso = DateTimeHelper.todayIso()
        return when (filter) {
            FootprintDateFilter.TODAY -> normalized == todayIso
            FootprintDateFilter.THIS_WEEK -> {
                val cutoff = shiftDaysIso(-6)
                normalized >= cutoff && normalized <= todayIso
            }
            FootprintDateFilter.THIS_MONTH -> {
                val monthPrefix = todayIso.take(7)
                normalized.startsWith(monthPrefix)
            }
            FootprintDateFilter.ALL -> true
        }
    }

    private fun normalizeIsoDate(raw: String): String {
        val t = raw.trim()
        if (t.length >= 10 && Regex("^\\d{4}-\\d{2}-\\d{2}").containsMatchIn(t)) {
            return t.take(10)
        }
        val dmy = Regex("^(\\d{2})/(\\d{2})/(\\d{4})").find(t)
        if (dmy != null) {
            val (dd, mm, yyyy) = dmy.destructured
            return "$yyyy-$mm-$dd"
        }
        return ""
    }

    private fun shiftDaysIso(deltaDays: Int): String {
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, deltaDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    private fun millisToIso(ts: Long): String {
        if (ts <= 0L) return DateTimeHelper.todayIso()
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ts))
    }

    private fun matchesStaff(candidateName: String, ownerUid: String, currentUserId: String, targetName: String, filterKey: String, isAdmin: Boolean): Boolean {
        if (isAdmin) {
            if (filterKey == ALL_STAFF_KEY) return true
            return candidateName.trim().equals(filterKey.trim(), ignoreCase = true)
        }
        // Normal staff sees strictly own records
        val myClean = targetName.trim()
        return when {
            candidateName.isNotBlank() && myClean.isNotBlank() ->
                candidateName.trim().equals(myClean, ignoreCase = true) || ownerUid == currentUserId
            else -> ownerUid == currentUserId
        }
    }

    fun buildDataset(
        context: Context,
        dateFilter: FootprintDateFilter,
        staffFilterKey: String,
        isAdminAuditView: Boolean,
        currentUserId: String,
        currentOfficerName: String,
        digitalDiaries: List<DigitalDiaryEntity>,
        dailyDiaries: List<DailyDiaryEntity>,
        attendance: List<AttendanceEntity>,
        patrols: List<PatrolSessionEntity>,
        wildlife: List<WildlifeSightingEntity>,
        waterPoints: List<WaterPointEntity>,
        nakaRecords: List<NakaRecordEntity>,
        incidents: List<IncidentEntity>,
        documents: List<ForestDocumentEntity>
    ): FootprintDataset {
        val discoveredStaff = buildSet {
            digitalDiaries.mapNotNull { it.authorName.trim().takeIf { s -> s.isNotBlank() } }.forEach(::add)
            dailyDiaries.mapNotNull { it.employeeName.trim().takeIf { s -> s.isNotBlank() } }.forEach(::add)
            patrols.mapNotNull { it.employeeName.trim().takeIf { s -> s.isNotBlank() } }.forEach(::add)
            attendance.mapNotNull { it.employeeName.trim().takeIf { s -> s.isNotBlank() } }.forEach(::add)
            wildlife.mapNotNull { it.observerName.trim().takeIf { s -> s.isNotBlank() } }.forEach(::add)
        }.sorted()

        val fDigital = digitalDiaries.filter {
            isDateInFilter(it.date, dateFilter) &&
                matchesStaff(it.authorName, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fDaily = dailyDiaries.filter {
            isDateInFilter(it.date, dateFilter) &&
                matchesStaff(it.employeeName, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fAttendance = attendance.filter {
            isDateInFilter(it.date, dateFilter) &&
                matchesStaff(it.employeeName, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fPatrols = patrols.filter {
            isDateInFilter(it.date, dateFilter) &&
                matchesStaff(it.employeeName, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fWildlife = wildlife.filter {
            isDateInFilter(it.date, dateFilter) &&
                matchesStaff(it.observerName, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fWater = waterPoints.filter {
            isDateInFilter(it.inspectionDate, dateFilter) &&
                matchesStaff(it.inspectorName, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fNaka = nakaRecords.filter {
            isDateInFilter(it.date, dateFilter) &&
                matchesStaff("", it.ownerUid, currentUserId, currentOfficerName, if (isAdminAuditView) ALL_STAFF_KEY else staffFilterKey, isAdminAuditView)
        }
        val fIncidents = incidents.filter {
            isDateInFilter(it.dateTime, dateFilter) &&
                matchesStaff(it.reportingStaff, it.ownerUid, currentUserId, currentOfficerName, staffFilterKey, isAdminAuditView)
        }
        val fDocs = documents.filter {
            isDateInFilter(it.date, dateFilter)
        }

        // Load real watermarked GPS Camera evidence
        val gpsCameraRaw = runCatching { GpsCameraStore.loadEvidenceList(context) }.getOrDefault(emptyList())
        val fGpsCamera = gpsCameraRaw.filter { item ->
            val iso = millisToIso(item.timestampMs)
            isDateInFilter(iso, dateFilter) &&
                if (isAdminAuditView && staffFilterKey != ALL_STAFF_KEY) {
                    item.officerName.trim().equals(staffFilterKey.trim(), ignoreCase = true)
                } else if (!isAdminAuditView && currentOfficerName.isNotBlank()) {
                    item.officerName.isBlank() || item.officerName.trim().equals(currentOfficerName.trim(), ignoreCase = true)
                } else true
        }

        // Build unified Evidence Vault with SHA-256 verification hash
        val evidence = buildList {
            fGpsCamera.forEach { cam ->
                val hash = cam.sha256Hash.ifBlank {
                    DigitalDiaryHelper.computeSha256Hex(cam.filePath, "${cam.proofCode}|${cam.latitude}|${cam.longitude}|${cam.timestampMs}")
                }
                add(
                    FootprintEvidenceItem(
                        id = "cam_${cam.id}",
                        title = "${cam.categoryTag.labelGu}${if (cam.note.isNotBlank()) " • ${cam.note.take(40)}" else ""}",
                        sourceLabel = "GPS કેમેરા",
                        dateIso = millisToIso(cam.timestampMs),
                        timeText = cam.dateTimeDisplay.substringAfter(" ", ""),
                        beat = cam.beatName,
                        officerName = cam.officerName,
                        localPath = cam.filePath,
                        isPdf = false,
                        isVideo = cam.mediaType == GpsMediaType.VIDEO,
                        hasGps = cam.hasGpsFix,
                        latitude = cam.latitude,
                        longitude = cam.longitude,
                        accuracyMeters = cam.accuracyMeters,
                        sha256Hex = hash,
                        proofCode = cam.proofCode,
                        timestampMs = cam.timestampMs
                    )
                )
            }
            fDigital.forEach { note ->
                DigitalDiaryHelper.parseAttachments(note.attachmentsJson).forEach { att ->
                    if (att.localPath.isNotBlank() && any { it.localPath == att.localPath }) return@forEach
                    val hash = DigitalDiaryHelper.computeSha256Hex(
                        att.localPath,
                        "${note.id}|${att.name}|${note.date}|${att.sizeBytes}"
                    )
                    add(
                        FootprintEvidenceItem(
                            id = "dd_${note.id}_${att.id}",
                            title = att.name.ifBlank { note.title },
                            sourceLabel = "ડિજિટલ ડાયરી",
                            dateIso = note.date,
                            timeText = note.time,
                            beat = note.beatOrLocation,
                            officerName = note.authorName,
                            localPath = att.localPath,
                            isPdf = att.kind.equals("PDF", ignoreCase = true),
                            isVideo = false,
                            hasGps = false,
                            latitude = 0.0,
                            longitude = 0.0,
                            accuracyMeters = 0f,
                            sha256Hex = hash,
                            proofCode = "DD-${note.id.take(8).uppercase(Locale.US)}",
                            timestampMs = note.updatedAtMillis
                        )
                    )
                }
            }
            fWildlife.filter { it.photoPath.isNotBlank() }.forEach { w ->
                if (any { it.localPath == w.photoPath }) return@forEach
                val hash = DigitalDiaryHelper.computeSha256Hex(
                    w.photoPath,
                    "${w.id}|${w.species}|${w.latitude}|${w.longitude}|${w.date}"
                )
                add(
                    FootprintEvidenceItem(
                        id = "wl_${w.id}",
                        title = "${w.species} (${w.entryCategory})",
                        sourceLabel = "વન્યજીવ / PBR",
                        dateIso = w.date,
                        timeText = w.time,
                        beat = w.beat,
                        officerName = w.observerName,
                        localPath = w.photoPath,
                        isPdf = false,
                        isVideo = false,
                        hasGps = w.latitude != 0.0 || w.longitude != 0.0,
                        latitude = w.latitude,
                        longitude = w.longitude,
                        accuracyMeters = 0f,
                        sha256Hex = hash,
                        proofCode = "WL-${w.id.take(8).uppercase(Locale.US)}",
                        timestampMs = w.createdAtMillis
                    )
                )
            }
            fWater.filter { it.photoPath.isNotBlank() }.forEach { wp ->
                if (any { it.localPath == wp.photoPath }) return@forEach
                val hash = DigitalDiaryHelper.computeSha256Hex(
                    wp.photoPath,
                    "${wp.id}|${wp.name}|${wp.latitude}|${wp.longitude}|${wp.inspectionDate}"
                )
                add(
                    FootprintEvidenceItem(
                        id = "wp_${wp.id}",
                        title = "વોટર પોઈન્ટ: ${wp.name}",
                        sourceLabel = "વોટરહોલ",
                        dateIso = wp.inspectionDate,
                        timeText = "",
                        beat = wp.beat,
                        officerName = wp.inspectorName,
                        localPath = wp.photoPath,
                        isPdf = false,
                        isVideo = false,
                        hasGps = wp.latitude != 0.0 || wp.longitude != 0.0,
                        latitude = wp.latitude,
                        longitude = wp.longitude,
                        accuracyMeters = 0f,
                        sha256Hex = hash,
                        proofCode = "WP-${wp.id.take(8).uppercase(Locale.US)}",
                        timestampMs = wp.createdAtMillis
                    )
                )
            }
            fDocs.filter { it.filePath.isNotBlank() || it.pdfName.isNotBlank() }.forEach { doc ->
                val isPdfDoc = doc.filePath.endsWith(".pdf", true) || doc.pdfName.isNotBlank()
                val hash = DigitalDiaryHelper.computeSha256Hex(
                    doc.filePath,
                    "${doc.id}|${doc.title}|${doc.docNumber}|${doc.date}"
                )
                add(
                    FootprintEvidenceItem(
                        id = "doc_${doc.id}",
                        title = doc.title,
                        sourceLabel = "દસ્તાવેજ",
                        dateIso = doc.date,
                        timeText = "",
                        beat = doc.beat,
                        officerName = currentOfficerName,
                        localPath = doc.filePath,
                        isPdf = isPdfDoc,
                        isVideo = false,
                        hasGps = false,
                        latitude = 0.0,
                        longitude = 0.0,
                        accuracyMeters = 0f,
                        sha256Hex = hash,
                        proofCode = doc.docNumber.ifBlank { "DOC-${doc.id.take(6).uppercase(Locale.US)}" },
                        timestampMs = doc.createdAtMillis
                    )
                )
            }
        }.sortedByDescending { it.timestampMs }

        // Build chronological unified Activity Timeline
        val timeline = buildList {
            fAttendance.forEach { a ->
                add(
                    FootprintTimelineEvent(
                        id = "att_${a.id}",
                        dateIso = a.date,
                        timeText = "હાજરી",
                        sortMillis = a.updatedAtMillis,
                        kind = FootprintEventKind.ATTENDANCE,
                        title = "${a.employeeName} — ${a.status}",
                        detail = a.dutyAllocation.ifBlank { a.notes.ifBlank { "દૈનિક હાજરી નોંધાયેલ" } },
                        actorName = a.employeeName,
                        beat = a.beat
                    )
                )
            }
            fPatrols.forEach { p ->
                add(
                    FootprintTimelineEvent(
                        id = "pat_${p.id}",
                        dateIso = p.date,
                        timeText = listOf(p.startTime, p.endTime).filter { it.isNotBlank() }.joinToString(" - "),
                        sortMillis = p.updatedAtMillis,
                        kind = FootprintEventKind.PATROL,
                        title = "GPS પેટ્રોલિંગ: ${String.format(Locale.US, "%.2f", p.distanceKm)} km",
                        detail = buildString {
                            append(p.beat.substringBefore(" ("))
                            if (p.totalDurationMinutes > 0) append(" • ${p.totalDurationMinutes} મિનિટ")
                            if (p.notes.isNotBlank()) append(" • ${p.notes.take(80)}")
                        },
                        actorName = p.employeeName,
                        beat = p.beat
                    )
                )
            }
            fGpsCamera.forEach { c ->
                add(
                    FootprintTimelineEvent(
                        id = "cam_ev_${c.id}",
                        dateIso = millisToIso(c.timestampMs),
                        timeText = c.dateTimeDisplay.substringAfter(" ", ""),
                        sortMillis = c.timestampMs,
                        kind = FootprintEventKind.GPS_EVIDENCE,
                        title = "GPS પુરાવો: ${c.categoryTag.labelGu}",
                        detail = "${c.proofCode} • ${c.formatLatLng(6)}",
                        actorName = c.officerName,
                        beat = c.beatName
                    )
                )
            }
            fDaily.forEach { d ->
                add(
                    FootprintTimelineEvent(
                        id = "day_${d.id}",
                        dateIso = d.date,
                        timeText = d.patrolStartTime.ifBlank { d.dutyTime },
                        sortMillis = d.updatedAtMillis,
                        kind = FootprintEventKind.DAILY_DIARY,
                        title = d.patrolRoute.ifBlank { "દૈનિક ડાયરી નોંધ" },
                        detail = d.dayWork.ifBlank { d.wildlifeObservation.ifBlank { d.otherNotes } }.take(120),
                        actorName = d.employeeName,
                        beat = d.post
                    )
                )
            }
            fDigital.filterNot { it.id.startsWith(DigitalDiaryHelper.PREFIX_SYNC_DAILY) || it.id.startsWith(DigitalDiaryHelper.PREFIX_SYNC_PATROL) }.forEach { dd ->
                add(
                    FootprintTimelineEvent(
                        id = "dig_${dd.id}",
                        dateIso = dd.date,
                        timeText = dd.time,
                        sortMillis = dd.updatedAtMillis,
                        kind = FootprintEventKind.DIGITAL_DIARY,
                        title = dd.title,
                        detail = dd.content.take(120),
                        actorName = dd.authorName,
                        beat = dd.beatOrLocation
                    )
                )
            }
            fWildlife.forEach { w ->
                add(
                    FootprintTimelineEvent(
                        id = "wl_ev_${w.id}",
                        dateIso = w.date,
                        timeText = w.time,
                        sortMillis = w.createdAtMillis,
                        kind = FootprintEventKind.WILDLIFE,
                        title = "${w.species} (${w.totalCount})",
                        detail = w.indirectSigns.ifBlank { w.behaviour.ifBlank { w.notes } }.take(100),
                        actorName = w.observerName,
                        beat = w.beat
                    )
                )
            }
            fWater.forEach { wp ->
                add(
                    FootprintTimelineEvent(
                        id = "wp_ev_${wp.id}",
                        dateIso = wp.inspectionDate,
                        timeText = "તપાસ",
                        sortMillis = wp.updatedAtMillis,
                        kind = FootprintEventKind.WATER,
                        title = "${wp.name} • ${wp.waterLevel}",
                        detail = wp.notes.ifBlank { "વોટર પોઈન્ટ નિરીક્ષણ" }.take(100),
                        actorName = wp.inspectorName,
                        beat = wp.beat
                    )
                )
            }
            fNaka.forEach { nk ->
                add(
                    FootprintTimelineEvent(
                        id = "nk_ev_${nk.id}",
                        dateIso = nk.date,
                        timeText = nk.time.ifBlank { nk.entryTime },
                        sortMillis = nk.createdAtMillis,
                        kind = FootprintEventKind.NAKA,
                        title = "નાકા: ${nk.vehicleNumber} (${nk.vehicleType})",
                        detail = "${nk.visitorCount} મુલાકાતી • ${nk.visitPurpose}".trim(' ', '•'),
                        actorName = currentOfficerName,
                        beat = ""
                    )
                )
            }
            fIncidents.forEach { inc ->
                add(
                    FootprintTimelineEvent(
                        id = "inc_ev_${inc.id}",
                        dateIso = normalizeIsoDate(inc.dateTime).ifBlank { DateTimeHelper.todayIso() },
                        timeText = inc.dateTime.substringAfter(" ", ""),
                        sortMillis = inc.createdAtMillis,
                        kind = FootprintEventKind.INCIDENT,
                        title = "${inc.incidentType}${if (inc.porNumber.isNotBlank()) " (${inc.porNumber})" else ""}",
                        detail = inc.details.take(110),
                        actorName = inc.reportingStaff,
                        beat = inc.location
                    )
                )
            }
        }.sortedWith(
            compareByDescending<FootprintTimelineEvent> { it.dateIso }
                .thenByDescending { it.sortMillis }
        )

        val uniqueManualOrSyncedTotal = fDigital.size + fDaily.count { d ->
            fDigital.none { it.id == DigitalDiaryHelper.buildSyncedDailyDiaryId(d.id) }
        }

        val kpi = FootprintKpiSummary(
            totalNotesCount = uniqueManualOrSyncedTotal,
            digitalNotesCount = fDigital.size,
            dailyNotesCount = fDaily.size,
            patrolKm = fPatrols.sumOf { it.distanceKm },
            patrolCount = fPatrols.size,
            evidenceCount = evidence.size,
            wildlifeAndBeatCount = fWildlife.size + fWater.size + fNaka.size + fIncidents.size
        )

        val staffLabel = when {
            !isAdminAuditView -> currentOfficerName.ifBlank { "ફિલ્ડ સ્ટાફ" }
            staffFilterKey == ALL_STAFF_KEY -> "સમગ્ર રાઉન્ડ સ્ટાફ (${discoveredStaff.size.coerceAtLeast(1)})"
            else -> staffFilterKey
        }

        return FootprintDataset(
            dateFilter = dateFilter,
            staffFilterLabel = staffLabel,
            isAdminAuditView = isAdminAuditView,
            availableStaff = discoveredStaff,
            digitalDiaries = fDigital,
            dailyDiaries = fDaily,
            attendance = fAttendance,
            patrols = fPatrols,
            wildlife = fWildlife,
            waterPoints = fWater,
            nakaRecords = fNaka,
            incidents = fIncidents,
            documents = fDocs,
            timelineEvents = timeline,
            evidenceItems = evidence,
            kpi = kpi
        )
    }

    fun buildWhatsAppSummary(dataset: FootprintDataset, beatName: String): String {
        return ReportAndExportEngine.stripMarkdownFormatting(
            buildString {
                appendLine("🇮🇳 ગુજરાત વન વિભાગ — ડિજિટલ ફૂટપ્રિન્ટ સારાંશ")
                appendLine("🌿 ખોડિયાર રાઉન્ડ, ગિરનાર અભયારણ્ય, જુનાગઢ")
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                appendLine("👮 સ્ટાફ / ઓડિટ: ${dataset.staffFilterLabel}")
                if (beatName.isNotBlank()) appendLine("📍 બીટ: ${beatName.substringBefore(" (")}")
                appendLine("🗓️ સમયગાળો: ${dataset.dateFilter.labelGu}")
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                appendLine("📝 કુલ નોંધો: ${dataset.kpi.totalNotesCount} (ડિજિટલ: ${dataset.kpi.digitalNotesCount} | દૈનિક: ${dataset.kpi.dailyNotesCount})")
                appendLine("🥾 GPS પેટ્રોલિંગ: ${ReportAndExportEngine.formatDistanceKm(dataset.kpi.patrolKm)} km (${dataset.kpi.patrolCount} રૂટ)")
                appendLine("📸 GPS પુરાવા ફોટા/દસ્તાવેજ: ${dataset.kpi.evidenceCount}")
                appendLine("🦁 વન્યજીવ / બીટ લોગ: ${dataset.kpi.wildlifeAndBeatCount} (વન્યજીવ: ${dataset.wildlife.size} | વોટરહોલ: ${dataset.waterPoints.size} | નાકા: ${dataset.nakaRecords.size})")
                if (dataset.patrols.isNotEmpty()) {
                    appendLine()
                    appendLine("તાજેતરના પેટ્રોલિંગ:")
                    dataset.patrols.take(3).forEach { p ->
                        appendLine("• ${DateTimeHelper.formatDisplayDate(p.date)} | ${p.beat.substringBefore(" (")} — ${String.format(Locale.US, "%.2f", p.distanceKm)} km")
                    }
                }
                appendLine("━━━━━━━━━━━━━━━━━━━━")
                append("Generated by Khodiyar Round • સુરક્ષિત ડિજિટલ રેકોર્ડ")
            }
        )
    }

    fun isLocalFilePresent(path: String): Boolean {
        return path.isNotBlank() && !path.startsWith("http") && File(path).exists()
    }
}
