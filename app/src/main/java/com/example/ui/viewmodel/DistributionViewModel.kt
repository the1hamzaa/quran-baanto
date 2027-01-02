package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DistributionRepository
import com.example.domain.Ownership
import com.example.data.db.AppDatabase
import com.example.data.db.DistributionEntity
import com.example.data.db.DistributionType
import com.example.data.db.ParticipantEntity
import com.example.data.db.RoomMode
import com.example.data.firebase.FirebaseConnectionStatus
import com.example.data.firebase.FirebaseCoreManager
import com.example.data.firebase.FirebaseUserProfile
import com.example.data.preferences.UserPreferencesDataStore
import com.example.domain.ParaAssignment
import com.example.domain.ParticipantAllocation
import com.example.domain.RotationEngine
import com.example.util.HijriDateUtils
import com.example.util.KhatmNotificationHelper
import com.example.util.MonthDateInfo
import com.example.util.ServerSupportAdManager
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar

data class ActiveDistributionUiState(
    val distribution: DistributionEntity? = null,
    val participants: List<ParticipantEntity> = emptyList(),
    val selectedYear: Int = Calendar.getInstance().get(Calendar.YEAR),
    val selectedMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1, // 1..12
    val assignments: List<ParaAssignment> = emptyList(),
    val nextMonthAssignments: List<ParaAssignment> = emptyList(),
    /**
     * Online monthly rooms: the month people can tick now (see [com.example.domain.MonthGate]).
     * Null when the room isn't gated (local rooms, one-time and amal rooms).
     */
    val openYear: Int? = null,
    val openMonth: Int? = null
) {
    private val selectedIndex: Int get() = com.example.domain.MonthGate.index(selectedYear, selectedMonth)
    private val openIndex: Int? get() =
        if (openYear != null && openMonth != null) com.example.domain.MonthGate.index(openYear, openMonth) else null

    /** Ticking is allowed in this month (always true for rooms that aren't gated). */
    val isOpenMonth: Boolean get() = openIndex == null || openIndex == selectedIndex

    /** A later month than the open one: a view-only preview. */
    val isFutureMonth: Boolean get() = openIndex?.let { selectedIndex > it } ?: false

    /** An earlier month than the open one: finished by everyone, view-only. */
    val isFinishedMonth: Boolean get() = openIndex?.let { selectedIndex < it } ?: false

    /** Months before the room started can't be shown. */
    val isAtFirstMonth: Boolean
        get() = distribution?.let {
            selectedIndex <= com.example.domain.MonthGate.index(it.startYear, it.startMonth)
        } ?: false

    val isAmal: Boolean
        get() = distribution?.type == DistributionType.AMAL

    val isOneTimeKhatm: Boolean
        get() = distribution?.type == DistributionType.ONE_TIME_KHATM

    val isMonthlyKhatm: Boolean
        get() = distribution?.type == DistributionType.KHATM

    val dateInfo: MonthDateInfo
        get() = HijriDateUtils.getMonthInfo(selectedYear, selectedMonth)

    val monthName: String
        get() = dateInfo.gregorianMonthName

    val hijriMonthName: String
        get() = dateInfo.hijriFullText

    val cycleNumber: Int
        get() {
            val dist = distribution ?: return 1
            val offset = (selectedYear - dist.startYear) * 12 + (selectedMonth - dist.startMonth)
            return offset + 1
        }

    val shareText: String
        get() {
            val dist = distribution ?: return ""
            return DistributionViewModel.formatDistributionShareSummary(
                distribution = dist,
                participants = participants,
                assignments = assignments,
                targetYear = selectedYear,
                targetMonth = selectedMonth
            )
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DistributionViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val preferencesDataStore = UserPreferencesDataStore.getInstance(appContext)
    private val repository: DistributionRepository =
        DistributionRepository(AppDatabase.getDatabase(application).distributionDao())

    private val _isLoadingDistributions = MutableStateFlow(true)
    val isLoadingDistributions: StateFlow<Boolean> = _isLoadingDistributions.asStateFlow()

    val userProfileName: StateFlow<String> = preferencesDataStore.userSettingsFlow
        .map { it.userProfileName }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ""
        )

    val notificationsEnabled: StateFlow<Boolean> = preferencesDataStore.userSettingsFlow
        .map { it.notificationsEnabled }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = true
        )

    val hasSeenNotificationPrompt: StateFlow<Boolean> = preferencesDataStore.userSettingsFlow
        .map { it.hasSeenNotificationPrompt }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    private val _shouldPromptNotificationOptIn = MutableStateFlow(false)
    val shouldPromptNotificationOptIn: StateFlow<Boolean> = _shouldPromptNotificationOptIn.asStateFlow()

    private val _isSyncingOfflineQueue = MutableStateFlow(false)
    val isSyncingOfflineQueue: StateFlow<Boolean> = _isSyncingOfflineQueue.asStateFlow()

    private val _lastOfflineSyncMessage = MutableStateFlow<String?>(null)
    val lastOfflineSyncMessage: StateFlow<String?> = _lastOfflineSyncMessage.asStateFlow()

    val firebaseConnectionStatus: StateFlow<FirebaseConnectionStatus> =
        FirebaseCoreManager.connectionStatus

    val firebaseUserProfile: StateFlow<FirebaseUserProfile?> =
        FirebaseCoreManager.currentUserProfile

    private val _celebrationMessage = MutableStateFlow<String?>(null)
    val celebrationMessage: StateFlow<String?> = _celebrationMessage.asStateFlow()

    private val _reopenedRoomPasscode = MutableStateFlow<String?>(null)
    val reopenedRoomPasscode: StateFlow<String?> = _reopenedRoomPasscode.asStateFlow()

    val distributions: StateFlow<List<DistributionEntity>> = repository.allDistributions
        .onEach { _isLoadingDistributions.value = false }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val participantsByDistribution: StateFlow<Map<Long, List<ParticipantEntity>>> =
        repository.allParticipants
            .map { list -> list.groupBy { it.distributionId } }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = emptyMap()
            )

    val pendingOfflineSyncCount: StateFlow<Int> = combine(
        distributions,
        participantsByDistribution
    ) { distList, partsMap ->
        distList.count { dist ->
            dist.isOnline && (dist.hasPendingSync || partsMap[dist.id].orEmpty().any { it.hasPendingSync })
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = 0
    )

    private val _selectedDistributionId = MutableStateFlow<Long?>(null)
    val selectedDistributionId: StateFlow<Long?> = _selectedDistributionId.asStateFlow()

    /** Online rooms that have heard from the server since the app opened (placeholders until then). */
    private val _syncedRoomIds = MutableStateFlow<Set<Long>>(emptySet())
    val syncedRoomIds: StateFlow<Set<Long>> = _syncedRoomIds.asStateFlow()

    private val _isRefreshingRoom = MutableStateFlow(false)
    val isRefreshingRoom: StateFlow<Boolean> = _isRefreshingRoom.asStateFlow()

    /** Pull to refresh in an online room: send anything waiting, then read the room again. */
    fun refreshActiveRoom() {
        val id = _selectedDistributionId.value ?: return
        if (_isRefreshingRoom.value) return
        viewModelScope.launch {
            _isRefreshingRoom.value = true
            val started = System.currentTimeMillis()
            try {
                if (firebaseConnectionStatus.value != FirebaseConnectionStatus.READY) {
                    FirebaseCoreManager.retryInitialize(appContext)
                }
                repository.flushPendingOfflineChanges()
                val dist = repository.getDistribution(id).first()
                val code = dist?.roomPasscode
                if (dist != null && dist.isOnline && !code.isNullOrBlank()) {
                    FirebaseCoreManager.fetchOnlineRoomByPasscode(code)?.let { snapshot ->
                        repository.applySnapshotAndCollectActivity(id, snapshot)
                        _syncedRoomIds.value = _syncedRoomIds.value + id
                    }
                }
            } catch (e: Exception) {
                // Offline or slow: the room keeps showing what was saved.
            } finally {
                // Long enough for the spinner to read as "done", not a flicker.
                val elapsed = System.currentTimeMillis() - started
                if (elapsed < 600) kotlinx.coroutines.delay(600 - elapsed)
                _isRefreshingRoom.value = false
            }
        }
    }

    private val _selectedYear = MutableStateFlow(Calendar.getInstance().get(Calendar.YEAR))
    private val _selectedMonth = MutableStateFlow(Calendar.getInstance().get(Calendar.MONTH) + 1)

    init {
        FirebaseCoreManager.initialize(appContext)
        viewModelScope.launch {
            val currentSettings = preferencesDataStore.userSettingsFlow.first()
            if (currentSettings.userProfileName.isNotBlank()) {
                FirebaseCoreManager.syncUserProfile(currentSettings.userProfileName)
            }
            checkAndTriggerMonthlyRemindersIfNeeded()
        }
        viewModelScope.launch {
            firebaseConnectionStatus.collect { status ->
                if (status == FirebaseConnectionStatus.READY) {
                    repository.flushPendingOfflineChanges()
                }
            }
        }
        viewModelScope.launch {
            _selectedDistributionId
                .flatMapLatest { id ->
                    if (id == null) flowOf(null) else repository.getDistribution(id)
                }
                // Only (re)subscribe when the room or its code actually changes. Without this, every
                // applied snapshot updated the local row, restarted the listener and re-read the
                // whole room from Firestore in an endless loop.
                .map { dist ->
                    val code = dist?.roomPasscode
                    if (dist != null && dist.isOnline && !code.isNullOrBlank()) dist.id to code else null
                }
                .distinctUntilChanged()
                // Also wait for Firebase: a listener started before it's ready would never fire.
                .combine(firebaseConnectionStatus) { key, status ->
                    if (status == FirebaseConnectionStatus.READY) key else null
                }
                .distinctUntilChanged()
                .flatMapLatest { key ->
                    if (key != null) {
                        FirebaseCoreManager.observeOnlineRoom(key.second).map { snapshot -> key.first to snapshot }
                    } else {
                        flowOf(null)
                    }
                }
                .collect { pair ->
                    if (pair != null) {
                        com.example.util.RoomNudges.collect(appContext, pair.first, pair.second)?.let {
                            KhatmNotificationHelper.notifyRoomNudge(appContext, pair.first, pair.second.name, it)
                        }
                        val events = repository.applySnapshotAndCollectActivity(pair.first, pair.second)
                        _syncedRoomIds.value = _syncedRoomIds.value + pair.first
                        if (events.isNotEmpty() && preferencesDataStore.userSettingsFlow.first().notificationsEnabled) {
                            KhatmNotificationHelper.notifyRoomActivity(appContext, pair.first, pair.second.name, events)
                        }
                    }
                }
        }
    }

    private suspend fun checkAndTriggerMonthlyRemindersIfNeeded() {
        com.example.util.NewMonthReminder.checkAndNotify(appContext, repository)
    }

    fun setUserProfileName(name: String) {
        viewModelScope.launch {
            preferencesDataStore.setUserProfileName(name)
            if (name.isNotBlank()) {
                FirebaseCoreManager.syncUserProfile(name)
            }
        }
    }

    fun deleteCloudProfileAndResetId(onComplete: (Boolean) -> Unit = {}) {
        viewModelScope.launch {
            val roomCodes = repository.onlineRoomPasscodes()
            val circleRepository = com.example.data.StreakRepository(
                com.example.data.db.AppDatabase.getDatabase(appContext).streakDao()
            )
            val deleted = FirebaseCoreManager.deleteCloudProfileAndResetAuth(
                roomCodes,
                circleRepository.cloudCircleCodes()
            )
            if (deleted) {
                // Only clear local identity once the cloud erase really succeeded, so a failed
                // attempt (e.g. offline) can simply be retried.
                preferencesDataStore.setUserProfileName("")
                repository.detachAllOnlineRoomsToLocal()
                circleRepository.detachAllCirclesToLocal()
            }
            onComplete(deleted)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataStore.setNotificationsEnabled(enabled)
        }
    }

    fun triggerNotificationOptInIfNeeded() {
        viewModelScope.launch {
            val settings = preferencesDataStore.userSettingsFlow.first()
            val hasOsPermission = KhatmNotificationHelper.hasNotificationPermission(appContext)
            if (!settings.hasSeenNotificationPrompt || !hasOsPermission) {
                _shouldPromptNotificationOptIn.value = true
            }
        }
    }

    fun completeNotificationOptInPrompt(enabled: Boolean) {
        _shouldPromptNotificationOptIn.value = false
        viewModelScope.launch {
            preferencesDataStore.setHasSeenNotificationPrompt(true)
            preferencesDataStore.setNotificationsEnabled(enabled)
        }
    }

    fun dismissNotificationOptInPrompt() {
        _shouldPromptNotificationOptIn.value = false
        viewModelScope.launch {
            preferencesDataStore.setHasSeenNotificationPrompt(true)
        }
    }

    fun syncOfflineChangesNow() {
        if (_isSyncingOfflineQueue.value) return
        viewModelScope.launch {
            _isSyncingOfflineQueue.value = true
            try {
                FirebaseCoreManager.retryInitialize(appContext)
                val syncedCount = repository.flushPendingOfflineChanges()
                val activeId = _selectedDistributionId.value
                if (activeId != null) {
                    repository.syncDistributionWithFirestore(activeId)
                }
                _lastOfflineSyncMessage.value = if (syncedCount > 0) {
                    "Offline sync complete ($syncedCount room${if (syncedCount == 1) "" else "s"} updated)"
                } else {
                    "All rooms are saved locally & in sync"
                }
            } finally {
                _isSyncingOfflineQueue.value = false
            }
        }
    }

    fun clearOfflineSyncMessage() {
        _lastOfflineSyncMessage.value = null
    }

    fun dismissCelebrationMessage() {
        _celebrationMessage.value = null
    }

    fun dismissReopenedRoomPasscode() {
        _reopenedRoomPasscode.value = null
    }

    /** Room that should jump to its open month once its data has loaded. */
    private var pendingOpenMonthJump: Long? = null

    /** Opens the room on its open month the first time it's shown after selecting it. */
    fun jumpToOpenMonthOnce(distributionId: Long, year: Int, month: Int) {
        if (pendingOpenMonthJump != distributionId) return
        pendingOpenMonthJump = null
        showMonth(year, month)
    }

    fun selectDistribution(id: Long?) {
        _selectedDistributionId.value = id
        pendingOpenMonthJump = id
        if (id != null) {
            _selectedYear.value = Calendar.getInstance().get(Calendar.YEAR)
            _selectedMonth.value = Calendar.getInstance().get(Calendar.MONTH) + 1
        }
    }

    fun navigateMonth(delta: Int) {
        var target = com.example.domain.MonthGate.index(_selectedYear.value, _selectedMonth.value) + delta
        // Nothing to show before the room was created.
        activeDistributionState.value.distribution?.let { dist ->
            target = maxOf(target, com.example.domain.MonthGate.index(dist.startYear, dist.startMonth))
        }
        val (y, m) = com.example.domain.MonthGate.fromIndex(target)
        _selectedYear.value = y
        _selectedMonth.value = m
    }

    /** Jumps to a month, e.g. the room's open month when it's opened. */
    fun showMonth(year: Int, month: Int) {
        _selectedYear.value = year
        _selectedMonth.value = month.coerceIn(1, 12)
    }

    fun resetToCurrentMonth() {
        _selectedYear.value = Calendar.getInstance().get(Calendar.YEAR)
        _selectedMonth.value = Calendar.getInstance().get(Calendar.MONTH) + 1
    }

    fun computeAssignmentsForDistribution(
        distribution: DistributionEntity,
        participants: List<ParticipantEntity>,
        targetYear: Int = Calendar.getInstance().get(Calendar.YEAR),
        targetMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1
    ): List<ParaAssignment> {
        if (distribution.type != DistributionType.KHATM || participants.isEmpty()) {
            return emptyList()
        }
        val allocs = participants.map {
            ParticipantAllocation(
                id = it.id,
                name = it.name,
                count = it.allocatedCount,
                displayOrder = it.specificParaNumber ?: it.displayOrder,
                specificParas = if (it.specificParaNumber != null) listOf(it.specificParaNumber) else emptyList()
            )
        }
        return RotationEngine.calculateAssignments(
            participants = allocs,
            startYear = distribution.startYear,
            startMonth = distribution.startMonth,
            targetYear = targetYear,
            targetMonth = targetMonth
        )
    }

    fun generateShareSummaryForDistribution(
        distribution: DistributionEntity,
        participants: List<ParticipantEntity>,
        targetYear: Int = Calendar.getInstance().get(Calendar.YEAR),
        targetMonth: Int = Calendar.getInstance().get(Calendar.MONTH) + 1
    ): String {
        val assignments = computeAssignmentsForDistribution(
            distribution = distribution,
            participants = participants,
            targetYear = targetYear,
            targetMonth = targetMonth
        )
        return formatDistributionShareSummary(
            distribution = distribution,
            participants = participants,
            assignments = assignments,
            targetYear = targetYear,
            targetMonth = targetMonth
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeDistributionState: StateFlow<ActiveDistributionUiState> = _selectedDistributionId
        .flatMapLatest { id ->
            if (id == null) flowOf(ActiveDistributionUiState())
            else {
                combine(
                    repository.getDistribution(id),
                    repository.getParticipants(id),
                    _selectedYear,
                    _selectedMonth
                ) { dist, participants, year, month ->
                    if (dist == null) {
                        ActiveDistributionUiState(null, participants, year, month)
                    } else if (dist.type == DistributionType.AMAL || dist.type == DistributionType.ONE_TIME_KHATM) {
                        val sortedParticipants = if (dist.type == DistributionType.ONE_TIME_KHATM) {
                            participants.sortedBy { it.specificParaNumber ?: it.displayOrder }
                        } else {
                            participants.sortedWith(
                                compareBy<ParticipantEntity> { it.displayOrder }
                                    .thenBy { it.name.lowercase() }
                            )
                        }
                        ActiveDistributionUiState(
                            distribution = dist,
                            participants = sortedParticipants,
                            selectedYear = year,
                            selectedMonth = month,
                            assignments = emptyList()
                        )
                    } else {
                        val allocs = participants.map {
                            ParticipantAllocation(
                                id = it.id,
                                name = it.name,
                                count = it.allocatedCount,
                                displayOrder = it.specificParaNumber ?: it.displayOrder,
                                specificParas = if (it.specificParaNumber != null) listOf(it.specificParaNumber) else emptyList()
                            )
                        }
                        val assignments = if (allocs.isNotEmpty()) {
                            RotationEngine.calculateAssignments(
                                participants = allocs,
                                startYear = dist.startYear,
                                startMonth = dist.startMonth,
                                targetYear = year,
                                targetMonth = month
                            )
                        } else emptyList()

                        val open = if (dist.isOnline && allocs.isNotEmpty()) {
                            val now = Calendar.getInstance()
                            com.example.domain.MonthGate.openMonth(
                                startYear = dist.startYear,
                                startMonth = dist.startMonth,
                                nowYear = now.get(Calendar.YEAR),
                                nowMonth = now.get(Calendar.MONTH) + 1,
                                participants = participants
                            ) { y, m ->
                                RotationEngine.calculateAssignments(
                                    participants = allocs,
                                    startYear = dist.startYear,
                                    startMonth = dist.startMonth,
                                    targetYear = y,
                                    targetMonth = m
                                )
                            }
                        } else null

                        val (nextYear, nextMonth) = if (month >= 12) (year + 1) to 1 else year to (month + 1)
                        val nextMonthAssignments = if (allocs.isNotEmpty()) {
                            RotationEngine.calculateAssignments(
                                participants = allocs,
                                startYear = dist.startYear,
                                startMonth = dist.startMonth,
                                targetYear = nextYear,
                                targetMonth = nextMonth
                            )
                        } else emptyList()

                        ActiveDistributionUiState(
                            distribution = dist,
                            participants = participants,
                            selectedYear = year,
                            selectedMonth = month,
                            assignments = assignments,
                            nextMonthAssignments = nextMonthAssignments,
                            openYear = open?.first,
                            openMonth = open?.second
                        )
                    }
                }
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = ActiveDistributionUiState()
        )

    fun saveDistribution(
        name: String,
        type: DistributionType = DistributionType.KHATM,
        roomMode: RoomMode = RoomMode.LOCAL,
        totalTarget: Int = 30,
        allocations: List<ParticipantAllocation>,
        existingId: Long?,
        onSaved: ((Long) -> Unit)? = null
    ) {
        viewModelScope.launch {
            val newId = repository.saveDistribution(
                name = name,
                type = type,
                roomMode = roomMode,
                totalTarget = totalTarget,
                allocations = allocations,
                existingId = existingId
            )
            // For Local Monthly Khatm rooms, automatically schedule the 1st-of-month rotation reminder if notifications are enabled
            if (roomMode == RoomMode.LOCAL && type == DistributionType.KHATM && notificationsEnabled.value) {
                KhatmNotificationHelper.scheduleLocalMonthlyAssignmentReminder(
                    context = appContext,
                    distributionId = newId,
                    distributionName = name.trim()
                )
            }
            selectDistribution(newId)
            if (existingId == null || existingId == 0L) {
                triggerNotificationOptInIfNeeded()
                if (roomMode == RoomMode.ONLINE) {
                    ServerSupportAdManager.triggerPromptForOnlineRoom(name.trim(), isCreation = true)
                }
            }
            onSaved?.invoke(newId)
        }
    }

    fun claimOneTimePara(
        distributionId: Long,
        paraNumber: Int,
        memberName: String,
        isGuest: Boolean,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val profile = userProfileName.value.ifBlank { memberName }
            if (!isGuest && userProfileName.value.isBlank() && memberName.isNotBlank()) {
                preferencesDataStore.setUserProfileName(memberName.trim())
            }
            val success = repository.claimOneTimePara(
                distributionId = distributionId,
                paraNumber = paraNumber,
                memberName = memberName,
                isGuest = isGuest,
                addedByProfileName = profile
            )
            onResult(success)
        }
    }

    fun claimMultipleOneTimeParas(
        distributionId: Long,
        paraNumbers: List<Int>,
        memberName: String,
        isGuest: Boolean,
        onResult: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            val profile = userProfileName.value.ifBlank { memberName }
            if (!isGuest && userProfileName.value.isBlank() && memberName.isNotBlank()) {
                preferencesDataStore.setUserProfileName(memberName.trim())
            }
            val claimed = repository.claimMultipleOneTimeParas(
                distributionId = distributionId,
                paraNumbers = paraNumbers,
                memberName = memberName,
                isGuest = isGuest,
                addedByProfileName = profile
            )
            onResult(claimed)
        }
    }

    fun joinAndClaimAllocation(
        distributionId: Long,
        memberName: String,
        requestedCount: Int,
        isGuest: Boolean,
        specificStartPara: Int? = null,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val profile = userProfileName.value.ifBlank { memberName }
            if (!isGuest && userProfileName.value.isBlank() && memberName.isNotBlank()) {
                preferencesDataStore.setUserProfileName(memberName.trim())
            }
            val success = repository.joinAndClaimAllocation(
                distributionId = distributionId,
                memberName = memberName,
                requestedCount = requestedCount,
                isGuest = isGuest,
                addedByProfileName = profile,
                specificStartPara = specificStartPara
            )
            onResult(success)
        }
    }

    fun joinAndClaimSpecificParas(
        distributionId: Long,
        memberName: String,
        selectedParas: List<Int>,
        isGuest: Boolean,
        onResult: (Boolean) -> Unit = {}
    ) {
        viewModelScope.launch {
            val profile = userProfileName.value.ifBlank { memberName }
            if (!isGuest && userProfileName.value.isBlank() && memberName.isNotBlank()) {
                preferencesDataStore.setUserProfileName(memberName.trim())
            }
            val success = repository.joinAndClaimSpecificParas(
                distributionId = distributionId,
                memberName = memberName,
                selectedParas = selectedParas,
                isGuest = isGuest,
                addedByProfileName = profile
            )
            onResult(success)
        }
    }

    fun setMemberAdminRole(
        distributionId: Long,
        memberName: String,
        isGuest: Boolean,
        isAdmin: Boolean
    ) {
        viewModelScope.launch {
            repository.setMemberAdminRole(
                distributionId = distributionId,
                memberName = memberName,
                isGuest = isGuest,
                isAdmin = isAdmin
            )
        }
    }

    /**
     * Nudge from Admin Powers. In an online room it reaches the member's own phone as a
     * notification (once an hour per person). In a local room it's a message the admin shares.
     * Calls back with true when sent through the app, false when the share sheet is needed.
     */
    fun nudgeParticipant(
        dist: DistributionEntity,
        slots: List<ParticipantEntity>,
        memberName: String,
        portionLabel: String,
        onResult: (sentInApp: Boolean, shareMessage: String) -> Unit
    ) {
        val shareMessage = "Assalamu Alaikum $memberName, gentle reminder to complete $portionLabel in \"${dist.name}\" on Quran Baanto."
        val docIds = slots.mapNotNull { it.remoteDocId?.takeIf { id -> id.isNotBlank() } }
        val code = dist.roomPasscode
        if (!dist.isOnline || code.isNullOrBlank() || docIds.isEmpty()) {
            onResult(false, shareMessage)
            return
        }
        viewModelScope.launch {
            val from = preferencesDataStore.userSettingsFlow.first().userProfileName
            val sent = FirebaseCoreManager.nudgeRoomSlots(code, docIds, from)
            onResult(sent > 0, shareMessage)
        }
    }

    fun removeParticipantClaim(participantId: Long) {
        viewModelScope.launch {
            repository.removeParticipantClaim(participantId)
        }
    }

    fun toggleParticipantPin(participantId: Long) {
        viewModelScope.launch {
            repository.toggleParticipantPin(participantId)
        }
    }

    fun updateAmalCompletedCount(
        distributionId: Long,
        participantId: Long,
        newCount: Int
    ) {
        viewModelScope.launch {
            val dist = activeDistributionState.value.distribution ?: return@launch
            val result = repository.updateAmalCompletedCount(
                distributionId = distributionId,
                participantId = participantId,
                newCount = newCount
            ) ?: return@launch

            if (result.justCompletedFullDistribution) {
                val celebrationText =
                    "MashaAllah! Round ${dist.roundNumber} of \"${dist.name}\" (${dist.totalTarget} Recitations) is 100% complete! You can reopen this room anytime for a new round."
                _celebrationMessage.value = celebrationText
            }
        }
    }

    /** Monthly khatm: tick or untick one para of a share for the month being viewed. */
    fun toggleMonthlyParaCompletion(distributionId: Long, participantId: Long, para: Int, monthParas: List<Int>) {
        viewModelScope.launch {
            val dist = activeDistributionState.value.distribution ?: return@launch
            // Only the open month can be ticked; others are view-only.
            if (!activeDistributionState.value.isOpenMonth) return@launch
            val result = repository.toggleMonthlyParaCompletion(
                distributionId = distributionId,
                participantId = participantId,
                targetYear = _selectedYear.value,
                targetMonth = _selectedMonth.value,
                para = para,
                monthParas = monthParas
            ) ?: return@launch
            if (result.justCompletedFullDistribution) {
                _celebrationMessage.value =
                    "MashaAllah! All 30 Paras of \"${dist.name}\" for ${activeDistributionState.value.dateInfo.gregorianFullText} are 100% completed!"
            }
        }
    }

    fun toggleParticipantCompletion(
        distributionId: Long,
        participantId: Long,
        assignedParaLabel: String? = null
    ) {
        viewModelScope.launch {
            val dist = activeDistributionState.value.distribution ?: return@launch
            if (dist.type == DistributionType.KHATM && !activeDistributionState.value.isOpenMonth) return@launch
            val year = _selectedYear.value
            val month = _selectedMonth.value

            val result = repository.toggleParticipantCompletion(
                distributionId = distributionId,
                participantId = participantId,
                targetYear = year,
                targetMonth = month,
                assignedParaLabel = assignedParaLabel
            ) ?: return@launch

            if (result.justCompletedFullDistribution) {
                val celebrationText = when (dist.type) {
                    DistributionType.ONE_TIME_KHATM ->
                        "MashaAllah! All 30 Paras of \"${dist.name}\" have been completed! Detailed claim records have been cleaned up to save space and this room is now closed forever."
                    DistributionType.AMAL ->
                        "MashaAllah! Round ${dist.roundNumber} of \"${dist.name}\" (${dist.totalTarget} Recitations) is 100% complete! You can reopen this room anytime for a new round."
                    DistributionType.KHATM ->
                        "MashaAllah! All 30 Paras of \"${dist.name}\" for ${activeDistributionState.value.dateInfo.gregorianFullText} are 100% completed!"
                }
                _celebrationMessage.value = celebrationText
            }
        }
    }

    fun reopenAmalRoom(
        distributionId: Long,
        keepMembersAndResetTicks: Boolean
    ) {
        viewModelScope.launch {
            val newPasscode = repository.reopenAmalRoom(
                distributionId = distributionId,
                keepMembersAndResetTicks = keepMembersAndResetTicks
            )
            if (newPasscode != null) {
                _reopenedRoomPasscode.value = newPasscode
            }
        }
    }

    fun joinRoomByPasscode(
        rawInput: String,
        customRoomTitle: String? = null,
        userNameToSave: String? = null,
        onResult: (Long?) -> Unit
    ) {
        viewModelScope.launch {
            if (!userNameToSave.isNullOrBlank()) {
                preferencesDataStore.setUserProfileName(userNameToSave.trim())
            }
            val joinedId = repository.joinRoomByPasscodeOrInvite(
                rawInput = rawInput,
                customRoomTitle = customRoomTitle
            )
            if (joinedId != null) {
                selectDistribution(joinedId)
                triggerNotificationOptInIfNeeded()
                // The joined room's real name, as the server sent it.
                val joinedName = repository.getDistributionById(joinedId)?.name?.takeIf { it.isNotBlank() }
                ServerSupportAdManager.triggerPromptForOnlineRoom(joinedName ?: customRoomTitle ?: "your room", isCreation = false)
            }
            onResult(joinedId)
        }
    }

    fun deleteDistribution(id: Long) {
        viewModelScope.launch {
            KhatmNotificationHelper.cancelReminder(appContext, id)
            repository.deleteDistribution(id)
            if (_selectedDistributionId.value == id) {
                _selectedDistributionId.value = null
            }
        }
    }

    fun getScheduledDueReminderLabel(distributionId: Long): String? {
        return KhatmNotificationHelper.getScheduledReminderLabel(appContext, distributionId)
    }

    fun buildOnlineUserRemainingSummary(
        dist: DistributionEntity,
        participants: List<ParticipantEntity>,
        assignments: List<ParaAssignment>,
        year: Int,
        month: Int,
        profileName: String
    ): String {
        // Only this reader's own paras. Not other people's, and not guests they claimed for.
        fun isUserSlot(p: ParticipantEntity): Boolean = Ownership.isSelf(p, dist, profileName)

        return when (dist.type) {
            DistributionType.ONE_TIME_KHATM -> {
                val userRemainingParas = participants
                    .filter { !it.isCompleted && isUserSlot(it) }
                    .mapNotNull { it.specificParaNumber }
                    .sorted()
                if (userRemainingParas.isEmpty()) {
                    "Nothing left for you to read"
                } else {
                    "Para ${userRemainingParas.joinToString(", ")}"
                }
            }

            DistributionType.AMAL -> {
                val userSlots = participants.filter { !it.isCompleted && isUserSlot(it) }
                val remainingUnits = userSlots.sumOf { (it.allocatedCount - it.completedCount).coerceAtLeast(0) }
                if (remainingUnits <= 0) {
                    "All pledged recitations completed"
                } else {
                    "$remainingUnits remaining recitation${if (remainingUnits == 1) "" else "s"}"
                }
            }

            DistributionType.KHATM -> {
                val byId = participants.associateBy { it.id }
                val userRemainingAssignments = assignments.filter { a ->
                    val p = byId[a.participantId]
                    p != null && !p.isCompletedForMonth(year, month) && isUserSlot(p)
                }
                val paras = userRemainingAssignments.flatMap { it.assignedParas }.distinct().sorted()
                if (paras.isEmpty()) {
                    "All assigned Paras completed for this month"
                } else {
                    "Para ${paras.joinToString(", ")}"
                }
            }
        }
    }

    fun scheduleOnlineReminderForActiveRoom(preset: KhatmNotificationHelper.ReminderPreset): String {
        val state = activeDistributionState.value
        val dist = state.distribution ?: return "No active room selected"
        val profile = userProfileName.value
        val remainingSummary = buildOnlineUserRemainingSummary(
            dist = dist,
            participants = state.participants,
            assignments = state.assignments,
            year = state.selectedYear,
            month = state.selectedMonth,
            profileName = profile
        )
        val formattedTime = KhatmNotificationHelper.scheduleOnlineRemainingReminder(
            context = appContext,
            distributionId = dist.id,
            distributionName = dist.name,
            memberName = profile.ifBlank { "Reader" },
            remainingAssignmentSummary = remainingSummary,
            preset = preset
        )
        return "Reminder set for $formattedTime ($remainingSummary)"
    }

    fun enableLocalMonthlyNotificationForActiveRoom(): String {
        val state = activeDistributionState.value
        val dist = state.distribution ?: return "No active schedule selected"
        val formattedTime = KhatmNotificationHelper.scheduleLocalMonthlyAssignmentReminder(
            context = appContext,
            distributionId = dist.id,
            distributionName = dist.name
        )
        return "Monthly Qur'an rotation alert set for $formattedTime"
    }

    fun cancelDueReminderForActiveRoom() {
        val dist = activeDistributionState.value.distribution ?: return
        KhatmNotificationHelper.cancelReminder(appContext, dist.id)
    }

    companion object {
        /**
         * Formats the distribution in the clean Name-first, ascending-Para style:
         *
         * Abbas:        1, 2
         * Khadija g.:   3
         * Madiha:       4, 5
         * ...
         * Qurat:        28, 29, 30
         */
        fun formatDistributionShareSummary(
            distribution: DistributionEntity,
            participants: List<ParticipantEntity>,
            assignments: List<ParaAssignment>,
            targetYear: Int,
            targetMonth: Int
        ): String {
            val sb = StringBuilder()

            if (distribution.type == DistributionType.ONE_TIME_KHATM) {
                sb.append("${distribution.name}\n")
                if (distribution.isOnline && !distribution.roomPasscode.isNullOrBlank()) {
                    sb.append("Room Passcode: ${distribution.roomPasscode}\n")
                }
                if (distribution.isClosedForever) {
                    sb.append("${distribution.closedSummaryText ?: "30/30 Paras Completed"}\n")
                    return sb.toString().trimEnd()
                }
                sb.append("\n")

                if (participants.isEmpty()) {
                    sb.append("All 30 Paras are currently open to claim.")
                } else {
                    val sortedClaims = participants.sortedBy { it.specificParaNumber ?: it.displayOrder }
                    // Group by participant name while preserving ascending order of their lowest Para
                    val groupedByMember = linkedMapOf<String, MutableList<ParticipantEntity>>()
                    for (claim in sortedClaims) {
                        val key = "${claim.name.trim()}|${claim.isGuestEntry}"
                        groupedByMember.getOrPut(key) { mutableListOf() }.add(claim)
                    }
                    val maxNameLen = groupedByMember.values.maxOfOrNull { list ->
                        val first = list.first()
                        val guestTag = if (first.isGuestEntry) " (Guest)" else ""
                        (first.name.trim() + guestTag).length
                    } ?: 10
                    val targetColWidth = (maxNameLen + 4).coerceAtLeast(14)

                    groupedByMember.values.forEach { memberClaims ->
                        val first = memberClaims.first()
                        val guestTag = if (first.isGuestEntry) " (Guest)" else ""
                        val parasCsv = memberClaims
                            .map { it.specificParaNumber ?: it.displayOrder }
                            .sorted()
                            .joinToString(", ")
                        val allDone = memberClaims.all { it.isCompleted }
                        val doneMark = if (allDone) " ✓" else ""
                        val rawLabel = "${first.name.trim()}$guestTag:"
                        val paddedLabel = rawLabel.padEnd(targetColWidth, ' ')
                        sb.append("$paddedLabel$parasCsv$doneMark\n")
                    }

                    val takenParas = sortedClaims.map { it.specificParaNumber ?: it.displayOrder }.toSet()
                    val availableParas = (1..30).filter { it !in takenParas }
                    if (availableParas.isNotEmpty()) {
                        sb.append("\nAvailable Paras (${availableParas.size}): ${availableParas.joinToString(", ")}\n")
                    }
                }
                return sb.toString().trimEnd()
            }

            if (distribution.type == DistributionType.AMAL) {
                val roundSuffix = if (distribution.roundNumber > 1) " • Round ${distribution.roundNumber}" else ""
                sb.append("${distribution.name} (Target: ${distribution.totalTarget}$roundSuffix)\n")
                if (distribution.isOnline && !distribution.roomPasscode.isNullOrBlank()) {
                    sb.append("Room Passcode: ${distribution.roomPasscode}\n")
                }
                sb.append("\n")

                if (participants.isEmpty()) {
                    sb.append("Open for members to join and pledge recitations.")
                } else {
                    val sortedMembers = participants.sortedWith(
                        compareBy<ParticipantEntity> { it.displayOrder }
                            .thenBy { it.name.lowercase() }
                    )
                    val maxNameLen = sortedMembers.maxOfOrNull { p ->
                        val guestTag = if (p.isGuestEntry) " (Guest)" else ""
                        (p.name.trim() + guestTag).length
                    } ?: 10
                    val targetColWidth = (maxNameLen + 4).coerceAtLeast(14)

                    sortedMembers.forEach { p ->
                        val guestTag = if (p.isGuestEntry) " (Guest)" else ""
                        val doneMark = if (p.isCompleted) {
                            " ✓"
                        } else if (p.completedCount > 0) {
                            " (${p.completedCount}/${p.allocatedCount})"
                        } else {
                            ""
                        }
                        val rawLabel = "${p.name.trim()}$guestTag:"
                        val paddedLabel = rawLabel.padEnd(targetColWidth, ' ')
                        sb.append("$paddedLabel${p.allocatedCount}$doneMark\n")
                    }
                }
                return sb.toString().trimEnd()
            }

            // Monthly Rotating KHATM — simple header + Name-first ascending Para table
            val info = HijriDateUtils.getMonthInfo(targetYear, targetMonth)
            sb.append("${distribution.name} — ${info.gregorianFullText}\n")
            if (distribution.isOnline && !distribution.roomPasscode.isNullOrBlank()) {
                sb.append("Room Passcode: ${distribution.roomPasscode}\n")
            }
            sb.append("\n")

            if (assignments.isEmpty()) {
                sb.append("Open for members to join and claim monthly Paras.")
                return sb.toString().trimEnd()
            }

            val completionByParticipantId = participants.associate {
                it.id to it.isCompletedForMonth(targetYear, targetMonth)
            }

            val sortedByParasAscending = assignments.sortedWith(RotationEngine.paraFirstComparator)

            val maxNameLen = sortedByParasAscending.maxOfOrNull { it.participantName.trim().length } ?: 10
            val targetColWidth = (maxNameLen + 4).coerceAtLeast(14)

            sortedByParasAscending.forEach { assignment ->
                val isDone = completionByParticipantId[assignment.participantId] == true
                val doneMark = if (isDone) " ✓" else ""
                sb.append(
                    assignment.formatAlignedLine(
                        targetNameColumnWidth = targetColWidth,
                        extraSuffix = doneMark
                    )
                )
                sb.append("\n")
            }

            return sb.toString().trimEnd()
        }
    }
}
