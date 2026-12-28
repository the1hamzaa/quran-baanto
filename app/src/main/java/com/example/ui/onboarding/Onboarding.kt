package com.example.ui.onboarding

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.Toggle
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import kotlinx.coroutines.launch

/** Shown once, on a fresh install. People updating from an older version never see it. */
object OnboardingState {
    private const val PREFS = "qb_onboarding"
    private const val DONE = "done"

    fun shouldShow(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(DONE, false)) return false
        val freshInstall = try {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime > 0 && info.firstInstallTime == info.lastUpdateTime
        } catch (_: Exception) {
            false
        }
        if (!freshInstall) markDone(context)
        return freshInstall
    }

    fun markDone(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(DONE, true).apply()
}

/**
 * Three short pages: what the app is, rooms, then your name and whether you want a daily streak.
 * Skippable from every page. Asks for no permissions.
 */
@Composable
fun OnboardingScreen(
    initialName: String,
    onFinish: (name: String, wantsStreak: Boolean) -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val pager = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initialName) }
    var wantsStreak by remember { mutableStateOf(true) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("onboarding")
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.End
            ) {
                if (pager.currentPage < 2) {
                    Text(
                        "Skip",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = colors.mutedText,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .testTag("onboarding_skip")
                            .clickable(role = Role.Button) { onFinish(name.trim(), false) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                } else {
                    Spacer(Modifier.height(36.dp))
                }
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { page ->
                when (page) {
                    0 -> Page(
                        title = "Read the whole Qur'an, together",
                        body = "Split a khatm with your family and friends. Everyone takes a para, ticks it when it's read, and watches the khatm fill up.",
                        art = { KhatmRingArt(active = pager.currentPage == 0) }
                    )
                    1 -> Page(
                        title = "Start a room, or join one",
                        body = "Make a room and send its code. Others join with the code or a link. In a monthly room, everyone moves on to the next para each month.",
                        art = { RoomCodeArt() }
                    )
                    else -> NamePage(
                        name = name,
                        onName = { name = it.take(40) },
                        wantsStreak = wantsStreak,
                        onStreak = { wantsStreak = it }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        Box(
                            Modifier
                                .height(6.dp)
                                .width(if (i == pager.currentPage) 22.dp else 6.dp)
                                .clip(CircleShape)
                                .background(if (i == pager.currentPage) colors.pine else colors.mutedText.copy(alpha = 0.35f))
                        )
                    }
                }
                val last = pager.currentPage == 2
                Surface(
                    onClick = {
                        if (last) onFinish(name.trim(), wantsStreak)
                        else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                    },
                    shape = RoundedCornerShape(50),
                    color = colors.pine,
                    modifier = Modifier.testTag(if (last) "onboarding_start" else "onboarding_next")
                ) {
                    Text(
                        if (last) "Start reading" else "Next",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 26.dp, vertical = 13.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun Page(title: String, body: String, art: @Composable () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) { art() }
        Spacer(Modifier.height(36.dp))
        Text(title, fontFamily = FrauncesFontFamily, fontSize = 30.sp, lineHeight = 36.sp, color = colors.text)
        Spacer(Modifier.height(14.dp))
        Text(body, fontFamily = InterFontFamily, fontSize = 16.sp, lineHeight = 24.sp, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun NamePage(name: String, onName: (String) -> Unit, wantsStreak: Boolean, onStreak: (Boolean) -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("What should we call you?", fontFamily = FrauncesFontFamily, fontSize = 30.sp, lineHeight = 36.sp, color = colors.text)
        Spacer(Modifier.height(10.dp))
        Text(
            "This is the name others see next to your paras in a room.",
            fontFamily = InterFontFamily, fontSize = 15.sp, lineHeight = 22.sp, color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        BasicTextField(
            value = name,
            onValueChange = onName,
            singleLine = true,
            textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 20.sp, color = colors.text),
            cursorBrush = SolidColor(colors.pine),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.mutedText.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .testTag("onboarding_name"),
            decorationBox = { inner ->
                if (name.isEmpty()) Text("Your name", fontFamily = InterFontFamily, fontSize = 20.sp, color = colors.mutedText)
                inner()
            },
keyboardActions = com.example.ui.components.closeKeyboardActions()
)
        Spacer(Modifier.height(32.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("A page a day", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = colors.text)
                Spacer(Modifier.height(2.dp))
                Text(
                    "Keep a daily reading streak. You can change this later.",
                    fontFamily = InterFontFamily, fontSize = 13.sp, lineHeight = 18.sp, color = colors.mutedText
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(Modifier.testTag("onboarding_streak")) { Toggle(checked = wantsStreak, onCheckedChange = onStreak) }
        }
    }
}

/** Thirty segments, one per para, filling in a ring. */
@Composable
private fun KhatmRingArt(active: Boolean) {
    val colors = QuranBaantoDesignSystem.colors
    val fill = remember { Animatable(0f) }
    LaunchedEffect(active) {
        if (active) {
            fill.snapTo(0f)
            fill.animateTo(1f, tween(1600, easing = FastOutSlowInEasing))
        }
    }
    Canvas(Modifier.size(220.dp)) {
        val stroke = 18.dp.toPx()
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        val per = 360f / 30f
        val filled = (fill.value * 30).toInt()
        for (i in 0 until 30) {
            drawArc(
                color = if (i < filled) colors.pine else colors.mutedText.copy(alpha = 0.25f),
                startAngle = -90f + i * per + 1.5f,
                sweepAngle = per - 3f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Butt)
            )
        }
        // The app's arch in the middle.
        val w = size.width * 0.26f
        val h = size.height * 0.32f
        val left = center.x - w / 2
        val top = center.y - h / 2
        val arch = Path().apply {
            moveTo(left, top + h)
            lineTo(left, top + w / 2)
            arcTo(androidx.compose.ui.geometry.Rect(left, top, left + w, top + w), 180f, 180f, false)
            lineTo(left + w, top + h)
        }
        drawPath(arch, colors.text, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
        drawCircle(colors.gold, radius = 5.dp.toPx(), center = Offset(center.x, top + h * 0.55f))
    }
}

/** A room code card with three people's paras under it. */
@Composable
private fun RoomCodeArt() {
    val colors = QuranBaantoDesignSystem.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .clip(RoundedCornerShape(18.dp))
                .border(1.5.dp, colors.text, RoundedCornerShape(18.dp))
                .padding(horizontal = 28.dp, vertical = 16.dp)
        ) {
            Text(
                "K7Q2M9",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 30.sp,
                letterSpacing = 6.sp,
                color = colors.text
            )
        }
        Spacer(Modifier.height(22.dp))
        listOf(Triple("Ammi", "Para 1 – 10", true), Triple("Bilal", "Para 11 – 20", false), Triple("You", "Para 21 – 30", false))
            .forEach { (who, paras, done) ->
                Row(
                    Modifier.width(240.dp).padding(vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(12.dp).clip(CircleShape)
                            .background(if (done) colors.pine else Color.Transparent)
                            .border(1.5.dp, if (done) colors.pine else colors.mutedText.copy(alpha = 0.5f), CircleShape)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(who, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text, modifier = Modifier.weight(1f))
                    Text(paras, fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.mutedText)
                }
            }
    }
}
