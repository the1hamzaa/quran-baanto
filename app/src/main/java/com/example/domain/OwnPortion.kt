package com.example.domain

import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import java.util.Calendar

/** What this phone's own slots still have to read in a room, e.g. "Paras 4, 5" or "27 recitations". */
object OwnPortion {
    fun remaining(dist: DistributionEntity, participants: List<ParticipantEntity>, now: Calendar = Calendar.getInstance()): String? {
        val mine = participants.filter { it.ownedByMe }
        if (mine.isEmpty() || dist.isClosedForever) return null
        return when (dist.type) {
            DistributionType.AMAL -> {
                val left = mine.sumOf { (it.allocatedCount - it.completedCount).coerceAtLeast(0) }
                if (left > 0 && mine.any { !it.isCompleted }) "$left ${if (left == 1) "recitation" else "recitations"}" else null
            }
            DistributionType.ONE_TIME_KHATM -> paras(mine.filter { !it.isCompleted }.mapNotNull { it.specificParaNumber })
                ?: if (mine.any { !it.isCompleted }) "your para" else null
            DistributionType.KHATM -> {
                val y = now.get(Calendar.YEAR)
                val m = now.get(Calendar.MONTH) + 1
                if (MonthGate.index(y, m) < MonthGate.index(dist.startYear, dist.startMonth)) return null
                val assignments = RotationEngine.calculateAssignments(
                    MonthGate.allocations(participants), dist.startYear, dist.startMonth, y, m
                )
                val byId = mine.associateBy { it.id }
                val left = assignments.flatMap { a ->
                    val p = byId[a.participantId] ?: return@flatMap emptyList()
                    a.assignedParas.filterNot { p.isParaDoneForMonth(y, m, it) }
                }
                paras(left)
            }
        }
    }

    private fun paras(list: List<Int>): String? {
        val sorted = list.distinct().sorted()
        return when (sorted.size) {
            0 -> null
            1 -> "Para ${sorted[0]}"
            else -> "Paras ${sorted.joinToString(", ")}"
        }
    }
}
