package com.example.util

import android.content.Context
import com.example.data.db.DistributionType
import com.example.data.firebase.FirestoreRoomSnapshot

/**
 * Finds host/admin nudges aimed at this phone's own slots in an online room, each shown once.
 */
object RoomNudges {
    private const val PREFS = "qb_room_nudges_seen"
    /** On the very first look at a slot, only nudges this recent are shown. */
    private const val FRESH_MS = 2 * 60 * 60 * 1000L

    data class Nudge(val fromName: String, val portion: String)

    fun collect(context: Context, roomId: Long, snapshot: FirestoreRoomSnapshot, now: Long = System.currentTimeMillis()): Nudge? {
        val mine = snapshot.myOwnerHash ?: return null
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val nudged = snapshot.participants.filter { p ->
            if (p.ownerTokenHash != mine || p.lastNudgedAt <= 0L) return@filter false
            val key = "$roomId:${p.docId}"
            val seen = prefs.getLong(key, -1L)
            val isNew = if (seen < 0) now - p.lastNudgedAt < FRESH_MS else p.lastNudgedAt > seen
            if (seen < 0 || p.lastNudgedAt > seen) prefs.edit().putLong(key, p.lastNudgedAt).apply()
            isNew
        }
        if (nudged.isEmpty()) return null
        val from = nudged.maxBy { it.lastNudgedAt }.lastNudgedBy.ifBlank { "Your room admin" }
        val guestPrefix = nudged.firstOrNull { it.isGuestEntry }?.let { "${it.name}'s " } ?: "your "
        val portion = when (snapshot.type) {
            DistributionType.AMAL -> {
                val left = nudged.sumOf { (it.allocatedCount - it.completedCount).coerceAtLeast(0) }
                "${guestPrefix}remaining $left"
            }
            else -> {
                val paras = nudged.mapNotNull { it.specificParaNumber }.sorted()
                when {
                    paras.size == 1 -> "${guestPrefix}Para ${paras[0]}"
                    paras.isNotEmpty() -> "${guestPrefix}Paras ${paras.joinToString(", ")}"
                    else -> "${guestPrefix}paras"
                }
            }
        }
        return Nudge(from, portion)
    }
}
