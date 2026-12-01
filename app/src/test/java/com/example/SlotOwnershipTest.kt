package com.example

import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.data.db.RoomMode
import com.example.domain.Ownership
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Online rooms decide "mine" from the server owner hash, never from names. */
class SlotOwnershipTest {

    private val online = DistributionEntity(
        id = 1, name = "Family", type = DistributionType.KHATM, roomMode = RoomMode.ONLINE,
        roomPasscode = "QBM-TEST2345", startYear = 2026, startMonth = 12
    )
    private val local = online.copy(roomMode = RoomMode.LOCAL, roomPasscode = null)

    private fun slot(name: String, mine: Boolean, guest: Boolean = false, addedBy: String = "") =
        ParticipantEntity(
            distributionId = 1, name = name, allocatedCount = 1,
            isGuestEntry = guest, addedByProfileName = addedBy, ownedByMe = mine
        )

    @Test
    fun `with no name set, only my own slots are mine`() {
        val room = listOf(slot("Hamza", mine = true), slot("Abbas", mine = false), slot("Ali", mine = false))
        val mine = room.filter { Ownership.isSelf(it, online, profileName = "") }
        assertEquals(listOf("Hamza"), mine.map { it.name })
    }

    @Test
    fun `two people with the same name are told apart`() {
        val me = slot("Ali", mine = true)
        val cousin = slot("Ali", mine = false)
        assertTrue(Ownership.isSelf(me, online, "Ali"))
        assertFalse(Ownership.isSelf(cousin, online, "Ali"))
    }

    @Test
    fun `I can tick my own and my guest's slots, never someone else's`() {
        val grandma = slot("Grandma", mine = true, guest = true)
        val dad = slot("Abbas", mine = false)
        assertTrue(Ownership.isMyGuest(grandma, online, "Hamza"))
        assertTrue(Ownership.canTick(grandma, online))
        assertFalse(Ownership.isMine(dad, online, "Hamza"))
        assertFalse(Ownership.canTick(dad, online))
    }

    @Test
    fun `local rooms are run from one phone, so any slot can be ticked`() {
        val dad = slot("Abbas", mine = true)
        assertTrue(Ownership.canTick(dad, local))
        assertTrue(Ownership.isSelf(slot("Hamza", mine = true), local, "Hamza"))
        assertFalse(Ownership.isSelf(dad, local, "Hamza"))
        assertFalse(Ownership.isSelf(dad, local, ""))
    }
}
