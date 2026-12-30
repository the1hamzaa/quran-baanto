package com.example.ui.streak

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FrauncesFontFamily
import kotlin.math.cos
import kotlin.math.sin

/**
 * The ten streak tiles (4.2). Each has its own shape and colours, so it can be told apart at a glance.
 * Earned for the longest streak reached, so a tile stays once earned. Drawn on a 100-unit grid.
 */
object Tiles {
    data class Tile(val name: String, val days: Int)

    val all = listOf(
        Tile("First light", 3), Tile("Rehal", 7), Tile("Palm", 14), Tile("Dome", 30), Tile("Arch", 40),
        Tile("Lamp", 60), Tile("Minaret", 100), Tile("Qalam", 150), Tile("Constellation", 200), Tile("Lattice", 365)
    )

    /** How many tiles the longest streak has earned. */
    fun earned(longest: Int): Int = all.count { longest >= it.days }

    /** The next tile still to earn (null when all ten are earned). */
    fun next(longest: Int): Int? = all.indexOfFirst { longest < it.days }.takeIf { it >= 0 }

    // Milestone moments are shown once per tile.
    private const val PREFS = "streak_tiles"
    fun seenCount(context: Context): Int = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("seen", -1)
    fun markSeen(context: Context, count: Int) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt("seen", count).apply()
}

enum class TileState { EARNED, NEXT, LOCKED }

private val G = Color(0xFFE2C891)
private val GOLD = Color(0xFFC9A86F)
private val C = Color(0xFFF6EEDB)

private fun svg(d: String): Path = PathParser().parseSvgPathString(d).toPath()

private fun star(n: Int, R: Float, r: Float, cx: Float = 50f, cy: Float = 50f): Path = Path().apply {
    for (k in 0 until 2 * n) {
        val a = Math.toRadians(-90.0 + k * 180.0 / n)
        val rr = if (k % 2 == 0) R else r
        val x = cx + rr * cos(a).toFloat(); val y = cy + rr * sin(a).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun hex(R: Float = 46f): Path = Path().apply {
    for (k in 0 until 6) {
        val a = Math.toRadians(60.0 * k - 90)
        val x = 50 + R * cos(a).toFloat(); val y = 50 + R * sin(a).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun oct(R: Float = 47f): Path = Path().apply {
    for (k in 0 until 8) {
        val a = Math.toRadians(22.5 + 45.0 * k)
        val x = 50 + R * cos(a).toFloat(); val y = 50 + R * sin(a).toFloat()
        if (k == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val SQ = "M18 4 H82 Q96 4 96 18 V82 Q96 96 82 96 H18 Q4 96 4 82 V18 Q4 4 18 4 Z"
private val ARCH = "M14 96 V52 Q14 22 50 4 Q86 22 86 52 V96 Z"
private val DOME = "M50 3 Q53 10 54 13 Q82 26 84 56 V96 H16 V56 Q18 26 46 13 Q47 10 50 3 Z"
private val DIAM = "M50 2 Q53 2 55 4 L96 45 Q98 50 96 55 L55 96 Q50 98 45 96 L4 55 Q2 50 4 45 L45 4 Q47 2 50 2 Z"

private fun circlePath(): Path = Path().apply { addOval(Rect(Offset(50f, 50f), 46f)) }

/** The tile's outline, for the next and locked states. */
private fun silhouette(i: Int): Path = when (i) {
    0, 5, 7 -> svg(SQ)
    1 -> oct()
    2, 8 -> circlePath()
    3 -> svg(DOME)
    4 -> svg(ARCH)
    6 -> svg(DIAM)
    else -> hex()
}

private fun DrawScope.st(p: Path, c: Color, w: Float, alpha: Float = 1f) = drawPath(p, c, alpha = alpha, style = Stroke(w, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
private fun DrawScope.ln(c: Color, x1: Float, y1: Float, x2: Float, y2: Float, w: Float, alpha: Float = 1f) = drawLine(c, Offset(x1, y1), Offset(x2, y2), w, StrokeCap.Round, alpha = alpha)

private fun DrawScope.art(i: Int) {
    when (i) {
        0 -> { // First light: dawn sky, crescent over a horizon
            val sq = svg(SQ)
            drawPath(sq, Brush.verticalGradient(0f to Color(0xFF22305A), 0.62f to Color(0xFF7A5A78), 1f to Color(0xFFE9A86B), startY = 4f, endY = 96f))
            drawPath(svg("M4 74 Q50 64 96 74 V82 Q96 96 82 96 H18 Q4 96 4 82 Z"), Color(0xFF1C2443), alpha = 0.85f)
            val moon = Path.combine(PathOperation.Difference, Path().apply { addOval(Rect(Offset(48f, 42f), 17f)) }, Path().apply { addOval(Rect(Offset(58f, 36f), 15f)) })
            drawPath(moon, C)
            drawCircle(C, 2.6f, Offset(72f, 24f)); drawCircle(C, 1.6f, Offset(24f, 20f))
        }
        1 -> { // Rehal: an open Quran on its folding stand
            drawPath(oct(), Color(0xFF5B3A26))
            st(oct(40.4f), GOLD, 2f, 0.6f)
            ln(Color(0xFFC98D54), 30f, 84f, 68f, 50f, 6.5f); ln(Color(0xFFC98D54), 70f, 84f, 32f, 50f, 6.5f)
            drawPath(svg("M50 54 Q36 44 20 48 L22 28 Q37 24 50 34 Z"), C)
            drawPath(svg("M50 54 Q64 44 80 48 L78 28 Q63 24 50 34 Z"), C)
            st(svg("M27 34 Q37 31 45 37 M27 40 Q37 37 45 43 M73 34 Q63 31 55 37 M73 40 Q63 37 55 43"), GOLD, 1.4f)
            ln(Color(0xFFA63A2C), 50f, 34f, 50f, 54f, 2f)
        }
        2 -> { // Palm: a date palm against an evening sun
            drawPath(circlePath(), Color(0xFFE39B55))
            drawCircle(Color(0xFFF7D38A), 13f, Offset(68f, 40f))
            drawPath(svg("M0 70 Q30 60 56 68 Q80 74 100 66 V100 H0 Z"), Color(0xFFB8692F))
            st(svg("M44 88 Q46 62 52 38"), Color(0xFF5B3A26), 5f)
            listOf(floatArrayOf(38f, 24f, 20f, 36f), floatArrayOf(44f, 18f, 34f, 14f), floatArrayOf(60f, 18f, 72f, 14f), floatArrayOf(68f, 24f, 84f, 36f), floatArrayOf(66f, 34f, 76f, 50f))
                .forEach { (cx, cy, ex, ey) -> st(Path().apply { moveTo(52f, 36f); quadraticTo(cx, cy, ex, ey) }, Color(0xFF2F6B3A), 6f) }
            drawCircle(Color(0xFF7A2E3E), 3f, Offset(50f, 42f)); drawCircle(Color(0xFF7A2E3E), 3f, Offset(55f, 43f))
        }
        3 -> { // Dome: turquoise dome, gold band and finial
            drawPath(svg(DOME), Color(0xFF2F8F8A))
            ln(G, 18f, 56f, 82f, 56f, 4f)
            drawRect(Color(0xFF1F6662), Offset(16f, 62f), Size(68f, 34f))
            listOf(30f, 50f, 70f).forEach { x -> drawPath(svg("M${x - 4} 90 V80 Q$x 74 ${x + 4} 80 V90 Z"), C) }
            listOf(36f to 36f, 50f to 30f, 64f to 36f, 30f to 46f, 44f to 44f, 56f to 44f, 70f to 46f).forEach { (x, y) -> drawCircle(Color(0xFF7FCFC7), 2f, Offset(x, y)) }
            drawCircle(G, 3f, Offset(50f, 6f))
        }
        4 -> { // Arch: a mihrab with nested arches
            val a = svg(ARCH)
            drawPath(a, Color(0xFF2A5247)); st(a, GOLD, 2f)
            st(svg("M24 96 V56 Q24 32 50 18 Q76 32 76 56 V96"), G, 2.4f)
            val door = svg("M34 96 V60 Q34 44 50 34 Q66 44 66 60 V96 Z")
            drawPath(door, Color(0xFF2E5A4F)); st(door, G, 2f)
            drawCircle(G, 4f, Offset(50f, 56f)); ln(G, 50f, 40f, 50f, 52f, 1.4f)
        }
        5 -> { // Lamp: an amber mosque lamp glowing on night blue
            drawPath(svg(SQ), Color(0xFF1A2140))
            drawCircle(Brush.radialGradient(listOf(Color(0xBFF2B95A), Color(0x00F2B95A)), center = Offset(50f, 58f), radius = 46f), 46f, Offset(50f, 58f))
            ln(G, 50f, 4f, 50f, 20f, 2f)
            drawPath(svg("M38 28 Q50 18 62 28 Z"), G)
            drawPath(svg("M28 32 H72 Q76 58 50 76 Q24 58 28 32 Z"), Color(0xFFE7A43F))
            ln(G, 28f, 32f, 72f, 32f, 3f)
            drawPath(svg("M50 42 Q58 52 50 64 Q42 52 50 42 Z"), Color(0xFFFFF1C9))
            ln(G, 42f, 82f, 58f, 82f, 3f)
        }
        6 -> { // Minaret: sandstone minaret on blue sky
            drawPath(svg(DIAM), Color(0xFF6FA6C9))
            drawCircle(C, 4f, Offset(72f, 40f), alpha = 0.8f)
            drawRect(Color(0xFFE4C79A), Offset(44f, 44f), Size(12f, 48f))
            drawRect(GOLD, Offset(39f, 44f), Size(22f, 6f))
            drawRect(Color(0xFFE4C79A), Offset(45f, 36f), Size(10f, 8f))
            drawPath(svg("M44 36 Q50 22 56 36 Z"), GOLD)
            drawCircle(GOLD, 2.4f, Offset(50f, 19f))
            drawPath(svg("M47 60 Q50 56 53 60 V66 H47 Z M47 76 Q50 72 53 76 V82 H47 Z"), Color(0xFF8B5A2B))
        }
        7 -> { // Qalam: reed pen and inkwell on parchment
            val sq = svg(SQ)
            drawPath(sq, Color(0xFFF3E6C8)); st(sq, GOLD, 2f)
            st(svg("M18 40 Q34 30 50 40 T84 38"), Color(0xFF1F2233), 3.2f)
            drawCircle(Color(0xFFA63A2C), 3f, Offset(62f, 28f))
            drawPath(svg("M24 86 Q22 66 34 64 H46 Q58 66 56 86 Z"), Color(0xFF1F2233))
            drawRect(Color(0xFF3A3F5C), Offset(30f, 60f), Size(20f, 4f))
            ln(Color(0xFF8B5A2B), 44f, 70f, 80f, 20f, 5f)
            drawPath(svg("M80 20 L86 12 L83 22 Z"), Color(0xFF1F2233))
        }
        8 -> { // Constellation: indigo night with joined stars
            drawPath(circlePath(), Color(0xFF1D2352))
            val pts = listOf(26f to 36f, 42f to 24f, 58f to 38f, 74f to 28f, 68f to 62f, 46f to 70f, 30f to 58f)
            st(Path().apply { pts.forEachIndexed { k, (x, y) -> if (k == 0) moveTo(x, y) else lineTo(x, y) } }, G, 1.4f, 0.7f)
            pts.forEachIndexed { k, (x, y) -> drawPath(star(4, if (k % 2 == 0) 5f else 3.4f, if (k % 2 == 0) 1.5f else 1.1f, x, y), if (k % 3 != 0) C else G) }
        }
        else -> { // Lattice: the last tile, a gold-rimmed hexagon of woven lattice
            val h = hex()
            drawPath(h, Color(0xFF24686C)); st(h, GOLD, 3.5f)
            listOf(38f to 2.2f, 27f to 2f, 16f to 1.8f).forEach { (r, w) -> st(hex(r), G, w) }
            for (k in 0 until 6) {
                val a = Math.toRadians(60.0 * k - 90); val b = Math.toRadians(60.0 * k - 60)
                ln(G, 50f, 50f, 50 + 38 * cos(a).toFloat(), 50 + 38 * sin(a).toFloat(), 1.8f)
                ln(G, 50f, 50f, 50 + 33 * cos(b).toFloat(), 50 + 33 * sin(b).toFloat(), 1.2f, 0.7f)
                drawCircle(C, 2.4f, Offset(50 + 38 * cos(a).toFloat(), 50 + 38 * sin(a).toFloat()))
            }
            drawPath(star(6, 9f, 5f), G)
        }
    }
}

/** One tile at [size]: earned (in colour), next (faint, gold outline) or locked (dashed, with its day count). */
@Composable
fun TileArt(index: Int, state: TileState, size: Dp, modifier: Modifier = Modifier) {
    val t = Tiles.all[index]
    val label = when (state) { TileState.EARNED -> "${t.name} tile, earned"; TileState.NEXT -> "${t.name} tile, next, at ${t.days} days"; TileState.LOCKED -> "${t.name} tile, at ${t.days} days" }
    Box(modifier.size(size).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        val sil = remember(index) { silhouette(index) }
        Canvas(Modifier.size(size)) {
            val k = this.size.minDimension / 108f
            scale(k, k, pivot = Offset.Zero) {
                translate(4f, 4f) {
                    when (state) {
                        TileState.EARNED -> clipPath(sil) { art(index) }
                        TileState.NEXT -> {
                            drawContext.canvas.saveLayer(Rect(0f, 0f, 100f, 100f), androidx.compose.ui.graphics.Paint().apply { alpha = 0.3f })
                            clipPath(sil) { art(index) }
                            drawContext.canvas.restore()
                            st(sil, GOLD, 2.6f)
                        }
                        TileState.LOCKED -> drawPath(sil, GOLD, alpha = 0.8f, style = Stroke(2.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 6f))))
                    }
                }
            }
        }
        if (state == TileState.LOCKED) {
            Text("${t.days}", fontFamily = FrauncesFontFamily, fontSize = (size.value * (if (t.days < 100) 0.28f else 0.23f)).sp, color = Color(0xFFA0896A))
        }
    }
}

fun tileState(index: Int, longest: Int): TileState = when {
    longest >= Tiles.all[index].days -> TileState.EARNED
    Tiles.next(longest) == index -> TileState.NEXT
    else -> TileState.LOCKED
}
