package com.example.domain

import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.data.firebase.FirestoreRoomParticipantDto

/**
 * What other people did in an online room since this phone last looked: finished a para,
 * added to an amal count. Your own slots are left out.
 */
object RoomActivity {

    data class Event(val who: String, val text: String)

    private fun months(csv: String) = csv.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    fun diff(
        type: DistributionType,
        before: List<ParticipantEntity>,
        after: List<FirestoreRoomParticipantDto>,
        myOwnerHash: String?,
        totalTarget: Int
    ): List<Event> {
        // First look at this room (just joined): nothing to compare with yet.
        val known = before.filter { !it.remoteDocId.isNullOrBlank() }.associateBy { it.remoteDocId!! }
        if (known.isEmpty()) return emptyList()

        val events = mutableListOf<Event>()
        for (p in after) {
            if (myOwnerHash != null && p.ownerTokenHash == myOwnerHash) continue
            val old = known[p.docId] ?: continue
            val who = p.name.trim().ifBlank { "Someone" }
            when (type) {
                DistributionType.ONE_TIME_KHATM -> if (p.isCompleted && !old.isCompleted) {
                    events += Event(who, p.specificParaNumber?.let { "$who finished Para $it" } ?: "$who finished their para")
                }
                DistributionType.KHATM -> {
                    val added = months(p.completedMonthsCsv) - months(old.completedCycleMonthsCsv)
                    val paras = added.mapNotNull { it.substringAfter('#', "").toIntOrNull() }.sorted()
                    val wholeMonth = added.any { !it.contains('#') }
                    when {
                        paras.size == 1 && !wholeMonth -> events += Event(who, "$who finished Para ${paras[0]}")
                        paras.size > 1 && !wholeMonth -> events += Event(who, "$who finished Paras ${paras.joinToString(", ")}")
                        wholeMonth -> events += Event(who, "$who finished all their paras this month")
                    }
                }
                DistributionType.AMAL -> {
                    val delta = p.completedCount - old.completedCount
                    if (p.isCompleted && !old.isCompleted) {
                        events += Event(who, "$who finished their share (${p.completedCount})")
                    } else if (delta > 0) {
                        events += Event(who, "$who added $delta")
                    }
                }
            }
        }

        // The whole room just finished (an empty name marks it; it gets its own notification).
        val people = after.map { it.name.trim().lowercase() }.distinct().size
        if (type == DistributionType.ONE_TIME_KHATM) {
            val wasDone = before.count { it.isCompleted }
            val nowDone = after.count { it.isCompleted }
            if (nowDone >= totalTarget && wasDone < totalTarget) {
                events += Event("", "All 30 paras read by $people ${if (people == 1) "person" else "people"}.")
            }
        }
        if (type == DistributionType.AMAL && totalTarget > 0) {
            val was = before.sumOf { if (it.isCompleted) it.allocatedCount else it.completedCount.coerceIn(0, it.allocatedCount) }
            val now = after.sumOf { if (it.isCompleted) it.allocatedCount else it.completedCount.coerceIn(0, it.allocatedCount) }
            if (now >= totalTarget && was < totalTarget) {
                events += Event("", "%,d recited by $people ${if (people == 1) "person" else "people"}.".format(totalTarget))
            }
        }
        return events
    }
}
