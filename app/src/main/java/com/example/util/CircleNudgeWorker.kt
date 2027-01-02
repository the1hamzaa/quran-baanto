package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.StreakRepository
import com.example.data.db.AppDatabase
import com.example.data.firebase.CircleCloudSync
import com.example.data.firebase.FirebaseCoreManager
import java.util.concurrent.TimeUnit

/**
 * Checks online reading circles for new nudges. It runs straight away when the server sends a
 * nudge push (see [PushService]); the 6-hourly run is only a safety net for a missed push.
 * While the app is open, nudges also arrive through the live connection.
 */
class CircleNudgeWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        val dao = AppDatabase.getDatabase(context).streakDao()
        val circles = dao.getAllCirclesOnce().filter { it.isOnline && CircleCloudSync.isSecureCode(it.roomPasscode) }
        if (circles.isEmpty()) return Result.success()

        FirebaseCoreManager.initialize(context)
        val repository = StreakRepository(dao)
        for (circle in circles) {
            val snapshot = try { CircleCloudSync.fetch(circle.roomPasscode) } catch (_: Exception) { null } ?: continue
            val nudgedBy = repository.applyCircleSnapshot(circle.id, snapshot) ?: continue
            KhatmNotificationHelper.sendCircleNudgeNotification(context, circle.id, snapshot.name, nudgedBy)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "circle_nudge_check"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<CircleNudgeWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            try {
                WorkManager.getInstance(context)
                    .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
            } catch (_: IllegalStateException) {
                // WorkManager not initialised (e.g. some test environments): nudges still arrive in-app.
            }
        }
    }
}
