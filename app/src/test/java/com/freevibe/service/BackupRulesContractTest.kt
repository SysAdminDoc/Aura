package com.freevibe.service

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupRulesContractTest {

    @Test
    fun `android 11 backup excludes private identity secrets database and local media`() {
        val backupRules = File("src/main/res/xml/backup_rules.xml").readText()

        requiredBackupExclusions.forEach { exclusion ->
            assertTrue(
                "Missing backup exclusion for ${exclusion.domain}:${exclusion.path}",
                backupRules.contains(exclusion.xmlSnippet()),
            )
        }
    }

    @Test
    fun `android 12 data extraction excludes the same surfaces from cloud and device transfer`() {
        val dataExtractionRules = File("src/main/res/xml/data_extraction_rules.xml").readText()

        requiredBackupExclusions.forEach { exclusion ->
            assertEquals(
                "Expected cloud and device-transfer exclusion for ${exclusion.domain}:${exclusion.path}",
                2,
                exclusion.xmlSnippet().toRegex(RegexOption.LITERAL).findAll(dataExtractionRules).count(),
            )
        }
    }
}

private data class BackupExclusion(
    val domain: String,
    val path: String,
) {
    fun xmlSnippet(): String = """<exclude domain="$domain" path="$path" />"""
}

private val requiredBackupExclusions = listOf(
    BackupExclusion("database", "freevibe.db"),
    BackupExclusion("database", "freevibe.db-journal"),
    BackupExclusion("database", "freevibe.db-shm"),
    BackupExclusion("database", "freevibe.db-wal"),
    BackupExclusion("file", "datastore/freevibe_prefs.preferences_pb"),
    BackupExclusion("file", "crash.log"),
    BackupExclusion("file", "offline_favorites/"),
    BackupExclusion("file", "ai_wallpapers/"),
    BackupExclusion("file", "aura_originals/"),
    BackupExclusion("file", "apply_copies/"),
    BackupExclusion("file", "media_originals/"),
    BackupExclusion("file", "parallax/"),
    BackupExclusion("file", "live_wallpaper.mp4"),
    BackupExclusion("file", "live_wallpaper.webm"),
    BackupExclusion("file", "live_wallpaper.mov"),
    BackupExclusion("file", "live_wallpaper.mkv"),
    BackupExclusion("file", "live_wallpaper.gif"),
    BackupExclusion("sharedpref", "aura_community_identity.xml"),
    BackupExclusion("sharedpref", "aura_votes.xml"),
    BackupExclusion("sharedpref", "background_work_receipts.xml"),
    BackupExclusion("sharedpref", "freevibe_dark_mode.xml"),
    BackupExclusion("sharedpref", "freevibe_live_wp.xml"),
    BackupExclusion("sharedpref", "freevibe_weather_wp.xml"),
    BackupExclusion("sharedpref", "freevibe_parallax.xml"),
    BackupExclusion("sharedpref", "freevibe_pixabay_video_cache.xml"),
    BackupExclusion("sharedpref", "freevibe_selected_content.xml"),
    BackupExclusion("sharedpref", "freevibe_video_stats.xml"),
    BackupExclusion("sharedpref", "freevibe_widget.xml"),
    // Copies of settings whose own store isn't restored, so a restored copy would disagree with Settings.
    BackupExclusion("sharedpref", "freevibe_prefs.xml"),
    BackupExclusion("sharedpref", "freevibe_wallpaper_clock_overlay.xml"),
    BackupExclusion("sharedpref", "freevibe_wallpaper_position.xml"),
    // Letting other apps change the wallpaper is allowed one phone at a time.
    BackupExclusion("sharedpref", "freevibe_external_automation.xml"),
    // These describe the yt-dlp file in this phone's no-backup folder.
    BackupExclusion("sharedpref", "freevibe_ytdlp_update.xml"),
    BackupExclusion("sharedpref", "youtubedl-android.xml"),
)
