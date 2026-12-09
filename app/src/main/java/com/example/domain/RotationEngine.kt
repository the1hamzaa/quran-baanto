package com.example.domain

/**
 * Represents a participant's allocated share of Paras in a Khatm distribution.
 */
data class ParticipantAllocation(
    val id: Long = 0,
    val name: String,
    val count: Int,
    val displayOrder: Int = 0,
    val uid: String = java.util.UUID.randomUUID().toString(),
    val specificParas: List<Int> = emptyList()
)

/**
 * Represents the computed Para assignment for a specific participant in a given month.
 *
 * Guarantees:
 * - [startPara] and [endPara] are strictly within 1..30.
 * - Supports circular wrapping across 30 -> 1 (e.g. 30, 1 or 29, 30, 1).
 * - [assignedParas] contains no duplicates and has size == [allocatedCount].
 */
data class ParaAssignment(
    val participantId: Long,
    val participantName: String,
    val allocatedCount: Int,
    val startPara: Int, // 1..30
    val endPara: Int    // 1..30
) {
    init {
        require(startPara in 1..RotationEngine.TOTAL_QURAN_PARAS) {
            "startPara must be between 1 and 30, got $startPara"
        }
        require(endPara in 1..RotationEngine.TOTAL_QURAN_PARAS) {
            "endPara must be between 1 and 30, got $endPara"
        }
    }

    /**
     * Complete list of assigned Para numbers (1..30) in contiguous circular reading order.
     * When startPara > endPara, wraps across 30 -> 1 (e.g. 30, 1 or 29, 30, 1).
     */
    val assignedParas: List<Int>
        get() {
            return if (startPara <= endPara) {
                (startPara..endPara).toList()
            } else {
                (startPara..RotationEngine.TOTAL_QURAN_PARAS).toList() + (1..endPara).toList()
            }
        }

    /**
     * Clean, human-readable display string for the assigned Paras.
     * If a single Para is assigned, displays just the number (e.g. "Para 30" or "Para 1"),
     * never a redundant range like "30-30" or "1-1".
     */
    val displayRangeText: String
        get() = when {
            allocatedCount == 1 || startPara == endPara -> "Para $startPara"
            else -> "Paras $startPara–$endPara"
        }

    /**
     * Compact pill label e.g. "Paras 1–6" or "Para 12" or "Paras 30–1".
     */
    val compactRangeLabel: String
        get() = displayRangeText

    /**
     * Comma-separated paras string e.g. "1, 2" or "11" or "3, 4, 5" or "30, 1".
     */
    val commaSeparatedParas: String
        get() = assignedParas.joinToString(", ")

    /**
     * Name-first formatted line ordered by ascending Para e.g. "Abbas:        1, 2".
     */
    val nameFirstSummaryLine: String
        get() = formatAlignedLine(targetNameColumnWidth = 14)

    /**
     * Formats "Name:        1, 2" with clean column alignment for WhatsApp / messaging apps.
     */
    fun formatAlignedLine(
        targetNameColumnWidth: Int = 14,
        extraSuffix: String = ""
    ): String {
        val cleanName = participantName.trim()
        val label = if (cleanName.endsWith(":") || cleanName.endsWith(".")) cleanName else "$cleanName:"
        val paddedName = label.padEnd((targetNameColumnWidth).coerceAtLeast(label.length + 2), ' ')
        return "$paddedName$commaSeparatedParas$extraSuffix"
    }

    /**
     * Legacy alias kept for compatibility, now returning Name-first format.
     */
    val paraFirstSummaryLine: String
        get() = "$participantName: $commaSeparatedParas"
}

/**
 * Monthly khatm rotation: a circular queue of the 30 paras.
 *
 * Month 1: each person reads the paras they were given (their chosen paras, or in list order).
 * Every following month, everyone moves forward by the same step and continues right after what
 * they read, wrapping 30 -> 1. The step is the group's smallest share, so:
 * - when everyone has the same share (the usual case), each person picks up exactly where they
 *   left off: 1-2, then 3-4, then 5-6 ... and nobody ever overlaps;
 * - with mixed shares (2, 3, 1 ...) everyone still moves together and nobody overlaps, the larger
 *   shares re-reading part of last month's paras.
 * Because everyone moves by the same amount, two people can never get the same para.
 */
object RotationEngine {

    const val TOTAL_QURAN_PARAS = 30

    private fun posMod(value: Int, mod: Int): Int = ((value % mod) + mod) % mod

    val paraFirstComparator: Comparator<ParaAssignment> =
        compareBy<ParaAssignment> { it.assignedParas.minOrNull() ?: it.startPara }
            .thenBy { it.assignedParas.firstOrNull() ?: it.startPara }
            .thenBy { it.participantName.lowercase() }

    /** True when the shares add up to exactly 30 paras and every share is valid. */
    fun isValid30Allocation(participants: List<ParticipantAllocation>): Boolean {
        if (participants.isEmpty() || participants.size > TOTAL_QURAN_PARAS) return false
        val total = participants.sumOf { it.count }
        val allPositive = participants.all { it.count in 1..TOTAL_QURAN_PARAS && it.name.isNotBlank() }
        return total == TOTAL_QURAN_PARAS && allPositive
    }

    /**
     * Balanced share sizes for [memberCount] people adding up to 30: the first (30 % n) people
     * get one extra para.
     */
    fun computeFairSlotSizes(memberCount: Int): List<Int> {
        if (memberCount <= 0) return emptyList()
        val clampedCount = memberCount.coerceAtMost(TOTAL_QURAN_PARAS)
        val base = TOTAL_QURAN_PARAS / clampedCount
        val remainder = TOTAL_QURAN_PARAS % clampedCount
        return List(clampedCount) { index -> base + if (index < remainder) 1 else 0 }
    }

    /** Month 1 ranges for each person in list order, for previews while editing. */
    fun previewInitialRanges(participants: List<ParticipantAllocation>): List<IntRange?> {
        var currentPara = 1
        return participants.map { p ->
            if (p.count <= 0 || currentPara > TOTAL_QURAN_PARAS) {
                null
            } else {
                val start = currentPara
                val end = (currentPara + p.count - 1).coerceAtMost(TOTAL_QURAN_PARAS)
                currentPara = end + 1
                start..end
            }
        }
    }

    /** How far everyone moves each month: the smallest share in the group (at least 1). */
    fun monthlyStep(participants: List<ParticipantAllocation>): Int =
        participants.filter { it.count > 0 }.minOfOrNull { it.count }?.coerceIn(1, TOTAL_QURAN_PARAS) ?: 1

    /** Each person's first para in month 1: their chosen para, else the next free one in list order. */
    private fun initialStarts(sorted: List<ParticipantAllocation>): Map<Long, Int> {
        val occupied = mutableSetOf<Int>()
        val starts = mutableMapOf<Long, Int>()
        for (p in sorted) {
            val explicit = p.specificParas.firstOrNull()?.takeIf { it in 1..TOTAL_QURAN_PARAS } ?: continue
            starts[p.id] = explicit
            for (o in 0 until p.count) occupied.add(posMod(explicit - 1 + o, TOTAL_QURAN_PARAS) + 1)
        }
        var nextFree = 1
        for (p in sorted) {
            if (p.id in starts) continue
            while (nextFree <= TOTAL_QURAN_PARAS && nextFree in occupied) nextFree++
            val start = ((nextFree - 1) % TOTAL_QURAN_PARAS) + 1
            starts[p.id] = start
            for (o in 0 until p.count) occupied.add(posMod(start - 1 + o, TOTAL_QURAN_PARAS) + 1)
            nextFree = posMod(start - 1 + p.count, TOTAL_QURAN_PARAS) + 1
        }
        return starts
    }

    /**
     * Everyone's paras for [targetYear]/[targetMonth], in the room that started in
     * [startYear]/[startMonth]. Ordered from Para 1 to Para 30.
     */
    fun calculateAssignments(
        participants: List<ParticipantAllocation>,
        startYear: Int,
        startMonth: Int,
        targetYear: Int,
        targetMonth: Int,
        customShiftStep: Int? = null
    ): List<ParaAssignment> {
        val active = participants.filter { it.count > 0 }
        if (active.isEmpty()) return emptyList()

        // People with chosen paras keep them; everyone else follows in list order.
        val sorted = active.sortedWith(
            compareBy<ParticipantAllocation> { it.specificParas.firstOrNull() ?: Int.MAX_VALUE }
                .thenBy { it.displayOrder }
                .thenBy { it.id }
        )
        val starts = initialStarts(sorted)
        val monthOffset = (targetYear - startYear) * 12 + (targetMonth - startMonth)
        val step = customShiftStep ?: monthlyStep(sorted)

        return sorted.map { p ->
            val start = posMod((starts[p.id] ?: 1) - 1 + monthOffset * step, TOTAL_QURAN_PARAS) + 1
            val end = posMod(start - 1 + p.count - 1, TOTAL_QURAN_PARAS) + 1
            ParaAssignment(
                participantId = p.id,
                participantName = p.name,
                allocatedCount = p.count,
                startPara = start,
                endPara = end
            )
        }.sortedWith(paraFirstComparator)
    }
}
