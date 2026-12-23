package com.freevibe.service

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.freevibe.data.local.PreferencesManager
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the job after a reboot does with a sound it can't put back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RingtoneRestorationWorkerTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val prefs = mockk<PreferencesManager>()
    private val systemSounds = mockk<SystemSoundWriter>(relaxed = true)

    @Test
    fun `a private file an old theme pack import left is passed over and never retried`() = runBlocking {
        every { prefs.lastAppliedRingtoneUri } returns
            flowOf("/data/user/0/com.freevibe/files/theme_packs/import-1/ring.ogg")
        every { prefs.lastAppliedNotificationUri } returns flowOf("")
        every { prefs.lastAppliedAlarmUri } returns flowOf("")

        assertEquals(ListenableWorker.Result.success(), worker().doWork())

        coVerify(exactly = 0) { systemSounds.write(any(), any()) }
    }

    @Test
    fun `a sound that isn't readable yet is still tried again`() = runBlocking {
        every { prefs.lastAppliedRingtoneUri } returns flowOf("content://media/external/audio/media/404")
        every { prefs.lastAppliedNotificationUri } returns flowOf("")
        every { prefs.lastAppliedAlarmUri } returns flowOf("")

        FakeMediaSounds.install()

        assertEquals(ListenableWorker.Result.retry(), worker().doWork())
    }

    private fun worker(): RingtoneRestorationWorker =
        TestListenableWorkerBuilder<RingtoneRestorationWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = RingtoneRestorationWorker(
                        appContext,
                        workerParameters,
                        prefs,
                        mockk(relaxed = true),
                        mockk(relaxed = true),
                        systemSounds,
                    )
                },
            )
            .build()
}
