package com.example.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PlanType {
    FINISH_QURAN,
    MEMORIZE,
    WEEKLY,
    DAILY_AYAH_GOAL,
    PARA_RANGE_TARGET,
    CUSTOM_SURAH_TARGET
}

@Entity(tableName = "streaks")
data class StreakEntity(
    @PrimaryKey val id: Long = 1L,
    val isOptedIn: Boolean = false,
    val hasDismissedStreakOnboarding: Boolean = false,
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val lastCompletedDate: String = "", // YYYY-MM-DD
    val consecutiveMissedDays: Int = 0,
    val lastFreezeShieldUsedDate: String = "", // YYYY-MM-DD to enforce 7-day cooldown
    val availableFreezeShields: Int = 0, // Max 1 in reserve
    val pendingAdViewsForNextShield: Int = 0, // 0..3 (3 views grant 1 shield)
    val lastReadSurah: Int? = null,
    val lastReadAyah: Int? = null,
    val lastReadPara: Int? = null,
    val lastReadSurahName: String? = null,
    val lastReadTimestamp: Long = 0L,
    // "YYYY-MM" of the last free freeze given when no ad could be shown (one a month).
    @ColumnInfo(defaultValue = "''") val lastFreeFreezeMonth: String = ""
)

@Entity(tableName = "reading_plans")
data class ReadingPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val planType: PlanType = PlanType.FINISH_QURAN,
    val dailyTargetAyahs: Int = 10,
    val dailyTargetPages: Int = 20,
    val startPage: Int = 1,
    val totalPagesReadInPlan: Int = 0,
    val targetParasCsv: String = "",
    val targetSurahNumber: Int? = null,
    val weeklyDayOfWeek: Int = 5, // 1=Mon .. 7=Sun (5=Friday)
    val dailyReminderEnabled: Boolean = true,
    val targetCompletionDate: String = "",
    val startDate: String = "",
    val lastProgressDate: String = "",
    val isActive: Boolean = true,
    val isCompleted: Boolean = false,
    val completedDaysCount: Int = 0,
    val totalDaysCount: Int = 30,
    val createdTimestamp: Long = System.currentTimeMillis(),
    // 4.2: plans follow the work (see domain/PlanEngine).
    /** Last page of a page plan (604 for the whole Quran). */
    @ColumnInfo(defaultValue = "604") val endPage: Int = 604,
    /** SPREAD, NEXT_DAY or MOVE_DATE: what happens after a missed day. */
    @ColumnInfo(defaultValue = "'SPREAD'") val catchUpMode: String = "SPREAD",
    /** Repeat plans: which days (bit 0 = Monday … bit 6 = Sunday). */
    @ColumnInfo(defaultValue = "0") val repeatDaysMask: Int = 0,
    /** Page plans: days with no new pages. */
    @ColumnInfo(defaultValue = "0") val daysOffMask: Int = 0,
    /** Remind at night if today's portion isn't done. */
    @ColumnInfo(defaultValue = "0") val nightReminder: Boolean = false,
    /** Daily reminder time, minutes after midnight. */
    @ColumnInfo(defaultValue = "360") val reminderMinutes: Int = 360,
    /** Memorise: ayahs memorised so far (from the check-ins). */
    @ColumnInfo(defaultValue = "0") val memorisedAyahs: Int = 0,
    /** Memorise: ayahs marked shaky in Test myself; they come back in revision. */
    @ColumnInfo(defaultValue = "''") val shakyAyahsCsv: String = "",
    /** Memorise: the last check-in, and whether it was "memorised" or "another day". */
    @ColumnInfo(defaultValue = "''") val lastCheckInDate: String = "",
    @ColumnInfo(defaultValue = "0") val lastCheckInLearned: Boolean = false,
    /** Repeat plans: the dates it was read (a date twice = read twice that day). */
    @ColumnInfo(defaultValue = "''") val doneDatesCsv: String = "",
    /** Work let go of when the end date was moved instead of catching up. */
    @ColumnInfo(defaultValue = "0") val skippedUnits: Int = 0
)

@Entity(tableName = "daily_logs")
data class DailyLogEntity(
    @PrimaryKey val dateKey: String, // YYYY-MM-DD
    val ayahsReadCount: Int = 0,
    val targetAyahsCount: Int = 10,
    val pagesReadCount: Int = 0,
    val targetPagesCount: Int = 10,
    val readPagesCsv: String = "",
    val readAyahKeysCsv: String = "",
    val hasMetGoal: Boolean = false,
    val freezeShieldUsed: Boolean = false,
    val completedTimestamp: Long? = null
)

@Entity(tableName = "streak_circles")
data class StreakCircleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val roomPasscode: String,
    val colorIndex: Int = 0, // 0=Pine, 1=Charcoal, 2=Gold, 3=SoftNeutral
    val hostName: String = "",
    val isOnline: Boolean = true,
    val collectiveStreakDays: Int = 0,
    val lastEvaluatedDate: String = "",
    val createdTimestamp: Long = System.currentTimeMillis(),
    /** Pages each member reads a day to count as done in this circle. Set by the creator. */
    @ColumnInfo(defaultValue = "1") val dailyPages: Int = 1
)

@Entity(
    tableName = "streak_circle_members",
    foreignKeys = [
        ForeignKey(
            entity = StreakCircleEntity::class,
            parentColumns = ["id"],
            childColumns = ["circleId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("circleId")]
)
data class StreakCircleMemberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val circleId: Long,
    val memberName: String,
    val currentStreakDays: Int = 0,
    val pagesReadToday: Int = 0,
    val hasCompletedToday: Boolean = false,
    val lastCompletedDate: String = "",
    val lastNudgedTimestamp: Long = 0L,
    val isHost: Boolean = false,
    val isCurrentUser: Boolean = false,
    // Cloud entry id (the member's per-circle owner hash). Needed to nudge them.
    val remoteDocId: String? = null
)
