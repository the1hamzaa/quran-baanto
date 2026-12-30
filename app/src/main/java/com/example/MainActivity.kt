package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.example.ui.MainScreen
import com.example.util.AdConsentManager
import com.example.util.InviteLinks

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        enableEdgeToEdge()
        setContent {
            MainScreen()
        }
        AdConsentManager.gatherConsent(this)
        if (savedInstanceState == null) { InviteLinks.handleIntent(intent); com.example.util.NotificationLinks.handleIntent(intent) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        InviteLinks.handleIntent(intent)
        com.example.util.NotificationLinks.handleIntent(intent)
    }
}
