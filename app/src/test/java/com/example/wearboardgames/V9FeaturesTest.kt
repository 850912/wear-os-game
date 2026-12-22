package com.example.wearboardgames

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class V9FeaturesTest {
    @Test
    fun quickDrawUsesLowerMetricAndFormatsMilliseconds() {
        val prefs = MemPrefs()
        assertTrue(usesLowerMetric(GameModes.QUICK_DRAW))
        GameStats.recordResult(prefs, GameModes.QUICK_DRAW, 1, 320, true)
        GameStats.recordResult(prefs, GameModes.QUICK_DRAW, 1, 215, true)
        GameStats.recordResult(prefs, GameModes.QUICK_DRAW, 1, 290, true)
        assertEquals(215, readBestMetric(prefs, GameModes.QUICK_DRAW))
        assertEquals("215 ms", formatBestMetric(GameModes.QUICK_DRAW, 215))
    }

    @Test
    fun blackjackFaceCardsPreserveSymbolsAndScoreTen() {
        assertEquals("J", ClassicMiniGameView.cardName(11))
        assertEquals("Q", ClassicMiniGameView.cardName(12))
        assertEquals("K", ClassicMiniGameView.cardName(13))
        assertEquals(21, ClassicMiniGameView.handValue(intArrayOf(1, 13), 2))
        assertEquals(20, ClassicMiniGameView.handValue(intArrayOf(11, 12), 2))
        assertEquals(12, ClassicMiniGameView.handValue(intArrayOf(1, 1, 13), 3))
    }

    @Test
    fun ticTacToeMinimaxBlocksOppositeCornerForkTrap() {
        // Classic trap: Player (1) took corners 0 and 8, AI (2) has center 4.
        // Greedy corner play (2 or 6) loses; Minimax must pick an edge (1, 3, 5, or 7).
        val board = intArrayOf(
            1, 0, 0,
            0, 2, 0,
            0, 0, 1,
        )
        val move = ClassicMiniGameView.bestTttMove(board)
        assertTrue("Minimax must choose edge to prevent fork, got $move", move in setOf(1, 3, 5, 7))
    }

    @Test
    fun allTwentyXiangqiEndgamesLoadValidBoardsWithKings() {
        assertEquals(20, XiangqiEndgames.count())
        val prefs = MemPrefs()
        for (i in 0 until XiangqiEndgames.count()) {
            val puz = XiangqiEndgames.get(i)
            val eng = XiangqiEngine()
            eng.loadCustomBoard(puz.rows, true)
            assertTrue("Endgame ${puz.name} should be red turn", eng.isRedTurn)
            var hasRedK = false
            var hasBlackK = false
            for (y in 0 until XiangqiEngine.ROWS) {
                for (x in 0 until XiangqiEngine.COLS) {
                    if (eng.pieceAt(x, y) == 'K') hasRedK = true
                    if (eng.pieceAt(x, y) == 'k') hasBlackK = true
                }
            }
            assertTrue("Endgame ${puz.name} missing Red King", hasRedK)
            assertTrue("Endgame ${puz.name} missing Black King", hasBlackK)
        }
        assertEquals(0, XiangqiEndgames.clearedCount(prefs))
        XiangqiEndgames.markCleared(prefs, 0)
        XiangqiEndgames.markCleared(prefs, 4)
        assertEquals(2, XiangqiEndgames.clearedCount(prefs))
    }

    @Test
    fun chessAlphaBetaEnginePlaysLegalMovesAcrossAllDifficulties() {
        for (diff in listOf(AppSettings.AI_EASY, AppSettings.AI_NORMAL, AppSettings.AI_MASTER)) {
            val engine = ChessEngine()
            val m = engine.chooseAiMove(diff)
            assertNotNull("AI move should not be null for diff=$diff", m)
            assertTrue("AI move must be legal for diff=$diff", engine.move(m))
        }
    }

    @Test
    fun dailyChallengeTracksStreaksAndAchievementsUnlock() {
        val prefs = MemPrefs()
        assertTrue(DailyChallenge.recordWinIfApplicableForDay(prefs, GameModes.SUDOKU, 20261220))
        assertFalse(DailyChallenge.recordWinIfApplicableForDay(prefs, GameModes.SUDOKU, 20261220))
        assertEquals(1, DailyChallenge.currentStreak(prefs, 20261220))

        assertTrue(DailyChallenge.recordWinIfApplicableForDay(prefs, GameModes.NONOGRAM, 20261221))
        assertEquals(2, DailyChallenge.currentStreak(prefs, 20261221))
        assertEquals(2, DailyChallenge.totalCompleted(prefs))

        // Skipped day resets streak to 0
        assertEquals(0, DailyChallenge.currentStreak(prefs, 20261223))

        GameStats.recordResult(prefs, GameModes.QUICK_DRAW, 1, 210, true)
        val badges = evaluateAchievements(prefs)
        assertTrue(badges.first { it.id == "flash_reflex" }.unlocked)
        assertTrue(badges.first { it.id == "first_play" }.unlocked)

        resetAllStats(prefs)
        assertEquals(0, DailyChallenge.totalCompleted(prefs))
        assertEquals(0, readBestMetric(prefs, GameModes.QUICK_DRAW))
    }

    private class MemPrefs : SharedPreferences {
        private val map = mutableMapOf<String, Any>()
        override fun getAll(): Map<String, *> = map.toMap()
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            map[key] as? MutableSet<String> ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val puts = mutableMapOf<String, Any?>()
            private val removes = mutableSetOf<String>()
            private var cleared = false
            override fun putString(key: String?, value: String?) = apply { if (key != null) puts[key] = value }
            override fun putStringSet(key: String?, value: MutableSet<String>?) = apply { if (key != null) puts[key] = value }
            override fun putInt(key: String?, value: Int) = apply { if (key != null) puts[key] = value }
            override fun putLong(key: String?, value: Long) = apply { if (key != null) puts[key] = value }
            override fun putFloat(key: String?, value: Float) = apply { if (key != null) puts[key] = value }
            override fun putBoolean(key: String?, value: Boolean) = apply { if (key != null) puts[key] = value }
            override fun remove(key: String?) = apply { if (key != null) removes += key }
            override fun clear() = apply { cleared = true }
            override fun commit(): Boolean { apply(); return true }
            override fun apply() {
                if (cleared) map.clear()
                removes.forEach { map.remove(it) }
                puts.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }
            }
        }
    }
}
