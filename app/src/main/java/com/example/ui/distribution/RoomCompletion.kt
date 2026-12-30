package com.example.ui.distribution

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.domain.Ownership
import com.example.ui.profile.opensProfile
import com.example.ui.components.rememberMotionEnabled
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import java.io.File
import java.io.FileOutputStream

/*
 * When an Amal room or a one-time khatm finishes (4.2): a celebration screen (dark green in both
 * themes), ranked shares, the finished room's own section, and a picture to share.
 */

data class ShareRow(val name: String, val amount: Int, val label: String, val sub: String?, val isYou: Boolean, val ownerKey: String? = null)

data class RoomFinish(
    val title: String,
    val line: String,
    val rows: List<ShareRow>,
    val total: Int,
    val unitTitle: String, // "Everyone's share" / "Who read what"
    val unitNote: String
)

object RoomCompletion {

    fun recited(p: ParticipantEntity) = if (p.isCompleted) p.allocatedCount else p.completedCount.coerceIn(0, p.allocatedCount)

    fun isComplete(dist: DistributionEntity, participants: List<ParticipantEntity>): Boolean = when (dist.type) {
        DistributionType.AMAL -> dist.totalTarget > 0 && participants.sumOf { recited(it) } >= dist.totalTarget
        DistributionType.ONE_TIME_KHATM -> dist.isClosedForever || participants.count { it.isCompleted } >= 30
        DistributionType.KHATM -> false
    }

    private fun paraRuns(paras: List<Int>): String {
        val s = paras.distinct().sorted()
        if (s.isEmpty()) return ""
        val runs = mutableListOf<String>()
        var a = s[0]; var b = s[0]
        for (x in s.drop(1)) { if (x == b + 1) b = x else { runs += if (a == b) "$a" else "$a–$b"; a = x; b = x } }
        runs += if (a == b) "$a" else "$a–$b"
        return (if (s.size == 1) "Para " else "Paras ") + runs.joinToString(", ")
    }

    fun finish(dist: DistributionEntity, participants: List<ParticipantEntity>, savedProfileName: String): RoomFinish {
        val days = (((dist.completedTimestamp ?: participants.maxOfOrNull { it.updatedAtTimestamp } ?: System.currentTimeMillis()) - dist.createdTimestamp) / 86_400_000L + 1).coerceAtLeast(1)
        // One person can have several slots (one per para, or a guest): count them together.
        val groups = participants.groupBy { it.name.trim().lowercase() to it.isGuestEntry }
        return if (dist.type == DistributionType.AMAL) {
            val rows = groups.values.map { slots ->
                val n = slots.sumOf { recited(it) }
                ShareRow(slots.first().name.trim(), n, "%,d".format(n), if (slots.first().isGuestEntry) "guest" else null, slots.any { Ownership.isSelf(it, dist, savedProfileName) }, slots.firstOrNull { !it.isGuestEntry }?.ownerKey)
            }.sortedByDescending { it.amount }
            RoomFinish(
                title = dist.name,
                line = "Complete. ${rows.size} ${if (rows.size == 1) "person" else "people"}, $days ${if (days == 1L) "day" else "days"}.",
                rows = rows, total = dist.totalTarget,
                unitTitle = "Everyone's share", unitNote = "Most recited first"
            )
        } else {
            val rows = groups.values.map { slots ->
                val done = slots.filter { it.isCompleted }.mapNotNull { it.specificParaNumber ?: it.displayOrder }
                ShareRow(slots.first().name.trim(), done.size, "${done.size} ${if (done.size == 1) "para" else "paras"}", paraRuns(done), slots.any { Ownership.isSelf(it, dist, savedProfileName) }, slots.firstOrNull { !it.isGuestEntry }?.ownerKey)
            }.filter { it.amount > 0 }.sortedByDescending { it.amount }
            RoomFinish(
                title = if (dist.name.contains("khatm", ignoreCase = true)) "${dist.name}, complete" else "${dist.name} khatm, complete",
                line = "All 30 paras. ${rows.size} ${if (rows.size == 1) "person" else "people"}, $days ${if (days == 1L) "day" else "days"}.",
                rows = rows, total = 30,
                unitTitle = "Who read what", unitNote = "Most paras first"
            )
        }
    }

    // Seen once per room and round, so each person gets the moment once (re-open it from the room).
    private fun key(dist: DistributionEntity) = "seen_${dist.id}_${dist.roundNumber}"
    fun seen(context: Context, dist: DistributionEntity) =
        context.getSharedPreferences("room_celebrations", Context.MODE_PRIVATE).getBoolean(key(dist), false)
    fun markSeen(context: Context, dist: DistributionEntity) =
        context.getSharedPreferences("room_celebrations", Context.MODE_PRIVATE).edit().putBoolean(key(dist), true).apply()

    /** A picture of the finished room to send to family groups. */
    fun share(context: Context, f: RoomFinish) {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = android.graphics.RadialGradient(w / 2f, 260f, 1100f, intArrayOf(0xFF2A4F45.toInt(), 0xFF16302A.toInt(), 0xFF0F1E19.toInt()), floatArrayOf(0f, 0.45f, 1f), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), p); p.shader = null
        p.textAlign = Paint.Align.CENTER
        p.color = 0xFFE2C891.toInt(); p.textSize = 92f; p.typeface = Typeface.SERIF
        c.drawText("ٱلْحَمْدُ لِلَّٰهِ", w / 2f, 250f, p)
        p.color = 0xFFF1EBDD.toInt(); p.textSize = 64f
        c.drawText(f.title.take(34), w / 2f, 360f, p)
        p.typeface = Typeface.SANS_SERIF; p.textSize = 38f; p.color = 0xFFA6A493.toInt()
        c.drawText(f.line, w / 2f, 430f, p)
        p.typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC); p.color = 0xFFE2C891.toInt(); p.textSize = 38f
        c.drawText("May Allah accept it from everyone.", w / 2f, 490f, p)
        var y = 600f
        p.textAlign = Paint.Align.LEFT; p.typeface = Typeface.SANS_SERIF
        f.rows.take(7).forEachIndexed { i, r ->
            p.color = if (i < 3) 0xFFE2C891.toInt() else 0xFFA6A493.toInt(); p.textSize = 40f
            c.drawText("${i + 1}", 150f, y, p)
            p.color = 0xFFF1EBDD.toInt(); p.textSize = 42f
            c.drawText(r.name.take(22), 220f, y, p)
            p.textAlign = Paint.Align.RIGHT; p.color = 0xFFE2C891.toInt()
            c.drawText(r.label, w - 150f, y, p); p.textAlign = Paint.Align.LEFT
            y += 84f
        }
        p.textAlign = Paint.Align.CENTER; p.color = 0xFFA6A493.toInt(); p.textSize = 32f
        c.drawText("Shared with Quran Baanto", w / 2f, h - 80f, p)
        try {
            val dir = File(context.cacheDir, "shared_qr").apply { mkdirs() }
            val file = File(dir, "room_complete.png")
            FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, "Alhamdulillah, ${f.title} is complete. ${f.line}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            com.example.ui.components.AppNotes.show("Couldn't make the picture to share.")
        }
    }
}

private val Night = Color(0xFF0F1E19)
private val Cream = Color(0xFFF1EBDD)
private val LGold = Color(0xFFE2C891)
private val NMuted = Color(0xFFA6A493)

@Composable
private fun RankBadge(n: Int, dark: Boolean) {
    val colors = QuranBaantoDesignSystem.colors
    val top = n <= 3
    Box(
        Modifier
            .size(24.dp)
            .clip(CircleShape)
            .then(
                if (top) Modifier.background(if (dark) LGold else colors.pine)
                else Modifier.border(1.dp, if (dark) LGold.copy(alpha = 0.45f) else colors.rules, CircleShape)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text("$n", fontFamily = InterFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 12.sp,
            color = when { top && dark -> Night; top -> colors.onPine; dark -> NMuted; else -> colors.mutedText })
    }
}

@Composable
fun InitialAvatar(letter: String, size: androidx.compose.ui.unit.Dp, filled: Boolean, dark: Boolean = false) {
    val colors = QuranBaantoDesignSystem.colors
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(
                when {
                    filled && dark -> Modifier.background(LGold)
                    filled -> Modifier.background(colors.pine)
                    dark -> Modifier.border(1.5.dp, LGold.copy(alpha = 0.6f), CircleShape)
                    else -> Modifier.border(1.5.dp, colors.gold, CircleShape)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            letter.take(1).uppercase().ifBlank { "?" },
            fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold,
            fontSize = (size.value * 0.4f).sp, lineHeight = (size.value * 0.4f).sp,
            color = when { filled && dark -> Night; filled -> colors.onPine; dark -> Cream; else -> colors.text }
        )
    }
}

@Composable
fun ShareRowView(rank: Int, r: ShareRow, max: Int, dark: Boolean, profileCode: String? = null, roomName: String = "") {
    val colors = QuranBaantoDesignSystem.colors
    val txt = if (dark) Cream else colors.text
    val mut = if (dark) NMuted else colors.mutedText
    val bar = if (dark) LGold else colors.pine
    val track = if (dark) Cream.copy(alpha = 0.12f) else colors.rules
    Row(
        Modifier.fillMaxWidth()
            .then(if (r.isYou) Modifier else Modifier.opensProfile(r.name, false, profileCode, r.ownerKey, "In $roomName with you"))
            .padding(vertical = 6.dp).testTag("share_row_$rank"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RankBadge(rank, dark)
        Spacer(Modifier.width(12.dp))
        InitialAvatar(r.name, 32.dp, r.isYou, dark)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = txt, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    val sub = if (r.isYou) "you" else r.sub
                    if (!sub.isNullOrBlank()) Text("  ·  $sub", fontFamily = InterFontFamily, fontSize = 13.sp, color = mut, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Text(r.label, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = bar, maxLines = 1)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(track)) {
                Box(Modifier.fillMaxWidth((r.amount / max.coerceAtLeast(1).toFloat()).coerceIn(0.02f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(bar))
            }
        }
    }
}

/** The moment a room finishes. Dark green in both themes. */
@Composable
fun RoomCelebrationScreen(
    f: RoomFinish,
    isHost: Boolean,
    newRoundLabel: String,
    onNewRound: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    BackHandler { onClose() }
    val motion = rememberMotionEnabled()
    val appear = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) { if (motion) appear.animateTo(1f, tween(700)) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.radialGradient(listOf(Color(0xFF2A4F45), Color(0xFF16302A), Night), center = Offset(540f, 200f), radius = 1600f))
            .testTag("room_celebration")
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 150.dp)
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                com.example.ui.components.CalmIconButton(description = "Back to the room", onClick = onClose, tint = Cream, border = LGold.copy(alpha = 0.5f), modifier = Modifier.testTag("celebration_close"), draw = { c ->
                    val s = size.width; val w = 1.7.dp.toPx()
                    drawLine(c, Offset(s * .28f, s * .28f), Offset(s * .72f, s * .72f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .72f, s * .28f), Offset(s * .28f, s * .72f), w, StrokeCap.Round)
                })
                com.example.ui.components.CalmIconButton(description = "Share", onClick = { RoomCompletion.share(context, f) }, tint = Cream, border = LGold.copy(alpha = 0.5f), draw = { c ->
                    val s = size.width; val w = 1.6.dp.toPx()
                    drawLine(c, Offset(s / 2, s * .16f), Offset(s / 2, s * .62f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .32f, s * .34f), Offset(s / 2, s * .16f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .68f, s * .34f), Offset(s / 2, s * .16f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .2f, s * .58f), Offset(s * .2f, s * .82f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .2f, s * .82f), Offset(s * .8f, s * .82f), w, StrokeCap.Round)
                    drawLine(c, Offset(s * .8f, s * .82f), Offset(s * .8f, s * .58f), w, StrokeCap.Round)
                })
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(top = 56.dp).alpha(appear.value),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "ٱلْحَمْدُ لِلَّٰهِ",
                    style = TextStyle(fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 48.sp, textDirection = TextDirection.Rtl, textAlign = TextAlign.Center),
                    color = LGold
                )
                Text(f.title, fontFamily = FrauncesFontFamily, fontSize = 27.sp, lineHeight = 32.sp, color = Cream, textAlign = TextAlign.Center, modifier = Modifier.testTag("celebration_title"))
                Text(f.line, fontFamily = InterFontFamily, fontSize = 14.sp, color = NMuted, textAlign = TextAlign.Center)
                Text("May Allah accept it from everyone.", fontFamily = FrauncesFontFamily, fontStyle = FontStyle.Italic, fontSize = 14.sp, color = LGold, textAlign = TextAlign.Center)
            }
            if (f.rows.isNotEmpty()) {
                Column(
                    Modifier
                        .padding(horizontal = 18.dp)
                        .padding(top = 24.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF17302A).copy(alpha = 0.85f))
                        .border(1.dp, LGold.copy(alpha = 0.22f), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
                        Text(f.unitTitle, fontFamily = FrauncesFontFamily, fontSize = 17.sp, color = Cream, modifier = Modifier.weight(1f))
                        Text(f.unitNote, fontFamily = InterFontFamily, fontSize = 12.sp, color = NMuted)
                    }
                    val max = f.rows.maxOf { it.amount }
                    f.rows.forEachIndexed { i, r -> ShareRowView(i + 1, r, max, dark = true) }
                }
            }
        }
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to Night.copy(alpha = 0f), 0.22f to Night, 1f to Night))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 28.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            GoldButton("Share the moment", Modifier.fillMaxWidth().testTag("celebration_share")) { RoomCompletion.share(context, f) }
            if (isHost) OutlineGoldButton(newRoundLabel, Modifier.fillMaxWidth().testTag("celebration_new_round"), onNewRound)
        }
    }
}

@Composable
private fun GoldButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Surface(onClick = onClick, shape = RoundedCornerShape(50), color = LGold, modifier = modifier.heightIn(min = 52.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) { Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Night) }
    }
}

@Composable
private fun OutlineGoldButton(text: String, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Surface(onClick = onClick, shape = RoundedCornerShape(50), color = Color.Transparent, border = androidx.compose.foundation.BorderStroke(1.5.dp, LGold), modifier = modifier.heightIn(min = 52.dp)) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(14.dp)) { Text(text, fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = LGold) }
    }
}

/** The finished room's own section: done mark, total, the celebration again, share, final shares, the host's new round. */
@Composable
fun FinishedRoomSection(
    f: RoomFinish,
    finishedLine: String,
    isHost: Boolean,
    newRoundLabel: String,
    onSeeCelebration: () -> Unit,
    onNewRound: () -> Unit,
    profileCode: String? = null,
    roomName: String = ""
) {
    val colors = QuranBaantoDesignSystem.colors
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 20.dp).testTag("finished_room"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(68.dp).clip(CircleShape).background(colors.gold), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(32.dp)) {
                    val s = size.width; val w = 3.dp.toPx()
                    drawLine(Color.White, Offset(s * .2f, s * .52f), Offset(s * .42f, s * .74f), w, StrokeCap.Round)
                    drawLine(Color.White, Offset(s * .42f, s * .74f), Offset(s * .82f, s * .28f), w, StrokeCap.Round)
                }
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text("%,d".format(f.total) + if (f.total == 30 && f.unitTitle == "Who read what") " paras" else "", fontFamily = FrauncesFontFamily, fontSize = 26.sp, color = colors.text)
                Text(finishedLine, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            com.example.ui.components.CalmOutlineButton("See the celebration", onClick = onSeeCelebration, strong = true, modifier = Modifier.weight(1f).testTag("see_celebration"))
            com.example.ui.components.CalmOutlineButton("Share", onClick = { RoomCompletion.share(context, f) }, strong = true, modifier = Modifier.weight(1f))
        }
        com.example.ui.components.CalmSectionTitle("Final shares", note = f.unitNote)
        if (f.rows.isEmpty()) {
            Text("This room finished before final shares were kept.", fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText)
        } else {
            val max = f.rows.maxOf { it.amount }
            Column { f.rows.forEachIndexed { i, r -> ShareRowView(i + 1, r, max, dark = false, profileCode = profileCode, roomName = roomName) } }
        }
        if (isHost) {
            com.example.ui.components.CalmPrimaryButton(newRoundLabel, onClick = onNewRound, modifier = Modifier.fillMaxWidth().testTag("finished_new_round"))
        }
    }
}

