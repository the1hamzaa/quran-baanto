package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class DistributionType {
    KHATM,          // Monthly Rotating 30-Para Qur'an Khatm
    ONE_TIME_KHATM, // One-Time 30-Para Qur'an Khatm (celebrates & auto-cleans up when 30/30 done)
    AMAL            // Custom Amal Recitation (supports Reopen Room with new passcode)
}

enum class RoomMode {
    LOCAL,
    ONLINE
}

@Entity(tableName = "distributions")
data class DistributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: DistributionType = DistributionType.KHATM,
    val roomMode: RoomMode = RoomMode.LOCAL,
    val roomPasscode: String? = null,
    val totalTarget: Int = 30, // 30 for KHATM / ONE_TIME_KHATM, custom integer for AMAL
    val createdTimestamp: Long = System.currentTimeMillis(),
    val startYear: Int,
    val startMonth: Int, // 1..12
    val roundNumber: Int = 1, // Increments when an Amal room is reopened
    val isClosedForever: Boolean = false, // True when a One-Time Khatm completes all 30 Paras and prunes row data
    val closedSummaryText: String? = null, // Lightweight summary kept after One-Time Khatm auto-cleanup
    val completedTimestamp: Long? = null,
    val hasPendingSync: Boolean = false, // True when offline changes need to be flushed to Firestore
    val lastModifiedTimestamp: Long = System.currentTimeMillis(),
    val lastSyncedTimestamp: Long = 0L,
    val isHost: Boolean = true, // True if created by current user on this device, false if joined via code
    // True when the room's host has granted this user admin rights (verified by the server).
    @ColumnInfo(defaultValue = "0") val isCoAdmin: Boolean = false
) {
    val isOnline: Boolean
        get() = roomMode == RoomMode.ONLINE
}

@Entity(
    tableName = "participants",
    foreignKeys = [
        ForeignKey(
            entity = DistributionEntity::class,
            parentColumns = ["id"],
            childColumns = ["distributionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("distributionId")]
)
data class ParticipantEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val distributionId: Long,
    val name: String,
    val allocatedCount: Int, // Number of Paras (for KHATM) or Recitations (for AMAL) or 1 (for ONE_TIME_KHATM)
    val displayOrder: Int = 0,
    val specificParaNumber: Int? = null, // 1..30 for ONE_TIME_KHATM first-come-first-served Para claims
    val completedCount: Int = 0, // Tactile recitation counter progress (0..allocatedCount) for AMAL
    val isCompleted: Boolean = false, // Completion tickmark for ONE_TIME_KHATM and AMAL
    val completedCycleMonthsCsv: String = "", // Comma-separated "YYYY-M" keys for Monthly KHATM completion
    val isGuestEntry: Boolean = false, // True if claimed on behalf of an elderly family member / guest (e.g. Grandma)
    val addedByProfileName: String = "",
    val isPinned: Boolean = false, // Pin My Paras to the top of the room view
    val isAdmin: Boolean = false, // Admin powers assigned by host
    val hasPendingSync: Boolean = false, // True when local offline updates are waiting to sync to Firestore
    val lastModifiedTimestamp: Long = System.currentTimeMillis(),
    val updatedAtTimestamp: Long = System.currentTimeMillis(),
    // Firestore document id of this slot. Kept so renaming a member updates the same cloud entry
    // instead of creating a duplicate.
    val remoteDocId: String? = null,
    // True when this phone claimed the slot (for itself or for a guest). In online rooms this comes
    // from the server's owner hash, so it never depends on names. Only owned slots can be ticked.
    @ColumnInfo(defaultValue = "0") val ownedByMe: Boolean = true,
    // Online rooms: the server's owner hash for this slot. Slots with the same key belong to the
    // same person, whatever names they were given. Null for local rooms.
    val ownerKey: String? = null
) {
    val isGuest: Boolean
        get() = isGuestEntry

    fun isCompletedForMonth(year: Int, month: Int): Boolean {
        if (completedCycleMonthsCsv.isBlank()) return false
        val key = "$year-$month"
        return completedCycleMonthsCsv.split(",").any { it.trim() == key }
    }

    fun withToggledMonthCompletion(year: Int, month: Int): ParticipantEntity {
        val key = "$year-$month"
        val currentSet = completedCycleMonthsCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableSet()
        if (currentSet.contains(key)) {
            currentSet.remove(key)
        } else {
            currentSet.add(key)
        }
        return copy(completedCycleMonthsCsv = currentSet.joinToString(","))
    }

    // Per-para completion in monthly khatms. Stored in the same CSV: "2026-12" means the whole
    // share is done that month; "2026-12#5" means only Para 5 is done so far. When every para of
    // the share is done the entries collapse back to "2026-12", so older versions still read it.

    /** True when [para] is read for that month (the whole share, or that para on its own). */
    fun isParaDoneForMonth(year: Int, month: Int, para: Int): Boolean {
        if (completedCycleMonthsCsv.isBlank()) return false
        val keys = completedCycleMonthsCsv.split(",").map { it.trim() }
        return "$year-$month" in keys || "$year-$month#$para" in keys
    }

    /**
     * Ticks or unticks one para of this month's share ([monthParas]). Keeps only the last few
     * months so the synced text stays short.
     */
    fun withToggledParaCompletion(year: Int, month: Int, para: Int, monthParas: List<Int>): ParticipantEntity {
        val whole = "$year-$month"
        val keys = completedCycleMonthsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        val doneParas = if (whole in keys) monthParas.toMutableSet()
            else keys.mapNotNull { k -> k.takeIf { it.startsWith("$whole#") }?.substringAfter('#')?.toIntOrNull() }.toMutableSet()
        if (para in doneParas) doneParas.remove(para) else doneParas.add(para)

        keys.removeAll { it == whole || it.startsWith("$whole#") }
        if (monthParas.isNotEmpty() && doneParas.containsAll(monthParas)) {
            keys.add(whole)
        } else {
            doneParas.sorted().forEach { keys.add("$whole#$it") }
        }
        return copy(completedCycleMonthsCsv = pruneMonths(keys, keep = 4).joinToString(","))
    }

    private fun pruneMonths(keys: List<String>, keep: Int): List<String> {
        fun monthIndex(k: String): Int? {
            val ym = k.substringBefore('#').split('-')
            val y = ym.getOrNull(0)?.toIntOrNull() ?: return null
            val m = ym.getOrNull(1)?.toIntOrNull() ?: return null
            return y * 12 + m
        }
        val recent = keys.mapNotNull { monthIndex(it) }.distinct().sortedDescending().take(keep).toSet()
        return keys.filter { monthIndex(it) in recent }
    }
}
