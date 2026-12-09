package com.example.ui.distribution

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.ParticipantEntity
import com.example.domain.ParaAssignment
import com.example.ui.components.WaveDivider
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

/** One reader in the roster: their name, this month's paras and how many are read. */
internal data class RosterRow(
    val name: String,
    val paras: List<Int>,
    val readCount: Int,
    val isMine: Boolean
)

/**
 * Everyone's paras for one month, one row per reader. Slots with the same owner and name
 * (someone holding two shares) are shown together.
 */
internal fun buildRoster(
    participants: List<ParticipantEntity>,
    assignments: List<ParaAssignment>,
    year: Int,
    month: Int,
    isMine: (ParticipantEntity) -> Boolean
): List<RosterRow> {
    val byId = participants.associateBy { it.id }
    return assignments
        .mapNotNull { a -> byId[a.participantId]?.let { it to a } }
        .groupBy { (p, _) -> (p.ownerKey ?: "id:${p.id}") to p.name.trim().lowercase() }
        .values
        .map { slots ->
            val first = slots.first().first
            val paras = slots.flatMap { (_, a) -> a.assignedParas }
            val read = slots.sumOf { (p, a) -> a.assignedParas.count { p.isParaDoneForMonth(year, month, it) } }
            RosterRow(
                name = first.name.trim().ifBlank { "Reader" },
                paras = paras,
                readCount = read,
                isMine = slots.any { (p, _) -> isMine(p) }
            )
        }
        .sortedBy { it.paras.minOrNull() ?: 99 }
}

private fun parasText(paras: List<Int>): String {
    if (paras.size == 1) return "Para ${paras.first()}"
    // Show a run like 29, 30, 1 as "Paras 29–1" only when it's one unbroken run.
    val contiguous = paras.zipWithNext().all { (a, b) -> b == a % 30 + 1 }
    return if (contiguous) "Paras ${paras.first()}–${paras.last()}" else "Paras ${paras.joinToString(", ")}"
}

/** Read-only list of who reads which paras this month. Nobody can tick from here. */
@Composable
fun EveryoneParasDialog(
    monthTitle: String,
    participants: List<ParticipantEntity>,
    assignments: List<ParaAssignment>,
    year: Int,
    month: Int,
    isMine: (ParticipantEntity) -> Boolean,
    onDismiss: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val rows = remember(participants, assignments, year, month) {
        buildRoster(participants, assignments, year, month, isMine)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.background,
        title = {
            Column {
                Text(
                    "Everyone's paras",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 24.sp,
                    color = colors.text
                )
                Text(
                    monthTitle,
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .testTag("everyone_paras_list")
            ) {
                if (rows.isEmpty()) {
                    Text(
                        "No one has chosen paras yet.",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = colors.onSurfaceVariant
                    )
                }
                rows.forEachIndexed { i, row ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (row.isMine) "${row.name} (You)" else row.name,
                                fontFamily = FrauncesFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 17.sp,
                                color = colors.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = parasText(row.paras),
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                color = colors.pineText
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        val total = row.paras.size
                        Text(
                            text = when {
                                total > 0 && row.readCount >= total -> "Read ✓"
                                row.readCount > 0 -> "${row.readCount} of $total read"
                                else -> "Not yet"
                            },
                            fontFamily = InterFontFamily,
                            fontWeight = if (row.readCount >= total) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.sp,
                            color = if (total > 0 && row.readCount >= total) colors.pineText else colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    if (i < rows.lastIndex) WaveDivider(modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, color = colors.pineText)
            }
        }
    )
}
