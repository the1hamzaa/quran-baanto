package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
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
        val bg = if (colors.isDark) Color(0xFF17302A) else Color(0xFFFBF7EE)
        val gold = Color(0xFFC9A86F)
        val action = colors.pineText
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = bg,
            shadowElevation = 10.dp,
            modifier = Modifier
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .testTag("calm_snackbar")
        ) {
            Row(
                Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.foundation.Canvas(Modifier.size(32.dp)) {
                    val r = size.minDimension / 2f
                    drawCircle(Color(0xFF1F3D36), r)
                    drawCircle(gold, r - 2.dp.toPx(), style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
                    val sz = size.width; val w = 1.8.dp.toPx()
                    drawLine(gold, androidx.compose.ui.geometry.Offset(sz * .3f, sz * .52f), androidx.compose.ui.geometry.Offset(sz * .44f, sz * .66f), w, androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(gold, androidx.compose.ui.geometry.Offset(sz * .44f, sz * .66f), androidx.compose.ui.geometry.Offset(sz * .71f, sz * .37f), w, androidx.compose.ui.graphics.StrokeCap.Round)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    data.visuals.message,
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = colors.text,
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp)
                )
                val label = data.visuals.actionLabel
                if (label != null) {
                    Text(
                        label,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = action,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button) { data.performAction() }
                            .padding(horizontal = 14.dp, vertical = 12.dp)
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
