package com.bharath.studypulseai.data.local

import android.content.Context
import android.content.SharedPreferences

class CalmPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getWeeklyGoalLevel(): Int = prefs.getInt(KEY_WEEKLY_GOAL_LEVEL, 3).coerceIn(1, 5)

    fun setWeeklyGoalLevel(level: Int) {
        prefs.edit().putInt(KEY_WEEKLY_GOAL_LEVEL, level.coerceIn(1, 5)).apply()
    }

    fun isReminderEnabled(): Boolean = prefs.getBoolean(KEY_REMINDER_ENABLED, false)

    fun setReminderEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMINDER_ENABLED, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "calmweek_prefs"
        private const val KEY_WEEKLY_GOAL_LEVEL = "weekly_goal_level"
        private const val KEY_REMINDER_ENABLED = "daily_reminder_enabled"
    }
}
