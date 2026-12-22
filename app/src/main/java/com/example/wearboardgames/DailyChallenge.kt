package com.example.wearboardgames

import android.content.SharedPreferences
import java.util.Calendar

/**
 * Pure offline date-seeded Daily Challenge system.
 * Generates 5 consistent daily tasks from the local calendar date and tracks daily check-in streaks.
 */
internal data class DailyTask(
    val id: String,
    val mode: Int,
    val title: String,
    val subtitle: String,
    val icon: String,
    val seedIndex: Int,
    val completed: Boolean,
)

internal data class DailySummary(
    val dayKey: Int,
    val tasks: List<DailyTask>,
    val completedCount: Int,
    val streakDays: Int,
    val totalCompleted: Int,
)

object DailyChallenge {
    private const val KEY_DONE_PREFIX = "daily_done_"
    private const val KEY_STREAK = "daily_streak_count"
    private const val KEY_LAST_DAY = "daily_last_day"
    private const val KEY_TOTAL = "daily_total_completed"
    private const val KEY_ACTIVE_DAY = "daily_active_day"
    private const val KEY_ACTIVE_MODE = "daily_active_mode"
    private const val KEY_ACTIVE_SEED = "daily_active_seed"

    @JvmStatic
    fun todayKey(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.YEAR) * 10000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }

    @JvmStatic
    fun yesterdayKey(dayKey: Int = todayKey()): Int {
        val cal = Calendar.getInstance()
        cal.set(Calendar.YEAR, dayKey / 10000)
        cal.set(Calendar.MONTH, ((dayKey / 100) % 100) - 1)
        cal.set(Calendar.DAY_OF_MONTH, dayKey % 100)
        cal.add(Calendar.DAY_OF_MONTH, -1)
        return cal.get(Calendar.YEAR) * 10000 +
            (cal.get(Calendar.MONTH) + 1) * 100 +
            cal.get(Calendar.DAY_OF_MONTH)
    }

    internal fun buildSummary(prefs: SharedPreferences, dayKey: Int = todayKey()): DailySummary {
        val done = readDoneSet(prefs, dayKey)
        val endgameIdx = Math.floorMod(dayKey * 7 + 3, XiangqiEndgames.count())
        val endgameName = XiangqiEndgames.nameAt(endgameIdx)
        val nonogramIdx = Math.floorMod(dayKey * 5 + 1, NonogramView.puzzleCount())
        val sudokuIdx = Math.floorMod(dayKey, 3)

        val tasks = listOf(
            DailyTask(
                id = "daily_xiangqi",
                mode = GameModes.XIANGQI,
                title = "每日残局 · $endgameName",
                subtitle = "红先胜 · 古谱精选题",
                icon = "帅",
                seedIndex = endgameIdx,
                completed = GameModes.XIANGQI in done,
            ),
            DailyTask(
                id = "daily_nonogram",
                mode = GameModes.NONOGRAM,
                title = "每日数织 · #${nonogramIdx + 1}",
                subtitle = "解开今日隐藏像素画",
                icon = "▦",
                seedIndex = nonogramIdx,
                completed = GameModes.NONOGRAM in done,
            ),
            DailyTask(
                id = "daily_colorcode",
                mode = GameModes.COLOR_CODE,
                title = "每日密码破译",
                subtitle = "今日固定 4 位色彩密码",
                icon = "◎",
                seedIndex = dayKey,
                completed = GameModes.COLOR_CODE in done,
            ),
            DailyTask(
                id = "daily_sudoku",
                mode = GameModes.SUDOKU,
                title = "每日数独",
                subtitle = "完成今日 4×4 逻辑盘",
                icon = "#",
                seedIndex = sudokuIdx,
                completed = GameModes.SUDOKU in done,
            ),
            DailyTask(
                id = "daily_schulte",
                mode = GameModes.SCHULTE_GRID,
                title = "每日专注力冲刺",
                subtitle = "完成一局 4×4 舒尔特方格",
                icon = "16",
                seedIndex = dayKey,
                completed = GameModes.SCHULTE_GRID in done,
            ),
        )

        val lastDay = prefs.getInt(KEY_LAST_DAY, 0)
        val rawStreak = prefs.getInt(KEY_STREAK, 0)
        val effectiveStreak = if (lastDay == dayKey || lastDay == yesterdayKey(dayKey)) rawStreak else 0

        return DailySummary(
            dayKey = dayKey,
            tasks = tasks,
            completedCount = tasks.count { it.completed },
            streakDays = effectiveStreak,
            totalCompleted = prefs.getInt(KEY_TOTAL, 0),
        )
    }

    /** Marks a pending daily seed launch so the target game view picks up today's exact puzzle. */
    internal fun prepareLaunch(prefs: SharedPreferences, task: DailyTask, dayKey: Int = todayKey()) {
        prefs.edit()
            .putInt(KEY_ACTIVE_DAY, dayKey)
            .putInt(KEY_ACTIVE_MODE, task.mode)
            .putInt(KEY_ACTIVE_SEED, task.seedIndex)
            .apply()
    }

    /** Consumes the pending daily seed if it matches {@code mode} and today's date; returns -1 otherwise. */
    @JvmStatic
    fun consumePendingSeed(prefs: SharedPreferences, mode: Int): Int {
        val activeDay = prefs.getInt(KEY_ACTIVE_DAY, 0)
        val activeMode = prefs.getInt(KEY_ACTIVE_MODE, -1)
        if (activeDay != todayKey() || activeMode != mode) return -1
        val seed = prefs.getInt(KEY_ACTIVE_SEED, -1)
        prefs.edit()
            .remove(KEY_ACTIVE_DAY)
            .remove(KEY_ACTIVE_MODE)
            .remove(KEY_ACTIVE_SEED)
            .apply()
        return seed
    }

    /**
     * Records completion if {@code mode} is one of today's daily challenge games.
     * Returns true when this call newly completed a daily task today.
     */
    @JvmStatic
    fun recordWinIfApplicable(prefs: SharedPreferences, mode: Int): Boolean {
        return recordWinIfApplicableForDay(prefs, mode, todayKey())
    }

    internal fun recordWinIfApplicableForDay(prefs: SharedPreferences, mode: Int, dayKey: Int): Boolean {
        if (mode != GameModes.XIANGQI &&
            mode != GameModes.NONOGRAM &&
            mode != GameModes.COLOR_CODE &&
            mode != GameModes.SUDOKU &&
            mode != GameModes.SCHULTE_GRID
        ) {
            return false
        }
        val done = readDoneSet(prefs, dayKey).toMutableSet()
        if (!done.add(mode)) return false

        val lastDay = prefs.getInt(KEY_LAST_DAY, 0)
        val prevStreak = prefs.getInt(KEY_STREAK, 0)
        val newStreak = when {
            lastDay == dayKey -> prevStreak.coerceAtLeast(1)
            lastDay == yesterdayKey(dayKey) -> prevStreak + 1
            else -> 1
        }
        val total = prefs.getInt(KEY_TOTAL, 0) + 1
        prefs.edit()
            .putString(KEY_DONE_PREFIX + dayKey, done.sorted().joinToString(","))
            .putInt(KEY_LAST_DAY, dayKey)
            .putInt(KEY_STREAK, newStreak)
            .putInt(KEY_TOTAL, total)
            .apply()
        return true
    }

    @JvmStatic
    fun totalCompleted(prefs: SharedPreferences): Int = prefs.getInt(KEY_TOTAL, 0)

    @JvmStatic
    fun currentStreak(prefs: SharedPreferences, dayKey: Int = todayKey()): Int {
        val lastDay = prefs.getInt(KEY_LAST_DAY, 0)
        val raw = prefs.getInt(KEY_STREAK, 0)
        return if (lastDay == dayKey || lastDay == yesterdayKey(dayKey)) raw else 0
    }

    private fun readDoneSet(prefs: SharedPreferences, dayKey: Int): Set<Int> =
        prefs.getString(KEY_DONE_PREFIX + dayKey, "")
            .orEmpty()
            .split(',')
            .mapNotNull { it.toIntOrNull() }
            .toSet()
}
