package com.example.ui.streak

import com.example.ui.profile.opensProfile
import androidx.compose.ui.text.withStyle

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.db.StreakCircleEntity
import com.example.data.db.StreakCircleMemberEntity
import com.example.ui.components.WaveDivider
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.util.RoomQrCodeHelper

/**
 * Page 2 of Progress Pager: Circles
 * Matches Circles_b4e31d99.png & Circles___dark_2b993fdc.png precisely.
 * Uses only real circles & members from DB, syncing todayPagesRead live.
 */
@Composable
fun CirclesPage(
    circles: List<StreakCircleEntity>,
    allMembers: List<StreakCircleMemberEntity>,
    todayPagesRead: Int,
    onCircleClick: (Long) -> Unit,
    onOpenCreateCircle: () -> Unit,
    onOpenJoinCircle: () -> Unit,
    onGoToPlans: () -> Unit,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    var showChooserDialog by remember { mutableStateOf(false) }

    val membersByCircle = remember(allMembers) { allMembers.groupBy { it.circleId } }
    val totalFriendsCount = remember(allMembers) {
        allMembers.count { !it.isCurrentUser }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp)
                    .padding(top = 20.dp)
            ) {
                val subtitleText = if (circles.isEmpty()) {
                    "No circles yet"
                } else {
                    val circleWord = if (circles.size == 1) "circle" else "circles"
                    val memberLabel = if (totalFriendsCount > 0) {
                        "$totalFriendsCount ${if (totalFriendsCount == 1) "friend" else "friends"}"
                    } else {
                        val totalMem = allMembers.size
                        "$totalMem ${if (totalMem == 1) "member" else "members"}"
                    }
                    "${circles.size} $circleWord · $memberLabel"
                }
                Text(
                    text = subtitleText,
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    color = colors.mutedText
                )
            }

            // Centerpiece Organic Cluster OR Clean Empty State
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                if (circles.isEmpty()) {
                    EmptyCirclesCluster(
                        onClick = { showChooserDialog = true },
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                } else {
                    val boxMaxWidth = maxWidth
                    val boxMaxHeight = maxHeight
                    val sortedCircles = remember(circles, membersByCircle) {
                        circles.sortedByDescending { membersByCircle[it.id]?.size ?: 1 }
                    }
                    val firstCluster = sortedCircles.take(4)
                    val extraCircles = sortedCircles.drop(4)

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        OrganicCirclesCluster(
                            circles = firstCluster,
                            membersByCircle = membersByCircle,
                            todayPagesRead = todayPagesRead,
                            availableWidth = boxMaxWidth,
                            availableHeight = (boxMaxHeight.coerceAtLeast(320.dp)).coerceAtMost(420.dp),
                            onCircleClick = onCircleClick
                        )

                        if (extraCircles.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                extraCircles.forEach { circle ->
                                    val members = membersByCircle[circle.id].orEmpty()
                                    val doneCount = countDoneMembers(members, todayPagesRead, circle.dailyPages)
                                    val palette = resolveCirclePalette(circle.colorIndex, colors)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(palette.fill)
                                            .clickable { onCircleClick(circle.id) }
                                            .padding(horizontal = 18.dp, vertical = 14.dp)
                                            .testTag("circle_bubble_${circle.id}"),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = circle.name,
                                            fontFamily = FrauncesFontFamily,
                                            fontSize = 18.sp,
                                            color = palette.textColor
                                        )
                                        Text(
                                            text = "$doneCount of ${members.size} read today",
                                            fontFamily = InterFontFamily,
                                            fontSize = 13.sp,
                                            color = palette.subTextColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Action & Pager Footer
            Column(modifier = Modifier.fillMaxWidth()) {
                RightExtendingPillButton(
                    text = "Create or join a circle",
                    onClick = { showChooserDialog = true },
                    modifier = Modifier.testTag("create_or_join_circle_button")
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = if (circles.isEmpty()) {
                        "Create a circle or enter an invite code to read together."
                    } else {
                        "Tap a circle to see who's in it and nudge them."
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.mutedText,
                    modifier = Modifier.padding(horizontal = 28.dp)
                )
            }
        }
    }

    // Create or Join Circle Modal
    if (showChooserDialog) {
        Dialog(onDismissRequest = { showChooserDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.background,
                border = BorderStroke(1.dp, colors.gold.copy(alpha = 0.55f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "CIRCLES",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp,
                            color = colors.mutedText
                        )
                        IconButton(
                            onClick = { showChooserDialog = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = colors.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "Read together",
                        fontFamily = FrauncesFontFamily,
                        fontSize = 28.sp,
                        color = colors.text
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Start a private circle with family or enter a friend's invite code.",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        color = colors.mutedText
                    )

                    Spacer(modifier = Modifier.height(16.dp))
                    WaveDivider(color = colors.gold.copy(alpha = 0.55f), strokeWidth = 1.2.dp)
                    Spacer(modifier = Modifier.height(18.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(colors.pine)
                            .clickable {
                                showChooserDialog = false
                                onOpenCreateCircle()
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("chooser_create_circle_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Create a new circle",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = Color(0xFFF1EBDD)
                            )
                            Text(
                                text = "→",
                                fontFamily = InterFontFamily,
                                fontSize = 16.sp,
                                color = Color(0xFFF1EBDD)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .border(1.3.dp, colors.gold.copy(alpha = 0.8f), RoundedCornerShape(24.dp))
                            .clickable {
                                showChooserDialog = false
                                onOpenJoinCircle()
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("chooser_join_circle_button")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Join with invite code",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                                color = colors.text
                            )
                            Text(
                                text = "→",
                                fontFamily = InterFontFamily,
                                fontSize = 16.sp,
                                color = colors.pineText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCirclesCluster(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .clickable { onClick() }
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier.size(164.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                drawCircle(
                    color = colors.gold.copy(alpha = 0.25f),
                    radius = r - 12.dp.toPx(),
                    style = Stroke(width = 1.2.dp.toPx())
                )
                drawArc(
                    color = colors.gold,
                    startAngle = -65f,
                    sweepAngle = 210f,
                    useCenter = false,
                    topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                    size = Size(size.width - 8.dp.toPx(), size.height - 8.dp.toPx()),
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
                drawCircle(
                    color = colors.softNeutral,
                    radius = r - 22.dp.toPx()
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "0",
                    fontFamily = FrauncesFontFamily,
                    fontSize = 42.sp,
                    color = colors.pineText
                )
                Text(
                    text = "circles",
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = colors.mutedText
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            text = "No circles yet",
            fontFamily = FrauncesFontFamily,
            fontSize = 24.sp,
            color = colors.text
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "Keep each other consistent with daily gentle nudges.",
            fontFamily = InterFontFamily,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            color = colors.mutedText
        )
    }
}

@Composable
private fun OrganicCirclesCluster(
    circles: List<StreakCircleEntity>,
    membersByCircle: Map<Long, List<StreakCircleMemberEntity>>,
    todayPagesRead: Int,
    availableWidth: Dp,
    availableHeight: Dp,
    onCircleClick: (Long) -> Unit
) {
    val scale = (availableWidth / 390.dp).coerceIn(0.82f, 1.15f)
    val clusterHeight = availableHeight.coerceIn(280.dp, 390.dp)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(clusterHeight)
    ) {
        when (circles.size) {
            1 -> {
                val c = circles[0]
                CircleOrbBubble(
                    circle = c,
                    members = membersByCircle[c.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 210.dp * scale,
                    isPrimary = true,
                    onClick = { onCircleClick(c.id) },
                    modifier = Modifier.align(Alignment.Center)
                )
            }
            2 -> {
                val c0 = circles[0]
                val c1 = circles[1]
                CircleOrbBubble(
                    circle = c0,
                    members = membersByCircle[c0.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 196.dp * scale,
                    isPrimary = true,
                    onClick = { onCircleClick(c0.id) },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = 24.dp * scale, y = 24.dp * scale)
                )
                CircleOrbBubble(
                    circle = c1,
                    members = membersByCircle[c1.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 144.dp * scale,
                    isPrimary = false,
                    onClick = { onCircleClick(c1.id) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = (-24).dp * scale, y = (-26).dp * scale)
                )
            }
            3 -> {
                val c0 = circles[0]
                val c1 = circles[1]
                val c2 = circles[2]
                CircleOrbBubble(
                    circle = c0,
                    members = membersByCircle[c0.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 192.dp * scale,
                    isPrimary = true,
                    onClick = { onCircleClick(c0.id) },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = 20.dp * scale, y = 14.dp * scale)
                )
                CircleOrbBubble(
                    circle = c1,
                    members = membersByCircle[c1.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 140.dp * scale,
                    isPrimary = false,
                    onClick = { onCircleClick(c1.id) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (-14).dp * scale, y = 10.dp * scale)
                )
                CircleOrbBubble(
                    circle = c2,
                    members = membersByCircle[c2.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 116.dp * scale,
                    isPrimary = false,
                    onClick = { onCircleClick(c2.id) },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = 46.dp * scale, y = (-12).dp * scale)
                )
            }
            else -> {
                val c0 = circles[0]
                val c1 = circles[1]
                val c2 = circles[2]
                val c3 = circles[3]
                CircleOrbBubble(
                    circle = c0,
                    members = membersByCircle[c0.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 188.dp * scale,
                    isPrimary = true,
                    onClick = { onCircleClick(c0.id) },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset(x = 20.dp * scale, y = 10.dp * scale)
                )
                CircleOrbBubble(
                    circle = c1,
                    members = membersByCircle[c1.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 136.dp * scale,
                    isPrimary = false,
                    onClick = { onCircleClick(c1.id) },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .offset(x = (-16).dp * scale, y = 4.dp * scale)
                )
                CircleOrbBubble(
                    circle = c2,
                    members = membersByCircle[c2.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 108.dp * scale,
                    isPrimary = false,
                    onClick = { onCircleClick(c2.id) },
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset(x = 46.dp * scale, y = (-26).dp * scale)
                )
                CircleOrbBubble(
                    circle = c3,
                    members = membersByCircle[c3.id].orEmpty(),
                    todayPagesRead = todayPagesRead,
                    diameter = 86.dp * scale,
                    isPrimary = false,
                    onClick = { onCircleClick(c3.id) },
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 6.dp * scale, y = (-4).dp * scale)
                )
            }
        }
    }
}

@Composable
private fun CircleOrbBubble(
    circle: StreakCircleEntity,
    members: List<StreakCircleMemberEntity>,
    todayPagesRead: Int,
    diameter: Dp,
    isPrimary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = QuranBaantoDesignSystem.colors
    val palette = resolveCirclePalette(circle.colorIndex, colors)
    val totalCount = members.size.coerceAtLeast(1)
    val doneCount = countDoneMembers(members, todayPagesRead, circle.dailyPages)
    val statusText = if (isPrimary) "$doneCount of $totalCount read today" else "$doneCount of $totalCount"
    val ringMargin = 8.dp
    val totalSize = diameter + ringMargin * 2

    Box(modifier, contentAlignment = Alignment.Center) {
    Box(
        modifier = Modifier
            .size(totalSize)
            .clip(CircleShape)
            .clickable { onClick() }
            .testTag("circle_bubble_${circle.id}"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 2.dp.toPx()
            val arcInset = 4.dp.toPx()
            val arcSize = Size(size.width - arcInset * 2, size.height - arcInset * 2)
            val topLeft = Offset(arcInset, arcInset)

            // Outer orbital ring matching reference screenshots
            if (palette.useFullPineRing) {
                drawArc(
                    color = colors.pine,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            } else {
                drawArc(
                    color = colors.gold,
                    startAngle = -88f,
                    sweepAngle = 225f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
                drawArc(
                    color = colors.gold.copy(alpha = 0.72f),
                    startAngle = 152f,
                    sweepAngle = 32f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // Inner filled orb
            drawCircle(
                color = palette.fill,
                radius = (diameter.toPx()) / 2f
            )
        }

        Column(
            modifier = Modifier.padding(horizontal = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = circle.name,
                fontFamily = FrauncesFontFamily,
                fontWeight = FontWeight.Normal,
                fontSize = when {
                    diameter >= 175.dp -> 26.sp
                    diameter >= 125.dp -> 18.sp
                    else -> 15.sp
                },
                lineHeight = when {
                    diameter >= 175.dp -> 30.sp
                    diameter >= 125.dp -> 21.sp
                    else -> 17.sp
                },
                color = palette.textColor,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = statusText,
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = if (diameter >= 125.dp) 12.sp else 11.sp,
                color = palette.subTextColor,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
    // 4.2: the circle's streak, on a gold tag sitting on the ring.
    val streakNow = circleStreak(circle)
    if (streakNow > 0) {
        Text(
            text = if (isPrimary) "$streakNow-day streak" else "$streakNow days",
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = if (isPrimary) 13.sp else 11.sp,
            color = Color(0xFF0F1E19),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .offset(y = 8.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFFE2C891))
                .padding(horizontal = if (isPrimary) 14.dp else 10.dp, vertical = 5.dp)
                .testTag("circle_streak_tag_${circle.id}")
        )
    }
    }
}

/**
 * Circle Detail Screen matching Circle_detail_3d77f380.png & Circle_detail___dark_b0288214.png.
 */
@Composable
fun CircleDetailScreen(
    circle: StreakCircleEntity,
    members: List<StreakCircleMemberEntity>,
    todayPagesRead: Int,
    onBack: () -> Unit,
    onReadNow: () -> Unit,
    onNudgeMember: (StreakCircleMemberEntity) -> Unit,
    onDeleteCircle: () -> Unit,
    modifier: Modifier = Modifier,
    onChangeGoal: (Int) -> Unit = {}
) {
    BackHandler { onBack() }

    val colors = QuranBaantoDesignSystem.colors
    val context = LocalContext.current
    var showInviteDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val totalCount = members.size.coerceAtLeast(1)
    val goal = circle.dailyPages.coerceAtLeast(1)
    val doneCount = countDoneMembers(members, todayPagesRead, goal)
    val canEditGoal = !circle.isOnline || members.any { it.isCurrentUser && it.isHost }
    var showGoalDialog by remember { mutableStateOf(false) }
    val domeColor = if (colors.isDark) colors.pine else Color(0xFF1F3D36)
    val cream = Color(0xFFF1EBDD)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        // Top-Right Pine Quarter-Circle Dome with inner Gold concentric arc
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(width = 214.dp, height = 196.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = 192.dp.toPx()
                val topRightCenter = Offset(size.width + 6.dp.toPx(), -14.dp.toPx())
                drawCircle(
                    color = domeColor,
                    radius = r,
                    center = topRightCenter
                )
                drawCircle(
                    color = colors.gold.copy(alpha = 0.55f),
                    radius = r - 52.dp.toPx(),
                    center = topRightCenter,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(top = 24.dp, end = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // 4.2: the circle's own streak in the corner disc.
                Text(
                    text = "${circleStreak(circle)}",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 40.sp,
                    color = if (colors.isDark) Color(0xFF0F1E19) else Color(0xFFE2C891),
                    modifier = Modifier.testTag("circle_streak_count")
                )
                Text(
                    text = "day streak",
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = if (colors.isDark) Color(0xFF0F1E19) else cream
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp)
                    .padding(top = 12.dp, bottom = 16.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("circle_detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.text
                    )
                }

                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = "CIRCLE",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = circle.name,
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 42.sp,
                    lineHeight = 46.sp,
                    letterSpacing = (-0.6).sp,
                    color = colors.text
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${members.size} ${if (members.size == 1) "member" else "members"} · ${circle.roomPasscode}",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = colors.mutedText,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { showDeleteConfirm = true }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = "Leave or delete circle",
                            tint = colors.mutedText,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Leave",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = colors.mutedText,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Goal: ${pagesLabel(goal)} a day",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.sp,
                        color = colors.text,
                        modifier = Modifier.testTag("circle_goal_label")
                    )
                    if (canEditGoal) {
                        Text(
                            text = "Change",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            textDecoration = TextDecoration.Underline,
                            color = colors.pineText,
                            modifier = Modifier
                                .clickable { showGoalDialog = true }
                                .testTag("circle_goal_change")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // The circle streak: one bead a day, and the rule that keeps it.
                val streakNow = circleStreak(circle)
                val beads = streakNow.coerceAtMost(14)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    repeat(beads) { Box(Modifier.size(10.dp).clip(CircleShape).background(colors.pine)) }
                    Box(Modifier.size(10.dp).clip(CircleShape).border(1.5.dp, colors.pine, CircleShape))
                    if (streakNow > 14) Text("+${streakNow - 14}", fontFamily = InterFontFamily, fontSize = 12.sp, color = colors.mutedText)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold, color = colors.text)) {
                            append(if (doneCount >= totalCount) "Everyone has read today. " else "$doneCount of $totalCount have read today. ")
                        }
                        append("The streak only grows when everyone reads. If anyone misses, it breaks at midnight.")
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = colors.mutedText,
                    modifier = Modifier.testTag("circle_streak_rule")
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "TODAY",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (members.isEmpty()) {
                    Text(
                        text = "No members yet. Share your invite code below.",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = colors.mutedText,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    members.forEach { member ->
                        val effectivePages = if (member.isCurrentUser) {
                            maxOf(member.pagesReadToday, todayPagesRead)
                        } else {
                            member.pagesReadToday
                        }
                        val hasRead = member.hasCompletedToday || (member.isCurrentUser && todayPagesRead >= goal)
                        val displayName = if (member.isCurrentUser) {
                            if (member.memberName.equals("You", true)) "You" else "${member.memberName} (You)"
                        } else {
                            member.memberName
                        }
                        val initial = member.memberName.trim().firstOrNull()?.uppercase() ?: "Y"

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            com.example.ui.distribution.InitialAvatar(initial, 44.dp, filled = hasRead)

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(
                                modifier = Modifier.weight(1f).then(
                                    if (member.isCurrentUser || !circle.isOnline) Modifier
                                    else Modifier.opensProfile(member.memberName, true, circle.roomPasscode, member.remoteDocId, "In ${circle.name} with you")
                                )
                            ) {
                                Text(
                                    text = displayName,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp,
                                    color = colors.text
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        hasRead && effectivePages > 0 ->
                                            "$effectivePages ${if (effectivePages == 1) "page" else "pages"} today"
                                        hasRead -> "Read today"
                                        effectivePages > 0 -> "$effectivePages of ${pagesLabel(goal)} today"
                                        else -> "Not yet today"
                                    },
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    color = colors.mutedText
                                )
                            }

                            if (hasRead) {
                                Text(
                                    text = "Done",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    color = colors.pineText
                                )
                            } else if (member.isCurrentUser) {
                                Text(
                                    text = "Read →",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    textDecoration = TextDecoration.Underline,
                                    color = colors.pineText,
                                    modifier = Modifier
                                        .clickable { onReadNow() }
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                )
                            } else if (circle.isOnline) {
                                Text(
                                    text = "Nudge →",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp,
                                    textDecoration = TextDecoration.Underline,
                                    color = colors.wineText,
                                    modifier = Modifier
                                        // Sent through the app: it arrives as a notification on their phone.
                                        .clickable { onNudgeMember(member) }
                                        .padding(vertical = 6.dp, horizontal = 4.dp)
                                        .testTag("nudge_member_${member.id}")
                                )
                            }
                        }

                        HorizontalDivider(thickness = 0.8.dp, color = colors.rules)
                    }
                }
            }

            Box(modifier = Modifier.padding(bottom = 24.dp)) {
                RightExtendingPillButton(
                    text = "Invite a friend",
                    onClick = { showInviteDialog = true },
                    modifier = Modifier.testTag("invite_friend_button")
                )
            }
        }
    }

    // Invite Friend QR / Code Dialog
    if (showInviteDialog) {
        val qrBitmap = remember(circle.roomPasscode, circle.name) {
            RoomQrCodeHelper.generateQrCodeBitmap(circle.roomPasscode, circle.name, 520)
        }
        Dialog(onDismissRequest = { showInviteDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.background,
                border = BorderStroke(1.dp, colors.gold.copy(alpha = 0.6f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "INVITE TO CIRCLE",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp,
                            letterSpacing = 1.2.sp,
                            color = colors.mutedText
                        )
                        IconButton(
                            onClick = { showInviteDialog = false },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = colors.mutedText,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = circle.name,
                        fontFamily = FrauncesFontFamily,
                        fontSize = 26.sp,
                        color = colors.text
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(196.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .border(1.dp, colors.gold.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                                .background(Color(0xFFFDFBF7))
                                .padding(10.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Circle invite QR code",
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                    }

                    Text(
                        text = circle.roomPasscode,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        letterSpacing = 1.5.sp,
                        color = colors.pineText
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .border(1.2.dp, colors.gold.copy(alpha = 0.7f), RoundedCornerShape(22.dp))
                                .clickable {
                                    copyToClipboard(context, "Circle Invite Code", circle.roomPasscode)
                                    com.example.ui.components.AppNotes.show("Code copied: ${circle.roomPasscode}")
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Copy code",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = colors.text
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(colors.pine)
                                .clickable {
                                    RoomQrCodeHelper.shareRoomQrCodeImage(
                                        context = context,
                                        roomName = circle.name,
                                        passcode = circle.roomPasscode,
                                        typeSubtitle = "Reading Circle Invite"
                                    )
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Share invite",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = cream
                            )
                        }
                    }
                }
            }
        }
    }

    if (showGoalDialog) {
        EditCircleGoalDialog(
            current = goal,
            onSave = { newGoal ->
                showGoalDialog = false
                if (newGoal != goal) onChangeGoal(newGoal)
            },
            onDismiss = { showGoalDialog = false }
        )
    }

    // Leave/Delete Confirmation Dialog
    if (showDeleteConfirm) {
        Dialog(onDismissRequest = { showDeleteConfirm = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = colors.background,
                border = BorderStroke(1.dp, colors.wine.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(24.dp)) {
                    Text(
                        text = "Leave circle?",
                        fontFamily = FrauncesFontFamily,
                        fontSize = 24.sp,
                        color = colors.text
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Remove '${circle.name}' and its roster from this device?",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = colors.mutedText
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, colors.rules, RoundedCornerShape(20.dp))
                                .clickable { showDeleteConfirm = false }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Cancel",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 14.sp,
                                color = colors.text
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(20.dp))
                                .background(colors.wine)
                                .clickable {
                                    showDeleteConfirm = false
                                    onDeleteCircle()
                                }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Leave",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = Color(0xFFF1EBDD)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Create a Circle Screen matching Create_a_circle_3f3dc715.png & Create_a_circle___dark_68921c5c.png.
 */
@Composable
fun CreateCircleScreen(
    generatePasscode: (String) -> String,
    onCreateCircle: (name: String, colorIndex: Int, passcode: String, dailyPages: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val colors = QuranBaantoDesignSystem.colors
    val context = LocalContext.current

    var circleName by remember { mutableStateOf("") }
    var selectedColorIndex by remember { mutableIntStateOf(0) }
    var dailyPages by remember { mutableIntStateOf(1) }
    var inviteCode by remember { mutableStateOf(generatePasscode("Circle")) }

    val swatchColors = (0 until CIRCLE_COLOUR_COUNT).map { resolveCirclePalette(it, colors).fill }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        TopRightProgressBubble(color = colors.softNeutral)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 12.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.text
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "NEW CIRCLE",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Name your\ncircle",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 38.sp,
                    lineHeight = 42.sp,
                    letterSpacing = (-0.5).sp,
                    color = colors.text
                )

                Spacer(modifier = Modifier.height(32.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    if (circleName.isEmpty()) {
                        Text(
                            text = "e.g. Family",
                            fontFamily = InterFontFamily,
                            fontSize = 20.sp,
                            color = colors.mutedText.copy(alpha = 0.7f)
                        )
                    }
                    BasicTextField(
                        value = circleName,
                        onValueChange = { updated ->
                            circleName = updated
                        },
                        textStyle = TextStyle(
                            fontFamily = InterFontFamily,
                            fontSize = 20.sp,
                            color = colors.text
                        ),
                        cursorBrush = SolidColor(colors.gold),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_circle_name_input"),
keyboardActions = com.example.ui.components.closeKeyboardActions(),
keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done)
)
                }

                Spacer(modifier = Modifier.height(8.dp))

                WaveDivider(color = colors.gold, strokeWidth = 1.6.dp)

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Friends see this name when they join.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(34.dp))

                Text(
                    text = "CIRCLE COLOUR",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Colour swatches, spaced so the gold ring around the chosen one is always visible.
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    swatchColors.forEachIndexed { idx, swatch ->
                        val isSelected = selectedColorIndex == idx
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .then(
                                    if (isSelected) {
                                        Modifier.border(1.8.dp, colors.gold, CircleShape)
                                    } else {
                                        Modifier
                                    }
                                )
                                .padding(4.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .then(
                                    if (!isSelected && swatch.luminance() > 0.75f) Modifier.border(1.dp, colors.rules, CircleShape)
                                    else Modifier
                                )
                                .clickable { selectedColorIndex = idx }
                                .testTag("circle_color_$idx")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(34.dp))

                Text(
                    text = "DAILY GOAL",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Pages each member reads a day to count as done. You can change it later.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(12.dp))

                CircleGoalPicker(selected = dailyPages, onSelect = { dailyPages = it })

                Spacer(modifier = Modifier.height(34.dp))

                Text(
                    text = "INVITE CODE",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Generated, not typed: a guessable code would let strangers join the circle.
                BasicTextField(
                    value = inviteCode,
                    onValueChange = { },
                    readOnly = true,
                    textStyle = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 24.sp,
                        letterSpacing = 1.sp,
                        color = colors.text
                    ),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                    cursorBrush = SolidColor(colors.gold),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
keyboardActions = com.example.ui.components.closeKeyboardActions()
)

                Spacer(modifier = Modifier.height(8.dp))

                WaveDivider(color = colors.gold, strokeWidth = 1.6.dp)

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Share invite",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        textDecoration = TextDecoration.Underline,
                        color = colors.pineText,
                        modifier = Modifier.clickable {
                            val cleanName = circleName.trim().ifBlank { "Reading Circle" }
                            RoomQrCodeHelper.shareRoomQrCodeImage(
                                context = context,
                                roomName = cleanName,
                                passcode = inviteCode,
                                typeSubtitle = "Reading Circle Invite"
                            )
                        }
                    )

                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(colors.gold)
                    )

                    Text(
                        text = "Copy code",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        textDecoration = TextDecoration.Underline,
                        color = colors.pineText,
                        modifier = Modifier.clickable {
                            copyToClipboard(context, "Circle Invite Code", inviteCode)
                            com.example.ui.components.AppNotes.show("Copied $inviteCode")
                        }
                    )
                }
            }

            Box(modifier = Modifier.padding(bottom = 24.dp)) {
                RightExtendingPillButton(
                    text = "Create circle",
                    enabled = circleName.trim().isNotEmpty() && dailyPages >= 1,
                    onClick = {
                        onCreateCircle(
                            circleName.trim(),
                            selectedColorIndex,
                            inviteCode.trim().ifBlank { generatePasscode(circleName) },
                            dailyPages
                        )
                    },
                    modifier = Modifier.testTag("confirm_create_circle_button")
                )
            }
        }
    }
}

/**
 * Join a Circle Screen matching Join_a_circle_e6040b50.png & Join_a_circle___dark_016121fd.png.
 * Zero draft/placeholder matches: looks up real DB circles only.
 */
@Composable
fun JoinCircleScreen(
    existingCircles: List<StreakCircleEntity>,
    allMembers: List<StreakCircleMemberEntity>,
    todayPagesRead: Int,
    onJoinCircle: (passcode: String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialCode: String? = null
) {
    BackHandler { onBack() }

    val colors = QuranBaantoDesignSystem.colors
    val context = LocalContext.current
    var codeInput by remember(initialCode) { mutableStateOf(initialCode ?: "") }

    val normalizedCode = codeInput.trim().uppercase()
    val matchedCircle = remember(normalizedCode, existingCircles) {
        if (normalizedCode.length >= 4) {
            existingCircles.firstOrNull { it.roomPasscode.equals(normalizedCode, ignoreCase = true) }
        } else {
            null
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
    ) {
        TopRightProgressBubble(color = colors.softNeutral)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 28.dp, vertical = 12.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(44.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = colors.text
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "JOIN",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Enter the\ncircle code",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 38.sp,
                    lineHeight = 42.sp,
                    letterSpacing = (-0.5).sp,
                    color = colors.text
                )

                Spacer(modifier = Modifier.height(30.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    if (codeInput.isEmpty()) {
                        Text(
                            text = "e.g. FAM-7Q2K",
                            fontFamily = InterFontFamily,
                            fontSize = 24.sp,
                            color = colors.mutedText.copy(alpha = 0.65f)
                        )
                    }
                    BasicTextField(
                        value = codeInput,
                        onValueChange = { codeInput = it.uppercase().take(16) },
                        textStyle = TextStyle(
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 24.sp,
                            letterSpacing = 1.sp,
                            color = colors.text
                        ),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        cursorBrush = SolidColor(colors.gold),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("join_circle_code_input"),
keyboardActions = com.example.ui.components.closeKeyboardActions()
)
                }

                Spacer(modifier = Modifier.height(8.dp))

                WaveDivider(color = colors.gold, strokeWidth = 1.6.dp)

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Ask the circle's admin for the code.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(26.dp))

                // Scan QR code instead row
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .clickable {
                            com.example.util.InviteLinks.scan(context) { code -> codeInput = code }
                        }
                        .padding(vertical = 4.dp)
                        .testTag("scan_qr_code_row")
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .border(1.2.dp, colors.gold, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.QrCodeScanner,
                            contentDescription = "Select QR code image",
                            tint = colors.text,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Scan a QR code instead",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        textDecoration = TextDecoration.Underline,
                        color = colors.text
                    )
                }

                Spacer(modifier = Modifier.height(34.dp))

                if (matchedCircle != null) {
                    val matchedMembers = remember(matchedCircle.id, allMembers) {
                        allMembers.filter { it.circleId == matchedCircle.id }
                    }
                    val doneCount = countDoneMembers(matchedMembers, todayPagesRead, matchedCircle.dailyPages)
                    val palette = resolveCirclePalette(matchedCircle.colorIndex, colors)

                    Text(
                        text = "CIRCLE FOUND",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                        color = colors.mutedText
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Two overlapping decorative orbs
                        Box(modifier = Modifier.size(width = 72.dp, height = 56.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(palette.fill)
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(colors.gold)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Column {
                            Text(
                                text = matchedCircle.name,
                                fontFamily = FrauncesFontFamily,
                                fontSize = 22.sp,
                                color = colors.text
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            val hostLabel = matchedCircle.hostName.ifBlank { "member" }
                            Text(
                                text = "${matchedMembers.size} ${if (matchedMembers.size == 1) "member" else "members"} · created by $hostLabel",
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                color = colors.mutedText
                            )
                            Text(
                                text = "$doneCount of ${matchedMembers.size.coerceAtLeast(1)} read today",
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                color = colors.mutedText
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                    WaveDivider(color = colors.softNeutral, strokeWidth = 1.2.dp)
                } else if (normalizedCode.length >= 4) {
                    Text(
                        text = "READY TO JOIN",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 11.sp,
                        letterSpacing = 1.2.sp,
                        color = colors.mutedText
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Code $normalizedCode · tap Join circle below to add this circle.",
                        fontFamily = InterFontFamily,
                        fontSize = 14.sp,
                        color = colors.mutedText
                    )
                }
            }

            Box(modifier = Modifier.padding(bottom = 24.dp)) {
                RightExtendingPillButton(
                    text = "Join circle",
                    enabled = normalizedCode.length >= 4,
                    onClick = { onJoinCircle(normalizedCode) },
                    modifier = Modifier.testTag("confirm_join_circle_button")
                )
            }
        }
    }
}

private data class CircleBubblePalette(
    val fill: Color,
    val textColor: Color,
    val subTextColor: Color,
    val useFullPineRing: Boolean
)

/** Number of circle colours (must match the colorIndex limit in firestore.rules). */
internal const val CIRCLE_COLOUR_COUNT = 10

private fun resolveCirclePalette(
    colorIndex: Int,
    colors: com.example.ui.theme.QuranBaantoColors
): CircleBubblePalette {
    val cream = Color(0xFFF1EBDD)
    val ink = Color(0xFF1A1A18)
    fun dark(fill: Color) = CircleBubblePalette(fill, cream, cream.copy(alpha = 0.85f), useFullPineRing = false)
    fun light(fill: Color) = CircleBubblePalette(fill, ink, ink.copy(alpha = 0.78f), useFullPineRing = true)
    return when (colorIndex.coerceIn(0, CIRCLE_COLOUR_COUNT - 1)) {
        0 -> dark(colors.pine)
        1 -> dark(if (colors.isDark) Color(0xFF424A53) else Color(0xFF1A1C1A))
        2 -> light(colors.gold)
        3 -> CircleBubblePalette(
            fill = if (colors.isDark) Color(0xFF282D33) else colors.softNeutral,
            textColor = colors.text,
            subTextColor = colors.mutedText,
            useFullPineRing = false
        )
        4 -> dark(Color(0xFF642B3A))   // wine
        5 -> dark(Color(0xFF2F6B5A))   // teal green
        6 -> dark(Color(0xFF2E4A62))   // deep blue
        7 -> dark(Color(0xFF4B3A5A))   // plum
        8 -> dark(Color(0xFF6B5A2E))   // olive
        else -> light(Color(0xFFD9B8A8)) // rose sand
    }
}

private fun countDoneMembers(
    members: List<StreakCircleMemberEntity>,
    todayPagesRead: Int,
    dailyPages: Int
): Int {
    val goal = dailyPages.coerceAtLeast(1)
    if (members.isEmpty()) return if (todayPagesRead >= goal) 1 else 0
    return members.count { member ->
        member.hasCompletedToday || (member.isCurrentUser && todayPagesRead >= goal)
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}



/** The circle's streak as it stands: kept if everyone read yesterday or today, otherwise broken (0). */
fun circleStreak(circle: StreakCircleEntity): Int {
    val today = java.time.LocalDate.now()
    val last = runCatching { java.time.LocalDate.parse(circle.lastEvaluatedDate) }.getOrNull() ?: return 0
    return if (last == today || last == today.minusDays(1)) circle.collectiveStreakDays else 0
}
