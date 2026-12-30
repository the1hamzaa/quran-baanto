package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The app's own alerts, in place of the grey Android toasts: a card that slides down from the top
 * with the app's badge. Gold tick when something worked, wine when it couldn't.
 * Call [AppNotes.show] from anywhere (screens or view models).
 */
object AppNotes {
    enum class Kind { DONE, INFO, PROBLEM }
    data class Note(val text: String, val kind: Kind, val long: Boolean, val id: Long = System.nanoTime())

    private val _current = MutableStateFlow<Note?>(null)
    val current: StateFlow<Note?> = _current.asStateFlow()

    fun show(text: String, long: Boolean = false, kind: Kind = guess(text)) {
        _current.value = Note(text, kind, long || text.length > 70)
    }

    fun dismiss(id: Long) { if (_current.value?.id == id) _current.value = null }

    private fun guess(t: String): Kind {
        val l = t.lowercase()
        return when {
            listOf("couldn't", "can't", "cannot", "failed", "isn't", "not ", "offline", "nothing to").any { it in l } -> Kind.PROBLEM
            listOf("sent", "copied", "saved", "recorded", "now has", "removed", "done", "joined").any { it in l } -> Kind.DONE
            else -> Kind.INFO
        }
    }
}

@Composable
fun AppNoteHost(modifier: Modifier = Modifier) {
    val note by AppNotes.current.collectAsState()
    var shown by remember { mutableStateOf<AppNotes.Note?>(null) }
    LaunchedEffect(note?.id) {
        val n = note ?: return@LaunchedEffect
        shown = n
        delay(if (n.long) 4500 else 2800)
        AppNotes.dismiss(n.id)
    }
    AnimatedVisibility(
        visible = note != null,
        enter = slideInVertically(spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow)) { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars)
    ) {
        shown?.let { n -> AppNoteCard(n, onDismiss = { AppNotes.dismiss(n.id) }) }
    }
}

@Composable
fun AppNoteCard(n: AppNotes.Note, onDismiss: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val bg = if (colors.isDark) Color(0xFF17302A) else Color(0xFFFBF7EE)
    val pine = Color(0xFF1F3D36)
    val gold = Color(0xFFC9A86F)
    val wine = if (colors.isDark) Color(0xFFF0B7A4) else Color(0xFF7A2E3E)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = bg,
        shadowElevation = 10.dp,
        modifier = Modifier
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .border(1.dp, gold.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
            .clickable { onDismiss() }
            .pointerInput(n.id) { detectVerticalDragGestures { _, drag -> if (drag < -8f) onDismiss() } }
            .semantics { liveRegion = LiveRegionMode.Polite }
            .testTag("app_note")
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.matchParentSize()) {
                    val r = size.minDimension / 2f
                    drawCircle(pine, r)
                    drawCircle(gold, r - 2.dp.toPx(), style = Stroke(1.2.dp.toPx()))
                    val s = size.width; val w = 2.dp.toPx()
                    when (n.kind) {
                        AppNotes.Kind.DONE -> {
                            drawLine(gold, Offset(s * .3f, s * .52f), Offset(s * .44f, s * .66f), w, StrokeCap.Round)
                            drawLine(gold, Offset(s * .44f, s * .66f), Offset(s * .71f, s * .37f), w, StrokeCap.Round)
                        }
                        AppNotes.Kind.PROBLEM -> {
                            drawLine(Color(0xFFF0B7A4), Offset(s / 2, s * .3f), Offset(s / 2, s * .56f), w, StrokeCap.Round)
                            drawCircle(Color(0xFFF0B7A4), 1.4.dp.toPx(), Offset(s / 2, s * .69f))
                        }
                        AppNotes.Kind.INFO -> {
                            // the crescent
                            val moon = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(s * .48f, s / 2), s * .22f)) }
                            val bite = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(s * .58f, s * .44f), s * .19f)) }
                            drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, moon, bite), gold)
                        }
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when (n.kind) { AppNotes.Kind.DONE -> "Done"; AppNotes.Kind.PROBLEM -> "Not this time"; AppNotes.Kind.INFO -> "Quran Baanto" },
                    fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp,
                    color = if (n.kind == AppNotes.Kind.PROBLEM) wine else colors.mutedText
                )
                Text(n.text, fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 19.sp, color = colors.text)
            }
        }
    }
}
