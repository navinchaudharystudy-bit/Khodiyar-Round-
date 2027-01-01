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
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.patrol.DEFAULT_PATROL_ROUND
import com.example.data.patrol.PatrolScheduleState
import com.example.data.patrol.PatrolScheduleStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class ActivePatrolAlarmUi(
    val title: String,
    val body: String,
    val roundName: String,
    val patrolType: String
)

/**
 * Looping alarm audio controller for both live patrol alarms and in-app ringtone test preview.
 * Uses Android's built-in alarm sound URI with graceful fallback to ringtone/notification URI.
 */
object PatrolAlarmAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopPreviewRunnable: Runnable? = null

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isPreviewPlaying = MutableStateFlow(false)
    val isPreviewPlaying: StateFlow<Boolean> = _isPreviewPlaying.asStateFlow()

    private val _activeAlarm = MutableStateFlow<ActivePatrolAlarmUi?>(null)
    val activeAlarm: StateFlow<ActivePatrolAlarmUi?> = _activeAlarm.asStateFlow()

    fun startLoopingAlarm(
        context: Context,
        volumePercent: Int,
        alarmInfo: ActivePatrolAlarmUi
    ) {
        stop()
        _activeAlarm.value = alarmInfo
        playUri(context.applicationContext, volumePercent, loop = true, isPreview = false)
    }

    fun startPreview(
        context: Context,
        volumePercent: Int,
        durationMs: Long = 5_000L
    ) {
        if (_isPreviewPlaying.value) {
            stop()
            return
        }
        stop()
        playUri(context.applicationContext, volumePercent, loop = true, isPreview = true)
        val r = Runnable { stop() }
        stopPreviewRunnable = r
        mainHandler.postDelayed(r, durationMs)
    }

    fun stop() {
        stopPreviewRunnable?.let { mainHandler.removeCallbacks(it) }
        stopPreviewRunnable = null
        runCatching {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        mediaPlayer = null
        _isPlaying.value = false
        _isPreviewPlaying.value = false
        _activeAlarm.value = null
    }

    private fun playUri(
        context: Context,
        volumePercent: Int,
        loop: Boolean,
        isPreview: Boolean
    ) {
        val candidateUris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
        val vol = (volumePercent.coerceIn(0, 100) / 100f)
        for (uri in candidateUris) {
            val started = runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    setDataSource(context, uri)
                    isLooping = loop
                    setVolume(vol, vol)
                    prepare()
                    start()
                }
                mediaPlayer = mp
                _isPlaying.value = true
                _isPreviewPlaying.value = isPreview
                true
            }.getOrDefault(false)
            if (started) return
        }
    }
}

/**
 * Native Android AlarmManager scheduler for 09:00 AM & 08:00 PM patrol day reminders.
 * Works completely offline with exact alarm fallback to `setAndAllowWhileIdle` if the
 * OS restricts exact alarms on Android 12+.
 */
object PatrolAlarmScheduler {
    const val CHANNEL_ID = "khodiyar_patrol_alarm_channel"
    const val ACTION_FIRE_ALARM = "com.example.ACTION_PATROL_ALARM_FIRE"
    const val ACTION_DISMISS_ALARM = "com.example.ACTION_PATROL_ALARM_DISMISS"

    const val EXTRA_ROUND_NAME = "extra_round_name"
    const val EXTRA_PATROL_TYPE = "extra_patrol_type"
    const val EXTRA_SLOT_LABEL = "extra_slot_label"
    const val EXTRA_VOLUME_PERCENT = "extra_volume_percent"
    const val EXTRA_RING_ENABLED = "extra_ring_enabled"
    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"

    private const val PREFS_REQUEST_CODES = "khodiyar_patrol_alarm_codes"
    private const val KEY_CODES = "scheduled_request_codes"
    private const val DEFAULT_NOTIF_ID = 41001

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "પેટ્રોલિંગ એલાર્મ (ખોડિયાર રાઉન્ડ)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "માસિક પેટ્રોલિંગના દિવસે સવારે 09:00 અને સાંજે 08:00 વાગ્યે હાઈ-પ્રાયોરિટી એલાર્મ."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 600, 300, 600, 300, 900)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, null) // Audio handled cleanly by PatrolAlarmAudioPlayer (looping until dismissed)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    /**
     * Cancels previous alarms and schedules all upcoming patrol day alarms based on current state.
     * Returns the number of future alarm triggers scheduled.
     */
    fun rescheduleAll(context: Context, state: PatrolScheduleState): Int {
        ensureNotificationChannel(context)
        cancelAll(context)
        if (!state.settings.alarmsActive) return 0
        if (!state.settings.morningEnabled && !state.settings.eveningEnabled) return 0

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0
        val nowMs = System.currentTimeMillis()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val scheduledCodes = mutableSetOf<String>()

        state.entries.forEach { entry ->
            val date = runCatching { sdf.parse(entry.dateIso) }.getOrNull() ?: return@forEach
            val baseCal = Calendar.getInstance().apply { time = date }

            val slots = buildList {
                if (state.settings.morningEnabled) {
                    add(Triple("morning", state.settings.morningHour, state.settings.morningMinute))
                }
                if (state.settings.eveningEnabled) {
                    add(Triple("evening", state.settings.eveningHour, state.settings.eveningMinute))
                }
            }

            slots.forEach { (slotName, hour, minute) ->
                val triggerCal = (baseCal.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, hour)
                    set(Calendar.MINUTE, minute)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                if (triggerCal.timeInMillis <= nowMs) return@forEach

                val reqCode = ("${entry.dateIso}_$slotName").hashCode() and 0x0FFFFFFF
                val slotLabel = if (slotName == "morning") "સવારનું રીમાઇન્ડર (09:00 AM)" else "સાંજ/રાત્રિ રીમાઇન્ડર (08:00 PM)"
                val fireIntent = Intent(context, PatrolAlarmReceiver::class.java).apply {
                    action = ACTION_FIRE_ALARM
                    putExtra(EXTRA_ROUND_NAME, entry.roundName.ifBlank { state.selectedRound })
                    putExtra(EXTRA_PATROL_TYPE, entry.patrolTypeLabel)
                    putExtra(EXTRA_SLOT_LABEL, slotLabel)
                    putExtra(EXTRA_VOLUME_PERCENT, state.settings.volumePercent)
                    putExtra(EXTRA_RING_ENABLED, state.settings.ringOnPatrolDays)
                    putExtra(EXTRA_NOTIFICATION_ID, DEFAULT_NOTIF_ID + (reqCode % 500))
                }

                val pendingIntent = PendingIntent.getBroadcast(
                    context,
                    reqCode,
                    fireIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )

                val canUseExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    alarmManager.canScheduleExactAlarms()
                } else {
                    true
                }

                runCatching {
                    if (canUseExact) {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerCal.timeInMillis,
                            pendingIntent
                        )
                    } else {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            triggerCal.timeInMillis,
                            pendingIntent
                        )
                    }
                    scheduledCodes.add(reqCode.toString())
                }
            }
        }

        context.getSharedPreferences(PREFS_REQUEST_CODES, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_CODES, scheduledCodes)
            .apply()

        return scheduledCodes.size
    }

    fun cancelAll(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val prefs = context.getSharedPreferences(PREFS_REQUEST_CODES, Context.MODE_PRIVATE)
        val existingCodes = prefs.getStringSet(KEY_CODES, emptySet()).orEmpty()
        existingCodes.forEach { codeStr ->
            val reqCode = codeStr.toIntOrNull() ?: return@forEach
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                Intent(context, PatrolAlarmReceiver::class.java).apply { action = ACTION_FIRE_ALARM },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                alarmManager.cancel(pi)
                pi.cancel()
            }
        }
        prefs.edit().remove(KEY_CODES).apply()
    }

    fun dismissActiveNotification(context: Context, notificationId: Int = -1) {
        PatrolAlarmAudioPlayer.stop()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (notificationId >= 0) {
            nm.cancel(notificationId)
        } else {
            nm.cancelAll()
        }
    }
}

/**
 * Receives scheduled patrol alarms and notification dismiss button taps.
 */
class PatrolAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == PatrolAlarmScheduler.ACTION_DISMISS_ALARM) {
            val notifId = intent.getIntExtra(PatrolAlarmScheduler.EXTRA_NOTIFICATION_ID, -1)
            PatrolAlarmScheduler.dismissActiveNotification(context, notifId)
            return
        }

        if (action != PatrolAlarmScheduler.ACTION_FIRE_ALARM) return

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "KhodiyarRound:PatrolAlarmWakeLock"
        )
        runCatching { wakeLock?.acquire(15_000L) }

        try {
            PatrolAlarmScheduler.ensureNotificationChannel(context)
            val roundName = intent.getStringExtra(PatrolAlarmScheduler.EXTRA_ROUND_NAME).orEmpty().ifBlank { DEFAULT_PATROL_ROUND }
            val patrolType = intent.getStringExtra(PatrolAlarmScheduler.EXTRA_PATROL_TYPE).orEmpty().ifBlank { "બીટ પેટ્રોલિંગ" }
            val slotLabel = intent.getStringExtra(PatrolAlarmScheduler.EXTRA_SLOT_LABEL).orEmpty()
            val volumePercent = intent.getIntExtra(PatrolAlarmScheduler.EXTRA_VOLUME_PERCENT, 100)
            val ringEnabled = intent.getBooleanExtra(PatrolAlarmScheduler.EXTRA_RING_ENABLED, true)
            val notificationId = intent.getIntExtra(PatrolAlarmScheduler.EXTRA_NOTIFICATION_ID, 41001)

            val title = "પેટ્રોલિંગ એલાર્મ ($roundName)"
            val body = "આજે તમારા રાઉન્ડનું પેટ્રોલિંગ છે ($patrolType). કૃપા કરીને GPS ટ્રેકિંગ શરૂ કરો."

            val openAppIntent = PendingIntent.getActivity(
                context,
                notificationId,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val dismissIntent = PendingIntent.getBroadcast(
                context,
                notificationId + 1000,
                Intent(context, PatrolAlarmReceiver::class.java).apply {
                    this.action = PatrolAlarmScheduler.ACTION_DISMISS_ALARM
                    putExtra(PatrolAlarmScheduler.EXTRA_NOTIFICATION_ID, notificationId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, PatrolAlarmScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$body\n$slotLabel"))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(ringEnabled)
                .setAutoCancel(!ringEnabled)
                .setContentIntent(openAppIntent)
                .addAction(0, "એલાર્મ બંધ કરો", dismissIntent)
                .setDeleteIntent(dismissIntent)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(notificationId, notif)

            if (ringEnabled) {
                PatrolAlarmAudioPlayer.startLoopingAlarm(
                    context = context,
                    volumePercent = volumePercent,
                    alarmInfo = ActivePatrolAlarmUi(
                        title = title,
                        body = body,
                        roundName = roundName,
                        patrolType = patrolType
                    )
                )
            }
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}

/**
 * Re-registers offline patrol alarms automatically after phone reboot or app update.
 */
class PatrolAlarmBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val saved = PatrolScheduleStore.load(context)
            if (saved.settings.alarmsActive) {
                PatrolAlarmScheduler.rescheduleAll(context, saved)
            }
        }
    }
}
