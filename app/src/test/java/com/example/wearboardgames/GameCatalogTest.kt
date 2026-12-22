package com.example.wearboardgames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameCatalogTest {
    @Test
    fun catalogHasUniqueModesAndValidCategories() {
        assertEquals("curated catalog", 47, games.size)
        assertEquals(games.size, games.map { it.mode }.toSet().size)
        assertEquals(games.size, games.map { it.title }.toSet().size)
        val categoryNames = categories.map { it.first }.toSet()
        assertTrue(categoryNames.isNotEmpty())
        games.forEach { game -> assertTrue("unknown category for ${game.title}", game.category in categoryNames) }
        categoryNames.forEach { category -> assertTrue("empty category: $category", games.any { it.category == category }) }
    }

    @Test
    fun everyCatalogModeHasExactlyOneRuntimeRoute() {
        games.forEach { game ->
            val matches = GameViewRegistry.routeMatchCount(game.mode)
            assertEquals("route count for ${game.title} (${game.mode})", 1, matches)
        }
    }
}
