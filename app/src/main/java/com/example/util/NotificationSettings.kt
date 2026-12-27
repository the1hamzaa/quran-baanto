package com.example.util

import android.content.Context

/**
 * The user's notification choices, readable from screens, alarms and background work.
 * Room activity uses the existing "Room & monthly reminders" setting.
 */
object NotificationSettings {
    private const val PREFS = "qb_notification_settings"
    private const val STREAK = "streak_reminder"
    private const val HOUR = "streak_hour"
    private const val NUDGES = "nudges"
    private const val ASKED = "asked_permission"

    /** Times offered for the daily streak reminder (24-hour clock). */
    val STREAK_HOURS = listOf(18, 19, 20, 21, 22)

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun streakReminderOn(c: Context) = prefs(c).getBoolean(STREAK, true)
    fun setStreakReminderOn(c: Context, on: Boolean) = prefs(c).edit().putBoolean(STREAK, on).apply()

    fun streakHour(c: Context) = prefs(c).getInt(HOUR, 20)
    fun setStreakHour(c: Context, hour: Int) = prefs(c).edit().putInt(HOUR, hour.coerceIn(0, 23)).apply()

    fun nudgesOn(c: Context) = prefs(c).getBoolean(NUDGES, true)
    fun setNudgesOn(c: Context, on: Boolean) = prefs(c).edit().putBoolean(NUDGES, on).apply()

    /** True once the app has asked for notification permission (it only asks once). */
    fun hasAsked(c: Context) = prefs(c).getBoolean(ASKED, false)
    fun markAsked(c: Context) = prefs(c).edit().putBoolean(ASKED, true).apply()

    fun hourLabel(hour: Int): String {
        val h = if (hour % 12 == 0) 12 else hour % 12
        return "$h:00 ${if (hour < 12) "am" else "pm"}"
    }
}
