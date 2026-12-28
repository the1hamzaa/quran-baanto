package com.example.ui.streak

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.StreakEntity
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val FREEZE_ADS_NEEDED = 3
private const val FREEZE_COOLDOWN_DAYS = 7L

/** Where the user stands with streak freezes. */
sealed interface FreezeState {
    data object Ready : FreezeState
    data class Cooldown(val daysLeft: Long) : FreezeState
    data class Earning(val adsWatched: Int) : FreezeState
}

fun freezeStateOf(streak: StreakEntity?, today: LocalDate = LocalDate.now()): FreezeState {
    if (streak == null) return FreezeState.Earning(0)
    val lastUsed = runCatching { LocalDate.parse(streak.lastFreezeShieldUsedDate) }.getOrNull()
    if (lastUsed != null) {
        val left = FREEZE_COOLDOWN_DAYS - ChronoUnit.DAYS.between(lastUsed, today)
        if (left > 0) return FreezeState.Cooldown(left)
    }
    if (streak.availableFreezeShields >= 1) return FreezeState.Ready
    return FreezeState.Earning(streak.pendingAdViewsForNextShield.coerceIn(0, FREEZE_ADS_NEEDED))
}

private fun statusText(state: FreezeState): String = when (state) {
    FreezeState.Ready -> "1 freeze ready"
    is FreezeState.Cooldown -> "Used recently · back in ${state.daysLeft} ${if (state.daysLeft == 1L) "day" else "days"}"
    is FreezeState.Earning -> "${state.adsWatched} of $FREEZE_ADS_NEEDED ads watched"
}

/** The streak freeze card on the Streak tab: what it does, where you are, and a button to earn one. */
@Composable
fun StreakFreezeCard(streak: StreakEntity?, onOpen: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val state = freezeStateOf(streak)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
            .background(com.example.ui.components.calmCardColor())
            .clickable(onClick = onOpen)
            .padding(20.dp)
            .testTag("streak_freeze_row"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            androidx.compose.foundation.Canvas(Modifier.size(34.dp)) { com.example.ui.components.CalmIcons.shield(this, colors.pineText) }
            Column(Modifier.weight(1f)) {
                Text("Streak freeze", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = colors.text)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = when (state) {
                        FreezeState.Ready -> "You have one. It covers one missed day."
                        is FreezeState.Cooldown -> "Used recently. Back in ${state.daysLeft} ${if (state.daysLeft == 1L) "day" else "days"}."
                        is FreezeState.Earning -> "Covers one missed day. You have none yet."
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.mutedText
                )
            }
        }
        if (state is FreezeState.Earning) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(FREEZE_ADS_NEEDED) { i ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(if (i < state.adsWatched) colors.pineStrokes else colors.softNeutral)
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${state.adsWatched} of $FREEZE_ADS_NEEDED short ads watched",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.mutedText,
                    modifier = Modifier.weight(1f)
                )
                com.example.ui.components.CalmSmallButton(text = "Watch an ad", onClick = onOpen)
            }
        }
    }
}

/** One row on the streak page: the shield, its status and a link to get one. */
@Composable
fun StreakFreezeRow(
    streak: StreakEntity?,
    cream: Color,
    mutedCream: Color,
    onOpen: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val state = freezeStateOf(streak)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 6.dp)
            .testTag("streak_freeze_row")
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .then(
                    if (state == FreezeState.Ready) Modifier.background(colors.gold)
                    else Modifier.border(1.4.dp, colors.gold, CircleShape)
                ),
            contentAlignment = Alignment.Center
        ) {
            // Simple six-armed snowflake in the app's line style.
            val ink = if (state == FreezeState.Ready) Color(0xFF1B1B19) else colors.gold
            androidx.compose.foundation.Canvas(modifier = Modifier.size(16.dp)) {
                val c = center
                val r = size.minDimension / 2f
                val w = 1.5.dp.toPx()
                for (i in 0 until 3) {
                    val a = Math.toRadians(90.0 + i * 60.0)
                    val dx = (kotlin.math.cos(a) * r).toFloat()
                    val dy = (kotlin.math.sin(a) * r).toFloat()
                    drawLine(ink, androidx.compose.ui.geometry.Offset(c.x - dx, c.y - dy), androidx.compose.ui.geometry.Offset(c.x + dx, c.y + dy), w, androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Streak freeze",
                fontFamily = FrauncesFontFamily,
                fontSize = 19.sp,
                color = cream
            )
            Text(
                text = statusText(state),
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = mutedCream
            )
        }
        if (state is FreezeState.Earning) {
            Text(
                text = "Get one →",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                textDecoration = TextDecoration.Underline,
                color = colors.gold,
                maxLines = 1
            )
        }
    }
}

/** Explains the freeze and lets the user watch an ad toward one. */
@Composable
fun StreakFreezeDialog(
    streak: StreakEntity?,
    adStatus: String?,
    onWatchAd: () -> Unit,
    onDismiss: () -> Unit,
    /** Set when you missed yesterday and the freeze can save this many days. */
    canSaveDays: Int? = null,
    onUseFreeze: () -> Unit = {}
) {
    val colors = QuranBaantoDesignSystem.colors
    val state = freezeStateOf(streak)

    @Composable
    fun Line(text: String) = Text(
        text, fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp,
        color = colors.onSurfaceVariant, modifier = Modifier.padding(vertical = 2.dp)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.background,
        title = {
            Text("Streak freeze", fontFamily = FrauncesFontFamily, fontSize = 24.sp, color = colors.text)
        },
        text = {
            Column {
                Line("If you miss a day, a freeze keeps your streak going. When you come back, the app asks whether to use it. Reading that day uses it automatically.")
                Line("Watch $FREEZE_ADS_NEEDED short ads to earn one. The ads help keep the app's servers running and the app free.")
                Line("You can hold one freeze at a time, and use one every 7 days. A freeze covers one missed day: miss two in a row and the streak starts again.")
                Line("If no ad can be shown, you get one free freeze a month.")
                Spacer(Modifier.height(12.dp))
                Text(
                    text = statusText(state),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = colors.pineText
                )
                if (state is FreezeState.Earning) {
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        repeat(FREEZE_ADS_NEEDED) { i ->
                            Box(
                                modifier = Modifier
                                    .width(28.dp)
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(if (i < state.adsWatched) colors.pine else colors.gold.copy(alpha = 0.3f))
                            )
                        }
                    }
                }
                if (adStatus != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(adStatus, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (canSaveDays != null) {
                TextButton(onClick = onUseFreeze, modifier = Modifier.testTag("streak_freeze_use_now")) {
                    Text(
                        "Use it to save your $canSaveDays-day streak",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.pineText
                    )
                }
            } else if (state is FreezeState.Earning) {
                TextButton(onClick = onWatchAd, modifier = Modifier.testTag("streak_freeze_watch_ad")) {
                    Text(
                        "Watch an ad (${state.adsWatched}/$FREEZE_ADS_NEEDED)",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.pineText
                    )
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Close", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, color = colors.pineText)
                }
            }
        },
        dismissButton = {
            if (canSaveDays != null) {
                TextButton(onClick = onDismiss) {
                    Text("Not now", fontFamily = InterFontFamily, color = colors.mutedText)
                }
            } else if (state is FreezeState.Earning) {
                TextButton(onClick = onDismiss) {
                    Text("Not now", fontFamily = InterFontFamily, color = colors.mutedText)
                }
            }
        }
    )
}

/**
 * Shown when you come back after missing yesterday and a freeze can still save your streak.
 * Asked once per app visit; reading a page also uses the freeze.
 */
@Composable
fun StreakFreezePrompt(viewModel: com.example.ui.viewmodel.StreakViewModel) {
    val status by viewModel.streakStatus.collectAsState()
    var dismissedFor by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val offer = status as? com.example.domain.StreakRules.Status.FreezeCanSave ?: return
    val key = offer.missedDay.toString()
    if (dismissedFor == key) return
    val colors = QuranBaantoDesignSystem.colors
    AlertDialog(
        onDismissRequest = { dismissedFor = key },
        containerColor = colors.background,
        title = {
            Text("You missed yesterday", fontFamily = FrauncesFontFamily, fontSize = 24.sp, color = colors.text)
        },
        text = {
            Text(
                "Use your streak freeze to keep your ${offer.days}-day streak? Otherwise it starts again from today.",
                fontFamily = InterFontFamily,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                color = colors.onSurfaceVariant
            )
        },
        confirmButton = {
            TextButton(
                onClick = { viewModel.useStreakFreeze(); dismissedFor = key },
                modifier = Modifier.testTag("freeze_use")
            ) {
                Text("Use freeze", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, color = colors.pineText)
            }
        },
        dismissButton = {
            TextButton(onClick = { viewModel.letStreakReset(); dismissedFor = key }, modifier = Modifier.testTag("freeze_reset")) {
                Text("Let it reset", fontFamily = InterFontFamily, color = colors.mutedText)
            }
        }
    )
}

