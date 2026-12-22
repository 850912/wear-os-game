package com.example.wearboardgames

import android.content.SharedPreferences
import java.util.Locale

internal data class GameRecordSnapshot(
    val game: GameDef,
    val plays: Int,
    val wins: Int,
    val losses: Int,
    val draws: Int,
    val streak: Int,
    val totalTimeMs: Long,
    val best: Int,
    val summary: String,
)

internal data class OverallStatsSummary(
    val totalPlays: Int,
    val totalWins: Int,
    val totalTimeMs: Long,
    val playedGameCount: Int,
    val favoriteGameTitle: String?,
)

internal fun categoryIcon(name: String): String = when (name) {
    "棋盘对战" -> "♟"
    "益智解谜" -> "◇"
    "街机经典" -> "◉"
    "轻松挑战" -> "⚡"
    else -> "✦"
}

internal fun usesLowerMetric(mode: Int): Boolean =
    mode == GameModes.SLIDE_PUZZLE ||
        mode == GameModes.LIGHTS_OUT ||
        mode == GameModes.MEMORY_MATCH ||
        mode == GameModes.MAZE ||
        mode == GameModes.NUMBER_TAP ||
        mode == GameModes.SOKOBAN ||
        mode == GameModes.COLOR_CODE ||
        mode == GameModes.SCHULTE_GRID ||
        mode == GameModes.QUICK_DRAW

internal fun readBestMetric(prefs: SharedPreferences, mode: Int): Int =
    prefs.getInt(if (usesLowerMetric(mode)) "stat_low_$mode" else "stat_best_$mode", 0)

internal fun formatBestMetric(mode: Int, best: Int): String {
    if (best <= 0) return "—"
    return when (mode) {
        GameModes.QUICK_DRAW -> "$best ms"
        GameModes.NUMBER_TAP -> String.format(Locale.US, "%.1f 秒", best / 1000f)
        GameModes.SCHULTE_GRID -> String.format(Locale.US, "%.2f 秒", best / 1000f)
        GameModes.SLIDE_PUZZLE, GameModes.LIGHTS_OUT, GameModes.MAZE, GameModes.SOKOBAN -> "$best 步"
        GameModes.MEMORY_MATCH, GameModes.COLOR_CODE -> "$best 次"
        GameModes.SIMON -> "$best 轮"
        GameModes.STACK_TOWER -> "$best 层"
        GameModes.NONOGRAM, GameModes.SAFE_CRACKER -> "第 $best 关"
        GameModes.KNIFE_HIT -> "$best 刀"
        GameModes.STROOP_COLOR -> "$best 题"
        GameModes.GAME_2048, GameModes.BRICK_BREAKER, GameModes.BOUNCE, PinballView.MODE,
        GameModes.RUNNER, GameModes.DODGER, GameModes.WHACK_MOLE,
        GameModes.ORBIT_RUNNER, GameModes.PULSE_RING, GameModes.DIAL_DEFEND,
        GameModes.CLOCK_DEFENSE, GameModes.POP_STAR, GameModes.SPACE_SHOOTER,
        GameModes.STAR_CATCHER, GameModes.MATCH_3, GameModes.FRUIT_SLICE,
        GameModes.GOLD_MINER, GameModes.NEON_MERGE, GameModes.TETRIS_TROLL -> "$best 分"
        else -> best.toString()
    }
}

private val boardOutcomeModes = setOf(
    GameModes.XIANGQI,
    GameModes.XIANGQI_TROLL,
    GameModes.CHESS,
    GameModes.GOMOKU,
    GameModes.TICTACTOE,
    GameModes.CONNECT4,
    GameModes.REVERSI,
    GameModes.NIM,
    GameModes.ROCK_PAPER_SCISSORS,
    GameModes.BLACKJACK,
    GameModes.DOTS_BOXES,
)

internal fun formatRecordSummary(
    prefs: SharedPreferences,
    mode: Int,
    plays: Int,
    wins: Int,
    losses: Int,
    draws: Int,
    streak: Int,
    totalTime: Long,
    best: Int,
): String {
    val outcome = if (mode in boardOutcomeModes) {
        "胜 $wins · 负 $losses · 和 $draws"
    } else {
        "完成/胜 $wins · 失败 $losses"
    }
    val specific = when (mode) {
        GameModes.BLOCK_DROP, GameModes.TETRIS_TROLL -> "最高等级 ${GameStats.readMetric(prefs, mode, "level")} · 最多消行 ${GameStats.readMetric(prefs, mode, "lines")}"
        GameModes.SNAKE -> "最长长度 ${GameStats.readMetric(prefs, mode, "length")}"
        GameModes.FLAPPY -> "最多通过 ${GameStats.readMetric(prefs, mode, "pipes")} 根管道"
        else -> "最佳 ${formatBestMetric(mode, best)}"
    }
    return "游玩 $plays · $outcome · 连续 $streak\n时长 ${formatDuration(totalTime)} · $specific"
}

internal fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "—"
    val totalSeconds = ms / 1000L
    if (totalSeconds < 60L) return "${totalSeconds}秒"
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    if (minutes < 60L) return "${minutes}分${seconds}秒"
    val hours = minutes / 60L
    val remMinutes = minutes % 60L
    return "${hours}时${remMinutes}分"
}

internal fun buildRecordSnapshots(prefs: SharedPreferences): Pair<OverallStatsSummary, List<GameRecordSnapshot>> {
    var totalPlays = 0
    var totalWins = 0
    var totalTime = 0L
    var playedGames = 0
    var topGameTitle: String? = null
    var topPlays = 0

    val snapshots = games.map { game ->
        val plays = prefs.getInt("stat_play_${game.mode}", 0)
        val wins = prefs.getInt("stat_win_${game.mode}", 0)
        val losses = prefs.getInt("stat_loss_${game.mode}", 0)
        val draws = prefs.getInt("stat_draw_${game.mode}", 0)
        val streak = prefs.getInt("stat_streak_${game.mode}", 0)
        val timeMs = prefs.getLong("stat_time_${game.mode}", 0L)
        val best = readBestMetric(prefs, game.mode)

        totalPlays += plays
        totalWins += wins
        totalTime += timeMs
        if (plays > 0) {
            playedGames++
            if (plays > topPlays) {
                topPlays = plays
                topGameTitle = game.title
            }
        }
        GameRecordSnapshot(
            game = game,
            plays = plays,
            wins = wins,
            losses = losses,
            draws = draws,
            streak = streak,
            totalTimeMs = timeMs,
            best = best,
            summary = formatRecordSummary(prefs, game.mode, plays, wins, losses, draws, streak, timeMs, best),
        )
    }

    val summary = OverallStatsSummary(
        totalPlays = totalPlays,
        totalWins = totalWins,
        totalTimeMs = totalTime,
        playedGameCount = playedGames,
        favoriteGameTitle = topGameTitle,
    )
    return summary to snapshots
}

internal fun readFavorites(prefs: SharedPreferences): Set<Int> =
    prefs.getString("favorite_modes", "")
        .orEmpty()
        .split(',')
        .mapNotNull { it.toIntOrNull() }
        .toSet()

internal fun toggleFavorite(prefs: SharedPreferences, mode: Int) {
    val values = readFavorites(prefs).toMutableSet()
    if (!values.add(mode)) values.remove(mode)
    prefs.edit().putString("favorite_modes", values.sorted().joinToString(",")).apply()
}

internal fun readRecent(prefs: SharedPreferences): List<Int> =
    prefs.getString("recent_modes", "")
        .orEmpty()
        .split(',')
        .mapNotNull { it.toIntOrNull() }
        .distinct()
        .take(8)

internal fun pushRecent(prefs: SharedPreferences, mode: Int) {
    val values = readRecent(prefs).toMutableList()
    values.remove(mode)
    values.add(0, mode)
    prefs.edit().putString("recent_modes", values.take(8).joinToString(",")).apply()
}

internal fun clearAllSaves(prefs: SharedPreferences) {
    val editor = prefs.edit()
    prefs.all.keys.forEach { key ->
        if (key == "has_save" ||
            key == "last_mode" ||
            key.startsWith("save_")
        ) {
            editor.remove(key)
        }
    }
    editor.commit()
}

internal fun resetAllStats(prefs: SharedPreferences) {
    val editor = prefs.edit()
    prefs.all.keys.forEach { key ->
        if (key.startsWith("stat_") ||
            key.startsWith("daily_") ||
            key.startsWith("xq_endgame_")
        ) {
            editor.remove(key)
        }
    }
    editor.commit()
}
