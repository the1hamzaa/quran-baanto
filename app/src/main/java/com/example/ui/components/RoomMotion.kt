package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

/**
 * A room opens out of the row you tapped (4.2). The list remembers where the row was; the room
 * then grows from that rectangle to the full screen. Opening a room any other way (a link, the
 * Home card, a notification) just uses the normal slide.
 */
object RoomOpenOrigin {
    private var id: Long? = null
    private var rect: Rect? = null
    private var at = 0L

    fun set(roomId: Long, bounds: Rect?) {
        id = roomId
        rect = bounds
        at = System.currentTimeMillis()
    }

    /** True if a row was tapped for [roomId] a moment ago. */
    fun isFresh(roomId: Long? = null): Boolean =
        rect != null && System.currentTimeMillis() - at < 1_000 && (roomId == null || roomId == id)

    /** The row's bounds (in root coordinates), once; null if stale or for another room. */
    fun take(roomId: Long): Rect? {
        // Kept (not cleared) so the navigation transitions, asked a moment later, agree.
        return if (isFresh(roomId)) rect else null
    }
}

/** Clips this screen to a rectangle growing from [origin] to full size. */
@Composable
fun Modifier.growFrom(origin: Rect?): Modifier {
    val motion = rememberMotionEnabled()
    val start = remember { origin?.takeIf { motion } }
    val progress = remember { Animatable(if (start != null) 0f else 1f) }
    var selfOffset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
    }
    if (start == null) return this
    return this
        .onGloballyPositioned { selfOffset = it.positionInRoot() }
        .graphicsLayer {
            val p = progress.value
            if (p < 1f) {
                val from = start.translate(-selfOffset)
                val l = lerp(from.left, 0f, p)
                val t = lerp(from.top, 0f, p)
                val r = lerp(from.right, size.width, p)
                val b = lerp(from.bottom, size.height, p)
                val corner = lerp(20.dp.toPx(), 0f, p)
                clip = true
                shape = object : Shape {
                    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
                        Outline.Rounded(RoundRect(l, t, r, b, CornerRadius(corner)))
                }
                alpha = lerp(0.55f, 1f, (p * 1.6f).coerceAtMost(1f))
            } else {
                clip = false
            }
        }
}

/** "You're offline" (4.2): online rooms keep showing what was last saved. */
@Composable
fun OfflineNote(modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(calmCardColor())
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag("offline_note"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(colors.gold))
        Spacer(Modifier.width(12.dp))
        Text(
            "Offline. Showing saved progress; your changes will sync when you're back online.",
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = colors.text
        )
    }
}

/** Soft grey bars that gently pulse while a room loads (4.2). */
@Composable
fun RoomLoadingPlaceholder(modifier: Modifier = Modifier, pulse: Boolean = true) {
    val colors = QuranBaantoDesignSystem.colors
    val motion = rememberMotionEnabled() && pulse
    val pulse = if (motion) {
        val t = rememberInfiniteTransition(label = "placeholder")
        t.animateFloat(0.45f, 0.9f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "pulse").value
    } else 0.7f
    val bar = (if (colors.isDark) Color(0xFF2B3B33) else Color(0xFFE6DDCB)).copy(alpha = pulse)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .testTag("room_loading_placeholder"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(64.dp).clip(CircleShape).background(bar))
            Spacer(Modifier.width(18.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.width(120.dp).height(22.dp).clip(RoundedCornerShape(8.dp)).background(bar))
                Box(Modifier.width(170.dp).height(12.dp).clip(RoundedCornerShape(6.dp)).background(bar))
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(50)).background(bar))
        repeat(4) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(90.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(bar))
                Spacer(Modifier.weight(1f))
                Box(Modifier.width(96.dp).height(36.dp).clip(RoundedCornerShape(50)).background(bar))
            }
        }
    }
}
