package com.freevibe.service

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.freevibe.consumeLaunchNavigation
import com.freevibe.data.legal.ProviderSetup
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.repository.WallpaperRepository
import com.freevibe.data.repository.dailyPickKey
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

/** Runs the real worker with the repository faked and no way to reach the thumbnail. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DailyWallpaperWorkerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val repository = mockk<WallpaperRepository>()
    private val prefs = mockk<PreferencesManager>()
    private val receipts = BackgroundWorkReceiptStore(context)
    private val offline = OkHttpClient.Builder().addInterceptor { throw IOException("no thumbnail") }.build()

    private val lake = Wallpaper(
        id = "commons_lake",
        source = ContentSource.WIKIMEDIA,
        thumbnailUrl = "https://upload.wikimedia.org/640px-Lake.jpg",
        fullUrl = "https://upload.wikimedia.org/Lake.jpg",
        width = 4000,
        height = 3000,
        uploaderName = "Ada Example",
        license = "CC BY-SA 4.0",
        sourcePageUrl = "https://commons.wikimedia.org/wiki/File:Lake.jpg",
    )

    @Before
    fun setUp() {
        shadowOf(context as Application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        every { prefs.providerSetup } returns flowOf(ProviderSetup())
    }

    @Test
    fun `with every daily source off it says so and finishes without a retry`() = runBlocking {
        val off = listOf(ContentSource.WIKIMEDIA, ContentSource.NASA, ContentSource.BING, ContentSource.WALLHAVEN)
        every { prefs.providerSetup } returns flowOf(ProviderSetup(enabled = off.associateWith { false }))

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) { repository.getWallpaperOfTheDay(any()) }
        assertTrue(notifications().isEmpty())
        assertEquals("deferred", receipts.read(DailyWallpaperWorker.WORK_NAME).lastResult)
        assertEquals(DailyWallpaperWorker.NO_SOURCE_REASON, receipts.read(DailyWallpaperWorker.WORK_NAME).lastDeferralReason)
    }

    @Test
    fun `a source that's on but has nothing is tried again`() = runBlocking {
        coEvery { repository.getWallpaperOfTheDay(any()) } returns null

        assertEquals(ListenableWorker.Result.retry(), runWorker())

        assertTrue(notifications().isEmpty())
        assertEquals(DailyWallpaperWorker.NO_PICTURE_REASON, receipts.read(DailyWallpaperWorker.WORK_NAME).lastDeferralReason)
    }

    @Test
    fun `the notification names the source and opens the picture with its credit`() = runBlocking {
        coEvery { repository.getWallpaperOfTheDay(any()) } returns lake

        assertEquals(ListenableWorker.Result.success(), runWorker())

        val shown = notifications().single()
        assertEquals("Wallpaper of the day", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("From Wikimedia Commons, 4000x3000. Tap to preview.", shown.extras.getString(Notification.EXTRA_TEXT))
        val opened = consumeLaunchNavigation(shadowOf(shown.contentIntent).savedIntent)?.wallpaper
        assertEquals(lake, opened?.copy(category = ""))
    }

    @Test
    fun `the next run asks for a picture other than the one just announced`() = runBlocking {
        coEvery { repository.getWallpaperOfTheDay(any()) } returns lake

        runWorker()
        runWorker()

        coVerify(exactly = 1) { repository.getWallpaperOfTheDay(null) }
        coVerify(exactly = 1) { repository.getWallpaperOfTheDay(lake.dailyPickKey()) }
    }

    @Test
    fun `a picture that was never announced isn't passed over`() = runBlocking {
        shadowOf(context as Application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        coEvery { repository.getWallpaperOfTheDay(any()) } returns lake

        runWorker()
        runWorker()

        assertTrue(notifications().isEmpty())
        coVerify(exactly = 2) { repository.getWallpaperOfTheDay(null) }
    }

    private fun notifications(): List<Notification> =
        shadowOf(context.getSystemService(NotificationManager::class.java)).allNotifications

    private suspend fun runWorker(): ListenableWorker.Result =
        TestListenableWorkerBuilder<DailyWallpaperWorker>(context)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        DailyWallpaperWorker(appContext, workerParameters, repository, offline, receipts, prefs)
                },
            )
            .build()
            .doWork()
}
