package com.example.domain

import com.example.data.db.ParticipantEntity

/**
 * Monthly khatm rooms move on together: the next month only opens once everyone has finished
 * the month before it.
 *
 *  - The open month is the earliest month (from the room's start) that isn't finished by
 *    everyone, but never later than the current calendar month.
 *  - Paras can only be ticked in the open month. Earlier months are finished and view-only;
 *    later months are a view-only preview.
 *
 * Saved ticks only keep a few months per person. That's safe here: a person can only tick a
 * month once every earlier month was finished, so any tick in a later month also proves the
 * earlier months were done. It also means rooms ticked before 4.1.1 open at their latest
 * ticked month instead of jumping back to old months.
 */
object MonthGate {

    fun index(year: Int, month: Int): Int = year * 12 + (month - 1)

    fun fromIndex(index: Int): Pair<Int, Int> = (index / 12) to (index % 12 + 1)

    /** Latest month anyone in the room has ticked, as an [index]. */
    fun latestTickedIndex(participants: List<ParticipantEntity>): Int? =
        participants.flatMap { p ->
            p.completedCycleMonthsCsv.split(",").mapNotNull { raw ->
                val ym = raw.trim().substringBefore('#').split('-')
                val y = ym.getOrNull(0)?.toIntOrNull()
                val m = ym.getOrNull(1)?.toIntOrNull()
                if (y != null && m != null && m in 1..12) index(y, m) else null
            }
        }.maxOrNull()

    /** True when every para given out for this month has been ticked by its reader. */
    fun isMonthFinished(
        year: Int,
        month: Int,
        participants: List<ParticipantEntity>,
        assignments: List<ParaAssignment>
    ): Boolean {
        if (assignments.isEmpty()) return false
        val byId = participants.associateBy { it.id }
        return assignments.all { a ->
            val p = byId[a.participantId] ?: return@all false
            a.assignedParas.all { para -> p.isParaDoneForMonth(year, month, para) }
        }
    }

    /**
     * The month people can tick right now. [assignmentsFor] gives everyone's paras for a month.
     */
    fun openMonth(
        startYear: Int,
        startMonth: Int,
        nowYear: Int,
        nowMonth: Int,
        participants: List<ParticipantEntity>,
        assignmentsFor: (year: Int, month: Int) -> List<ParaAssignment>
    ): Pair<Int, Int> {
        val start = index(startYear, startMonth)
        val cap = maxOf(index(nowYear, nowMonth), start)
        val from = maxOf(start, latestTickedIndex(participants) ?: start)
        if (from >= cap) return fromIndex(cap)
        for (i in from until cap) {
            val (y, m) = fromIndex(i)
            if (!isMonthFinished(y, m, participants, assignmentsFor(y, m))) return y to m
        }
        return fromIndex(cap)
    }
}
