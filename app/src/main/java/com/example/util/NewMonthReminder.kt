package com.example.util

import android.content.Context
import com.example.data.DistributionRepository
import com.example.data.db.DistributionType
import com.example.data.preferences.UserPreferencesDataStore
import kotlinx.coroutines.flow.first
import java.util.Calendar

/**
 * "A new month is ready" for monthly khatm rooms (local and online), once per month.
 * Runs from the background check, so it arrives on the 1st even if the app isn't opened.
 */
object NewMonthReminder {
    suspend fun checkAndNotify(context: Context, repository: DistributionRepository) {
        try {
            val prefs = UserPreferencesDataStore.getInstance(context)
            val settings = prefs.userSettingsFlow.first()
            if (!settings.notificationsEnabled) return
            if (!KhatmNotificationHelper.hasNotificationPermission(context)) return

            val cal = Calendar.getInstance()
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val stampKey = "$year-$month-NEW-MONTH"
            if (settings.lastMonthlyReminderStamp == stampKey) return

            val parts = repository.allParticipants.first().groupBy { it.distributionId }
            val monthly = repository.allDistributions.first().filter {
                it.type == DistributionType.KHATM && !it.isClosedForever && parts[it.id].orEmpty().isNotEmpty()
            }
            if (monthly.isEmpty()) return
            val monthLabel = HijriDateUtils.getMonthInfo(year, month).gregorianFullText
            for (khatm in monthly) {
                KhatmNotificationHelper.notifyLocalNewMonthAssigned(context, khatm.id, khatm.name, monthLabel)
                if (!khatm.isOnline) {
                    KhatmNotificationHelper.scheduleLocalMonthlyAssignmentReminder(context, khatm.id, khatm.name)
                }
            }
            prefs.setLastMonthlyReminderStamp(stampKey)
        } catch (_: Exception) {
        }
    }
}
