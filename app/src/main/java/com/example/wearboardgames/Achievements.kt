package com.example.wearboardgames

import android.content.SharedPreferences

internal data class AchievementDef(
    val id: String,
    val title: String,
    val description: String,
    val icon: String,
    val unlocked: Boolean,
    val progressLabel: String,
)

internal fun evaluateAchievements(prefs: SharedPreferences): List<AchievementDef> {
    val (summary, snapshots) = buildRecordSnapshots(prefs)
    val byMode = snapshots.associateBy { it.game.mode }

    val totalPlays = summary.totalPlays
    val playedCount = summary.playedGameCount
    val totalWins = summary.totalWins
    val maxStreak = snapshots.maxOfOrNull { it.streak } ?: 0
    val dailyTotal = DailyChallenge.totalCompleted(prefs)
    val dailyStreak = DailyChallenge.currentStreak(prefs)
    val endgamesCleared = XiangqiEndgames.clearedCount(prefs)

    val quickDrawBest = byMode[GameModes.QUICK_DRAW]?.best ?: 0
    val schulteBest = byMode[GameModes.SCHULTE_GRID]?.best ?: 0
    val score2048 = byMode[GameModes.GAME_2048]?.best ?: 0
    val fruitBest = byMode[GameModes.FRUIT_SLICE]?.best ?: 0
    val safeBest = byMode[GameModes.SAFE_CRACKER]?.best ?: 0
    val boardWins = listOf(
        GameModes.XIANGQI, GameModes.CHESS, GameModes.GOMOKU,
        GameModes.CONNECT4, GameModes.REVERSI, GameModes.DOTS_BOXES,
    ).sumOf { byMode[it]?.wins ?: 0 }

    return listOf(
        AchievementDef(
            id = "first_play",
            title = "初露锋芒",
            description = "完成任意 1 局游戏并获胜或通关",
            icon = "★",
            unlocked = totalWins >= 1,
            progressLabel = "${totalWins.coerceAtMost(1)} / 1",
        ),
        AchievementDef(
            id = "explorer_10",
            title = "腕上探险家",
            description = "体验至少 10 款不同的游戏",
            icon = "◎",
            unlocked = playedCount >= 10,
            progressLabel = "${playedCount.coerceAtMost(10)} / 10",
        ),
        AchievementDef(
            id = "explorer_all",
            title = "全图鉴大师",
            description = "体验合集全部 ${games.size} 款游戏",
            icon = "♛",
            unlocked = playedCount >= games.size,
            progressLabel = "$playedCount / ${games.size}",
        ),
        AchievementDef(
            id = "veteran_50",
            title = "铁杆玩家",
            description = "累计开启 50 局游戏",
            icon = "⚡",
            unlocked = totalPlays >= 50,
            progressLabel = "${totalPlays.coerceAtMost(50)} / 50",
        ),
        AchievementDef(
            id = "streak_5",
            title = "势如破竹",
            description = "在任意游戏中取得 5 连胜",
            icon = "🔥",
            unlocked = maxStreak >= 5,
            progressLabel = "${maxStreak.coerceAtMost(5)} / 5",
        ),
        AchievementDef(
            id = "board_master",
            title = "纵横棋圣",
            description = "棋盘对战类游戏累计获胜 10 局",
            icon = "♟",
            unlocked = boardWins >= 10,
            progressLabel = "${boardWins.coerceAtMost(10)} / 10",
        ),
        AchievementDef(
            id = "endgame_master",
            title = "古谱破局者",
            description = "通关至少 5 关中国象棋经典残局",
            icon = "帅",
            unlocked = endgamesCleared >= 5,
            progressLabel = "${endgamesCleared.coerceAtMost(5)} / 5",
        ),
        AchievementDef(
            id = "daily_regular",
            title = "每日打卡达人",
            description = "累计完成 7 次每日一题挑战",
            icon = "☀",
            unlocked = dailyTotal >= 7,
            progressLabel = "${dailyTotal.coerceAtMost(7)} / 7 (连签 ${dailyStreak}天)",
        ),
        AchievementDef(
            id = "flash_reflex",
            title = "闪电反应",
            description = "极速反应单次成绩低于 260 ms",
            icon = "⚡",
            unlocked = quickDrawBest in 1..259,
            progressLabel = if (quickDrawBest > 0) "$quickDrawBest ms" else "未记录",
        ),
        AchievementDef(
            id = "focus_eye",
            title = "鹰眼专注",
            description = "舒尔特方格 12 秒内完成",
            icon = "16",
            unlocked = schulteBest in 1..12000,
            progressLabel = if (schulteBest > 0) String.format(java.util.Locale.US, "%.2fs", schulteBest / 1000f) else "未记录",
        ),
        AchievementDef(
            id = "master_2048",
            title = "数字炼金师",
            description = "2048 单局得分达到 2048 分",
            icon = "2048",
            unlocked = score2048 >= 2048,
            progressLabel = "${score2048.coerceAtMost(2048)} / 2048",
        ),
        AchievementDef(
            id = "fruit_ninja",
            title = "切果宗师",
            description = "极速切果单局得分达到 150 分",
            icon = "◐",
            unlocked = fruitBest >= 150,
            progressLabel = "${fruitBest.coerceAtMost(150)} / 150",
        ),
        AchievementDef(
            id = "safe_cracker",
            title = "开锁奇才",
            description = "表冠保险箱解码突破第 5 关",
            icon = "🔐",
            unlocked = safeBest >= 5,
            progressLabel = "第 $safeBest / 5 关",
        ),
    )
}
