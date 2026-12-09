package com.example

import com.example.domain.ParticipantAllocation
import com.example.domain.RotationEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Monthly khatm rule: everyone continues right after what they read, wrapping 30 -> 1. */
class RotationEngineTest {

    private fun month(participants: List<ParticipantAllocation>, offset: Int) =
        RotationEngine.calculateAssignments(participants, 2026, 1, 2026 + offset / 12, offset % 12 + 1)

    private fun paras(participants: List<ParticipantAllocation>, offset: Int, id: Long) =
        month(participants, offset).first { it.participantId == id }.assignedParas

    @Test
    fun equalSharesContinueOnEachMonth() {
        val group = (1..15).map { ParticipantAllocation(id = it.toLong(), name = "P$it", count = 2, displayOrder = it) }
        assertEquals(listOf(1, 2), paras(group, 0, 1))
        assertEquals(listOf(3, 4), paras(group, 1, 1))
        assertEquals(listOf(5, 6), paras(group, 2, 1))
        // Last person wraps 30 -> 1
        assertEquals(listOf(29, 30), paras(group, 0, 15))
        assertEquals(listOf(1, 2), paras(group, 1, 15))
    }

    @Test
    fun screenshotGroupHamzaGoesFromOneTwoToThreeFour() {
        // The family group from testing: mostly 2 paras each.
        val shares = listOf(2, 2, 2, 3, 1, 2, 3, 2, 3, 3, 3, 4)
        val group = shares.mapIndexed { i, c -> ParticipantAllocation(id = i + 1L, name = "P${i + 1}", count = c, displayOrder = i + 1) }
        assertEquals(30, shares.sum())
        assertEquals(listOf(1, 2), paras(group, 0, 1))
        // Smallest share is 1, so the whole group moves on by 1 (mixed shares).
        assertEquals(listOf(2, 3), paras(group, 1, 1))
    }

    @Test
    fun everyMonthCoversAll30ParasOnceWithNoOverlaps() {
        val groups = listOf(
            listOf(5, 7, 8, 10),
            listOf(2, 1, 2, 2, 2, 2, 2, 1, 2, 3, 2, 3, 3, 3),
            RotationEngine.computeFairSlotSizes(7),
            List(30) { 1 }
        )
        for (shares in groups) {
            val group = shares.mapIndexed { i, c -> ParticipantAllocation(id = i + 1L, name = "P${i + 1}", count = c, displayOrder = i + 1) }
            for (m in 0 until 40) {
                val all = month(group, m).flatMap { it.assignedParas }
                assertEquals(30, all.size)
                assertEquals((1..30).toSet(), all.toSet())
            }
        }
    }

    @Test
    fun everyoneMovesByTheSameStepEachMonth() {
        val group = listOf(3, 3, 4, 2, 3, 5, 5, 5).mapIndexed { i, c ->
            ParticipantAllocation(id = i + 1L, name = "P${i + 1}", count = c, displayOrder = i + 1)
        }
        val step = RotationEngine.monthlyStep(group)
        assertEquals(2, step)
        for (m in 0 until 20) {
            val cur = month(group, m); val next = month(group, m + 1)
            for (p in group) {
                val a = cur.first { it.participantId == p.id }.startPara
                val b = next.first { it.participantId == p.id }.startPara
                assertEquals((a - 1 + step) % 30 + 1, b)
            }
        }
    }

    @Test
    fun chosenParasAreKeptInMonthOneAndAdvance() {
        // Online room where people picked their own paras (not all 30 taken).
        val group = listOf(
            ParticipantAllocation(id = 1, name = "A", count = 2, specificParas = listOf(5, 6)),
            ParticipantAllocation(id = 2, name = "B", count = 2, specificParas = listOf(1, 2))
        )
        assertEquals(listOf(5, 6), paras(group, 0, 1))
        assertEquals(listOf(7, 8), paras(group, 1, 1))
        assertEquals(listOf(3, 4), paras(group, 1, 2))
    }

    @Test
    fun wrapsAcrossThirtyToOne() {
        val group = listOf(ParticipantAllocation(id = 1, name = "A", count = 2, specificParas = listOf(29, 30)))
        assertEquals(listOf(1, 2), paras(group, 1, 1))
        val g2 = listOf(ParticipantAllocation(id = 1, name = "A", count = 3, specificParas = listOf(29, 30, 1)))
        assertEquals(listOf(29, 30, 1), paras(g2, 0, 1))
        assertTrue(paras(g2, 1, 1) == listOf(2, 3, 4))
    }
}
