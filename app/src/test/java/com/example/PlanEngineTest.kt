package com.example

import com.example.data.db.PlanType
import com.example.data.db.ReadingPlanEntity
import com.example.data.quran.SurahSearch
import com.example.domain.PlanEngine
import com.example.domain.PlanEngine.CatchUp
import com.example.domain.PlanEngine.Status
import com.example.util.PlanReminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** 4.2: plans follow the work, not the date; search finds surahs from two letters. */
class PlanEngineTest {

    private val monday = LocalDate.of(2027, 1, 4)

    private fun finish(daily: Int = 10, read: Int = 0, mode: CatchUp = CatchUp.SPREAD, start: LocalDate = monday) = ReadingPlanEntity(
        title = "Finish the Quran", planType = PlanType.FINISH_QURAN, dailyTargetPages = daily,
        startPage = 1, endPage = 604, totalPagesReadInPlan = read, startDate = start.toString(),
        targetCompletionDate = start.plusDays(60).toString(), catchUpMode = mode.name
    )

    @Test
    fun aMissedDayIsNotLostItWaits() {
        // Day 1 read 10; day 2 missed; on day 3 the next pages are 11 onwards, not 21.
        val s = PlanEngine.summarise(finish(read = 10), monday.plusDays(2))
        assertEquals("Pages 11 to 24", s.today.title) // 10 + ceil(10 / 3) to catch up
        assertTrue(s.status is Status.Behind)
        assertEquals(1, (s.status as Status.Behind).days)
    }

    @Test
    fun catchUpTheNextDayAsksForTheWholeMissedPortion() {
        val s = PlanEngine.summarise(finish(read = 10, mode = CatchUp.NEXT_DAY), monday.plusDays(2))
        assertEquals(20, s.today.target)
    }

    @Test
    fun movingTheDateAsksForNoExtraAndPushesTheFinish() {
        val s = PlanEngine.summarise(finish(read = 10, mode = CatchUp.MOVE_DATE), monday.plusDays(2))
        assertEquals(10, s.today.target)
        assertEquals(Status.OnTrack, s.status)
        assertTrue(s.finish!!.isAfter(monday.plusDays(60)))
    }

    @Test
    fun readingAheadShowsAhead() {
        val s = PlanEngine.summarise(finish(read = 30), monday)
        assertTrue(s.status is Status.Ahead)
    }

    @Test
    fun todaysPagesAreCountedInsideTheirPortion() {
        val s = PlanEngine.summarise(finish(read = 14), monday.plusDays(1), pagesToday = 4)
        assertEquals("Pages 11 to 20", s.today.title)
        assertEquals(4, s.today.doneToday)
    }

    @Test
    fun memorisingWaitsForTheCheckIn() {
        val p = ReadingPlanEntity(title = "Memorise Al-Mulk", planType = PlanType.MEMORIZE, targetSurahNumber = 67, dailyTargetAyahs = 5, memorisedAyahs = 5, startDate = monday.toString())
        val s = PlanEngine.summarise(p, monday.plusDays(3))
        assertEquals("Ayahs 6 to 10", s.today.title)
        assertEquals(1..5, s.today.revise)
        assertTrue(s.status is Status.Behind)
    }

    @Test
    fun aRepeatPlanOwesTheNightItMissed() {
        val p = ReadingPlanEntity(
            title = "Al-Mulk every night", planType = PlanType.WEEKLY, targetSurahNumber = 67,
            repeatDaysMask = PlanEngine.daysToMask(DayOfWeek.entries), startDate = monday.toString(),
            doneDatesCsv = monday.toString(), catchUpMode = CatchUp.SPREAD.name
        )
        val s = PlanEngine.summarise(p, monday.plusDays(2))
        assertEquals(Status.Behind(1), s.status)
        assertEquals(2, s.today.target)
        assertEquals("The one you missed, then today's", s.today.line)
    }

    @Test
    fun aRepeatPlanRestsOnOtherDays() {
        val p = ReadingPlanEntity(
            title = "Al-Kahf on Fridays", planType = PlanType.WEEKLY, targetSurahNumber = 18,
            repeatDaysMask = PlanEngine.daysToMask(setOf(DayOfWeek.FRIDAY)), startDate = monday.toString()
        )
        val s = PlanEngine.summarise(p, monday)
        assertTrue(s.today.restDay)
        assertTrue(s.today.isDone)
    }

    @Test
    fun pagesADayAndADateAgree() {
        val finish = PlanEngine.finishFor(5, 604, monday)
        assertEquals(monday.plusDays(120), finish) // 121 days of 5 pages, starting today
        assertEquals(5, PlanEngine.pagesFor(finish, 604, monday))
    }

    @Test
    fun theNightReminderSaysWhatIsBehindFirst() {
        val behind = PlanEngine.summarise(finish(read = 10), monday.plusDays(2))
        val msg = PlanReminders.nightMessage(listOf("Finish the Quran" to behind))
        assertEquals("Finish the Quran is 1 day behind", msg!!.first)
        val done = PlanEngine.summarise(finish(read = 20), monday.plusDays(1), pagesToday = 10)
        assertNull(PlanReminders.nightMessage(listOf("Finish the Quran" to done)))
    }

    @Test
    fun twoLettersFindTheSurah() {
        val ka = SurahSearch.search("ka").map { it.number }
        assertEquals(listOf(18, 109, 108).toSet(), ka.take(3).toSet())
        assertEquals(36, SurahSearch.search("yaseen").first().number)
        assertEquals(36, SurahSearch.search("ya").first().number)
        assertEquals(67, SurahSearch.search("mulk").first().number)
        assertEquals(18, SurahSearch.search("18").first().number)
        assertEquals(2, SurahSearch.search("البقرة").first().number)
    }
}
