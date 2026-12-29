package com.example.util

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.db.AppDatabase
import com.example.domain.PlanEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Calendar

/**
 * Plan reminders (4.2). Never more than two a day:
 *  - Morning: at the plan's reminder time, what today asks for (if daily reminders are on).
 *  - Night, 9:30 pm: only if a plan with the night reminder turned on isn't done today. If a plan
 *    is behind, this one says so ("Al-Mulk is 1 day behind").
 *  - Sunday, 7 pm: the week in one line.
 * Each re-arms itself when it fires, when a plan changes, when the app opens and after a restart.
 */
object PlanReminders {
    const val MORNING = "morning"
    const val NIGHT = "night"
    const val SUNDAY = "sunday"
    private const val EXTRA = "kind"
    private const val PREFS = "plan_reminders"

    private fun pending(context: Context, kind: String): PendingIntent = PendingIntent.getBroadcast(
        context, when (kind) { MORNING -> 4501; NIGHT -> 4502; else -> 4503 },
        Intent(context, PlanReminderReceiver::class.java).putExtra(EXTRA, kind),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    fun reschedule(context: Context) {
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            val plans = AppDatabase.getDatabase(app).streakDao().getActivePlans().firstOrNull().orEmpty()
            val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return@launch
            val morning = plans.filter { it.dailyReminderEnabled }.minOfOrNull { it.reminderMinutes }
            arm(app, am, MORNING, morning?.let { nextAt(it / 60, it % 60) })
            arm(app, am, NIGHT, if (plans.any { it.nightReminder }) nextAt(21, 30) else null)
            arm(app, am, SUNDAY, if (plans.isNotEmpty()) nextAt(19, 0, Calendar.SUNDAY) else null)
        }
    }

    private fun arm(context: Context, am: AlarmManager, kind: String, at: Long?) {
        val pi = pending(context, kind)
        if (at == null) { am.cancel(pi); return }
        try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } catch (_: SecurityException) { am.set(AlarmManager.RTC_WAKEUP, at, pi) }
    }

    internal fun nextAt(hour: Int, minute: Int, dayOfWeek: Int? = null, now: Calendar = Calendar.getInstance()): Long {
        val c = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        if (dayOfWeek != null) {
            while (c.get(Calendar.DAY_OF_WEEK) != dayOfWeek || !c.after(now)) c.add(Calendar.DAY_OF_YEAR, 1)
        } else if (!c.after(now)) c.add(Calendar.DAY_OF_YEAR, 1)
        return c.timeInMillis
    }

    /** Counts today's plan notifications; false once two have gone out. */
    internal fun takeSlot(context: Context, today: String = LocalDate.now().toString()): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val count = if (p.getString("day", "") == today) p.getInt("count", 0) else 0
        if (count >= 2) return false
        p.edit().putString("day", today).putInt("count", count + 1).apply()
        return true
    }

    /** The night message: a plan that's behind first, else what's still waiting today. Null if all done. */
    fun nightMessage(summaries: List<Pair<String, PlanEngine.Summary>>): Pair<String, String>? {
        val open = summaries.filter { !it.second.today.isDone }
        if (open.isEmpty()) return null
        open.firstOrNull { it.second.status is PlanEngine.Status.Behind }?.let { (title, s) ->
            val d = (s.status as PlanEngine.Status.Behind).days
            return "$title is $d day${if (d == 1) "" else "s"} behind" to "One sitting tonight puts you back on track."
        }
        val (title, s) = open.first()
        val t = s.today
        return when {
            t.target > 1 && t.doneToday > 0 -> "${t.target - t.doneToday} more to go today" to "${t.title}, $title. A few minutes before sleep."
            else -> "Today's portion is still waiting" to "${t.title}, $title. A few minutes before sleep keeps you on track."
        }
    }

    fun morningMessage(summaries: List<Pair<String, PlanEngine.Summary>>): Pair<String, String>? {
        val open = summaries.filter { !it.second.today.isDone }
        if (open.isEmpty()) return null
        val first = open.first()
        return if (open.size == 1) "Today: ${first.second.today.title}" to first.first
        else "Today: ${first.second.today.title}" to "${first.first}, and ${open.size - 1} more"
    }

    fun weekMessage(daysRead: Int, pages: Int, behind: List<String>): Pair<String, String> =
        "Your week: $daysRead of 7 days" to buildString {
            append("$pages pages read.")
            if (behind.isNotEmpty()) append(" ${behind.first()} is behind.") else append(" Every plan on track.")
            append(" Tap for your review.")
        }

    internal suspend fun handle(context: Context, kind: String) {
        val dao = AppDatabase.getDatabase(context).streakDao()
        val today = LocalDate.now()
        val plans = dao.getActivePlans().firstOrNull().orEmpty()
        val log = dao.getDailyLogDirect(today.toString())
        val pagesToday = log?.pagesReadCount ?: 0
        val summaries = plans.map { p ->
            val label = if (p.planType == com.example.data.db.PlanType.WEEKLY || p.planType == com.example.data.db.PlanType.MEMORIZE)
                p.title.ifBlank { "Your plan" } else "Finish the Quran"
            label to PlanEngine.summarise(p, today, pagesToday, PlanEngine.doneDates(p).count { it == today })
        }
        val message = when (kind) {
            MORNING -> morningMessage(summaries.filterIndexed { i, _ -> plans[i].dailyReminderEnabled })
            NIGHT -> nightMessage(summaries.filterIndexed { i, _ -> plans[i].nightReminder })
            else -> if (today.dayOfWeek == DayOfWeek.SUNDAY) {
                val logs = dao.getAllLogsDirect().mapNotNull { l -> runCatching { LocalDate.parse(l.dateKey) to l.pagesReadCount }.getOrNull() }.toMap()
                val w = PlanEngine.week(today, logs)
                weekMessage(w.daysRead, w.pages, summaries.filter { it.second.status is PlanEngine.Status.Behind }.map { it.first })
            } else null
        }
        if (message != null && takeSlot(context)) {
            KhatmNotificationHelper.notifyStreakReminder(context, message.first, message.second)
        }
    }
}

class PlanReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val kind = intent?.getStringExtra("kind") ?: return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try { PlanReminders.handle(context.applicationContext, kind) }
            catch (_: Exception) {}
            finally {
                PlanReminders.reschedule(context.applicationContext)
                result.finish()
            }
        }
    }
}
