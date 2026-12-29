package com.example.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-arms Khatm reminders after a restart or app update (Android clears alarms on reboot). */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                KhatmNotificationHelper.rescheduleSavedAlarms(context)
                StreakReminder.schedule(context)
                PlanReminders.reschedule(context)
            }
        }
    }
}
