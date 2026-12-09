package com.example

import com.example.data.db.ParticipantEntity
import com.example.domain.ParticipantAllocation
import com.example.domain.RotationEngine
import com.example.ui.distribution.adminMemberKey
import com.example.ui.distribution.buildRoster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RosterAndAdminKeyTest {

    private val ownerA = "a".repeat(64)
    private val ownerB = "b".repeat(64)

    private fun slot(id: Long, name: String, count: Int, owner: String?, guest: Boolean = false, csv: String = "") =
        ParticipantEntity(
            id = id, distributionId = 1, name = name, allocatedCount = count, displayOrder = id.toInt(),
            isGuestEntry = guest, ownerKey = owner, completedCycleMonthsCsv = csv
        )

    @Test
    fun twoPeopleWithTheSameNameStaySeparateInAdmin() {
        val ali1 = slot(1, "Ali", 15, ownerA)
        val ali2 = slot(2, "Ali", 15, ownerB)
        assertNotEquals(adminMemberKey(ali1), adminMemberKey(ali2))
    }

    @Test
    fun onePersonsSlotsGroupTogetherButTheirGuestsDont() {
        val me1 = slot(1, "Hamza", 5, ownerA)
        val me2 = slot(2, "Hamza", 5, ownerA)
        val nani = slot(3, "Nani", 5, ownerA, guest = true)
        assertEquals(adminMemberKey(me1), adminMemberKey(me2))
        assertNotEquals(adminMemberKey(me1), adminMemberKey(nani))
    }

    @Test
    fun localSlotsFallBackToName() {
        assertEquals(adminMemberKey(slot(1, "Ammi", 10, null)), adminMemberKey(slot(2, " ammi ", 10, null)))
    }

    @Test
    fun rosterListsEveryReaderWithTheirReadCount() {
        val people = listOf(
            slot(1, "Hamza", 10, ownerA, csv = "2026-10"),
            slot(2, "Ali", 10, ownerB, csv = "2026-10#11"),
            slot(3, "Ali", 10, "c".repeat(64))
        )
        val allocs = people.map { ParticipantAllocation(id = it.id, name = it.name, count = it.allocatedCount, displayOrder = it.displayOrder) }
        val assignments = RotationEngine.calculateAssignments(allocs, 2026, 10, 2026, 10)
        val rows = buildRoster(people, assignments, 2026, 10) { it.id == 1L }
        assertEquals(3, rows.size)
        assertEquals(10, rows[0].readCount)
        assertTrue(rows[0].isMine)
        assertEquals(1, rows[1].readCount)
        assertEquals(0, rows[2].readCount)
    }
}
