package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.DistributionRepository
import com.example.data.db.AppDatabase
import com.example.data.firebase.FirebaseCoreManager
import com.example.data.preferences.UserPreferencesDataStore
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/**
 * Checks every online room you're in about every 15 minutes (with internet) and tells you when
 * someone else finishes a para or adds to an amal. Android may wait longer when the battery is low.
 */
class RoomActivityWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val enabled = try {
            UserPreferencesDataStore.getInstance(context).userSettingsFlow.first().notificationsEnabled
        } catch (_: Exception) {
            true
        }
        if (!KhatmNotificationHelper.hasNotificationPermission(context)) return Result.success()


        val dao = AppDatabase.getDatabase(context).distributionDao()
        NewMonthReminder.checkAndNotify(context, DistributionRepository(dao))
        if (enabled) MonthEndReminder.checkAndNotify(context, dao)
        if (!enabled && !NotificationSettings.nudgesOn(context)) return Result.success()
        val rooms = dao.getAllDistributions().first().filter { it.isOnline && !it.roomPasscode.isNullOrBlank() && !it.isClosedForever }
        if (rooms.isEmpty()) return Result.success()

        FirebaseCoreManager.initialize(context)
        val repository = DistributionRepository(dao)
        for (room in rooms) {
            val snapshot = try {
                FirebaseCoreManager.fetchOnlineRoomByPasscode(room.roomPasscode!!)
            } catch (_: Exception) {
                null
            } ?: continue
            RoomNudges.collect(context, room.id, snapshot)?.let {
                KhatmNotificationHelper.notifyRoomNudge(context, room.id, snapshot.name, it)
            }
            val events = repository.applySnapshotAndCollectActivity(room.id, snapshot)
            if (enabled) KhatmNotificationHelper.notifyRoomActivity(context, room.id, snapshot.name, events)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "room_activity_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RoomActivityWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            try {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
            } catch (_: Exception) {
                // WorkManager not available (tests): updates still show while the app is open.
            }
        }
    }
}
