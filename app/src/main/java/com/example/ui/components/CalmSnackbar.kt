package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

/**
 * The app's one way of saying "done" (4.2): a dark rounded note at the bottom with an optional
 * Undo. Replaces the grey system toasts.
 */
@Composable
fun CalmSnackbarHost(state: SnackbarHostState, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    SnackbarHost(state, modifier) { data ->
        val bg = if (colors.isDark) Color(0xFFEDE5D5) else Color(0xFF1F2A26)
        val fg = if (colors.isDark) Color(0xFF1A1E22) else Color(0xFFF4EFE4)
        val action = if (colors.isDark) Color(0xFF1F5A47) else Color(0xFFE3C894)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bg,
            shadowElevation = 6.dp,
            modifier = Modifier
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .testTag("calm_snackbar")
        ) {
            Row(
                Modifier.padding(start = 18.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    data.visuals.message,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = fg,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp)
                )
                val label = data.visuals.actionLabel
                if (label != null) {
                    Spacer(Modifier.padding(4.dp))
                    Text(
                        label,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = action,
                        modifier = Modifier
                            .clickable(role = Role.Button) { data.performAction() }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("calm_snackbar_action")
                    )
                }
            }
        }
    }
}

/** Shows [message]; runs [onUndo] if Undo is tapped. Any earlier note is replaced. */
suspend fun SnackbarHostState.showUndo(message: String, onUndo: (() -> Unit)? = null) {
    currentSnackbarData?.dismiss()
    val result = showSnackbar(
        message = message,
        actionLabel = if (onUndo != null) "Undo" else null,
        duration = SnackbarDuration.Short
    )
    if (result == SnackbarResult.ActionPerformed) onUndo?.invoke()
}
