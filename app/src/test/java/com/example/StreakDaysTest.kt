package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.StreakRepository
import com.example.data.db.AppDatabase
import com.example.domain.StreakRules
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Reads over several days with a fake calendar, the way a phone keeps the app open for days. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StreakDaysTest {

    private lateinit var db: AppDatabase
    private var today = LocalDate.of(2026, 12, 20)
    private lateinit var repo: StreakRepository

    @Before
    fun setup() {
        com.example.data.firebase.FirebaseCoreManager.setCloudDisabledForTesting(true)
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        repo = StreakRepository(db.streakDao()) { today }
    }

    @After
    fun tearDown() {
        db.close()
        com.example.data.firebase.FirebaseCoreManager.setCloudDisabledForTesting(false)
    }

    private suspend fun readPage(page: Int) {
        repo.recordAyahRecitation(surahNumber = 2, ayahNumber = 1, paraNumber = 1, surahName = "Al-Baqarah", explicitPageNumber = page)
    }

    private suspend fun days() = repo.getOrCreateStreak().currentStreakDays

    @Test
    fun streakAndPagesCountOnEveryDay() = runTest {
        repo.optInToStreak()
        readPage(2); readPage(3)
        assertEquals(1, days())
        assertEquals(2, db.streakDao().getDailyLogDirect("2026-12-20")!!.pagesReadCount)

        today = today.plusDays(1)
        repo.evaluateStreakRollover()
        readPage(4)
        assertEquals(2, days())
        assertEquals(1, db.streakDao().getDailyLogDirect("2026-12-21")!!.pagesReadCount)

        today = today.plusDays(1)
        readPage(5)
        assertEquals(3, days())
    }

    @Test
    fun missingADayWithoutAFreezeStartsAgain() = runTest {
        repo.optInToStreak()
        readPage(2)
        today = today.plusDays(1); readPage(3)
        assertEquals(2, days())

        today = today.plusDays(2) // skipped a day
        repo.evaluateStreakRollover()
        assertEquals(0, days())
        readPage(4)
        assertEquals(1, days())
    }

    @Test
    fun freezeCanSaveOneMissedDay() = runTest {
        repo.optInToStreak()
        readPage(2)
        today = today.plusDays(1); readPage(3)
        val s = repo.getOrCreateStreak()
        db.streakDao().insertOrUpdateStreak(s.copy(availableFreezeShields = 1))

        today = today.plusDays(2)
        repo.evaluateStreakRollover()
        val status = repo.streakStatus(repo.getOrCreateStreak())
        assertTrue(status is StreakRules.Status.FreezeCanSave)
        assertEquals(2, days()) // not reset while the app asks

        assertTrue(repo.useStreakFreeze())
        assertEquals(0, repo.getOrCreateStreak().availableFreezeShields)
        assertTrue(db.streakDao().getDailyLogDirect(today.minusDays(1).toString())!!.freezeShieldUsed)
        readPage(4)
        assertEquals(3, days())
    }

    @Test
    fun readingAfterAMissedDayUsesTheFreezeByItself() = runTest {
        repo.optInToStreak()
        readPage(2)
        db.streakDao().insertOrUpdateStreak(repo.getOrCreateStreak().copy(availableFreezeShields = 1))
        today = today.plusDays(2)
        readPage(3)
        assertEquals(2, days())
        assertEquals(0, repo.getOrCreateStreak().availableFreezeShields)
    }

    @Test
    fun choosingNotToUseTheFreezeResets() = runTest {
        repo.optInToStreak()
        readPage(2)
        db.streakDao().insertOrUpdateStreak(repo.getOrCreateStreak().copy(availableFreezeShields = 1))
        today = today.plusDays(2)
        repo.letStreakReset()
        assertEquals(0, days())
        assertEquals(1, repo.getOrCreateStreak().availableFreezeShields)
    }

    @Test
    fun twoMissedDaysCannotBeFrozen() = runTest {
        repo.optInToStreak()
        readPage(2)
        db.streakDao().insertOrUpdateStreak(repo.getOrCreateStreak().copy(availableFreezeShields = 1))
        today = today.plusDays(3)
        repo.evaluateStreakRollover()
        assertEquals(0, days())
    }

    @Test
    fun rulesStatus() {
        val d = LocalDate.of(2026, 12, 20)
        assertEquals(StreakRules.Status.DoneToday(4), StreakRules.status("2026-12-20", 4, 0, "", d))
        assertEquals(StreakRules.Status.ReadTodayToKeep(4), StreakRules.status("2026-12-19", 4, 0, "", d))
        assertEquals(StreakRules.Status.Broken(4), StreakRules.status("2026-12-18", 4, 0, "", d))
        assertEquals(StreakRules.Status.FreezeCanSave(4, LocalDate.of(2026, 12, 19)), StreakRules.status("2026-12-18", 4, 1, "", d))
        // freeze used 3 days ago: still cooling down
        assertEquals(StreakRules.Status.Broken(4), StreakRules.status("2026-12-18", 4, 1, "2026-12-17", d))
        assertEquals(StreakRules.Status.None, StreakRules.status("", 0, 0, "", d))
    }
}
