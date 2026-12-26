package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.StreakRepository
import com.example.data.db.AppDatabase
import com.example.domain.StreakRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

/**
 * One reminder a day at the chosen time, only if today's reading hasn't been done yet.
 * Re-armed each time it fires, when the app opens and after a restart.
 */
object StreakReminder {
    private const val REQUEST_CODE = 4401

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE, Intent(context, StreakReminderReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Next time the reminder should fire, from [now]. */
    fun nextTrigger(now: Calendar, hour: Int): Calendar = (now.clone() as Calendar).apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
    }

    fun schedule(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        if (!NotificationSettings.streakReminderOn(context)) {
            am.cancel(pending(context))
            return
        }
        val at = nextTrigger(Calendar.getInstance(), NotificationSettings.streakHour(context)).timeInMillis
        try {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(context))
        } catch (_: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, at, pending(context))
        }
    }

    /** The reminder text for where the streak stands, or null if no reminder is needed. */
    fun message(status: StreakRules.Status, optedIn: Boolean): Pair<String, String>? = when (status) {
        is StreakRules.Status.DoneToday -> null
        is StreakRules.Status.ReadTodayToKeep ->
            "Keep your ${status.days}-day streak" to "Read one page before midnight to keep it going."
        is StreakRules.Status.FreezeCanSave ->
            "Your ${status.days}-day streak needs you" to "You missed yesterday. Open the app to use your streak freeze."
        else -> if (optedIn) "A page a day" to "Read one page today to start a new streak." else null
    }
}

class StreakReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repo = StreakRepository(AppDatabase.getDatabase(context).streakDao())
                val streak = repo.evaluateStreakRollover()
                val todayLog = AppDatabase.getDatabase(context).streakDao().getDailyLogDirect(repo.getTodayKey())
                val readToday = (todayLog?.pagesReadCount ?: 0) > 0 || todayLog?.hasMetGoal == true
                if (!readToday && NotificationSettings.streakReminderOn(context)) {
                    StreakReminder.message(repo.streakStatus(streak), streak.isOptedIn)?.let { (title, text) ->
                        KhatmNotificationHelper.notifyStreakReminder(context, title, text)
                    }
                }
            } finally {
                StreakReminder.schedule(context)
                result.finish()
            }
        }
    }
}
