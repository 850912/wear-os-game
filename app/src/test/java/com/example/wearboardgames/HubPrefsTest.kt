package com.example.wearboardgames

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HubPrefsTest {
    @Test
    fun allCatalogCategoriesHaveExplicitIcons() {
        categories.forEach { (name, _) ->
            val icon = categoryIcon(name)
            assertTrue("icon for $name should not fall back", icon != "✦")
        }
    }

    @Test
    fun durationFormattingCoversSecondsMinutesAndHours() {
        assertEquals("—", formatDuration(0L))
        assertEquals("45秒", formatDuration(45_000L))
        assertEquals("2分5秒", formatDuration(125_000L))
        assertEquals("1时30分", formatDuration(5_400_000L))
    }

    @Test
    fun favoritesAndRecentsRoundTripCleanly() {
        val prefs = InMemoryPrefs()
        assertTrue(readFavorites(prefs).isEmpty())
        toggleFavorite(prefs, GameModes.XIANGQI)
        toggleFavorite(prefs, GameModes.SNAKE)
        assertEquals(setOf(GameModes.XIANGQI, GameModes.SNAKE), readFavorites(prefs))
        toggleFavorite(prefs, GameModes.XIANGQI)
        assertEquals(setOf(GameModes.SNAKE), readFavorites(prefs))

        pushRecent(prefs, GameModes.GAME_2048)
        pushRecent(prefs, GameModes.BLOCK_DROP)
        pushRecent(prefs, GameModes.GAME_2048)
        assertEquals(listOf(GameModes.GAME_2048, GameModes.BLOCK_DROP), readRecent(prefs))
    }

    @Test
    fun recordSnapshotsAggregateOverallStats() {
        val prefs = InMemoryPrefs()
        GameStats.recordLaunch(prefs, GameModes.SNAKE)
        GameStats.recordLaunch(prefs, GameModes.SNAKE)
        GameStats.recordResult(prefs, GameModes.SNAKE, 1, 25, false)
        GameStats.addPlayTime(prefs, GameModes.SNAKE, 65_000L)

        val (summary, snapshots) = buildRecordSnapshots(prefs)
        assertEquals(games.size, snapshots.size)
        assertEquals(2, summary.totalPlays)
        assertEquals(1, summary.totalWins)
        assertEquals(65_000L, summary.totalTimeMs)
        assertEquals(1, summary.playedGameCount)
        assertEquals("贪吃蛇", summary.favoriteGameTitle)
        assertFalse(snapshots.first { it.game.mode == GameModes.SNAKE }.summary.isBlank())
    }

    private class InMemoryPrefs : SharedPreferences {
        private val values = mutableMapOf<String, Any>()
        override fun getAll(): Map<String, *> = values.toMap()
        override fun getString(key: String?, defValue: String?): String? = values[key] as? String ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            values[key] as? MutableSet<String> ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = values[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = values[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = values[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = values.containsKey(key)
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
                if (cleared) values.clear()
                removes.forEach { values.remove(it) }
                puts.forEach { (k, v) -> if (v == null) values.remove(k) else values[k] = v }
            }
        }
    }
}
