package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.selected
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

data class NavTabItem(
    val route: String,
    val label: String
)

val MainNavTabs = listOf(
    NavTabItem(route = "home", label = "Home"),
    NavTabItem(route = "quran", label = "Quran"),
    NavTabItem(route = "distributions", label = "Distributions"),
    NavTabItem(route = "streaks", label = "Progress")
)

/**
 * EXACT BOTTOM NAVIGATION:
 * Text only, no icons (Home, Quran, Distributions, Progress).
 * The active tab is bold with a true 44x22dp semicircle rising from the bottom edge.
 */
@Composable
fun BottomNav(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier,
    onCharcoal: Boolean = false,
    tabs: List<NavTabItem> = MainNavTabs
) {
    val colors = QuranBaantoDesignSystem.colors
    val density = androidx.compose.ui.platform.LocalDensity.current
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val motion = rememberMotionEnabled()
    val centers = remember { androidx.compose.runtime.mutableStateMapOf<String, Float>() }
    val blobColor = if (onCharcoal) colors.gold else colors.pine
    val baseW = with(density) { 44.dp.toPx() }
    val baseH = with(density) { 22.dp.toPx() }

    // The half-circle is a drop of liquid: its leading edge rushes to the new tab and overshoots a
    // little, its trailing edge follows a beat later, so it stretches and flattens on the way.
    val target = centers[currentRoute]
    var lastTarget by remember { androidx.compose.runtime.mutableStateOf<Float?>(null) }
    val left = remember { androidx.compose.animation.core.Animatable(0f) }
    val right = remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        val l = target - baseW / 2
        val r = target + baseW / 2
        val prev = lastTarget
        lastTarget = target
        if (prev == null || !motion) {
            left.snapTo(l); right.snapTo(r); return@LaunchedEffect
        }
        val movingRight = target > prev
        val fast = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.62f, stiffness = 420f)
        val slow = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.9f, stiffness = 170f)
        kotlinx.coroutines.coroutineScope {
            launch { left.animateTo(l, if (movingRight) slow else fast) }
            launch { right.animateTo(r, if (movingRight) fast else slow) }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars),
        contentAlignment = Alignment.BottomCenter
    ) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .align(Alignment.BottomCenter)
        ) {
            if (target == null) return@Canvas
            val w = (right.value - left.value).coerceAtLeast(baseW * 0.6f)
            // Wider drop, lower top: keeps roughly the same amount of "liquid".
            val h = (baseH * kotlin.math.sqrt(baseW / w)).coerceIn(baseH * 0.55f, baseH * 1.15f)
            val path = Path().apply {
                arcTo(
                    rect = Rect(left.value, size.height - h, left.value + w, size.height + h),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false
                )
                close()
            }
            drawPath(path = path, color = blobColor)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.Bottom
        ) {
            tabs.forEach { tab ->
                val isActive = currentRoute == tab.route
                val interactionSource = remember { MutableInteractionSource() }

                val textColor = if (onCharcoal) {
                    if (isActive) Color(0xFFF1EBDD) else Color(0xFFF1EBDD).copy(alpha = 0.70f)
                } else {
                    if (isActive) colors.text else colors.mutedText
                }

                Column(
                    modifier = Modifier
                        .onGloballyPositioned { c ->
                            val p = c.positionInParent()
                            // Row is inset 20dp inside the Box; the Canvas spans the Box.
                            centers[tab.route] = p.x + with(density) { 20.dp.toPx() } + c.size.width / 2f
                        }
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null
                        ) {
                            if (!isActive) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            onNavigate(tab.route)
                        }
                        .testTag("bottom_nav_${tab.route}")
                        .semantics { role = Role.Tab; selected = isActive },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        text = tab.label,
                        fontFamily = InterFontFamily,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 14.sp,
                        color = textColor,
                        maxLines = 1,
                        modifier = Modifier.padding(bottom = 28.dp)
                    )
                }
            }
        }
    }
}
