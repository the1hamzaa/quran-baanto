package com.example.ui.distribution

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.CalmPrimaryButton
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import kotlinx.coroutines.launch

/*
 * Claiming in a room, one look for every room type:
 *  - ChooseParasScreen: the arch grid, for monthly and one-time khatms. "For someone else" lets you
 *    claim for a guest (one-time: anyone; monthly: host and co-admins only).
 *  - AmalPledgeSheet: pledging recitations, with a typed number, quick chips and a hold-to-count stepper.
 */

/** Myself / someone else, plus the name when it's someone else. */
@Composable
private fun ForWhom(
    forOther: Boolean,
    onForOther: (Boolean) -> Unit,
    otherName: String,
    onOtherName: (String) -> Unit,
    otherHint: String
) {
    val colors = QuranBaantoDesignSystem.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        com.example.ui.quran.CalmSegmented(
            listOf("For myself", "For someone else"),
            if (forOther) 1 else 0,
            { onForOther(it == 1) },
            tags = listOf("claim_for_me", "claim_for_other")
        )
        AnimatedVisibility(forOther, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                com.example.ui.quran.CalmField(
                    otherName, onOtherName, "Their name, e.g. Dadi", KeyboardType.Text, ImeAction.Done, {},
                    Modifier.fillMaxWidth().testTag("claim_other_name")
                )
                Text(otherHint, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
            }
        }
    }
}

@Composable
fun ChooseParasScreen(
    roomName: String,
    monthly: Boolean,
    takenParas: Set<Int>,
    initialPara: Int?,
    allowForOthers: Boolean,
    onConfirm: (paras: List<Int>, otherName: String?) -> Unit,
    onBack: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    BackHandler { onBack() }
    val selected = remember { mutableStateListOf<Int>().apply { if (initialPara != null && initialPara !in takenParas) add(initialPara) } }
    var forOther by remember { mutableStateOf(false) }
    var otherName by remember { mutableStateOf("") }
    val claimed = takenParas.size
    val open = (30 - claimed).coerceAtLeast(0)
    val canConfirm = selected.isNotEmpty() && (!forOther || otherName.isNotBlank())

    Box(Modifier.fillMaxSize().background(colors.background).testTag("choose_paras")) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(top = 8.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            com.example.ui.components.CalmIconButton(description = "Back", onClick = onBack, modifier = Modifier.offset(x = (-8).dp), draw = { c ->
                val w = size.width; val sw = 1.7.dp.toPx()
                drawLine(c, Offset(w * .82f, w / 2), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .24f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                drawLine(c, Offset(w * .45f, w * .76f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
            })
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("$roomName, ${if (monthly) "monthly khatm" else "one-time khatm"}", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = colors.gold)
                Text(if (monthly) "Choose your paras" else "Choose paras to read", fontFamily = FrauncesFontFamily, fontSize = 30.sp, lineHeight = 36.sp, color = colors.text)
                Text(
                    if (monthly) "Pick once. When all 30 are claimed, the paras rotate each month." else "First come, first served. Pick as many as you'll read.",
                    fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText
                )
            }
            if (allowForOthers) {
                ForWhom(
                    forOther, { forOther = it }, otherName, { otherName = it },
                    if (monthly) "As host you can claim for someone without the app. Their paras show under their name." else "For someone without the app, like a grandparent. You tick their paras for them."
                )
            }
            WaveTrack(progress = claimed / 30f, pineColor = colors.pine, trackColor = colors.gold.copy(alpha = 0.35f))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("$claimed of 30 claimed, $open open", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, modifier = Modifier.weight(1f))
                Text("${selected.size} selected", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = colors.wineText)
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                for (row in 0 until 5) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        for (col in 1..6) {
                            val para = row * 6 + col
                            val taken = para in takenParas
                            val mine = para in selected
                            ArchParaTile(
                                paraNumber = para,
                                state = when { mine -> ParaTileState.YOURS; taken -> ParaTileState.CLAIMED; else -> ParaTileState.OPEN },
                                onClick = { if (!taken) { if (mine) selected.remove(para) else selected.add(para) } },
                                modifier = Modifier
                                    .semantics { contentDescription = "Para $para, ${if (taken) "taken" else if (mine) "selected" else "open"}" }
                                    .testTag("choose_para_$para")
                            )
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                LegendTile(ParaTileState.OPEN, "Open"); LegendTile(ParaTileState.CLAIMED, "Taken"); LegendTile(ParaTileState.YOURS, if (forOther) "Theirs" else "Yours")
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(colors.background).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            val n = selected.size
            CalmPrimaryButton(
                text = when {
                    n == 0 -> "Pick a para"
                    forOther && otherName.isNotBlank() -> "Claim $n ${if (n == 1) "para" else "paras"} for ${otherName.trim()}"
                    forOther -> "Add their name"
                    else -> "Claim $n ${if (n == 1) "para" else "paras"}"
                },
                onClick = { if (canConfirm) onConfirm(selected.sorted(), if (forOther) otherName.trim() else null) },
                enabled = canConfirm,
                modifier = Modifier.fillMaxWidth().testTag("confirm_monthly_paras_button")
            )
        }
    }
}

@Composable
private fun LegendTile(state: ParaTileState, label: String) {
    val colors = QuranBaantoDesignSystem.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        val bg = when (state) {
            ParaTileState.OPEN -> androidx.compose.ui.graphics.Color.Transparent
            ParaTileState.CLAIMED -> if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF2B3B33) else androidx.compose.ui.graphics.Color(0xFF1B1B19)
            else -> if (colors.isDark) androidx.compose.ui.graphics.Color(0xFF8A3A50) else androidx.compose.ui.graphics.Color(0xFF642B3A)
        }
        Box(Modifier.size(12.dp, 15.dp).clip(ArchWindowShape).background(bg).then(if (state == ParaTileState.OPEN) Modifier.border(1.2.dp, colors.gold, ArchWindowShape) else Modifier))
        Spacer(Modifier.width(6.dp))
        Text(label, fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Amal pledge
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AmalPledgeSheet(
    remaining: Int,
    myCurrentPledge: Int?,
    onConfirm: (count: Int, otherName: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    var count by remember { mutableIntStateOf(minOf(10, remaining).coerceAtLeast(if (remaining > 0) 1 else 0)) }
    var text by remember { mutableStateOf(count.toString()) }
    var forOther by remember { mutableStateOf(false) }
    var otherName by remember { mutableStateOf("") }
    fun set(n: Int) { count = n.coerceIn(0, remaining); text = count.toString() }
    val canConfirm = count in 1..remaining && (!forOther || otherName.isNotBlank())
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(colors.gold)) }
    ) {
        Column(
            Modifier.padding(horizontal = 24.dp).navigationBarsPadding().imePadding().padding(bottom = 20.dp).testTag("amal_pledge_sheet"),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Pledge recitations", fontFamily = FrauncesFontFamily, fontSize = 28.sp, color = colors.text)
            ForWhom(forOther, { forOther = it }, otherName, { otherName = it }, "For someone without the app. You count their recitations for them.")
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(colors.card).padding(vertical = 20.dp, horizontal = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    HoldStepButton("−", "One fewer", filled = false, onStep = { set(count - 1) })
                    BasicTextField(
                        value = text,
                        onValueChange = { v ->
                            val digits = v.filter { it.isDigit() }.take(6)
                            text = digits
                            count = (digits.toIntOrNull() ?: 0).coerceAtMost(remaining)
                            if ((digits.toIntOrNull() ?: 0) > remaining) text = remaining.toString()
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        textStyle = TextStyle(fontFamily = FrauncesFontFamily, fontSize = 52.sp, color = colors.text, textAlign = TextAlign.Center),
                        cursorBrush = SolidColor(colors.pineText),
                        modifier = Modifier.width(140.dp).testTag("amal_pledge_count")
                    )
                    HoldStepButton("+", "One more", filled = true, onStep = { set(count + 1) })
                }
                Text(
                    if (myCurrentPledge != null && !forOther) "Adds to your $myCurrentPledge. ${remaining} left in the room" else "recitations. $remaining left in the room",
                    fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, textAlign = TextAlign.Center
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf(5, 10, 20, 50).filter { it <= remaining }.forEach { n -> PledgeChip("$n", count == n) { set(n) } }
                    if (remaining > 0) PledgeChip("All $remaining", count == remaining) { set(remaining) }
                }
            }
            CalmPrimaryButton(
                text = when {
                    remaining == 0 -> "Nothing left to pledge"
                    forOther && otherName.isBlank() -> "Add their name"
                    forOther -> "Pledge $count for ${otherName.trim()}"
                    myCurrentPledge != null -> "Add $count to my pledge"
                    else -> "Pledge $count"
                },
                onClick = { if (canConfirm) onConfirm(count, if (forOther) otherName.trim() else null) },
                enabled = canConfirm,
                modifier = Modifier.fillMaxWidth().testTag("amal_pledge_confirm")
            )
        }
    }
}

@Composable
private fun PledgeChip(text: String, on: Boolean, onClick: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Box(
        Modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(50))
            .then(if (on) Modifier.background(colors.pine) else Modifier.border(1.dp, colors.gold, RoundedCornerShape(50)))
            .clickable(role = Role.Button) { onClick() }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = if (on) colors.onPine else colors.text) }
}

/** − or +: one step on tap, repeating faster while held. */
@Composable
private fun HoldStepButton(label: String, description: String, filled: Boolean, onStep: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val scope = rememberCoroutineScope()
    val step by rememberUpdatedState(onStep)
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .then(if (filled) Modifier.background(colors.pine) else Modifier.border(1.5.dp, colors.pineStrokes, CircleShape))
            .semantics { contentDescription = description; role = Role.Button; onClick { step(); true } }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    step()
                    val job = scope.launch {
                        kotlinx.coroutines.delay(420)
                        var interval = 140L
                        while (true) { step(); kotlinx.coroutines.delay(interval); interval = (interval * 0.88).toLong().coerceAtLeast(40L) }
                    }
                    waitForUpOrCancellation()
                    job.cancel()
                }
            },
        contentAlignment = Alignment.Center
    ) { Text(label, fontFamily = InterFontFamily, fontSize = 24.sp, color = if (filled) colors.onPine else colors.pineStrokes) }
}

/** The room's amal target, typed: tap the number to change it (1 to 100,000). */
@Composable
fun TargetNumberField(value: Int, onChange: (Int) -> Unit, sizeSp: Int, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    var text by remember(value) { mutableStateOf(value.toString()) }
    Column(modifier) {
        BasicTextField(
            value = text,
            onValueChange = { v ->
                val digits = v.filter { it.isDigit() }.take(6)
                text = digits
                digits.toIntOrNull()?.takeIf { it >= 1 }?.let { onChange(it.coerceAtMost(100000)) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            textStyle = TextStyle(fontFamily = FrauncesFontFamily, fontSize = sizeSp.sp, color = colors.text),
            cursorBrush = SolidColor(colors.pineText),
            modifier = Modifier.widthIn(min = 80.dp, max = 220.dp).testTag("amal_target_field")
        )
        Box(Modifier.width(72.dp).height(1.5.dp).background(colors.gold.copy(alpha = 0.6f)))
        Text("Tap to type your own", fontFamily = InterFontFamily, fontSize = 11.sp, color = colors.mutedText, modifier = Modifier.padding(top = 4.dp))
    }
}
