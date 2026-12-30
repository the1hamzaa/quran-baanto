package com.example.ui.components

import com.example.data.db.DailyLogEntity
import com.example.data.db.StreakEntity
import java.util.Calendar

/** This week, Monday to Sunday: read, missed, today or still to come. Shared by Home and Progress. */
fun weekDayItems(
    streak: StreakEntity?,
    recentLogs: List<DailyLogEntity>,
    todayLog: DailyLogEntity?
): List<DayBubbleItem> {
        val dayLetters = listOf("M", "T", "W", "T", "F", "S", "S")
        val cal = Calendar.getInstance()
        val dayOfWeekIndex = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday = 0 .. Sunday = 6

        val todayCalendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val mondayCal = Calendar.getInstance().apply {
            timeInMillis = todayCalendar.timeInMillis
            add(Calendar.DAY_OF_YEAR, -dayOfWeekIndex)
        }

        val dateFormat = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val currentStreak = streak?.currentStreakDays ?: 0
        val hasReadToday = (todayLog?.pagesReadCount ?: 0) > 0 || (todayLog?.hasMetGoal == true)

        return dayLetters.mapIndexed { index, letter ->
            val bubbleCal = (mondayCal.clone() as Calendar).apply {
                add(Calendar.DAY_OF_YEAR, index)
            }
            val dateKey = dateFormat.format(bubbleCal.time)

            val status = when {
                index < dayOfWeekIndex -> {
                    val loggedOnDay = recentLogs.any { it.dateKey == dateKey && (it.pagesReadCount > 0 || it.hasMetGoal) }
                    val daysAgo = dayOfWeekIndex - index
                    // The streak count includes today once today is read, so only the rest reaches back.
                    val pastStreakDays = if (hasReadToday) currentStreak - 1 else currentStreak
                    val withinActiveStreak = pastStreakDays >= daysAgo
                    if (loggedOnDay || withinActiveStreak) {
                        DayBubbleStatus.PAST_READ
                    } else {
                        DayBubbleStatus.PAST_MISSED
                    }
                }
                index == dayOfWeekIndex -> {
                    if (hasReadToday) {
                        DayBubbleStatus.TODAY_READ
                    } else {
                        DayBubbleStatus.TODAY
                    }
                }
                else -> {
                    DayBubbleStatus.FUTURE
                }
            }

            DayBubbleItem(
                dayLetter = letter,
                status = status
            )
        }
    }
