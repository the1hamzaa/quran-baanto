package com.example.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The daily streak's rules in one place.
 *
 *  - Reading at least one page counts the day.
 *  - Reading on the day after your last day adds one. Missing a day breaks the streak,
 *    unless a streak freeze covers that one missed day.
 *  - A freeze can cover exactly one missed day (yesterday), once every [FREEZE_COOLDOWN_DAYS].
 */
object StreakRules {
    const val FREEZE_COOLDOWN_DAYS = 7L

    sealed interface Status {
        /** No streak yet. */
        data object None : Status
        /** Today already counts. */
        data class DoneToday(val days: Int) : Status
        /** Yesterday counted; read today to keep it. */
        data class ReadTodayToKeep(val days: Int) : Status
        /** Yesterday was missed, and a freeze can save the streak. */
        data class FreezeCanSave(val days: Int, val missedDay: LocalDate) : Status
        /** The streak ended. */
        data class Broken(val wasDays: Int) : Status
    }

    fun parse(date: String): LocalDate? = runCatching { LocalDate.parse(date) }.getOrNull()

    fun freezeCooldownOver(lastUsed: String, today: LocalDate): Boolean {
        val used = parse(lastUsed) ?: return true
        return ChronoUnit.DAYS.between(used, today) >= FREEZE_COOLDOWN_DAYS
    }

    fun status(
        lastCompletedDate: String,
        currentDays: Int,
        freezes: Int,
        lastFreezeUsed: String,
        today: LocalDate
    ): Status {
        val last = parse(lastCompletedDate) ?: return Status.None
        if (currentDays <= 0) return Status.None
        return when (ChronoUnit.DAYS.between(last, today)) {
            0L -> Status.DoneToday(currentDays)
            1L -> Status.ReadTodayToKeep(currentDays)
            2L -> if (freezes > 0 && freezeCooldownOver(lastFreezeUsed, today)) {
                Status.FreezeCanSave(currentDays, today.minusDays(1))
            } else {
                Status.Broken(currentDays)
            }
            else -> if (last.isAfter(today)) Status.DoneToday(currentDays) else Status.Broken(currentDays)
        }
    }

    /** The streak after reading today. */
    fun daysAfterReading(lastCompletedDate: String, currentDays: Int, today: LocalDate): Int {
        val last = parse(lastCompletedDate) ?: return 1
        return when (ChronoUnit.DAYS.between(last, today)) {
            0L -> currentDays.coerceAtLeast(1)
            1L -> currentDays + 1
            else -> if (last.isAfter(today)) currentDays.coerceAtLeast(1) else 1
        }
    }
}
