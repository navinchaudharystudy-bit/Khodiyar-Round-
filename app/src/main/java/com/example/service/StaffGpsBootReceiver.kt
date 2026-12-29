package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restarts the 24x7 Staff GPS Foreground Service after device reboot or app update
 * when explicit staff consent and tracking remain enabled.
 */
class StaffGpsBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val prefs = StaffGpsTrackingPrefs.read(context)
            if (prefs.consentGiven && prefs.trackingEnabled) {
                if (StaffGpsTrackingService.hasForegroundLocationPermission(context)) {
                    StaffGpsTrackingService.start(context)
                    StaffGpsSyncWorker.enqueuePeriodic(context)
                    StaffGpsDailyReportWorker.enqueuePeriodic(context)
                } else {
                    StaffGpsTrackingPrefs.setLastAlertReason(
                        context,
                        "રીબૂટ પછી લોકેશન પરવાનગી ઉપલબ્ધ નથી — કૃપા કરીને એપ ખોલો"
                    )
                }
            }
        }
    }
}
