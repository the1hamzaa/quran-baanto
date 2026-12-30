package com.example.data

import com.example.data.db.DailyLogEntity
import com.example.data.db.PlanType
import com.example.data.db.ReadingPlanEntity
import com.example.data.db.StreakCircleEntity
import com.example.data.db.StreakCircleMemberEntity
import com.example.data.db.StreakDao
import com.example.data.db.StreakEntity
import com.example.data.firebase.CircleCloudSync
import com.example.data.firebase.CircleSnapshot
import com.example.data.quran.QuranPageMapper
import com.example.domain.StreakRules
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

sealed interface FreezeShieldAdResult {
    data class Progress(val adsWatched: Int, val adsNeeded: Int = 3) : FreezeShieldAdResult
    data object ShieldEarned : FreezeShieldAdResult
    data class CooldownActive(val daysRemaining: Long) : FreezeShieldAdResult
    /** No ad could be shown and this month's free freeze was already given. */
    data object FreeFreezeUsedThisMonth : FreezeShieldAdResult
}

class StreakRepository(
    private val dao: StreakDao,
    /** Today's date. Tests pass a fixed clock; the app uses the phone's date. */
    private val clock: () -> LocalDate = { LocalDate.now() }
) {

    val streakFlow: Flow<StreakEntity?> = dao.getStreak()
    val activePlansFlow: Flow<List<ReadingPlanEntity>> = dao.getActivePlans()
    val allPlansFlow: Flow<List<ReadingPlanEntity>> = dao.getAllPlans()
    val streakCirclesFlow: Flow<List<StreakCircleEntity>> = dao.getAllCircles()
    val allCircleMembersFlow: Flow<List<StreakCircleMemberEntity>> = dao.getAllCircleMembers()
    val recentDailyLogsFlow: Flow<List<DailyLogEntity>> = dao.getRecentLogs(30)

    fun getTodayKey(): String = clock().toString()
    fun getYesterdayKey(): String = clock().minusDays(1).toString()

    /** Where the streak stands today. */
    fun streakStatus(streak: StreakEntity?): StreakRules.Status = if (streak == null) StreakRules.Status.None else
        StreakRules.status(
            lastCompletedDate = streak.lastCompletedDate,
            currentDays = streak.currentStreakDays,
            freezes = streak.availableFreezeShields,
            lastFreezeUsed = streak.lastFreezeShieldUsedDate,
            today = clock()
        )

    /**
     * Uses a streak freeze to cover yesterday, so the streak carries on. Only works when
     * yesterday was missed and a freeze is ready. Returns true if the freeze was used.
     */
    suspend fun useStreakFreeze(): Boolean {
        val streak = getOrCreateStreak()
        val status = streakStatus(streak) as? StreakRules.Status.FreezeCanSave ?: return false
        val missed = status.missedDay.toString()
        dao.insertOrUpdateStreak(
            streak.copy(
                availableFreezeShields = (streak.availableFreezeShields - 1).coerceAtLeast(0),
                lastFreezeShieldUsedDate = missed,
                lastCompletedDate = missed,
                consecutiveMissedDays = 0
            )
        )
        val log = dao.getDailyLogDirect(missed)
        dao.insertOrUpdateDailyLog(
            (log ?: DailyLogEntity(dateKey = missed)).copy(
                hasMetGoal = true,
                freezeShieldUsed = true,
                completedTimestamp = System.currentTimeMillis()
            )
        )
        return true
    }

    /** The user chose not to use their freeze: the streak starts again. */
    suspend fun letStreakReset() {
        val streak = getOrCreateStreak()
        if (streakStatus(streak) is StreakRules.Status.FreezeCanSave) {
            dao.insertOrUpdateStreak(streak.copy(currentStreakDays = 0, consecutiveMissedDays = 2))
        }
    }

    suspend fun getOrCreateStreak(): StreakEntity {
        val existing = dao.getStreakDirect()
        if (existing != null) return existing
        val defaultStreak = StreakEntity(id = 1L)
        dao.insertOrUpdateStreak(defaultStreak)
        return defaultStreak
    }

    /**
     * Opts the user into the daily streak and habit journey.
     * Starts with today's daily log initialized.
     */
    suspend fun optInToStreak(dailyTargetAyahs: Int = 10): StreakEntity {
        val current = getOrCreateStreak()
        val today = getTodayKey()
        val updated = current.copy(
            isOptedIn = true,
            hasDismissedStreakOnboarding = true,
            consecutiveMissedDays = 0
        )
        dao.insertOrUpdateStreak(updated)

        val todayLog = dao.getDailyLogDirect(today)
        if (todayLog == null) {
            dao.insertOrUpdateDailyLog(
                DailyLogEntity(
                    dateKey = today,
                    ayahsReadCount = 0,
                    targetAyahsCount = dailyTargetAyahs,
                    pagesReadCount = 0,
                    targetPagesCount = 10
                )
            )
        }
        return updated
    }

    suspend fun dismissStreakOnboarding() {
        val current = getOrCreateStreak()
        dao.insertOrUpdateStreak(
            current.copy(
                isOptedIn = false,
                hasDismissedStreakOnboarding = true
            )
        )
    }

    suspend fun reopenStreakOnboarding() {
        val current = getOrCreateStreak()
        if (!current.isOptedIn && current.hasDismissedStreakOnboarding) {
            dao.insertOrUpdateStreak(current.copy(hasDismissedStreakOnboarding = false))
        }
    }

    /**
     * Evaluates daily streak continuity, rollover, and daily reset of circle members' today status.
     */
    suspend fun evaluateStreakRollover(): StreakEntity {
        val streak = getOrCreateStreak()
        val todayKey = getTodayKey()

        // Reset circle member daily counters if their lastCompletedDate is not today
        val allCircles = dao.getAllCircles().firstOrNull().orEmpty()
        for (circle in allCircles) {
            val members = dao.getMembersForCircleDirect(circle.id)
            for (member in members) {
                if (member.lastCompletedDate != todayKey && (member.hasCompletedToday || member.pagesReadToday > 0)) {
                    dao.updateMember(
                        member.copy(
                            hasCompletedToday = false,
                            pagesReadToday = 0
                        )
                    )
                }
            }
        }

        if (!streak.isOptedIn) return streak
        // A missed day ends the streak, unless a freeze can still save it (the app asks first).
        return when (val status = streakStatus(streak)) {
            is StreakRules.Status.Broken -> {
                val reset = streak.copy(currentStreakDays = 0, consecutiveMissedDays = 2)
                dao.insertOrUpdateStreak(reset)
                reset
            }
            is StreakRules.Status.FreezeCanSave -> streak.copy(consecutiveMissedDays = 1).also {
                if (streak.consecutiveMissedDays != 1) dao.insertOrUpdateStreak(it)
            }
            else -> streak
        }
    }

    fun canUseFreezeShieldCooldown(lastUsedDateStr: String): Boolean {
        if (lastUsedDateStr.isBlank()) return true
        val lastUsed = try {
            LocalDate.parse(lastUsedDateStr)
        } catch (_: Exception) {
            return true
        }
        val daysSinceLastUse = ChronoUnit.DAYS.between(lastUsed, clock())
        return daysSinceLastUse >= 7
    }

    fun getDaysUntilNextFreezeShieldAvailable(lastUsedDateStr: String): Long {
        if (lastUsedDateStr.isBlank()) return 0
        val lastUsed = try {
            LocalDate.parse(lastUsedDateStr)
        } catch (_: Exception) {
            return 0
        }
        val daysSinceLastUse = ChronoUnit.DAYS.between(lastUsed, clock())
        return (7 - daysSinceLastUse).coerceAtLeast(0)
    }

    suspend fun recordAdWatchedForFreezeShield(): FreezeShieldAdResult {
        val streak = getOrCreateStreak()
        val cooldownDays = getDaysUntilNextFreezeShieldAvailable(streak.lastFreezeShieldUsedDate)
        if (cooldownDays > 0) {
            return FreezeShieldAdResult.CooldownActive(cooldownDays)
        }

        if (streak.availableFreezeShields >= 1) {
            return FreezeShieldAdResult.ShieldEarned
        }

        val nextCount = streak.pendingAdViewsForNextShield + 1
        return if (nextCount >= 3) {
            val updated = streak.copy(
                availableFreezeShields = 1,
                pendingAdViewsForNextShield = 0
            )
            dao.insertOrUpdateStreak(updated)
            FreezeShieldAdResult.ShieldEarned
        } else {
            val updated = streak.copy(pendingAdViewsForNextShield = nextCount)
            dao.insertOrUpdateStreak(updated)
            FreezeShieldAdResult.Progress(adsWatched = nextCount, adsNeeded = 3)
        }
    }

    /**
     * When no ad can be shown, the user still gets one free freeze a month (instead of a free
     * freeze every time ads are unavailable).
     */
    suspend fun claimFreeMonthlyFreeze(today: LocalDate = clock()): FreezeShieldAdResult {
        val streak = getOrCreateStreak()
        val cooldownDays = getDaysUntilNextFreezeShieldAvailable(streak.lastFreezeShieldUsedDate)
        if (cooldownDays > 0) return FreezeShieldAdResult.CooldownActive(cooldownDays)
        if (streak.availableFreezeShields >= 1) return FreezeShieldAdResult.ShieldEarned
        val thisMonth = "%04d-%02d".format(today.year, today.monthValue)
        if (streak.lastFreeFreezeMonth == thisMonth) return FreezeShieldAdResult.FreeFreezeUsedThisMonth
        dao.insertOrUpdateStreak(
            streak.copy(
                availableFreezeShields = 1,
                pendingAdViewsForNextShield = 0,
                lastFreeFreezeMonth = thisMonth
            )
        )
        return FreezeShieldAdResult.ShieldEarned
    }

    /**
     * Automatically called from QuranReaderScreen as the user recites Ayahs & reads pages.
     * Accurately tracks distinct Madinah Mushaf pages read today, distinct Ayahs read today,
     * persists last bookmark position, and syncs live across Home, Streak, Plans, and Circles.
     */
    suspend fun recordAyahRecitation(
        ayahsIncrement: Int = 1,
        surahNumber: Int,
        ayahNumber: Int,
        paraNumber: Int,
        surahName: String,
        explicitPageNumber: Int? = null
    ): Boolean {
        val today = getTodayKey()
        // Reading after missing one day, with a freeze ready: the freeze saves the streak.
        if (streakStatus(getOrCreateStreak()) is StreakRules.Status.FreezeCanSave) useStreakFreeze()
        val streak = getOrCreateStreak()
        val pageNumber = (explicitPageNumber ?: QuranPageMapper.getPageForAyah(surahNumber, ayahNumber, paraNumber))
            .coerceIn(1, 604)

        // Persist last read position on streak
        val updatedStreakPosition = streak.copy(
            lastReadSurah = surahNumber,
            lastReadAyah = ayahNumber,
            lastReadPara = paraNumber,
            lastReadSurahName = surahName,
            lastReadTimestamp = System.currentTimeMillis()
        )
        dao.insertOrUpdateStreak(updatedStreakPosition)

        val currentLog = dao.getDailyLogDirect(today) ?: DailyLogEntity(
            dateKey = today,
            ayahsReadCount = 0,
            targetAyahsCount = 10,
            pagesReadCount = 0,
            targetPagesCount = 10
        )

        // Distinct Mushaf pages visited today
        val existingPages = currentLog.readPagesCsv
            .split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .toCollection(LinkedHashSet())
        val isNewPageToday = existingPages.add(pageNumber)
        val newPagesCount = existingPages.size
        val newPagesCsv = existingPages.joinToString(",")

        // Distinct Ayahs read today so scrolling back and forth doesn't artificially inflate counts
        val ayahKey = "$surahNumber:$ayahNumber"
        val existingAyahKeys = currentLog.readAyahKeysCsv
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toCollection(LinkedHashSet())
        val isNewAyahToday = existingAyahKeys.add(ayahKey)
        val newAyahCount = if (isNewAyahToday) {
            maxOf(currentLog.ayahsReadCount + ayahsIncrement, existingAyahKeys.size)
        } else {
            currentLog.ayahsReadCount
        }
        // Keep stored ayah keys bounded cleanly
        val newAyahKeysCsv = existingAyahKeys.toList().takeLast(300).joinToString(",")

        val wasAlreadyMet = currentLog.hasMetGoal
        // Completing at least 1 Mushaf page today counts as completing today's streak!
        val isNowMet = newPagesCount >= 1 || newAyahCount >= currentLog.targetAyahsCount

        val updatedLog = currentLog.copy(
            ayahsReadCount = newAyahCount,
            pagesReadCount = newPagesCount,
            readPagesCsv = newPagesCsv,
            readAyahKeysCsv = newAyahKeysCsv,
            hasMetGoal = isNowMet || wasAlreadyMet,
            completedTimestamp = if (!wasAlreadyMet && isNowMet) System.currentTimeMillis() else currentLog.completedTimestamp
        )
        dao.insertOrUpdateDailyLog(updatedLog)

        var justAchievedGoal = false
        var effectiveStreakDays = streak.currentStreakDays
        val hasExplicitlyDeclinedStreak = !streak.isOptedIn && streak.hasDismissedStreakOnboarding

        if (!wasAlreadyMet && isNowMet && !hasExplicitlyDeclinedStreak) {
            justAchievedGoal = true
            val nextStreak = StreakRules.daysAfterReading(streak.lastCompletedDate, streak.currentStreakDays, clock())
            effectiveStreakDays = nextStreak
            val maxStreak = nextStreak.coerceAtLeast(streak.longestStreakDays)
            val updatedStreak = updatedStreakPosition.copy(
                isOptedIn = true,
                hasDismissedStreakOnboarding = true,
                currentStreakDays = nextStreak,
                longestStreakDays = maxStreak,
                lastCompletedDate = today,
                consecutiveMissedDays = 0
            )
            dao.insertOrUpdateStreak(updatedStreak)
        }

        // Plans follow the work (4.2): pages count toward page plans; a repeat surah counts once
        // its pages have all been read today. Memorising moves only by its own check-in.
        val todayPages = newPagesCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
        val activePlans = dao.getActivePlans().firstOrNull().orEmpty()
        for (plan in activePlans) {
            var updatedPlan = plan
            when (com.example.domain.PlanEngine.kind(plan)) {
                com.example.domain.PlanEngine.Kind.FINISH, com.example.domain.PlanEngine.Kind.RANGE -> {
                    val inRange = pageNumber in plan.startPage..plan.endPage || plan.planType == PlanType.FINISH_QURAN
                    if (isNewPageToday && inRange) {
                        val read = plan.totalPagesReadInPlan + 1
                        val total = com.example.domain.PlanEngine.totalUnits(plan)
                        updatedPlan = plan.copy(
                            totalPagesReadInPlan = read,
                            completedDaysCount = if (plan.lastProgressDate != today) plan.completedDaysCount + 1 else plan.completedDaysCount,
                            lastProgressDate = today,
                            isCompleted = read >= total
                        )
                    }
                }
                com.example.domain.PlanEngine.Kind.REPEAT -> {
                    val s = plan.targetSurahNumber ?: 0
                    if (s == surahNumber && !plan.doneDatesCsv.contains(today)) {
                        val info = com.example.data.quran.SurahCatalog.getSurahInfo(s)
                        val first = com.example.data.quran.QuranPageMapper.getPageForAyah(s, 1)
                        val last = com.example.data.quran.QuranPageMapper.getPageForAyah(s, info.versesCount)
                        if ((first..last).all { it in todayPages }) {
                            updatedPlan = plan.copy(doneDatesCsv = appendDate(plan.doneDatesCsv, today), lastProgressDate = today)
                        }
                    }
                }
                com.example.domain.PlanEngine.Kind.MEMORISE -> Unit
            }
            if (updatedPlan != plan) dao.updatePlan(updatedPlan)
        }

        // Sync live pagesReadToday & completion across ALL Streak Circles for the current user
        val allCircles = dao.getAllCircles().firstOrNull().orEmpty()
        val circlesToPush = mutableListOf<StreakCircleEntity>()
        for (circle in allCircles) {
            val members = dao.getMembersForCircleDirect(circle.id)
            val currentUserMember = members.firstOrNull { it.isCurrentUser } ?: members.firstOrNull { it.isHost }
            // Done for this circle once today's pages reach the circle's own daily goal.
            val wasDoneForCircle = currentUserMember != null &&
                currentUserMember.lastCompletedDate == today && currentUserMember.hasCompletedToday
            val doneForCircle = newPagesCount >= circle.dailyPages.coerceAtLeast(1)
            if (currentUserMember != null) {
                val didUpdate = currentUserMember.pagesReadToday != newPagesCount ||
                    currentUserMember.hasCompletedToday != doneForCircle ||
                    currentUserMember.lastCompletedDate != today ||
                    currentUserMember.currentStreakDays != effectiveStreakDays

                if (didUpdate) {
                    circlesToPush.add(circle)
                    dao.updateMember(
                        currentUserMember.copy(
                            hasCompletedToday = doneForCircle,
                            pagesReadToday = newPagesCount,
                            currentStreakDays = effectiveStreakDays.coerceAtLeast(1),
                            lastCompletedDate = today,
                            isCurrentUser = true
                        )
                    )
                }
            }
            // 4.2: the circle streak grows only once everyone has read today; the last reader adds the day.
            if (currentUserMember != null && !wasDoneForCircle && doneForCircle) bumpCircleIfEveryoneRead(circle.id, today)
        }
        // Only pushes when today's pages/streak actually changed, not on every ayah.
        circlesToPush.distinctBy { it.id }.forEach { pushMyCircleEntry(it) }

        return justAchievedGoal
    }

    // --- Reading Plans ---
    suspend fun createFinishQuranPlan(
        durationDays: Int,
        startPage: Int = 1,
        dailyReminderEnabled: Boolean = true
    ): Long {
        val cleanDays = durationDays.coerceIn(7, 365)
        val dailyPages = ceil(604.0 / cleanDays).toInt().coerceAtLeast(1)
        val today = getTodayKey()
        val plan = ReadingPlanEntity(
            title = "Finish the Quran",
            planType = PlanType.FINISH_QURAN,
            dailyTargetAyahs = dailyPages * 15,
            dailyTargetPages = dailyPages,
            startPage = startPage.coerceIn(1, 604),
            totalPagesReadInPlan = 0,
            dailyReminderEnabled = dailyReminderEnabled,
            startDate = today,
            targetCompletionDate = clock().plusDays(cleanDays.toLong()).toString(),
            totalDaysCount = cleanDays,
            completedDaysCount = 0,
            isActive = true
        )
        val planId = dao.insertPlan(plan)
        // Update today's log page target to match
        val currentLog = dao.getDailyLogDirect(today)
        if (currentLog != null) {
            dao.insertOrUpdateDailyLog(currentLog.copy(targetPagesCount = dailyPages))
        }
        return planId
    }

    suspend fun createMemorizePlan(
        title: String,
        surahNumber: Int?,
        versesPerDay: Int,
        totalVerses: Int,
        dailyReminderEnabled: Boolean = true
    ): Long {
        val perDay = versesPerDay.coerceIn(1, 50)
        val totalDays = ceil(totalVerses.toDouble() / perDay).toInt().coerceAtLeast(1)
        val today = getTodayKey()
        val plan = ReadingPlanEntity(
            title = title.trim().ifBlank { "Memorize Surah" },
            planType = PlanType.MEMORIZE,
            dailyTargetAyahs = perDay,
            dailyTargetPages = 1,
            targetSurahNumber = surahNumber,
            dailyReminderEnabled = dailyReminderEnabled,
            startDate = today,
            targetCompletionDate = clock().plusDays(totalDays.toLong()).toString(),
            totalDaysCount = totalDays,
            completedDaysCount = 0,
            isActive = true
        )
        return dao.insertPlan(plan)
    }

    suspend fun createWeeklyPlan(
        title: String,
        surahNumber: Int?,
        dayOfWeek: Int, // 1=Mon .. 7=Sun
        totalWeeks: Int = 52,
        dailyReminderEnabled: Boolean = true
    ): Long {
        val cleanWeeks = totalWeeks.coerceIn(4, 104)
        val today = getTodayKey()
        val plan = ReadingPlanEntity(
            title = title.trim().ifBlank { "Weekly Recitation" },
            planType = PlanType.WEEKLY,
            dailyTargetAyahs = 10,
            dailyTargetPages = 1,
            targetSurahNumber = surahNumber,
            weeklyDayOfWeek = dayOfWeek.coerceIn(1, 7),
            dailyReminderEnabled = dailyReminderEnabled,
            startDate = today,
            targetCompletionDate = clock().plusWeeks(cleanWeeks.toLong()).toString(),
            totalDaysCount = cleanWeeks,
            completedDaysCount = 0,
            isActive = true
        )
        return dao.insertPlan(plan)
    }

    suspend fun createReadingPlan(
        title: String,
        planType: PlanType,
        dailyTargetAyahs: Int,
        totalDays: Int,
        targetParasCsv: String = "",
        targetSurahNumber: Int? = null
    ): Long {
        val today = getTodayKey()
        val plan = ReadingPlanEntity(
            title = title.trim(),
            planType = planType,
            dailyTargetAyahs = dailyTargetAyahs,
            dailyTargetPages = if (planType == PlanType.FINISH_QURAN) ceil(604.0 / totalDays.coerceAtLeast(1)).toInt() else 10,
            targetParasCsv = targetParasCsv,
            targetSurahNumber = targetSurahNumber,
            startDate = today,
            targetCompletionDate = clock().plusDays(totalDays.toLong()).toString(),
            totalDaysCount = totalDays,
            completedDaysCount = 0,
            isActive = true
        )
        val planId = dao.insertPlan(plan)
        optInToStreak(dailyTargetAyahs = dailyTargetAyahs)
        return planId
    }

    suspend fun markPlanTodayDone(planId: Long) {
        val plan = dao.getPlanByIdDirect(planId) ?: return
        val today = getTodayKey()
        if (plan.lastProgressDate == today) return
        val nextDays = plan.completedDaysCount + 1
        val isDone = nextDays >= plan.totalDaysCount
        dao.updatePlan(
            plan.copy(
                completedDaysCount = nextDays,
                lastProgressDate = today,
                isCompleted = isDone
            )
        )
    }

    suspend fun deletePlan(planId: Long) {
        dao.deletePlanById(planId)
    }

    // --- Plans (4.2) ---

    /** Adds today to a circle's streak once every member has read their pages (a missed day starts it again at 1). */
    suspend fun bumpCircleIfEveryoneRead(circleId: Long, today: String) {
        val circle = dao.getAllCircles().firstOrNull().orEmpty().firstOrNull { it.id == circleId } ?: return
        if (circle.lastEvaluatedDate == today) return
        val members = dao.getMembersForCircleDirect(circleId)
        if (members.isEmpty()) return
        val everyone = members.all { it.hasCompletedToday && it.lastCompletedDate == today }
        if (!everyone) return
        val yesterday = java.time.LocalDate.parse(today).minusDays(1).toString()
        val next = if (circle.lastEvaluatedDate == yesterday) circle.collectiveStreakDays + 1 else 1
        dao.updateCircle(circle.copy(collectiveStreakDays = next, lastEvaluatedDate = today))
        if (circle.isOnline) CircleCloudSync.bumpCollectiveStreak(circle.roomPasscode, today)
    }

    private fun appendDate(csv: String, date: String): String =
        (csv.split(',').map { it.trim() }.filter { it.isNotEmpty() } + date).takeLast(400).joinToString(",")

    /** One function for every new plan made in the wizard. */
    suspend fun createPlan(spec: com.example.domain.PlanSpec): Long {
        val today = clock()
        val off = com.example.domain.PlanEngine.maskToDays(spec.daysOffMask)
        val plan = when (spec.kind) {
            com.example.domain.PlanEngine.Kind.FINISH, com.example.domain.PlanEngine.Kind.RANGE -> {
                val total = (spec.endPage - spec.startPage + 1).coerceAtLeast(1)
                val perDay = spec.pagesPerDay ?: com.example.domain.PlanEngine.pagesFor(spec.byDate ?: today.plusDays(60), total, today, off)
                val finish = spec.byDate ?: com.example.domain.PlanEngine.finishFor(perDay, total, today, off)
                ReadingPlanEntity(
                    title = spec.title,
                    planType = if (spec.kind == com.example.domain.PlanEngine.Kind.RANGE) PlanType.PARA_RANGE_TARGET else PlanType.FINISH_QURAN,
                    dailyTargetPages = perDay,
                    dailyTargetAyahs = perDay * 15,
                    startPage = spec.startPage,
                    endPage = spec.endPage,
                    startDate = today.toString(),
                    targetCompletionDate = finish.toString(),
                    totalDaysCount = kotlin.math.ceil(total / perDay.toDouble()).toInt(),
                    daysOffMask = spec.daysOffMask,
                    catchUpMode = spec.catchUp.name,
                    dailyReminderEnabled = spec.dailyReminder,
                    reminderMinutes = spec.reminderMinutes,
                    nightReminder = spec.nightReminder
                )
            }
            com.example.domain.PlanEngine.Kind.MEMORISE -> {
                val surah = spec.surah ?: 67
                val total = com.example.data.quran.SurahCatalog.getSurahInfo(surah).versesCount
                val perDay = spec.ayahsPerDay.coerceIn(1, 50)
                ReadingPlanEntity(
                    title = spec.title,
                    planType = PlanType.MEMORIZE,
                    targetSurahNumber = surah,
                    dailyTargetAyahs = perDay,
                    dailyTargetPages = 1,
                    startDate = today.toString(),
                    targetCompletionDate = com.example.domain.PlanEngine.addWorkingDays(today, kotlin.math.ceil(total / perDay.toDouble()).toInt(), off).toString(),
                    totalDaysCount = kotlin.math.ceil(total / perDay.toDouble()).toInt(),
                    daysOffMask = spec.daysOffMask,
                    catchUpMode = com.example.domain.PlanEngine.CatchUp.MOVE_DATE.name,
                    dailyReminderEnabled = spec.dailyReminder,
                    reminderMinutes = spec.reminderMinutes,
                    nightReminder = spec.nightReminder
                )
            }
            com.example.domain.PlanEngine.Kind.REPEAT -> {
                val days = com.example.domain.PlanEngine.maskToDays(spec.repeatDaysMask).ifEmpty { setOf(java.time.DayOfWeek.FRIDAY) }
                ReadingPlanEntity(
                    title = spec.title,
                    planType = PlanType.WEEKLY,
                    targetSurahNumber = spec.surah ?: 18,
                    weeklyDayOfWeek = days.minOf { it.value },
                    repeatDaysMask = com.example.domain.PlanEngine.daysToMask(days),
                    dailyTargetPages = 1,
                    dailyTargetAyahs = 10,
                    startDate = today.toString(),
                    targetCompletionDate = today.plusYears(1).toString(),
                    totalDaysCount = 52,
                    catchUpMode = spec.catchUp.name,
                    dailyReminderEnabled = spec.dailyReminder,
                    reminderMinutes = spec.reminderMinutes,
                    nightReminder = spec.nightReminder
                )
            }
        }
        val id = dao.insertPlan(plan)
        if (plan.planType == PlanType.FINISH_QURAN) {
            dao.getDailyLogDirect(getTodayKey())?.let { dao.insertOrUpdateDailyLog(it.copy(targetPagesCount = plan.dailyTargetPages)) }
        }
        optInToStreakIfNeeded()
        return id
    }

    private suspend fun optInToStreakIfNeeded() {
        val s = dao.getStreakDirect() ?: StreakEntity()
        if (!s.isOptedIn) dao.insertOrUpdateStreak(s.copy(isOptedIn = true, hasDismissedStreakOnboarding = true))
    }

    /** Memorise check-in: "I've memorised it" (learned) or "Need another day". Once a day; can be changed the same day. */
    suspend fun memoriseCheckIn(planId: Long, learned: Boolean) {
        val plan = dao.getPlanByIdDirect(planId) ?: return
        val today = getTodayKey()
        val total = com.example.domain.PlanEngine.totalUnits(plan)
        val perDay = plan.dailyTargetAyahs.coerceAtLeast(1)
        // Undo today's earlier answer first, so changing your mind doesn't count twice.
        val base = if (plan.lastCheckInDate == today && plan.lastCheckInLearned) (plan.memorisedAyahs - perDay).coerceAtLeast(0) else plan.memorisedAyahs
        val now = if (learned) (base + perDay).coerceAtMost(total) else base
        dao.updatePlan(
            plan.copy(
                memorisedAyahs = now,
                lastCheckInDate = today,
                lastCheckInLearned = learned,
                lastProgressDate = today,
                completedDaysCount = if (plan.lastCheckInDate != today) plan.completedDaysCount + 1 else plan.completedDaysCount,
                isCompleted = now >= total
            )
        )
    }

    /** Test myself: shaky ayahs come back in revision; solid ones leave the list. */
    suspend fun recordTest(planId: Long, solid: Set<Int>, shaky: Set<Int>) {
        val plan = dao.getPlanByIdDirect(planId) ?: return
        val current = plan.shakyAyahsCsv.split(',').mapNotNull { it.trim().toIntOrNull() }.toMutableSet()
        current.removeAll(solid)
        current.addAll(shaky)
        dao.updatePlan(plan.copy(shakyAyahsCsv = current.sorted().joinToString(",")))
    }

    /** A repeat plan read without the reader noticing (from a printed mushaf, say). */
    suspend fun markRepeatRead(planId: Long) {
        val plan = dao.getPlanByIdDirect(planId) ?: return
        dao.updatePlan(plan.copy(doneDatesCsv = appendDate(plan.doneDatesCsv, getTodayKey()), lastProgressDate = getTodayKey()))
    }

    /**
     * After a missed day: keep the default, change it, or move the end date this once
     * (the missed work is let go and the finish moves back).
     */
    suspend fun applyCatchUp(planId: Long, mode: com.example.domain.PlanEngine.CatchUp, makeDefault: Boolean, deficit: Int) {
        val plan = dao.getPlanByIdDirect(planId) ?: return
        var p = plan
        if (mode == com.example.domain.PlanEngine.CatchUp.MOVE_DATE && deficit > 0) {
            p = p.copy(skippedUnits = p.skippedUnits + deficit)
            if (com.example.domain.PlanEngine.kind(p) != com.example.domain.PlanEngine.Kind.REPEAT) {
                val finish = runCatching { java.time.LocalDate.parse(p.targetCompletionDate) }.getOrNull()
                val perDay = com.example.domain.PlanEngine.perDay(p)
                val extraDays = kotlin.math.ceil(deficit / perDay.toDouble()).toInt()
                if (finish != null) p = p.copy(targetCompletionDate = finish.plusDays(extraDays.toLong()).toString())
            }
        }
        if (makeDefault) p = p.copy(catchUpMode = mode.name)
        if (p != plan) dao.updatePlan(p)
    }

    suspend fun updatePlanReminders(planId: Long, daily: Boolean, minutes: Int, night: Boolean) {
        val plan = dao.getPlanByIdDirect(planId) ?: return
        dao.updatePlan(plan.copy(dailyReminderEnabled = daily, reminderMinutes = minutes, nightReminder = night))
    }

    val allLogsFlow: Flow<List<DailyLogEntity>> = dao.getAllLogs()

    // --- Streak Circles (Group Streak Rooms) ---
    // Circles live in the cloud (see CircleCloudSync + firestore.rules) so friends on different
    // phones see each other's daily reading. This device keeps a local copy for offline use.

    suspend fun createStreakCircle(
        name: String,
        hostName: String,
        colorIndex: Int = 0,
        customPasscode: String? = null,
        dailyPages: Int = 1
    ): Long {
        val goal = dailyPages.coerceIn(CircleCloudSync.MIN_DAILY_PAGES, CircleCloudSync.MAX_DAILY_PAGES)
        val cleanName = name.trim().ifBlank { "Reading Circle" }
        // Only accept a pre-generated secure code (shown on the create screen); never a typed one,
        // because anyone who guesses a circle's code can join it.
        val passcode = customPasscode?.trim()?.uppercase()?.takeIf { CircleCloudSync.isSecureCode(it) }
            ?: CircleCloudSync.generateCode()
        val today = getTodayKey()
        val todayLog = dao.getDailyLogDirect(today)
        val todayPages = todayLog?.pagesReadCount ?: 0
        val hasReadToday = todayPages >= goal
        val streak = getOrCreateStreak()

        val displayHostName = hostName.trim().ifBlank { "You" }
        val circle = StreakCircleEntity(
            name = cleanName,
            roomPasscode = passcode,
            colorIndex = colorIndex.coerceIn(0, 9),
            dailyPages = goal,
            hostName = displayHostName,
            isOnline = true,
            collectiveStreakDays = if (hasReadToday) 1 else 0,
            lastEvaluatedDate = if (hasReadToday) today else ""
        )
        val circleId = dao.insertCircle(circle)
        dao.insertMember(
            StreakCircleMemberEntity(
                circleId = circleId,
                memberName = displayHostName,
                currentStreakDays = streak.currentStreakDays,
                pagesReadToday = todayPages,
                hasCompletedToday = hasReadToday,
                lastCompletedDate = if (todayPages > 0) today else "",
                isHost = true,
                isCurrentUser = true
            )
        )
        if (CircleCloudSync.publishCircleIfMissing(passcode, cleanName, colorIndex, goal)) {
            dao.getCircleByIdDirect(circleId)?.let { pushMyCircleEntry(it) }
            if (hasReadToday) CircleCloudSync.bumpCollectiveStreak(passcode, today)
        }
        return circleId
    }

    @Suppress("UNUSED_PARAMETER")
    fun generateCirclePasscode(name: String): String = CircleCloudSync.generateCode()

    /**
     * Joins a circle by its code. Looks it up in the cloud first; returns null if no such circle
     * exists (or the phone is offline), instead of inventing an empty local circle.
     */
    suspend fun joinStreakCircle(passcode: String, memberName: String): Long? {
        val cleanCode = passcode.trim().uppercase()
        if (cleanCode.isBlank()) return null
        val today = getTodayKey()
        val todayLog = dao.getDailyLogDirect(today)
        val todayPages = todayLog?.pagesReadCount ?: 0
        val streak = getOrCreateStreak()
        val cleanMemberName = memberName.trim().ifBlank { "You" }

        val existing = dao.getCircleByPasscode(cleanCode)
        val circleId = if (existing != null) {
            existing.id
        } else {
            val remote = CircleCloudSync.fetch(cleanCode) ?: return null
            val newId = dao.insertCircle(
                StreakCircleEntity(
                    name = remote.name,
                    roomPasscode = cleanCode,
                    colorIndex = remote.colorIndex,
                    dailyPages = remote.dailyPages,
                    hostName = remote.members.firstOrNull { it.isHost }?.name ?: "",
                    isOnline = true,
                    collectiveStreakDays = remote.collectiveStreakDays,
                    lastEvaluatedDate = remote.lastEvaluatedDate
                )
            )
            applyCircleSnapshot(newId, remote)
            newId
        }

        val goal = dao.getCircleByIdDirect(circleId)?.dailyPages ?: 1
        val hasReadToday = todayPages >= goal.coerceAtLeast(1)
        val members = dao.getMembersForCircleDirect(circleId)
        val me = members.firstOrNull { it.isCurrentUser }
        if (me == null) {
            dao.insertMember(
                StreakCircleMemberEntity(
                    circleId = circleId,
                    memberName = cleanMemberName,
                    currentStreakDays = streak.currentStreakDays,
                    pagesReadToday = todayPages,
                    hasCompletedToday = hasReadToday,
                    lastCompletedDate = if (todayPages > 0) today else "",
                    isHost = false,
                    isCurrentUser = true
                )
            )
        } else {
            dao.updateMember(
                me.copy(
                    pagesReadToday = todayPages,
                    hasCompletedToday = hasReadToday,
                    lastCompletedDate = if (todayPages > 0) today else me.lastCompletedDate
                )
            )
        }
        dao.getCircleByIdDirect(circleId)?.let { pushMyCircleEntry(it) }
        return circleId
    }

    /** Writes this user's own entry for [circle] to the cloud (no-op for offline/old-code circles). */
    suspend fun pushMyCircleEntry(circle: StreakCircleEntity): Boolean {
        if (!circle.isOnline || !CircleCloudSync.isSecureCode(circle.roomPasscode)) return false
        val me = dao.getMembersForCircleDirect(circle.id).firstOrNull { it.isCurrentUser } ?: return false
        val today = getTodayKey()
        val doneToday = me.lastCompletedDate == today && me.hasCompletedToday
        return CircleCloudSync.upsertMyMember(
            code = circle.roomPasscode,
            name = me.memberName,
            currentStreakDays = me.currentStreakDays,
            pagesReadToday = if (me.lastCompletedDate == today) me.pagesReadToday else 0,
            hasCompletedToday = doneToday,
            lastCompletedDate = me.lastCompletedDate,
            isHost = me.isHost
        )
    }

    /** Catch-up after being offline: makes sure every circle and this user's entries are in the cloud. */
    suspend fun syncAllCirclesToCloud() {
        dao.getAllCircles().firstOrNull().orEmpty()
            .filter { it.isOnline && CircleCloudSync.isSecureCode(it.roomPasscode) }
            .forEach { circle ->
                val me = dao.getMembersForCircleDirect(circle.id).firstOrNull { it.isCurrentUser }
                if (me?.isHost == true) {
                    CircleCloudSync.publishCircleIfMissing(circle.roomPasscode, circle.name, circle.colorIndex, circle.dailyPages)
                }
                pushMyCircleEntry(circle)
            }
    }

    /** Codes of circles that exist in the cloud (used when erasing the cloud profile). */
    suspend fun cloudCircleCodes(): List<String> =
        dao.getAllCircles().firstOrNull().orEmpty()
            .filter { it.isOnline && CircleCloudSync.isSecureCode(it.roomPasscode) }
            .map { it.roomPasscode }

    /** After the cloud profile is erased, keeps circles as private local copies. */
    suspend fun detachAllCirclesToLocal() {
        dao.getAllCircles().firstOrNull().orEmpty().filter { it.isOnline }.forEach {
            dao.updateCircle(it.copy(isOnline = false))
        }
    }

    /**
     * Merges a cloud snapshot into the local copy of a circle. Other members are added, updated
     * or removed to match the cloud; this user's own entry stays as it is locally (it's the
     * source of truth), apart from picking up its cloud id and host flag.
     * Returns the name of whoever nudged this user, if there's a new nudge to show.
     */
    suspend fun applyCircleSnapshot(circleId: Long, snapshot: CircleSnapshot): String? {
        val circle = dao.getCircleByIdDirect(circleId) ?: return null
        val today = getTodayKey()
        dao.updateCircle(
            circle.copy(
                name = snapshot.name,
                colorIndex = snapshot.colorIndex,
                dailyPages = snapshot.dailyPages,
                hostName = snapshot.members.firstOrNull { it.isHost }?.name ?: circle.hostName,
                // The cloud is the truth once it's as recent as this phone (it may have restarted at 1).
                collectiveStreakDays = if (snapshot.lastEvaluatedDate >= circle.lastEvaluatedDate) snapshot.collectiveStreakDays else circle.collectiveStreakDays,
                lastEvaluatedDate = snapshot.lastEvaluatedDate.ifBlank { circle.lastEvaluatedDate }
            )
        )

        val local = dao.getMembersForCircleDirect(circleId)
        var nudgedBy: String? = null

        val remoteMe = snapshot.members.firstOrNull { it.isMe }
        val localMe = local.firstOrNull { it.isCurrentUser }
        if (remoteMe != null && localMe != null) {
            val newNudge = remoteMe.lastNudgedAt > localMe.lastNudgedTimestamp &&
                remoteMe.lastNudgedBy.isNotBlank() &&
                remoteMe.lastNudgedAt > System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            if (newNudge) nudgedBy = remoteMe.lastNudgedBy
            dao.updateMember(
                localMe.copy(
                    remoteDocId = remoteMe.docId,
                    isHost = remoteMe.isHost,
                    lastNudgedTimestamp = maxOf(localMe.lastNudgedTimestamp, remoteMe.lastNudgedAt)
                )
            )
        }

        val others = snapshot.members.filter { !it.isMe }
        val localOthers = local.filter { !it.isCurrentUser }
        val remoteIds = others.map { it.docId }.toSet()
        localOthers.filter { it.remoteDocId == null || it.remoteDocId !in remoteIds }
            .forEach { dao.deleteMemberById(it.id) }
        others.forEach { r ->
            // "Today" values from yesterday don't count any more.
            val isToday = r.lastCompletedDate == today
            val entity = StreakCircleMemberEntity(
                id = localOthers.firstOrNull { it.remoteDocId == r.docId }?.id ?: 0,
                circleId = circleId,
                memberName = r.name,
                currentStreakDays = r.currentStreakDays,
                pagesReadToday = if (isToday) r.pagesReadToday else 0,
                // Judged against this circle's goal, so every phone agrees on who is done.
                hasCompletedToday = isToday && r.pagesReadToday >= snapshot.dailyPages,
                lastCompletedDate = r.lastCompletedDate,
                lastNudgedTimestamp = r.lastNudgedAt,
                isHost = r.isHost,
                isCurrentUser = false,
                remoteDocId = r.docId
            )
            if (entity.id == 0L) dao.insertMember(entity) else dao.updateMember(entity)
        }
        // Everyone may have just finished: the day goes on the circle streak.
        bumpCircleIfEveryoneRead(circleId, today)
        return nudgedBy
    }

    /**
     * Nudges another member. Sent through the cloud so it shows up as a notification on their
     * phone; the server allows one nudge per person per hour. Returns false if it couldn't be sent.
     */
    suspend fun nudgeCircleMember(memberId: Long): Boolean {
        val member = dao.getMemberByIdDirect(memberId) ?: return false
        val circle = dao.getCircleByIdDirect(member.circleId) ?: return false
        val myName = dao.getMembersForCircleDirect(circle.id).firstOrNull { it.isCurrentUser }?.memberName ?: "A friend"
        val docId = member.remoteDocId
        val sent = circle.isOnline && docId != null && CircleCloudSync.nudge(circle.roomPasscode, docId, myName)
        if (sent) dao.updateMember(member.copy(lastNudgedTimestamp = System.currentTimeMillis()))
        return sent
    }

    /**
     * Creator changes how many pages a day count as done. Updates this user's own "done today"
     * straight away. Returns false if the cloud couldn't be updated (the local copy still changes).
     */
    suspend fun setCircleDailyPages(circleId: Long, dailyPages: Int): Boolean {
        val circle = dao.getCircleByIdDirect(circleId) ?: return false
        val goal = dailyPages.coerceIn(CircleCloudSync.MIN_DAILY_PAGES, CircleCloudSync.MAX_DAILY_PAGES)
        val members = dao.getMembersForCircleDirect(circleId)
        val me = members.firstOrNull { it.isCurrentUser }
        if (circle.isOnline && me?.isHost != true) return false
        val updated = circle.copy(dailyPages = goal)
        dao.updateCircle(updated)
        val today = getTodayKey()
        members.forEach { m ->
            val pagesToday = if (m.lastCompletedDate == today) m.pagesReadToday else 0
            val done = pagesToday >= goal
            if (m.hasCompletedToday != done) dao.updateMember(m.copy(hasCompletedToday = done))
        }
        if (!circle.isOnline) return true
        val ok = CircleCloudSync.updateDailyPages(circle.roomPasscode, goal)
        pushMyCircleEntry(updated)
        return ok
    }

    /** Host deletes the circle for everyone; a member just leaves it. Local copy is removed either way. */
    suspend fun deleteCircle(circleId: Long): Boolean {
        val circle = dao.getCircleByIdDirect(circleId)
        val cloudOk = if (circle != null && circle.isOnline) CircleCloudSync.deleteOrLeave(circle.roomPasscode) else true
        dao.deleteCircleById(circleId)
        return cloudOk
    }

    fun getMembersForCircle(circleId: Long): Flow<List<StreakCircleMemberEntity>> =
        dao.getMembersForCircle(circleId)

    fun formatStreakCircleShareText(
        circle: StreakCircleEntity,
        members: List<StreakCircleMemberEntity>
    ): String {
        val sb = StringBuilder()
        sb.append("${circle.name} · Reading Circle\n")
        sb.append("Invite Code: ${circle.roomPasscode}\n\n")
        members.forEach { m ->
            val label = if (m.isCurrentUser) "${m.memberName} (You)" else m.memberName
            val status = if (m.hasCompletedToday) "${m.pagesReadToday} pages today · Done" else "Not yet today"
            sb.append("• $label: $status\n")
        }
        sb.append("\nJoin my reading circle on Quran Baanto using invite code: ${circle.roomPasscode}")
        return sb.toString().trim()
    }
}
