package com.example.ui.streak

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.DailyLogEntity
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

private enum class DayMark { GOAL, SOME, MISSED, FREEZE, TODAY, FUTURE, BEFORE }

/** A month of reading: full dot = goal met, half = some, dashed = missed, ring = a freeze. Tap a day for its pages. */
@Composable
fun ProgressCalendar(logs: List<DailyLogEntity>, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    val today = remember { LocalDate.now() }
    val byDate = remember(logs) { logs.mapNotNull { l -> runCatching { LocalDate.parse(l.dateKey) }.getOrNull()?.let { it to l } }.toMap() }
    val firstDay = remember(byDate) { byDate.keys.minOrNull() ?: today }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var picked by remember { mutableStateOf<LocalDate?>(null) }
    fun mark(d: LocalDate): DayMark {
        val l = byDate[d]
        return when {
            d.isAfter(today) -> DayMark.FUTURE
            l?.freezeShieldUsed == true -> DayMark.FREEZE
            l != null && (l.hasMetGoal || l.pagesReadCount >= l.targetPagesCount.coerceAtLeast(1)) -> DayMark.GOAL
            l != null && l.pagesReadCount > 0 -> DayMark.SOME
            d == today -> DayMark.TODAY
            d.isBefore(firstDay) -> DayMark.BEFORE
            else -> DayMark.MISSED
        }
    }
    Column(modifier.fillMaxWidth().background(colors.background).testTag("progress_calendar")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + if (month.year != today.year) " ${month.year}" else "",
                fontFamily = FrauncesFontFamily, fontSize = 22.sp, color = colors.text, modifier = Modifier.weight(1f)
            )
            val canBack = YearMonth.from(firstDay) < month
            val canNext = month < YearMonth.from(today)
            MonthArrow(left = true, enabled = canBack, description = "Previous month") { month = month.minusMonths(1); picked = null }
            MonthArrow(left = false, enabled = canNext, description = "Next month") { month = month.plusMonths(1); picked = null }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(6.dp))
        AnimatedContent(month, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "month") { m ->
            val lead = m.atDay(1).dayOfWeek.value - 1
            val cells = lead + m.lengthOfMonth()
            Column {
                for (row in 0 until (cells + 6) / 7) {
                    Row(Modifier.fillMaxWidth()) {
                        for (col in 0 until 7) {
                            val i = row * 7 + col - lead + 1
                            Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                                if (i in 1..m.lengthOfMonth()) {
                                    val d = m.atDay(i)
                                    DayCell(d, mark(d), d == picked) { picked = if (picked == d) null else d }
                                }
                            }
                        }
                    }
                }
            }
        }
        val p = picked
        if (p != null) {
            val l = byDate[p]
            Column(
                Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(16.dp).testTag("calendar_day_card")
            ) {
                Text(p.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ", " + p.dayOfMonth + " " + p.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text)
                Text(
                    when (mark(p)) {
                        DayMark.FREEZE -> "A freeze kept your streak safe."
                        DayMark.GOAL, DayMark.SOME -> "${l?.pagesReadCount ?: 0} of ${l?.targetPagesCount ?: 10} pages" + if (mark(p) == DayMark.GOAL) ", goal met" else ""
                        DayMark.TODAY -> "Today. Nothing read yet."
                        DayMark.FUTURE -> "Still to come."
                        DayMark.BEFORE -> "Before you started."
                        DayMark.MISSED -> "No reading this day."
                    },
                    fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Legend(DayMark.GOAL, "Goal met"); Legend(DayMark.SOME, "Some"); Legend(DayMark.MISSED, "Missed"); Legend(DayMark.FREEZE, "Freeze")
        }
    }
}

@Composable
private fun Legend(m: DayMark, label: String) {
    val colors = QuranBaantoDesignSystem.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(m, 10.dp)
        Spacer(Modifier.width(5.dp))
        Text(label, fontFamily = InterFontFamily, fontSize = 11.sp, color = colors.mutedText)
    }
}

@Composable
private fun Dot(m: DayMark, size: androidx.compose.ui.unit.Dp) {
    val colors = QuranBaantoDesignSystem.colors
    val fill = if (colors.isDark) colors.gold else colors.pine
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        when (m) {
            DayMark.GOAL -> drawCircle(fill, r)
            DayMark.SOME -> { drawCircle(fill, r - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx())); drawArc(fill, 90f, 180f, true) }
            DayMark.MISSED -> drawCircle(colors.wineText, r - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(3f, 3f))))
            DayMark.FREEZE -> { drawCircle(colors.gold, r - 0.8.dp.toPx(), style = Stroke(1.6.dp.toPx())); drawCircle(colors.gold, r * 0.35f) }
            else -> drawCircle(colors.rules, r - 0.6.dp.toPx(), style = Stroke(1.2.dp.toPx()))
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, m: DayMark, picked: Boolean, onClick: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val fill = if (colors.isDark) colors.gold else colors.pine
    val onFill = if (colors.isDark) colors.background else colors.onPine
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .then(if (picked) Modifier.border(1.5.dp, colors.text, CircleShape) else Modifier)
            .clickable(role = Role.Button, enabled = m != DayMark.FUTURE) { onClick() }
            .semantics { contentDescription = "${d.dayOfMonth}, ${m.name.lowercase()}" }
            .testTag("calendar_day_${d.dayOfMonth}"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(30.dp)) {
            val r = size.minDimension / 2f
            when (m) {
                DayMark.GOAL -> drawCircle(fill, r)
                DayMark.SOME -> { drawCircle(fill.copy(alpha = 0.18f), r); drawArc(fill, 90f, 180f, false, topLeft = Offset(1.dp.toPx(), 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width - 2.dp.toPx(), size.height - 2.dp.toPx()), style = Stroke(2.dp.toPx())) }
                DayMark.MISSED -> drawCircle(colors.wineText.copy(alpha = 0.7f), r - 1.dp.toPx(), style = Stroke(1.2.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
                DayMark.FREEZE -> drawCircle(colors.gold, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                DayMark.TODAY -> drawCircle(colors.pineStrokes, r - 1.dp.toPx(), style = Stroke(1.6.dp.toPx()))
                else -> {}
            }
        }
        Text(
            "${d.dayOfMonth}", fontFamily = InterFontFamily, fontSize = 13.sp,
            fontWeight = if (m == DayMark.TODAY || m == DayMark.GOAL) FontWeight.SemiBold else FontWeight.Normal,
            color = when (m) { DayMark.GOAL -> onFill; DayMark.FUTURE, DayMark.BEFORE -> colors.mutedText.copy(alpha = 0.6f); else -> colors.text }
        )
    }
}

@Composable
private fun MonthArrow(left: Boolean, enabled: Boolean, description: String, onClick: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val c = if (enabled) colors.text else colors.rules
    Box(
        Modifier.size(44.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button) { onClick() }.semantics { contentDescription = description }
            .testTag(if (left) "calendar_prev" else "calendar_next"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(14.dp)) {
            val w = size.width; val sw = 1.7.dp.toPx()
            val tip = if (left) w * .3f else w * .7f; val back = if (left) w * .65f else w * .35f
            drawLine(c, Offset(back, w * .15f), Offset(tip, w / 2), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            drawLine(c, Offset(tip, w / 2), Offset(back, w * .85f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}
