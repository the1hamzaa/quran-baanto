package com.example.ui.streak

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ReadingPlanEntity
import com.example.data.quran.QuranPageMapper
import com.example.data.quran.SurahCatalog
import com.example.data.quran.SurahSearch
import com.example.domain.PlanEngine
import com.example.domain.PlanEngine.CatchUp
import com.example.domain.PlanEngine.Kind
import com.example.domain.PlanEngine.Status
import com.example.domain.PlanSpec
import com.example.ui.components.CalmOutlineButton
import com.example.ui.components.CalmPrimaryButton
import com.example.ui.components.CalmSmallButton
import com.example.ui.components.rememberMotionEnabled
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/*
 * Progress, 4.2: the Plans tab, a plan's page, catching up, Test myself, the week, and the
 * three-step new plan. Plans follow the work (domain/PlanEngine): today is the next unfinished
 * portion, and missed days wait.
 */

// ─────────────────────────────────────────────────────────────────────────────
// Small shared pieces
// ─────────────────────────────────────────────────────────────────────────────

/** The plan's type, as a coloured tile with an icon: green Finish, brown Repeat, gold Memorise. */
@Composable
fun PlanTypeBadge(kind: Kind, size: Dp = 40.dp) {
    val colors = QuranBaantoDesignSystem.colors
    val (bg, fg) = when (kind) {
        Kind.FINISH, Kind.RANGE -> colors.pine to colors.onPine
        Kind.REPEAT -> (if (colors.isDark) Color(0xFFB98A4E) else Color(0xFF7A5A2B)) to Color.White
        Kind.MEMORISE -> (if (colors.isDark) Color(0xFF8C7650) else Color(0xFFC5A77D)) to (if (colors.isDark) Color.White else Color(0xFF1B1B19))
    }
    Box(Modifier.size(size).clip(RoundedCornerShape(size / 3)).background(bg), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size / 2)) { drawPlanIcon(kind, fg) }
    }
}

private fun DrawScope.drawPlanIcon(kind: Kind, c: Color) {
    val s = size.width; val w = 1.6.dp.toPx()
    val st = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
    when (kind) {
        Kind.FINISH -> {
            drawPath(Path().apply { moveTo(s * .15f, s * .2f); quadraticBezierTo(s * .15f, s * .1f, s * .27f, s * .1f); lineTo(s * .85f, s * .1f); lineTo(s * .85f, s * .8f); lineTo(s * .27f, s * .8f); quadraticBezierTo(s * .15f, s * .8f, s * .15f, s * .9f); close() }, c, style = st)
            drawLine(c, Offset(s * .15f, s * .2f), Offset(s * .15f, s * .9f), w)
        }
        Kind.RANGE -> { listOf(.25f to .85f, .5f to .65f, .75f to .45f).forEach { (y, x) -> drawLine(c, Offset(s * .15f, s * y), Offset(s * x, s * y), w, StrokeCap.Round) } }
        Kind.REPEAT -> {
            drawArc(c, 200f, 250f, false, Offset(s * .12f, s * .12f), androidx.compose.ui.geometry.Size(s * .76f, s * .76f), style = st)
            drawLine(c, Offset(s * .72f, s * .1f), Offset(s * .84f, s * .26f), w, StrokeCap.Round)
            drawLine(c, Offset(s * .84f, s * .26f), Offset(s * .64f, s * .32f), w, StrokeCap.Round)
        }
        Kind.MEMORISE -> {
            drawPath(Path().apply { moveTo(s / 2, s * .12f); lineTo(s * .92f, s * .36f); lineTo(s / 2, s * .6f); lineTo(s * .08f, s * .36f); close() }, c, style = st)
            drawPath(Path().apply { moveTo(s * .08f, s * .6f); lineTo(s / 2, s * .84f); lineTo(s * .92f, s * .6f) }, c, style = st)
        }
    }
}

@Composable
fun PlanStatusChip(status: Status) {
    val colors = QuranBaantoDesignSystem.colors
    val (text, bg, fg) = when (status) {
        Status.OnTrack -> Triple("On track", colors.pineText.copy(alpha = 0.12f), colors.pineText)
        is Status.Behind -> Triple(if (status.days == 1) "1 behind" else "${status.days} behind", colors.wineText.copy(alpha = 0.12f), colors.wineText)
        is Status.Ahead -> Triple("Ahead", colors.gold.copy(alpha = 0.25f), if (colors.isDark) colors.gold else Color(0xFF7A5A2B))
        Status.Done -> Triple("Done", colors.pine, colors.onPine)
    }
    Box(Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = fg, maxLines = 1)
    }
}

@Composable
private fun ThinBar(fraction: Float, color: Color) {
    val colors = QuranBaantoDesignSystem.colors
    val motion = rememberMotionEnabled()
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), if (motion) tween(600) else tween(0), label = "bar")
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.rules)) {
        Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(color))
    }
}

fun planDisplayTitle(plan: ReadingPlanEntity): String = plan.title.ifBlank {
    when (PlanEngine.kind(plan)) {
        Kind.FINISH -> "Finish the Quran"
        Kind.RANGE -> "Read a part"
        Kind.MEMORISE -> "Memorise ${SurahCatalog.getSurahInfo(plan.targetSurahNumber ?: 1).transliteration}"
        Kind.REPEAT -> SurahCatalog.getSurahInfo(plan.targetSurahNumber ?: 18).transliteration
    }
}

private fun kindLabel(k: Kind) = when (k) {
    Kind.FINISH -> "Finish the Quran"; Kind.RANGE -> "Read a part"; Kind.MEMORISE -> "Memorise"; Kind.REPEAT -> "Repeat a surah"
}

/** The first ayah on a mushaf page, to open the reader there. */
fun firstAyahOnPage(page: Int): Pair<Int, Int> {
    var surah = 1
    for (s in 1..114) { if (QuranPageMapper.getPageForAyah(s, 1) <= page) surah = s else break }
    val count = SurahCatalog.getSurahInfo(surah).versesCount
    var lo = 1; var hi = count
    while (lo < hi) { val mid = (lo + hi) / 2; if (QuranPageMapper.getPageForAyah(surah, mid) < page) lo = mid + 1 else hi = mid }
    return surah to lo
}

// ─────────────────────────────────────────────────────────────────────────────
// The Plans tab
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun PlansTab(
    plans: List<ReadingPlanEntity>,
    pagesToday: Int,
    pagesByDate: Map<LocalDate, Int>,
    onOpenPlan: (Long) -> Unit,
    onOpenWeek: () -> Unit,
    onNewPlan: (Kind?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
    val today = remember { LocalDate.now() }
    val summaries = remember(plans, pagesToday, pagesByDate) {
        plans.map { it to PlanEngine.summarise(it, today, pagesToday, PlanEngine.doneDates(it).count { d -> d == today }) }
    }
    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(top = 18.dp, bottom = 24.dp)
            .testTag("plans_tab")
    ) {
        if (plans.isEmpty()) {
            Text("A plan keeps you going on the days you forget.", fontFamily = FrauncesFontFamily, fontSize = 26.sp, lineHeight = 32.sp, color = colors.text, modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp))
            Text("Pick one to start. You can change it later.", fontFamily = InterFontFamily, fontSize = 15.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 28.dp))
            Spacer(Modifier.height(18.dp))
            listOf(
                Kind.FINISH to ("Finish the Quran" to "A few pages a day, or by a date"),
                Kind.MEMORISE to ("Memorise a surah" to "A few ayahs a day, with revision"),
                Kind.REPEAT to ("Repeat a surah" to "Al-Kahf on Fridays, Al-Mulk every night")
            ).forEach { (k, t) ->
                Row(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(colors.card)
                        .clickable(role = Role.Button) { onNewPlan(k) }
                        .padding(horizontal = 18.dp, vertical = 16.dp)
                        .testTag("plans_start_${k.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlanTypeBadge(k, 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(t.first, fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text)
                        Text(t.second, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                    }
                }
            }
            return@Column
        }
        WeekReviewCard(PlanEngine.week(today, pagesByDate), summaries, onOpenWeek, Modifier.padding(horizontal = 16.dp))
        Text("Your plans", fontFamily = FrauncesFontFamily, fontSize = 22.sp, color = colors.text, modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 22.dp, bottom = 2.dp))
        summaries.forEach { (plan, s) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "Open ${planDisplayTitle(plan)}") { onOpenPlan(plan.id) }
                    .padding(horizontal = 28.dp, vertical = 13.dp)
                    .testTag("plan_row_${plan.id}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlanTypeBadge(PlanEngine.kind(plan))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (bigText) {
                        Text(planDisplayTitle(plan), fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        PlanStatusChip(s.status)
                    } else Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(planDisplayTitle(plan), fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        PlanStatusChip(s.status)
                    }
                    Text(s.progressLine, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    ThinBar(s.fraction, if (s.status is Status.Behind) colors.wineText else colors.pineStrokes)
                }
            }
            Box(Modifier.padding(horizontal = 28.dp).fillMaxWidth().height(1.dp).background(colors.rules))
        }
    }
}

/** The week on warm paper: a ring of seven beads, the days and pages, and how plans went. */
@Composable
fun WeekReviewCard(week: PlanEngine.Week, summaries: List<Pair<ReadingPlanEntity, PlanEngine.Summary>>, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    val paper = if (colors.isDark) Color(0xFF243A30) else Color(0xFFF0E2C6)
    val ink = if (colors.isDark) colors.text else Color(0xFF1B1B19)
    val sub = if (colors.isDark) colors.mutedText else Color(0xFF6E5E44)
    val bead = if (colors.isDark) colors.gold else colors.pine
    val isSunday = LocalDate.now().dayOfWeek == DayOfWeek.SUNDAY
    val behind = summaries.filter { it.second.status is Status.Behind }
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(paper)
            .clickable(role = Role.Button, onClickLabel = "Open your week") { onClick() }
            .padding(horizontal = 18.dp, vertical = 16.dp)
            .testTag("week_review_card"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension / 2f - 6.dp.toPx()
                week.days.forEachIndexed { i, (_, pages) ->
                    val a = -Math.PI / 2 + i * 2 * Math.PI / 7
                    val pos = Offset(center.x + r * kotlin.math.cos(a).toFloat(), center.y + r * kotlin.math.sin(a).toFloat())
                    if (pages > 0) drawCircle(bead, 5.dp.toPx(), pos) else drawCircle(bead, 5.dp.toPx(), pos, style = Stroke(1.3.dp.toPx()))
                }
            }
            Text("${week.daysRead}/7", fontFamily = FrauncesFontFamily, fontSize = 12.sp, color = ink)
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(if (isSunday) "Sunday review" else "This week", fontFamily = InterFontFamily, fontSize = 12.sp, color = sub)
            Text("${week.daysRead} of 7 days, ${week.pages} ${if (week.pages == 1) "page" else "pages"}", fontFamily = FrauncesFontFamily, fontSize = 20.sp, lineHeight = 24.sp, color = ink)
            Text(
                when {
                    behind.isNotEmpty() -> "${planDisplayTitle(behind.first().first)} slipped a little."
                    summaries.isNotEmpty() -> "Every plan on track."
                    else -> "Tap for your week."
                },
                fontFamily = InterFontFamily, fontSize = 13.sp, color = sub
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// A plan's page
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun PlanDetailScreen(
    plan: ReadingPlanEntity,
    pagesToday: Int,
    pagesByDate: Map<LocalDate, Int>,
    onBack: () -> Unit,
    onOpenPage: (Int) -> Unit,
    onOpenSurahAyah: (Int, Int) -> Unit,
    onCheckIn: (Boolean) -> Unit,
    onTest: () -> Unit,
    onMarkRead: () -> Unit,
    onCatchUp: (CatchUp, Boolean, Int) -> Unit,
    onReminders: (Boolean, Int, Boolean) -> Unit,
    onDelete: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val context = androidx.compose.ui.platform.LocalContext.current
    val today = remember { LocalDate.now() }
    val kind = PlanEngine.kind(plan)
    val s = remember(plan, pagesToday) { PlanEngine.summarise(plan, today, pagesToday, PlanEngine.doneDates(plan).count { it == today }) }
    val schedule = remember(plan, pagesByDate) { if (kind == Kind.MEMORISE) emptyList() else PlanEngine.schedule(plan, today, pagesByDate) }
    var askDelete by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    // The catch-up sheet opens by itself once a day when the plan is behind.
    val prefs = remember { context.getSharedPreferences("plan_catchup", android.content.Context.MODE_PRIVATE) }
    var showCatchUp by remember(plan.id) {
        mutableStateOf(s.status is Status.Behind && kind != Kind.MEMORISE && prefs.getString("p${plan.id}", "") != today.toString())
    }
    if (showCatchUp && s.status is Status.Behind) {
        CatchUpSheet(
            plan = plan,
            behindDays = (s.status as Status.Behind).days,
            onDone = { mode, makeDefault ->
                prefs.edit().putString("p${plan.id}", today.toString()).apply()
                showCatchUp = false
                val units = (s.status as Status.Behind).days * PlanEngine.perDay(plan)
                onCatchUp(mode, makeDefault, units)
            },
            onDismiss = { prefs.edit().putString("p${plan.id}", today.toString()).apply(); showCatchUp = false }
        )
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Delete this plan?", fontFamily = FrauncesFontFamily, fontSize = 22.sp) },
            text = { Text("Your reading stays counted in your streak and calendar.", fontFamily = InterFontFamily, fontSize = 14.sp) },
            confirmButton = { TextButton(onClick = { askDelete = false; onDelete() }) { Text("Delete", color = colors.wineText, fontWeight = FontWeight.SemiBold) } },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Keep it", color = colors.text) } },
            containerColor = colors.background
        )
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.statusBars)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
            .testTag("plan_detail")
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            com.example.ui.components.CalmIconButton(description = "Back", onClick = onBack, draw = { c ->
                val w = size.width; val sw = 1.7.dp.toPx()
                drawLine(c, Offset(w * .82f, w / 2), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .24f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .76f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
            })
            Spacer(Modifier.weight(1f))
            Box {
                com.example.ui.components.CalmIconButton(description = "More", onClick = { menu = true }, modifier = Modifier.testTag("plan_more"), draw = { c ->
                    listOf(.2f, .5f, .8f).forEach { x -> drawCircle(c, 1.6.dp.toPx(), Offset(size.width * x, size.height / 2)) }
                })
                androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = colors.background) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Delete plan", fontFamily = InterFontFamily, color = colors.wineText) },
                        onClick = { menu = false; askDelete = true },
                        modifier = Modifier.testTag("plan_delete")
                    )
                }
            }
        }
        Row(Modifier.padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            PlanTypeBadge(kind, 36.dp)
            Spacer(Modifier.width(12.dp))
            Text(kindLabel(kind), fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
        }
        Text(planDisplayTitle(plan), fontFamily = FrauncesFontFamily, fontSize = 32.sp, lineHeight = 38.sp, color = colors.text, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
        Row(Modifier.padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            PlanStatusChip(s.status)
            Spacer(Modifier.width(10.dp))
            Text(
                when {
                    kind == Kind.REPEAT -> s.progressLine
                    s.finish != null -> "Finish ${PlanEngine.longDate(s.finish)}"
                    else -> ""
                },
                fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, maxLines = 2
            )
        }
        Spacer(Modifier.height(16.dp))

        // Today
        Column(
            Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.card).padding(20.dp).testTag("plan_today"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (kind == Kind.MEMORISE) {
                val r = s.today.revise
                if (r != null) {
                    Text("Today, step 1: revise", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                    val shaky = plan.shakyAyahsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }.filter { it !in r }
                    Text(
                        "Ayahs ${r.first} to ${r.last}" + if (shaky.isNotEmpty()) ", and ${shaky.joinToString(", ")}" else "",
                        fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = colors.text
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rules))
                    Text("Step 2: learn", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                } else {
                    Text("Today: learn", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                }
                Text(s.today.title, fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = colors.text)
                Text(s.today.line, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                CalmOutlineButton("Open in reader", onClick = { onOpenSurahAyah(s.today.surah ?: 1, s.today.ayah ?: 1) }, modifier = Modifier.fillMaxWidth().testTag("plan_open_reader"))
            } else {
                Text("Today", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                if (s.today.restDay) {
                    Text(if (kind == Kind.REPEAT) "Nothing due today" else "A day off", fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = colors.text)
                    Text(if (kind == Kind.REPEAT) "${s.today.title}, ${s.today.line.replaceFirstChar { it.lowercase() }}" else s.today.line, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                } else {
                    Text(s.today.title, fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = colors.text)
                    Text(s.today.line, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                }
                if (!s.today.restDay && s.today.target > 0) ThinBar(s.today.doneToday / s.today.target.toFloat(), colors.pineStrokes)
                if (!s.today.restDay) {
                    CalmPrimaryButton(
                        if (kind == Kind.REPEAT) "Read ${s.today.title}" else if (s.today.doneToday > 0) "Continue reading" else "Start reading",
                        onClick = { if (kind == Kind.REPEAT) onOpenSurahAyah(s.today.surah ?: 1, 1) else onOpenPage(s.today.openPage) },
                        modifier = Modifier.fillMaxWidth().testTag("plan_read")
                    )
                }
                if (kind == Kind.REPEAT && !s.today.isDone) {
                    Text(
                        "I read it from a printed mushaf", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
                        modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(50)).clickable(role = Role.Button) { onMarkRead() }.padding(horizontal = 8.dp, vertical = 6.dp).testTag("plan_mark_read")
                    )
                }
            }
        }

        if (kind == Kind.MEMORISE) {
            Text("How did it go?", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text, modifier = Modifier.padding(start = 28.dp, top = 18.dp, bottom = 10.dp))
            val checked = plan.lastCheckInDate == today.toString()
            val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
            val checkIns: @Composable (Modifier) -> Unit = { bm ->
                if (checked && plan.lastCheckInLearned) CalmPrimaryButton("Memorised", onClick = { onCheckIn(true) }, height = 50.dp, modifier = bm.testTag("memorise_done"))
                else if (checked) CalmOutlineButton("I've memorised it", onClick = { onCheckIn(true) }, strong = true, modifier = bm.testTag("memorise_done"))
                else CalmPrimaryButton("I've memorised it", onClick = { onCheckIn(true) }, height = 50.dp, modifier = bm.testTag("memorise_done"))
                CalmOutlineButton(if (checked && !plan.lastCheckInLearned) "Another day, noted" else "Need another day", onClick = { onCheckIn(false) }, modifier = bm.testTag("memorise_another_day"))
            }
            if (bigText) Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { checkIns(Modifier.fillMaxWidth()) }
            else Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) { checkIns(Modifier.weight(1f)) }
            Row(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, colors.gold, RoundedCornerShape(50))
                    .clickable(role = Role.Button) { onTest() }
                    .padding(vertical = 14.dp)
                    .testTag("memorise_test"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) { Text("Test myself", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text) }
            Text(
                "Need another day keeps these ayahs for tomorrow and moves your finish by a day.",
                fontFamily = InterFontFamily, fontSize = 12.sp, lineHeight = 17.sp, color = colors.mutedText,
                modifier = Modifier.padding(horizontal = 28.dp)
            )
        }

        if (schedule.isNotEmpty()) {
            Text("Schedule", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text, modifier = Modifier.padding(start = 28.dp, top = 22.dp, bottom = 4.dp))
            schedule.forEach { d -> ScheduleRow(d) }
        }

        // Reminders
        Text("Reminders", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text, modifier = Modifier.padding(start = 28.dp, top = 22.dp, bottom = 6.dp))
        Column(Modifier.padding(horizontal = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PlanSwitchRow("Daily reminder", timeLabel(plan.reminderMinutes), plan.dailyReminderEnabled, { onReminders(it, plan.reminderMinutes, plan.nightReminder) }, "plan_daily_reminder")
            if (plan.dailyReminderEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(360, 540, 780, 1200).forEach { m ->
                        PlanChip(timeLabel(m, short = true), m == plan.reminderMinutes) { onReminders(true, m, plan.nightReminder) }
                    }
                }
            }
            PlanSwitchRow("Night reminder", "9:30 pm, only if today isn't done", plan.nightReminder, { onReminders(plan.dailyReminderEnabled, plan.reminderMinutes, it) }, "plan_night_reminder")
        }
    }
}

private fun timeLabel(minutes: Int, short: Boolean = false): String {
    val h = minutes / 60; val m = minutes % 60
    val hh = if (h % 12 == 0) 12 else h % 12
    val ampm = if (h < 12) "am" else "pm"
    val t = if (m == 0) "$hh $ampm" else "$hh:${"%02d".format(m)} $ampm"
    return if (short) t else when (minutes) { 360 -> "After Fajr, $t"; else -> t }
}

@Composable
private fun ScheduleRow(d: PlanEngine.Day) {
    val colors = QuranBaantoDesignSystem.colors
    val label = when {
        d.state == PlanEngine.DayState.TODAY || d.note == "Today" -> "Today"
        else -> "${d.date.dayOfWeek.name.take(3).lowercase().replaceFirstChar { it.uppercase() }} ${d.date.dayOfMonth}"
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp).heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(22.dp)) {
            val r = size.minDimension / 2f - 1.dp.toPx()
            when (d.state) {
                PlanEngine.DayState.DONE -> {
                    drawCircle(colors.pine, r)
                    val s = size.width; val w = 2.dp.toPx()
                    drawLine(colors.onPine, Offset(s * .3f, s * .52f), Offset(s * .44f, s * .66f), w, StrokeCap.Round)
                    drawLine(colors.onPine, Offset(s * .44f, s * .66f), Offset(s * .72f, s * .36f), w, StrokeCap.Round)
                }
                PlanEngine.DayState.PARTLY -> { drawCircle(colors.pineStrokes, r, style = Stroke(1.5.dp.toPx())); drawArc(colors.pineStrokes, 90f, 180f, true, Offset(1.dp.toPx(), 1.dp.toPx()), androidx.compose.ui.geometry.Size(r * 2, r * 2)) }
                PlanEngine.DayState.MISSED -> drawCircle(colors.wineText, r, style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
                PlanEngine.DayState.TODAY -> { drawCircle(colors.pineStrokes, r, style = Stroke(2.dp.toPx())); drawCircle(colors.pineStrokes, 4.dp.toPx()) }
                PlanEngine.DayState.NEXT, PlanEngine.DayState.REST -> drawCircle(colors.rules, r, style = Stroke(1.5.dp.toPx()))
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(label, fontFamily = InterFontFamily, fontSize = 13.sp, color = if (label == "Today") colors.pineText else colors.mutedText, fontWeight = if (label == "Today") FontWeight.SemiBold else FontWeight.Normal, modifier = Modifier.width(62.dp))
        Text(
            d.label, fontFamily = InterFontFamily, fontSize = 15.sp,
            color = if (d.state == PlanEngine.DayState.MISSED || d.state == PlanEngine.DayState.REST) colors.mutedText else colors.text,
            textDecoration = if (d.state == PlanEngine.DayState.MISSED) TextDecoration.LineThrough else null,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val note = when (d.state) { PlanEngine.DayState.MISSED -> "Missed"; PlanEngine.DayState.PARTLY -> d.note; else -> null }
        if (note != null) Text(note, fontFamily = InterFontFamily, fontSize = 12.sp, color = if (d.state == PlanEngine.DayState.MISSED) colors.wineText else colors.mutedText)
    }
    Box(Modifier.padding(horizontal = 28.dp).fillMaxWidth().height(1.dp).background(colors.rules))
}

@Composable
private fun PlanSwitchRow(title: String, sub: String, on: Boolean, onChange: (Boolean) -> Unit, tag: String) {
    val colors = QuranBaantoDesignSystem.colors
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Switch) { onChange(!on) }.padding(vertical = 2.dp).testTag(tag), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
            Text(sub, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
        }
        Switch(
            checked = on, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = colors.pine, checkedThumbColor = colors.onPine, uncheckedTrackColor = colors.rules, uncheckedBorderColor = colors.rules, uncheckedThumbColor = colors.background)
        )
    }
}

@Composable
private fun PlanChip(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Box(
        modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(50))
            .then(if (on) Modifier.background(colors.pine) else Modifier.border(1.dp, colors.rules, RoundedCornerShape(50)))
            .clickable(role = Role.RadioButton) { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = if (on) colors.onPine else colors.text, maxLines = 1) }
}

// ─────────────────────────────────────────────────────────────────────────────
// Fell behind
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatchUpSheet(plan: ReadingPlanEntity, behindDays: Int, onDone: (CatchUp, Boolean) -> Unit, onDismiss: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val default = CatchUp.of(plan.catchUpMode)
    var pick by remember { mutableStateOf(default) }
    var always by remember { mutableStateOf(false) }
    val kind = PlanEngine.kind(plan)
    val per = PlanEngine.perDay(plan)
    val missed = behindDays * per
    val unit = if (kind == Kind.REPEAT) (if (missed == 1) "recitation" else "recitations") else "pages"
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(colors.gold)) }
    ) {
        Column(Modifier.padding(horizontal = 26.dp).navigationBarsPadding().padding(bottom = 24.dp).testTag("catch_up_sheet"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (behindDays == 1) "You missed a day" else "You missed $behindDays days", fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = colors.text)
            Text(
                "$missed $unit are still waiting. You chose to ${defaultPhrase(default)}. Change it just this once?",
                fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText
            )
            listOf(
                CatchUp.SPREAD to ("Spread it out" to if (kind == Kind.REPEAT) "One extra a day until you're caught up" else "About ${per + kotlin.math.ceil(missed / 3.0).toInt()} pages a day for the next 3 days"),
                CatchUp.NEXT_DAY to ("Catch up today" to if (kind == Kind.REPEAT) "All $missed today, with today's" else "${per + missed} pages today, then back to $per"),
                CatchUp.MOVE_DATE to ("Move the end date" to if (kind == Kind.REPEAT) "Let the missed ones go" else "No extra work; finish $behindDays ${if (behindDays == 1) "day" else "days"} later")
            ).forEach { (mode, t) ->
                val on = pick == mode
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .border(if (on) 2.dp else 1.dp, if (on) colors.pineStrokes else colors.rules, RoundedCornerShape(18.dp))
                        .background(if (on) colors.pineText.copy(alpha = 0.05f) else Color.Transparent)
                        .clickable(role = Role.RadioButton) { pick = mode }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("catch_up_${mode.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(t.first, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text)
                        Text(t.second, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                    }
                    if (mode == default) Text("Your default", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = colors.pineText)
                }
            }
            if (pick != default && pick != CatchUp.MOVE_DATE) {
                Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Checkbox) { always = !always }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Checkbox(checked = always, onCheckedChange = { always = it }, colors = androidx.compose.material3.CheckboxDefaults.colors(checkedColor = colors.pine, checkmarkColor = colors.onPine))
                    Text("Use this from now on", fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.text)
                }
            }
            CalmPrimaryButton("Done", onClick = { onDone(pick, always && pick != default && pick != CatchUp.MOVE_DATE) }, modifier = Modifier.fillMaxWidth().testTag("catch_up_done"))
        }
    }
}

private fun defaultPhrase(c: CatchUp) = when (c) {
    CatchUp.SPREAD -> "spread catch-up over 3 days"
    CatchUp.NEXT_DAY -> "catch up the next day"
    CatchUp.MOVE_DATE -> "move the end date"
}

// ─────────────────────────────────────────────────────────────────────────────
// Test myself (no audio)
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun TestMyselfScreen(
    surahName: String,
    verses: List<Pair<Int, String>>,
    onFinish: (solid: Set<Int>, shaky: Set<Int>) -> Unit,
    onClose: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    var index by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    val solid = remember { mutableStateListOf<Int>() }
    val shaky = remember { mutableStateListOf<Int>() }
    val total = verses.size.coerceAtLeast(1)
    Box(Modifier.fillMaxSize().background(colors.background).testTag("test_myself")) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(bottom = 180.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                com.example.ui.components.CalmIconButton(description = "Close", onClick = onClose, draw = { c ->
                    val s = size.width; val w = 1.7.dp.toPx()
                    drawLine(c, Offset(s * .25f, s * .25f), Offset(s * .75f, s * .75f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .75f, s * .25f), Offset(s * .25f, s * .75f), w, StrokeCap.Round)
                })
                Text(
                    if (verses.isEmpty()) "Test myself" else "Test myself, $surahName ${verses.first().first} to ${verses.last().first}",
                    fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.mutedText, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(48.dp))
            }
            if (verses.isEmpty()) {
                Text("Memorise a few ayahs first; then you can test yourself on them here.", fontFamily = InterFontFamily, fontSize = 15.sp, color = colors.mutedText, modifier = Modifier.padding(28.dp))
                return@Column
            }
            Box(Modifier.padding(horizontal = 28.dp, vertical = 8.dp)) { ThinBar(index / total.toFloat(), colors.pineStrokes) }
            Text("${index + 1} of $total", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 28.dp))
            val (n, text) = verses[index.coerceAtMost(verses.lastIndex)]
            val words = text.split(' ').filter { it.isNotBlank() }
            val opening = words.take(2).joinToString(" ")
            val rest = words.drop(2).joinToString(" ")
            Text(if (revealed) "How was ayah $n?" else "Recite ayah $n, then reveal", fontFamily = FrauncesFontFamily, fontSize = 22.sp, color = colors.text, modifier = Modifier.padding(horizontal = 24.dp, vertical = 22.dp))
            Column(Modifier.padding(horizontal = 24.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.card).padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("It starts with", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                Text(opening, style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 26.sp, lineHeight = 50.sp, textDirection = TextDirection.Rtl), color = colors.text, modifier = Modifier.fillMaxWidth())
                if (rest.isNotBlank()) {
                    Text(
                        rest,
                        style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 26.sp, lineHeight = 50.sp, textDirection = TextDirection.Rtl),
                        color = colors.text,
                        modifier = Modifier.fillMaxWidth().then(if (revealed) Modifier else Modifier.blur(9.dp)).testTag("test_rest")
                    )
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.card).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (verses.isNotEmpty() && !revealed) {
                CalmPrimaryButton("Reveal", onClick = { revealed = true }, modifier = Modifier.fillMaxWidth().testTag("test_reveal"))
                Text("No audio, no microphone. Just you and your memory.", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else if (verses.isNotEmpty()) {
                val n = verses[index].first
                fun next(good: Boolean) {
                    if (good) solid.add(n) else shaky.add(n)
                    if (index >= verses.lastIndex) onFinish(solid.toSet(), shaky.toSet())
                    else { index++; revealed = false }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CalmPrimaryButton("Solid", onClick = { next(true) }, modifier = Modifier.weight(1f).testTag("test_solid"))
                    CalmOutlineButton("Shaky", onClick = { next(false) }, strong = true, height = 52.dp, modifier = Modifier.weight(1f).testTag("test_shaky"))
                }
                Text("Shaky ayahs come back in tomorrow's revision.", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// The week
// ─────────────────────────────────────────────────────────────────────────────

@Composable
fun WeeklyReviewScreen(week: PlanEngine.Week, summaries: List<Pair<ReadingPlanEntity, PlanEngine.Summary>>, goal: Int, onBack: () -> Unit, onOpenPlan: (Long) -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val paper = if (colors.isDark) Color(0xFF243A30) else Color(0xFFF0E2C6)
    val ink = if (colors.isDark) colors.text else Color(0xFF1B1B19)
    val sub = if (colors.isDark) colors.mutedText else Color(0xFF6E5E44)
    val max = (week.days.maxOfOrNull { it.second } ?: 1).coerceAtLeast(goal).coerceAtLeast(1)
    Column(
        Modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(bottom = 32.dp).testTag("weekly_review")
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
            com.example.ui.components.CalmIconButton(description = "Back", onClick = onBack, draw = { c ->
                val w = size.width; val sw = 1.7.dp.toPx()
                drawLine(c, Offset(w * .82f, w / 2), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .24f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .76f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
            })
        }
        Text("Your week", fontFamily = FrauncesFontFamily, fontSize = 32.sp, color = colors.text, modifier = Modifier.padding(horizontal = 28.dp))
        Text("${PlanEngine.shortDate(week.from)} to ${PlanEngine.shortDate(week.from.plusDays(6))}", fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 28.dp, vertical = 2.dp))
        Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(paper).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${week.daysRead} of 7 days. ${week.pages} ${if (week.pages == 1) "page" else "pages"}.", fontFamily = FrauncesFontFamily, fontSize = 26.sp, lineHeight = 31.sp, color = ink)
            Row(Modifier.fillMaxWidth().height(150.dp), verticalAlignment = Alignment.Bottom) {
                week.days.forEach { (d, p) ->
                    Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                        if (p > 0) Text("$p", fontFamily = InterFontFamily, fontSize = 11.sp, color = sub)
                        Spacer(Modifier.height(4.dp))
                        val h = if (p > 0) (100f * p / max).coerceAtLeast(6f).dp else 6.dp
                        Box(
                            Modifier.width(26.dp).height(h).clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 3.dp, bottomEnd = 3.dp))
                                .then(if (p > 0) Modifier.background(if (colors.isDark) colors.gold else colors.pine) else Modifier.border(1.5.dp, colors.wineText.copy(alpha = 0.7f), RoundedCornerShape(3.dp)))
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(d.dayOfWeek.name.take(1), fontFamily = InterFontFamily, fontSize = 12.sp, color = sub)
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(sub.copy(alpha = 0.25f)))
            Text(
                week.best?.let { "Best day ${it.first.dayOfWeek.name.lowercase().replaceFirstChar { c -> c.uppercase() }}, ${it.second} pages. Your goal is $goal a day." }
                    ?: "No reading this week yet. One page today starts again.",
                fontFamily = InterFontFamily, fontSize = 13.sp, color = sub
            )
        }
        if (summaries.isNotEmpty()) {
            Text("Plans this week", fontFamily = FrauncesFontFamily, fontSize = 20.sp, color = colors.text, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
            summaries.forEach { (plan, s) ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpenPlan(plan.id) }.padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlanTypeBadge(PlanEngine.kind(plan))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(planDisplayTitle(plan), fontFamily = FrauncesFontFamily, fontSize = 17.sp, color = colors.text, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            PlanStatusChip(s.status)
                        }
                        Text(s.progressLine, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                        ThinBar(s.fraction, if (s.status is Status.Behind) colors.wineText else colors.pineStrokes)
                    }
                }
            }
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// New plan, in three steps
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewPlanWizard(
    initialKind: Kind?,
    currentPage: Int,
    onCreate: (PlanSpec) -> Unit,
    onBack: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val today = remember { LocalDate.now() }
    var step by remember { mutableIntStateOf(if (initialKind != null) 2 else 1) }
    var kind by remember { mutableStateOf(initialKind ?: Kind.FINISH) }
    // Page plans
    var byDate by remember { mutableStateOf(false) }
    var pagesPerDay by remember { mutableIntStateOf(5) }
    var finishBy by remember { mutableStateOf(today.plusDays(60)) }
    var fromStopped by remember { mutableStateOf(false) }
    var daysOff by remember { mutableStateOf(setOf<DayOfWeek>()) }
    var juzFrom by remember { mutableIntStateOf(30) }
    var juzTo by remember { mutableIntStateOf(30) }
    // Surah plans
    var query by remember { mutableStateOf("") }
    var surah by remember { mutableStateOf<Int?>(null) }
    var ayahsPerDay by remember { mutableIntStateOf(3) }
    var repeatDays by remember { mutableStateOf(setOf(DayOfWeek.FRIDAY)) }
    // Keeping on track
    var catchUp by remember { mutableStateOf(CatchUp.SPREAD) }
    var dailyReminder by remember { mutableStateOf(true) }
    var reminderMinutes by remember { mutableIntStateOf(360) }
    var nightReminder by remember { mutableStateOf(true) }
    var pickDate by remember { mutableStateOf(false) }

    val startPage = when (kind) {
        Kind.RANGE -> QuranPageMapper.getStartingPageForPara(juzFrom.coerceAtMost(juzTo))
        else -> if (fromStopped) currentPage.coerceIn(1, 604) else 1
    }
    val endPage = if (kind == Kind.RANGE) (if (juzTo.coerceAtLeast(juzFrom) >= 30) 604 else QuranPageMapper.getStartingPageForPara(juzTo.coerceAtLeast(juzFrom) + 1) - 1) else 604
    val totalPages = (endPage - startPage + 1).coerceAtLeast(1)
    val effectivePerDay = if (byDate) PlanEngine.pagesFor(finishBy, totalPages, today, daysOff) else pagesPerDay
    val finish = if (byDate) finishBy else PlanEngine.finishFor(pagesPerDay, totalPages, today, daysOff)
    val surahInfo = surah?.let { SurahCatalog.getSurahInfo(it) }
    val title = when (kind) {
        Kind.FINISH -> "Finish the Quran"
        Kind.RANGE -> if (juzFrom == juzTo) "Juz $juzFrom" else "Juz ${minOf(juzFrom, juzTo)} to ${maxOf(juzFrom, juzTo)}"
        Kind.MEMORISE -> "Memorise ${surahInfo?.transliteration ?: ""}"
        Kind.REPEAT -> {
            val n = surahInfo?.transliteration ?: ""
            when {
                repeatDays.size == 7 -> "$n every night"
                repeatDays.size == 1 -> "$n on ${repeatDays.first().name.lowercase().replaceFirstChar { it.uppercase() }}s"
                else -> "$n, ${repeatDays.sortedBy { it.value }.joinToString(" ") { it.name.take(3).lowercase().replaceFirstChar { c -> c.uppercase() } }}"
            }
        }
    }
    val canNext = when (step) {
        2 -> when (kind) { Kind.MEMORISE -> surah != null; Kind.REPEAT -> surah != null && repeatDays.isNotEmpty(); else -> true }
        else -> true
    }
    val summary = when (kind) {
        Kind.FINISH, Kind.RANGE -> "$title. $effectivePerDay ${if (effectivePerDay == 1) "page" else "pages"} a day, finish ${PlanEngine.shortDate(finish)}"
        Kind.MEMORISE -> "$title. $ayahsPerDay ayahs a day"
        Kind.REPEAT -> title
    }
    fun create() = onCreate(
        PlanSpec(
            kind = kind, title = title.trim(),
            pagesPerDay = if (byDate) null else pagesPerDay, byDate = if (byDate) finishBy else null,
            startPage = startPage, endPage = endPage, surah = surah, ayahsPerDay = ayahsPerDay,
            repeatDaysMask = PlanEngine.daysToMask(repeatDays), daysOffMask = PlanEngine.daysToMask(daysOff),
            catchUp = catchUp, dailyReminder = dailyReminder, reminderMinutes = reminderMinutes, nightReminder = nightReminder
        )
    )

    if (pickDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = finishBy.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { finishBy = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().coerceAtLeast(today.plusDays(1)) }
                    pickDate = false
                }) { Text("Done", color = colors.pineText) }
            },
            dismissButton = { TextButton(onClick = { pickDate = false }) { Text("Cancel", color = colors.text) } }
        ) { DatePicker(state = state) }
    }

    androidx.activity.compose.BackHandler { if (step > 1 && !(step == 2 && initialKind != null)) step-- else onBack() }

    Box(Modifier.fillMaxSize().background(colors.background).testTag("new_plan")) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                com.example.ui.components.CalmIconButton(description = "Back", onClick = { if (step > 1 && !(step == 2 && initialKind != null)) step-- else onBack() }, draw = { c ->
                    val w = size.width; val sw = 1.7.dp.toPx()
                    drawLine(c, Offset(w * .82f, w / 2), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * .45f, w * .24f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * .45f, w * .76f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                })
                Row(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i < step) colors.pineStrokes else colors.rules)) }
                }
                Text("$step of 3", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(end = 16.dp))
            }
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    if (targetState > initialState) (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                    else (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                },
                label = "wizard",
                modifier = Modifier.weight(1f)
            ) { st ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 120.dp)) {
                    when (st) {
                        1 -> {
                            WizardTitle("What would you like to do?")
                            listOf(
                                Kind.FINISH to ("Finish the Quran" to "A few pages a day, or by a date"),
                                Kind.MEMORISE to ("Memorise a surah" to "A few ayahs a day, with revision"),
                                Kind.REPEAT to ("Repeat a surah" to "Any surah, on the days you pick"),
                                Kind.RANGE to ("Read a juz or a part" to "Say Juz 30 this month")
                            ).forEach { (k, t) ->
                                val on = kind == k
                                Row(
                                    Modifier
                                        .padding(horizontal = 16.dp, vertical = 5.dp)
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .border(if (on) 2.dp else 1.dp, if (on) colors.pineStrokes else colors.rules, RoundedCornerShape(20.dp))
                                        .background(if (on) colors.pineText.copy(alpha = 0.05f) else Color.Transparent)
                                        .clickable(role = Role.RadioButton) { kind = k }
                                        .padding(horizontal = 18.dp, vertical = 16.dp)
                                        .testTag("wizard_kind_${k.name.lowercase()}"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PlanTypeBadge(k, 44.dp)
                                    Spacer(Modifier.width(14.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(t.first, fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text)
                                        Text(t.second, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                                    }
                                }
                            }
                        }
                        2 -> when (kind) {
                            Kind.FINISH, Kind.RANGE -> {
                                WizardTitle(if (kind == Kind.RANGE) "Which part, and how?" else "How would you like to plan it?")
                                if (kind == Kind.RANGE) {
                                    Row(Modifier.padding(horizontal = 28.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                        Stepper("From juz", juzFrom, 1, 30, { juzFrom = it; if (juzTo < it) juzTo = it }, Modifier.weight(1f))
                                        Stepper("To juz", juzTo, 1, 30, { juzTo = it; if (juzFrom > it) juzFrom = it }, Modifier.weight(1f))
                                    }
                                }
                                com.example.ui.quran.CalmSegmented(listOf("Pages a day", "By a date"), if (byDate) 1 else 0, { byDate = it == 1 }, Modifier.padding(horizontal = 28.dp, vertical = 8.dp), tags = listOf("wizard_pages_a_day", "wizard_by_date"))
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.card).padding(vertical = 22.dp, horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    if (!byDate) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                                            RoundStep("−", "Fewer pages", false) { pagesPerDay = (pagesPerDay - 1).coerceAtLeast(1) }
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Text("$pagesPerDay", fontFamily = FrauncesFontFamily, fontSize = 56.sp, lineHeight = 58.sp, color = colors.text, modifier = Modifier.testTag("wizard_pages_value"))
                                                Text(if (pagesPerDay == 1) "page a day" else "pages a day", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                                            }
                                            RoundStep("+", "More pages", true) { pagesPerDay = (pagesPerDay + 1).coerceAtMost(60) }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(1, 2, 5, 10, 20).forEach { n -> PlanChip("$n", n == pagesPerDay) { pagesPerDay = n } } }
                                    } else {
                                        Text("Finish by", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                                        val presets = listOf("30 days" to today.plusDays(30), "60 days" to today.plusDays(60), "3 months" to today.plusMonths(3), "A year" to today.plusYears(1))
                                        FlowRowCompat { presets.forEach { (l, d) -> PlanChip(l, finishBy == d) { finishBy = d } }; PlanChip(if (presets.none { it.second == finishBy }) PlanEngine.shortDate(finishBy) else "Pick a date", presets.none { it.second == finishBy }) { pickDate = true } }
                                        Text("$effectivePerDay", fontFamily = FrauncesFontFamily, fontSize = 56.sp, lineHeight = 58.sp, color = colors.text)
                                        Text("pages a day", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text)
                                    }
                                    Text(
                                        buildAnnotatedString {
                                            append("About ${PlanEngine.minutesFor(effectivePerDay)} minutes a day. You'd finish around ")
                                            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.text)) { append(PlanEngine.longDate(finish)) }
                                        },
                                        fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, textAlign = TextAlign.Center
                                    )
                                }
                                if (kind == Kind.FINISH && currentPage > 1) {
                                    WizardLabel("Start from")
                                    com.example.ui.quran.CalmSegmented(listOf("The beginning", "Where I stopped (p. $currentPage)"), if (fromStopped) 1 else 0, { fromStopped = it == 1 }, Modifier.padding(horizontal = 28.dp))
                                }
                                WizardLabel("Days off")
                                DayPicker(daysOff, { d -> daysOff = if (d in daysOff) daysOff - d else daysOff + d }, offStyle = true)
                                Text("Optional. Days off get no new pages; the daily amount adjusts.", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp))
                            }
                            Kind.MEMORISE, Kind.REPEAT -> {
                                WizardTitle(if (kind == Kind.MEMORISE) "Memorise which surah?" else "Repeat which surah?")
                                com.example.ui.quran.CalmField(query, { query = it }, "Search, e.g. ya or 67", KeyboardType.Text, ImeAction.Search, {}, Modifier.padding(horizontal = 24.dp).fillMaxWidth().testTag("wizard_search"))
                                val results = remember(query) {
                                    if (query.isBlank()) listOf(67, 36, 18, 56, 55, 112).map { SurahCatalog.getSurahInfo(it) } else SurahSearch.search(query).take(5)
                                }
                                Column(Modifier.padding(horizontal = 28.dp)) {
                                    results.forEach { si ->
                                        val on = si.number == surah
                                        Row(Modifier.fillMaxWidth().clickable { surah = si.number }.padding(vertical = 11.dp).testTag("wizard_surah_${si.number}"), verticalAlignment = Alignment.CenterVertically) {
                                            Box(Modifier.size(32.dp).clip(CircleShape).then(if (on) Modifier.background(colors.pine) else Modifier.border(1.dp, colors.gold, CircleShape)), contentAlignment = Alignment.Center) {
                                                Text("${si.number}", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = if (on) colors.onPine else colors.text)
                                            }
                                            Spacer(Modifier.width(12.dp))
                                            Text(si.transliteration, fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = colors.text, modifier = Modifier.weight(1f))
                                            Text("${si.versesCount} ayahs", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                                        }
                                        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.rules))
                                    }
                                }
                                if (kind == Kind.MEMORISE) {
                                    WizardLabel("New ayahs a day")
                                    Row(Modifier.padding(horizontal = 28.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(2, 3, 5, 10).forEach { n -> PlanChip("$n", n == ayahsPerDay) { ayahsPerDay = n } } }
                                    if (surahInfo != null) {
                                        val days = kotlin.math.ceil(surahInfo.versesCount / ayahsPerDay.toDouble()).toInt()
                                        Column(Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(16.dp)) {
                                            Text("${surahInfo.transliteration} in about $days days", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text)
                                            Text("Each day also revises the day before. Test yourself any time.", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                                        }
                                    }
                                } else {
                                    WizardLabel("Quick picks")
                                    FlowRowCompat(Modifier.padding(horizontal = 28.dp)) {
                                        listOf(
                                            "Al-Kahf, Fridays" to (18 to setOf(DayOfWeek.FRIDAY)),
                                            "Al-Mulk, every night" to (67 to DayOfWeek.entries.toSet()),
                                            "Yasin, Fridays" to (36 to setOf(DayOfWeek.FRIDAY)),
                                            "Al-Waqi'ah, every night" to (56 to DayOfWeek.entries.toSet())
                                        ).forEach { (l, v) -> PlanChip(l, surah == v.first && repeatDays == v.second) { surah = v.first; repeatDays = v.second } }
                                    }
                                    WizardLabel("Which days? Tap to choose")
                                    DayPicker(repeatDays, { d -> repeatDays = if (d in repeatDays) repeatDays - d else repeatDays + d })
                                    Row(Modifier.padding(horizontal = 24.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        PlanChip(if (repeatDays.size == 7) "✓ All 7 days" else "All 7 days", repeatDays.size == 7, Modifier.testTag("wizard_all_days")) {
                                            repeatDays = if (repeatDays.size == 7) setOf(DayOfWeek.FRIDAY) else DayOfWeek.entries.toSet()
                                        }
                                    }
                                }
                            }
                        }
                        else -> {
                            WizardTitle("Keeping you on track")
                            if (kind == Kind.MEMORISE) {
                                Text(
                                    "Memorising waits for you: if you need another day, your finish simply moves.",
                                    fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp)
                                )
                            } else {
                                WizardLabel("If I miss a day")
                                Column(Modifier.padding(horizontal = 28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        CatchUp.SPREAD to ("Spread it out" to "A little extra over the next 3 days"),
                                        CatchUp.NEXT_DAY to ("Catch up the next day" to "The missed portion, all at once"),
                                        CatchUp.MOVE_DATE to ("Move the end date" to if (kind == Kind.REPEAT) "Let a missed one go" else "No extra work; finish later")
                                    ).forEach { (m, t) ->
                                        val on = catchUp == m
                                        Row(
                                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                                .border(if (on) 2.dp else 1.dp, if (on) colors.pineStrokes else colors.rules, RoundedCornerShape(16.dp))
                                                .clickable(role = Role.RadioButton) { catchUp = m }
                                                .padding(horizontal = 14.dp, vertical = 12.dp)
                                                .testTag("wizard_catch_${m.name.lowercase()}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(Modifier.size(20.dp).clip(CircleShape).border(if (on) 6.dp else 1.5.dp, if (on) colors.pineStrokes else colors.rules, CircleShape))
                                            Spacer(Modifier.width(12.dp))
                                            Column {
                                                Text(t.first, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = colors.text)
                                                Text(t.second, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                                            }
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(14.dp))
                            Column(Modifier.padding(horizontal = 28.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                PlanSwitchRow("Daily reminder", timeLabel(reminderMinutes), dailyReminder, { dailyReminder = it }, "wizard_daily_reminder")
                                if (dailyReminder) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(360, 540, 780, 1200).forEach { m -> PlanChip(timeLabel(m, true), m == reminderMinutes) { reminderMinutes = m } } }
                                }
                                PlanSwitchRow("Night reminder", "9:30 pm, only if today isn't done", nightReminder, { nightReminder = it }, "wizard_night_reminder")
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.background).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (step == 3) Text(summary, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().testTag("wizard_summary"))
            CalmPrimaryButton(
                if (step == 3) "Start plan" else "Next",
                onClick = { if (step == 3) create() else step++ },
                enabled = canNext,
                modifier = Modifier.fillMaxWidth().testTag(if (step == 3) "wizard_start" else "wizard_next")
            )
        }
    }
}

@Composable
private fun WizardTitle(text: String) {
    val colors = QuranBaantoDesignSystem.colors
    Text(text, fontFamily = FrauncesFontFamily, fontSize = 30.sp, lineHeight = 36.sp, color = colors.text, modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 12.dp, bottom = 14.dp))
}

@Composable
private fun WizardLabel(text: String) {
    val colors = QuranBaantoDesignSystem.colors
    Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.text, modifier = Modifier.padding(start = 28.dp, end = 28.dp, top = 18.dp, bottom = 10.dp))
}

@Composable
private fun RoundStep(label: String, description: String, filled: Boolean, onClick: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Box(
        Modifier.size(52.dp).clip(CircleShape)
            .then(if (filled) Modifier.background(colors.pine) else Modifier.border(1.5.dp, colors.pineStrokes, CircleShape))
            .clickable(role = Role.Button, onClickLabel = description) { onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) { Text(label, fontFamily = InterFontFamily, fontSize = 24.sp, color = if (filled) colors.onPine else colors.pineStrokes) }
}

@Composable
private fun Stepper(label: String, value: Int, min: Int, max: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("−", fontSize = 22.sp, color = colors.pineText, modifier = Modifier.clip(CircleShape).clickable { onChange((value - 1).coerceAtLeast(min)) }.padding(horizontal = 12.dp, vertical = 4.dp))
            Text("$value", fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = colors.text, textAlign = TextAlign.Center, modifier = Modifier.width(44.dp))
            Text("+", fontSize = 22.sp, color = colors.pineText, modifier = Modifier.clip(CircleShape).clickable { onChange((value + 1).coerceAtMost(max)) }.padding(horizontal = 12.dp, vertical = 4.dp))
        }
    }
}

@Composable
private fun DayPicker(selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit, offStyle: Boolean = false) {
    val colors = QuranBaantoDesignSystem.colors
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val on = d in selected
            Box(
                Modifier.size(40.dp).clip(CircleShape)
                    .then(
                        when {
                            on && offStyle -> Modifier.background(colors.card)
                            on -> Modifier.background(colors.pine)
                            else -> Modifier.border(1.dp, colors.rules, CircleShape)
                        }
                    )
                    .clickable(role = Role.Checkbox, onClickLabel = d.name.lowercase()) { onToggle(d) }
                    .testTag("day_${d.name.lowercase()}"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    d.name.take(1), fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
                    color = when { on && offStyle -> colors.mutedText; on -> colors.onPine; else -> colors.text },
                    textDecoration = if (on && offStyle) TextDecoration.LineThrough else null
                )
            }
        }
    }
}

/** Chips that wrap onto the next line. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FlowRowCompat(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}
