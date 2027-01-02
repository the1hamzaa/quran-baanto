package com.example.domain

import com.example.data.db.PlanType
import com.example.data.db.ReadingPlanEntity
import com.example.data.quran.QuranPageMapper
import com.example.data.quran.SurahCatalog
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Plans follow the work, not the date (4.2).
 *
 * A plan is an amount of work (pages, ayahs, or recitations of a surah) spread over days. Today
 * always shows the next unfinished portion; a missed day isn't lost, it waits. What happens
 * when you fall behind is chosen once, when the plan is made ([CatchUp]).
 *
 * Pure logic: no Android, no database. Everything takes "today" so it can be tested.
 */
object PlanEngine {

    enum class CatchUp { SPREAD, NEXT_DAY, MOVE_DATE;
        companion object { fun of(s: String?) = entries.firstOrNull { it.name == s } ?: SPREAD }
    }

    enum class Kind { FINISH, RANGE, MEMORISE, REPEAT }

    fun kind(plan: ReadingPlanEntity): Kind = when (plan.planType) {
        PlanType.MEMORIZE -> Kind.MEMORISE
        PlanType.WEEKLY -> Kind.REPEAT
        PlanType.PARA_RANGE_TARGET -> Kind.RANGE
        else -> Kind.FINISH
    }

    sealed interface Status {
        data object OnTrack : Status
        data class Behind(val days: Int) : Status
        data class Ahead(val days: Int) : Status
        data object Done : Status
    }

    /** What the plan asks for today. */
    data class Today(
        /** e.g. "Pages 101 to 110", "Ayahs 21 to 25", "Al-Mulk". */
        val title: String,
        /** e.g. "4 of 10 read", "Revise 16 to 20 first", "Last night's, then tonight's". */
        val line: String,
        /** Units asked for today (pages, ayahs or recitations) and how many are done. */
        val target: Int,
        val doneToday: Int,
        /** First page to open for this portion, and the surah/ayah for memorising. */
        val openPage: Int,
        val surah: Int? = null,
        val ayah: Int? = null,
        /** Memorise: yesterday's ayahs to revise first (empty if none). */
        val revise: IntRange? = null,
        /** Nothing is due today (a repeat plan's off day, or a day off). */
        val restDay: Boolean = false
    ) {
        val isDone get() = restDay || doneToday >= target
    }

    data class Summary(
        val status: Status,
        val today: Today,
        /** 0..1, how much of the whole plan is done. */
        val fraction: Float,
        /** When it will finish at the current pace (null for repeat plans, which don't end). */
        val finish: LocalDate?,
        /** Short line for the plan row, e.g. "Day 11 of 60. Finish 26 Feb". */
        val progressLine: String
    )

    /** One row of a plan's schedule. */
    data class Day(val date: LocalDate, val label: String, val state: DayState, val note: String? = null)
    enum class DayState { DONE, PARTLY, MISSED, TODAY, NEXT, REST }

    // ───────────────────────────── helpers

    fun daysOff(plan: ReadingPlanEntity): Set<DayOfWeek> = maskToDays(plan.daysOffMask)
    fun repeatDays(plan: ReadingPlanEntity): Set<DayOfWeek> =
        maskToDays(plan.repeatDaysMask).ifEmpty { setOf(DayOfWeek.of(plan.weeklyDayOfWeek.coerceIn(1, 7))) }

    fun maskToDays(mask: Int): Set<DayOfWeek> = DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
    fun daysToMask(days: Collection<DayOfWeek>): Int = days.fold(0) { m, d -> m or (1 shl (d.value - 1)) }

    fun startDate(plan: ReadingPlanEntity, today: LocalDate): LocalDate =
        runCatching { LocalDate.parse(plan.startDate) }.getOrDefault(today)

    /** Working days in [from, to] inclusive (days off skipped). */
    fun workingDays(from: LocalDate, to: LocalDate, off: Set<DayOfWeek>): Int {
        if (to.isBefore(from)) return 0
        var n = 0
        var d = from
        while (!d.isAfter(to)) { if (d.dayOfWeek !in off) n++; d = d.plusDays(1) }
        return n
    }

    /** The date [count] working days after [from] (from itself counts as day 1 if working). */
    fun addWorkingDays(from: LocalDate, count: Int, off: Set<DayOfWeek>): LocalDate {
        if (count <= 0) return from
        var d = from
        var left = count
        while (true) {
            if (d.dayOfWeek !in off) { left--; if (left == 0) return d }
            d = d.plusDays(1)
        }
    }

    fun doneDates(plan: ReadingPlanEntity): List<LocalDate> =
        plan.doneDatesCsv.split(',').mapNotNull { runCatching { LocalDate.parse(it.trim()) }.getOrNull() }

    fun totalUnits(plan: ReadingPlanEntity): Int = when (kind(plan)) {
        Kind.FINISH, Kind.RANGE -> (plan.endPage - plan.startPage + 1).coerceAtLeast(1)
        Kind.MEMORISE -> SurahCatalog.getSurahInfo(plan.targetSurahNumber ?: 1).versesCount
        Kind.REPEAT -> Int.MAX_VALUE
    }

    fun perDay(plan: ReadingPlanEntity): Int = when (kind(plan)) {
        Kind.MEMORISE -> plan.dailyTargetAyahs.coerceAtLeast(1)
        Kind.REPEAT -> 1
        else -> plan.dailyTargetPages.coerceAtLeast(1)
    }

    // ───────────────────────────── the summary

    /**
     * @param pagesToday pages counted today (for page plans)
     * @param recitedToday times the repeat surah has been read today
     */
    fun summarise(plan: ReadingPlanEntity, today: LocalDate, pagesToday: Int = 0, recitedToday: Int = 0): Summary = when (kind(plan)) {
        Kind.FINISH, Kind.RANGE -> pages(plan, today, pagesToday)
        Kind.MEMORISE -> memorise(plan, today)
        Kind.REPEAT -> repeat(plan, today, recitedToday)
    }

    private fun pages(plan: ReadingPlanEntity, today: LocalDate, pagesToday: Int): Summary {
        val off = daysOff(plan)
        val start = startDate(plan, today)
        val total = totalUnits(plan)
        val daily = perDay(plan)
        val done = plan.totalPagesReadInPlan.coerceIn(0, total)
        if (done >= total || plan.isCompleted) {
            return Summary(Status.Done, Today("Finished", "Every page read", 1, 1, plan.endPage), 1f, today, "Finished")
        }
        val readToday = min(pagesToday, done)
        val doneBeforeToday = done - readToday
        val dayNumber = workingDays(start, today, off).coerceAtLeast(1)
        val expectedBefore = min(total, workingDays(start, today.minusDays(1), off) * daily) - plan.skippedUnits
        val expectedByTonight = min(total, dayNumber * daily) - plan.skippedUnits
        val deficit = (expectedBefore - doneBeforeToday).coerceAtLeast(0)
        val mode = CatchUp.of(plan.catchUpMode)
        val extra = when {
            deficit == 0 -> 0
            mode == CatchUp.NEXT_DAY -> deficit
            mode == CatchUp.SPREAD -> ceil(deficit / 3.0).toInt()
            else -> 0
        }
        val isRest = today.dayOfWeek in off
        val target = if (isRest) 0 else min(daily + extra, total - doneBeforeToday)
        val from = plan.startPage + doneBeforeToday
        val to = (from + max(target, 1) - 1).coerceAtMost(plan.endPage)
        val status = when {
            deficit > 0 && mode != CatchUp.MOVE_DATE -> Status.Behind(ceil(deficit / daily.toDouble()).toInt())
            done - expectedByTonight >= daily -> Status.Ahead((done - expectedByTonight) / daily)
            else -> Status.OnTrack
        }
        val remaining = total - done
        val planned = runCatching { LocalDate.parse(plan.targetCompletionDate) }.getOrNull()
        val pace = addWorkingDays(if (readToday >= target && target > 0) today.plusDays(1) else today, ceil(remaining / daily.toDouble()).toInt(), off)
        val finish = when {
            mode == CatchUp.MOVE_DATE || status is Status.Ahead || planned == null -> pace
            else -> planned
        }
        val totalDays = ceil(total / daily.toDouble()).toInt()
        return Summary(
            status = status,
            today = Today(
                title = if (isRest) "A day off" else if (from == to) "Page $from" else "Pages $from to $to",
                line = when {
                    isRest -> "No new pages today"
                    extra > 0 -> "$readToday of $target read. Includes $extra to catch up"
                    else -> "$readToday of $target read"
                },
                target = target, doneToday = min(readToday, target), openPage = from, restDay = isRest
            ),
            fraction = done / total.toFloat(),
            finish = finish,
            progressLine = "Day ${min(dayNumber, totalDays)} of $totalDays. Finish ${shortDate(finish)}"
        )
    }

    private fun memorise(plan: ReadingPlanEntity, today: LocalDate): Summary {
        val surah = plan.targetSurahNumber ?: 1
        val info = SurahCatalog.getSurahInfo(surah)
        val total = info.versesCount
        val daily = perDay(plan)
        val learned = plan.memorisedAyahs.coerceIn(0, total)
        if (learned >= total || plan.isCompleted) {
            return Summary(Status.Done, Today("${info.transliteration} memorised", "Keep revising it", 1, 1, QuranPageMapper.getPageForAyah(surah, 1), surah, 1), 1f, today, "All ${total} ayahs")
        }
        val start = startDate(plan, today)
        val off = daysOff(plan)
        val checkedInToday = plan.lastCheckInDate == today.toString()
        val learnedBeforeToday = if (checkedInToday && plan.lastCheckInLearned) (learned - daily).coerceAtLeast(0) else learned
        val from = learnedBeforeToday + 1
        val to = min(total, learnedBeforeToday + daily)
        val revise = if (learnedBeforeToday > 0) (max(1, learnedBeforeToday - daily + 1))..learnedBeforeToday else null
        val expectedBefore = min(total, workingDays(start, today.minusDays(1), off) * daily)
        val expectedTonight = min(total, workingDays(start, today, off) * daily)
        val status = when {
            learnedBeforeToday < expectedBefore -> Status.Behind(ceil((expectedBefore - learnedBeforeToday) / daily.toDouble()).toInt())
            learned - expectedTonight >= daily -> Status.Ahead((learned - expectedTonight) / daily)
            else -> Status.OnTrack
        }
        val finish = addWorkingDays(if (checkedInToday && plan.lastCheckInLearned) today.plusDays(1) else today, ceil((total - learnedBeforeToday) / daily.toDouble()).toInt() - (if (checkedInToday && plan.lastCheckInLearned) 1 else 0), off)
        val shaky = plan.shakyAyahsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }
        return Summary(
            status = status,
            today = Today(
                title = if (from == to) "Ayah $from" else "Ayahs $from to $to",
                line = when {
                    checkedInToday && plan.lastCheckInLearned -> "Memorised today"
                    checkedInToday -> "Another day on these"
                    revise != null && shaky.isNotEmpty() -> "Revise ${revise.first} to ${revise.last} and ${shaky.size} shaky first"
                    revise != null -> "Revise ${revise.first} to ${revise.last} first"
                    else -> "Your first ayahs"
                },
                target = to - from + 1,
                doneToday = if (checkedInToday && plan.lastCheckInLearned) to - from + 1 else 0,
                openPage = QuranPageMapper.getPageForAyah(surah, from),
                surah = surah, ayah = from, revise = revise
            ),
            fraction = learned / total.toFloat(),
            finish = finish,
            progressLine = "$learned of $total ayahs. Finish ${shortDate(finish)}"
        )
    }

    private fun repeat(plan: ReadingPlanEntity, today: LocalDate, recitedToday: Int): Summary {
        val surah = plan.targetSurahNumber ?: 67
        val info = SurahCatalog.getSurahInfo(surah)
        val days = repeatDays(plan)
        val start = startDate(plan, today)
        val dates = doneDates(plan)
        val scheduledBefore = countScheduled(start, today.minusDays(1), days)
        val doneBefore = dates.count { it.isBefore(today) && !it.isBefore(start) }
        val owed = (scheduledBefore - doneBefore - plan.skippedUnits).coerceAtLeast(0)
        val mode = CatchUp.of(plan.catchUpMode)
        val dueToday = if (today.dayOfWeek in days) 1 else 0
        val extra = when {
            owed == 0 || mode == CatchUp.MOVE_DATE -> 0
            mode == CatchUp.NEXT_DAY -> owed
            else -> 1
        }
        val target = dueToday + extra
        val doneToday = max(recitedToday, dates.count { it == today })
        val restDay = target == 0
        val status = if (owed > 0 && mode != CatchUp.MOVE_DATE) Status.Behind(owed) else Status.OnTrack
        val weekStart = today.with(DayOfWeek.MONDAY)
        val weekScheduled = countScheduled(maxOf(weekStart, start), today, days)
        val weekDone = dates.count { !it.isBefore(maxOf(weekStart, start)) && !it.isAfter(today) }.coerceAtMost(weekScheduled.coerceAtLeast(1))
        val every = if (days.size == 7) "night" else days.sortedBy { it.value }.joinToString(", ") { it.name.lowercase().replaceFirstChar { c -> c.uppercase() }.take(3) }
        return Summary(
            status = status,
            today = Today(
                title = info.transliteration,
                line = when {
                    restDay -> "Next on ${nextDay(today, days).dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }}"
                    extra > 0 && dueToday == 1 -> if (extra == 1) "The one you missed, then today's" else "$extra you missed, then today's"
                    extra > 0 -> "The one you missed"
                    doneToday >= target -> "Read today"
                    else -> "Today"
                },
                target = target, doneToday = min(doneToday, target),
                openPage = QuranPageMapper.getPageForAyah(surah, 1), surah = surah, ayah = 1, restDay = restDay
            ),
            fraction = if (weekScheduled == 0) 0f else weekDone / weekScheduled.toFloat(),
            finish = null,
            progressLine = if (weekScheduled == 0) "Every $every" else "$weekDone of $weekScheduled this week. Every $every"
        )
    }

    private fun nextDay(today: LocalDate, days: Set<DayOfWeek>): LocalDate {
        var d = today.plusDays(1)
        repeat(7) { if (d.dayOfWeek in days) return d; d = d.plusDays(1) }
        return d
    }

    fun countScheduled(from: LocalDate, to: LocalDate, days: Set<DayOfWeek>): Int {
        if (to.isBefore(from)) return 0
        var n = 0
        var d = from
        while (!d.isAfter(to)) { if (d.dayOfWeek in days) n++; d = d.plusDays(1) }
        return n
    }

    // ───────────────────────────── schedule rows

    /**
     * Recent days and the next ones, for a plan's page. [pagesByDate] are pages read each day
     * (from the daily logs).
     */
    fun schedule(plan: ReadingPlanEntity, today: LocalDate, pagesByDate: Map<LocalDate, Int>, pastDays: Int = 5, nextDays: Int = 2): List<Day> {
        val start = startDate(plan, today)
        val out = ArrayList<Day>()
        val k = kind(plan)
        val daily = perDay(plan)
        val off = daysOff(plan)
        val dates = doneDates(plan)
        var from = today.minusDays(pastDays.toLong())
        if (from.isBefore(start)) from = start
        var d = from
        var pageCursor = plan.startPage
        // Pages read before the window, so the past labels line up with what was actually read.
        if (k == Kind.FINISH || k == Kind.RANGE) {
            var before = 0
            var x = start
            while (x.isBefore(from)) { before += pagesByDate[x] ?: 0; x = x.plusDays(1) }
            pageCursor = plan.startPage + before
        }
        while (d.isBefore(today)) {
            when (k) {
                Kind.FINISH, Kind.RANGE -> {
                    val n = pagesByDate[d] ?: 0
                    if (d.dayOfWeek in off && n == 0) out.add(Day(d, "Day off", DayState.REST))
                    else if (n == 0) out.add(Day(d, "Pages $pageCursor to ${pageCursor + daily - 1}", DayState.MISSED, "Moved on"))
                    else out.add(Day(d, "Pages $pageCursor to ${pageCursor + n - 1}", if (n >= daily) DayState.DONE else DayState.PARTLY, if (n < daily) "$n of $daily" else null))
                    pageCursor += n
                }
                Kind.REPEAT -> if (d.dayOfWeek in repeatDays(plan)) {
                    val did = dates.contains(d)
                    out.add(Day(d, SurahCatalog.getSurahInfo(plan.targetSurahNumber ?: 67).transliteration, if (did) DayState.DONE else DayState.MISSED))
                }
                Kind.MEMORISE -> Unit
            }
            d = d.plusDays(1)
        }
        val s = summarise(plan, today, pagesByDate[today] ?: 0, dates.count { it == today })
        out.add(
            when {
                s.today.restDay -> Day(today, if (k == Kind.REPEAT) "Nothing due today" else "Day off", DayState.REST, "Today")
                s.today.isDone -> Day(today, s.today.title, DayState.DONE, "Today")
                else -> Day(today, s.today.title, DayState.TODAY, "Today")
            }
        )
        var next = today.plusDays(1)
        var nextPage = s.today.openPage + s.today.target
        var added = 0
        while (added < nextDays && k != Kind.MEMORISE) {
            when (k) {
                Kind.FINISH, Kind.RANGE -> if (next.dayOfWeek !in off && nextPage <= plan.endPage) {
                    out.add(Day(next, "Pages $nextPage to ${min(plan.endPage, nextPage + daily - 1)}", DayState.NEXT)); nextPage += daily; added++
                } else if (nextPage > plan.endPage) break
                Kind.REPEAT -> if (next.dayOfWeek in repeatDays(plan)) {
                    out.add(Day(next, s.today.title, DayState.NEXT)); added++
                }
                else -> break
            }
            next = next.plusDays(1)
        }
        return out
    }

    // ───────────────────────────── creating

    /** Pages a day → when it finishes. */
    fun finishFor(pages: Int, totalPages: Int, start: LocalDate, off: Set<DayOfWeek> = emptySet()): LocalDate =
        addWorkingDays(start, ceil(totalPages / pages.coerceAtLeast(1).toDouble()).toInt(), off)

    /** A finish date → pages a day. */
    fun pagesFor(by: LocalDate, totalPages: Int, start: LocalDate, off: Set<DayOfWeek> = emptySet()): Int {
        val days = workingDays(start, by, off).coerceAtLeast(1)
        return ceil(totalPages / days.toDouble()).toInt().coerceAtLeast(1)
    }

    /** Minutes for [pages] at about a page and a half a minute... roughly 1.5 minutes a page. */
    fun minutesFor(pages: Int): Int = max(1, (pages * 3 + 1) / 2)

    fun shortDate(d: LocalDate?): String = d?.let {
        "${it.dayOfMonth} ${it.month.name.lowercase().replaceFirstChar { c -> c.uppercase() }.take(3)}"
    } ?: ""

    fun longDate(d: LocalDate): String =
        "${d.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }} ${d.dayOfMonth} ${d.month.name.lowercase().replaceFirstChar { it.uppercase() }}"

    /** Days between, for "Day n" labels. */
    fun daysBetween(a: LocalDate, b: LocalDate) = ChronoUnit.DAYS.between(a, b).toInt()

    // ───────────────────────────── the week

    data class Week(val from: LocalDate, val days: List<Pair<LocalDate, Int>>, val daysRead: Int, val pages: Int, val best: Pair<LocalDate, Int>?)

    /** The last seven days ending [today], from the daily logs. */
    fun week(today: LocalDate, pagesByDate: Map<LocalDate, Int>): Week {
        val from = today.minusDays(6)
        val days = (0..6).map { from.plusDays(it.toLong()) }.map { it to (pagesByDate[it] ?: 0) }
        return Week(from, days, days.count { it.second > 0 }, days.sumOf { it.second }, days.filter { it.second > 0 }.maxByOrNull { it.second })
    }
}

/** What the new-plan wizard collects. */
data class PlanSpec(
    val kind: PlanEngine.Kind,
    val title: String,
    /** Page plans: pages a day, or null to work it out from [byDate]. */
    val pagesPerDay: Int? = null,
    val byDate: java.time.LocalDate? = null,
    val startPage: Int = 1,
    val endPage: Int = 604,
    val surah: Int? = null,
    val ayahsPerDay: Int = 3,
    val repeatDaysMask: Int = 0,
    val daysOffMask: Int = 0,
    val catchUp: PlanEngine.CatchUp = PlanEngine.CatchUp.SPREAD,
    val dailyReminder: Boolean = true,
    val reminderMinutes: Int = 360,
    val nightReminder: Boolean = false
)
