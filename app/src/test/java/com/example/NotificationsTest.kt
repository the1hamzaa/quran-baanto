package com.example

import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.data.firebase.FirestoreRoomParticipantDto
import com.example.data.db.DistributionEntity
import com.example.data.db.RoomMode
import com.example.domain.OwnPortion
import com.example.domain.RoomActivity
import com.example.domain.StreakRules
import com.example.util.StreakReminder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Calendar

class NotificationsTest {

    private fun local(doc: String, name: String, done: Boolean = false, count: Int = 0, months: String = "", para: Int? = null) =
        ParticipantEntity(
            distributionId = 1, name = name, allocatedCount = 10, specificParaNumber = para,
            completedCount = count, isCompleted = done, completedCycleMonthsCsv = months, remoteDocId = doc
        )

    private fun remote(doc: String, name: String, owner: String, done: Boolean = false, count: Int = 0, months: String = "", para: Int? = null) =
        FirestoreRoomParticipantDto(
            docId = doc, ownerTokenHash = owner, name = name, allocatedCount = 10,
            completedCount = count, isCompleted = done, completedMonthsCsv = months, specificParaNumber = para
        )

    @Test
    fun someoneElseFinishingAParaIsReported() {
        val events = RoomActivity.diff(
            DistributionType.ONE_TIME_KHATM,
            before = listOf(local("a", "Amina", para = 12), local("b", "Me", para = 3)),
            after = listOf(remote("a", "Amina", "her", done = true, para = 12), remote("b", "Me", "me", done = true, para = 3)),
            myOwnerHash = "me", totalTarget = 30
        )
        assertEquals(listOf("Amina finished Para 12"), events.map { it.text })
    }

    @Test
    fun firstLookAtARoomSaysNothing() {
        val events = RoomActivity.diff(
            DistributionType.ONE_TIME_KHATM, before = emptyList(),
            after = listOf(remote("a", "Amina", "her", done = true, para = 12)), myOwnerHash = "me", totalTarget = 30
        )
        assertTrue(events.isEmpty())
    }

    @Test
    fun monthlyParasAndAmalCounts() {
        val monthly = RoomActivity.diff(
            DistributionType.KHATM,
            before = listOf(local("a", "Bilal", months = "2026-12#4")),
            after = listOf(remote("a", "Bilal", "him", months = "2026-12#4,2026-12#5")),
            myOwnerHash = "me", totalTarget = 30
        )
        assertEquals(listOf("Bilal finished Para 5"), monthly.map { it.text })

        val amal = RoomActivity.diff(
            DistributionType.AMAL,
            before = listOf(local("a", "Sara", count = 40)),
            after = listOf(remote("a", "Sara", "her", count = 73)),
            myOwnerHash = "me", totalTarget = 1000
        )
        assertEquals(listOf("Sara added 33"), amal.map { it.text })
    }

    @Test
    fun reminderTimeIsTonightOrTomorrow() {
        val now = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 26, 15, 0, 0) }
        val tonight = StreakReminder.nextTrigger(now, 20)
        assertEquals(26, tonight.get(Calendar.DAY_OF_MONTH))
        assertEquals(20, tonight.get(Calendar.HOUR_OF_DAY))

        val late = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 26, 21, 0, 0) }
        assertEquals(27, StreakReminder.nextTrigger(late, 20).get(Calendar.DAY_OF_MONTH))
    }

    @Test
    fun reminderOnlyWhenTheStreakNeedsIt() {
        assertNull(StreakReminder.message(StreakRules.Status.DoneToday(4), optedIn = true))
        assertTrue(StreakReminder.message(StreakRules.Status.ReadTodayToKeep(4), optedIn = true)!!.first.contains("4-day"))
        assertTrue(
            StreakReminder.message(StreakRules.Status.FreezeCanSave(9, LocalDate.of(2026, 12, 25)), optedIn = true)!!
                .second.contains("freeze")
        )
        assertNull(StreakReminder.message(StreakRules.Status.Broken(3), optedIn = false))
    }

    @Test
    fun monthEndReminderOnlyForWhatsLeft() {
        val room = DistributionEntity(id = 1, name = "Family", type = DistributionType.ONE_TIME_KHATM, roomMode = RoomMode.ONLINE, startYear = 2026, startMonth = 12)
        val mine = ParticipantEntity(id = 1, distributionId = 1, name = "Me", allocatedCount = 1, specificParaNumber = 7, ownedByMe = true)
        val theirs = ParticipantEntity(id = 2, distributionId = 1, name = "Amina", allocatedCount = 1, specificParaNumber = 8, ownedByMe = false)
        assertEquals("Para 7", OwnPortion.remaining(room, listOf(mine, theirs)))
        assertNull(OwnPortion.remaining(room, listOf(mine.copy(isCompleted = true), theirs)))

        val amal = room.copy(type = DistributionType.AMAL, totalTarget = 100)
        assertEquals("27 recitations", OwnPortion.remaining(amal, listOf(mine.copy(allocatedCount = 40, completedCount = 13))))

        val dec28 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 28, 9, 30, 0) }
        val dec20 = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 20, 9, 30, 0) }
        assertTrue(com.example.util.MonthEndReminder.isDue(dec28))
        assertTrue(!com.example.util.MonthEndReminder.isDue(dec20))
    }
}
