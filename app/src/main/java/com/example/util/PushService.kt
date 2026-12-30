package com.example.util

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import com.example.data.firebase.FirebaseCoreManager
import com.example.data.firebase.ProfileSync
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives the server's silent "something changed" pushes. They carry no text: the phone looks
 * at the room or circle itself (the same check the background workers do) and shows its own
 * notification, so notifications keep the app's look and only say what this person should see.
 */
class PushService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(message: RemoteMessage) {
        when (message.data["t"]) {
            "room", "room_nudge" -> runNow(applicationContext, ROOMS)
            "circle", "circle_nudge" -> runNow(applicationContext, CIRCLES)
        }
    }

    /** A new notification address for this phone: tell every room and circle. */
    override fun onNewToken(token: String) {
        scope.launch {
            FirebaseCoreManager.initialize(applicationContext)
            runCatching { ProfileSync.publish(applicationContext, force = true) }
        }
    }

    companion object {
        private const val ROOMS = "push_rooms"
        private const val CIRCLES = "push_circles"

        /** Runs the room or circle check now (Android lets a high-priority push do this right away). */
        fun runNow(context: Context, which: String) {
            val builder = if (which == ROOMS) OneTimeWorkRequestBuilder<RoomActivityWorker>() else OneTimeWorkRequestBuilder<CircleNudgeWorker>()
            val request = builder
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            try {
                // A burst of pushes for one room becomes one check.
                WorkManager.getInstance(context).enqueueUniqueWork(which, ExistingWorkPolicy.KEEP, request)
            } catch (_: IllegalStateException) {
            }
        }
    }
}
