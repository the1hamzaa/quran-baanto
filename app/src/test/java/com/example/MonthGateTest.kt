package com.example

import com.example.data.db.ParticipantEntity
import com.example.domain.MonthGate
import com.example.domain.ParticipantAllocation
import com.example.domain.RotationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MonthGateTest {

    // Two people, 15 paras each. Room starts October 2026.
    private val allocs = listOf(
        ParticipantAllocation(id = 1, name = "A", count = 15, displayOrder = 0),
        ParticipantAllocation(id = 2, name = "B", count = 15, displayOrder = 1)
    )

    private fun assignments(y: Int, m: Int) =
        RotationEngine.calculateAssignments(allocs, startYear = 2026, startMonth = 10, targetYear = y, targetMonth = m)

    private fun person(id: Long, csv: String) =
        ParticipantEntity(id = id, distributionId = 1, name = "P$id", allocatedCount = 15, displayOrder = id.toInt() - 1, completedCycleMonthsCsv = csv)

    private fun open(a: String, b: String, nowY: Int = 2026, nowM: Int = 12) =
        MonthGate.openMonth(2026, 10, nowY, nowM, listOf(person(1, a), person(2, b))) { y, m -> assignments(y, m) }

    @Test
    fun noTicksOpensTheStartMonth() {
        assertEquals(2026 to 10, open("", ""))
    }

    @Test
    fun nextMonthOpensOnlyWhenEveryoneFinished() {
        // A finished October, B didn't: October stays open even though it's December.
        assertEquals(2026 to 10, open("2026-10", ""))
        assertEquals(2026 to 11, open("2026-10", "2026-10"))
    }

    @Test
    fun partlyReadMonthIsNotFinished() {
        val octA = assignments(2026, 10).first { it.participantId == 1L }.assignedParas
        val partial = octA.dropLast(1).joinToString(",") { "2026-10#$it" }
        assertEquals(2026 to 10, open(partial, "2026-10"))
        val full = octA.joinToString(",") { "2026-10#$it" }
        assertEquals(2026 to 11, open(full, "2026-10"))
    }

    @Test
    fun neverOpensAheadOfTheCalendar() {
        assertEquals(2026 to 12, open("2026-10,2026-11,2026-12", "2026-10,2026-11,2026-12"))
    }

    @Test
    fun aLaterTickMeansEarlierMonthsWereFinished() {
        // Old ticks get trimmed, and rooms ticked before 4.1.1 skipped months: either way a tick in
        // November means October was done.
        assertEquals(2026 to 11, open("2026-11", ""))
    }

    @Test
    fun monthFinishedNeedsEveryAssignedPara() {
        val people = listOf(person(1, "2026-10"), person(2, "2026-10"))
        assertTrue(MonthGate.isMonthFinished(2026, 10, people, assignments(2026, 10)))
        assertFalse(MonthGate.isMonthFinished(2026, 10, people, emptyList()))
    }

    @Test
    fun indexRoundTrips() {
        listOf(2026 to 1, 2026 to 12, 2027 to 6).forEach { (y, m) ->
            assertEquals(y to m, MonthGate.fromIndex(MonthGate.index(y, m)))
        }
    }
}
