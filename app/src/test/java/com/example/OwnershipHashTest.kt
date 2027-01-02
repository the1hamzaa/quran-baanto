package com.example

import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.data.firebase.FirebaseCoreManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The owner hash is recomputed by the server (`ownerHash()` in server/src/util.ts), so the app's version must match
 * it exactly or nobody could manage their own rooms. These vectors are the same ones used in
 * server/test/helpers.ts (sha256 of the same strings, lower-case hex).
 */
class OwnershipHashTest {

    private val roomId = "002b8118bb071cf8a1881d96a43680bb609cd603c7def2e4acb58f30e73855ee"

    @Test
    fun roomCapabilityIdMatchesRulesTestVector() {
        assertEquals(roomId, FirebaseCoreManager.roomCapabilityDocId(" qbm-test2345 "))
    }

    @Test
    fun ownerHashMatchesRulesFormat() {
        assertEquals(
            "f80d2baf577e5c09e4a56df5db1484f0abb8503c270abcf3971a989d63c04da6",
            FirebaseCoreManager.ownerHashForRoom("host-uid", roomId)
        )
    }

    @Test
    fun sameUserGetsDifferentHashInDifferentRooms() {
        val otherRoom = FirebaseCoreManager.roomCapabilityDocId("QBA-OTHER234")
        assertNotEquals(
            FirebaseCoreManager.ownerHashForRoom("host-uid", roomId),
            FirebaseCoreManager.ownerHashForRoom("host-uid", otherRoom)
        )
    }

    @Test
    fun renamedMemberKeepsTheSameCloudSlot() {
        val synced = ParticipantEntity(distributionId = 1, name = "Ali", allocatedCount = 2, displayOrder = 3, remoteDocId = "slot_3_ali")
        val renamed = synced.copy(name = "Ali Raza")
        assertEquals("slot_3_ali", FirebaseCoreManager.participantDocId(DistributionType.KHATM, renamed))
        // A slot that was never synced still gets the generated id.
        val fresh = renamed.copy(remoteDocId = null)
        assertEquals("slot_3_ali_raza", FirebaseCoreManager.participantDocId(DistributionType.KHATM, fresh))
    }
}
