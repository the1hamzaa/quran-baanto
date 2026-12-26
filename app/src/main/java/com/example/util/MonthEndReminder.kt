package com.example.util

import android.content.Context
import com.example.data.db.DistributionDao
import com.example.domain.OwnPortion
import kotlinx.coroutines.flow.first
import java.util.Calendar

/**
 * From the 28th at 9 am: one reminder per online room per month, only if your own paras
 * (or amal share) there aren't finished yet. Set up by itself; nothing to tap.
 */
object MonthEndReminder {
    private const val PREFS = "qb_month_end_reminders"

    fun isDue(now: Calendar): Boolean =
        now.get(Calendar.DAY_OF_MONTH) >= 28 && now.get(Calendar.HOUR_OF_DAY) >= 9

    suspend fun checkAndNotify(context: Context, dao: DistributionDao, now: Calendar = Calendar.getInstance()) {
        if (!isDue(now)) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val month = "${now.get(Calendar.YEAR)}-${now.get(Calendar.MONTH) + 1}"
        val rooms = dao.getAllDistributions().first().filter { it.isOnline && !it.isClosedForever }
        for (room in rooms) {
            val key = "${room.id}:$month"
            if (prefs.getBoolean(key, false)) continue
            val left = OwnPortion.remaining(room, dao.getParticipantsForDistributionList(room.id), now) ?: continue
            if (KhatmNotificationHelper.notifyMonthEndPortion(context, room.id, room.name, left)) {
                prefs.edit().putBoolean(key, true).apply()
            }
        }
    }
}
