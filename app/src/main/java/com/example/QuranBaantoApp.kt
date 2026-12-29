package com.example

import android.app.Application
import com.example.data.firebase.FirebaseCoreManager
import com.example.util.KhatmNotificationHelper

class QuranBaantoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Initialize notification channels and core Firebase (Auth + Firestore) on application startup
        KhatmNotificationHelper.ensureChannelCreated(this)
        FirebaseCoreManager.initialize(this)
        // Picks up circle nudges while the app is closed (every ~15 minutes, only with internet).
        com.example.util.CircleNudgeWorker.schedule(this)
        com.example.util.RoomActivityWorker.schedule(this)
        com.example.util.StreakReminder.schedule(this)
        com.example.util.PlanReminders.reschedule(this)

        // Ads are initialised by AdConsentManager (from MainActivity) only after the user's
        // consent has been gathered where the law requires it (EEA / UK / Switzerland).
    }
}
