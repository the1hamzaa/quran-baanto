package com.example.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.DistributionType
import com.example.ui.components.ArchProgress
import com.example.ui.components.BubbleChain
import com.example.ui.components.DayBubbleItem
import com.example.ui.components.DayBubbleStatus
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.ui.viewmodel.DistributionViewModel
import com.example.ui.viewmodel.QuranViewModel
import com.example.ui.viewmodel.StreakViewModel
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * EXACT HOME SCREEN IMPLEMENTATION
 * Matches the target design screenshots precisely with zero text wrapping and silky smooth performance.
 *
 * - Hero: Displays exact "Page 38" (or "Page 1" for new users), "Al-Baqarah · Juz 2",
 *   Arabic "البَقَرَة" in pine, and "Resume reading →" in wine. No text wrapping.
 * - Today's Progress: Real pages read today (defaults to 0, 0/10 with empty arch fill).
 * - This Week: Dynamic 7-day streak bubbles (clean empty state for new users).
 * - Your Circles: Real distribution circle or clean empty state without awkward wrapping.
 * - Bottom Navigation: Bold active tab with 44x22dp rising gold semicircle.
 */
@Composable
fun HomeScreen(
    distributionViewModel: DistributionViewModel,
    quranViewModel: QuranViewModel? = null,
    streakViewModel: StreakViewModel? = null,
    onNavigateToStreaks: () -> Unit,
    onCreateNewDistribution: (DistributionType) -> Unit = {},
    onOpenDistributionDetail: (Long) -> Unit = {},
    onOpenParaReader: (Int, Int?, Int?) -> Unit = { _, _, _ -> },
    onOpenSurahReader: (Int, Int?) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    onSeeAllRooms: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors

    // Live state
    val lastBookmark by quranViewModel?.lastReadBookmark?.collectAsState()
        ?: remember { androidx.compose.runtime.mutableStateOf(null) }
    val todayLog by streakViewModel?.todayLog?.collectAsState()
        ?: remember { androidx.compose.runtime.mutableStateOf(null) }
    val streak by streakViewModel?.streakState?.collectAsState()
        ?: remember { androidx.compose.runtime.mutableStateOf(null) }
    val recentLogs by streakViewModel?.recentLogsState?.collectAsState()
        ?: remember { androidx.compose.runtime.mutableStateOf(emptyList()) }
    val distributions by distributionViewModel.distributions.collectAsState()
    val participantsByDistribution by distributionViewModel.participantsByDistribution.collectAsState()

    val activePlans by streakViewModel?.activePlansState?.collectAsState()
        ?: remember { androidx.compose.runtime.mutableStateOf(emptyList()) }
    val activeFinishPlan = activePlans.firstOrNull {
        it.planType == com.example.data.db.PlanType.FINISH_QURAN ||
            it.planType == com.example.data.db.PlanType.PARA_RANGE_TARGET
    }

    // 1. Pages read today (exact distinct Madinah Mushaf pages read today, synced with Reader, Plans & Circles)
    val pagesReadToday = todayLog?.pagesReadCount ?: 0
    val pagesGoal = (activeFinishPlan?.dailyTargetPages ?: todayLog?.targetPagesCount ?: 10).coerceAtLeast(1)
    val progress = (pagesReadToday.toFloat() / pagesGoal.toFloat()).coerceIn(0f, 1f)

    // 2. Hero Section: Exactly matching screenshot format (Page X, Surah · Juz Y, Arabic)
    val hasBookmark = lastBookmark != null
    val profileName by distributionViewModel.userProfileName.collectAsState()
    val firstName = profileName.trim().substringBefore(' ')
    val headerKicker = if (firstName.isNotBlank()) "Assalamu alaikum, $firstName" else "Assalamu alaikum"
    val bookmarkPage = if (hasBookmark) {
        com.example.data.quran.QuranPageMapper.getPageForAyah(
            lastBookmark!!.surahNumber,
            lastBookmark!!.ayahNumber,
            lastBookmark!!.id
        )
    } else 1
    val heroTitle = "Page $bookmarkPage"
    val heroSubtitle = if (hasBookmark) {
        val juz = com.example.data.quran.QuranPageMapper.getJuzForPage(bookmarkPage)
        "${lastBookmark!!.title}, Juz $juz"
    } else {
        "Al-Fatihah, Juz 1"
    }
    val heroArabic = if (hasBookmark && lastBookmark!!.arabicTitle.isNotBlank()) {
        lastBookmark!!.arabicTitle
    } else {
        "الفَاتِحَة"
    }
    val resumeActionText = if (hasBookmark) "Continue reading" else "Start reading"
    val heroSubtitleShort = if (hasBookmark) "${lastBookmark!!.title}, page $bookmarkPage" else "Al-Fatihah, page 1"

    // 3. This Week: 7 Overlapping Bubbles with day-of-week letters
    // - Days prior to today: Wine if user read, Grey if missed
    // - Today: Gold outline (pine if read today)
    // - Future days: Faint soft neutral
    val weekBubbleStates = remember(streak, recentLogs, todayLog) {
        com.example.ui.components.weekDayItems(streak, recentLogs, todayLog)
    }

    val hasReadToday = pagesReadToday > 0 || todayLog?.hasMetGoal == true
    val isOptedIn = streak?.isOptedIn == true
    val streakDays = streak?.currentStreakDays ?: 0
    val freezes = streak?.availableFreezeShields ?: 0
    val todayLine = remember { com.example.util.HijriDateUtils.todayLine() }
    val greetingName = if (firstName.isNotBlank()) "Assalamu alaikum,\n$firstName" else "Assalamu alaikum"
    val openReading = {
        if (hasBookmark) {
            onOpenSurahReader(lastBookmark!!.surahNumber, lastBookmark!!.ayahNumber)
        } else {
            onOpenSurahReader(1, 1)
        }
    }

    val clockEvening = rememberIsEvening()
    val evening = clockEvening || colors.isDark
    val subline = when {
        !isOptedIn -> null
        streakDays > 0 -> "$streakDays-day streak. $heroSubtitleShort"
        else -> heroSubtitleShort
    }
    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(androidx.compose.foundation.rememberScrollState())
            .padding(bottom = 20.dp)
    ) {
        HomeSkyBand(
            evening = evening,
            dateLine = if (clockEvening) "After Maghrib" else todayLine,
            greeting = if (clockEvening) {
                if (firstName.isNotBlank()) "Good evening, $firstName" else "Good evening"
            } else {
                if (firstName.isNotBlank()) "Assalamu alaikum, $firstName" else "Assalamu alaikum"
            },
            pagesRead = pagesReadToday,
            goal = pagesGoal,
            subline = subline,
            startStreak = if (!isOptedIn) onNavigateToStreaks else null,
            onSettings = onOpenSettings,
            onProfile = onOpenProfile,
            profileName = profileName,
            longest = maxOf(streak?.longestStreakDays ?: 0, streak?.currentStreakDays ?: 0)
        )
        val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
        val homeButtons: @Composable (Modifier, Modifier) -> Unit = { m1, m2 ->
            com.example.ui.components.CalmPrimaryButton(
                text = resumeActionText,
                onClick = openReading,
                height = 50.dp,
                modifier = m1.testTag("resume_reading_link")
            )
            com.example.ui.components.CalmOutlineButton(
                text = "Today's plan",
                onClick = onNavigateToStreaks,
                strong = true,
                height = 50.dp,
                modifier = m2.testTag("home_todays_plan")
            )
        }
        if (bigText) {
            Column(
                Modifier.fillMaxWidth().offset(y = (-14).dp).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) { homeButtons(Modifier.fillMaxWidth(), Modifier.fillMaxWidth()) }
        } else {
            Row(
                Modifier.fillMaxWidth().offset(y = (-14).dp).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) { homeButtons(Modifier.weight(1.4f), Modifier.weight(1f)) }
        }
        HomeRoomRings(
            rooms = distributions,
            participantsByDistribution = participantsByDistribution,
            onOpenRoom = onOpenDistributionDetail,
            onSeeAll = onSeeAllRooms,
            onStartRoom = { onCreateNewDistribution(DistributionType.KHATM) }
        )
        HomeWeekRow(weekBubbleStates, streakDays, isOptedIn)
    }
}

/** Evening on the Home arch: 6:30 pm to 5 am, checked every minute. */
@Composable
private fun rememberIsEvening(): Boolean {
    val evening by androidx.compose.runtime.produceState(initialValue = isEveningNow()) {
        while (true) {
            value = isEveningNow()
            kotlinx.coroutines.delay(60_000)
        }
    }
    return evening
}

private fun isEveningNow(): Boolean {
    val now = java.time.LocalTime.now()
    return now >= java.time.LocalTime.of(18, 30) || now < java.time.LocalTime.of(5, 0)
}


/**
 * Home (4.2): a full-width sky. Sand with the sun by day; deep green with a crescent and stars
 * after Maghrib and in dark mode. Today's pages sit large on the sky; hills meet the page below.
 */
@Composable
private fun HomeSkyBand(
    evening: Boolean,
    dateLine: String,
    greeting: String,
    pagesRead: Int,
    goal: Int,
    subline: String?,
    startStreak: (() -> Unit)?,
    onSettings: () -> Unit,
    onProfile: (() -> Unit)? = null,
    profileName: String = "",
    longest: Int = 0
) {
    val colors = QuranBaantoDesignSystem.colors
    val tx = if (evening) Color(0xFFF1EBDD) else colors.text
    val mu = if (evening) Color(0xBFF1EBDD) else colors.mutedText
    val skyTop = if (evening) Color(0xFF24453D) else Color(0xFFEADFCB)
    val skyBottom = if (evening) Color(0xFF1F3D36) else colors.background
    val hillBack = if (evening) Color(0xFF17302A) else Color(0xFFE3D5BA)
    val page = colors.background
    val motion = com.example.ui.components.rememberMotionEnabled()
    val shown by androidx.compose.animation.core.animateIntAsState(
        pagesRead, if (motion) androidx.compose.animation.core.tween(700) else androidx.compose.animation.core.snap(), label = "pages"
    )
    Box(
        Modifier
            .fillMaxWidth()
            .background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(skyTop, skyBottom)))
            .testTag("home_sky")
    ) {
        androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
            val w = size.width; val h = size.height
            if (evening) {
                val cr = 15.dp.toPx(); val cx = w - 70.dp.toPx(); val cy = h - 92.dp.toPx()
                drawCircle(Color(0xFFE2C891), cr, androidx.compose.ui.geometry.Offset(cx, cy))
                drawCircle(skyBottom, cr, androidx.compose.ui.geometry.Offset(cx + cr * 0.55f, cy - cr * 0.3f))
                listOf(0.15f to 0.22f, 0.36f to 0.12f, 0.6f to 0.28f, 0.85f to 0.42f, 0.25f to 0.5f, 0.72f to 0.08f).forEach { (fx, fy) ->
                    drawCircle(Color(0xFFE2C891).copy(alpha = 0.7f), 1.2.dp.toPx(), androidx.compose.ui.geometry.Offset(w * fx, h * fy))
                }
            } else {
                drawCircle(Color(0xFFE9CF9C), 35.dp.toPx(), androidx.compose.ui.geometry.Offset(w - 70.dp.toPx(), h - 62.dp.toPx()))
            }
            val back = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h - 20.dp.toPx())
                quadraticBezierTo(w * 0.15f, h - 50.dp.toPx(), w * 0.31f, h - 30.dp.toPx())
                quadraticBezierTo(w * 0.48f, h - 12.dp.toPx(), w * 0.64f, h - 40.dp.toPx())
                quadraticBezierTo(w * 0.82f, h - 58.dp.toPx(), w, h - 26.dp.toPx())
                lineTo(w, h); lineTo(0f, h); close()
            }
            drawPath(back, hillBack)
            val front = androidx.compose.ui.graphics.Path().apply {
                moveTo(0f, h - 10.dp.toPx())
                quadraticBezierTo(w * 0.23f, h - 30.dp.toPx(), w * 0.49f, h - 14.dp.toPx())
                quadraticBezierTo(w * 0.75f, h, w, h - 16.dp.toPx())
                lineTo(w, h); lineTo(0f, h); close()
            }
            drawPath(front, page)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(start = 28.dp, end = 24.dp, top = 22.dp, bottom = 92.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(dateLine, fontFamily = InterFontFamily, fontSize = 13.sp, color = mu)
                    Spacer(Modifier.height(4.dp))
                    Text(greeting, fontFamily = FrauncesFontFamily, fontSize = 23.sp, lineHeight = 28.sp, color = tx, modifier = Modifier.testTag("home_greeting"))
                }
                Spacer(Modifier.width(12.dp))
                // 4.2: your initial (with your latest tile) opens your profile; Settings live there.
                if (onProfile != null) com.example.ui.profile.ProfileButton(profileName, longest, onProfile)
                else Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .border(1.dp, colors.gold, CircleShape)
                        .clickable(role = Role.Button, onClickLabel = "Settings") { onSettings() }
                        .semantics { contentDescription = "Settings" }
                        .testTag("home_settings_button"),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.foundation.Canvas(Modifier.size(22.dp)) { com.example.ui.components.CalmIcons.gear(this, tx) }
                }
            }
            Spacer(Modifier.height(26.dp))
            Text("Today", fontFamily = InterFontFamily, fontSize = 13.sp, color = mu)
            FitOneLineText(
                text = "$shown of $goal pages",
                style = androidx.compose.ui.text.TextStyle(fontFamily = FrauncesFontFamily, color = tx),
                maxSize = 44.sp,
                minSize = 26.sp
            )
            if (startStreak != null) {
                val t = androidx.compose.ui.text.buildAnnotatedString {
                    append("Read a page a day to build a streak. ")
                    withStyle(androidx.compose.ui.text.SpanStyle(color = if (evening) Color(0xFFE2C891) else colors.pineText, fontWeight = FontWeight.SemiBold)) { append("Start a streak") }
                }
                Text(
                    t, fontFamily = InterFontFamily, fontSize = 13.sp, lineHeight = 19.sp, color = mu,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .clickable(role = Role.Button) { startStreak() }
                        .padding(vertical = 4.dp)
                        .testTag("start_streak_cta")
                )
            } else if (subline != null) {
                Text(subline, fontFamily = InterFontFamily, fontSize = 13.sp, color = mu, modifier = Modifier.padding(top = 2.dp).testTag("home_streak_line"))
            }
        }
    }
}

/** Your rooms as rings: 30 beads for a khatm (your open para in red), a filling ring for an amal. */
@Composable
private fun HomeRoomRings(
    rooms: List<com.example.data.db.DistributionEntity>,
    participantsByDistribution: Map<Long, List<com.example.data.db.ParticipantEntity>>,
    onOpenRoom: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onStartRoom: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    Column(Modifier.fillMaxWidth().padding(top = 4.dp).testTag("home_rooms_card")) {
        Row(Modifier.padding(horizontal = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Your rooms", fontFamily = FrauncesFontFamily, fontSize = 20.sp, color = colors.text, modifier = Modifier.weight(1f))
            if (rooms.isNotEmpty()) {
                Text(
                    "See all", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
                    modifier = Modifier.clickable(role = Role.Button) { onSeeAll() }.padding(vertical = 12.dp, horizontal = 4.dp).testTag("home_see_all_rooms")
                )
            }
        }
        if (rooms.isEmpty()) {
            Text(
                "No rooms yet. Start one for your family, or join with a code.",
                fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(androidx.compose.foundation.rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rooms.forEach { room ->
                val ps = participantsByDistribution[room.id].orEmpty()
                RoomRing(room, ps) { onOpenRoom(room.id) }
            }
            AddRing("New room", if (rooms.isEmpty()) "Start one" else "or join", Modifier.testTag("home_start_room"), onStartRoom)
            if (rooms.isEmpty()) AddRing("Join", "With a code", Modifier.testTag("home_join_room"), onSeeAll)
        }
    }
}

@Composable
private fun RoomRing(
    room: com.example.data.db.DistributionEntity,
    participants: List<com.example.data.db.ParticipantEntity>,
    onClick: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val off = if (colors.isDark) Color(0x73C9A86F) else Color(0xFFD8CBB2)
    val mine = participants.filter { it.ownedByMe && !it.isCompleted }.mapNotNull { it.specificParaNumber }.toSet()
    val (centre, line, done) = when (room.type) {
        DistributionType.KHATM -> {
            val d = com.example.domain.MonthGate.currentProgress(room, participants).doneParas
            Triple("${d.size}", "of 30", d.map { it - 1 }.toSet())
        }
        DistributionType.ONE_TIME_KHATM -> {
            val d = participants.filter { it.isCompleted }.mapNotNull { it.specificParaNumber }
            Triple("${d.size}", "of 30", d.map { it - 1 }.toSet())
        }
        DistributionType.AMAL -> {
            val n = participants.sumOf { if (it.isCompleted) it.allocatedCount else it.completedCount }
            val pct = if (room.totalTarget > 0) (100 * n / room.totalTarget) else 0
            Triple("$pct%", "recited", emptySet())
        }
    }
    val state = when {
        mine.isNotEmpty() -> "Your para ${mine.min()}"
        room.type == DistributionType.AMAL -> homeProgressLine(room, participants).substringBefore(" of")
        done.size == 30 -> "Complete"
        else -> "${30 - done.size} to go"
    }
    Column(
        Modifier
            .width(100.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = "Open ${room.name}") { onClick() }
            .padding(vertical = 4.dp)
            .testTag("home_room_${room.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val c = center; val r = size.minDimension / 2f - 7.dp.toPx()
                if (room.type == DistributionType.AMAL) {
                    val n = participants.sumOf { if (it.isCompleted) it.allocatedCount else it.completedCount }
                    val f = if (room.totalTarget > 0) (n.toFloat() / room.totalTarget).coerceIn(0f, 1f) else 0f
                    drawCircle(off, r, c, style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
                    drawArc(colors.pineStrokes, -90f, 360f * f, false, androidx.compose.ui.geometry.Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                } else {
                    for (i in 0 until 30) {
                        val a = -Math.PI / 2 + 2 * Math.PI * i / 30
                        val pos = androidx.compose.ui.geometry.Offset(c.x + r * kotlin.math.cos(a).toFloat(), c.y + r * kotlin.math.sin(a).toFloat())
                        val isMine = (i + 1) in mine
                        drawCircle(
                            when { isMine -> colors.wineText; i in done -> colors.pineStrokes; else -> off },
                            if (isMine) 4.2.dp.toPx() else 2.6.dp.toPx(), pos
                        )
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(centre, fontFamily = FrauncesFontFamily, fontSize = 21.sp, lineHeight = 22.sp, color = colors.text)
                Text(line, fontFamily = InterFontFamily, fontSize = 10.sp, color = colors.mutedText)
            }
        }
        Text(room.name, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 16.sp, color = colors.text, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Text(state, fontFamily = InterFontFamily, fontSize = 11.sp, color = colors.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun AddRing(title: String, line: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Column(
        modifier
            .width(100.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClickLabel = title) { onClick() }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.size(88.dp), contentAlignment = Alignment.Center) {
            androidx.compose.foundation.Canvas(Modifier.matchParentSize()) {
                val r = size.minDimension / 2f - 2.dp.toPx()
                drawCircle(colors.gold, r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 7f))))
                val l = 12.dp.toPx(); val sw = 1.8.dp.toPx()
                drawLine(colors.pineStrokes, center.copy(x = center.x - l), center.copy(x = center.x + l), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                drawLine(colors.pineStrokes, center.copy(y = center.y - l), center.copy(y = center.y + l), sw, androidx.compose.ui.graphics.StrokeCap.Round)
            }
        }
        Text(title, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.text)
        Text(line, fontFamily = InterFontFamily, fontSize = 11.sp, color = colors.mutedText)
    }
}

/** This week: a tick for each day read, a dashed ring for a missed one, today outlined. */
@Composable
private fun HomeWeekRow(days: List<com.example.ui.components.DayBubbleItem>, streakDays: Int, optedIn: Boolean) {
    val colors = QuranBaantoDesignSystem.colors
    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 14.dp).testTag("home_week")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("This week", fontFamily = FrauncesFontFamily, fontSize = 20.sp, color = colors.text, modifier = Modifier.weight(1f))
            if (optedIn && streakDays > 0) Text("$streakDays-day streak", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            days.forEach { d ->
                val status = d.status
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.foundation.Canvas(Modifier.size(30.dp)) {
                        val r = size.minDimension / 2f - 1.dp.toPx()
                        when (status) {
                            com.example.ui.components.DayBubbleStatus.PAST_READ, com.example.ui.components.DayBubbleStatus.TODAY_READ -> {
                                drawCircle(colors.pine, r, center)
                                val s = size.width; val sw = 2.2.dp.toPx()
                                drawLine(colors.onPine, androidx.compose.ui.geometry.Offset(s * 0.32f, s * 0.52f), androidx.compose.ui.geometry.Offset(s * 0.45f, s * 0.65f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                                drawLine(colors.onPine, androidx.compose.ui.geometry.Offset(s * 0.45f, s * 0.65f), androidx.compose.ui.geometry.Offset(s * 0.7f, s * 0.38f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                            }
                            com.example.ui.components.DayBubbleStatus.PAST_MISSED -> drawCircle(colors.wineText, r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 5f))))
                            com.example.ui.components.DayBubbleStatus.TODAY -> drawCircle(colors.pineStrokes, r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                            com.example.ui.components.DayBubbleStatus.FUTURE -> drawCircle(colors.rules, r, center, style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
                        }
                    }
                    val today = status == com.example.ui.components.DayBubbleStatus.TODAY || status == com.example.ui.components.DayBubbleStatus.TODAY_READ
                    Text(d.dayLetter, fontFamily = InterFontFamily, fontWeight = if (today) FontWeight.SemiBold else FontWeight.Normal, fontSize = 12.sp, color = if (today) colors.text else colors.mutedText)
                }
            }
        }
    }
}

/** The room's own progress picture: beads for khatms, an arch for one-time, a ring for amal. */
@Composable
fun RoomProgressIcon(
    room: com.example.data.db.DistributionEntity,
    participants: List<com.example.data.db.ParticipantEntity>,
    modifier: Modifier = Modifier
) {
    when (room.type) {
        DistributionType.KHATM -> {
            val done = com.example.domain.MonthGate.currentProgress(room, participants).doneParas
            com.example.ui.distribution.BeadedCircleVector(
                modifier = modifier,
                completedIndices = done.map { it - 1 }.toSet(),
                pineColor = QuranBaantoDesignSystem.colors.pineStrokes
            )
        }
        DistributionType.ONE_TIME_KHATM -> com.example.ui.components.ArchFillIcon(
            fraction = participants.count { it.isCompleted } / 30f,
            modifier = modifier
        )
        DistributionType.AMAL -> {
            val done = participants.sumOf { if (it.isCompleted) it.allocatedCount else it.completedCount }
            com.example.ui.components.AmalProgressIcon(
                fraction = if (room.totalTarget > 0) done.toFloat() / room.totalTarget else 0f,
                modifier = modifier
            )
        }
    }
}

/** Progress for the home card, in the room's own units (paras this month, paras, or recitations). */
private fun homeProgressLine(
    room: com.example.data.db.DistributionEntity,
    participants: List<com.example.data.db.ParticipantEntity>
): String = when (room.type) {
    DistributionType.ONE_TIME_KHATM ->
        "${participants.count { it.isCompleted }} of 30 paras read"
    DistributionType.KHATM -> {
        val done = com.example.domain.MonthGate.currentProgress(room, participants).doneParas.size
        "$done of 30 paras this month"
    }
    DistributionType.AMAL -> {
        val done = participants.sumOf { if (it.isCompleted) it.allocatedCount else it.completedCount }
        "${"%,d".format(done)} of ${"%,d".format(room.totalTarget)} recited"
    }
}

/** One line of text at the largest size (between [minSize] and [maxSize]) that fits the width. */
@Composable
private fun FitOneLineText(
    text: String,
    style: androidx.compose.ui.text.TextStyle,
    maxSize: androidx.compose.ui.unit.TextUnit,
    minSize: androidx.compose.ui.unit.TextUnit
) {
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val available = constraints.maxWidth
        val size = remember(text, available, style) {
            var sp = maxSize.value
            while (sp > minSize.value) {
                val w = measurer.measure(
                    text, style.copy(fontSize = sp.sp), maxLines = 1, softWrap = false
                ).size.width
                if (w <= available) break
                sp -= 2f
            }
            sp.coerceAtLeast(minSize.value)
        }
        Text(
            text = text,
            style = style.copy(fontSize = size.sp, lineHeight = (size + 4).sp),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
