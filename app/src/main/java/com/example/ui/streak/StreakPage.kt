package com.example.ui.streak

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.DailyLogEntity
import com.example.data.db.StreakEntity
import com.example.ui.distribution.WaveTrack
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

private val STREAK_MILESTONES = listOf(3, 7, 14, 21, 30, 60, 100, 180, 365)

/**
 * Exact Start a Streak onboarding screen matching Start_a_streak_9d704002.png.
 */
@Composable
fun StartStreakScreen(
    onStartToday: () -> Unit,
    onMaybeLater: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    val pineBg = if (colors.isDark) Color(0xFF1A342D) else Color(0xFF1F3D36)
    val cream = Color(0xFFF1EBDD)
    val gold = colors.gold

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(pineBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Upper Concentric Rings with "0" center circle
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height * 0.54f)
                val baseR = 54.dp.toPx()
                val ringStep = 44.dp.toPx()
                for (i in 1..4) {
                    val alpha = (0.38f - (i - 1) * 0.08f).coerceAtLeast(0.08f)
                    drawCircle(
                        color = gold.copy(alpha = alpha),
                        radius = baseR + ringStep * i,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            Box(
                modifier = Modifier
                    .padding(top = 24.dp)
                    .size(104.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF171817)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "0",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 46.sp,
                    color = cream
                )
            }
        }

        // Bottom Prompt & CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 28.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 28.dp)) {
                Text(
                    text = "DAILY READING",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.3.sp,
                    color = gold
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Begin a streak.",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 40.sp,
                    letterSpacing = (-0.5).sp,
                    color = cream
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Read a little every day.\nWe'll keep count.",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 16.sp,
                    lineHeight = 23.sp,
                    color = cream.copy(alpha = 0.86f)
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            RightExtendingPillButton(
                text = "Start today",
                onClick = onStartToday,
                containerColor = gold,
                contentColor = Color(0xFF1B1B19),
                modifier = Modifier.testTag("start_today_button")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Box(
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .defaultMinSize(minWidth = 120.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onMaybeLater() }
                    .padding(horizontal = 8.dp, vertical = 10.dp)
                    .testTag("maybe_later_button"),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = "Maybe later",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    textDecoration = TextDecoration.Underline,
                    color = cream.copy(alpha = 0.82f)
                )
            }
        }
    }
}

/**
 * The Streak tab of Progress (4.1.2): the day count, today, the week, the next milestone and the
 * streak freeze, on the same cream page as the rest of the app.
 */
@Composable
fun StreakPage(
    streak: StreakEntity?,
    todayLog: DailyLogEntity?,
    onReadNow: () -> Unit,
    onStartStreak: () -> Unit = onReadNow,
    onGoToPlans: () -> Unit,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onOpenFreeze: () -> Unit = {},
    weekDays: List<com.example.ui.components.DayBubbleItem> = emptyList(),
    logs: List<DailyLogEntity> = emptyList(),
    onOpenPath: () -> Unit = {}
) {
    val colors = QuranBaantoDesignSystem.colors
    val isOptedIn = streak?.isOptedIn == true
    val currentStreak = streak?.currentStreakDays ?: 0
    val pagesReadToday = todayLog?.pagesReadCount ?: 0
    val hasReadToday = pagesReadToday > 0 || (todayLog?.hasMetGoal == true)
    val nextMilestone = STREAK_MILESTONES.firstOrNull { it > currentStreak } ?: (currentStreak + 30)
    val daysToGo = (nextMilestone - currentStreak).coerceAtLeast(0)
    val milestoneProgress = (currentStreak.toFloat() / nextMilestone.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .androidx_verticalScroll()
            .padding(horizontal = 28.dp)
            .padding(top = 28.dp, bottom = 24.dp)
    ) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = com.example.ui.components.countUpText(if (isOptedIn) currentStreak.toString() else "0"),
                fontFamily = FrauncesFontFamily,
                fontSize = 96.sp,
                lineHeight = 90.sp,
                color = if (isOptedIn) colors.text else colors.mutedText,
                modifier = Modifier.testTag("streak_count")
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.padding(bottom = 10.dp)) {
                Text(
                    text = if (currentStreak == 1) "day streak" else "day streak",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    color = colors.text
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = when {
                        !isOptedIn -> "Not tracking a streak yet"
                        hasReadToday -> "Today is done, $pagesReadToday ${if (pagesReadToday == 1) "page" else "pages"} read"
                        else -> "Read a page today to keep it"
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = colors.mutedText
                )
            }
        }

        if (isOptedIn) {
            Spacer(Modifier.height(30.dp))
            YourPathTrack(
                longest = maxOf(streak?.longestStreakDays ?: 0, currentStreak),
                current = currentStreak,
                onSeeAll = onOpenPath,
                inset = 0.dp
            )
        }

        if (weekDays.isNotEmpty()) {
            Spacer(Modifier.height(30.dp))
            com.example.ui.components.CalmWeekDots(weekDays)
        }

        Spacer(Modifier.height(28.dp))
        if (!isOptedIn) {
            Text(
                text = if (pagesReadToday > 0) {
                    "The $pagesReadToday ${if (pagesReadToday == 1) "page" else "pages"} you read today still count toward your plans and circles."
                } else {
                    "Read one page a day and we'll keep count."
                },
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = colors.mutedText
            )
            Spacer(Modifier.height(18.dp))
            com.example.ui.components.CalmPrimaryButton(
                text = "Start a streak",
                onClick = onStartStreak,
                modifier = Modifier.testTag("streak_page_begin_button")
            )
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    "Next: $nextMilestone days",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = colors.text,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    "$daysToGo ${if (daysToGo == 1) "day" else "days"} to go",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = colors.mutedText
                )
            }
            Spacer(Modifier.height(12.dp))
            com.example.ui.components.CalmProgressBar(milestoneProgress)
            if (!hasReadToday) {
                Spacer(Modifier.height(22.dp))
                com.example.ui.components.CalmPrimaryButton(
                    text = "Read now",
                    onClick = onReadNow,
                    modifier = Modifier.testTag("streak_read_now")
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        StreakFreezeCard(streak = streak, onOpen = onOpenFreeze)
        Spacer(Modifier.height(30.dp))
        ProgressCalendar(logs = logs)
    }
}

@Composable
private fun Modifier.androidx_verticalScroll(): Modifier =
    this.then(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()))
