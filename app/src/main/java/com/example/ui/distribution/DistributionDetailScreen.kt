package com.example.ui.distribution

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.domain.Ownership
import com.example.ui.components.WaveDivider
import com.example.ui.theme.FrauncesFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.QuranBaantoDesignSystem
import com.example.ui.viewmodel.DistributionViewModel
import com.example.ui.components.showUndo
import com.example.ui.components.growFrom
import kotlinx.coroutines.launch
import com.example.ui.profile.opensProfile
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.runtime.rememberCoroutineScope
import com.example.util.KhatmNotificationHelper
import java.util.Calendar

private enum class OneTimeParaFilter {
    ALL,
    AVAILABLE,
    CLAIMED
}

/**
 * PRODUCTION-GRADE REDESIGNED DISTRIBUTION DETAIL SCREEN
 *
 * Implements exact Organic Modernism designs from reference screenshots:
 * - Online One-Time Khatm: Pine arc header, 30 arch tiles, wave track, claim/complete pills, filters
 * - Online Monthly Khatm: Pine arc header, 220dp beaded circular ring, month switcher, your para
 * - Online Monthly Choose Paras: 30 arch tiles with taken/yours/open states, confirm pill
 * - Online Amal: Large Fraunces recitation counter, wave track, pledge pill, + counter, round reopening
 * - Local Rooms: Exact local designs with back/edit/delete topbar, segmented allocation bar, numbered roster
 * - Admin Powers: ONLY accessible on online rooms created by current user (dist.isOnline && dist.isHost)
 * - Delete Room: Flow connects to DeleteRoomScreen with confirmation text requirement
 * - ZERO mock placeholder names: real database records and empty states only
 */
/** Shows a short note at the bottom of a room, with Undo when given (4.2). */
internal val LocalRoomNote = androidx.compose.runtime.staticCompositionLocalOf<(String, (() -> Unit)?) -> Unit> { { _, _ -> } }

@Composable
fun DistributionDetailScreen(
    distributionId: Long,
    distributionViewModel: DistributionViewModel,
    onEditDistribution: (Long) -> Unit,
    onOpenParaReader: (Int) -> Unit = {},
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenRoom: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val colors = QuranBaantoDesignSystem.colors
    var showCelebration by remember { mutableStateOf(false) }

    val activeState by distributionViewModel.activeDistributionState.collectAsState()
    val savedProfileName by distributionViewModel.userProfileName.collectAsState()
    val snackbar = remember { androidx.compose.material3.SnackbarHostState() }
    val noteScope = androidx.compose.runtime.rememberCoroutineScope()
    val note: (String, (() -> Unit)?) -> Unit = remember {
        { message, undo -> noteScope.launch { snackbar.showUndo(message, undo) } }
    }
    val growOrigin = remember { com.example.ui.components.RoomOpenOrigin.take(distributionId) }

    var showShareDialog by remember { mutableStateOf(false) }
    var showQrCodeDialog by remember { mutableStateOf(false) }
    var showDueReminderDialog by remember { mutableStateOf(false) }
    var activeDueScheduleLabel by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirmation by remember { mutableStateOf(false) }
    var showClaimModal by remember { mutableStateOf(false) }
    var selectedParaForClaim by remember { mutableStateOf<Int?>(null) }
    var showJoinSlotDialog by remember { mutableStateOf(false) }
    var showReopenAmalDialog by remember { mutableStateOf(false) }
    var showAdminPowers by remember { mutableStateOf(false) }
    var isChoosingMonthlyParas by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        distributionViewModel.completeNotificationOptInPrompt(enabled = granted)
    }

    fun ensureNotificationPermissionRequested() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !KhatmNotificationHelper.hasNotificationPermission(context)
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(distributionId) {
        distributionViewModel.selectDistribution(distributionId)
        activeDueScheduleLabel = distributionViewModel.getScheduledDueReminderLabel(distributionId)
    }

    val dist = activeState.distribution

    if (dist == null) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.background)
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            com.example.ui.components.RoomLoadingPlaceholder(Modifier.padding(top = 56.dp), pulse = false)
        }
        return
    }

    // Refresh active reminder label when switching rooms or months
    LaunchedEffect(dist.id, activeState.participants, activeState.selectedYear, activeState.selectedMonth) {
        activeDueScheduleLabel = distributionViewModel.getScheduledDueReminderLabel(dist.id)
    }

    // Server-verified (rooms/{id}.adminHashes), so typing an admin's name doesn't grant admin powers.
    val isCoAdmin = dist.isCoAdmin
    val canOpenAdminPowers = dist.isOnline && (dist.isHost || isCoAdmin)

    val detailSubView = when {
        showAdminPowers && canOpenAdminPowers -> "admin"
        showDeleteConfirmation -> "delete"
        isChoosingMonthlyParas && dist.isOnline && dist.type == DistributionType.KHATM -> "choose_paras"
        showClaimModal && dist.type == DistributionType.ONE_TIME_KHATM -> "choose_one_time"
        else -> "main"
    }

    BackHandler(enabled = detailSubView == "main") {
        onBack()
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalRoomNote provides note) {
    Box(
        modifier
            .fillMaxSize()
            .then(Modifier.growFrom(growOrigin))
    ) {
    AnimatedContent(
        targetState = detailSubView,
        transitionSpec = {
            fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                fadeOut(tween(140, easing = FastOutSlowInEasing))
        },
        label = "distribution_detail_subview",
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
    ) { subView ->
        when (subView) {
            "admin" -> {
                DistributionAdminScreen(
                    distributionId = dist.id,
                    distributionViewModel = distributionViewModel,
                    onBack = { showAdminPowers = false }
                )
            }
            "delete" -> {
                DeleteRoomScreen(
                    roomName = dist.name,
                    isJoinedOnlineRoom = dist.isOnline && !dist.isHost,
                    memberCount = activeState.participants.size,
                    onConfirmDelete = {
                        distributionViewModel.deleteDistribution(dist.id)
                        onBack()
                    },
                    onCancel = { showDeleteConfirmation = false }
                )
            }
            "choose_paras" -> {
                ChooseParasScreen(
                    roomName = dist.name,
                    monthly = true,
                    takenParas = activeState.assignments.flatMap { it.assignedParas }.toSet(),
                    initialPara = null,
                    // Claiming for someone else in a monthly room is for the host and co-admins.
                    allowForOthers = canOpenAdminPowers,
                    onConfirm = { chosenParas, otherName ->
                        distributionViewModel.joinAndClaimSpecificParas(
                            distributionId = dist.id,
                            memberName = otherName ?: savedProfileName,
                            selectedParas = chosenParas,
                            isGuest = otherName != null
                        )
                        isChoosingMonthlyParas = false
                    },
                    onBack = { isChoosingMonthlyParas = false }
                )
            }
            "choose_one_time" -> {
                ChooseParasScreen(
                    roomName = dist.name,
                    monthly = false,
                    takenParas = activeState.participants.mapNotNull { it.specificParaNumber ?: it.displayOrder }.toSet(),
                    initialPara = selectedParaForClaim,
                    allowForOthers = true,
                    onConfirm = { paras, otherName ->
                        distributionViewModel.claimMultipleOneTimeParas(
                            distributionId = dist.id,
                            paraNumbers = paras,
                            memberName = otherName ?: savedProfileName,
                            isGuest = otherName != null
                        )
                        showClaimModal = false
                    },
                    onBack = { showClaimModal = false }
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(colors.background)
                ) {
                    if (dist.isOnline) {
                        OnlineRoomView(
                            dist = dist,
                            activeState = activeState,
                            savedProfileName = savedProfileName,
                            canOpenAdminPowers = canOpenAdminPowers,
                            distributionViewModel = distributionViewModel,
                            onBack = onBack,
                            onShowQrCode = { showQrCodeDialog = true },
                            onOpenDueReminder = {
                                ensureNotificationPermissionRequested()
                                showDueReminderDialog = true
                            },
                            onCopyCode = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Room Code", dist.roomPasscode.orEmpty()))
                                note("Room code copied", null)
                            },
                            onShareRoom = { showShareDialog = true },
                            onCopyShareText = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Quran Baanto", activeState.shareText))
                                note("Schedule copied", null)
                            },
                            onOpenAdminPowers = {
                                if (canOpenAdminPowers) {
                                    showAdminPowers = true
                                }
                            },
                            onClaimOneTimePara = { paraNum ->
                                selectedParaForClaim = paraNum
                                showClaimModal = true
                            },
                            onOpenClaimModal = {
                                selectedParaForClaim = null
                                showClaimModal = true
                            },
                            onOpenJoinSlot = {
                                showJoinSlotDialog = true
                            },
                            onStartChooseParas = {
                                isChoosingMonthlyParas = true
                            },
                            onReopenAmalRound = {
                                showReopenAmalDialog = true
                            },
                            onOpenParaReader = onOpenParaReader,
                            onSeeCelebration = { showCelebration = true },
                            onStartNewKhatm = {
                                distributionViewModel.saveDistribution(
                                    name = dist.name, type = DistributionType.ONE_TIME_KHATM, roomMode = dist.roomMode,
                                    totalTarget = 30, allocations = emptyList(), existingId = null,
                                    onSaved = { onOpenRoom(it) }
                                )
                            }
                        )
                    } else {
                        LocalRoomView(
                            dist = dist,
                            activeState = activeState,
                            distributionViewModel = distributionViewModel,
                            onBack = onBack,
                            onEdit = { onEditDistribution(dist.id) },
                            onDelete = { showDeleteConfirmation = true },
                            onShare = { showShareDialog = true },
                            onCopyText = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Quran Baanto", activeState.shareText))
                                note("Schedule copied", null)
                            },
                            onOpenParaReader = onOpenParaReader
                        )
                    }
                }
            }
        }
    }

    com.example.ui.components.CalmSnackbarHost(
        snackbar,
        Modifier
            .align(Alignment.BottomCenter)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(bottom = 8.dp)
    )

    // The room just finished (or finished while you were away): the celebration, once per round.
    val finishedNow = dist.type != DistributionType.KHATM && RoomCompletion.isComplete(dist, activeState.participants)
    LaunchedEffect(dist.id, dist.roundNumber, finishedNow) {
        if (finishedNow && activeState.participants.isNotEmpty() && !RoomCompletion.seen(context, dist)) showCelebration = true
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = showCelebration && finishedNow,
        enter = fadeIn(tween(350)),
        exit = fadeOut(tween(250))
    ) {
        val f = remember(dist, activeState.participants, savedProfileName) { RoomCompletion.finish(dist, activeState.participants, savedProfileName) }
        RoomCelebrationScreen(
            f = f,
            isHost = dist.isHost,
            newRoundLabel = if (dist.type == DistributionType.AMAL) "Start a new round" else "Start a new khatm",
            onNewRound = {
                RoomCompletion.markSeen(context, dist); showCelebration = false
                if (dist.type == DistributionType.AMAL) showReopenAmalDialog = true
                else distributionViewModel.saveDistribution(
                    name = dist.name, type = DistributionType.ONE_TIME_KHATM, roomMode = dist.roomMode,
                    totalTarget = 30, allocations = emptyList(), existingId = null, onSaved = { onOpenRoom(it) }
                )
            },
            onClose = { RoomCompletion.markSeen(context, dist); showCelebration = false }
        )
    }
    }
    }

    // Dialog: Join Slot / Pledge (Amal / Monthly)
    if (showJoinSlotDialog) {
        val totalAllocated = activeState.participants.sumOf { it.allocatedCount }
        val remainingCapacity = (dist.totalTarget - totalAllocated).coerceAtLeast(0)

        if (dist.type == DistributionType.AMAL) {
            val myPledge = activeState.participants.firstOrNull {
                it.name.trim().equals(savedProfileName.trim(), ignoreCase = true) && !it.isGuestEntry && (!dist.isOnline || it.ownedByMe)
            }
            AmalPledgeSheet(
                remaining = remainingCapacity,
                myCurrentPledge = myPledge?.allocatedCount,
                onConfirm = { count, otherName ->
                    distributionViewModel.joinAndClaimAllocation(
                        distributionId = dist.id,
                        memberName = otherName ?: savedProfileName,
                        requestedCount = count,
                        isGuest = otherName != null
                    )
                    showJoinSlotDialog = false
                },
                onDismiss = { showJoinSlotDialog = false }
            )
        } else JoinAndClaimSlotDialog(
            isAmal = false,
            remainingCapacity = remainingCapacity,
            savedProfileName = savedProfileName,
            onConfirmClaim = { name, count, isGuest ->
                distributionViewModel.joinAndClaimAllocation(
                    distributionId = dist.id,
                    memberName = name,
                    requestedCount = count,
                    isGuest = isGuest
                )
                showJoinSlotDialog = false
            },
            onDismiss = { showJoinSlotDialog = false }
        )
    }

    // Dialog: QR Code
    if (showQrCodeDialog && !dist.roomPasscode.isNullOrBlank()) {
        RoomQrCodeDialog(
            roomName = dist.name,
            passcode = dist.roomPasscode.orEmpty(),
            typeSubtitle = when (dist.type) {
                DistributionType.KHATM -> "Monthly 30-Para Quran Khatm"
                DistributionType.ONE_TIME_KHATM -> "One-Time 30-Para Quran Khatm"
                DistributionType.AMAL -> "Custom Amal Recitation Target"
            },
            onDismiss = { showQrCodeDialog = false }
        )
    }

    // Online rooms need a name: everyone sees it next to your paras.
    if (dist.isOnline && savedProfileName.isBlank()) {
        OnlineRoomNameDialog(
            onSave = { distributionViewModel.setUserProfileName(it) },
            onLeave = onBack
        )
    }

    // Dialog: Due Reminder
    if (showDueReminderDialog && dist.isOnline) {
        val userRemainingSummary = distributionViewModel.buildOnlineUserRemainingSummary(
            dist = dist,
            participants = activeState.participants,
            assignments = activeState.assignments,
            year = activeState.selectedYear,
            month = activeState.selectedMonth,
            profileName = savedProfileName
        )
        OnlineRemainingReminderDialog(
            roomName = dist.name,
            memberName = savedProfileName,
            remainingSummary = userRemainingSummary,
            activeScheduleLabel = activeDueScheduleLabel,
            onSelectPreset = { preset ->
                val label = distributionViewModel.scheduleOnlineReminderForActiveRoom(preset)
                activeDueScheduleLabel = label
                note("Reminder set for $label", null)
                showDueReminderDialog = false
            },
            onCancelScheduled = {
                distributionViewModel.cancelDueReminderForActiveRoom()
                activeDueScheduleLabel = null
                note("Reminder cancelled", null)
                showDueReminderDialog = false
            },
            onDismiss = { showDueReminderDialog = false }
        )
    }

    // Dialog: Share
    if (showShareDialog) {
        ShareDistributionDialog(
            shareText = activeState.shareText,
            roomPasscode = dist.roomPasscode,
            onShowQrCode = if (dist.isOnline) { { showQrCodeDialog = true } } else null,
            onDismiss = { showShareDialog = false }
        )
    }

    // Dialog: Reopen Amal Room Round
    if (showReopenAmalDialog && dist.type == DistributionType.AMAL) {
        ReopenAmalRoomDialog(
            roomName = dist.name,
            currentRound = dist.roundNumber,
            isOnlineRoom = dist.isOnline,
            onConfirmReopen = { keepExisting ->
                distributionViewModel.reopenAmalRoom(dist.id, keepExisting)
                showReopenAmalDialog = false
            },
            onDismiss = { showReopenAmalDialog = false }
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ONLINE ROOM VIEW
// ─────────────────────────────────────────────────────────────────────────────

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun OnlineRoomView(
    dist: DistributionEntity,
    activeState: com.example.ui.viewmodel.ActiveDistributionUiState,
    savedProfileName: String,
    canOpenAdminPowers: Boolean,
    distributionViewModel: DistributionViewModel,
    onBack: () -> Unit,
    onShowQrCode: () -> Unit,
    onOpenDueReminder: () -> Unit,
    onCopyCode: () -> Unit,
    onShareRoom: () -> Unit,
    onCopyShareText: () -> Unit,
    onOpenAdminPowers: () -> Unit,
    onClaimOneTimePara: (Int) -> Unit,
    onOpenClaimModal: () -> Unit,
    onOpenJoinSlot: () -> Unit,
    onStartChooseParas: () -> Unit,
    onReopenAmalRound: () -> Unit,
    onOpenParaReader: (Int) -> Unit,
    onSeeCelebration: () -> Unit = {},
    onStartNewKhatm: () -> Unit = {}
) {
    var showHelp by remember { mutableStateOf(false) }
    val finished = dist.type != DistributionType.KHATM && RoomCompletion.isComplete(dist, activeState.participants)
    val context = LocalContext.current
    remember { com.example.util.NetworkStatus.start(context) }
    val online by com.example.util.NetworkStatus.online.collectAsState()
    val refreshing by distributionViewModel.isRefreshingRoom.collectAsState()
    val synced by distributionViewModel.syncedRoomIds.collectAsState()
    val cloud by distributionViewModel.firebaseConnectionStatus.collectAsState()
    // Placeholders only while a just-opened room with nothing saved yet waits for its first read.
    var waitedLong by remember(dist.id) { mutableStateOf(false) }
    LaunchedEffect(dist.id) { kotlinx.coroutines.delay(6_000); waitedLong = true }
    val showPlaceholder = activeState.participants.isEmpty() && dist.id !in synced && online &&
        cloud == com.example.data.firebase.FirebaseConnectionStatus.READY && !waitedLong
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = { distributionViewModel.refreshActiveRoom() },
        modifier = Modifier.fillMaxSize().testTag("room_pull_to_refresh")
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 64.dp)
    ) {
        // Architectural Pine Header
        item(key = "online_header") {
            OnlineArchitecturalHeader(
                title = dist.name,
                roomPasscode = dist.roomPasscode,
                isHost = canOpenAdminPowers,
                roleBadgeText = if (dist.isHost) "Host" else "Admin",
                onBack = onBack,
                onShowQrCode = onShowQrCode,
                onOpenDueReminder = onOpenDueReminder,
                onCopyCode = onCopyCode,
                onOpenAdminPowers = if (canOpenAdminPowers) onOpenAdminPowers else null,
                onOpenHelp = { showHelp = true },
                subtitle = when (dist.type) {
                    DistributionType.ONE_TIME_KHATM -> "Online, one-time"
                    DistributionType.KHATM -> "Online, monthly"
                    DistributionType.AMAL -> "Online, amal"
                },
                onShareRoom = onShareRoom,
                complete = finished
            )
            if (showHelp) RoomHelpDialog(dist = dist, onDismiss = { showHelp = false })
        }

        item(key = "offline_note") {
            androidx.compose.animation.AnimatedVisibility(
                visible = !online,
                enter = androidx.compose.animation.expandVertically() + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkVertically() + androidx.compose.animation.fadeOut()
            ) {
                com.example.ui.components.OfflineNote(Modifier.padding(horizontal = 28.dp, vertical = 8.dp))
            }
        }

        if (showPlaceholder) {
            item(key = "room_placeholder") { com.example.ui.components.RoomLoadingPlaceholder() }
        } else

        // A finished amal round or one-time khatm: its final shares, ranked.
        if (finished) {
            item(key = "finished_room") {
                val f = remember(dist, activeState.participants, savedProfileName) { RoomCompletion.finish(dist, activeState.participants, savedProfileName) }
                val whenText = (dist.completedTimestamp ?: activeState.participants.maxOfOrNull { it.updatedAtTimestamp })?.let {
                    "Finished " + java.text.SimpleDateFormat("d MMMM", java.util.Locale.ENGLISH).format(java.util.Date(it))
                } ?: "Finished"
                FinishedRoomSection(
                    f = f,
                    finishedLine = (if (dist.type == DistributionType.AMAL) "recited. " else "read. ") + whenText,
                    isHost = dist.isHost,
                    newRoundLabel = if (dist.type == DistributionType.AMAL) "Start a new round" else "Start a new khatm",
                    onSeeCelebration = onSeeCelebration,
                    onNewRound = if (dist.type == DistributionType.AMAL) onReopenAmalRound else onStartNewKhatm,
                    profileCode = dist.roomPasscode,
                    roomName = dist.name
                )
            }
        } else
        // Room Content by Type
        when (dist.type) {
            DistributionType.ONE_TIME_KHATM -> {
                item(key = "online_one_time_content") {
                    OnlineOneTimeContent(
                        dist = dist,
                        participants = activeState.participants,
                        savedProfileName = savedProfileName,
                        distributionViewModel = distributionViewModel,
                        onOpenClaimModal = onOpenClaimModal,
                        onClaimPara = onClaimOneTimePara,
                        onShareRoom = onShareRoom,
                        onCopyShareText = onCopyShareText,
                        onOpenDueReminder = onOpenDueReminder,
                        onOpenParaReader = onOpenParaReader
                    )
                }
            }
            DistributionType.KHATM -> {
                item(key = "online_monthly_content") {
                    OnlineMonthlyContent(
                        dist = dist,
                        activeState = activeState,
                        savedProfileName = savedProfileName,
                        distributionViewModel = distributionViewModel,
                        onStartChooseParas = onStartChooseParas,
                        onShareRoom = onShareRoom,
                        onCopyShareText = onCopyShareText,
                        onOpenDueReminder = onOpenDueReminder,
                        onOpenParaReader = onOpenParaReader
                    )
                }
            }
            DistributionType.AMAL -> {
                item(key = "online_amal_content") {
                    OnlineAmalContent(
                        dist = dist,
                        participants = activeState.participants,
                        savedProfileName = savedProfileName,
                        distributionViewModel = distributionViewModel,
                        onOpenPledge = onOpenJoinSlot,
                        onReopenRound = onReopenAmalRound,
                        onShareRoom = onShareRoom,
                        onCopyShareText = onCopyShareText,
                        onOpenDueReminder = onOpenDueReminder
                    )
                }
            }
        }
    }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ONLINE ONE-TIME KHATM
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun OnlineOneTimeContent(
    dist: DistributionEntity,
    participants: List<ParticipantEntity>,
    savedProfileName: String,
    distributionViewModel: DistributionViewModel,
    onOpenClaimModal: () -> Unit,
    onClaimPara: (Int) -> Unit,
    onShareRoom: () -> Unit,
    onCopyShareText: () -> Unit,
    onOpenDueReminder: () -> Unit,
    onOpenParaReader: (Int) -> Unit
) {
    val note = LocalRoomNote.current
    val colors = QuranBaantoDesignSystem.colors

    val claimsByPara = remember(participants) {
        participants.associateBy { it.specificParaNumber ?: it.displayOrder }
    }
    val claimedCount = claimsByPara.size
    val completedCount = participants.count { it.isCompleted }
    val openCount = (30 - claimedCount).coerceAtLeast(0)

    // User's own claimed participant entries (may have claimed 1 or more paras)
    val userClaims = remember(participants, savedProfileName, dist) {
        participants.filter { Ownership.isSelf(it, dist, savedProfileName) }
    }
    val userClaimIds = remember(userClaims) { userClaims.map { it.id }.toSet() }

    var filter by remember { mutableStateOf(OneTimeParaFilter.ALL) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        com.example.ui.components.RoomStatRow(
            big = "$completedCount of 30",
            small = "paras read, $claimedCount claimed"
        ) { com.example.ui.components.ArchFillIcon(completedCount / 30f, Modifier.size(64.dp)) }

        // Primary Action: Claim Para Pill Button
        if (claimedCount < 30) {
            com.example.ui.components.CalmPrimaryButton(
                text = "Claim a para",
                onClick = onOpenClaimModal,
                modifier = Modifier.testTag("claim_para_button")
            )
        }

        // Your paras (and any you claimed for a guest): one row each, to open and tick on its own.
        val myRows = participants
            .filter { Ownership.isMine(it, dist, savedProfileName) && Ownership.canTick(it, dist) && it.specificParaNumber != null }
            .sortedBy { it.specificParaNumber }
        if (myRows.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                com.example.ui.components.CalmSectionTitle(if (myRows.size == 1) "Your para" else "Your paras")
                myRows.forEach { slot ->
                    val para = slot.specificParaNumber ?: return@forEach
                    com.example.ui.components.RoomParaRow(
                        para = para,
                        forName = if (slot.isGuestEntry) slot.name else null,
                        done = slot.isCompleted,
                        onOpen = { onOpenParaReader(para) },
                        onToggle = {
                            val wasRead = slot.isCompleted
                            val toggle = { distributionViewModel.toggleParticipantCompletion(dist.id, slot.id) }
                            toggle()
                            note(if (wasRead) "Para $para marked not read" else "Para $para marked read", toggle)
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Schedule Header & Filter Tabs
        com.example.ui.components.CalmSectionTitle("All 30 paras")

        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OneTimeFilterTab(
                title = "All 30",
                selected = filter == OneTimeParaFilter.ALL,
                onClick = { filter = OneTimeParaFilter.ALL }
            )
            OneTimeFilterTab(
                title = "Available $openCount",
                selected = filter == OneTimeParaFilter.AVAILABLE,
                onClick = { filter = OneTimeParaFilter.AVAILABLE }
            )
            OneTimeFilterTab(
                title = "Claimed $claimedCount",
                selected = filter == OneTimeParaFilter.CLAIMED,
                onClick = { filter = OneTimeParaFilter.CLAIMED }
            )
        }

        Text(
            text = "Tap an open para to claim it.",
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            color = colors.onSurfaceVariant
        )

        // 30 Arch Tiles Grid (5 rows of 6)
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            for (row in 0 until 5) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    for (col in 1..6) {
                        val para = row * 6 + col
                        val claim = claimsByPara[para]
                        val isUserPara = claim != null && claim.id in userClaimIds
                        val canTickPara = claim != null &&
                            Ownership.isMine(claim, dist, savedProfileName) && Ownership.canTick(claim, dist)

                        val state = when {
                            claim == null -> ParaTileState.OPEN
                            claim.isCompleted -> ParaTileState.COMPLETED
                            isUserPara -> ParaTileState.YOURS
                            else -> ParaTileState.CLAIMED
                        }

                        val visible = when (filter) {
                            OneTimeParaFilter.ALL -> true
                            OneTimeParaFilter.AVAILABLE -> claim == null
                            OneTimeParaFilter.CLAIMED -> claim != null
                        }

                        if (visible) {
                            ArchParaTile(
                                paraNumber = para,
                                state = state,
                                onClick = {
                                    if (claim == null) {
                                        onClaimPara(para)
                                    } else if (canTickPara) {
                                        val wasRead = claim.isCompleted
                                        val toggle = {
                                            distributionViewModel.toggleParticipantCompletion(
                                                distributionId = dist.id,
                                                participantId = claim.id
                                            )
                                        }
                                        toggle()
                                        note(if (wasRead) "Para $para marked not read" else "Para $para marked read", toggle)
                                    }
                                }
                            )
                        } else {
                            // Empty placeholder to maintain grid alignment
                            Spacer(modifier = Modifier.size(width = 46.dp, height = 56.dp))
                        }
                    }
                }
            }
        }

        // Grid Legend
        Text(
            text = "Open: gold outline. Claimed: dark. Read: green. Yours: wine.",
            fontFamily = InterFontFamily,
            fontSize = 11.5.sp,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
        )
    }
}

@Composable
private fun OneTimeFilterTab(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    Column(
        modifier = Modifier.clickable { onClick() },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            fontFamily = InterFontFamily,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 13.5.sp,
            color = if (selected) colors.text else colors.onSurfaceVariant
        )
        if (selected) {
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .width(32.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(colors.gold)
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ONLINE MONTHLY KHATM
// ─────────────────────────────────────────────────────────────────────────────

/** One line under "YOUR PARA" explaining whether this month can be ticked, with a way back. */
@Composable
private fun MonthGateNote(
    activeState: com.example.ui.viewmodel.ActiveDistributionUiState,
    isCurrentMonth: Boolean,
    openMonthName: String,
    onGoToOpen: () -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors
    val message = when {
        activeState.isFutureMonth ->
            "View only. This month opens once everyone finishes $openMonthName."
        activeState.isFinishedMonth -> "Everyone finished this month. View only."
        activeState.openYear != null && !isCurrentMonth ->
            "Still open: the next month opens once everyone finishes this one."
        else -> null
    } ?: return
    Column(
        modifier = Modifier.fillMaxWidth().testTag("month_gate_note"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = message,
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            color = colors.onSurfaceVariant
        )
        if (!activeState.isOpenMonth && openMonthName.isNotEmpty()) {
            Text(
                text = "Go to $openMonthName",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp,
                color = colors.pineText,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .clickable(onClick = onGoToOpen)
                    .padding(vertical = 4.dp)
                    .testTag("go_to_open_month")
            )
        }
    }
}

@Composable
private fun OnlineMonthlyContent(
    dist: DistributionEntity,
    activeState: com.example.ui.viewmodel.ActiveDistributionUiState,
    savedProfileName: String,
    distributionViewModel: DistributionViewModel,
    onStartChooseParas: () -> Unit,
    onShareRoom: () -> Unit,
    onCopyShareText: () -> Unit,
    onOpenDueReminder: () -> Unit,
    onOpenParaReader: (Int) -> Unit
) {
    val note = LocalRoomNote.current
    val colors = QuranBaantoDesignSystem.colors

    val dateInfo = activeState.dateInfo
    val participants = activeState.participants
    val assignments = activeState.assignments

    val currentCal = remember { Calendar.getInstance() }
    val isCurrentMonth = activeState.selectedYear == currentCal.get(Calendar.YEAR) &&
        activeState.selectedMonth == (currentCal.get(Calendar.MONTH) + 1)

    // Open the room on the month people can tick (the earliest one not finished by everyone).
    LaunchedEffect(dist.id, activeState.openYear, activeState.openMonth, participants.isNotEmpty()) {
        val oy = activeState.openYear
        val om = activeState.openMonth
        if (oy != null && om != null && participants.isNotEmpty()) {
            distributionViewModel.jumpToOpenMonthOnce(dist.id, oy, om)
        }
    }
    val openMonthName = remember(activeState.openYear, activeState.openMonth) {
        val oy = activeState.openYear
        val om = activeState.openMonth
        if (oy != null && om != null) {
            val info = com.example.util.HijriDateUtils.getMonthInfo(oy, om)
            "${info.gregorianMonthName} ${info.gregorianYear}"
        } else ""
    }

    // User's participant entries & assignments for the active month
    val userParticipants = remember(participants, savedProfileName, dist) {
        participants.filter { Ownership.isSelf(it, dist, savedProfileName) }
    }
    val userIds = remember(userParticipants) { userParticipants.map { it.id }.toSet() }

    val userAssignments = remember(assignments, userIds) {
        assignments.filter { it.participantId in userIds }
    }
    val userParasThisMonth = remember(userAssignments) {
        userAssignments.flatMap { it.assignedParas }.distinct().sorted()
    }
    val nextAssignmentsForUser = remember(activeState.nextMonthAssignments, userIds) {
        activeState.nextMonthAssignments.filter { it.participantId in userIds }
    }
    val nextParasForUser = remember(nextAssignmentsForUser) {
        nextAssignmentsForUser.flatMap { it.assignedParas }.distinct().sorted()
    }

    // Which paras are read this month, para by para (a whole share, or single paras of it).
    val doneParas = remember(assignments, participants, activeState.selectedYear, activeState.selectedMonth) {
        val byId = participants.associateBy { it.id }
        assignments.flatMap { a ->
            val p = byId[a.participantId] ?: return@flatMap emptyList()
            a.assignedParas.filter { p.isParaDoneForMonth(activeState.selectedYear, activeState.selectedMonth, it) }
        }.toSet()
    }
    val completedCount = doneParas.size.coerceAtMost(30)

    // My paras that are still to read show in wine; read ones turn green like everyone else's.
    val userWineIndices = remember(userParasThisMonth) {
        userParasThisMonth.map { it - 1 }.toSet()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Month Switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { distributionViewModel.navigateMonth(-1) },
                enabled = !activeState.isAtFirstMonth,
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronLeft,
                    contentDescription = "Previous Month",
                    tint = if (activeState.isAtFirstMonth) colors.text.copy(alpha = 0.25f) else colors.text
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "${dateInfo.gregorianMonthName} ${dateInfo.gregorianYear}",
                    fontFamily = FrauncesFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 24.sp,
                    color = colors.text
                )
                Text(
                    text = "${dateInfo.hijriMonthName} ${dateInfo.hijriYear}" + when {
                        activeState.isFinishedMonth -> ", finished"
                        activeState.isFutureMonth -> ", preview"
                        isCurrentMonth -> ""
                        activeState.openYear != null -> ", still open"
                        else -> ""
                    },
                    fontFamily = InterFontFamily,
                    fontSize = 13.sp,
                    color = colors.onSurfaceVariant
                )
            }

            IconButton(
                onClick = { distributionViewModel.navigateMonth(1) },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = "Next Month",
                    tint = colors.text
                )
            }
        }

        com.example.ui.components.RoomStatRow(
            big = "$completedCount of 30",
            small = "paras read in ${dateInfo.gregorianMonthName}"
        ) {
            BeadedCircleVector(
                modifier = Modifier.size(64.dp),
                totalBeads = 30,
                completedBeads = completedCount,
                completedIndices = doneParas.map { it - 1 }.toSet(),
                wineIndices = userWineIndices,
                goldColor = colors.gold,
                pineColor = colors.pineStrokes,
                wineColor = colors.wineFill
            )
        }

        // YOUR PARA Section
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.example.ui.components.CalmSectionTitle(if (userParasThisMonth.size == 1) "Your para" else "Your paras")

            if (userParasThisMonth.isNotEmpty()) {
                val thisMonthLabel = if (userAssignments.size == 1) {
                    userAssignments.first().displayRangeText
                } else {
                    "Paras ${userParasThisMonth.joinToString(", ")}"
                }
                val nextMonthLabel = when {
                    nextAssignmentsForUser.size == 1 -> nextAssignmentsForUser.first().displayRangeText
                    nextParasForUser.isNotEmpty() -> "Paras ${nextParasForUser.joinToString(", ")}"
                    else -> "—"
                }
                val byId = participants.associateBy { it.id }
                // One row per para: open it, and tick it on its own.
                val myParaRows = userAssignments.flatMap { a -> a.assignedParas.map { para -> Triple(para, a, byId[a.participantId]) } }
                    .sortedBy { it.first }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = thisMonthLabel,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = colors.text,
                        modifier = Modifier.weight(1f)
                    )

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Next month",
                            fontFamily = InterFontFamily,
                            fontSize = 11.5.sp,
                            color = colors.onSurfaceVariant
                        )
                        Text(
                            text = nextMonthLabel,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = colors.pineText
                        )
                    }
                }

                Text(
                    text = "Picked once. Rotates automatically every month.",
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = colors.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                MonthGateNote(
                    activeState = activeState,
                    isCurrentMonth = isCurrentMonth,
                    openMonthName = openMonthName,
                    onGoToOpen = {
                        val oy = activeState.openYear
                        val om = activeState.openMonth
                        if (oy != null && om != null) distributionViewModel.showMonth(oy, om)
                    }
                )

                myParaRows.forEach { (para, assignment, slot) ->
                    val read = slot?.isParaDoneForMonth(activeState.selectedYear, activeState.selectedMonth, para) == true
                    if (!activeState.isOpenMonth) {
                        // View-only month: show where things stand, no ticking.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp)
                                .testTag("my_para_row_$para"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Para $para",
                                fontFamily = FrauncesFontFamily,
                                fontSize = 20.sp,
                                color = colors.text,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onOpenParaReader(para) }
                                    .testTag("open_para_$para")
                            )
                            Text(
                                text = when {
                                    read -> "Read"
                                    activeState.isFutureMonth -> "Not open yet"
                                    else -> "Not read"
                                },
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = if (read) colors.pineText else colors.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.testTag("para_status_$para")
                            )
                        }
                    } else {
                        com.example.ui.components.RoomParaRow(
                            para = para,
                            forName = slot?.takeIf { it.isGuestEntry }?.name,
                            done = read,
                            onOpen = { onOpenParaReader(para) },
                            onToggle = {
                                if (slot != null) {
                                    val toggle = {
                                        distributionViewModel.toggleMonthlyParaCompletion(
                                            distributionId = dist.id,
                                            participantId = slot.id,
                                            para = para,
                                            monthParas = assignment.assignedParas
                                        )
                                    }
                                    toggle()
                                    note(if (read) "Para $para marked not read" else "Para $para marked read", toggle)
                                }
                            }
                        )
                    }
                }
            } else {
                // User hasn't claimed paras yet -> "Choose your paras →"
                com.example.ui.components.CalmPrimaryButton(
                    text = "Choose your paras",
                    onClick = onStartChooseParas,
                    modifier = Modifier.testTag("choose_paras_button")
                )

                Text(
                    text = "Pick once. When all 30 are claimed, your paras rotate automatically each month.",
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = colors.onSurfaceVariant
                )
            }
        }

        // Everyone's paras this month (read-only)
        // Hidden for later months: those only preview your own paras.
        if (assignments.isNotEmpty() && !activeState.isFutureMonth) {
            var showEveryone by remember { mutableStateOf(false) }
            com.example.ui.components.CalmOutlineButton(
                text = "See everyone's paras",
                onClick = { showEveryone = true },
                modifier = Modifier.fillMaxWidth().testTag("see_everyone_paras")
            )
            if (showEveryone) {
                EveryoneParasDialog(
                    monthTitle = "${dateInfo.gregorianMonthName} ${dateInfo.gregorianYear}",
                    participants = participants,
                    assignments = assignments,
                    year = activeState.selectedYear,
                    month = activeState.selectedMonth,
                    isMine = { it.id in userIds },
                    onDismiss = { showEveryone = false }
                )
            }
        }

        Text(
            text = "You'll get a reminder on the 28th if your paras aren't done.",
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            color = colors.mutedText,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// ONLINE MONTHLY: CHOOSE YOUR PARAS VIEW
// ─────────────────────────────────────────────────────────────────────────────

// ─────────────────────────────────────────────────────────────────────────────
// ONLINE AMAL ROOM
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun OnlineAmalContent(
    dist: DistributionEntity,
    participants: List<ParticipantEntity>,
    savedProfileName: String,
    distributionViewModel: DistributionViewModel,
    onOpenPledge: () -> Unit,
    onReopenRound: () -> Unit,
    onShareRoom: () -> Unit,
    onCopyShareText: () -> Unit,
    onOpenDueReminder: () -> Unit
) {
    val note = LocalRoomNote.current
    val colors = QuranBaantoDesignSystem.colors

    val totalTarget = dist.totalTarget
    val totalPledged = participants.sumOf { it.allocatedCount }
    val remainingPledge = (totalTarget - totalPledged).coerceAtLeast(0)

    val totalRecited = participants.sumOf {
        if (it.isCompleted) it.allocatedCount else it.completedCount.coerceIn(0, it.allocatedCount)
    }

    val isRoundComplete = totalRecited >= totalTarget && totalTarget > 0

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        com.example.ui.components.RoomStatRow(
            big = "%,d".format(totalRecited),
            small = "of ${"%,d".format(totalTarget)} recited" + if (dist.roundNumber > 1) ", round ${dist.roundNumber}" else ""
        ) {
            com.example.ui.components.AmalProgressIcon(
                if (totalTarget > 0) totalRecited.toFloat() / totalTarget else 0f,
                Modifier.size(64.dp)
            )
        }

        // Summary row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isRoundComplete) "Round ${dist.roundNumber} complete"
                       else "${"%,d".format(totalPledged)} pledged, ${"%,d".format(remainingPledge)} still open",
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false).padding(end = 12.dp)
            )

            Text(
                text = "${participants.size} ${if (participants.size == 1) "member" else "members"}",
                fontFamily = InterFontFamily,
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
        }

        // Pill Action Button
        if (isRoundComplete) {
            // Reopen for Round X Pill
            com.example.ui.components.CalmPrimaryButton(
                text = "Reopen for round ${dist.roundNumber + 1}",
                onClick = onReopenRound
            )
            Text(
                text = "Same members and target. No set-up needed.",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = colors.onSurfaceVariant
            )
        } else if (remainingPledge > 0) {
            // Pledge recitations Pill
            com.example.ui.components.CalmPrimaryButton(
                text = "Pledge recitations",
                onClick = onOpenPledge,
                modifier = Modifier.testTag("pledge_button")
            )
            Text(
                text = "For yourself or a guest. ${"%,d".format(remainingPledge)} left",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = colors.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Member allocations Header
        com.example.ui.components.CalmSectionTitle(
            if (isRoundComplete) "Final shares" else "Members",
            note = "${participants.size} ${if (participants.size == 1) "person" else "people"}"
        )

        Text(
            text = "Tap + to count your own. Others show progress only.",
            fontFamily = InterFontFamily,
            fontSize = 12.5.sp,
            color = colors.onSurfaceVariant
        )

        // Participants List or Empty State
        if (participants.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ArchWindowVector(
                        modifier = Modifier.size(44.dp),
                        outlineColor = colors.gold
                    )
                    Text(
                        text = "No member allocations yet.",
                        fontFamily = FrauncesFontFamily,
                        fontSize = 16.sp,
                        color = colors.text
                    )
                    Text(
                        text = "Pledge recitations above to begin this Amal round.",
                        fontFamily = InterFontFamily,
                        fontSize = 12.5.sp,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                participants.forEach { member ->
                    val isUser = Ownership.isSelf(member, dist, savedProfileName)
                    val isUserGuest = Ownership.isMyGuest(member, dist, savedProfileName)
                    val canEditThisMember = (isUser || isUserGuest) && Ownership.canTick(member, dist)

                    var holdCount by remember(member.id, member.completedCount, member.isCompleted) { mutableStateOf<Int?>(null) }
                    val currentRecited = holdCount ?: if (member.isCompleted) member.allocatedCount else member.completedCount

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Avatar circle with Initial
                            val initial = member.name.trim().take(1).uppercase().ifBlank { "M" }
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canEditThisMember) colors.pine
                                        else if (colors.isDark) Color(0xFF232832)
                                        else Color(0xFFE2DDD2)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = if (canEditThisMember) Color(0xFFF1EBDD) else colors.text
                                )
                            }

                            Column(
                                if (isUser || member.isGuestEntry) Modifier
                                else Modifier.opensProfile(member.name, false, dist.roomPasscode, member.ownerKey, "In ${dist.name} with you")
                            ) {
                                Text(
                                    text = when {
                                        isUser -> "You"
                                        isUserGuest -> "${member.name} · your guest"
                                        else -> member.name
                                    },
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.text
                                )
                                Text(
                                    text = "$currentRecited of ${member.allocatedCount} recited",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }

                        // Right side controls
                        if (canEditThisMember && !isRoundComplete) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Round "+": tap for one, hold to keep counting (saved once on release).
                                HoldToCountButton(
                                    start = member.completedCount,
                                    max = member.allocatedCount,
                                    onPreview = { holdCount = it },
                                    onCommit = { n ->
                                        distributionViewModel.updateAmalCompletedCount(
                                            distributionId = dist.id,
                                            participantId = member.id,
                                            newCount = n
                                        )
                                    }
                                )

                                // Round Checkmark Button (mark 100% complete)
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .border(1.2.dp, colors.gold, CircleShape)
                                        .clickable {
                                            val wasDone = member.isCompleted
                                            val toggle = {
                                                distributionViewModel.toggleParticipantCompletion(
                                                    distributionId = dist.id,
                                                    participantId = member.id
                                                )
                                            }
                                            toggle()
                                            note(if (wasDone) "Marked not complete" else "Marked complete", toggle)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Complete",
                                        tint = if (member.isCompleted) colors.pine else colors.gold,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        } else {
                            // Progress Text for other members
                            Text(
                                text = if (member.isCompleted) "Done"
                                       else "$currentRecited / ${member.allocatedCount}",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.5.sp,
                                color = if (member.isCompleted) colors.pine else colors.onSurfaceVariant
                            )
                        }
                    }

                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.softNeutral))
                }
            }
        }

        Text(
            text = "The room completes automatically when everyone is done.",
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
        )
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// LOCAL ROOM VIEW
// ─────────────────────────────────────────────────────────────────────────────

@Composable
private fun LocalRoomView(
    dist: DistributionEntity,
    activeState: com.example.ui.viewmodel.ActiveDistributionUiState,
    distributionViewModel: DistributionViewModel,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onShare: () -> Unit,
    onCopyText: () -> Unit,
    onOpenParaReader: (Int) -> Unit
) {
    val colors = QuranBaantoDesignSystem.colors

    val dateInfo = activeState.dateInfo
    val participants = activeState.participants
    val assignments = activeState.assignments
    val nextAssignments = activeState.nextMonthAssignments
    val isMonthly = dist.type == DistributionType.KHATM
    val isOneTime = dist.type == DistributionType.ONE_TIME_KHATM
    val isAmal = dist.type == DistributionType.AMAL

    val allocationCounts = remember(participants) {
        participants.map { it.allocatedCount }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 64.dp)
    ) {
        item(key = "local_header") {
            var showLocalHelp by remember { mutableStateOf(false) }
            OnlineArchitecturalHeader(
                title = dist.name,
                roomPasscode = null,
                onBack = onBack,
                onShowQrCode = {},
                onOpenDueReminder = {},
                onCopyCode = onCopyText,
                onOpenHelp = { showLocalHelp = true },
                onEdit = onEdit,
                onShareRoom = onShare,
                subtitle = when (dist.type) {
                    DistributionType.KHATM -> "Local, monthly"
                    DistributionType.ONE_TIME_KHATM -> "Local, one-time"
                    DistributionType.AMAL -> "Local, amal"
                } + ". ${participants.size} ${if (participants.size == 1) "person" else "people"}"
            )
            if (showLocalHelp) RoomHelpDialog(dist = dist, onDismiss = { showLocalHelp = false })
        }

        // Monthly Switcher (if monthly)
        if (isMonthly) {
            item(key = "local_monthly_switcher") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { distributionViewModel.navigateMonth(-1) },
                            enabled = !activeState.isAtFirstMonth,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronLeft,
                                contentDescription = "Previous Month",
                                tint = if (activeState.isAtFirstMonth) colors.text.copy(alpha = 0.25f) else colors.text
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "${dateInfo.gregorianMonthName} ${dateInfo.gregorianYear}",
                                fontFamily = FrauncesFontFamily,
                                fontWeight = FontWeight.Normal,
                                fontSize = 24.sp,
                                color = colors.text
                            )
                            Text(
                                text = "${dateInfo.hijriMonthName} ${dateInfo.hijriYear}",
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                color = colors.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = { distributionViewModel.navigateMonth(1) },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Next Month",
                                tint = colors.text
                            )
                        }
                    }

                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.softNeutral))
                }
            }
        }

        // Segmented Allocation Bar & Caption
        item(key = "local_segmented_bar") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                com.example.ui.components.CalmSectionTitle(
                    title = when {
                        isMonthly -> "This month"
                        isOneTime -> "Who reads what"
                        else -> "Members"
                    },
                    note = if (isAmal) null else "30 paras"
                )

                SegmentedAllocationBar(
                    allocations = allocationCounts,
                    total = dist.totalTarget
                )
            }
        }

        // Participants Roster
        if (participants.isEmpty()) {
            item(key = "local_empty_state") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ArchWindowVector(
                            modifier = Modifier.size(48.dp),
                            outlineColor = colors.gold
                        )
                        Text(
                            text = "No participants added yet.",
                            fontFamily = FrauncesFontFamily,
                            fontSize = 18.sp,
                            color = colors.text
                        )
                        Text(
                            text = "Edit this room to add members and assign portions.",
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            itemsIndexed(
                items = participants,
                key = { _, p -> p.id }
            ) { index, participant ->
                val assignment = assignments.firstOrNull { it.participantId == participant.id }
                val startPara = assignment?.startPara ?: (participant.specificParaNumber ?: (index + 1))
                val endPara = assignment?.endPara ?: (((startPara - 1 + participant.allocatedCount - 1) % 30) + 1)
                val nextAssignment = nextAssignments.firstOrNull { it.participantId == participant.id }
                val nextPreviewText = nextAssignment?.displayRangeText ?: run {
                    val ns = ((startPara - 1 + participant.allocatedCount) % 30) + 1
                    val ne = ((ns - 1 + participant.allocatedCount - 1) % 30) + 1
                    if (participant.allocatedCount == 1) "Para $ns" else "Paras $ns–$ne"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (!isAmal) {
                                Modifier.clickable { onOpenParaReader(startPara) }
                            } else Modifier
                        )
                        .padding(horizontal = 24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            // Numbered Medallion (1, 2, 3...)
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (colors.isDark) Color(0xFF232832)
                                        else Color(0xFFE2DDD2)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (index + 1).toString(),
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = colors.text
                                )
                            }

                            Column {
                                Text(
                                    text = participant.name,
                                    fontFamily = FrauncesFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 18.sp,
                                    color = colors.text
                                )

                                Text(
                                    text = when {
                                        isAmal -> "${participant.allocatedCount} recitations"
                                        startPara == endPara -> "Para $startPara · 1"
                                        else -> "Paras $startPara–$endPara · ${participant.allocatedCount}"
                                    },
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.5.sp,
                                    color = colors.pine
                                )
                            }
                        }

                        // Next month rotation preview (for Monthly Khatm) or Read Para CTA
                        if (isMonthly) {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Next month",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = colors.onSurfaceVariant,
                                    letterSpacing = 1.sp
                                )
                                Text(
                                    text = nextPreviewText,
                                    fontFamily = FrauncesFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 15.sp,
                                    color = colors.text
                                )
                            }
                        } else if (isOneTime) {
                            Text(
                                text = "Read",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                color = colors.pineText,
                                textDecoration = TextDecoration.Underline
                            )
                        }
                    }

                    Box(Modifier.fillMaxWidth().height(1.dp).background(colors.softNeutral))
                }
            }
        }

        // Bottom Action Buttons: Copy text + Share
        item(key = "local_bottom_actions") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                com.example.ui.components.CalmPrimaryButton(
                    text = if (isMonthly) "Share this month's list" else "Share the list",
                    onClick = onShare,
                    modifier = Modifier.testTag("local_share_button")
                )
                com.example.ui.components.CalmOutlineButton(
                    text = "Copy as text",
                    onClick = onCopyText,
                    modifier = Modifier.fillMaxWidth()
                )

                // If One-Time: Mark room complete button
                if (isOneTime) {
                    com.example.ui.components.CalmOutlineButton(
                        text = "Mark room complete",
                        strong = true,
                        onClick = {
                            participants.forEach { p ->
                                distributionViewModel.toggleParticipantCompletion(
                                    distributionId = dist.id,
                                    participantId = p.id
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text(
                        text = "The room closes when you mark it complete.",
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariant
                    )
                }

                Text(
                    text = "Delete this room",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    color = colors.wineText,
                    modifier = Modifier
                        .clickable(onClickLabel = "Delete this room") { onDelete() }
                        .padding(vertical = 10.dp)
                        .testTag("local_delete_room")
                )
            }
        }
    }
}


/** "+" that counts one on tap and keeps counting, faster and faster, while held. Commits once when released. */
@Composable
internal fun HoldToCountButton(start: Int, max: Int, onPreview: (Int) -> Unit, onCommit: (Int) -> Unit) {
    val colors = QuranBaantoDesignSystem.colors
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val latestStart by androidx.compose.runtime.rememberUpdatedState(start)
    val latestMax by androidx.compose.runtime.rememberUpdatedState(max)
    var pressed by remember { mutableStateOf(false) }
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.9f else 1f, label = "plus")
    Box(
        modifier = Modifier
            .size(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(colors.pine)
            .semantics {
                contentDescription = "Count one more. Hold to keep counting"
                role = androidx.compose.ui.semantics.Role.Button
                onClick { if (latestStart < latestMax) onCommit(latestStart + 1); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    var value = (latestStart + 1).coerceAtMost(latestMax)
                    onPreview(value)
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                    val job = scope.launch {
                        kotlinx.coroutines.delay(420)
                        var interval = 150L
                        while (value < latestMax) {
                            value++
                            onPreview(value)
                            if (value % 5 == 0) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
                            kotlinx.coroutines.delay(interval)
                            interval = (interval * 0.88).toLong().coerceAtLeast(40L)
                        }
                    }
                    waitForUpOrCancellation()
                    job.cancel()
                    pressed = false
                    if (value != latestStart) onCommit(value)
                }
            }
            .testTag("amal_plus"),
        contentAlignment = Alignment.Center
    ) {
        Icon(imageVector = Icons.Default.Add, contentDescription = null, tint = colors.onPine, modifier = Modifier.size(20.dp))
    }
}
