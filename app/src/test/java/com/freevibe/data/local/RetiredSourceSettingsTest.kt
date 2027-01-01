package com.freevibe.data.local

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetiredSourceSettingsTest {

    private val everydaySource = stringPreferencesKey("auto_wp_source")
    private val schedulerSources = listOf("scheduler_source", "scheduler_day_source", "scheduler_night_source")
        .map(::stringPreferencesKey)
    private val wallhaven = booleanPreferencesKey("wallhaven_provider_enabled")

    @Test
    fun `what Reddit's feeds stored goes, a rotation that used them moves to Popular, and the rest stays`() = runTest {
        val stored = mutablePreferencesOf(
            booleanPreferencesKey("reddit_provider_enabled") to true,
            stringPreferencesKey("reddit_subreddits") to "Amoledbackgrounds",
            stringPreferencesKey("reddit_feed_presets_v1") to "{}",
            longPreferencesKey("reddit_rss_next_allowed_at_ms") to 5L,
            stringPreferencesKey("reddit_rss_page_v2_abc") to "{}",
            everydaySource to "reddit",
            wallhaven to false,
        ).apply {
            this[schedulerSources[0]] = "favorites"
            this[schedulerSources[1]] = "reddit"
            this[schedulerSources[2]] = "reddit"
        }

        assertTrue(RetiredSourceSettings.shouldMigrate(stored))
        val kept = RetiredSourceSettings.migrate(stored)

        assertEquals(
            preferencesOf(
                everydaySource to "discover",
                schedulerSources[0] to "favorites",
                schedulerSources[1] to "discover",
                schedulerSources[2] to "discover",
                wallhaven to false,
            ),
            kept,
        )
        assertFalse("it runs once", RetiredSourceSettings.shouldMigrate(kept))
    }

    @Test
    fun `Pexels and Pixabay switches go and a rotation set to either moves to Popular`() = runTest {
        val stored = mutablePreferencesOf(
            booleanPreferencesKey("pexels_provider_enabled") to true,
            booleanPreferencesKey("pixabay_provider_enabled") to true,
            everydaySource to "pixabay",
            wallhaven to true,
        ).apply {
            this[schedulerSources[0]] = "pexels"
            this[schedulerSources[1]] = "bing"
        }

        assertTrue(RetiredSourceSettings.shouldMigrate(stored))
        val kept = RetiredSourceSettings.migrate(stored)

        assertEquals(
            preferencesOf(
                everydaySource to "discover",
                schedulerSources[0] to "discover",
                schedulerSources[1] to "bing",
                wallhaven to true,
            ),
            kept,
        )
        assertFalse("it runs once", RetiredSourceSettings.shouldMigrate(kept))
    }

    @Test
    fun `settings with nothing from a retired source are left alone`() = runTest {
        assertFalse(RetiredSourceSettings.shouldMigrate(preferencesOf()))
        assertFalse(RetiredSourceSettings.shouldMigrate(preferencesOf(everydaySource to "wallhaven", wallhaven to true)))
    }
}
