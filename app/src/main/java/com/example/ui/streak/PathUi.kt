package com.example.ui.streak

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.CalmIconButton
import com.example.ui.components.rememberMotionEnabled
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

private fun daysWord(n: Int) = if (n == 1) "1 day" else "$n days"

/** Streak tab: a few tiles on an open line, you on it, the next tile ahead. */
@Composable
fun YourPathTrack(longest: Int, current: Int, onSeeAll: () -> Unit, modifier: Modifier = Modifier, inset: androidx.compose.ui.unit.Dp = 28.dp) {
    val colors = QuranBaantoDesignSystem.colors
    val next = Tiles.next(longest)
    val nextIdx = next ?: 10
    val before = listOf(nextIdx - 2, nextIdx - 1).filter { it in 0..9 }
    val after = listOfNotNull(next, (nextIdx + 1).takeIf { it <= 9 })
    Column(modifier.fillMaxWidth().testTag("your_path_track")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = inset), verticalAlignment = Alignment.Bottom) {
            Text("Your path", fontFamily = FrauncesFontFamily, fontSize = 22.sp, color = colors.text, modifier = Modifier.weight(1f))
            Text(
                "See all 10", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = colors.pineText,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button) { onSeeAll() }.padding(horizontal = 4.dp, vertical = 10.dp).testTag("path_see_all")
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(104.dp)
                .clickable(role = Role.Button, onClickLabel = "See your whole path") { onSeeAll() }
        ) {
            Canvas(Modifier.matchParentSize()) {
                val y = 50.dp.toPx(); val youX = size.width * 0.5f
                drawLine(colors.pine, Offset(0f, y), Offset(youX, y), 3.dp.toPx(), StrokeCap.Round)
                drawLine(colors.gold, Offset(youX, y), Offset(size.width, y), 2.dp.toPx(), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 7.dp.toPx())))
            }
            Row(Modifier.fillMaxSize().padding(horizontal = (inset - 8.dp).coerceAtLeast(0.dp)), verticalAlignment = Alignment.Top) {
                Row(Modifier.weight(1f).padding(top = 22.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    if (before.isEmpty()) Spacer(Modifier.width(1.dp))
                    before.forEach { i -> Station(i, TileState.EARNED, Tiles.all[i].name) }
                }
                Column(Modifier.width(84.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (current > 0) "You, day $current" else "You", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.pineText, maxLines = 1)
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.size(18.dp).clip(CircleShape).background(colors.pine))
                }
                Row(Modifier.weight(1f).padding(top = 22.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                    after.forEach { i -> Station(i, if (i == next) TileState.NEXT else TileState.LOCKED, if (i == next) Tiles.all[i].name else daysWord(Tiles.all[i].days)) }
                    if (after.isEmpty()) Text("All ten earned", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                }
            }
        }
        val line = when {
            next == null -> "Every tile is on your path. MashaAllah."
            else -> "${Tiles.all[next].name} in ${daysWord((Tiles.all[next].days - current).coerceAtLeast(1))}."
        }
        Text(line, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = inset))
    }
}

@Composable
private fun Station(i: Int, state: TileState, label: String) {
    val colors = QuranBaantoDesignSystem.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        TileArt(i, state, 54.dp)
        Text(label, fontFamily = InterFontFamily, fontSize = 12.sp, color = when (state) { TileState.EARNED -> colors.text; TileState.NEXT -> colors.pineText; else -> colors.mutedText }, maxLines = 1)
    }
}

/** The whole path: ten tiles climbing from 3 days to 365. */
@Composable
fun PathLadderScreen(longest: Int, current: Int, onBack: () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    BackHandler { onBack() }
    val scroll = rememberScrollState()
    LaunchedEffect(Unit) { scroll.scrollTo(scroll.maxValue) }
    val next = Tiles.next(longest)
    val rowH = 104.dp
    Box(Modifier.fillMaxSize().background(colors.background).testTag("path_ladder")) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(scroll)) {
            Box(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
                CalmIconButton(description = "Back", onClick = onBack, draw = { c ->
                    val w = size.width; val sw = 1.7.dp.toPx()
                    drawLine(c, Offset(w * .82f, w / 2), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * .45f, w * .24f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                    drawLine(c, Offset(w * .45f, w * .76f), Offset(w * .18f, w / 2), sw, StrokeCap.Round)
                })
            }
            Text("Your path", fontFamily = FrauncesFontFamily, fontSize = 32.sp, color = colors.text, modifier = Modifier.padding(horizontal = 28.dp))
            Text(
                "Ten tiles, one for each stretch of days in a row. Miss a day and the streak restarts, but tiles you've earned stay.",
                fontFamily = InterFontFamily, fontSize = 14.sp, lineHeight = 20.sp, color = colors.mutedText, modifier = Modifier.padding(horizontal = 28.dp, vertical = 6.dp)
            )
            // Top of the ladder is the last tile; you start at the bottom.
            val order = (9 downTo 0).toList()
            BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 20.dp).height(rowH * order.size)) {
                val w = maxWidth
                val density = LocalDensity.current
                fun xFor(row: Int) = if (row % 2 == 0) w * 0.3f else w * 0.7f
                Canvas(Modifier.matchParentSize()) {
                    val pts = order.indices.map { row -> Offset(with(density) { xFor(row).toPx() }, with(density) { (rowH * row + 40.dp).toPx() }) }
                    val split = order.indexOf(next ?: -1).let { if (it < 0) 0 else it }
                    for (k in 0 until pts.size - 1) {
                        val solid = k >= split
                        drawLine(
                            if (solid) colors.pine else colors.gold, pts[k], pts[k + 1],
                            if (solid) 3.dp.toPx() else 2.dp.toPx(), StrokeCap.Round,
                            if (solid) null else PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 7.dp.toPx()))
                        )
                    }
                }
                order.forEachIndexed { row, i ->
                    val t = Tiles.all[i]
                    val state = tileState(i, longest)
                    val x = xFor(row)
                    Box(Modifier.offset(x = x - 38.dp, y = rowH * row)) { TileArt(i, state, 76.dp) }
                    val right = row % 2 == 0
                    Column(
                        Modifier.offset(x = if (right) x + 46.dp else x - 46.dp - 150.dp, y = rowH * row + 18.dp).width(150.dp),
                        horizontalAlignment = if (right) Alignment.Start else Alignment.End
                    ) {
                        Text(t.name, fontFamily = FrauncesFontFamily, fontSize = 18.sp, color = if (state == TileState.LOCKED) colors.mutedText else colors.text)
                        Text(
                            when (state) {
                                TileState.EARNED -> "${t.days} days. Earned"
                                TileState.NEXT -> "${t.days} days. ${daysWord((t.days - current).coerceAtLeast(1))} to go"
                                TileState.LOCKED -> "${t.days} days"
                            },
                            fontFamily = InterFontFamily, fontSize = 12.sp, color = if (state == TileState.NEXT) colors.pineText else colors.mutedText
                        )
                        if (state == TileState.NEXT) {
                            Spacer(Modifier.height(6.dp))
                            Text("You are here", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = colors.onPine,
                                modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(colors.pine).padding(horizontal = 9.dp, vertical = 3.dp))
                        }
                    }
                }
            }
            Row(
                Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.card).padding(horizontal = 16.dp, vertical = 14.dp).navigationBarsPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Current streak ${daysWord(current)}. Longest ${daysWord(longest)}. Your tiles never leave your path.", fontFamily = InterFontFamily, fontSize = 13.sp, lineHeight = 18.sp, color = colors.text)
            }
        }
    }
}

/** A new tile: shown once, full screen, the moment the streak reaches it. */
@Composable
fun MilestoneScreen(index: Int, current: Int, onSeePath: () -> Unit, onClose: () -> Unit) {
    BackHandler { onClose() }
    val night = Color(0xFF0F1E19); val cream = Color(0xFFF1EBDD); val lgold = Color(0xFFE2C891); val muted = Color(0xFFA6A493)
    val t = Tiles.all[index]
    val next = Tiles.all.getOrNull(index + 1)
    val motion = rememberMotionEnabled()
    val pop = remember { Animatable(if (motion) 0.6f else 1f) }
    LaunchedEffect(Unit) { if (motion) pop.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow)) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF2A4F45), Color(0xFF16302A), night), center = Offset(540f, 700f), radius = 1500f))
            .testTag("milestone")
    ) {
        Column(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).verticalScroll(rememberScrollState()).padding(bottom = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                CalmIconButton(description = "Close", onClick = onClose, tint = cream, border = lgold.copy(alpha = 0.5f), draw = { c ->
                    val s = size.width; val w = 1.7.dp.toPx()
                    drawLine(c, Offset(s * .28f, s * .28f), Offset(s * .72f, s * .72f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .72f, s * .28f), Offset(s * .28f, s * .72f), w, StrokeCap.Round)
                })
            }
            Text("A new tile", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = lgold, modifier = Modifier.padding(top = 12.dp))
            Box(Modifier.padding(top = 24.dp).size(240.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.matchParentSize().clip(CircleShape).background(Brush.radialGradient(listOf(lgold.copy(alpha = 0.32f), Color.Transparent))))
                TileArt(index, TileState.EARNED, 170.dp, Modifier.scale(pop.value))
            }
            Text(daysWord(t.days), fontFamily = FrauncesFontFamily, fontSize = 64.sp, lineHeight = 66.sp, color = cream, modifier = Modifier.padding(top = 24.dp))
            Text(
                "You read every day for ${daysWord(t.days)}. ${t.name} joins your path.",
                fontFamily = InterFontFamily, fontSize = 15.sp, lineHeight = 22.sp, color = muted, textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 10.dp)
            )
            if (next != null) {
                Row(
                    Modifier.padding(horizontal = 28.dp, vertical = 16.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF17302A)).border(1.dp, lgold.copy(alpha = 0.22f), RoundedCornerShape(18.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TileArt(index + 1, TileState.NEXT, 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Next: ${next.name} at ${next.days} days", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = cream)
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(cream.copy(alpha = 0.12f))) {
                            Box(Modifier.fillMaxWidth((current.toFloat() / next.days).coerceIn(0f, 1f)).fillMaxHeight().background(lgold))
                        }
                        Text("${daysWord((next.days - current).coerceAtLeast(1))} to go", fontFamily = InterFontFamily, fontSize = 12.sp, color = muted)
                    }
                }
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            androidx.compose.material3.Surface(onClick = onSeePath, shape = RoundedCornerShape(50), color = lgold, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("milestone_see_path")) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) { Text("See your path", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = night) }
            }
            androidx.compose.material3.Surface(onClick = onClose, shape = RoundedCornerShape(50), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.5.dp, lgold), modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) { Text("Back to reading", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = lgold) }
            }
        }
    }
}
