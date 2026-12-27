package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem

/*
 * The calm building blocks shared by Home, Progress, Distributions, rooms and Settings (4.1.2):
 * one green pill for the main action, outlined pills for the rest, serif section titles,
 * underlined text tabs, thin progress bars and week dots.
 */

/** Text on a filled pine button: white in light mode, cream in dark. */
private val OnPine = Color(0xFFFFFFFF)

@Composable
fun CalmPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    height: Dp = 52.dp
) {
    val colors = QuranBaantoDesignSystem.colors
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (enabled) colors.pine else colors.softNeutral,
        modifier = modifier.fillMaxWidth().heightIn(min = height)
    ) {
        Box(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(
                text,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp,
                color = if (enabled) OnPine else colors.mutedText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun CalmOutlineButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    height: Dp = 50.dp
) {
    val colors = QuranBaantoDesignSystem.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, if (strong) colors.pineStrokes else colors.rules.copy(alpha = 1f).let { if (colors.isDark) it else Color(0xFFDCD2BF) }),
        modifier = modifier.heightIn(min = height)
    ) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 13.dp), contentAlignment = Alignment.Center) {
            Text(
                text,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp,
                color = if (strong) colors.pineText else colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Small pill button used in rows (Mark read, Nudge, Add). */
@Composable
fun CalmSmallButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    leadingCheck: Boolean = false
) {
    val colors = QuranBaantoDesignSystem.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (filled) colors.pine else Color.Transparent,
        border = if (filled) null else BorderStroke(1.5.dp, colors.pineStrokes),
        modifier = modifier.heightIn(min = 40.dp)
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingCheck) {
                Canvas(Modifier.size(12.dp)) {
                    val s = size.width
                    val p = androidx.compose.ui.graphics.Path().apply {
                        moveTo(s * 0.1f, s * 0.55f); lineTo(s * 0.4f, s * 0.85f); lineTo(s * 0.92f, s * 0.2f)
                    }
                    drawPath(p, if (filled) OnPine else colors.pineText, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
            Text(
                text,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                color = if (filled) OnPine else colors.pineText,
                maxLines = 1
            )
        }
    }
}

/** A serif section title with an optional muted note on the right. */
@Composable
fun CalmSectionTitle(
    title: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    size: Int = 22
) {
    val colors = QuranBaantoDesignSystem.colors
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            fontFamily = FrauncesFontFamily,
            fontSize = size.sp,
            lineHeight = (size + 6).sp,
            color = colors.text,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (note != null) {
            Spacer(Modifier.width(12.dp))
            Text(note, fontFamily = InterFontFamily, fontSize = 13.sp, color = colors.mutedText, maxLines = 1)
        }
    }
}

/** Underlined text tabs (Streak / Plans / Circles, All / Local / Online). */
@Composable
fun CalmTabs(
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "tab"
) {
    val colors = QuranBaantoDesignSystem.colors
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        tabs.forEachIndexed { i, t ->
            val on = i == selected
            Column(
                Modifier
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = on }
                    .testTag("${testTagPrefix}_$i")
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    t,
                    fontFamily = InterFontFamily,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    fontSize = 16.sp,
                    color = if (on) colors.text else colors.mutedText
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .height(2.dp)
                        .width(if (on) 28.dp else 0.dp)
                        .background(colors.pine)
                )
            }
        }
    }
}

/** A thin rounded progress bar. */
@Composable
fun CalmProgressBar(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val colors = QuranBaantoDesignSystem.colors
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(colors.softNeutral)
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .clip(RoundedCornerShape(50))
                .background(colors.pineStrokes)
        )
    }
}

/** Seven day dots with letters under them; today has a gold ring. */
@Composable
fun CalmWeekDots(days: List<DayBubbleItem>, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        days.forEach { d ->
            val read = d.status == DayBubbleStatus.PAST_READ || d.status == DayBubbleStatus.TODAY_READ
            val today = d.status == DayBubbleStatus.TODAY || d.status == DayBubbleStatus.TODAY_READ
            val label = when (d.status) {
                DayBubbleStatus.PAST_READ -> "read"
                DayBubbleStatus.PAST_MISSED -> "missed"
                DayBubbleStatus.TODAY_READ -> "today, read"
                DayBubbleStatus.TODAY -> "today, not read yet"
                else -> "coming up"
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${d.dayLetter}, $label" }
            ) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    if (today) {
                        Box(Modifier.size(18.dp).border(1.5.dp, colors.gold, CircleShape))
                    }
                    Box(
                        Modifier
                            .size(if (today && !read) 0.dp else 10.dp)
                            .clip(CircleShape)
                            .background(if (read) colors.pineStrokes else colors.softNeutral)
                    )
                }
                Text(
                    d.dayLetter,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    fontWeight = if (today) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (today) colors.text else colors.mutedText
                )
            }
        }
    }
}

/** Little "Host" tag next to rooms you run. */
@Composable
fun HostTag(modifier: Modifier = Modifier, onDark: Boolean = false) {
    val colors = QuranBaantoDesignSystem.colors
    Text(
        "Host",
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        color = if (onDark) Color(0xFF1F3D36) else colors.pineText,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(if (onDark) Color(0xFFF1EBDD) else colors.pine.copy(alpha = 0.14f))
            .padding(horizontal = 9.dp, vertical = 3.dp)
    )
}

/** Amal progress: a gold ring with a pine arc for the share done and a pine dot in the middle. */
@Composable
fun AmalProgressIcon(fraction: Float, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    Canvas(modifier) {
        val stroke = size.width * 0.06f
        val r = size.width / 2f - stroke
        val tl = Offset(center.x - r, center.y - r)
        drawCircle(colors.gold, r, center, style = Stroke(size.width * 0.04f))
        drawArc(
            colors.pineStrokes, -90f, 360f * fraction.coerceIn(0f, 1f), false, tl, Size(r * 2, r * 2),
            style = Stroke(stroke, cap = StrokeCap.Round)
        )
        drawCircle(colors.pineStrokes, size.width * 0.14f, center)
    }
}

/** One-time khatm icon: the arch, filling with pine from the bottom as paras are read. */
@Composable
fun ArchFillIcon(fraction: Float, modifier: Modifier = Modifier) {
    val colors = QuranBaantoDesignSystem.colors
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val left = w * 0.23f
        val right = w * 0.77f
        val top = h * 0.12f
        val bottom = h * 0.88f
        val aw = right - left
        val arch = androidx.compose.ui.graphics.Path().apply {
            moveTo(left, bottom)
            lineTo(left, top + aw / 2)
            arcTo(androidx.compose.ui.geometry.Rect(left, top, right, top + aw), 180f, 180f, false)
            lineTo(right, bottom)
            close()
        }
        val f = fraction.coerceIn(0f, 1f)
        if (f > 0f) {
            clipPath(arch) {
                val fillTop = bottom - (bottom - top) * f.coerceAtLeast(0.12f)
                drawRect(colors.pineStrokes, Offset(left, fillTop), Size(aw, bottom - fillTop))
            }
        }
        drawPath(arch, colors.gold, style = Stroke(w * 0.04f))
    }
}

/** Card background used for the rooms card and the streak freeze card. */
@Composable
fun calmCardColor(): Color {
    val colors = QuranBaantoDesignSystem.colors
    return if (colors.isDark) Color(0xFF1E2227) else Color(0xFFEDE5D5)
}

/** Round outlined icon button (44dp), with the icon drawn by [draw]. */
@Composable
fun CalmIconButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = QuranBaantoDesignSystem.colors.text,
    border: Color = QuranBaantoDesignSystem.colors.gold,
    background: Color = Color.Transparent,
    draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit
) {
    Box(
        modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background)
            .border(1.dp, border, CircleShape)
            .clickable(role = Role.Button, onClickLabel = description) { onClick() }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(20.dp)) { draw(tint) }
    }
}

/** Padding for a screen's main column, matching the canvas (28dp sides). */
val CalmScreenPadding = PaddingValues(horizontal = 28.dp)

/** The big number under a room header: its picture, "9 of 30" and what that counts. */
@Composable
fun RoomStatRow(big: String, small: String, modifier: Modifier = Modifier, icon: @Composable () -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(18.dp))
        Column {
            Text(big, fontFamily = FrauncesFontFamily, fontSize = 26.sp, lineHeight = 32.sp, color = colors.text)
            Spacer(Modifier.height(2.dp))
            Text(small, fontFamily = InterFontFamily, fontSize = 14.sp, color = colors.mutedText)
        }
    }
}

/** One of your paras in a room: its name, a link to open it, and one button to mark it read. */
@Composable
fun RoomParaRow(
    para: Int,
    forName: String?,
    done: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("my_para_row_$para"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .clickable(role = Role.Button, onClickLabel = "Open Para $para") { onOpen() }
                    .testTag("open_para_$para")
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("Para $para", fontFamily = FrauncesFontFamily, fontSize = 20.sp, color = colors.text)
                    if (forName != null) {
                        Text(
                            " for $forName",
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            color = colors.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
                Text(
                    "Open to read",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 13.sp,
                    color = colors.pineText,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            CalmSmallButton(
                text = if (done) "Read" else "Mark read",
                onClick = onToggle,
                filled = done,
                leadingCheck = done,
                modifier = Modifier.testTag("mark_para_$para")
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.softNeutral))
    }
}
