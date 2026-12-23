package com.freevibe.service

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.freevibe.data.local.FreeVibeDatabase
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentType
import com.freevibe.data.model.WallpaperHistoryEntity
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ThemePackImportTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private lateinit var prefs: PreferencesManager
    private val history = mockk<WallpaperHistoryManager> {
        every { getRecent(any()) } returns flowOf(emptyList())
    }
    private val db = Room.inMemoryDatabaseBuilder(context, FreeVibeDatabase::class.java).allowMainThreadQueries().build()
    private val grants by lazy { PickedFileGrants(context, db, prefs) }
    private val soundApplier = mockk<SoundApplier>()
    private val assetEntry = "assets/wallpaper-pack-morning-abc.jpg"

    @Before
    fun seedExistingSettings() = runTest {
        prefs = PreferencesManager(context)
        prefs.setWallpaperPackJson(
            serializePack(WallpaperPack(id = "old", name = "Old", slots = listOf(DaypartSlot(Daypart.DAY, "https://example.com/old.jpg")))),
        )
        prefs.setSoundProfilesJson(serializeProfiles(listOf(SoundProfile(id = "old", name = "Old"))))
        prefs.setLastAppliedRingtoneUri("content://media/internal/audio/media/1")
        prefs.setLastAppliedNotificationUri("")
        prefs.setLastAppliedAlarmUri("")
        prefs.updateSoundVibrationsJson { "" }
        context.getSharedPreferences("freevibe_live_wp", Context.MODE_PRIVATE).edit()
            .putString("video_path", "/old/video.mp4").remove("scale_mode").commit()
        context.getSharedPreferences("freevibe_widget", Context.MODE_PRIVATE).edit()
            .putInt("tint_vibrant", 11).remove("tint_accent").remove("tint_dominant").putInt("shuffle_count", 2).commit()
        File(context.filesDir, "theme_packs").deleteRecursively()
    }

    @After
    fun closeDatabase() = db.close()

    @Test
    fun `packs that fail validation leave settings and files exactly as they were`() = runTest {
        val manager = ThemePackRecipeManager(context, prefs, history, grants, soundApplier)
        val before = snapshot()
        val fixtures = mapOf(
            "bad final recipe" to validRecipe().copy(soundProfilesJson = "[{\"id\": "),
            "missing asset" to validRecipe().copy(
                videoWallpaper = ThemePackMediaReference(
                    role = "video_wallpaper",
                    label = "Video wallpaper",
                    locator = "/storage/emulated/0/Movies/loop.mp4",
                    assetKey = "assets/not-in-the-archive.mp4",
                ),
            ),
            "duplicate slot" to validRecipe().copy(
                wallpaperPackJson = serializePack(
                    WallpaperPack(
                        id = "dup",
                        name = "Dup",
                        slots = listOf(
                            DaypartSlot(Daypart.NIGHT, "content://media/external/images/media/31"),
                            DaypartSlot(Daypart.NIGHT, "content://media/external/images/media/32"),
                        ),
                    ),
                ),
            ),
            "slot at a web address off Aura's sources" to validRecipe().copy(
                wallpaperPackJson = serializePack(
                    WallpaperPack(
                        id = "hostile",
                        name = "Hostile",
                        slots = listOf(
                            DaypartSlot(Daypart.MORNING, "content://media/external/images/media/5"),
                            DaypartSlot(Daypart.NIGHT, "https://tracker.example/pixel.jpg"),
                        ),
                    ),
                ),
            ),
            "profile sound at a web address" to validRecipe().copy(
                soundProfilesJson = serializeProfiles(
                    listOf(SoundProfile(id = "night", name = "Night", ringtoneUri = "https://tracker.example/ring.mp3")),
                ),
            ),
            "invalid locator" to validRecipe().copy(sounds = ThemePackSoundState(alarmUri = "intent://alarm#Intent;end")),
        )

        fixtures.forEach { (name, recipe) ->
            val result = manager.importThemePack(writePack(recipe))

            assertTrue("$name should fail", result.exceptionOrNull() is ThemePackValidationException)
            assertEquals(name, before, snapshot())
            assertEquals("$name left an import directory behind", emptyList<String>(), importDirs())
        }
    }

    @Test
    fun `a valid pack imports whole and its files stay on disk`() = runTest {
        FakeMediaSounds.install(9L to "Chime")
        val manager = ThemePackRecipeManager(context, prefs, history, grants, soundApplier)

        val report = manager.importThemePack(writePack(validRecipe())).getOrThrow()

        val dirs = importDirs()
        assertEquals(1, dirs.size)
        val slot = parsePack(prefs.wallpaperPackJson.first())!!.slots.single { it.daypart == Daypart.MORNING }
        assertTrue(slot.wallpaperUri, slot.wallpaperUri.contains(dirs.single()))
        assertTrue(File(slot.wallpaperUri).readBytes().contentEquals(ASSET_BYTES))
        assertEquals(CHIME, prefs.lastAppliedNotificationUri.first())
        assertEquals("night", parseProfiles(prefs.soundProfilesJson.first()).single().id)
        val widget = context.getSharedPreferences("freevibe_widget", Context.MODE_PRIVATE)
        assertEquals(0xFF102030.toInt(), widget.getInt("tint_vibrant", 0))
        assertEquals(4, report.importedItemCount)
    }

    @Test
    fun `an imported 24H pack gives back the read access only the old pack used`() = runTest {
        val old = Uri.parse("content://picked/old")
        context.contentResolver.takePersistableUriPermission(old, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        prefs.setWallpaperPackJson(
            serializePack(WallpaperPack(id = "old", name = "Old", slots = listOf(DaypartSlot(Daypart.DAY, old.toString())))),
        )
        val manager = ThemePackRecipeManager(context, prefs, history, grants, soundApplier)

        manager.importThemePack(writePack(validRecipe().copy(wallpaperPackJson = ""))).getOrThrow()
        assertEquals("a pack with no wallpapers leaves these alone", listOf(old), heldGrants())

        manager.importThemePack(writePack(validRecipe())).getOrThrow()
        assertEquals(emptyList<Uri>(), heldGrants())
    }

    @Test
    fun `a pack's profile finds its sound by title on this phone`() = runTest {
        every { history.mostRecent() } returns flowOf(null)
        FakeMediaSounds.install(5L to "Bell")
        val media = "content://media/internal/audio/media"
        val night = SoundProfile(id = "night", name = "Night", alarmUri = "$media/5")
        prefs.setWallpaperPackJson("")
        prefs.setSoundProfilesJson(serializeProfiles(listOf(night)))
        val manager = ThemePackRecipeManager(context, prefs, history, grants, soundApplier)
        val file = Uri.fromFile(File(context.cacheDir, "profile-pack.zip"))
        manager.exportThemePack(file).getOrThrow()

        prefs.setSoundProfilesJson("")
        FakeMediaSounds.install(5L to "Horn", 8L to "Bell")
        manager.importThemePack(file).getOrThrow()
        assertEquals(
            listOf(night.copy(alarmUri = "$media/8?title=Bell&canonical=1")),
            parseProfiles(prefs.soundProfilesJson.first()),
        )

        prefs.setSoundProfilesJson("")
        FakeMediaSounds.install(5L to "Horn")
        manager.importThemePack(file).getOrThrow()
        assertEquals(
            listOf(night.copy(alarmUri = "", repick = setOf("ALARM"))),
            parseProfiles(prefs.soundProfilesJson.first()),
        )
    }

    @Test
    fun `a sound the pack carries for a profile is added to the phone's sounds`() = runTest {
        val library = FakeMediaSounds.install()
        val sound = "content://media/external/audio/media/5?title=Night%20Bell&canonical=1"
        val added = Uri.parse("content://media/external/audio/media/70")
        val files = mutableListOf<File>()
        every { soundApplier.addToPhoneSounds(capture(files), "Night Bell", ContentType.ALARM) } returns added
        val recipe = validRecipe().copy(
            media = listOf(ThemePackMediaReference(role = "sound_profile_night_alarm", label = "Night alarm", locator = sound, assetKey = assetEntry)),
            wallpaperPackJson = "",
            soundProfilesJson = serializeProfiles(listOf(SoundProfile(id = "night", name = "Night", alarmUri = sound))),
        )

        ThemePackRecipeManager(context, prefs, history, grants, soundApplier).importThemePack(writePack(recipe)).getOrThrow()
        assertTrue(files.single().readBytes().contentEquals(ASSET_BYTES))
        assertEquals(added.toString(), parseProfiles(prefs.soundProfilesJson.first()).single().alarmUri)
        assertEquals(emptyList<Uri>(), library.deleted)

        val failingPrefs = spyk(prefs)
        coEvery { failingPrefs.applyThemePackImport(any(), any(), any(), any(), any(), any()) } throws IOException("disk full")
        prefs.setSoundProfilesJson("")
        ThemePackRecipeManager(context, failingPrefs, history, grants, soundApplier).importThemePack(writePack(recipe))
        assertEquals("an import that fails leaves no sound behind", listOf(added), library.deleted)

        every { soundApplier.addToPhoneSounds(any(), any(), any()) } throws IOException("not a sound")
        ThemePackRecipeManager(context, prefs, history, grants, soundApplier).importThemePack(writePack(recipe)).getOrThrow()
        assertEquals(setOf("ALARM"), parseProfiles(prefs.soundProfilesJson.first()).single().repick)
    }

    @Test
    fun `the ringtone a pack was made with goes into the phone's sounds and keeps its pattern`() = runTest {
        every { history.mostRecent() } returns flowOf(null)
        val manager = ThemePackRecipeManager(context, prefs, history, grants, phoneSoundApplier())
        val vibrations = SoundVibrations(context, prefs)
        val media = "content://media/internal/audio/media"
        // Android lets Aura read the ringtone, so the pack carries it. The alarm goes by name only.
        FakeMediaSounds.install(5L to "Night Bell", 6L to "Chime").file(5L).writeBytes(SOUND_BYTES)
        prefs.setWallpaperPackJson("")
        prefs.setLastAppliedRingtoneUri("$media/5")
        prefs.setLastAppliedAlarmUri("$media/6")
        prefs.setSoundProfilesJson(serializeProfiles(listOf(SoundProfile(id = "night", name = "Night", ringtoneUri = "$media/5"))))
        vibrations.save("$media/5", SoundVibration.PULSE)
        vibrations.save("$media/6", SoundVibration.RISING)
        val file = Uri.fromFile(File(context.cacheDir, "ringtone-pack.zip"))
        manager.exportThemePack(file).getOrThrow()

        val phone = FakeMediaSounds.install(5L to "Horn", 6L to "Buzz")
        prefs.setLastAppliedRingtoneUri("$media/5")
        prefs.setLastAppliedAlarmUri("$media/5")
        prefs.setSoundProfilesJson("")
        prefs.updateSoundVibrationsJson { "" }
        manager.importThemePack(file).getOrThrow()

        val added = "content://media/external/audio/media/${FakeMediaSounds.FIRST_ADDED}"
        assertEquals("once, though a profile has it too", listOf("Night Bell"), phone.added.values.toList())
        assertTrue(phone.file(FakeMediaSounds.FIRST_ADDED).readBytes().contentEquals(SOUND_BYTES))
        assertEquals(added, soundVibrationKey(prefs.lastAppliedRingtoneUri.first()))
        assertEquals(added, soundVibrationKey(parseProfiles(prefs.soundProfilesJson.first()).single().ringtoneUri))
        assertEquals("row 6 is a buzz here", "$media/5", prefs.lastAppliedAlarmUri.first())
        assertEquals(mapOf(added to SoundVibration.PULSE.id), parseSoundVibrations(prefs.soundVibrationsJson.first()))
    }

    @Test
    fun `a carried ringtone the phone won't take leaves the current one alone`() = runTest {
        FakeMediaSounds.install()
        every { soundApplier.addToPhoneSounds(any(), any(), any()) } throws IOException("not a sound")
        val sound = "content://media/external/audio/media/5?title=Bell&canonical=1"
        val recipe = validRecipe().copy(
            media = listOf(ThemePackMediaReference(role = "sound_ringtone", label = "Ringtone", locator = sound, assetKey = assetEntry)),
            sounds = ThemePackSoundState(ringtoneUri = sound),
            soundVibrations = mapOf(sound to SoundVibration.PULSE.id),
            wallpaperPackJson = "",
            soundProfilesJson = "",
        )

        ThemePackRecipeManager(context, prefs, history, grants, soundApplier).importThemePack(writePack(recipe)).getOrThrow()

        assertEquals("content://media/internal/audio/media/1", prefs.lastAppliedRingtoneUri.first())
        assertEquals("a pattern with no sound to play it", "", prefs.soundVibrationsJson.first())
    }

    @Test
    fun `a pack imported twice adds its sound once`() = runTest {
        val phone = FakeMediaSounds.install(5L to "Horn")
        val manager = ThemePackRecipeManager(context, prefs, history, grants, phoneSoundApplier())
        // A sound the other phone came with, under titles a file name can't hold as they are.
        listOf("Night Bell", "What? 2.0").forEachIndexed { index, title ->
            val sound = Uri.parse("content://media/internal/audio/media/5").buildUpon()
                .appendQueryParameter("title", title).appendQueryParameter("canonical", "1").build().toString()
            val pack = writePack(
                validRecipe().copy(
                    media = listOf(ThemePackMediaReference(role = "sound_profile_night_alarm", label = "Night alarm", locator = sound, assetKey = assetEntry)),
                    wallpaperPackJson = "",
                    soundProfilesJson = serializeProfiles(listOf(SoundProfile(id = "night", name = "Night", alarmUri = sound))),
                ),
                asset = SOUND_BYTES,
            )

            repeat(2) { manager.importThemePack(pack).getOrThrow() }

            assertEquals("each title is on the phone once", index + 1, phone.added.size)
            assertEquals(title, phone.added.values.last())
            val alarm = Uri.parse(parseProfiles(prefs.soundProfilesJson.first()).single().alarmUri)
            assertEquals("external" to phone.added.keys.last(), alarm.pathSegments.first() to ContentUris.parseId(alarm))
        }
    }

    @Test
    fun `a settings write that fails puts the widget back and removes the import`() = runTest {
        val failingPrefs = spyk(prefs)
        coEvery {
            failingPrefs.applyThemePackImport(any(), any(), any(), any(), any(), any())
        } throws IOException("disk full")
        val manager = ThemePackRecipeManager(context, failingPrefs, history, grants, soundApplier)
        val before = snapshot()

        val result = manager.importThemePack(writePack(validRecipe()))

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals(before, snapshot())
        assertEquals(emptyList<String>(), importDirs())
    }

    @Test
    fun `a pack never carries the address of the user's own server`() = runTest {
        prefs.setWallpaperPackJson("")
        val manager = ThemePackRecipeManager(context, prefs, history, grants, soundApplier)
        val file = File.createTempFile("theme-pack", ".zip", context.cacheDir)
        suspend fun packWith(source: String, address: String): String {
            every { history.mostRecent() } returns flowOf(
                WallpaperHistoryEntity(wallpaperId = "1", source = source, thumbnailUrl = address, fullUrl = address, target = "HOME"),
            )
            manager.exportThemePack(Uri.fromFile(file)).getOrThrow()
            return ZipFile(file).use { zip -> zip.getInputStream(zip.getEntry("theme-pack.json")).reader().readText() }
        }

        assertFalse(packWith("SELF_HOSTED", "https://nas.home.example/family/1.jpg").contains("nas.home.example"))
        assertTrue(packWith("PEXELS", "https://images.pexels.com/1.jpg").contains("images.pexels.com"))
    }

    @Test
    fun `vibration patterns go out with the pack's sounds and come back with them`() = runTest {
        every { history.mostRecent() } returns flowOf(null)
        val manager = ThemePackRecipeManager(context, prefs, history, grants, soundApplier)
        val vibrations = SoundVibrations(context, prefs)
        val ringtone = "content://media/external/audio/media/8?title=Bell&canonical=1"
        val nightAlarm = "content://media/external/audio/media/9"
        prefs.setWallpaperPackJson("")
        prefs.setLastAppliedRingtoneUri(ringtone)
        prefs.setSoundProfilesJson(serializeProfiles(listOf(SoundProfile(id = "night", name = "Night", alarmUri = nightAlarm))))
        vibrations.save(ringtone, SoundVibration.PULSE)
        vibrations.save(nightAlarm, SoundVibration.RISING)
        vibrations.save("content://media/external/audio/media/10", SoundVibration.HEARTBEAT)
        val file = File.createTempFile("theme-pack", ".zip", context.cacheDir)

        manager.exportThemePack(Uri.fromFile(file)).getOrThrow()
        prefs.updateSoundVibrationsJson { "" }
        vibrations.save("content://media/external/audio/media/11", SoundVibration.TRIPLE_TAP)
        manager.importThemePack(Uri.fromFile(file)).getOrThrow()

        assertEquals(SoundVibration.PULSE, vibrations.patternFor(ringtone))
        assertEquals(SoundVibration.RISING, vibrations.patternFor(nightAlarm))
        assertNull("a sound outside the pack stays out", vibrations.patternFor("content://media/external/audio/media/10"))
        assertEquals("what was here stays", SoundVibration.TRIPLE_TAP, vibrations.patternFor("content://media/external/audio/media/11"))
    }

    private suspend fun snapshot(): Map<String, Any?> {
        val video = context.getSharedPreferences("freevibe_live_wp", Context.MODE_PRIVATE).all
        val widget = context.getSharedPreferences("freevibe_widget", Context.MODE_PRIVATE).all
        return mapOf(
            "pack" to prefs.wallpaperPackJson.first(),
            "profiles" to prefs.soundProfilesJson.first(),
            "ringtone" to prefs.lastAppliedRingtoneUri.first(),
            "notification" to prefs.lastAppliedNotificationUri.first(),
            "alarm" to prefs.lastAppliedAlarmUri.first(),
            "vibrations" to prefs.soundVibrationsJson.first(),
            "video_path" to video["video_path"],
            "scale_mode" to video["scale_mode"],
            "tint_vibrant" to widget["tint_vibrant"],
            "shuffle_count" to widget["shuffle_count"],
        )
    }

    private fun importDirs(): List<String> =
        File(context.filesDir, "theme_packs")
            .listFiles { file -> file.isDirectory && file.name.startsWith("import-") }
            .orEmpty()
            .map { it.name }

    private fun heldGrants(): List<Uri> = context.contentResolver.persistedUriPermissions.map { it.uri }

    /** Adds sounds to the phone's library the way the app does. */
    private fun phoneSoundApplier() = SoundApplier(context, mockk(), prefs, mockk(), mockk(), mockk())

    private fun writePack(recipe: ThemePackRecipe, asset: ByteArray = ASSET_BYTES): Uri {
        val file = File.createTempFile("theme-pack", ".zip", context.cacheDir)
        ZipOutputStream(file.outputStream()).use { zip ->
            zip.putNextEntry(ZipEntry(assetEntry))
            zip.write(asset)
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("theme-pack.json"))
            zip.write(serializeThemePackRecipe(recipe).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return Uri.fromFile(file)
    }

    private fun validRecipe() = ThemePackRecipe(
        id = "pack-1",
        name = "Night desk",
        media = listOf(
            ThemePackMediaReference(
                role = "wallpaper_pack_morning",
                label = "Morning wallpaper",
                locator = "content://media/external/images/media/5",
                assetKey = assetEntry,
            ),
        ),
        sounds = ThemePackSoundState(notificationUri = CHIME),
        widget = ThemePackWidgetState(primaryTint = 0xFF102030.toInt(), shuffleCount = 1),
        wallpaperPackJson = serializePack(
            WallpaperPack(
                id = "dayparts",
                name = "Dayparts",
                slots = listOf(DaypartSlot(Daypart.MORNING, "content://media/external/images/media/5")),
            ),
        ),
        soundProfilesJson = serializeProfiles(listOf(SoundProfile(id = "night", name = "Night", startHour = 22, endHour = 6))),
    )

    private companion object {
        val ASSET_BYTES = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3, 4)
        const val CHIME = "content://media/external/audio/media/9?title=Chime&canonical=1"
        val SOUND_BYTES = "OggS".toByteArray() + ByteArray(60)
    }
}
