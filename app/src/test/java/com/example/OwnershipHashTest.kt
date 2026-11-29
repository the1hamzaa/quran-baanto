package com.example

import com.example.data.firebase.FirebaseCoreManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The owner hash is recomputed by firestore.rules (`ownerHash()`), so the app's version must match
 * it exactly or nobody could manage their own rooms. These vectors are the same ones used in
 * firestore-tests/rules.test.mjs (sha256 of the same strings, lower-case hex).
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
}
