package com.example.service

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.task.NightDutyScheduleEntry
import com.example.data.task.NightDutyScheduleStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ActiveNightDutyAlarmUi(
    val title: String,
    val body: String,
    val staffName: String
)

object NightDutyAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val _activeAlarm = MutableStateFlow<ActiveNightDutyAlarmUi?>(null)
    val activeAlarm: StateFlow<ActiveNightDutyAlarmUi?> = _activeAlarm.asStateFlow()

    fun startLooping(context: Context, info: ActiveNightDutyAlarmUi) {
        stop()
        _activeAlarm.value = info
        val uris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        for (uri in uris) {
            val ok = runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context.applicationContext, uri)
                    isLooping = true
                    setVolume(1f, 1f)
                    prepare()
                    start()
                }
                mediaPlayer = mp
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }

    fun stop() {
        runCatching {
            mediaPlayer?.let {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            }
        }
        mediaPlayer = null
        _activeAlarm.value = null
    }
}

/**
 * Targeted Notification + Looping Ring Alarm scheduler for Night Duty rosters.
 * Schedules ONLY for the staff member assigned Night Duty on each date:
 *  - 09:00 AM: "આજે તમારી નાઈટ ડ્યુટી છે (ખોડિયાર રાઉન્ડ)."
 *  - 06:00 PM: "તમારી નાઈટ ડ્યુટીનો સમય થઈ રહ્યો છે — તૈયાર રહો."
 */
object NightDutyAlarmScheduler {
    const val CHANNEL_ID = "khodiyar_night_duty_channel"
    const val ACTION_FIRE = "com.example.ACTION_NIGHT_DUTY_FIRE"
    const val ACTION_DISMISS = "com.example.ACTION_NIGHT_DUTY_DISMISS"
    const val EXTRA_TITLE = "extra_nd_title"
    const val EXTRA_BODY = "extra_nd_body"
    const val EXTRA_STAFF = "extra_nd_staff"
    const val EXTRA_NOTIF_ID = "extra_nd_notif_id"

    private const val PREFS_CODES = "khodiyar_night_duty_alarm_codes"
    private const val KEY_CODES = "nd_codes"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "નાઈટ ડ્યુટી એલાર્મ (9 AM / 6 PM)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "અસાઈન થયેલ નાઈટ ડ્યુટીના દિવસે સવારે 09:00 અને સાંજે 06:00 વાગ્યે એલાર્મ."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 800)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun rescheduleForStaff(
        context: Context,
        entries: List<NightDutyScheduleEntry>,
        loggedInUserName: String
    ): Int {
        ensureChannel(context)
        cancelAll(context)

        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val nowMs = System.currentTimeMillis()
        val codes = mutableSetOf<String>()

        entries
            .filter { NightDutyScheduleStore.matchesLoggedInStaff(it, loggedInUserName) }
            .forEach { entry ->
                val round = entry.roundName.ifBlank { "ખોડિયાર રાઉન્ડ" }
                entry.dutyDatesIso.forEach { iso ->
                    val parsedDate = runCatching { sdf.parse(iso) }.getOrNull() ?: return@forEach
                    val baseCal = Calendar.getInstance().apply { time = parsedDate }

                    val slots = listOf(
                        Triple("am9", 9, 0) to ("આજે તમારી નાઈટ ડ્યુટી છે ($round)."),
                        Triple("pm6", 18, 0) to ("તમારી નાઈટ ડ્યુટીનો સમય થઈ રહ્યો છે — તૈયાર રહો.")
                    )

                    slots.forEach { (slot, bodyText) ->
                        val (tag, hour, minute) = slot
                        val cal = (baseCal.clone() as Calendar).apply {
                            set(Calendar.HOUR_OF_DAY, hour)
                            set(Calendar.MINUTE, minute)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        if (cal.timeInMillis <= nowMs) return@forEach

                        val reqCode = ("nd_${entry.id}_${iso}_$tag").hashCode() and 0x0FFFFFFF
                        val notifId = 62000 + (reqCode % 500)
                        val titleText = if (tag == "am9") {
                            "🌙 નાઈટ ડ્યુટી રિમાઈન્ડર (09:00 AM)"
                        } else {
                            "⏰ નાઈટ ડ્યુટી એલર્ટ (06:00 PM)"
                        }
                        val intent = Intent(context, NightDutyAlarmReceiver::class.java).apply {
                            action = ACTION_FIRE
                            putExtra(EXTRA_TITLE, titleText)
                            putExtra(EXTRA_BODY, bodyText)
                            putExtra(EXTRA_STAFF, entry.staffName)
                            putExtra(EXTRA_NOTIF_ID, notifId)
                        }
                        val pi = PendingIntent.getBroadcast(
                            context,
                            reqCode,
                            intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            am.canScheduleExactAlarms()
                        } else {
                            true
                        }
                        runCatching {
                            if (canExact) {
                                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                            } else {
                                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pi)
                            }
                            codes.add(reqCode.toString())
                        }
                    }
                }
            }

        context.getSharedPreferences(PREFS_CODES, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CODES, codes)
            .apply()
        return codes.size
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = context.getSharedPreferences(PREFS_CODES, Context.MODE_PRIVATE)
        prefs.getStringSet(KEY_CODES, emptySet()).orEmpty().forEach { codeStr ->
            val reqCode = codeStr.toIntOrNull() ?: return@forEach
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, NightDutyAlarmReceiver::class.java).apply { action = ACTION_FIRE },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        prefs.edit().remove(KEY_CODES).apply()
    }

    fun dismissActive(context: Context, notifId: Int = -1) {
        NightDutyAudioPlayer.stop()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (notifId >= 0) nm.cancel(notifId) else nm.cancelAll()
    }
}

class NightDutyAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == NightDutyAlarmScheduler.ACTION_DISMISS) {
            NightDutyAlarmScheduler.dismissActive(context, intent.getIntExtra(NightDutyAlarmScheduler.EXTRA_NOTIF_ID, -1))
            return
        }
        if (action != NightDutyAlarmScheduler.ACTION_FIRE) return

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KhodiyarRound:NightDutyWakeLock")
        runCatching { wakeLock?.acquire(15_000L) }
        try {
            NightDutyAlarmScheduler.ensureChannel(context)
            val title = intent.getStringExtra(NightDutyAlarmScheduler.EXTRA_TITLE).orEmpty()
                .ifBlank { "નાઈટ ડ્યુટી રિમાઈન્ડર" }
            val body = intent.getStringExtra(NightDutyAlarmScheduler.EXTRA_BODY).orEmpty()
                .ifBlank { "આજે તમારી નાઈટ ડ્યુટી છે (ખોડિયાર રાઉન્ડ)." }
            val staff = intent.getStringExtra(NightDutyAlarmScheduler.EXTRA_STAFF).orEmpty()
            val notifId = intent.getIntExtra(NightDutyAlarmScheduler.EXTRA_NOTIF_ID, 62001)

            val openIntent = PendingIntent.getActivity(
                context,
                notifId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val dismissIntent = PendingIntent.getBroadcast(
                context,
                notifId + 1000,
                Intent(context, NightDutyAlarmReceiver::class.java).apply {
                    this.action = NightDutyAlarmScheduler.ACTION_DISMISS
                    putExtra(NightDutyAlarmScheduler.EXTRA_NOTIF_ID, notifId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, NightDutyAlarmScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(true)
                .setContentIntent(openIntent)
                .addAction(0, "એલાર્મ બંધ કરો", dismissIntent)
                .setDeleteIntent(dismissIntent)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(notifId, notif)

            NightDutyAudioPlayer.startLooping(
                context = context,
                info = ActiveNightDutyAlarmUi(title = title, body = body, staffName = staff)
            )
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}

class NightDutyBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val entries = NightDutyScheduleStore.loadAll(context)
            val staffName = NightDutyScheduleStore.loadActiveStaffName(context)
            if (entries.isNotEmpty()) {
                NightDutyAlarmScheduler.rescheduleForStaff(context, entries, staffName)
            }
        }
    }
}
