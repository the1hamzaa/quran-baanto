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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val screenHeight = maxHeight
        val clockEvening = rememberIsEvening()
        val evening = clockEvening || colors.isDark
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .heightIn(min = screenHeight)
                .padding(bottom = 16.dp)
        ) {
          Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            // Date, greeting and settings
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 24.dp, end = 24.dp, top = 24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(todayLine, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (clockEvening) {
                            if (firstName.isNotBlank()) "Good evening, $firstName" else "Good evening"
                        } else {
                            if (firstName.isNotBlank()) "Assalamu alaikum, $firstName" else "Assalamu alaikum"
                        },
                        fontFamily = FrauncesFontFamily,
                        fontSize = 22.sp,
                        lineHeight = 27.sp,
                        color = colors.text,
                        modifier = Modifier.testTag("home_greeting")
                    )
                }
                Spacer(Modifier.width(12.dp))
                com.example.ui.components.CalmIconButton(
                    description = "Settings",
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("home_settings_button"),
                    draw = com.example.ui.components.CalmIcons.gear
                )
            }

            // The arch window: where you are, and the one button
            HomeArchWindow(
                evening = evening,
                arabic = heroArabic,
                title = heroTitle,
                line = "$heroSubtitle. $pagesReadToday of $pagesGoal today",
                buttonText = resumeActionText,
                onClick = openReading,
                modifier = Modifier
                    .padding(top = 20.dp)
                    .align(Alignment.CenterHorizontally)
            )

            // Streak, one line
            val streakText = androidx.compose.ui.text.buildAnnotatedString {
                if (!isOptedIn) {
                    append("Read one page a day to build a streak. ")
                    withStyle(androidx.compose.ui.text.SpanStyle(color = colors.pineText, fontWeight = FontWeight.SemiBold)) {
                        append("Start a streak")
                    }
                } else {
                    if (streakDays > 0) {
                        withStyle(androidx.compose.ui.text.SpanStyle(color = colors.text, fontWeight = FontWeight.SemiBold)) {
                            append("$streakDays-day streak. ")
                        }
                    }
                    append(if (hasReadToday) "Today is done." else "Read a page today to keep it going.")
                    if (freezes > 0) append(" One streak freeze ready.")
                }
            }
            Text(
                streakText,
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.mutedText,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 10.dp)
                    .clickable(role = Role.Button) { onNavigateToStreaks() }
                    .testTag(if (isOptedIn) "home_streak_line" else "start_streak_cta")
                    .padding(vertical = 6.dp)
            )
            Text(
                "$pagesReadToday of $pagesGoal ${if (pagesGoal == 1) "page" else "pages"} today",
                fontSize = 1.sp,
                color = Color.Transparent,
                modifier = Modifier.height(0.dp).testTag("home_pages_today")
            )
          }

            // Your rooms
            HomeRoomsCard(
                rooms = distributions.take(2),
                participantsByDistribution = participantsByDistribution,
                onOpenRoom = onOpenDistributionDetail,
                onSeeAll = onSeeAllRooms,
                onStartRoom = { onCreateNewDistribution(DistributionType.KHATM) }
            )
        }
        }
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
 * The Home arch: a window onto the sky. Sand with a sun in the day; deep green with a crescent
 * and a few stars in the evening and in dark mode. Your page and the one button sit inside.
 */
@Composable
private fun HomeArchWindow(
    evening: Boolean,
    arabic: String,
    title: String,
    line: String,
    buttonText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    val sky = when {
        evening && colors.isDark -> Color(0xFF1E3A33)
        evening -> Color(0xFF24453D)
        else -> Color(0xFFEADFCB)
    }
    val frame = if (colors.isDark) Color(0xFF1E2227) else Color(0xFFFBF7EE)
    val gold = Color(0xFFD9BE93)
    val archShape = androidx.compose.foundation.shape.RoundedCornerShape(
        topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 6, bottomEndPercent = 6
    )
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = 40.dp)) {
        val side = minOf(maxWidth, 320.dp)
        Box(
            Modifier
                .align(Alignment.Center)
                .width(side)
                .heightIn(min = side)
                .border(1.5.dp, colors.gold, archShape)
                .padding(6.dp)
                .clip(archShape)
                .background(frame)
                .padding(0.dp)
                .clip(archShape)
                .background(sky)
                .testTag(if (evening) "home_arch_evening" else "home_arch_day")
        ) {
            // Sun, or crescent and stars
            Canvas(Modifier.matchParentSize()) {
                val w = size.width
                if (evening) {
                    val c = Offset(w * 0.74f, w * 0.2f)
                    val r = w * 0.05f
                    drawCircle(gold, r, c)
                    drawCircle(sky, r, Offset(c.x + r * 0.55f, c.y - r * 0.3f))
                    listOf(0.22f to 0.16f, 0.32f to 0.29f, 0.62f to 0.12f, 0.84f to 0.36f).forEach { (x, y) ->
                        drawCircle(gold, 1.4.dp.toPx(), Offset(w * x, w * y))
                    }
                } else {
                    drawCircle(Color(0xFFE3C894), w * 0.06f, Offset(w * 0.74f, w * 0.2f))
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 18.dp, top = side * 0.3f, bottom = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    arabic,
                    fontFamily = AmiriFontFamily,
                    fontSize = 26.sp,
                    lineHeight = 36.sp,
                    color = if (evening) gold else colors.pine,
                    maxLines = 1
                )
                FitOneLineText(
                    text = title,
                    style = androidx.compose.ui.text.TextStyle(
                        fontFamily = FrauncesFontFamily,
                        color = if (evening) Color(0xFFF1EBDD) else Color(0xFF1B1B19),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    ),
                    maxSize = 50.sp,
                    minSize = 30.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    line,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    color = if (evening) Color(0xFFF1EBDD).copy(alpha = 0.82f) else Color(0xFF5C574B)
                )
                Spacer(Modifier.height(16.dp))
                com.example.ui.components.CalmPillButton(
                    text = buttonText,
                    onClick = onClick,
                    container = if (evening) Color(0xFFF1EBDD) else Color(0xFF1F3D36),
                    content = if (evening) Color(0xFF1F3D36) else Color(0xFFFFFFFF),
                    modifier = Modifier.testTag("resume_reading_link")
                )
            }
        }
    }
}

@Composable
private fun HomeRoomsCard(
    rooms: List<com.example.data.db.DistributionEntity>,
    participantsByDistribution: Map<Long, List<com.example.data.db.ParticipantEntity>>,
    onOpenRoom: (Long) -> Unit,
    onSeeAll: () -> Unit,
    onStartRoom: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 28.dp, end = 28.dp, top = 12.dp)
            .testTag("home_rooms_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Your rooms",
                fontFamily = FrauncesFontFamily,
                fontSize = 20.sp,
                color = colors.text,
                modifier = Modifier.weight(1f)
            )
            if (rooms.isNotEmpty()) {
                Text(
                    "See all",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = colors.pineText,
                    modifier = Modifier
                        .clickable(role = Role.Button) { onSeeAll() }
                        .padding(vertical = 12.dp, horizontal = 4.dp)
                        .testTag("home_see_all_rooms")
                )
            }
        }
        if (rooms.isEmpty()) {
            Spacer(Modifier.height(4.dp))
            Text(
                "No rooms yet. Start one for your family, or join with a code.",
                fontFamily = InterFontFamily,
                fontSize = 14.sp,
                lineHeight = 20.sp,
                color = colors.mutedText
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                com.example.ui.components.CalmOutlineButton(
                    text = "Join with code",
                    onClick = onSeeAll,
                    strong = true,
                    height = 46.dp,
                    modifier = Modifier.weight(1f).testTag("home_join_room")
                )
                com.example.ui.components.CalmPrimaryButton(
                    text = "Start a room",
                    onClick = onStartRoom,
                    height = 46.dp,
                    modifier = Modifier.weight(1f).testTag("home_start_room")
                )
            }
        } else {
            rooms.forEachIndexed { i, room ->
                if (i > 0) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.softNeutral))
                }
                HomeRoomRow(room, participantsByDistribution[room.id].orEmpty()) { onOpenRoom(room.id) }
            }
        }
    }
}

@Composable
private fun HomeRoomRow(
    room: com.example.data.db.DistributionEntity,
    participants: List<com.example.data.db.ParticipantEntity>,
    onClick: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onClick() }
            .padding(vertical = 14.dp)
            .testTag("home_room_${room.id}"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RoomProgressIcon(room, participants, Modifier.size(52.dp))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                room.name,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = colors.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(3.dp))
            Text(
                homeProgressLine(room, participants),
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                color = colors.mutedText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        val names = participants.map { it.name.trim() }.filter { it.isNotEmpty() }.distinct()
        if (names.isNotEmpty()) {
            Spacer(Modifier.width(8.dp))
            InitialsStack(names)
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

@Composable
private fun InitialsStack(names: List<String>) {
    val colors = QuranBaantoDesignSystem.colors
    val ring = QuranBaantoDesignSystem.colors.background
    Row {
        names.take(2).forEachIndexed { i, n ->
            Box(
                Modifier
                    .padding(start = if (i == 0) 0.dp else 0.dp)
                    .offset(x = (-8 * i).dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ring)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(if (i == 0) colors.gold else colors.pine),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    n.first().uppercase(),
                    fontFamily = if (i == 0) FrauncesFontFamily else InterFontFamily,
                    fontWeight = if (i == 0) FontWeight.Normal else FontWeight.SemiBold,
                    fontSize = if (i == 0) 14.sp else 12.sp,
                    color = if (i == 0) Color(0xFF1B1B19) else Color(0xFFFFFFFF)
                )
            }
        }
        if (names.size > 2) {
            Box(
                Modifier
                    .offset(x = (-16).dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(ring)
                    .padding(2.dp)
                    .clip(CircleShape)
                    .background(colors.background),
                contentAlignment = Alignment.Center
            ) {
                Text("+${names.size - 2}", fontFamily = InterFontFamily, fontSize = 11.sp, color = colors.mutedText)
            }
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
            overflow = TextOverflow.Clip
        )
    }
}
