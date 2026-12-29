package com.example.ui.quran

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import com.example.ui.components.rememberMotionEnabled
import com.example.ui.theme.InterFontFamily
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * "Arabic | With meaning" (4.2). The pill slides across like the bottom bar: its leading edge
 * leaves first and the trailing edge catches up, so it stretches a little and settles.
 */
@Composable
fun MeaningSwitch(
    withMeaning: Boolean,
    onChange: (Boolean) -> Unit,
    track: Color,
    thumb: Color,
    onThumb: Color,
    offThumb: Color,
    modifier: Modifier = Modifier
) {
    val motion = rememberMotionEnabled()
    val haptics = LocalHapticFeedback.current
    val target = if (withMeaning) 1f else 0f
    // Left and right edges of the pill, as fractions of the whole switch.
    val left = remember { Animatable(target * 0.5f) }
    val right = remember { Animatable(target * 0.5f + 0.5f) }
    LaunchedEffect(target, motion) {
        val l = target * 0.5f
        val r = l + 0.5f
        if (!motion) {
            left.snapTo(l); right.snapTo(r); return@LaunchedEffect
        }
        val fast = spring<Float>(dampingRatio = 0.62f, stiffness = 420f)
        val slow = spring<Float>(dampingRatio = 0.9f, stiffness = 170f)
        coroutineScope {
            // Moving right: the right edge leads. Moving left: the left edge leads.
            launch { left.animateTo(l, if (withMeaning) slow else fast) }
            launch { right.animateTo(r, if (withMeaning) fast else slow) }
        }
    }
    Box(
        modifier
            .widthIn(max = 320.dp)
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .drawBehind {
                val inset = 3.dp.toPx()
                drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
                val x0 = left.value * size.width + inset
                val x1 = right.value * size.width - inset
                val h = size.height - inset * 2
                // A touch lower when stretched, like a drop of ink.
                val stretch = ((x1 - x0) / (size.width / 2 - inset * 2) - 1f).coerceIn(0f, 0.6f)
                val squash = h * (1f - stretch * 0.12f)
                drawRoundRect(
                    thumb,
                    topLeft = Offset(x0, inset + (h - squash) / 2),
                    size = Size((x1 - x0).coerceAtLeast(0f), squash),
                    cornerRadius = CornerRadius(squash / 2)
                )
            }
            .testTag("meaning_switch")
    ) {
        // Both labels share one size, shrunk just enough that "With meaning" fits on small
        // phones with large text (it never gets cut to "With").
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
        val half = constraints.maxWidth / 2 - with(androidx.compose.ui.platform.LocalDensity.current) { 16.dp.roundToPx() }
        val labelSize = remember(half) {
            var sp = 14f
            while (sp > 9f) {
                val style = androidx.compose.ui.text.TextStyle(fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = sp.sp)
                if (measurer.measure("With meaning", style, maxLines = 1, softWrap = false).size.width <= half) break
                sp -= 0.5f
            }
            sp
        }
        Row(Modifier.fillMaxWidth().fillMaxHeight()) {
            listOf(false to "Arabic", true to "With meaning").forEach { (value, label) ->
                val on = value == withMeaning
                val color by animateColorAsState(
                    if (on) onThumb else offThumb,
                    animationSpec = if (motion) tween(220) else snap(),
                    label = "meaningLabel"
                )
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Tab
                        ) {
                            if (!on) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onChange(value)
                            }
                        }
                        .semantics { selected = on }
                        .testTag(if (value) "meaning_switch_on" else "meaning_switch_off"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        label,
                        fontFamily = InterFontFamily,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = labelSize.sp,
                        color = color,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        }
    }
}
