package com.freevibe.service

import android.content.Context
import android.content.SharedPreferences
import com.yausername.youtubedl_android.YoutubeDL
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createTempDirectory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class YtDlpUpdateManagerTest {
    private val dispatcher = StandardTestDispatcher()
    private val tempDirs = mutableListOf<File>()

    @After
    fun tearDown() {
        tempDirs.forEach { it.deleteRecursively() }
    }

    @Test
    fun `updateStable keeps rollback backup until first extraction validates`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("old")
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("new")
                activeVersionName = "2026.07.04"
            },
        )
        val manager = fixture.manager(fakeRuntime)

        val update = manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)

        assertEquals(YtDlpUpdateStatus.UPDATED_PENDING_VALIDATION, update.status)
        assertEquals("new", fixture.runtimeFile.readText())
        assertTrue(fixture.rollbackFile.exists())
        assertTrue(manager.snapshot().pendingValidation)

        manager.recordExtractionSuccess()

        assertEquals(YtDlpUpdateStatus.VALIDATED, manager.snapshot().lastStatus)
        assertFalse(manager.snapshot().pendingValidation)
        assertFalse(fixture.rollbackDir.exists())
    }

    @Test
    fun `changes ticks when an extraction validates a pending update`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("old")
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("new")
                activeVersionName = "2026.07.04"
            },
        )
        val manager = fixture.manager(fakeRuntime)
        manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)
        val afterUpdate = manager.changes.value

        manager.recordExtractionSuccess()

        assertTrue(manager.changes.value > afterUpdate)
    }

    @Test
    fun `first extraction failure restores previous runtime and version prefs`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("old")
        fixture.libraryPrefs.edit()
            .putString("dlpVersion", "old-version")
            .putString("dlpVersionName", "old-name")
            .apply()
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("new")
                fixture.libraryPrefs.edit()
                    .putString("dlpVersion", "new-version")
                    .putString("dlpVersionName", "new-name")
                    .apply()
            },
        )
        val manager = fixture.manager(fakeRuntime)

        manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)
        val restored = manager.recordExtractionFailure(IllegalStateException("po token failed"))

        assertTrue(restored)
        assertEquals("old", fixture.runtimeFile.readText())
        assertEquals("old-version", fixture.libraryPrefs.getString("dlpVersion", null))
        assertEquals("old-name", fixture.libraryPrefs.getString("dlpVersionName", null))
        assertEquals(1, fakeRuntime.initYtDlpCalls)
        assertEquals(YtDlpUpdateStatus.ROLLED_BACK, manager.snapshot().lastStatus)
        assertFalse(manager.snapshot().pendingValidation)
    }

    @Test
    fun `extraction failure with broken initYtDlp reports restore failed`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("old")
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("new")
            },
        ).also { it.initYtDlpThrows = true }
        val manager = fixture.manager(fakeRuntime)

        manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)
        val restored = manager.recordExtractionFailure(IllegalStateException("po token failed"))

        assertFalse(restored)
        assertEquals("old", fixture.runtimeFile.readText())
        assertEquals(YtDlpUpdateStatus.FAILED, manager.snapshot().lastStatus)
    }

    @Test
    fun `corrupted rollback preserves current runtime and reports restore failed`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("old")
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("new")
            },
        )
        val manager = fixture.manager(fakeRuntime)

        manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)
        fixture.rollbackDir.deleteRecursively()
        fixture.rollbackDir.writeText("not a rollback directory")
        val restored = manager.recordExtractionFailure(IllegalStateException("po token failed"))

        assertFalse(restored)
        assertEquals("new", fixture.runtimeFile.readText())
        assertEquals(YtDlpUpdateStatus.FAILED, manager.snapshot().lastStatus)
        assertFalse(manager.snapshot().pendingValidation)
    }

    @Test
    fun `failed update restores the previous runtime`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("old")
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("partial")
                throw IllegalStateException("network unavailable")
            },
        )
        val manager = fixture.manager(fakeRuntime)

        val update = manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)

        assertEquals(YtDlpUpdateStatus.FAILED, update.status)
        assertEquals("old", fixture.runtimeFile.readText())
        assertEquals(YtDlpUpdateStatus.FAILED, manager.snapshot().lastStatus)
        assertFalse(manager.snapshot().pendingValidation)
    }

    @Test
    fun `update below the security floor restores the previous runtime`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("safe-bundled")
        val fakeRuntime = FakeYtDlpRuntime(
            updateAction = {
                fixture.runtimeFile.writeText("stale-update")
                activeVersionName = "2026.06.09"
            },
        )
        val manager = fixture.manager(fakeRuntime)

        val update = manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)

        assertEquals(YtDlpUpdateStatus.FAILED, update.status)
        assertEquals("safe-bundled", fixture.runtimeFile.readText())
        assertTrue(update.snapshot.lastError?.contains("2026.07.04") == true)
    }

    @Test
    fun `version comparison accepts the floor and later stable labels`() {
        assertTrue(isYtDlpVersionAtLeast("2026.07.04", YtDlpUpdateManager.MINIMUM_SAFE_VERSION))
        assertTrue(isYtDlpVersionAtLeast("stable@2026.08.01", YtDlpUpdateManager.MINIMUM_SAFE_VERSION))
        assertFalse(isYtDlpVersionAtLeast("2026.06.09", YtDlpUpdateManager.MINIMUM_SAFE_VERSION))
        assertFalse(isYtDlpVersionAtLeast("bundled", YtDlpUpdateManager.MINIMUM_SAFE_VERSION))
    }

    @Test
    fun `the bundled file carries the version the app compares against`() {
        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, readYtDlpVersion(File("src/main/res/raw/ytdlp")))
    }

    @Test
    fun `an app update replaces an older installed copy with the bundled one`() = runTest(dispatcher) {
        val fixture = createFixture()
        writeRelease(fixture.runtimeFile, "2026.07.04")
        val fakeRuntime = FakeYtDlpRuntime(updateAction = {}).also { it.activeVersionName = null }
        val manager = fixture.manager(fakeRuntime)

        manager.startRuntime()

        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, readYtDlpVersion(fixture.runtimeFile))
        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, fixture.libraryPrefs.getString("dlpVersion", null))
        assertEquals(1, fakeRuntime.initCalls)
        assertEquals(listOf("yt-dlp"), fixture.leftovers())
    }

    @Test
    fun `an update still waiting for its first extraction gives way to a newer bundled copy`() = runTest(dispatcher) {
        val fixture = createFixture()
        writeRelease(fixture.runtimeFile, "2025.11.12")
        val fakeRuntime = FakeYtDlpRuntime(updateAction = { writeRelease(fixture.runtimeFile, "2026.07.04") })
        val manager = fixture.manager(fakeRuntime)
        manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)
        assertTrue(manager.snapshot().pendingValidation)

        manager.startRuntime()
        val restored = manager.recordExtractionFailure(IllegalStateException("offline"))

        assertFalse(restored)
        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, readYtDlpVersion(fixture.runtimeFile))
        assertEquals(listOf("yt-dlp"), fixture.leftovers())
    }

    @Test
    fun `a copy the user updated past the bundled one stays`() = runTest(dispatcher) {
        val fixture = createFixture()
        writeRelease(fixture.runtimeFile, "2027.01.20")
        fixture.libraryPrefs.edit().putString("dlpVersion", "2027.01.20").apply()
        val manager = fixture.manager(FakeYtDlpRuntime(updateAction = {}))

        manager.startRuntime()

        assertEquals("2027.01.20", readYtDlpVersion(fixture.runtimeFile))
        assertEquals("2027.01.20", fixture.libraryPrefs.getString("dlpVersion", null))
    }

    @Test
    fun `a bundled file that doesn't read right leaves the installed copy running`() = runTest(dispatcher) {
        val fixture = createFixture()
        writeRelease(fixture.runtimeFile, "2026.07.04")
        val fakeRuntime = FakeYtDlpRuntime(updateAction = {}).also { it.bundled = "cut short".toByteArray() }
        val manager = fixture.manager(fakeRuntime)

        manager.startRuntime()

        assertEquals(YtDlpUpdateStatus.FAILED, manager.snapshot().lastStatus)
        assertNotNull(manager.snapshot().lastError)
        assertEquals("2026.07.04", readYtDlpVersion(fixture.runtimeFile))
        assertEquals(1, fakeRuntime.initCalls)
        assertEquals(listOf("yt-dlp"), fixture.leftovers())
    }

    @Test
    fun `a fresh install reports the version the wrapper unpacked`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeDir.deleteRecursively()
        val fakeRuntime = FakeYtDlpRuntime(updateAction = {}).also {
            it.onInit = { writeRelease(fixture.runtimeFile, YtDlpUpdateManager.BUNDLED_VERSION) }
        }
        val manager = fixture.manager(fakeRuntime)

        manager.startRuntime()

        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, fixture.libraryPrefs.getString("dlpVersion", null))
    }

    @Test
    fun `the file's own version replaces a record that came from somewhere else`() = runTest(dispatcher) {
        val fixture = createFixture()
        writeRelease(fixture.runtimeFile, YtDlpUpdateManager.BUNDLED_VERSION)
        fixture.libraryPrefs.edit().putString("dlpVersion", "2027.01.20").apply()
        val fakeRuntime = FakeYtDlpRuntime(updateAction = {}).also { it.activeVersion = "2027.01.20" }

        fixture.manager(fakeRuntime).startRuntime()

        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, fixture.libraryPrefs.getString("dlpVersion", null))
    }

    @Test
    fun `an installed copy that can't be read is replaced whatever was recorded for it`() = runTest(dispatcher) {
        val fixture = createFixture()
        fixture.runtimeFile.writeText("cut short")
        val fakeRuntime = FakeYtDlpRuntime(updateAction = {}).also { it.activeVersion = "2027.01.20" }

        fixture.manager(fakeRuntime).startRuntime()

        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, readYtDlpVersion(fixture.runtimeFile))
        assertEquals(listOf("yt-dlp"), fixture.leftovers())
    }

    @Test
    fun `a failure recorded for the old copy goes away with it`() = runTest(dispatcher) {
        val fixture = createFixture()
        writeRelease(fixture.runtimeFile, "2026.07.04")
        val fakeRuntime = FakeYtDlpRuntime(updateAction = { throw IllegalStateException("offline") })
        val manager = fixture.manager(fakeRuntime)
        manager.updateStable(YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED)
        assertEquals(YtDlpUpdateStatus.FAILED, manager.snapshot().lastStatus)

        manager.startRuntime()

        assertEquals(YtDlpUpdateManager.BUNDLED_VERSION, readYtDlpVersion(fixture.runtimeFile))
        assertEquals(YtDlpUpdateStatus.NEVER_RUN, manager.snapshot().lastStatus)
        assertEquals(null, manager.snapshot().lastError)
        assertEquals(0L, manager.snapshot().lastAttemptAtMs)
    }

    private fun createFixture(): Fixture {
        val root = createTempDirectory("ytdlp-update").toFile().also(tempDirs::add)
        val noBackupDir = File(root, "no-backup").apply { mkdirs() }
        val ytdlpRoot = File(noBackupDir, "youtubedl-android").apply { mkdirs() }
        val runtimeDir = File(ytdlpRoot, "yt-dlp").apply { mkdirs() }
        val rollbackDir = File(ytdlpRoot, "yt-dlp.rollback")
        val metadataPrefs = inMemoryPrefs()
        val libraryPrefs = inMemoryPrefs()
        val context = mockk<Context>().also {
            every { it.noBackupFilesDir } returns noBackupDir
            every {
                it.getSharedPreferences("freevibe_ytdlp_update", Context.MODE_PRIVATE)
            } returns metadataPrefs
            every {
                it.getSharedPreferences("youtubedl-android", Context.MODE_PRIVATE)
            } returns libraryPrefs
        }
        return Fixture(
            context = context,
            metadataPrefs = metadataPrefs,
            libraryPrefs = libraryPrefs,
            runtimeDir = runtimeDir,
            runtimeFile = File(runtimeDir, "yt-dlp"),
            rollbackDir = rollbackDir,
            rollbackFile = File(rollbackDir, "yt-dlp"),
        )
    }

    private fun Fixture.manager(fakeRuntime: FakeYtDlpRuntime): YtDlpUpdateManager =
        YtDlpUpdateManager(
            context = context,
            ioDispatcher = dispatcher,
        ).also {
            it.runtime = fakeRuntime
        }

    private class Fixture(
        val context: Context,
        @Suppress("unused") val metadataPrefs: SharedPreferences,
        val libraryPrefs: SharedPreferences,
        val runtimeDir: File,
        val runtimeFile: File,
        val rollbackDir: File,
        val rollbackFile: File,
    ) {
        fun leftovers(): List<String> = rollbackDir.parentFile.list().orEmpty().sorted()
    }

    private class FakeYtDlpRuntime(
        private val updateAction: FakeYtDlpRuntime.() -> Unit,
    ) : YtDlpRuntime {
        var activeVersion: String? = null
        var activeVersionName: String? = "2026.07.04"
        var initYtDlpCalls: Int = 0
        var initYtDlpThrows: Boolean = false
        var initCalls: Int = 0
        var onInit: () -> Unit = {}
        var bundled: ByteArray = releaseBytes(YtDlpUpdateManager.BUNDLED_VERSION)

        override fun init(context: Context) {
            initCalls += 1
            onInit()
        }

        override fun openBundled(context: Context): InputStream = bundled.inputStream()

        override fun updateStable(context: Context): YoutubeDL.UpdateStatus {
            updateAction()
            return YoutubeDL.UpdateStatus.DONE
        }

        override fun version(context: Context): String? = activeVersion

        override fun versionName(context: Context): String? = activeVersionName

        override fun initYtDlp(context: Context, runtimeDir: File) {
            initYtDlpCalls += 1
            if (initYtDlpThrows) throw IllegalStateException("init failed")
        }
    }

    private fun writeRelease(file: File, version: String) {
        file.parentFile?.mkdirs()
        file.writeBytes(releaseBytes(version))
    }

    private fun inMemoryPrefs(): SharedPreferences {
        val values = linkedMapOf<String, Any?>()
        val editor = mockk<SharedPreferences.Editor>()
        every { editor.putString(any(), any()) } answers {
            values[firstArg<String>()] = secondArg<String?>()
            editor
        }
        every { editor.putLong(any(), any()) } answers {
            values[firstArg<String>()] = secondArg<Long>()
            editor
        }
        every { editor.putBoolean(any(), any()) } answers {
            values[firstArg<String>()] = secondArg<Boolean>()
            editor
        }
        every { editor.remove(any()) } answers {
            values.remove(firstArg<String>())
            editor
        }
        every { editor.apply() } returns Unit
        return mockk<SharedPreferences>().also { prefs ->
            every { prefs.getString(any(), any()) } answers {
                values[firstArg<String>()] as? String ?: secondArg<String?>()
            }
            every { prefs.getLong(any(), any()) } answers {
                values[firstArg<String>()] as? Long ?: secondArg<Long>()
            }
            every { prefs.getBoolean(any(), any()) } answers {
                values[firstArg<String>()] as? Boolean ?: secondArg<Boolean>()
            }
            every { prefs.edit() } returns editor
        }
    }
}

/** The shape of a real release file: a launcher line with a zip behind it. */
private fun releaseBytes(version: String): ByteArray {
    val zip = ByteArrayOutputStream()
    ZipOutputStream(zip).use { out ->
        out.putNextEntry(ZipEntry("yt_dlp/version.py"))
        out.write("__version__ = '$version'\n".toByteArray())
        out.closeEntry()
    }
    return "#!/usr/bin/env python3\n".toByteArray() + zip.toByteArray()
}
