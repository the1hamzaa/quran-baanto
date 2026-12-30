package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FreezeShieldAdResult
import com.example.data.StreakRepository
import com.example.data.db.AppDatabase
import com.example.data.db.DailyLogEntity
import com.example.data.db.PlanType
import com.example.data.db.ReadingPlanEntity
import com.example.data.db.StreakCircleEntity
import com.example.data.db.StreakCircleMemberEntity
import com.example.data.db.StreakEntity
import com.example.data.preferences.UserPreferencesDataStore
import com.example.util.ServerSupportAdManager
import android.widget.Toast
import com.example.data.firebase.CircleCloudSync
import com.example.data.firebase.FirebaseConnectionStatus
import com.example.data.firebase.FirebaseCoreManager
import com.example.util.KhatmNotificationHelper
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class StreakViewModel(application: Application) : AndroidViewModel(application) {

    private val preferencesDataStore = UserPreferencesDataStore.getInstance(application.applicationContext)
    val userProfileName: StateFlow<String> = preferencesDataStore.userSettingsFlow
        .map { it.userProfileName }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")

    private val streakDao = AppDatabase.getDatabase(application).streakDao()
    val streakRepository = StreakRepository(streakDao)

    val streakState: StateFlow<StreakEntity?> = streakRepository.streakFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val activePlansState: StateFlow<List<ReadingPlanEntity>> = streakRepository.activePlansFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlansState: StateFlow<List<ReadingPlanEntity>> = streakRepository.allPlansFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val streakCirclesState: StateFlow<List<StreakCircleEntity>> = streakRepository.streakCirclesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCircleMembersState: StateFlow<List<StreakCircleMemberEntity>> = streakRepository.allCircleMembersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentLogsState: StateFlow<List<DailyLogEntity>> = streakRepository.recentDailyLogsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** Today's date. Moves on by itself at midnight and when the app comes back to the front. */
    private val todayKey = MutableStateFlow(streakRepository.getTodayKey())

    val todayLog: StateFlow<DailyLogEntity?> = todayKey
        .flatMapLatest { key -> streakDao.getDailyLog(key) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Where the streak stands today (e.g. a freeze can save it). */
    val streakStatus: StateFlow<com.example.domain.StreakRules.Status> = combine(streakRepository.streakFlow, todayKey) { s, _ ->
        streakRepository.streakStatus(s)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), com.example.domain.StreakRules.Status.None)

    init {
        // Joining or creating an online room or circle: tell it which phone to notify, a few seconds later
        // (once the room exists on the server). ProfileSync sends nothing when the set hasn't changed.
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val db = com.example.data.db.AppDatabase.getDatabase(getApplication())
            combine(db.distributionDao().getAllDistributions(), db.streakDao().getAllCircles()) { rooms, circles ->
                rooms.filter { it.isOnline && !it.roomPasscode.isNullOrBlank() }.map { it.roomPasscode!!.trim().uppercase() }.toSet() to
                    circles.filter { it.isOnline }.map { it.roomPasscode.trim().uppercase() }.toSet()
            }
                .distinctUntilChanged()
                .collect {
                    kotlinx.coroutines.delay(5_000)
                    runCatching { com.example.data.firebase.ProfileSync.publish(getApplication()) }
                }
        }
    }

    /** Call when the app comes back to the front: picks up a new day and re-checks the streak. */
    fun onAppResumed() {
        todayKey.value = streakRepository.getTodayKey()
        viewModelScope.launch {
            streakRepository.evaluateStreakRollover()
            // Your profile card in your rooms and circles (only sends when something changed, or hourly).
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { com.example.data.firebase.ProfileSync.publish(getApplication()) }
            }
        }
        com.example.util.StreakReminder.schedule(getApplication())
    }

    fun useStreakFreeze() {
        viewModelScope.launch { streakRepository.useStreakFreeze() }
    }

    fun letStreakReset() {
        viewModelScope.launch { streakRepository.letStreakReset() }
    }

    private val _adWatchStatus = MutableStateFlow<String?>(null)
    val adWatchStatus: StateFlow<String?> = _adWatchStatus.asStateFlow()

    init {
        viewModelScope.launch {
            streakRepository.evaluateStreakRollover()
        }
        // The app can stay open past midnight: notice the new day.
        viewModelScope.launch {
            while (true) {
                kotlinx.coroutines.delay(60_000)
                val now = streakRepository.getTodayKey()
                if (now != todayKey.value) {
                    todayKey.value = now
                    streakRepository.evaluateStreakRollover()
                }
            }
        }
        FirebaseCoreManager.initialize(application)

        // Whenever the cloud becomes reachable: push anything that changed while offline.
        viewModelScope.launch {
            FirebaseCoreManager.connectionStatus.collect { status ->
                if (status == FirebaseConnectionStatus.READY) streakRepository.syncAllCirclesToCloud()
            }
        }

        // Live updates for every online circle on this device (one listener per circle).
        viewModelScope.launch {
            combine(
                streakRepository.streakCirclesFlow.map { circles ->
                    circles.filter { it.isOnline && CircleCloudSync.isSecureCode(it.roomPasscode) }
                        .map { it.id to it.roomPasscode }
                        .toSet()
                },
                FirebaseCoreManager.connectionStatus.map { it == FirebaseConnectionStatus.READY }
            ) { keys, ready -> if (ready) keys else emptySet() }
                .distinctUntilChanged()
                .flatMapLatest { keys ->
                    if (keys.isEmpty()) emptyFlow() else merge(
                        *keys.map { (id, code) -> CircleCloudSync.observe(code).map { id to it } }.toTypedArray()
                    )
                }
                .collect { (circleId, snapshot) ->
                    val nudgedBy = streakRepository.applyCircleSnapshot(circleId, snapshot)
                    if (nudgedBy != null) {
                        val shown = KhatmNotificationHelper.sendCircleNudgeNotification(
                            getApplication(), circleId, snapshot.name, nudgedBy
                        )
                        // Notifications turned off: still let them know while the app is open.
                        if (!shown) {
                            com.example.ui.components.AppNotes.show("$nudgedBy nudged you in \"${snapshot.name}\". Time to read today's pages!", long = true)
                        }
                    }
                }
        }
    }

    fun optInToStreak(dailyTargetAyahs: Int = 10) {
        viewModelScope.launch {
            streakRepository.optInToStreak(dailyTargetAyahs)
        }
    }

    fun dismissStreakOnboarding() {
        viewModelScope.launch {
            streakRepository.dismissStreakOnboarding()
        }
    }

    fun reopenStreakOnboarding() {
        viewModelScope.launch {
            streakRepository.reopenStreakOnboarding()
        }
    }

    fun recordAyahRecitation(
        ayahsCount: Int = 1,
        surahNumber: Int,
        ayahNumber: Int,
        paraNumber: Int,
        surahName: String,
        explicitPageNumber: Int? = null
    ) {
        viewModelScope.launch {
            streakRepository.recordAyahRecitation(
                ayahsIncrement = ayahsCount,
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
                paraNumber = paraNumber,
                surahName = surahName,
                explicitPageNumber = explicitPageNumber
            )
        }
    }

    fun watchRewardedAdForFreeze(
        activity: Activity?,
        onSuccess: (FreezeShieldAdResult) -> Unit,
        onAdNotReady: () -> Unit
    ) {
        val currentStreak = streakState.value ?: return

        if (!streakRepository.canUseFreezeShieldCooldown(currentStreak.lastFreezeShieldUsedDate)) {
            val remaining = streakRepository.getDaysUntilNextFreezeShieldAvailable(currentStreak.lastFreezeShieldUsedDate)
            onSuccess(FreezeShieldAdResult.CooldownActive(remaining))
            return
        }

        if (activity == null) {
            _adWatchStatus.value = "Couldn't open the ad. Please try again."
            onAdNotReady()
            return
        }

        _adWatchStatus.value = "Loading ad..."
        viewModelScope.launch {
        // Give an ad up to 8 seconds to load before treating it as unavailable.
        if (!ServerSupportAdManager.hasCachedAd()) {
            ServerSupportAdManager.preloadAd(activity)
            var waited = 0L
            while (!ServerSupportAdManager.hasCachedAd() && waited < 8_000L) {
                kotlinx.coroutines.delay(250L)
                waited += 250L
            }
        }
        ServerSupportAdManager.showRewardedAd(
            activity = activity,
            onUserEarnedReward = { rewardEarned: Boolean ->
                if (rewardEarned) {
                    viewModelScope.launch {
                        val result = streakRepository.recordAdWatchedForFreezeShield()
                        _adWatchStatus.value = when (result) {
                            is FreezeShieldAdResult.Progress -> "Thank you! ${result.adsNeeded - result.adsWatched} more ${if (result.adsNeeded - result.adsWatched == 1) "ad" else "ads"} to earn a freeze."
                            is FreezeShieldAdResult.ShieldEarned -> "Freeze earned. Your streak is protected if you miss a day."
                            is FreezeShieldAdResult.CooldownActive -> "A freeze was used recently. You can get another in ${result.daysRemaining} days."
                            is FreezeShieldAdResult.FreeFreezeUsedThisMonth -> "No ad available right now. Please try again later."
                        }
                        onSuccess(result)
                    }
                } else {
                    _adWatchStatus.value = "Ad skipped or closed before completion."
                }
            },
            onAdDismissed = {},
            onNoAdAvailable = {
                // No ad to show: one free freeze a month, not one every time.
                viewModelScope.launch {
                    val result = streakRepository.claimFreeMonthlyFreeze()
                    _adWatchStatus.value = when (result) {
                        is FreezeShieldAdResult.ShieldEarned -> "No ad available, so here's your free freeze for this month."
                        is FreezeShieldAdResult.FreeFreezeUsedThisMonth -> "No ad available right now, and this month's free freeze is used. Please try again later."
                        is FreezeShieldAdResult.CooldownActive -> "A freeze was used recently. You can get another in ${result.daysRemaining} days."
                        is FreezeShieldAdResult.Progress -> null
                    }
                    if (result is FreezeShieldAdResult.FreeFreezeUsedThisMonth) onAdNotReady() else onSuccess(result)
                }
            }
        )
        }
    }

    fun clearAdStatus() {
        _adWatchStatus.value = null
    }

    fun createFinishQuranPlan(
        durationDays: Int,
        startPage: Int = 1,
        dailyReminderEnabled: Boolean = true,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            streakRepository.createFinishQuranPlan(durationDays, startPage, dailyReminderEnabled)
            onCreated()
        }
    }

    fun createMemorizePlan(
        title: String,
        surahNumber: Int?,
        versesPerDay: Int,
        totalVerses: Int,
        dailyReminderEnabled: Boolean = true,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            streakRepository.createMemorizePlan(title, surahNumber, versesPerDay, totalVerses, dailyReminderEnabled)
            onCreated()
        }
    }

    fun createWeeklyPlan(
        title: String,
        surahNumber: Int?,
        dayOfWeek: Int,
        totalWeeks: Int = 52,
        dailyReminderEnabled: Boolean = true,
        onCreated: () -> Unit = {}
    ) {
        viewModelScope.launch {
            streakRepository.createWeeklyPlan(title, surahNumber, dayOfWeek, totalWeeks, dailyReminderEnabled)
            onCreated()
        }
    }

    // --- Plans (4.2) ---

    /** Pages read each day, for the calendar, the week and plan schedules. */
    val pagesByDate: StateFlow<Map<java.time.LocalDate, Int>> = streakRepository.allLogsFlow
        .map { logs -> logs.mapNotNull { l -> runCatching { java.time.LocalDate.parse(l.dateKey) to l.pagesReadCount }.getOrNull() }.toMap() }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), emptyMap())

    /** Every day's log (freeze days included), for the calendar. */
    val allLogs: StateFlow<List<DailyLogEntity>> = streakRepository.allLogsFlow
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5000), emptyList())

    fun createPlan(spec: com.example.domain.PlanSpec, onCreated: (Long) -> Unit = {}) {
        viewModelScope.launch {
            val id = streakRepository.createPlan(spec)
            com.example.util.PlanReminders.reschedule(getApplication())
            onCreated(id)
        }
    }

    fun memoriseCheckIn(planId: Long, learned: Boolean) {
        viewModelScope.launch { streakRepository.memoriseCheckIn(planId, learned) }
    }

    fun recordTest(planId: Long, solid: Set<Int>, shaky: Set<Int>) {
        viewModelScope.launch { streakRepository.recordTest(planId, solid, shaky) }
    }

    fun markRepeatRead(planId: Long) {
        viewModelScope.launch { streakRepository.markRepeatRead(planId) }
    }

    fun applyCatchUp(planId: Long, mode: com.example.domain.PlanEngine.CatchUp, makeDefault: Boolean, deficit: Int) {
        viewModelScope.launch { streakRepository.applyCatchUp(planId, mode, makeDefault, deficit) }
    }

    fun updatePlanReminders(planId: Long, daily: Boolean, minutes: Int, night: Boolean) {
        viewModelScope.launch {
            streakRepository.updatePlanReminders(planId, daily, minutes, night)
            com.example.util.PlanReminders.reschedule(getApplication())
        }
    }

    fun markPlanTodayDone(planId: Long) {
        viewModelScope.launch {
            streakRepository.markPlanTodayDone(planId)
        }
    }

    fun deletePlan(planId: Long) {
        viewModelScope.launch {
            streakRepository.deletePlan(planId)
        }
    }

    fun createDailyAyahPlan(title: String, dailyGoal: Int, durationDays: Int) {
        viewModelScope.launch {
            streakRepository.createReadingPlan(
                title = title,
                planType = PlanType.DAILY_AYAH_GOAL,
                dailyTargetAyahs = dailyGoal,
                totalDays = durationDays
            )
        }
    }

    fun createParaRangePlan(title: String, startPara: Int, endPara: Int, durationDays: Int) {
        val parasCsv = (startPara..endPara).joinToString(",")
        viewModelScope.launch {
            streakRepository.createReadingPlan(
                title = title,
                planType = PlanType.PARA_RANGE_TARGET,
                dailyTargetAyahs = 10,
                totalDays = durationDays,
                targetParasCsv = parasCsv
            )
        }
    }

    fun generateCirclePasscode(name: String): String =
        streakRepository.generateCirclePasscode(name)

    fun createStreakCircle(
        name: String,
        creatorName: String,
        colorIndex: Int = 0,
        customPasscode: String? = null,
        dailyPages: Int = 1,
        onCreated: (StreakCircleEntity) -> Unit
    ) {
        viewModelScope.launch {
            val circleId = streakRepository.createStreakCircle(name, creatorName, colorIndex, customPasscode, dailyPages)
            val circle = streakDao.getCircleByIdDirect(circleId)
            if (circle != null) {
                onCreated(circle)
            }
        }
    }

    /** Creator changes the circle's daily page goal. */
    fun setCircleDailyPages(circleId: Long, dailyPages: Int) {
        viewModelScope.launch {
            val ok = streakRepository.setCircleDailyPages(circleId, dailyPages)
            if (!ok) {
                com.example.ui.components.AppNotes.show("Saved on this phone. It'll reach the circle when you're back online.")
            }
        }
    }

    fun joinStreakCircle(
        passcode: String,
        memberName: String,
        onResult: (success: Boolean, circleId: Long?, message: String) -> Unit
    ) {
        viewModelScope.launch {
            val circleId = streakRepository.joinStreakCircle(passcode, memberName)
            if (circleId != null) {
                val circle = streakDao.getCircleByIdDirect(circleId)
                onResult(true, circleId, "Successfully joined '${circle?.name ?: "Circle"}'!")
            } else {
                onResult(false, null, "Couldn't find circle '$passcode'. Check the code and your internet connection.")
            }
        }
    }

    fun setUserProfileName(name: String) {
        viewModelScope.launch { preferencesDataStore.setUserProfileName(name.trim()) }
    }

    fun nudgeCircleMember(memberId: Long) {
        viewModelScope.launch {
            val sent = streakRepository.nudgeCircleMember(memberId)
            com.example.ui.components.AppNotes.show(if (sent) "Nudge sent" else "Couldn't send the nudge. They may have been nudged in the last hour, or you're offline.")
        }
    }

    fun deleteCircle(circleId: Long) {
        viewModelScope.launch {
            streakRepository.deleteCircle(circleId)
        }
    }

    fun formatShareCircle(circle: StreakCircleEntity, onFormatted: (String) -> Unit) {
        viewModelScope.launch {
            val members = streakRepository.getMembersForCircle(circle.id).firstOrNull().orEmpty()
            val text = streakRepository.formatStreakCircleShareText(circle, members)
            onFormatted(text)
        }
    }

    fun getCircleMembers(circleId: Long): Flow<List<StreakCircleMemberEntity>> {
        return streakRepository.getMembersForCircle(circleId)
    }
}
