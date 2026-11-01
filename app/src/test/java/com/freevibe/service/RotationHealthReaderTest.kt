package com.freevibe.service

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.freevibe.data.local.PreferencesManager
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class RotationHealthReaderTest {

    private lateinit var context: Context
    private lateinit var prefs: PreferencesManager
    private lateinit var receipts: BackgroundWorkReceiptStore
    private lateinit var reader: AndroidRotationHealthReader

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        prefs = PreferencesManager(context)
        receipts = BackgroundWorkReceiptStore(context)
        reader = AndroidRotationHealthReader(context, prefs, receipts, BootObservationStore(context))
        // The preferences file outlives a test, so one test's scheduler would own the next one's work.
        runBlocking {
            prefs.setSchedulerEnabled(false)
            prefs.setAutoWallpaperEnabled(false)
        }
    }

    private fun rotationWork(): List<WorkInfo> = WorkManager.getInstance(context)
        .getWorkInfosForUniqueWork(AutoWallpaperWorker.WORK_NAME)
        .get()

    @Test
    fun `auto wallpaper's hours are reported in minutes`() = runBlocking {
        prefs.setAutoWallpaperEnabled(true)
        prefs.setAutoWallpaperInterval(12L)
        prefs.setAutoWallpaperSource("favorites")

        val snapshot = reader.read()

        assertTrue(snapshot.rotationEnabled)
        assertEquals(720L, snapshot.intervalMinutes)
        assertEquals("favorites", snapshot.sourceLabel)
    }

    @Test
    fun `the scheduler's settings are reported while it owns the work`() = runBlocking {
        prefs.setAutoWallpaperEnabled(false)
        prefs.setAutoWallpaperInterval(12L)
        prefs.setSchedulerEnabled(true)
        prefs.setSchedulerInterval(45L)
        prefs.setSchedulerSource("collection")

        val snapshot = reader.read()

        assertTrue(snapshot.rotationEnabled)
        assertEquals(45L, snapshot.intervalMinutes)
        assertEquals("collection", snapshot.sourceLabel)
    }

    @Test
    fun `a run now gets past the check that skips rotation while it's off`() {
        val input = rotationRunNowInput()

        assertTrue(
            shouldRunLegacyRotation(
                schedulerEnabled = false,
                legacyEnabled = false,
                triggeredRotation = input.getBoolean(AutoWallpaperWorker.TRIGGERED_ROTATION_KEY, false),
            ),
        )
        assertTrue(input.getBoolean(AutoWallpaperWorker.RESTART_COUNTDOWN_KEY, false))
        assertEquals(AutoWallpaperWorker.WORK_NAME, input.getString(AutoWallpaperWorker.RECEIPT_WORK_NAME_KEY))
    }

    @Test
    fun `run now brings a lost schedule back a full interval out`() = runBlocking {
        prefs.setAutoWallpaperEnabled(true)
        prefs.setAutoWallpaperInterval(12L)
        assertTrue(rotationWork().isEmpty())

        reader.runNow()

        val work = rotationWork().single()
        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(TimeUnit.HOURS.toMillis(12L), work.initialDelayMillis)
    }

    @Test
    fun `run now leaves a live schedule alone`() = runBlocking {
        prefs.setAutoWallpaperEnabled(true)
        prefs.setAutoWallpaperInterval(12L)
        AutoWallpaperWorker.schedule(context, 720L, restartCountdown = true)
        val before = rotationWork().single().id

        reader.runNow()

        assertEquals(before, rotationWork().single().id)
    }

    @Test
    fun `run now schedules nothing while rotation is off`() = runBlocking {
        prefs.setAutoWallpaperEnabled(false)
        prefs.setSchedulerEnabled(false)

        reader.runNow()

        assertTrue(rotationWork().none { !it.state.isFinished })
    }

    @Test
    fun `a worker's success is recorded as a success`() {
        receipts.recordWorkerResult("auto_wallpaper", ListenableWorker.Result.success(), "retry reason")

        val receipt = receipts.read("auto_wallpaper")
        assertEquals("success", receipt.lastResult)
        assertNotNull(receipt.lastSuccessUtc)
        assertNull(receipt.lastFailureUtc)
        assertNull(receipt.lastErrorClass)
        assertNull(receipt.lastDeferralReason)
    }

    @Test
    fun `a worker's success with output data is still a success`() {
        val output = androidx.work.workDataOf("applied" to true)

        receipts.recordWorkerResult("auto_wallpaper", ListenableWorker.Result.success(output), "retry reason")

        assertEquals("success", receipts.read("auto_wallpaper").lastResult)
    }

    @Test
    fun `a worker's retry keeps the reason`() {
        receipts.recordWorkerResult("auto_wallpaper", ListenableWorker.Result.retry(), "no usable item")

        val receipt = receipts.read("auto_wallpaper")
        assertEquals("retry", receipt.lastResult)
        assertEquals("no usable item", receipt.lastDeferralReason)
        assertNull(receipt.lastSuccessUtc)
    }

    @Test
    fun `a worker's failure keeps the reason and a readable class`() {
        receipts.recordWorkerResult("auto_wallpaper", ListenableWorker.Result.failure(), "no usable item")

        val receipt = receipts.read("auto_wallpaper")
        assertEquals("failure", receipt.lastResult)
        assertEquals("WorkerFailure", receipt.lastErrorClass)
        assertEquals("no usable item", receipt.lastDeferralReason)
        assertNotNull(receipt.lastFailureUtc)
    }
}
