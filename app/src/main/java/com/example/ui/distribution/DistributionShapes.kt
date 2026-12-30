package com.example.ui.distribution

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Arch window shape: rounded semi-circle top, straight vertical sides, flat bottom.
 */
val ArchWindowShape = GenericShape { size, _ ->
    val r = size.width / 2f
    val topRect = Rect(0f, 0f, size.width, size.width)
    arcTo(rect = topRect, startAngleDegrees = 180f, sweepAngleDegrees = 180f, forceMoveTo = false)
    lineTo(size.width, size.height)
    lineTo(0f, size.height)
    close()
}

/**
 * Clean Arch Window vector outline or filled icon.
 */
@Composable
fun ArchWindowVector(
    modifier: Modifier = Modifier,
    outlineColor: Color = QuranBaantoDesignSystem.colors.gold,
    fillColor: Color? = null,
    strokeWidth: Dp = 1.6.dp
) {
    Spacer(
        modifier = modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val r = w / 2f
            val strokePx = strokeWidth.toPx()

            val path = Path().apply {
                moveTo(0f, h)
                lineTo(0f, r)
                arcTo(
                    rect = Rect(0f, 0f, w, w),
                    startAngleDegrees = 180f,
                    sweepAngleDegrees = 180f,
                    forceMoveTo = false
                )
                lineTo(w, h)
                close()
            }

            onDrawBehind {
                if (fillColor != null) {
                    drawPath(path = path, color = fillColor)
                }
                drawPath(
                    path = path,
                    color = outlineColor,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }
    )
}

/**
 * Beaded 30-portion circular ring vector icon.
 * Matches Monthly Quran khatm icon from reference screenshots.
 */
@Composable
fun BeadedCircleVector(
    modifier: Modifier = Modifier,
    totalBeads: Int = 30,
    completedBeads: Int = 0,
    // Which beads (para - 1) are done. When given, it decides the green beads instead of
    // "the first completedBeads", so a done Para 5 lights bead 5, not bead 1.
    completedIndices: Set<Int>? = null,
    singleWineIndex: Int? = null,
    wineIndices: Set<Int> = emptySet(),
    goldColor: Color = QuranBaantoDesignSystem.colors.gold,
    pineColor: Color = QuranBaantoDesignSystem.colors.pine,
    wineColor: Color = QuranBaantoDesignSystem.colors.wineFill,
    unclaimedColor: Color = Color(0xFF333842)
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)
        val radius = (w / 2f) * 0.82f
        val beadRadius = (w / 2f) * 0.082f

        for (i in 0 until totalBeads) {
            // angle from top (-90 degrees) clockwise
            val angle = (-90.0 + (i.toDouble() / totalBeads) * 360.0) * (PI / 180.0)
            val bx = center.x + radius * cos(angle).toFloat()
            val by = center.y + radius * sin(angle).toFloat()

            val isDone = if (completedIndices != null) i in completedIndices else i < completedBeads
            val color = when {
                isDone -> pineColor
                i == singleWineIndex || i in wineIndices -> wineColor
                else -> goldColor.copy(alpha = 0.85f)
            }

            drawCircle(
                color = color,
                radius = beadRadius,
                center = Offset(bx, by)
            )
        }
    }
}

/**
 * Concentric Target Circles vector icon with center filled dot.
 * Matches Amal recitation icon from reference screenshots.
 */
@Composable
fun ConcentricCirclesVector(
    modifier: Modifier = Modifier,
    pineColor: Color = QuranBaantoDesignSystem.colors.pine,
    strokeColor: Color = QuranBaantoDesignSystem.colors.gold.copy(alpha = 0.65f),
    strokeWidth: Dp = 1.4.dp
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val center = Offset(w / 2f, h / 2f)
        val outerRadius = (w / 2f) * 0.88f
        val innerRadius = outerRadius * 0.65f
        val dotRadius = innerRadius * 0.48f

        // Outer ring
        drawCircle(
            color = strokeColor,
            radius = outerRadius,
            center = center,
            style = Stroke(width = strokeWidth.toPx())
        )

        // Middle ring
        drawCircle(
            color = strokeColor.copy(alpha = 0.85f),
            radius = innerRadius,
            center = center,
            style = Stroke(width = strokeWidth.toPx())
        )

        // Center filled pine circle
        drawCircle(
            color = pineColor,
            radius = dotRadius,
            center = center
        )
    }
}

/**
 * Overlapping circles vector icon.
 * Matches Online Room icon from reference screenshots.
 */
@Composable
fun OverlappingCirclesVector(
    modifier: Modifier = Modifier,
    colors: com.example.ui.theme.QuranBaantoColors = QuranBaantoDesignSystem.colors
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Circle 1 (Pine)
        drawCircle(
            color = colors.pine,
            radius = w * 0.38f,
            center = Offset(w * 0.38f, h * 0.52f)
        )

        // Circle 2 (Gold)
        drawCircle(
            color = colors.gold,
            radius = w * 0.30f,
            center = Offset(w * 0.68f, h * 0.40f)
        )

        // Circle 3 (Small Charcoal/Accent)
        drawCircle(
            color = if (colors.isDark) Color(0xFF0F1E19) else Color(0xFF1B1B19),
            radius = w * 0.16f,
            center = Offset(w * 0.62f, h * 0.76f)
        )
    }
}

/**
 * Smooth flowing wave progress track.
 * Progress fills in pine from left to right, background track in soft gold or neutral.
 */
@Composable
fun WaveTrack(
    progress: Float,
    modifier: Modifier = Modifier,
    pineColor: Color = QuranBaantoDesignSystem.colors.pine,
    trackColor: Color = QuranBaantoDesignSystem.colors.gold.copy(alpha = 0.35f),
    strokeWidth: Dp = 2.4.dp
) {
    val clamped = progress.coerceIn(0f, 1f)

    Spacer(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val midY = h / 2f
                val amp = 2.8.dp.toPx()
                val strokePx = strokeWidth.toPx()

                val fullPath = Path().apply {
                    moveTo(0f, midY)
                    cubicTo(w * 0.25f, midY - amp, w * 0.75f, midY + amp, w, midY)
                }

                val progressPath = if (clamped > 0.01f) {
                    val progressW = w * clamped
                    Path().apply {
                        moveTo(0f, midY)
                        val c1x = (w * 0.25f) * clamped
                        val c2x = (w * 0.75f) * clamped
                        cubicTo(c1x, midY - amp, c2x, midY + amp * clamped, progressW, midY)
                    }
                } else null

                onDrawBehind {
                    drawPath(
                        path = fullPath,
                        color = trackColor,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    if (progressPath != null) {
                        drawPath(
                            path = progressPath,
                            color = pineColor,
                            style = Stroke(width = strokePx * 1.15f, cap = StrokeCap.Round)
                        )
                    }
                }
            }
    )
}

/**
 * Segmented allocation bar for Local Rooms (30 Paras or custom Amal target).
 * Matches Local_one-time_room and Local_monthly_room screenshots.
 */
@Composable
fun SegmentedAllocationBar(
    allocations: List<Int>,
    total: Int = 30,
    modifier: Modifier = Modifier
) {
    val colors = listOf(
        QuranBaantoDesignSystem.colors.pine,
        Color(0xFF333842),
        QuranBaantoDesignSystem.colors.gold,
        Color(0xFF3F6C5B),
        Color(0xFF756A54),
        Color(0xFF9FA8A3),
        QuranBaantoDesignSystem.colors.wineFill
    )

    val valid = allocations.filter { it > 0 }
    val sum = valid.sum().coerceAtLeast(1)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(14.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(QuranBaantoDesignSystem.colors.softNeutral.copy(alpha = 0.5f)),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp)
    ) {
        if (valid.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(QuranBaantoDesignSystem.colors.softNeutral)
            )
        } else {
            valid.forEachIndexed { index, count ->
                val weight = (count.toFloat() / maxOf(sum, total).toFloat()).coerceAtLeast(0.01f)
                Box(
                    modifier = Modifier
                        .weight(weight)
                        .fillMaxHeight()
                        .background(colors[index % colors.size])
                )
            }
            if (sum < total) {
                val remainingWeight = ((total - sum).toFloat() / total.toFloat()).coerceAtLeast(0.01f)
                Box(
                    modifier = Modifier
                        .weight(remainingWeight)
                        .fillMaxHeight()
                        .background(Color.Transparent)
                )
            }
        }
    }
}

enum class ParaTileState {
    OPEN,      // Gold outline, transparent bg
    CLAIMED,   // Black/dark slate fill, cream text
    COMPLETED, // Pine green fill, cream text
    YOURS      // Wine fill, cream text
}

/**
 * Arch-shaped button tile for the 30-para grid (Online One-Time room & Choose Paras).
 * Exactly matches Online_one-time_room and Online_monthly___choose_paras screenshots.
 */
@Composable
fun ArchParaTile(
    paraNumber: Int,
    state: ParaTileState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    val isDark = colors.isDark

    val bgColor = when (state) {
        ParaTileState.OPEN -> Color.Transparent
        ParaTileState.CLAIMED -> if (isDark) Color(0xFF2B3B33) else Color(0xFF1B1B19)
        ParaTileState.COMPLETED -> colors.pine
        ParaTileState.YOURS -> if (isDark) Color(0xFF8A3A50) else Color(0xFF642B3A)
    }

    val textColor = when (state) {
        ParaTileState.OPEN -> colors.text
        ParaTileState.CLAIMED -> if (isDark) Color(0xFFA6A493) else Color(0xFFF1EBDD)
        ParaTileState.COMPLETED -> colors.onPine
        ParaTileState.YOURS -> Color(0xFFF1EBDD)
    }

    val borderModifier = if (state == ParaTileState.OPEN) {
        Modifier.border(1.4.dp, colors.gold, ArchWindowShape)
    } else Modifier

    Box(
        modifier = modifier
            .size(width = 46.dp, height = 56.dp)
            .clip(ArchWindowShape)
            .background(bgColor)
            .then(borderModifier)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = paraNumber.toString(),
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = textColor
        )
    }
}

/**
 * Wave shape for the bottom edge of the Online Room pine banner.
 */
val OnlineHeaderWaveShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, h - 30f)
    cubicTo(
        w * 0.72f, h - 8f,
        w * 0.28f, h - 52f,
        0f, h - 22f
    )
    close()
}

/**
 * The green room header shared by every room (4.1.2): back, round icons (help, reminders, QR,
 * share), the room name, one line with its type and code, and a Host tag that opens Admin powers.
 */
@Composable
fun OnlineArchitecturalHeader(
    title: String,
    roomPasscode: String?,
    isHost: Boolean = false,
    roleBadgeText: String = "Host",
    onBack: () -> Unit,
    onShowQrCode: () -> Unit,
    onOpenDueReminder: () -> Unit,
    onCopyCode: () -> Unit,
    onOpenAdminPowers: (() -> Unit)? = null,
    onOpenHelp: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onShareRoom: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    complete: Boolean = false
) {
    val colors = com.example.ui.theme.QuranBaantoDesignSystem.colors
    val pineBg = if (colors.isDark) Color(0xFF1A342D) else Color(0xFF1F3D36)
    val creamText = Color(0xFFF1EBDD)
    val ring = Color(0x59F1EBDD)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(pineBg)
            .windowInsetsPadding(WindowInsets.statusBars)
            .padding(start = 14.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = creamText,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onOpenHelp != null) {
                    com.example.ui.components.CalmIconButton(
                        "How this room works", onOpenHelp, Modifier.testTag("room_help_button"),
                        tint = creamText, border = ring, draw = com.example.ui.components.CalmIcons.help
                    )
                }
                if (onEdit != null) {
                    com.example.ui.components.CalmIconButton(
                        "Edit room", onEdit, Modifier.testTag("room_edit_button"),
                        tint = creamText, border = ring, draw = com.example.ui.components.CalmIcons.edit
                    )
                }
                if (roomPasscode != null) {
                    com.example.ui.components.CalmIconButton(
                        "Reminders", onOpenDueReminder, Modifier.testTag("room_reminder_button"),
                        tint = creamText, border = ring, draw = com.example.ui.components.CalmIcons.bell
                    )
                    com.example.ui.components.CalmIconButton(
                        "Show QR code", onShowQrCode, Modifier.testTag("room_qr_button"),
                        tint = creamText, border = ring, draw = com.example.ui.components.CalmIcons.qr
                    )
                }
                com.example.ui.components.CalmIconButton(
                    if (onShareRoom != null) "Share room" else "Copy code",
                    onShareRoom ?: onCopyCode,
                    Modifier.testTag("room_share_button"),
                    tint = creamText, border = ring,
                    draw = if (onShareRoom != null) com.example.ui.components.CalmIcons.share else com.example.ui.components.CalmIcons.copy
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = title,
            fontFamily = FrauncesFontFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 30.sp,
            lineHeight = 35.sp,
            color = creamText,
            maxLines = 3,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 6.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Type, code and role as separate chips, so they read as three things, not one sentence.
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        androidx.compose.foundation.layout.FlowRow(
            modifier = Modifier.padding(start = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (complete) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFE2C891))
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("room_complete_chip")
                ) {
                    androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
                        val w = size.width; val sw = 2.dp.toPx(); val c = Color(0xFF0F1E19)
                        drawLine(c, androidx.compose.ui.geometry.Offset(w * .15f, w * .55f), androidx.compose.ui.geometry.Offset(w * .4f, w * .8f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                        drawLine(c, androidx.compose.ui.geometry.Offset(w * .4f, w * .8f), androidx.compose.ui.geometry.Offset(w * .88f, w * .22f), sw, androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                    Spacer(Modifier.size(width = 6.dp, height = 1.dp))
                    Text("Complete", fontFamily = InterFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF0F1E19))
                }
            }
            if (subtitle != null) {
                Text(
                    text = subtitle.removePrefix("Online, ").replaceFirstChar { it.uppercase() },
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = creamText.copy(alpha = 0.9f),
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, creamText.copy(alpha = 0.35f), CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("room_type_chip")
                )
            }
            if (roomPasscode != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(creamText.copy(alpha = 0.12f))
                        .clickable(onClickLabel = "Copy code") { onCopyCode() }
                        .padding(start = 12.dp, end = 10.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("room_code_line")
                ) {
                    Text(
                        text = roomPasscode,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        letterSpacing = 0.6.sp,
                        color = creamText
                    )
                    Spacer(Modifier.size(width = 6.dp, height = 1.dp))
                    androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
                        val w = size.width; val sw = 1.3.dp.toPx(); val c = creamText.copy(alpha = 0.8f)
                        drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(w * .3f, 0f), size = androidx.compose.ui.geometry.Size(w * .7f, w * .7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                        drawRoundRect(c, topLeft = androidx.compose.ui.geometry.Offset(0f, w * .3f), size = androidx.compose.ui.geometry.Size(w * .7f, w * .7f), cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(sw))
                    }
                }
            }
            if (isHost && onOpenAdminPowers != null) {
                Text(
                    text = roleBadgeText.lowercase().replaceFirstChar { it.uppercase() },
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color(0xFF1F3D36),
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(creamText)
                        .clickable(onClickLabel = "Open admin powers") { onOpenAdminPowers() }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("admin_powers_button")
                )
            }
        }
    }
}

