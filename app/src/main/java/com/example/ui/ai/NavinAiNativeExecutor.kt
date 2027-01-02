package com.example.ui.ai

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import com.example.data.eaglecall.EagleCallStore
import com.example.data.local.AttendanceEntity
import com.example.data.local.EmployeeEntity
import com.example.data.model.UserAccessRecord
import com.example.data.patrol.PatrolScheduleStore
import com.example.data.preferences.OfficerSession
import com.example.data.task.NightDutyScheduleStore
import com.example.ui.register.RegisterStore
import com.example.util.DateTimeHelper
import java.net.URLEncoder
import java.util.Locale

data class NavinAiActionContext(
    val session: OfficerSession = OfficerSession(),
    val currentUserId: String = "",
    val employees: List<EmployeeEntity> = emptyList(),
    val attendance: List<AttendanceEntity> = emptyList(),
    val accessUsers: List<UserAccessRecord> = emptyList()
)

data class NavinAiActionExecutionResult(
    val replyText: String,
    val badgeLabel: String,
    val isSuccess: Boolean = true
)

/**
 * Real Android native executor for Navin AI voice & action commands.
 * - Uses CameraManager.setTorchMode for flashlight control
 * - Uses Intent.ACTION_DIAL (zero dangerous CALL_PHONE permission required)
 * - Uses mailto:/wa.me/smsto: & <queries>-declared app launcher intents
 * - Reads live data strictly from Attendance, Employees, AccessUsers, PatrolScheduleStore,
 *   NightDutyScheduleStore, EagleCallStore, and RegisterStore (zero mock data).
 */
object NavinAiNativeExecutor {

    @Volatile
    private var torchEnabledState: Boolean = false

    fun isTorchEnabled(): Boolean = torchEnabledState

    fun toggleTorch(context: Context, enable: Boolean): Result<Boolean> = runCatching {
        val manager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
            ?: error("આ ઉપકરણમાં કેમેરા/ટોર્ચ સેવા ઉપલબ્ધ નથી.")
        val cameraId = manager.cameraIdList.firstOrNull { id ->
            val chars = manager.getCameraCharacteristics(id)
            val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            val isBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            hasFlash && isBack
        } ?: manager.cameraIdList.firstOrNull { id ->
            manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        } ?: error("આ ફોનમાં ફ્લેશલાઈટ/ટોર્ચ ઉપલબ્ધ નથી.")

        manager.setTorchMode(cameraId, enable)
        torchEnabledState = enable
        enable
    }

    fun resolvePhoneNumber(
        context: Context,
        queryOrName: String,
        phoneHint: String,
        actionContext: NavinAiActionContext
    ): Pair<String, String> {
        // 1. Direct digits from phoneHint or inside queryOrName
        val rawHintDigits = sanitizePhoneForDial(phoneHint)
        if (rawHintDigits.count { it.isDigit() } >= 7) {
            return queryOrName.ifBlank { rawHintDigits } to rawHintDigits
        }
        val embeddedDigits = Regex("""\+?\d[\d\s\-]{6,14}\d""").find(queryOrName)?.value.orEmpty()
        val cleanEmbedded = sanitizePhoneForDial(embeddedDigits)
        if (cleanEmbedded.count { it.isDigit() } >= 7) {
            return cleanEmbedded to cleanEmbedded
        }

        val lower = queryOrName.lowercase(Locale.ROOT).trim()
        val normalizedQuery = normalizeNameKey(queryOrName)

        // 2. Eagle Call number lookup
        if (lower.contains("ઇગલ") || lower.contains("eagle") || lower.contains("5:30") || lower.contains("5.30")) {
            val userKey = EagleCallStore.sanitizeUserKey(
                actionContext.currentUserId,
                actionContext.session.displayName
            )
            val eagleSettings = EagleCallStore.loadLocal(context, userKey, actionContext.session.role)
            val eagleNumber = eagleSettings.phoneNumber.trim()
                .ifBlank { EagleCallStore.loadActiveLocal(context)?.phoneNumber.orEmpty().trim() }
                .ifBlank { actionContext.session.controlRoomPhone.trim() }
                .ifBlank { actionContext.session.rfoPhone.trim() }
            if (eagleNumber.isNotBlank()) {
                return "ઇગલ કોલ" to sanitizePhoneForDial(eagleNumber)
            }
            return "ઇગલ કોલ" to ""
        }

        // 3. Role shortcuts from session settings
        if (lower.contains("આરએફઓ") || lower.contains("rfo")) {
            val n = actionContext.session.rfoPhone.trim()
            if (n.isNotBlank()) return "RFO સાહેબ" to sanitizePhoneForDial(n)
        }
        if (lower.contains("વનપાલ") || lower.contains("forester")) {
            val n = actionContext.session.foresterPhone.trim()
            if (n.isNotBlank()) return "વનપાલ" to sanitizePhoneForDial(n)
        }
        if (lower.contains("કંટ્રોલ") || lower.contains("control")) {
            val n = actionContext.session.controlRoomPhone.trim()
            if (n.isNotBlank()) return "કંટ્રોલ રૂમ" to sanitizePhoneForDial(n)
        }

        // 4. Match against employees list
        if (normalizedQuery.isNotBlank()) {
            val queryTokens = queryOrName
                .split(Regex("[\\s.,/\\-]+"))
                .map { normalizeNameKey(it) }
                .filter { it.length >= 2 }

            val matchedEmployee = actionContext.employees.firstOrNull { emp ->
                val phone = emp.mobileNumber.ifBlank { emp.emergencyContactPhone }.trim()
                if (phone.isBlank()) return@firstOrNull false
                val empNorm = normalizeNameKey(emp.name)
                empNorm.contains(normalizedQuery) ||
                    normalizedQuery.contains(empNorm) ||
                    (queryTokens.isNotEmpty() && queryTokens.all { tok -> empNorm.contains(tok) })
            } ?: actionContext.employees.firstOrNull { emp ->
                val phone = emp.mobileNumber.ifBlank { emp.emergencyContactPhone }.trim()
                if (phone.isBlank()) return@firstOrNull false
                val empNorm = normalizeNameKey(emp.name)
                queryTokens.any { tok -> tok.length >= 3 && empNorm.contains(tok) }
            }

            if (matchedEmployee != null) {
                val p = matchedEmployee.mobileNumber.ifBlank { matchedEmployee.emergencyContactPhone }
                return matchedEmployee.name to sanitizePhoneForDial(p)
            }

            // 5. Match against accessUsers list
            val matchedUser = actionContext.accessUsers.firstOrNull { u ->
                if (u.mobileNumber.isBlank()) return@firstOrNull false
                val uNorm = normalizeNameKey(u.displayName)
                uNorm.contains(normalizedQuery) ||
                    normalizedQuery.contains(uNorm) ||
                    (queryTokens.isNotEmpty() && queryTokens.all { tok -> uNorm.contains(tok) })
            } ?: actionContext.accessUsers.firstOrNull { u ->
                if (u.mobileNumber.isBlank()) return@firstOrNull false
                val uNorm = normalizeNameKey(u.displayName)
                queryTokens.any { tok -> tok.length >= 3 && uNorm.contains(tok) }
            }

            if (matchedUser != null) {
                return matchedUser.displayName to sanitizePhoneForDial(matchedUser.mobileNumber)
            }
        }

        return queryOrName to ""
    }

    fun dialNumber(context: Context, rawNumber: String): Result<Unit> = runCatching {
        val clean = sanitizePhoneForDial(rawNumber)
        if (clean.isBlank()) error("માન્ય ફોન નંબર મળ્યો નથી.")
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun sendEmail(context: Context, to: String, subject: String, body: String): Result<Unit> = runCatching {
        val mailUri = StringBuilder("mailto:")
        if (to.isNotBlank()) mailUri.append(Uri.encode(to.trim()))
        val params = buildList {
            if (subject.isNotBlank()) add("subject=${URLEncoder.encode(subject, "UTF-8")}")
            if (body.isNotBlank()) add("body=${URLEncoder.encode(body, "UTF-8")}")
        }
        if (params.isNotEmpty()) mailUri.append("?").append(params.joinToString("&"))

        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse(mailUri.toString())).apply {
            if (subject.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, subject)
            if (body.isNotBlank()) putExtra(Intent.EXTRA_TEXT, body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "ઈમેલ એપ પસંદ કરો").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    fun openWhatsApp(context: Context, targetPhone: String, message: String): Result<Unit> = runCatching {
        val digitsOnly = targetPhone.filter { it.isDigit() }
        val normalizedPhone = when {
            digitsOnly.length == 10 -> "91$digitsOnly"
            digitsOnly.length > 10 -> digitsOnly
            else -> ""
        }
        val encodedMsg = URLEncoder.encode(message, "UTF-8")
        val url = when {
            normalizedPhone.isNotBlank() && message.isNotBlank() -> "https://wa.me/$normalizedPhone?text=$encodedMsg"
            normalizedPhone.isNotBlank() -> "https://wa.me/$normalizedPhone"
            message.isNotBlank() -> "https://wa.me/?text=$encodedMsg"
            else -> null
        }

        if (url != null) {
            val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                setPackage("com.whatsapp")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (waIntent.resolveActivity(context.packageManager) != null) {
                context.startActivity(waIntent)
            } else {
                val genericIntent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(genericIntent)
            }
        } else {
            openExternalApp(context, "whatsapp").getOrThrow()
        }
    }

    fun sendSms(context: Context, targetPhone: String, body: String): Result<Unit> = runCatching {
        val clean = sanitizePhoneForDial(targetPhone)
        val uri = if (clean.isNotBlank()) Uri.parse("smsto:$clean") else Uri.parse("smsto:")
        val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
            if (body.isNotBlank()) putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    fun openExternalApp(context: Context, appKey: String): Result<Unit> = runCatching {
        val pm = context.packageManager
        val launchIntent: Intent? = when (appKey.lowercase(Locale.ROOT)) {
            "whatsapp" -> pm.getLaunchIntentForPackage("com.whatsapp")
                ?: pm.getLaunchIntentForPackage("com.whatsapp.w4b")
            "gmail" -> pm.getLaunchIntentForPackage("com.google.android.gm")
                ?: Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
            "maps" -> pm.getLaunchIntentForPackage("com.google.android.apps.maps")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q="))
            "calculator" -> Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN,
                Intent.CATEGORY_APP_CALCULATOR
            )
            "calendar" -> Intent.makeMainSelectorActivity(
                Intent.ACTION_MAIN,
                Intent.CATEGORY_APP_CALENDAR
            )
            "camera" -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
            "settings" -> Intent(Settings.ACTION_SETTINGS)
            "dialer" -> Intent(Intent.ACTION_DIAL)
            "alarm" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            else -> null
        }

        val resolved = launchIntent ?: error("આ એપ ફોનમાં ઉપલબ્ધ નથી.")
        resolved.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(resolved)
    }

    fun buildLiveAttendanceSummary(
        context: Context,
        mode: String,
        actionContext: NavinAiActionContext
    ): String {
        val todayIso = DateTimeHelper.todayIso()
        val displayDate = DateTimeHelper.formatDisplayDate(todayIso)
        val cachedLiveRows = EagleCallStore.loadCachedSummaryRows(context, todayIso)
        val todayEntities = actionContext.attendance.filter { it.date == todayIso }

        if (mode == "EAGLE_REPORT") {
            val rows = EagleCallStore.buildStaffTimingRows(
                todayIso = todayIso,
                liveRecords = emptyList(),
                attendanceEntities = todayEntities
            ).let { regRows ->
                if (cachedLiveRows.isNotEmpty()) {
                    val liveNames = cachedLiveRows.map { it.staffName.lowercase(Locale.ROOT) }.toSet()
                    cachedLiveRows + regRows.filterNot { it.staffName.lowercase(Locale.ROOT) in liveNames }
                } else regRows
            }
            val duties = PatrolScheduleStore.load(context).entries
                .filter { it.dateIso == todayIso }
                .map { e ->
                    com.example.data.eaglecall.EagleCallTonightDuty(
                        id = e.id,
                        roundName = e.roundName,
                        teamCode = e.teamCode,
                        patrolTypeLabel = e.patrolTypeLabel,
                        isNight = e.isNight,
                        beats = e.beats,
                        staffNames = e.staffNames,
                        timeWindow = e.timeWindow,
                        startEndLocation = e.startEndLocation,
                        specialNotes = e.specialNotes
                    )
                }
            return EagleCallStore.formatShareableSummary(displayDate, rows, duties)
        }

        if (mode == "MY_ATTENDANCE") {
            val myName = actionContext.session.displayName.trim()
            val myNorm = normalizeNameKey(myName)
            val myLive = cachedLiveRows.firstOrNull {
                myNorm.isNotBlank() && normalizeNameKey(it.staffName).contains(myNorm)
            }
            val myReg = todayEntities.firstOrNull {
                myNorm.isNotBlank() && normalizeNameKey(it.employeeName).contains(myNorm)
            }
            return buildString {
                appendLine("> મારી આજની હાજરી ($displayDate)")
                if (myLive != null) {
                    appendLine("• નામ: ${myLive.staffName}")
                    appendLine("• સ્થિતિ: ${myLive.statusLabelGu}")
                    if (myLive.firstInTime.isNotBlank()) appendLine("• IN સમય: ${myLive.firstInTime}")
                    if (myLive.lastOutOrPunchTime.isNotBlank() && myLive.lastOutOrPunchTime != myLive.firstInTime) {
                        appendLine("• OUT સમય: ${myLive.lastOutOrPunchTime}")
                    }
                    if (myLive.activeDurationLabel.isNotBlank()) appendLine("• કુલ સમય: ${myLive.activeDurationLabel}")
                    if (myLive.beatOrRound.isNotBlank()) appendLine("• વિસ્તાર: ${myLive.beatOrRound}")
                } else if (myReg != null) {
                    appendLine("• નામ: ${myReg.employeeName}")
                    appendLine("• સ્થિતિ: ${attendanceCodeToGu(myReg.status)}")
                    if (myReg.beat.isNotBlank()) appendLine("• બીટ: ${myReg.beat}")
                    if (myReg.dutyAllocation.isNotBlank()) appendLine("• ફરજ: ${myReg.dutyAllocation}")
                    if (myReg.notes.isNotBlank()) appendLine("• નોંધ: ${myReg.notes}")
                } else {
                    appendLine("• ${myName.ifBlank { "આપની" }} આજની હાજરી હજી નોંધાયેલ નથી.")
                    appendLine("પરિણામ / નિષ્કર્ષ: 'હાજરી ખોલો' કહીને સીધું પંચ-ઈન અથવા હાજરી નોંધી શકો છો.")
                }
            }.trim()
        }

        // TODAY summary
        val mergedRows = EagleCallStore.buildStaffTimingRows(
            todayIso = todayIso,
            liveRecords = emptyList(),
            attendanceEntities = todayEntities
        ).let { regRows ->
            if (cachedLiveRows.isNotEmpty()) {
                val liveNames = cachedLiveRows.map { it.staffName.lowercase(Locale.ROOT) }.toSet()
                cachedLiveRows + regRows.filterNot { it.staffName.lowercase(Locale.ROOT) in liveNames }
            } else regRows
        }

        return buildString {
            appendLine("> આજની લાઈવ હાજરી સારાંશ ($displayDate)")
            if (mergedRows.isEmpty()) {
                appendLine("• આજની કોઈ હાજરી નોંધ હજી મળી નથી.")
                appendLine("પરિણામ / નિષ્કર્ષ: હાજરી ટેબમાં જઈને આજની હાજરી અપડેટ કરી શકો છો.")
            } else {
                val presentList = mergedRows.filter { it.statusCode in setOf("IN", "P", "OD") }
                val outList = mergedRows.filter { it.statusCode == "OUT" }
                val leaveList = mergedRows.filter { it.statusCode in setOf("LEAVE", "L", "WO", "HD") }
                val absentList = mergedRows.filter { it.statusCode == "A" }

                appendLine("• કુલ નોંધાયેલ: ${mergedRows.size} | હાજર/ફરજ પર: ${presentList.size} | પૂર્ણ: ${outList.size} | રજા/WO: ${leaveList.size} | ગેરહાજર: ${absentList.size}")
                if (presentList.isNotEmpty()) {
                    appendLine("• હાજર સ્ટાફ: ${presentList.joinToString(", ") { row ->
                        if (row.firstInTime.isNotBlank()) "${row.staffName} (${row.firstInTime})" else row.staffName
                    }}")
                }
                if (outList.isNotEmpty()) {
                    appendLine("• શિફ્ટ પૂર્ણ (OUT): ${outList.joinToString(", ") { it.staffName }}")
                }
                if (leaveList.isNotEmpty()) {
                    appendLine("• રજા / WO: ${leaveList.joinToString(", ") { "${it.staffName} (${it.statusLabelGu})" }}")
                }
                if (absentList.isNotEmpty()) {
                    appendLine("• ગેરહાજર: ${absentList.joinToString(", ") { it.staffName }}")
                }
                appendLine("પરિણામ / નિષ્કર્ષ: આ માહિતી હાજરી રજિસ્ટર અને કેશ્ડ લાઈવ પંચ પરથી લેવામાં આવી છે.")
            }
        }.trim()
    }

    fun buildLivePatrolAndNightDutySummary(
        context: Context,
        query: String,
        actionContext: NavinAiActionContext
    ): String {
        val todayIso = DateTimeHelper.todayIso()
        val patrolState = PatrolScheduleStore.load(context)
        val nightRoster = NightDutyScheduleStore.loadAll(context)
        val lower = query.lowercase(Locale.ROOT)

        // Check team code query e.g. S-1, S-2, S-3, S2, એસ-2
        val normalizedTeamQuery = lower
            .replace("એસ", "s")
            .replace("ટીમ", "")
            .replace(" ", "")
        val teamCodeMatch = Regex("""s-?(\d+)""").find(normalizedTeamQuery)?.let { "S-${it.groupValues[1]}" }

        if (teamCodeMatch != null) {
            val matches = patrolState.entries.filter {
                it.teamCode.replace(" ", "").equals(teamCodeMatch, ignoreCase = true) ||
                    it.teamCode.replace("-", "").equals(teamCodeMatch.replace("-", ""), ignoreCase = true)
            }.sortedBy { it.dateIso }

            return buildString {
                appendLine("> ટીમ $teamCodeMatch પેટ્રોલિંગ માહિતી")
                if (matches.isEmpty()) {
                    appendLine("• $teamCodeMatch માટે પેટ્રોલિંગ શેડ્યૂલમાં કોઈ નોંધ મળી નથી.")
                } else {
                    val sample = matches.first()
                    if (sample.staffNames.isNotEmpty()) {
                        appendLine("• સ્ટાફ: ${sample.staffNames.joinToString(", ")}")
                    }
                    if (sample.beats.isNotEmpty()) {
                        appendLine("• બીટ: ${sample.beats.joinToString(", ")}")
                    }
                    val upcoming = matches.filter { it.dateIso >= todayIso }.take(5)
                    val displayList = upcoming.ifEmpty { matches.takeLast(5) }
                    appendLine("• ડ્યુટી તારીખો (${if (upcoming.isNotEmpty()) "આગામી" else "તાજેતરની"}):")
                    displayList.forEach { e ->
                        val win = if (e.timeWindow.isNotBlank()) " • ${e.timeWindow}" else ""
                        appendLine("  - ${e.displayDateGu} (${e.dayOfWeekGu}): ${e.patrolTypeLabel}$win")
                    }
                }
                appendLine("પરિણામ / નિષ્કર્ષ: 'પેટ્રોલિંગ શેડ્યૂલ બતાવો' કહીને સંપૂર્ણ પત્રક જોઈ શકો છો.")
            }.trim()
        }

        // Next night duty for current user or overall upcoming
        val myNameNorm = normalizeNameKey(actionContext.session.displayName)
        val upcomingPatrol = patrolState.entries
            .filter { it.dateIso >= todayIso }
            .sortedBy { it.dateIso }
        val nightPatrolMatches = upcomingPatrol.filter { it.isNight }.filter { e ->
            myNameNorm.isBlank() || e.staffNames.any { normalizeNameKey(it).contains(myNameNorm) || myNameNorm.contains(normalizeNameKey(it)) }
        }.ifEmpty { upcomingPatrol.filter { it.isNight } }

        val myRosterMatches = nightRoster.filter { entry ->
            myNameNorm.isBlank() || normalizeNameKey(entry.staffName).contains(myNameNorm) || myNameNorm.contains(normalizeNameKey(entry.staffName))
        }
        val upcomingRosterPairs = myRosterMatches.flatMap { entry ->
            entry.dutyDatesIso.filter { it >= todayIso }.map { date -> date to entry }
        }.sortedBy { it.first }

        return buildString {
            appendLine("> આગામી નાઈટ ડ્યુટી અને પેટ્રોલિંગ")
            var hasAny = false
            if (upcomingRosterPairs.isNotEmpty()) {
                hasAny = true
                val (nextDate, entry) = upcomingRosterPairs.first()
                appendLine("• નાઈટપત્રક (રોસ્ટર): $nextDate • ${entry.dutyTiming}")
                appendLine("  - સ્ટાફ: ${entry.staffName} (${entry.roundName})")
                if (upcomingRosterPairs.size > 1) {
                    val moreDates = upcomingRosterPairs.drop(1).take(4).joinToString(", ") { it.first }
                    appendLine("  - અન્ય આગામી તારીખો: $moreDates")
                }
            }
            if (nightPatrolMatches.isNotEmpty()) {
                hasAny = true
                val next = nightPatrolMatches.first()
                val teamText = if (next.teamCode.isNotBlank()) "ટીમ ${next.teamCode} • " else ""
                appendLine("• પેટ્રોલિંગ શેડ્યૂલ: ${next.displayDateGu} (${next.dayOfWeekGu})")
                appendLine("  - $teamText${next.patrolTypeLabel}")
                if (next.beats.isNotEmpty()) appendLine("  - બીટ: ${next.beats.joinToString(", ")}")
                if (next.staffNames.isNotEmpty()) appendLine("  - સ્ટાફ: ${next.staffNames.joinToString(", ")}")
                if (next.timeWindow.isNotBlank()) appendLine("  - સમય: ${next.timeWindow}")
                if (next.startEndLocation.isNotBlank()) appendLine("  - સ્થળ: ${next.startEndLocation}")
            }
            if (!hasAny) {
                val todayEntries = patrolState.entries.filter { it.dateIso == todayIso }
                if (todayEntries.isNotEmpty()) {
                    todayEntries.forEach { e ->
                        appendLine("• આજની ફરજ: ${e.patrolTypeLabel} (${e.beats.joinToString(", ").ifBlank { e.roundName }})")
                    }
                } else {
                    appendLine("• હાલમાં આગામી કોઈ નાઈટ ડ્યુટી શેડ્યૂલ નોંધાયેલ નથી.")
                }
            }
            appendLine("પરિણામ / નિષ્કર્ષ: 'નાઈટપત્રક ખોલો' અથવા 'પેટ્રોલિંગ શેડ્યૂલ બતાવો' કહીને વિગતવાર જોઈ શકો છો.")
        }.trim()
    }

    fun searchLocalRegisters(context: Context, query: String): String {
        val snap = RegisterStore.loadSnapshot(context)
        val q = query.lowercase(Locale.ROOT)
        val wantHadban = q.contains("હદબાણ") || q.contains("પિલર") || q.contains("hadban")
        val wantRescue = q.contains("રેસ્ક્યુ") || q.contains("rescue")
        val wantMaraan = q.contains("મારણ") || q.contains("maraan")
        val wantObs = q.contains("અવલોકન") || q.contains("વન્યપ્રાણી") || q.contains("સિંહ") || q.contains("wildlife")
        val searchAll = !wantHadban && !wantRescue && !wantMaraan && !wantObs

        return buildString {
            appendLine("> રજિસ્ટર શોધ પરિણામ")
            if (wantHadban || searchAll) {
                appendLine("• હદબાણ રજિસ્ટર: કુલ ${snap.hadban.size} નોંધ")
                snap.hadban.take(3).forEach { h ->
                    appendLine("  - પિલર #${h.pillarNumber.ifBlank { "-" }} (${h.beat.ifBlank { h.round }}) • ${h.condition.labelGu}")
                }
            }
            if (wantRescue || searchAll) {
                appendLine("• રેસ્ક્યુ રજિસ્ટર: કુલ ${snap.rescue.size} નોંધ")
                snap.rescue.take(3).forEach { r ->
                    appendLine("  - ${r.date.ifBlank { "-" }} • ${r.species} (${r.totalAnimals}) • ${r.beat.ifBlank { r.captureLocation }}")
                }
            }
            if (wantMaraan || searchAll) {
                appendLine("• મારણ રજિસ્ટર: કુલ ${snap.maraan.size} નોંધ")
                snap.maraan.take(3).forEach { m ->
                    appendLine("  - #${m.serialNo} ${m.date.ifBlank { "-" }} • ${m.livestockType} (${m.livestockCount}) • ${m.village.ifBlank { m.beat }}")
                }
            }
            if (wantObs || searchAll) {
                appendLine("• વન્યપ્રાણી અવલોકન: કુલ ${snap.wildlifeObs.size} નોંધ")
                snap.wildlifeObs.take(3).forEach { w ->
                    appendLine("  - ${w.date.ifBlank { "-" }} • ${w.species} (કુલ ${w.totalCount}) • ${w.beat.ifBlank { w.area }}")
                }
            }
            if (snap.customEntries.isNotEmpty() && searchAll) {
                appendLine("• કસ્ટમ રજિસ્ટર નોંધો: ${snap.customEntries.size}")
            }
            appendLine("પરિણામ / નિષ્કર્ષ: 'રજિસ્ટર ખોલો' કહીને સંપૂર્ણ એન્ટ્રી જોઈ અથવા ઉમેરી શકો છો.")
        }.trim()
    }

    fun executeAction(
        context: Context,
        action: NavinAiAgentAction,
        actionContext: NavinAiActionContext,
        onNavigate: (String) -> Unit,
        onSaveToDiary: (String) -> Unit,
        onAddTask: (String) -> Unit,
        onShowMessage: (String) -> Unit
    ): NavinAiActionExecutionResult {
        return when (action) {
            is NavinAiAgentAction.ToggleTorch -> {
                val res = toggleTorch(context, action.enable)
                res.fold(
                    onSuccess = { enabled ->
                        val msg = if (enabled) "ટોર્ચ ચાલુ થઈ ગઈ છે." else "ટોર્ચ બંધ થઈ ગઈ છે."
                        onShowMessage(msg)
                        NavinAiActionExecutionResult(
                            replyText = "> ફ્લેશલાઈટ / ટોર્ચ નિયંત્રણ\n• સ્થિતિ: ${if (enabled) "ચાલુ (ON)" else "બંધ (OFF)"}\nપરિણામ / નિષ્કર્ષ: $msg",
                            badgeLabel = if (enabled) "ટોર્ચ ON" else "ટોર્ચ OFF",
                            isSuccess = true
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "ટોર્ચ ચાલુ/બંધ કરી શકાઈ નથી."
                        onShowMessage(msg)
                        NavinAiActionExecutionResult(
                            replyText = "> ફ્લેશલાઈટ / ટોર્ચ નિયંત્રણ\n• સ્થિતિ: નિષ્ફળ\nપરિણામ / નિષ્કર્ષ: $msg",
                            badgeLabel = "ટોર્ચ ભૂલ",
                            isSuccess = false
                        )
                    }
                )
            }

            is NavinAiAgentAction.MakePhoneCall -> {
                val (resolvedName, number) = resolvePhoneNumber(
                    context = context,
                    queryOrName = action.queryOrName,
                    phoneHint = action.phoneHint,
                    actionContext = actionContext
                )
                if (number.isBlank()) {
                    val hint = if (resolvedName.contains("ઇગલ")) {
                        "કૃપા કરીને 'નાઈટપત્રક' સ્ક્રીનમાં ઇગલ કોલ ફોન નંબર પહેલા સેવ કરો."
                    } else {
                        "સ્ટાફ ડિરેક્ટરીમાં '$resolvedName' નો ફોન નંબર મળ્યો નથી. કૃપા કરીને નંબર સાથે બોલો/લખો."
                    }
                    onShowMessage(hint)
                    NavinAiActionExecutionResult(
                        replyText = "> ફોન કોલ સહાયક\n• સંપર્ક: $resolvedName\nપરિણામ / નિષ્કર્ષ: $hint",
                        badgeLabel = "નંબર મળ્યો નથી",
                        isSuccess = false
                    )
                } else {
                    val res = dialNumber(context, number)
                    res.fold(
                        onSuccess = {
                            onShowMessage("$resolvedName ને ડાયલ થઈ રહ્યું છે...")
                            NavinAiActionExecutionResult(
                                replyText = "> ફોન ડાયલર ખુલી રહ્યું છે\n• સંપર્ક: $resolvedName\n• નંબર: $number\nપરિણામ / નિષ્કર્ષ: કૉલ લગાવવા માટે ફોન ડાયલર ખોલવામાં આવ્યું છે.",
                                badgeLabel = "કોલ: $resolvedName",
                                isSuccess = true
                            )
                        },
                        onFailure = { err ->
                            val msg = err.message ?: "ડાયલર ખોલી શકાયું નથી."
                            onShowMessage(msg)
                            NavinAiActionExecutionResult(
                                replyText = "> ફોન કોલ સહાયક\nપરિણામ / નિષ્કર્ષ: $msg",
                                badgeLabel = "કોલ ભૂલ",
                                isSuccess = false
                            )
                        }
                    )
                }
            }

            is NavinAiAgentAction.SendEmail -> {
                val res = sendEmail(context, action.to, action.subject, action.body)
                res.fold(
                    onSuccess = {
                        onShowMessage("ઈમેલ એપ ખોલાઈ રહી છે...")
                        NavinAiActionExecutionResult(
                            replyText = "> ઈમેલ ડ્રાફ્ટ\n• પ્રતિ: ${action.to.ifBlank { "(પસંદ કરો)" }}\n• વિષય: ${action.subject.ifBlank { "-" }}\nપરિણામ / નિષ્કર્ષ: ઈમેલ મોકલવા માટે Gmail / મેલ એપ ખોલવામાં આવી છે.",
                            badgeLabel = "ઈમેલ",
                            isSuccess = true
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "ઈમેલ એપ ઉપલબ્ધ નથી."
                        onShowMessage(msg)
                        NavinAiActionExecutionResult(
                            replyText = "> ઈમેલ ડ્રાફ્ટ\nપરિણામ / નિષ્કર્ષ: $msg",
                            badgeLabel = "ઈમેલ ભૂલ",
                            isSuccess = false
                        )
                    }
                )
            }

            is NavinAiAgentAction.OpenWhatsApp -> {
                val (_, number) = if (action.target.isNotBlank()) {
                    resolvePhoneNumber(context, action.target, action.target, actionContext)
                } else "" to ""
                val res = openWhatsApp(context, number, action.message)
                res.fold(
                    onSuccess = {
                        onShowMessage("WhatsApp ખોલાઈ રહ્યું છે...")
                        NavinAiActionExecutionResult(
                            replyText = "> WhatsApp સંદેશ\n• સંપર્ક: ${action.target.ifBlank { "WhatsApp એપ" }}\n${if (action.message.isNotBlank()) "• સંદેશ: ${action.message}\n" else ""}પરિણામ / નિષ્કર્ષ: WhatsApp ખોલવામાં આવ્યું છે.",
                            badgeLabel = "WhatsApp",
                            isSuccess = true
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "WhatsApp ખોલી શકાયું નથી."
                        onShowMessage(msg)
                        NavinAiActionExecutionResult(
                            replyText = "> WhatsApp સંદેશ\nપરિણામ / નિષ્કર્ષ: $msg",
                            badgeLabel = "WhatsApp ભૂલ",
                            isSuccess = false
                        )
                    }
                )
            }

            is NavinAiAgentAction.SendSms -> {
                val (name, number) = if (action.target.isNotBlank()) {
                    resolvePhoneNumber(context, action.target, action.target, actionContext)
                } else "" to ""
                val res = sendSms(context, number, action.body)
                res.fold(
                    onSuccess = {
                        onShowMessage("SMS એપ ખોલાઈ રહી છે...")
                        NavinAiActionExecutionResult(
                            replyText = "> SMS સંદેશ\n• પ્રતિ: ${name.ifBlank { number.ifBlank { "(પસંદ કરો)" } }}\n${if (action.body.isNotBlank()) "• સંદેશ: ${action.body}\n" else ""}પરિણામ / નિષ્કર્ષ: SMS મોકલવા માટે મેસેજ એપ ખોલવામાં આવી છે.",
                            badgeLabel = "SMS",
                            isSuccess = true
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "SMS એપ ઉપલબ્ધ નથી."
                        onShowMessage(msg)
                        NavinAiActionExecutionResult(
                            replyText = "> SMS સંદેશ\nપરિણામ / નિષ્કર્ષ: $msg",
                            badgeLabel = "SMS ભૂલ",
                            isSuccess = false
                        )
                    }
                )
            }

            is NavinAiAgentAction.OpenExternalApp -> {
                val res = openExternalApp(context, action.appKey)
                res.fold(
                    onSuccess = {
                        onShowMessage("${action.labelGu} ખોલાઈ રહ્યું છે...")
                        NavinAiActionExecutionResult(
                            replyText = "> ફોન એપ લોન્ચર\n• એપ: ${action.labelGu}\nપરિણામ / નિષ્કર્ષ: '${action.labelGu}' એપ ખોલવામાં આવી છે.",
                            badgeLabel = action.labelGu,
                            isSuccess = true
                        )
                    },
                    onFailure = { err ->
                        val msg = err.message ?: "${action.labelGu} ઉપલબ્ધ નથી."
                        onShowMessage(msg)
                        NavinAiActionExecutionResult(
                            replyText = "> ફોન એપ લોન્ચર\n• એપ: ${action.labelGu}\nપરિણામ / નિષ્કર્ષ: $msg",
                            badgeLabel = "એપ ભૂલ",
                            isSuccess = false
                        )
                    }
                )
            }

            is NavinAiAgentAction.GetAttendanceSummary -> {
                val report = buildLiveAttendanceSummary(context, action.mode, actionContext)
                NavinAiActionExecutionResult(
                    replyText = report,
                    badgeLabel = if (action.mode == "EAGLE_REPORT") "5:30 PM ઇગલ રિપોર્ટ" else "લાઈવ હાજરી",
                    isSuccess = true
                )
            }

            is NavinAiAgentAction.GetPatrolSchedule -> {
                val report = buildLivePatrolAndNightDutySummary(context, action.query, actionContext)
                NavinAiActionExecutionResult(
                    replyText = report,
                    badgeLabel = "પેટ્રોલિંગ & નાઈટ ડ્યુટી",
                    isSuccess = true
                )
            }

            is NavinAiAgentAction.SearchRegisters -> {
                val report = searchLocalRegisters(context, action.query)
                NavinAiActionExecutionResult(
                    replyText = report,
                    badgeLabel = "રજિસ્ટર શોધ",
                    isSuccess = true
                )
            }

            is NavinAiAgentAction.SaveToDiary -> {
                onSaveToDiary(action.noteText)
                NavinAiActionExecutionResult(
                    replyText = "> ડાયરીમાં નોંધ સેવ થઈ\n• વિગત: ${action.noteText}\nપરિણામ / નિષ્કર્ષ: તમારી આજની દૈનિક ડાયરીમાં નોંધ ઉમેરાઈ ગઈ છે.",
                    badgeLabel = "ડાયરી સેવ",
                    isSuccess = true
                )
            }

            is NavinAiAgentAction.AddTask -> {
                onAddTask(action.taskTitle)
                NavinAiActionExecutionResult(
                    replyText = "> ટાસ્ક ઉમેરાઈ ગયો\n• કામ: ${action.taskTitle}\nપરિણામ / નિષ્કર્ષ: ટાસ્ક મેનેજરમાં નવું કામ નોંધાઈ ગયું છે.",
                    badgeLabel = "ટાસ્ક ઉમેરાયો",
                    isSuccess = true
                )
            }

            is NavinAiAgentAction.Navigate -> {
                onShowMessage("${action.labelGu} ખોલાઈ રહ્યું છે...")
                onNavigate(action.routeKey)
                NavinAiActionExecutionResult(
                    replyText = "> સ્ક્રીન ખુલી રહી છે\n• વિભાગ: ${action.labelGu}\nપરિણામ / નિષ્કર્ષ: '${action.labelGu}' વિભાગ ખોલવામાં આવ્યો છે.",
                    badgeLabel = action.labelGu,
                    isSuccess = true
                )
            }
        }
    }

    private fun sanitizePhoneForDial(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return ""
        val hasPlus = trimmed.startsWith("+")
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isBlank()) return ""
        return if (hasPlus) "+$digits" else digits
    }

    private fun normalizeNameKey(raw: String): String =
        raw.lowercase(Locale.ROOT)
            .replace(Regex("[.\\s,_\\-/()]+"), "")
            .trim()

    private fun attendanceCodeToGu(code: String): String = when (code.uppercase(Locale.ROOT)) {
        "P" -> "હાજર (P)"
        "OD" -> "ઓન ડ્યુટી (OD)"
        "HD" -> "અડધી રજા (HD)"
        "L" -> "રજા પર (L)"
        "WO" -> "સાપ્તાહિક રજા (WO)"
        "A" -> "ગેરહાજર (A)"
        else -> code
    }
}
