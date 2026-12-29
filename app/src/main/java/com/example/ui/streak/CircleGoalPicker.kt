package com.example.ui.streak

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.firebase.CircleCloudSync
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

private val QUICK_GOALS = listOf(1, 2, 5, 10)

fun pagesLabel(n: Int): String = if (n == 1) "1 page" else "$n pages"

/**
 * Pick how many pages a day each member reads: 1, 2, 5, 10 or any other number up to 604.
 * [onSelect] gets 0 while a typed number isn't valid yet.
 */
@Composable
fun CircleGoalPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    var customOpen by remember { mutableStateOf(selected > 0 && selected !in QUICK_GOALS) }
    var customText by remember { mutableStateOf(if (selected > 0 && selected !in QUICK_GOALS) selected.toString() else "") }
    val max = CircleCloudSync.MAX_DAILY_PAGES

    @Composable
    fun Chip(label: String, isSelected: Boolean, tag: String, onClick: () -> Unit) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(18.dp))
                .background(if (isSelected) colors.pine else Color.Transparent)
                .border(1.2.dp, if (isSelected) colors.pine else colors.gold, RoundedCornerShape(18.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .testTag(tag)
        ) {
            Text(
                text = label,
                fontFamily = InterFontFamily,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                fontSize = 13.sp,
                maxLines = 1,
                softWrap = false,
                color = if (isSelected) Color(0xFFF1EBDD) else colors.text
            )
        }
    }

    androidx.compose.foundation.layout.Column(modifier = modifier) {
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QUICK_GOALS.forEach { n ->
                Chip(pagesLabel(n), !customOpen && selected == n, "circle_goal_$n") {
                    customOpen = false
                    onSelect(n)
                }
            }
            Chip("Other…", customOpen, "circle_goal_other") {
                customOpen = true
                customText = ""
                onSelect(0)
            }
        }

        if (customOpen) {
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                BasicTextField(
                    value = customText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(3)
                        customText = digits
                        val v = digits.toIntOrNull() ?: 0
                        onSelect(if (v in 1..max) v else 0)
                    },
                    textStyle = TextStyle(fontFamily = InterFontFamily, fontSize = 18.sp, color = colors.text),
                    cursorBrush = SolidColor(colors.gold),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    decorationBox = { inner ->
                        Box(
                            modifier = Modifier
                                .width(80.dp)
                                .border(1.2.dp, colors.gold, RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            if (customText.isEmpty()) {
                                Text("e.g. 4", fontFamily = InterFontFamily, fontSize = 18.sp, color = colors.mutedText.copy(alpha = 0.6f))
                            }
                            inner()
                        }
                    },
                    modifier = Modifier.testTag("circle_goal_input"),
keyboardActions = com.example.ui.components.closeKeyboardActions()
)
                Spacer(modifier = Modifier.width(10.dp))
                Text("pages a day", fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.mutedText)
            }
            val v = customText.toIntOrNull()
            if (customText.isNotEmpty() && (v == null || v !in 1..max)) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pick a number from 1 to $max.",
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = colors.wineText
                )
            }
        }
    }
}

/** Creator-only dialog to change the circle's daily goal. */
@Composable
fun EditCircleGoalDialog(
    current: Int,
    onSave: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    var goal by remember { mutableIntStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.background,
        title = {
            Text(
                "Daily goal",
                fontFamily = FrauncesFontFamily,
                fontSize = 24.sp,
                color = colors.text
            )
        },
        text = {
            androidx.compose.foundation.layout.Column {
                Text(
                    "How many pages each member reads a day to count as done.",
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    color = colors.mutedText
                )
                Spacer(modifier = Modifier.height(14.dp))
                CircleGoalPicker(selected = goal, onSelect = { goal = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(goal) }, enabled = goal in 1..CircleCloudSync.MAX_DAILY_PAGES) {
                Text("Save", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, color = colors.pineText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", fontFamily = InterFontFamily, color = colors.mutedText)
            }
        }
    )
}
