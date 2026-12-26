package com.example.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.util.KhatmNotificationHelper
import com.example.util.NotificationSettings
import com.example.util.StreakReminder

/**
 * Asks for notification permission once, the first time it's needed: when the person starts a
 * streak or is in an online room or circle. A short explanation comes first, then Android's prompt.
 * Never on first launch.
 */
@Composable
fun NotificationAsk(needed: Boolean) {
    val context = LocalContext.current
    var show by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) StreakReminder.schedule(context)
    }

    LaunchedEffect(needed) {
        if (needed &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationSettings.hasAsked(context) &&
            !KhatmNotificationHelper.hasNotificationPermission(context)
        ) {
            show = true
        }
    }

    if (show) {
        AlertDialog(
            onDismissRequest = {
                NotificationSettings.markAsked(context)
                show = false
            },
            title = { Text("Turn on reminders?") },
            text = {
                Column {
                    Text("Quran Baanto can let you know:")
                    Spacer(Modifier.height(8.dp))
                    Text("• once a day if you haven't read yet, so your streak is safe")
                    Text("• when someone in your rooms finishes a para or adds to an amal")
                    Text("• when a friend in your circle nudges you")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "You can change each of these in Settings.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(
                    modifier = Modifier.testTag("notif_allow"),
                    onClick = {
                        NotificationSettings.markAsked(context)
                        show = false
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                ) { Text("Allow") }
            },
            dismissButton = {
                TextButton(
                    modifier = Modifier.testTag("notif_not_now"),
                    onClick = {
                        NotificationSettings.markAsked(context)
                        show = false
                    }
                ) { Text("Not now") }
            }
        )
    }
}
