package com.example

import com.example.data.db.StreakEntity
import com.example.ui.streak.FreezeState
import com.example.ui.streak.freezeStateOf
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class StreakFreezeStateTest {
    private val today = LocalDate.of(2026, 12, 9)

    @Test
    fun earningShowsAdsWatched() {
        assertEquals(FreezeState.Earning(2), freezeStateOf(StreakEntity(pendingAdViewsForNextShield = 2), today))
    }

    @Test
    fun heldFreezeIsReady() {
        assertEquals(FreezeState.Ready, freezeStateOf(StreakEntity(availableFreezeShields = 1), today))
    }

    @Test
    fun recentlyUsedFreezeIsOnCooldown() {
        assertEquals(FreezeState.Cooldown(4), freezeStateOf(StreakEntity(lastFreezeShieldUsedDate = "2026-12-06"), today))
        assertEquals(FreezeState.Earning(0), freezeStateOf(StreakEntity(lastFreezeShieldUsedDate = "2026-12-01"), today))
    }
}
