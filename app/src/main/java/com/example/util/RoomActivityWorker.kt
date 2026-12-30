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
 * Checks the online rooms you're in and tells you when someone else finishes a para or adds to an
 * amal. It runs straight away when the server sends a push (see [PushService]); the 6-hourly run
 * is only a safety net for a missed push, and also handles the local month reminders.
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
            // A finished amal round has nothing left to report until the host starts a new one.
            .filter { it.type == com.example.data.db.DistributionType.KHATM || !com.example.ui.distribution.RoomCompletion.isComplete(it, dao.getParticipantsForDistributionList(it.id)) }
        if (rooms.isEmpty()) return Result.success()

        FirebaseCoreManager.initialize(context)
        val repository = DistributionRepository(dao)
        val marks = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        for (room in rooms) {
            // A cheap look first; the whole room is only fetched when something changed.
            val since = marks.getLong("s_${room.id}", 0L)
            val peek = FirebaseCoreManager.peekRoomChanges(room.roomPasscode!!, (since - MARGIN_MS).coerceAtLeast(0L)) ?: continue
            if (since > 0L && !peek.changed) continue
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
            val newest = (snapshot.participants.flatMap { listOf(it.updatedAt, it.lastNudgedAt) } + peek.roomUpdatedAt).maxOrNull() ?: 0L
            marks.edit().putLong("s_${room.id}", maxOf(newest, since)).apply()
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "room_activity_check"
        private const val PREFS = "room_activity_marks"
        // Phones' clocks differ a little: look a few minutes further back than the last change seen.
        private const val MARGIN_MS = 10 * 60 * 1000L

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RoomActivityWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            try {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            } catch (_: Exception) {
                // WorkManager not available (tests): updates still show while the app is open.
            }
        }
    }
}
