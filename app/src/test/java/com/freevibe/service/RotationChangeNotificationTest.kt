package com.freevibe.service

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.freevibe.R
import com.freevibe.data.local.DownloadDao
import com.freevibe.data.local.FreeVibeDatabase
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.WALLPAPER_SOURCE_LOCAL_FOLDER
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.model.WallpaperCollectionItemEntity
import com.freevibe.data.model.WallpaperTarget
import com.freevibe.data.repository.CollectionRepository
import com.freevibe.data.repository.FavoritesRepository
import com.freevibe.data.repository.RotationCandidateSet
import com.freevibe.data.repository.RotationExclusionRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

/**
 * Rotates with the real worker, then taps the notification's buttons the way Android does: through
 * the manifest receiver, with WorkManager running whatever it queued.
 */
@RunWith(RobolectricTestRunner::class)
class RotationChangeNotificationTest {

    private lateinit var context: Context
    private lateinit var prefs: PreferencesManager
    private lateinit var db: FreeVibeDatabase
    private lateinit var history: WallpaperHistoryManager
    private lateinit var restorePrefs: suspend () -> Unit
    private var networkState = RotationNetworkState(connected = true, metered = false)

    private val applier = mockk<WallpaperApplier>()
    private val exclusions = mockk<RotationExclusionRepository>()
    private val catalog = mockk<LocalWallpaperCatalog>()
    private val favorites = mockk<FavoritesRepository>()
    private val downloads = mockk<DownloadDao>()
    private val collections = mockk<CollectionRepository>()

    private val workers = object : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker = AutoWallpaperWorker(
            appContext,
            workerParameters,
            wallpaperRepo = mockk(),
            favoritesRepo = favorites,
            collectionRepo = collections,
            rotationExclusions = exclusions,
            wallpaperApplier = applier,
            historyManager = history,
            prefs = prefs,
            localWallpaperCatalog = catalog,
            receiptStore = mockk(relaxed = true),
            prefetch = mockk(),
            network = RotationNetworkGate { networkState },
            downloadDao = downloads,
            patterns = mockk(),
            ownSources = mockk(),
        )
    }

    @Before
    fun setUp(): Unit = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setWorkerFactory(workers).build(),
        )
        db = Room.inMemoryDatabaseBuilder(context, FreeVibeDatabase::class.java).allowMainThreadQueries().build()
        history = WallpaperHistoryManager(context, db.wallpaperHistoryDao(), mockk(relaxed = true))
        prefs = PreferencesManager(context)
        val enabled = prefs.schedulerEnabled.first()
        val source = prefs.schedulerSource.first()
        val shuffle = prefs.schedulerShuffle.first()
        val home = prefs.schedulerHomeEnabled.first()
        val lock = prefs.schedulerLockEnabled.first()
        val avoid = prefs.avoidRecentRepeats.first()
        val darken = prefs.autoWallpaperDarkenPercent.first()
        val restartOnManual = prefs.autoWallpaperRestartOnManual.first()
        restorePrefs = {
            prefs.setSchedulerEnabled(enabled)
            prefs.setSchedulerSource(source)
            prefs.setSchedulerShuffle(shuffle)
            prefs.setSchedulerHome(home)
            prefs.setSchedulerLock(lock)
            prefs.setAvoidRecentRepeats(avoid)
            prefs.setAutoWallpaperDarkenPercent(darken)
            prefs.setAutoWallpaperRestartOnManual(restartOnManual)
            prefs.clearRecentRotationIds()
        }
        prefs.setSchedulerEnabled(true)
        prefs.setSchedulerSource(WALLPAPER_SOURCE_LOCAL_FOLDER)
        // In order and never the same one twice, so each test knows which wallpaper comes next.
        prefs.setSchedulerShuffle(false)
        prefs.setAvoidRecentRepeats(true)
        prefs.clearRecentRotationIds()
        prefs.setSchedulerHome(true)
        prefs.setSchedulerLock(false)

        coEvery { catalog.migrateLegacyFolder(any()) } returns null
        coEvery { catalog.rotationWallpapers(WallpaperTarget.HOME) } returns listOf("h1", "h2", "h3").map(::wallpaper)
        coEvery { catalog.rotationWallpapers(WallpaperTarget.LOCK) } returns listOf("l1", "l2", "l3").map(::wallpaper)
        coEvery { exclusions.filter(any()) } answers { RotationCandidateSet(firstArg(), 0, false) }
        every { favorites.getWallpapers() } returns flowOf(emptyList())
        every { downloads.getByType(any()) } returns flowOf(emptyList())
        applySucceeds()
    }

    @After
    fun tearDown(): Unit = runBlocking {
        ExternalAutomationGate.setEnabled(context, false)
        restorePrefs()
        db.close()
    }

    @Test
    fun `the first rotation has nothing to undo and still offers Next`() = runBlocking {
        rotate()

        assertNull(action(R.string.common_undo))
        assertNotNull(action(R.string.rotation_changed_next))
        assertEquals(NotificationChannels.ROTATION_CHANGES, notification()!!.channelId)
    }

    @Test
    fun `Undo restores the wallpaper from before the rotation`() = runBlocking {
        rotate()
        rotate()

        tap(R.string.common_undo)

        assertEquals("h1", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
        coVerifyOrder {
            applied("h1", WallpaperTarget.HOME)
            applied("h2", WallpaperTarget.HOME)
            applied("h1", WallpaperTarget.HOME)
        }
        assertNull("a used Undo is gone", notification())
        assertEquals(context.getString(R.string.apply_feedback_reverted), lastToast())
    }

    @Test
    fun `Undo gives each screen back its own wallpaper`() = runBlocking {
        prefs.setSchedulerLock(true)
        rotate()
        rotate()

        tap(R.string.common_undo)

        val showing = history.showing()
        assertEquals("h1", showing[WallpaperTarget.HOME]?.wallpaperId)
        assertEquals("l1", showing[WallpaperTarget.LOCK]?.wallpaperId)
    }

    @Test
    fun `Undo on one screen restores what a wallpaper on both had put there`() = runBlocking {
        history.record(wallpaper("both"), WallpaperTarget.BOTH)
        rotate()

        tap(R.string.common_undo)

        coVerify(exactly = 1) { applied("both", WallpaperTarget.HOME) }
        coVerify(exactly = 0) { applied("both", WallpaperTarget.BOTH) }
    }

    @Test
    fun `Undo leaves a wallpaper somebody picked as bright as it was`() = runBlocking {
        prefs.setAutoWallpaperDarkenPercent(40)
        history.record(wallpaper("picked"), WallpaperTarget.HOME)
        rotate()

        tap(R.string.common_undo)

        coVerify(exactly = 1) { darkened("h1", 40) }
        coVerify(exactly = 1) { darkened("picked", 0) }
    }

    @Test
    fun `Undo makes a rotated wallpaper as dark as it was then`() = runBlocking {
        prefs.setAutoWallpaperDarkenPercent(40)
        rotate()
        prefs.setAutoWallpaperDarkenPercent(10)
        rotate()

        tap(R.string.common_undo)

        coVerify(exactly = 1) { darkened("h2", 10) }
        coVerify(exactly = 2) { darkened("h1", 40) }
    }

    @Test
    fun `Undo keeps the credit and license of what it puts back`() = runBlocking {
        history.record(
            wallpaper("credited").copy(
                uploaderName = "Ann",
                sourcePageUrl = "https://example.test/credited",
                license = "CC BY 4.0",
            ),
            WallpaperTarget.HOME,
        )
        rotate()

        tap(R.string.common_undo)

        val showing = history.showing().getValue(WallpaperTarget.HOME)
        assertEquals("credited", showing.wallpaperId)
        assertEquals("Ann", showing.uploaderName)
        assertEquals("https://example.test/credited", showing.sourcePageUrl)
        assertEquals("CC BY 4.0", showing.license)
    }

    @Test
    fun `a rotation waiting on a connection doesn't change what Undo put back`() = runBlocking {
        prefs.setAutoWallpaperRestartOnManual(false)
        rotate()
        rotate()
        AutoWallpaperWorker.enqueueCatchUp(
            context,
            receiptWorkName = AutoWallpaperWorker.WORK_NAME,
            triggeredRotation = false,
            requiresCharging = false,
            requiresWiFiOnly = false,
            requiresIdle = false,
        )

        tap(R.string.common_undo)

        assertEquals(emptyList<WorkInfo>(), work(AutoWallpaperWorker.CATCH_UP_WORK_NAME).filter { !it.state.isFinished })
    }

    @Test
    fun `Next moves on to another wallpaper and leaves a new notification`() = runBlocking {
        rotate()

        tap(R.string.rotation_changed_next)

        assertEquals("h2", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
        assertNotNull("now there's something to go back to", action(R.string.common_undo))
    }

    @Test
    @Config(sdk = [27], application = Application::class)
    fun `a tapped rotation and its Undo both run before Android 12`() = runBlocking {
        RotationTriggerService.enqueueRotation(context)
        awaitFinished(RotationTriggerService.WORK_NAME)
        assertEquals("h1", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
        val before = history.showing().getValue(WallpaperTarget.HOME).historyId

        RotationTriggerService.enqueueRotation(context)
        awaitFinished(RotationTriggerService.WORK_NAME)
        assertEquals("h2", history.showing()[WallpaperTarget.HOME]?.wallpaperId)

        RotationTriggerService.enqueueUndo(context, homeHistoryId = before, lockHistoryId = 0L)
        awaitFinished(RotationTriggerService.WORK_NAME)
        assertEquals("h1", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
        assertEquals(WorkInfo.State.SUCCEEDED, work(RotationTriggerService.WORK_NAME).last().state)
    }

    @Test
    fun `an Undo with no connection says why and can be tapped again`() = runBlocking {
        history.record(
            wallpaper("web").copy(source = ContentSource.WALLHAVEN, fullUrl = "https://example.test/web.jpg"),
            WallpaperTarget.HOME,
        )
        rotate()
        networkState = RotationNetworkState(connected = false, metered = true)

        tap(R.string.common_undo)

        assertEquals("h1", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
        assertEquals(context.getString(R.string.rotation_undo_offline), lastToast())

        networkState = RotationNetworkState(connected = true, metered = false)
        tap(R.string.common_undo)

        assertEquals("web", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
    }

    @Test
    fun `a rotation that couldn't apply leaves no notification`() = runBlocking {
        coEvery {
            applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns Result.failure(java.io.IOException("no"))

        rotate()

        assertNull(notification())
    }

    @Test
    fun `turning the channel off silences the notification and not the rotation`() = runBlocking {
        val channel = notificationManager().getNotificationChannel(NotificationChannels.ROTATION_CHANGES)
        assertEquals(NotificationManager.IMPORTANCE_MIN, channel.importance)

        shadowOf(notificationManager()).setNotificationsEnabled(false)
        rotate()

        assertNull(notification())
        assertEquals("h1", history.showing()[WallpaperTarget.HOME]?.wallpaperId)
        shadowOf(notificationManager()).setNotificationsEnabled(true)
    }

    @Test
    fun `an automation held back by the connection still gets the collection and screen it named`() = runBlocking {
        val catchUp = holdBackAnAutomation()

        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(catchUp.id)
        awaitFinished(AutoWallpaperWorker.CATCH_UP_WORK_NAME)

        coVerify(exactly = 1) {
            applier.applyByLocator(
                "https://example.test/c1.jpg", WallpaperTarget.LOCK, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
    }

    @Test
    fun `an automation held back by the connection is dropped once automation is off`() = runBlocking {
        val catchUp = holdBackAnAutomation()
        ExternalAutomationGate.setEnabled(context, false)

        WorkManagerTestInitHelper.getTestDriver(context)!!.setAllConstraintsMet(catchUp.id)
        awaitFinished(AutoWallpaperWorker.CATCH_UP_WORK_NAME)

        coVerify(exactly = 0) { applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }
    }

    /** One that asked for a collection while the phone was offline. The connection is back when this returns. */
    private suspend fun holdBackAnAutomation(): WorkInfo {
        ExternalAutomationGate.setEnabled(context, true)
        every { collections.getItems(7L) } returns flowOf(
            listOf(
                WallpaperCollectionItemEntity(
                    collectionId = 7L,
                    wallpaperId = "c1",
                    thumbnailUrl = "https://example.test/c1.jpg",
                    fullUrl = "https://example.test/c1.jpg",
                    source = "WALLHAVEN",
                    width = 1080,
                    height = 2400,
                ),
            ),
        )
        networkState = RotationNetworkState(connected = false, metered = true)
        RotationTriggerService.enqueueAutomation(
            context,
            AutomationRequest.Rotate("collection", target = WallpaperTarget.LOCK, collectionId = 7L),
        )
        awaitFinished(RotationTriggerService.WORK_NAME)
        coVerify(exactly = 0) { applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any()) }

        networkState = RotationNetworkState(connected = true, metered = false)
        return work(AutoWallpaperWorker.CATCH_UP_WORK_NAME).single { !it.state.isFinished }
    }

    private fun applySucceeds() = coEvery {
        applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
    } returns Result.success(Unit)

    private suspend fun io.mockk.MockKMatcherScope.applied(id: String, target: WallpaperTarget) =
        applier.applyByLocator(wallpaper(id).fullUrl, target, any(), any(), any(), any(), any(), any(), any(), any())

    private suspend fun io.mockk.MockKMatcherScope.darkened(id: String, percent: Int) = applier.applyByLocator(
        wallpaper(id).fullUrl, WallpaperTarget.HOME, any(), percent, any(), any(), any(), any(), any(), any(),
    )

    private suspend fun rotate() {
        TestListenableWorkerBuilder<AutoWallpaperWorker>(context).setWorkerFactory(workers).build().doWork()
    }

    /** Hands the button's own intent to the receiver Android would start for it, then waits for the work. */
    private suspend fun tap(label: Int) {
        val intent = shadowOf(action(label)!!.actionIntent).savedIntent
        val receiver = context.packageManager.queryBroadcastReceivers(intent, 0).single().activityInfo
        assertFalse("no other app may press these", receiver.exported)
        assertEquals(RotationNotificationReceiver::class.java.name, receiver.name)
        RotationNotificationReceiver().onReceive(context, intent)
        awaitFinished(RotationTriggerService.WORK_NAME)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private suspend fun awaitFinished(workName: String) = withTimeout(10_000) {
        while (work(workName).any { !it.state.isFinished }) delay(20)
    }

    private fun work(workName: String): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName).get()

    private fun notificationManager() = context.getSystemService(NotificationManager::class.java)

    private fun notification(): Notification? =
        shadowOf(notificationManager()).getNotification(RotationChangeNotification.NOTIFICATION_ID)

    private fun action(label: Int): Notification.Action? =
        notification()?.actions?.firstOrNull { it.title == context.getString(label) }

    private fun lastToast(): String? = ShadowToast.getTextOfLatestToast()

    private fun wallpaper(id: String) = Wallpaper(
        id = id,
        source = ContentSource.LOCAL,
        thumbnailUrl = "content://local/$id",
        fullUrl = "content://local/$id",
        width = 1080,
        height = 2400,
    )
}
