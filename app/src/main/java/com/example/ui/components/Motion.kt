package com.example.ui.components

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/**
 * False when the phone's "Remove animations" (animator duration scale 0) is on. Every bit of
 * decorative motion in the app checks this and jumps straight to the end instead.
 */
@Composable
fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
        } catch (_: Exception) {
            true
        }
    }
}

/** Enter, Done, Go, Search or Send on the keyboard closes it and leaves the field. */
@Composable
fun closeKeyboardActions(): androidx.compose.foundation.text.KeyboardActions {
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val close: androidx.compose.foundation.text.KeyboardActionScope.() -> Unit = {
        keyboard?.hide()
        focus.clearFocus()
    }
    return androidx.compose.foundation.text.KeyboardActions(onDone = close, onGo = close, onSearch = close, onSend = close)
}
