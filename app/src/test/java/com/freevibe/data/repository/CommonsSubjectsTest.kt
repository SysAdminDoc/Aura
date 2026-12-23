package com.freevibe.data.repository

import com.freevibe.ui.screens.categories.wallpaperCategories
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommonsSubjectsTest {

    private fun subjects(query: String) = commonsCategoriesFor(query).map { it.removePrefix("Category:Featured pictures of ") }

    @Test
    fun `a subject finds its category in any form people type it`() {
        assertEquals(listOf("forests", "trees"), subjects("forest"))
        assertEquals(listOf("forests", "trees"), subjects("Forest wallpaper 4K"))
        assertEquals(listOf("mountains", "lakes"), subjects("mountains, lake"))
        assertEquals("the same category isn't read twice", listOf("cityscapes", "skylines"), subjects("city skyline urban"))
    }

    @Test
    fun `one word Commons can't look for leaves the search to the other sources`() {
        assertEquals(emptyList<String>(), subjects("red car"))
        assertEquals(emptyList<String>(), subjects("neon city"))
        assertEquals(emptyList<String>(), subjects("wallpaper"))
        assertEquals(emptyList<String>(), subjects(""))
    }

    @Test
    fun `nine of the category tiles have pictures on Commons`() {
        val answered = wallpaperCategories.filter { commonsCategoriesFor(it.query).isNotEmpty() }.map { it.id }

        assertEquals(
            listOf("nature", "space", "cars", "city", "ocean", "mountain", "sunset", "flower", "animal"),
            answered,
        )
        assertTrue(answered.size < wallpaperCategories.size)
    }
}
