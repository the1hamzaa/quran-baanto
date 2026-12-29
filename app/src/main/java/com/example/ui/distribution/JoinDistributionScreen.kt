package com.example.ui.distribution

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.ui.components.WaveDivider
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.ui.viewmodel.DistributionViewModel

/**
 * EXACT JOIN DISTRIBUTION SCREEN
 * Matches Join_distribution_acccae47.png and Join_distribution___dark_6b0ef56d.png precisely.
 */
@Composable
fun JoinDistributionScreen(
    distributionViewModel: DistributionViewModel,
    onJoined: (Long) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    initialCode: String? = null
) {
    androidx.activity.compose.BackHandler(enabled = true) { onBack() }
    val colors = QuranBaantoDesignSystem.colors
    val distributions by distributionViewModel.distributions.collectAsState()
    val userProfileName by distributionViewModel.userProfileName.collectAsState()

    var codeInput by remember(initialCode) { mutableStateOf(initialCode ?: "") }
    val scanContext = androidx.compose.ui.platform.LocalContext.current
    val normalizedCode = codeInput.trim().uppercase()

    // Find if the room is locally known or has matching passcode format
    val matchedLocalRoom = remember(normalizedCode, distributions) {
        if (normalizedCode.length >= 6) {
            distributions.firstOrNull { it.roomPasscode?.equals(normalizedCode, ignoreCase = true) == true }
        } else null
    }

    val isValidCodeFormat = normalizedCode.length >= 6 && (
        normalizedCode.startsWith("QBO-") ||
        normalizedCode.startsWith("QBM-") ||
        normalizedCode.startsWith("QBA-") ||
        normalizedCode.contains("-")
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background)
            .imePadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 28.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Scrolls on short screens or with large text, so the Join button is never pushed off.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
            ) {
                // Back arrow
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

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Enter the room code",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 34.sp,
                    lineHeight = 40.sp,
                    color = colors.text
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Codes aren't case-sensitive.",
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Room code",
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.mutedText
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Big bold code input with wave underline
                BasicTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.uppercase() },
                    textStyle = TextStyle(
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        letterSpacing = 1.sp,
                        color = colors.text
                    ),
                    cursorBrush = SolidColor(colors.pineStrokes),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, colors.mutedText.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 16.dp, vertical = 16.dp)
                        .testTag("join_room_code_input"),
keyboardActions = com.example.ui.components.closeKeyboardActions(),
keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done)
)

                Spacer(modifier = Modifier.height(10.dp))

                // Scan QR code instead button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            com.example.util.InviteLinks.scan(scanContext) { code ->
                                if (com.example.util.InviteLinks.isCircleCode(code)) {
                                    android.widget.Toast.makeText(
                                        scanContext,
                                        "That's a reading circle code. Join it from Progress, then Circles.",
                                        android.widget.Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    codeInput = code
                                }
                            }
                        }
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = null,
                        tint = colors.pineText,
                        modifier = Modifier.size(20.dp)
                    )

                    Spacer(modifier = Modifier.width(10.dp))

                    Text(
                        text = "Scan a QR code instead",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.pineText,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                }

                // ROOM FOUND Section
                if (matchedLocalRoom != null || isValidCodeFormat) {
                    Spacer(modifier = Modifier.height(16.dp))

                    val previewTitle = matchedLocalRoom?.name ?: when {
                        normalizedCode.startsWith("QBO-") -> "One-time khatm room"
                        normalizedCode.startsWith("QBM-") -> "Monthly khatm room"
                        normalizedCode.startsWith("QBA-") -> "Amal room"
                        else -> "Room $normalizedCode"
                    }

                    val previewType = when (matchedLocalRoom?.type) {
                        DistributionType.AMAL -> "Online, amal"
                        DistributionType.KHATM -> "Online, monthly khatm"
                        else -> "Online, one-time khatm"
                    }

                    val previewStatus = if (matchedLocalRoom != null) {
                        when (matchedLocalRoom.type) {
                            DistributionType.AMAL -> "Target: ${"%,d".format(matchedLocalRoom.totalTarget)} recitations"
                            else -> "30 paras"
                        }
                    } else "Ready to join"

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(com.example.ui.components.calmCardColor())
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        when (matchedLocalRoom?.type ?: when {
                            normalizedCode.startsWith("QBM-") -> DistributionType.KHATM
                            normalizedCode.startsWith("QBA-") -> DistributionType.AMAL
                            else -> DistributionType.ONE_TIME_KHATM
                        }) {
                            DistributionType.KHATM -> BeadedCircleVector(Modifier.size(48.dp), pineColor = colors.pineStrokes)
                            DistributionType.AMAL -> com.example.ui.components.AmalProgressIcon(0f, Modifier.size(48.dp))
                            DistributionType.ONE_TIME_KHATM -> com.example.ui.components.ArchFillIcon(0f, Modifier.size(48.dp))
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        Column {
                            Text(
                                text = if (matchedLocalRoom != null) "Room found" else "Ready to join",
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                color = colors.mutedText
                            )
                            Text(
                                text = previewTitle,
                                fontFamily = FrauncesFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 20.sp,
                                color = colors.text
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = previewType,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 13.sp,
                                color = colors.mutedText
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            if (matchedLocalRoom != null) Text(
                                text = previewStatus,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 12.sp,
                                color = colors.mutedText
                            )
                        }
                    }

                }
            }

            // Bottom Action
            Button(
                onClick = {
                    if (isValidCodeFormat || matchedLocalRoom != null) {
                        distributionViewModel.joinRoomByPasscode(
                            rawInput = normalizedCode,
                            customRoomTitle = null,
                            userNameToSave = userProfileName
                        ) { joinedId ->
                            if (joinedId != null) {
                                onJoined(joinedId)
                            }
                        }
                    }
                },
                enabled = isValidCodeFormat || matchedLocalRoom != null,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colors.pine,
                    contentColor = com.example.ui.theme.QuranBaantoDesignSystem.colors.onPine,
                    disabledContainerColor = colors.softNeutral,
                    disabledContentColor = colors.mutedText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("join_room_submit_button")
            ) {
                Text(
                    text = "Join room",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun TopRightJoinBubble(softNeutral: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(180.dp)
    ) {
        val w = size.width
        val circleCenter = Offset(w - 10.dp.toPx(), 20.dp.toPx())
        val circleRadius = 75.dp.toPx()

        drawCircle(
            color = softNeutral,
            radius = circleRadius,
            center = circleCenter
        )
    }
}
