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
import com.example.data.eaglecall.EagleCallSettings
import com.example.data.eaglecall.EagleCallStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

data class ActiveEagleCallAlarmUi(
    val title: String,
    val body: String,
    val snoozeMinutes: Int,
    val reminderTimeLabel: String
)

/**
 * Independent looping audio player for the daily 5:25 PM Eagle Call Reminder.
 * Uses Android's alarm tone URI with ringtone/notification fallback.
 */
object EagleCallAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var stopPreviewRunnable: Runnable? = null

    private val _isPreviewPlaying = MutableStateFlow(false)
    val isPreviewPlaying: StateFlow<Boolean> = _isPreviewPlaying.asStateFlow()

    private val _activeAlarm = MutableStateFlow<ActiveEagleCallAlarmUi?>(null)
    val activeAlarm: StateFlow<ActiveEagleCallAlarmUi?> = _activeAlarm.asStateFlow()

    fun startLoopingAlarm(context: Context, alarmInfo: ActiveEagleCallAlarmUi) {
        stop()
        _activeAlarm.value = alarmInfo
        playUri(context.applicationContext, loop = true, isPreview = false)
    }

    fun startPreview(context: Context, durationMs: Long = 4_500L) {
        if (_isPreviewPlaying.value) {
            stop()
            return
        }
        stop()
        playUri(context.applicationContext, loop = true, isPreview = true)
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
        _isPreviewPlaying.value = false
        _activeAlarm.value = null
    }

    private fun playUri(context: Context, loop: Boolean, isPreview: Boolean) {
        val candidateUris = listOfNotNull(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        )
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
                    setVolume(1f, 1f)
                    prepare()
                    start()
                }
                mediaPlayer = mp
                _isPreviewPlaying.value = isPreview
                true
            }.getOrDefault(false)
            if (started) return
        }
    }
}

/**
 * Native daily AlarmManager scheduler for the per-user 5:25 PM Eagle Call Reminder.
 * Works offline in remote forest beats, supports Snooze (default 5 min), and auto-reschedules daily.
 */
object EagleCallAlarmScheduler {
    const val CHANNEL_ID = "khodiyar_eagle_call_channel"
    const val ACTION_FIRE = "com.example.ACTION_EAGLE_CALL_FIRE"
    const val ACTION_DISMISS = "com.example.ACTION_EAGLE_CALL_DISMISS"
    const val ACTION_SNOOZE = "com.example.ACTION_EAGLE_CALL_SNOOZE"

    const val EXTRA_RING_ENABLED = "extra_eagle_ring_enabled"
    const val EXTRA_SNOOZE_MIN = "extra_eagle_snooze_min"
    const val EXTRA_TIME_LABEL = "extra_eagle_time_label"

    private const val REQ_DAILY = 53025
    private const val REQ_SNOOZE = 53026
    private const val NOTIF_ID = 53030

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "ઇગલ કોલ રિમાઈન્ડર (5:30 PM)",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "દરરોજ સાંજે 5:30 PM ઇગલ કોલ પહેલાં લાઈવ સ્ટાફ ટાઈમિંગ રિમાઈન્ડર."
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 800)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    setSound(null, null)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun rescheduleDaily(context: Context, settings: EagleCallSettings) {
        ensureNotificationChannel(context)
        cancelDaily(context)
        if (!settings.enabled) return

        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, settings.hour24)
            set(Calendar.MINUTE, settings.minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= now.timeInMillis) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        val intent = Intent(context, EagleCallAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_RING_ENABLED, settings.ringEnabled)
            putExtra(EXTRA_SNOOZE_MIN, settings.snoozeMinutes)
            putExtra(EXTRA_TIME_LABEL, settings.formattedTime12())
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_DAILY,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafely(am, target.timeInMillis, pi)
    }

    fun scheduleSnooze(context: Context, snoozeMinutes: Int, ringEnabled: Boolean = true, timeLabel: String = "05:25 PM") {
        ensureNotificationChannel(context)
        dismissActive(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val triggerMs = System.currentTimeMillis() + (snoozeMinutes.coerceIn(1, 60) * 60_000L)
        val intent = Intent(context, EagleCallAlarmReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_RING_ENABLED, ringEnabled)
            putExtra(EXTRA_SNOOZE_MIN, snoozeMinutes)
            putExtra(EXTRA_TIME_LABEL, timeLabel)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            REQ_SNOOZE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        scheduleAlarmSafely(am, triggerMs, pi)
    }

    fun cancelDaily(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        listOf(REQ_DAILY, REQ_SNOOZE).forEach { code ->
            val pi = PendingIntent.getBroadcast(
                context,
                code,
                Intent(context, EagleCallAlarmReceiver::class.java).apply { action = ACTION_FIRE },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
    }

    fun dismissActive(context: Context) {
        EagleCallAudioPlayer.stop()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(NOTIF_ID)
    }

    private fun scheduleAlarmSafely(am: AlarmManager, triggerAtMillis: Long, pi: PendingIntent) {
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }
        runCatching {
            if (canExact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        }
    }
}

class EagleCallAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            EagleCallAlarmScheduler.ACTION_DISMISS -> {
                EagleCallAlarmScheduler.dismissActive(context)
                return
            }
            EagleCallAlarmScheduler.ACTION_SNOOZE -> {
                val mins = intent.getIntExtra(EagleCallAlarmScheduler.EXTRA_SNOOZE_MIN, 5)
                val ring = intent.getBooleanExtra(EagleCallAlarmScheduler.EXTRA_RING_ENABLED, true)
                val label = intent.getStringExtra(EagleCallAlarmScheduler.EXTRA_TIME_LABEL).orEmpty().ifBlank { "05:25 PM" }
                EagleCallAlarmScheduler.scheduleSnooze(context, mins, ring, label)
                return
            }
            EagleCallAlarmScheduler.ACTION_FIRE -> Unit
            else -> return
        }

        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "KhodiyarRound:EagleCallWakeLock")
        runCatching { wakeLock?.acquire(15_000L) }

        try {
            EagleCallAlarmScheduler.ensureNotificationChannel(context)
            val ringEnabled = intent.getBooleanExtra(EagleCallAlarmScheduler.EXTRA_RING_ENABLED, true)
            val snoozeMin = intent.getIntExtra(EagleCallAlarmScheduler.EXTRA_SNOOZE_MIN, 5)
            val timeLabel = intent.getStringExtra(EagleCallAlarmScheduler.EXTRA_TIME_LABEL).orEmpty().ifBlank { "05:25 PM" }

            // Re-arm for tomorrow automatically if still enabled
            EagleCallStore.loadActiveLocal(context)?.let { saved ->
                if (saved.enabled) {
                    EagleCallAlarmScheduler.rescheduleDaily(context, saved)
                }
            }

            val title = "📢 ઇગલ કોલ રિમાઈન્ડર (5:30 PM)"
            val body = "સાંજે 5:30 વાગ્યાના ઇગલ કોલ પહેલાં લાઈવ સ્ટાફ ટાઈમિંગ અને આજની રાત્રિની પેટ્રોલિંગ ફરજ તપાસો."

            val openIntent = PendingIntent.getActivity(
                context,
                53031,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val dismissIntent = PendingIntent.getBroadcast(
                context,
                53032,
                Intent(context, EagleCallAlarmReceiver::class.java).apply {
                    this.action = EagleCallAlarmScheduler.ACTION_DISMISS
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val snoozeIntent = PendingIntent.getBroadcast(
                context,
                53033,
                Intent(context, EagleCallAlarmReceiver::class.java).apply {
                    this.action = EagleCallAlarmScheduler.ACTION_SNOOZE
                    putExtra(EagleCallAlarmScheduler.EXTRA_SNOOZE_MIN, snoozeMin)
                    putExtra(EagleCallAlarmScheduler.EXTRA_RING_ENABLED, ringEnabled)
                    putExtra(EagleCallAlarmScheduler.EXTRA_TIME_LABEL, timeLabel)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(context, EagleCallAlarmScheduler.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setOngoing(ringEnabled)
                .setAutoCancel(!ringEnabled)
                .setContentIntent(openIntent)
                .addAction(0, "સ્નૂઝ ($snoozeMin મિ.)", snoozeIntent)
                .addAction(0, "બંધ કરો", dismissIntent)
                .setDeleteIntent(dismissIntent)
                .build()

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(53030, notif)

            if (ringEnabled) {
                EagleCallAudioPlayer.startLoopingAlarm(
                    context = context,
                    alarmInfo = ActiveEagleCallAlarmUi(
                        title = title,
                        body = body,
                        snoozeMinutes = snoozeMin,
                        reminderTimeLabel = timeLabel
                    )
                )
            }
        } finally {
            runCatching { if (wakeLock?.isHeld == true) wakeLock.release() }
        }
    }
}

class EagleCallBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val saved = EagleCallStore.loadActiveLocal(context)
            if (saved != null && saved.enabled) {
                EagleCallAlarmScheduler.rescheduleDaily(context, saved)
            }
        }
    }
}
