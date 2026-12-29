package com.example.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.local.DailyDiaryEntity
import com.example.data.local.DigitalDiaryEntity
import com.example.data.local.PatrolSessionEntity
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

data class DigitalDiaryAttachment(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(12),
    val kind: String = "PHOTO", // PHOTO or PDF
    val name: String = "",
    val localPath: String = "",
    val downloadUrl: String = "",
    val sizeBytes: Long = 0L
)

enum class DigitalDiarySourceKind(
    val badgeLabel: String,
    val isAuto: Boolean
) {
    AUTO_PATROL("ઓટો • પેટ્રોલિંગ", true),
    AUTO_DAILY_DIARY("ઓટો • દૈનિક ડાયરી", true),
    AUTO_GPS_LOG("ઓટો • GPS ફોટો / લોગ", true),
    MANUAL("મેન્યુઅલ નોંધ", false)
}

enum class DigitalDiaryFilter(val label: String) {
    ALL("બધી"),
    PINNED("મહત્વની (Pinned)"),
    AUTO("ઓટો"),
    MANUAL("મેન્યુઅલ"),
    MEDIA("ફોટો/PDF")
}

object DigitalDiaryHelper {
    const val PREFIX_SYNC_DAILY = "sync_daily_"
    const val PREFIX_SYNC_PATROL = "sync_patrol_"
    const val PREFIX_SYNC_GPS = "sync_gps_"

    fun resolveSourceKind(note: DigitalDiaryEntity): DigitalDiarySourceKind {
        return when {
            note.id.startsWith(PREFIX_SYNC_PATROL) -> DigitalDiarySourceKind.AUTO_PATROL
            note.id.startsWith(PREFIX_SYNC_DAILY) -> DigitalDiarySourceKind.AUTO_DAILY_DIARY
            note.id.startsWith(PREFIX_SYNC_GPS) -> DigitalDiarySourceKind.AUTO_GPS_LOG
            else -> DigitalDiarySourceKind.MANUAL
        }
    }

    fun hasMediaAttachment(note: DigitalDiaryEntity): Boolean {
        val raw = note.attachmentsJson.trim()
        if (raw.isBlank() || raw == "[]") return false
        return parseAttachments(raw).isNotEmpty()
    }

    fun buildSyncedDailyDiaryId(dailyId: String): String = "$PREFIX_SYNC_DAILY$dailyId"
    fun buildSyncedPatrolId(patrolId: String): String = "$PREFIX_SYNC_PATROL$patrolId"
    fun buildSyncedGpsId(proofCode: String): String {
        val safe = proofCode.trim().replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "$PREFIX_SYNC_GPS$safe"
    }

    fun buildSyncedFromDailyDiary(
        daily: DailyDiaryEntity,
        existing: DigitalDiaryEntity? = null
    ): DigitalDiaryEntity {
        val routeLabel = daily.patrolRoute.trim()
            .ifBlank { daily.post.substringBefore(" (").trim() }
        val title = buildString {
            if (routeLabel.isNotBlank()) append("દૈનિક ડાયરી: $routeLabel")
            else append("દૈનિક ડાયરી નોંધ")
            if (daily.patrolDistanceKm > 0.0) {
                append(" (${ReportAndExportEngine.formatDistanceKm(daily.patrolDistanceKm)} km)")
            }
        }
        val content = buildString {
            if (daily.dayWork.isNotBlank()) appendLine("કામગીરી: ${daily.dayWork.trim()}")
            if (daily.wildlifeObservation.isNotBlank()) appendLine("વન્યજીવ: ${daily.wildlifeObservation.trim()}")
            if (daily.waterPointStatus.isNotBlank()) appendLine("પાણી કુંડ: ${daily.waterPointStatus.trim()}")
            if (daily.fireLineWork.isNotBlank()) appendLine("ફાયર લાઇન: ${daily.fireLineWork.trim()}")
            if (daily.patrolRoute.isNotBlank()) appendLine("રૂટ: ${daily.patrolRoute.trim()}")
            if (daily.patrolDistanceKm > 0.0) {
                appendLine("અંતર: ${ReportAndExportEngine.formatDistanceKm(daily.patrolDistanceKm)} km")
            }
            val timeRange = ReportAndExportEngine.formatDiaryTimeRange(
                daily.patrolStartTime,
                daily.patrolEndTime,
                daily.dutyTime
            )
            if (timeRange.isNotBlank()) appendLine("સમય: $timeRange")
            if (daily.startGps.isNotBlank()) appendLine("શરૂઆત GPS: ${daily.startGps}")
            if (daily.endGps.isNotBlank()) appendLine("અંત GPS: ${daily.endGps}")
            if (daily.otherNotes.isNotBlank()) appendLine("અન્ય નોંધ: ${daily.otherNotes.trim()}")
            if (daily.workflowStatus.isNotBlank()) appendLine("સ્થિતિ: ${daily.workflowStatus}")
        }.trim()

        val attachments = mutableListOf<DigitalDiaryAttachment>()
        val existingAtts = existing?.let { parseAttachments(it.attachmentsJson) }.orEmpty()
        attachments.addAll(existingAtts)
        if (daily.photoPath.isNotBlank() && attachments.none { it.localPath == daily.photoPath || it.downloadUrl == daily.photoPath }) {
            val isRemote = daily.photoPath.startsWith("http://") || daily.photoPath.startsWith("https://")
            val file = if (!isRemote) File(daily.photoPath) else null
            attachments.add(
                DigitalDiaryAttachment(
                    id = "daily_photo_${daily.id.take(10)}",
                    kind = "PHOTO",
                    name = file?.name?.takeIf { it.isNotBlank() } ?: "daily_photo_${daily.date}.jpg",
                    localPath = if (!isRemote) daily.photoPath else "",
                    downloadUrl = if (isRemote) daily.photoPath else "",
                    sizeBytes = file?.takeIf { it.exists() }?.length() ?: 0L
                )
            )
        }

        val timeDisplay = daily.patrolStartTime.ifBlank { daily.dutyTime }.ifBlank { DateTimeHelper.currentTime() }
        return DigitalDiaryEntity(
            id = buildSyncedDailyDiaryId(daily.id),
            ownerUid = daily.ownerUid,
            date = daily.date.ifBlank { DateTimeHelper.todayIso() },
            time = timeDisplay,
            title = title.take(140),
            beatOrLocation = daily.post.trim(),
            content = content,
            attachmentsJson = encodeAttachments(attachments),
            isPinned = existing?.isPinned ?: false,
            authorName = daily.employeeName.ifBlank { existing?.authorName.orEmpty() },
            createdAtMillis = existing?.createdAtMillis ?: daily.createdAtMillis,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun buildSyncedFromPatrol(
        patrol: PatrolSessionEntity,
        existing: DigitalDiaryEntity? = null
    ): DigitalDiaryEntity {
        val beatShort = patrol.beat.substringBefore(" (").trim().ifBlank { "ખોડિયાર રાઉન્ડ" }
        val distText = String.format(Locale.US, "%.2f", patrol.distanceKm)
        val avgSpeed = if (patrol.totalDurationMinutes > 0 && patrol.distanceKm > 0.0) {
            patrol.distanceKm / (patrol.totalDurationMinutes / 60.0)
        } else 0.0
        val content = buildString {
            appendLine("બીટ: ${patrol.beat.ifBlank { beatShort }}")
            appendLine("કુલ અંતર: $distText km")
            if (patrol.totalDurationMinutes > 0) {
                appendLine("સમયગાળો: ${patrol.totalDurationMinutes} મિનિટ")
            }
            if (avgSpeed > 0.0) {
                appendLine("સરેરાશ ઝડપ: ${String.format(Locale.US, "%.1f", avgSpeed)} km/h")
            }
            if (patrol.startTime.isNotBlank() || patrol.endTime.isNotBlank()) {
                appendLine("સમય: ${patrol.startTime} થી ${patrol.endTime}")
            }
            if (patrol.coveragePercent > 0.0) {
                appendLine("કવરેજ: ${String.format(Locale.US, "%.0f", patrol.coveragePercent)}%")
            }
            if (patrol.notes.isNotBlank()) {
                appendLine("નોંધ: ${patrol.notes.trim()}")
            }
        }.trim()

        return DigitalDiaryEntity(
            id = buildSyncedPatrolId(patrol.id),
            ownerUid = patrol.ownerUid,
            date = patrol.date.ifBlank { DateTimeHelper.todayIso() },
            time = patrol.endTime.ifBlank { patrol.startTime }.ifBlank { DateTimeHelper.currentTime() },
            title = "GPS પેટ્રોલિંગ: $beatShort ($distText km)",
            beatOrLocation = patrol.beat.ifBlank { beatShort },
            content = content,
            attachmentsJson = existing?.attachmentsJson ?: "[]",
            isPinned = existing?.isPinned ?: false,
            authorName = patrol.employeeName.ifBlank { existing?.authorName.orEmpty() },
            createdAtMillis = existing?.createdAtMillis ?: patrol.createdAtMillis,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    fun computeSha256Hex(filePath: String, fallbackMeta: String): String {
        val cleanPath = filePath.trim()
        if (cleanPath.isNotBlank() && !cleanPath.startsWith("http")) {
            val file = File(cleanPath)
            if (file.exists() && file.isFile && file.length() > 0L) {
                val digest = runCatching {
                    val md = MessageDigest.getInstance("SHA-256")
                    FileInputStream(file).use { input ->
                        val buf = ByteArray(8192)
                        var read = input.read(buf)
                        while (read != -1) {
                            md.update(buf, 0, read)
                            read = input.read(buf)
                        }
                    }
                    md.digest().joinToString("") { "%02x".format(it) }
                }.getOrNull()
                if (!digest.isNullOrBlank()) return digest
            }
        }
        return runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            md.update(fallbackMeta.toByteArray(Charsets.UTF_8))
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("")
    }

    fun parseAttachments(json: String): List<DigitalDiaryAttachment> {
        if (json.isBlank() || json.trim() == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(json)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val localPath = obj.optString("localPath", "")
                    val downloadUrl = obj.optString("downloadUrl", "")
                    if (localPath.isBlank() && downloadUrl.isBlank()) continue
                    add(
                        DigitalDiaryAttachment(
                            id = obj.optString("id").ifBlank { "att_$i" },
                            kind = obj.optString("kind", "PHOTO").uppercase(),
                            name = obj.optString("name", "attachment"),
                            localPath = localPath,
                            downloadUrl = downloadUrl,
                            sizeBytes = obj.optLong("sizeBytes", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun encodeAttachments(items: List<DigitalDiaryAttachment>): String {
        val arr = JSONArray()
        items.forEach { a ->
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("kind", a.kind.uppercase())
                    put("name", a.name.take(240))
                    put("localPath", a.localPath.take(500))
                    put("downloadUrl", a.downloadUrl.take(2000))
                    put("sizeBytes", a.sizeBytes.coerceAtLeast(0L))
                }
            )
        }
        return arr.toString()
    }

    fun copyUriToLocalAttachment(
        context: Context,
        uri: Uri,
        kind: String,
        noteFolderKey: String
    ): DigitalDiaryAttachment? {
        return runCatching {
            val safeFolder = noteFolderKey.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "draft" }
            val dir = File(context.filesDir, "digital_diary_attachments/$safeFolder").apply { mkdirs() }
            val displayName = resolveDisplayName(context, uri)
                ?: if (kind.uppercase() == "PDF") "document_${System.currentTimeMillis()}.pdf"
                else "photo_${System.currentTimeMillis()}.jpg"
            val cleanName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").takeLast(120)
            val extFallback = if (kind.uppercase() == "PDF" && !cleanName.endsWith(".pdf", true)) ".pdf" else ""
            val destFile = File(dir, "${System.currentTimeMillis()}_${cleanName}$extFallback")
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (!destFile.exists() || destFile.length() == 0L) return null
            DigitalDiaryAttachment(
                id = UUID.randomUUID().toString().replace("-", "").take(12),
                kind = kind.uppercase(),
                name = displayName,
                localPath = destFile.absolutePath,
                downloadUrl = "",
                sizeBytes = destFile.length()
            )
        }.getOrNull()
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() } else null
            }
        }.getOrNull()
    }

    fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = bytes / 1024.0
        return if (kb >= 1024.0) String.format(Locale.US, "%.1f MB", kb / 1024.0)
        else String.format(Locale.US, "%.0f KB", kb)
    }

    fun generateWhatsAppMessage(note: DigitalDiaryEntity): String {
        val attachments = parseAttachments(note.attachmentsJson)
        val photoCount = attachments.count { it.kind == "PHOTO" }
        val pdfCount = attachments.count { it.kind == "PDF" }
        val source = resolveSourceKind(note)
        return buildString {
            appendLine("ડિજિટલ ડાયરી નોંધ${if (note.isPinned) " (મહત્વની)" else ""}")
            appendLine("ગુજરાત વન વિભાગ • ખોડિયાર રાઉન્ડ")
            appendLine("સોર્સ: ${source.badgeLabel}")
            appendLine("-------------------------")
            appendLine("શીર્ષક: ${note.title}")
            appendLine("તારીખ: ${DateTimeHelper.formatDisplayDate(note.date)}${if (note.time.isNotBlank()) " | સમય: ${note.time}" else ""}")
            if (note.beatOrLocation.isNotBlank()) {
                appendLine("બીટ / સ્થળ: ${note.beatOrLocation}")
            }
            if (note.authorName.isNotBlank()) {
                appendLine("નોંધ કરનાર: ${note.authorName}")
            }
            if (note.content.isNotBlank()) {
                appendLine()
                appendLine(note.content.trim())
            }
            if (photoCount > 0 || pdfCount > 0) {
                appendLine()
                val parts = buildList {
                    if (photoCount > 0) add("ફોટા: $photoCount")
                    if (pdfCount > 0) add("PDF: $pdfCount")
                }
                appendLine("અટેચમેન્ટ: ${parts.joinToString(" • ")}")
            }
        }.trim()
    }

    fun writeNotePdf(
        context: Context,
        outputStream: OutputStream,
        note: DigitalDiaryEntity
    ) {
        val attachments = parseAttachments(note.attachmentsJson)
        val source = resolveSourceKind(note)
        val attachmentLines = if (attachments.isEmpty()) {
            ""
        } else {
            "\n\nઅટેચમેન્ટ યાદી:\n" + attachments.mapIndexed { idx, att ->
                "${idx + 1}. [${att.kind}] ${att.name} ${formatSize(att.sizeBytes)}".trim()
            }.joinToString("\n")
        }
        val body = buildString {
            appendLine("સોર્સ: ${source.badgeLabel}")
            if (note.beatOrLocation.isNotBlank()) appendLine("બીટ / સ્થળ: ${note.beatOrLocation}")
            if (note.authorName.isNotBlank()) appendLine("નોંધ કરનાર: ${note.authorName}")
            if (note.isPinned) appendLine("સ્થિતિ: મહત્વની નોંધ (Pinned)")
            appendLine()
            append(note.content.trim().ifBlank { "(વિગતવાર નોંધ ખાલી છે)" })
            append(attachmentLines)
        }
        ReportAndExportEngine.writePdfReport(
            context = context,
            outputStream = outputStream,
            title = "ડિજિટલ ડાયરી: ${note.title}",
            subtitle = "તારીખ: ${DateTimeHelper.formatDisplayDate(note.date)}${if (note.time.isNotBlank()) " | સમય: ${note.time}" else ""}",
            headers = emptyList(),
            rows = emptyList(),
            bodyParagraph = body
        )
    }
}
