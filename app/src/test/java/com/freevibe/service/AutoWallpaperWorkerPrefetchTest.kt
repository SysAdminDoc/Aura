package com.freevibe.service

import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.workDataOf
import com.freevibe.R
import com.freevibe.data.local.DownloadDao
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.DownloadEntity
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.model.WallpaperCollectionItemEntity
import com.freevibe.data.model.WallpaperTarget
import com.freevibe.data.model.stableKey
import com.freevibe.data.repository.CollectionRepository
import com.freevibe.data.repository.FavoritesRepository
import com.freevibe.data.repository.OwnSourceRepository
import com.freevibe.data.repository.PatternWallpaperRepository
import com.freevibe.data.repository.RotationCandidateSet
import com.freevibe.data.repository.RotationExclusionRepository
import com.freevibe.data.repository.WALLPAPER_SOURCE_OWN
import com.freevibe.data.repository.WALLPAPER_SOURCE_PATTERNS
import com.freevibe.data.repository.WallpaperRepository
import com.squareup.moshi.Moshi
import io.mockk.clearMocks
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowToast

/** Runs the real worker against a remote source, with the source, the apply and the network faked. */
@RunWith(RobolectricTestRunner::class)
class AutoWallpaperWorkerPrefetchTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var context: Context
    private lateinit var prefs: PreferencesManager
    private lateinit var cache: RotationPrefetchCache
    private lateinit var restore: suspend () -> Unit
    private var posture = NetworkPosture(metered = false, dataSaver = false)
    private var networkState = RotationNetworkState(connected = true, metered = false)
    private var clock = 1_000L

    private val first = wallpaper("first")
    private val second = wallpaper("second")
    private val third = wallpaper("third")
    private val slot = rotationPrefetchSlot("wallhaven", WallpaperTarget.BOTH)

    private val repo = mockk<WallpaperRepository>()
    private val applier = mockk<WallpaperApplier>()
    private val exclusions = mockk<RotationExclusionRepository>()
    private val history = mockk<WallpaperHistoryManager>(relaxed = true)
    private val receipts = mockk<BackgroundWorkReceiptStore>(relaxed = true)
    private val collections = mockk<CollectionRepository>(relaxed = true)
    private val favorites = mockk<FavoritesRepository>(relaxed = true)
    private val downloads = mockk<DownloadDao>()
    private val patterns = mockk<PatternWallpaperRepository>()
    private val ownSources = mockk<OwnSourceRepository>()

    @Before
    fun setUp(): Unit = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration.Builder().setExecutor(SynchronousExecutor()).build(),
        )
        prefs = PreferencesManager(context)
        // DataStore outlives a single test in this process, so put back whatever this class changes.
        val enabled = prefs.schedulerEnabled.first()
        val source = prefs.schedulerSource.first()
        val collection = prefs.schedulerCollectionId.first()
        val shuffle = prefs.schedulerShuffle.first()
        val home = prefs.schedulerHomeEnabled.first()
        val lock = prefs.schedulerLockEnabled.first()
        val avoid = prefs.avoidRecentRepeats.first()
        val wallhaven = prefs.wallhavenProviderEnabled.first()
        val pexels = prefs.pexelsProviderEnabled.first()
        val wifiOnly = prefs.autoWallpaperRequiresWiFiOnly.first()
        restore = {
            prefs.setSchedulerEnabled(enabled)
            prefs.setSchedulerSource(source)
            prefs.setSchedulerCollection(collection)
            prefs.setSchedulerShuffle(shuffle)
            prefs.setSchedulerHome(home)
            prefs.setSchedulerLock(lock)
            prefs.setAvoidRecentRepeats(avoid)
            prefs.setWallhavenProviderEnabled(wallhaven)
            prefs.setPexelsProviderEnabled(pexels)
            prefs.setAutoWallpaperRequiresWiFiOnly(wifiOnly)
            prefs.clearRecentRotationIds()
        }
        prefs.setSchedulerEnabled(true)
        prefs.setSchedulerSource("wallhaven")
        prefs.setSchedulerCollection(-1L)
        // In order, and never the same one twice, so each test knows which wallpaper comes next.
        prefs.setSchedulerShuffle(false)
        prefs.setAvoidRecentRepeats(true)
        prefs.clearRecentRotationIds()
        prefs.setSchedulerHome(true)
        prefs.setSchedulerLock(true)
        prefs.setWallhavenProviderEnabled(true)
        prefs.setPexelsProviderEnabled(true)
        prefs.setAutoWallpaperRequiresWiFiOnly(false)

        cache = RotationPrefetchCache(
            directory = File(temp.root, "prefetch"),
            posture = { posture },
            moshi = Moshi.Builder().build(),
            now = { clock++ },
        )
        coEvery { repo.getWallhaven(any(), any(), any(), any()) } returns
            SearchResult(listOf(first, second, third), totalCount = 3, currentPage = 1, hasMore = false)
        coEvery { exclusions.filter(any()) } answers { RotationCandidateSet(firstArg(), 0, false) }
        every { history.getRecent(any()) } returns flowOf(emptyList())
        every { downloads.getByType("WALLPAPER") } returns flowOf(emptyList())
        every { favorites.getWallpapers() } returns flowOf(emptyList())
        coEvery {
            applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns Result.success(Unit)
        coEvery { applier.downloadToFile(any(), any()) } coAnswers {
            secondArg<File>().writeBytes(ByteArray(64))
            Result.success(64L)
        }
    }

    @After
    fun tearDown(): Unit = runBlocking { restore() }

    @Test
    fun `a rotation with nothing saved fetches as before and then saves the next wallpaper`() = runBlocking {
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(first.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 1) { applier.downloadToFile(second.fullUrl, any()) }
        assertEquals(second, cache.peek(slot)?.wallpaper)
        val diagnostics = cache.diagnostics()
        assertEquals(0, diagnostics.hits)
        assertEquals(1, diagnostics.misses)
        assertEquals(RotationPrefetchOutcome.STORED, diagnostics.lastOutcome)
    }

    @Test
    fun `the saved wallpaper applies from its file when the source can't be reached`() = runBlocking {
        runWorker()
        val savedFile = cache.peek(slot)!!.file
        coEvery { repo.getWallhaven(any(), any(), any(), any()) } throws java.io.IOException("offline")

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                savedFile.absolutePath, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 1) { history.record(second, WallpaperTarget.BOTH) }
        assertEquals(1, cache.diagnostics().hits)
        assertNull("a used wallpaper is not offered twice", cache.peek(slot))
    }

    @Test
    fun `after a saved wallpaper is used the cache refills from the source`() = runBlocking {
        runWorker()

        runWorker()

        coVerify(exactly = 1) { applier.downloadToFile(third.fullUrl, any()) }
        assertEquals(third, cache.peek(slot)?.wallpaper)
    }

    @Test
    fun `a metered connection rotates as usual and saves nothing ahead`() = runBlocking {
        posture = NetworkPosture(metered = true, dataSaver = false)
        networkState = RotationNetworkState(connected = true, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(first.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { applier.downloadToFile(any(), any()) }
        assertNull(cache.peek(slot))
        assertEquals(RotationPrefetchOutcome.DEFERRED_METERED, cache.diagnostics().lastOutcome)
    }

    @Test
    fun `a saved wallpaper that was excluded since is dropped and the rotation fetches`() = runBlocking {
        runWorker()
        coEvery { exclusions.filter(listOf(second)) } returns RotationCandidateSet(emptyList(), 1, true)
        coEvery { exclusions.filter(listOf(first, second, third)) } returns
            RotationCandidateSet(listOf(first, third), 1, false)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(third.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertEquals(0, cache.diagnostics().hits)
        assertEquals(2, cache.diagnostics().misses)
    }

    @Test
    fun `a saved file that won't apply falls back to a fetch in the same run`() = runBlocking {
        runWorker()
        val savedFile = cache.peek(slot)!!.file
        coEvery {
            applier.applyByLocator(
                savedFile.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        } returns Result.failure(java.io.IOException("corrupt"))

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(second.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertEquals(0, cache.diagnostics().hits)
    }

    @Test
    fun `a saved wallpaper applies with no connection and nothing reaches the source`() = runBlocking {
        runWorker()
        val savedFile = cache.peek(slot)!!.file
        networkState = RotationNetworkState(connected = false, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                savedFile.absolutePath, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        // One of each, both from the connected run: the offline run asked for neither.
        coVerify(exactly = 1) { repo.getWallhaven(any(), any(), any(), any()) }
        coVerify(exactly = 1) { applier.downloadToFile(any(), any()) }
        assertEquals(1, cache.diagnostics().hits)
        assertEquals(RotationPrefetchOutcome.DEFERRED_OFFLINE, cache.diagnostics().lastOutcome)
        verify(exactly = 0) { receipts.recordDeferred(any(), any()) }
        assertTrue("a rotation that happened has nothing to catch up on", waitingCatchUp().isEmpty())
    }

    @Test
    fun `an offline run with nothing saved ends quietly and the next connected run fetches`() = runBlocking {
        networkState = RotationNetworkState(connected = false, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) { repo.getWallhaven(any(), any(), any(), any()) }
        coVerify(exactly = 0) {
            applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { applier.downloadToFile(any(), any()) }
        verify(exactly = 1) { receipts.recordDeferred(AutoWallpaperWorker.WORK_NAME, any()) }
        verify(exactly = 0) { receipts.recordWorkerResult(any(), any(), any()) }
        verify(exactly = 0) { receipts.recordRetry(any(), any(), any()) }
        verify(exactly = 0) { receipts.recordFailure(any(), any(), any()) }
        assertEquals("a run that fetched nothing isn't counted as one that did", 0, cache.diagnostics().misses)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("nobody asked for this run, so nothing is shown", ShadowToast.getLatestToast())
        // WorkManager does the waiting: the catch-up holds the network constraint the run gave up.
        assertEquals(NetworkType.CONNECTED, waitingCatchUp().single().constraints.requiredNetworkType)

        networkState = RotationNetworkState(connected = true, metered = false)
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(first.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        assertTrue("the change the catch-up was waiting to make has happened", waitingCatchUp().isEmpty())
    }

    @Test
    fun `Wi-Fi only on mobile data fetches nothing and waits for an unmetered network`() = runBlocking {
        prefs.setAutoWallpaperRequiresWiFiOnly(true)
        networkState = RotationNetworkState(connected = true, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) { repo.getWallhaven(any(), any(), any(), any()) }
        coVerify(exactly = 0) {
            applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { applier.downloadToFile(any(), any()) }
        verify(exactly = 1) {
            receipts.recordDeferred(
                AutoWallpaperWorker.WORK_NAME,
                rotationHoldReason(RotationNetworkAccess.WAITING_FOR_WIFI),
            )
        }
        assertEquals(NetworkType.UNMETERED, waitingCatchUp().single().constraints.requiredNetworkType)
    }

    @Test
    fun `Wi-Fi only on mobile data applies the saved wallpaper and saves nothing new`() = runBlocking {
        prefs.setAutoWallpaperRequiresWiFiOnly(true)
        runWorker()
        val savedFile = cache.peek(slot)!!.file
        // Only the worker's own check sees mobile data here, so it alone has to stop the refill.
        networkState = RotationNetworkState(connected = true, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                savedFile.absolutePath, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 1) { repo.getWallhaven(any(), any(), any(), any()) }
        coVerify(exactly = 1) { applier.downloadToFile(any(), any()) }
        // Its thumbnail isn't saved with it, so the widget's colors have to do without.
        coVerify(exactly = 1) { history.record(second, WallpaperTarget.BOTH, any(), allowNetwork = false) }
        assertNull(cache.peek(slot))
        assertEquals(RotationPrefetchOutcome.DEFERRED_METERED, cache.diagnostics().lastOutcome)
    }

    @Test
    fun `the change is announced before the next wallpaper downloads`() = runBlocking {
        val notifications = shadowOf(context.getSystemService(NotificationManager::class.java))
        val shownDuringDownload = mutableListOf<Boolean>()
        coEvery { applier.downloadToFile(any(), any()) } coAnswers {
            shownDuringDownload += notifications.getNotification(RotationChangeNotification.NOTIFICATION_ID) != null
            secondArg<File>().writeBytes(ByteArray(64))
            Result.success(64L)
        }

        runWorker()

        assertEquals(listOf(true), shownDuringDownload)
    }

    @Test
    fun `a tap with nothing saved and no connection says so and still catches up later`() = runBlocking {
        networkState = RotationNetworkState(connected = false, metered = true)

        val result = runWorker(
            workDataOf(
                AutoWallpaperWorker.RECEIPT_WORK_NAME_KEY to RotationTriggerService.WORK_NAME,
                AutoWallpaperWorker.TRIGGERED_ROTATION_KEY to true,
                AutoWallpaperWorker.RESTART_COUNTDOWN_KEY to true,
            ),
        )

        assertEquals(ListenableWorker.Result.success(), result)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(context.getString(R.string.rotation_waiting_offline), ShadowToast.getTextOfLatestToast())
        verify(exactly = 1) { receipts.recordDeferred(RotationTriggerService.WORK_NAME, any()) }
        assertEquals(1, waitingCatchUp().size)
    }

    @Test
    fun `a catch-up that is held again does not queue another`() = runBlocking {
        networkState = RotationNetworkState(connected = false, metered = true)

        val result = runWorker(workDataOf(AutoWallpaperWorker.CATCH_UP_KEY to true))

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 0) { repo.getWallhaven(any(), any(), any(), any()) }
        verify(exactly = 1) { receipts.recordDeferred(AutoWallpaperWorker.CATCH_UP_WORK_NAME, any()) }
        verify(exactly = 0) { receipts.recordDeferred(AutoWallpaperWorker.WORK_NAME, any()) }
        assertTrue(waitingCatchUp().isEmpty())
    }

    @Test
    fun `a catch-up that changes the wallpaper settles its caller's row as well as its own`() = runBlocking {
        val result = runWorker(
            workDataOf(
                AutoWallpaperWorker.RECEIPT_WORK_NAME_KEY to RotationTriggerService.WORK_NAME,
                AutoWallpaperWorker.CATCH_UP_KEY to true,
            ),
        )

        assertEquals(ListenableWorker.Result.success(), result)
        verify(exactly = 1) {
            receipts.recordWorkerResult(AutoWallpaperWorker.CATCH_UP_WORK_NAME, ListenableWorker.Result.success(), any())
        }
        verify(exactly = 1) { receipts.recordSuccess(RotationTriggerService.WORK_NAME) }
    }

    @Test
    fun `favorites rotate through the pictures already on the phone when there is no connection`() = runBlocking {
        val onlineOnly = wallpaper("f1")
        val keptOffline = wallpaper("f2")
        val downloaded = wallpaper("f3")
        val offlineCopy = localPicture("f2")
        val download = localPicture("f3")
        every { favorites.getWallpapers() } returns flowOf(
            listOf(
                onlineOnly.asFavorite(),
                keptOffline.asFavorite().copy(offlinePath = offlineCopy),
                downloaded.asFavorite(),
            ),
        )
        every { downloads.getByType("WALLPAPER") } returns flowOf(listOf(downloaded.asDownload(download)))
        prefs.setSchedulerSource("favorites")
        networkState = RotationNetworkState(connected = false, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(offlineCopy, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 1) {
            applier.applyByLocator(download, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { applier.downloadToFile(any(), any()) }
        verify(exactly = 0) { receipts.recordDeferred(any(), any()) }
        assertTrue("both rotations happened, so nothing waits", waitingCatchUp().isEmpty())
        // Everything on the phone has been shown once. The oldest comes round again.
        assertEquals(ListenableWorker.Result.success(), runWorker())
        coVerify(exactly = 2) {
            applier.applyByLocator(offlineCopy, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 1) {
            history.record(
                match { it.remoteFullUrl == downloaded.fullUrl },
                WallpaperTarget.BOTH,
                any(),
                allowNetwork = false,
            )
        }
    }

    @Test
    fun `patterns rotate with no connection, no source and nothing saved ahead`() = runBlocking {
        val drawn = wallpaper("pattern-1").copy(source = ContentSource.PROCEDURAL, fullUrl = localPicture("pattern-1"))
        coEvery { patterns.next() } returns drawn
        prefs.setSchedulerSource(WALLPAPER_SOURCE_PATTERNS)
        networkState = RotationNetworkState(connected = false, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(drawn.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 1) { history.record(match { it.source == ContentSource.PROCEDURAL }, WallpaperTarget.BOTH) }
        coVerify(exactly = 1) { patterns.next() }
        coVerify(exactly = 0) { applier.downloadToFile(any(), any()) }
        assertTrue("nothing waits for a connection", waitingCatchUp().isEmpty())
    }

    @Test
    fun `the user's own sources rotate while they're on and ask nothing once paused`() = runBlocking {
        val mine = wallpaper("own-1").copy(source = ContentSource.SELF_HOSTED)
        coEvery { ownSources.getWallpapers() } returns
            SearchResult(items = listOf(mine), totalCount = 1, currentPage = 1, hasMore = false)
        prefs.saveOwnSource(OwnSource("a", "https://nas.example.test/walls/"), password = "")
        prefs.setOwnSourcesSwitchedOn(true)
        prefs.setSchedulerSource(WALLPAPER_SOURCE_OWN)
        try {
            assertEquals(ListenableWorker.Result.success(), runWorker())
            coVerify(exactly = 1) { history.record(match { it.source == ContentSource.SELF_HOSTED }, WallpaperTarget.BOTH) }

            clearMocks(ownSources, history, answers = false)
            prefs.setOwnSourcesSwitchedOn(false)
            assertEquals(ListenableWorker.Result.success(), runWorker())
            coVerify(exactly = 0) { ownSources.getWallpapers() }
            coVerify(exactly = 0) { history.record(any(), any(), any(), any()) }
        } finally {
            prefs.removeOwnSource("a")
        }
    }

    @Test
    fun `a collection rotates offline from a batch download and skips a file that's gone`() = runBlocking {
        val missing = wallpaper("a1")
        val downloaded = wallpaper("a2")
        val download = localPicture("a2")
        every { collections.getItems(7L) } returns
            flowOf(listOf(missing, downloaded).map { it.inCollection(7L) })
        every { downloads.getByType("WALLPAPER") } returns flowOf(
            listOf(
                missing.asDownload(Uri.fromFile(File(temp.root, "deleted.jpg")).toString()),
                downloaded.asDownload(download).copy(
                    id = downloadHistoryId("WALLPAPER", buildBatchDownloadId(downloaded)),
                ),
            ),
        )
        prefs.setSchedulerSource("collection")
        prefs.setSchedulerCollection(7L)
        prefs.setAutoWallpaperRequiresWiFiOnly(true)
        // Wi-Fi only on mobile data holds back the same way as no connection at all.
        networkState = RotationNetworkState(connected = true, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(download, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any())
        }
        verify(exactly = 0) { receipts.recordDeferred(any(), any()) }
    }

    @Test
    fun `a collection with nothing on the phone still waits for a connection`() = runBlocking {
        every { collections.getItems(7L) } returns flowOf(listOf(wallpaper("a1").inCollection(7L)))
        prefs.setSchedulerSource("collection")
        prefs.setSchedulerCollection(7L)
        networkState = RotationNetworkState(connected = false, metered = true)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { repo.getDiscover(any(), any()) }
        verify(exactly = 1) { receipts.recordDeferred(AutoWallpaperWorker.WORK_NAME, any()) }
        assertEquals(1, waitingCatchUp().size)
    }

    @Test
    fun `a picture saved from one collection is not applied after a switch to another`() = runBlocking {
        val old = listOf("a1", "a2", "a3").map { wallpaper(it) }
        val chosen = listOf("b1", "b2", "b3").map { wallpaper(it) }
        every { collections.getItems(7L) } returns flowOf(old.map { it.inCollection(7L) })
        every { collections.getItems(8L) } returns flowOf(chosen.map { it.inCollection(8L) })
        prefs.setSchedulerSource("collection")
        prefs.setSchedulerCollection(7L)
        runWorker()
        val saved = cache.peek(collectionSlot("7"))!!
        assertEquals("a2", saved.wallpaper.id)

        prefs.setSchedulerCollection(8L)
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(
                saved.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 0) { history.record(match { it.id == "a2" }, any(), any(), any()) }
        coVerify(exactly = 1) {
            applier.applyByLocator(
                chosen[0].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals(0, cache.diagnostics().hits)
        assertEquals("b2", cache.peek(collectionSlot("8"))?.wallpaper?.id)
    }

    @Test
    fun `a picture taken out of the collection since it was saved is not applied`() = runBlocking {
        val pictures = listOf("a1", "a2", "a3").map { wallpaper(it) }
        every { collections.getItems(7L) } returns flowOf(pictures.map { it.inCollection(7L) })
        prefs.setSchedulerSource("collection")
        prefs.setSchedulerCollection(7L)
        runWorker()
        val saved = cache.peek(collectionSlot("7"))!!
        assertEquals("a2", saved.wallpaper.id)
        every { collections.getItems(7L) } returns
            flowOf(listOf(pictures[0], pictures[2]).map { it.inCollection(7L) })

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(
                saved.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 0) { history.record(match { it.id == "a2" }, any(), any(), any()) }
        coVerify(exactly = 1) {
            applier.applyByLocator(
                pictures[2].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals(0, cache.diagnostics().hits)
        assertNull(cache.peek(collectionSlot("7")))
    }

    @Test
    fun `a picture still in the collection applies from its saved file`() = runBlocking {
        val pictures = listOf("a1", "a2", "a3").map { wallpaper(it) }
        every { collections.getItems(7L) } returns flowOf(pictures.map { it.inCollection(7L) })
        prefs.setSchedulerSource("collection")
        prefs.setSchedulerCollection(7L)
        runWorker()
        val saved = cache.peek(collectionSlot("7"))!!

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                saved.file.absolutePath, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 1) { history.record(match { it.id == "a2" }, WallpaperTarget.BOTH) }
        assertEquals(1, cache.diagnostics().hits)
    }

    @Test
    fun `a picture no longer a favorite is not applied from what was saved`() = runBlocking {
        val pictures = listOf("f1", "f2", "f3").map { wallpaper(it) }
        every { favorites.getWallpapers() } returns flowOf(pictures.map { it.asFavorite() })
        prefs.setSchedulerSource("favorites")
        runWorker()
        val saved = cache.peek(rotationPrefetchSlot("favorites", WallpaperTarget.BOTH))!!
        assertEquals("f2", saved.wallpaper.id)
        every { favorites.getWallpapers() } returns flowOf(listOf(pictures[0], pictures[2]).map { it.asFavorite() })

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(
                saved.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 0) { history.record(match { it.id == "f2" }, any(), any(), any()) }
        coVerify(exactly = 1) {
            applier.applyByLocator(
                pictures[2].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals(0, cache.diagnostics().hits)
    }

    @Test
    fun `a saved video is never picked when rotating through favorites`() = runBlocking {
        val pictures = listOf("f1", "f2", "f3").map { wallpaper(it) }
        val video = FavoriteEntity(
            id = "yt_dQw4w9WgXcQ",
            source = "YOUTUBE",
            type = "VIDEO",
            thumbnailUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            fullUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            name = "Neon rain loop",
        )
        every { favorites.getWallpapers() } returns flowOf(pictures.map { it.asFavorite() })
        every { favorites.getVideos() } returns flowOf(listOf(video))
        // The newest favorite is the video, so a rotation reading every favorite would start with it.
        every { favorites.getAll() } returns flowOf(listOf(video) + pictures.map { it.asFavorite() })
        prefs.setSchedulerSource("favorites")

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                pictures[0].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals("f2", cache.peek(rotationPrefetchSlot("favorites", WallpaperTarget.BOTH))!!.wallpaper.id)

        // The next turn uses the picture saved ahead and saves another. The video is never one of them.
        assertEquals(ListenableWorker.Result.success(), runWorker())

        verify(exactly = 0) { favorites.getAll() }
        verify(exactly = 0) { favorites.getVideos() }
        coVerify(exactly = 0) {
            applier.applyByLocator(video.fullUrl, any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        coVerify(exactly = 0) { applier.downloadToFile(video.fullUrl, any()) }
        coVerify(exactly = 0) { history.record(match { it.id == video.id }, any(), any(), any()) }
    }

    @Test
    fun `an emptied collection rotates through Discover and the two never mix`() = runBlocking {
        val pictures = listOf("a1", "a2", "a3").map { wallpaper(it) }
        val discover = listOf("d1", "d2", "d3").map { wallpaper(it) }
        every { collections.getItems(7L) } returns flowOf(pictures.map { it.inCollection(7L) })
        coEvery { repo.getDiscover(any(), any()) } returns
            SearchResult(discover, totalCount = 3, currentPage = 1, hasMore = false)
        prefs.setSchedulerSource("collection")
        prefs.setSchedulerCollection(7L)
        runWorker()
        val fromCollection = cache.peek(collectionSlot("7"))!!
        assertEquals("a2", fromCollection.wallpaper.id)

        // Everything is taken out. The rotation falls back to Discover, and a2 is no longer wanted.
        every { collections.getItems(7L) } returns flowOf(emptyList())
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(
                fromCollection.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 1) {
            applier.applyByLocator(
                discover[0].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        val fromDiscover = cache.peek(collectionSlot("7:discover"))!!
        assertEquals("d2", fromDiscover.wallpaper.id)

        // Pictures go back in. What Discover saved in the meantime isn't one of them.
        val added = listOf("c1", "c2").map { wallpaper(it) }
        every { collections.getItems(7L) } returns flowOf(added.map { it.inCollection(7L) })
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(
                fromDiscover.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 0) {
            applier.applyByLocator(
                fromCollection.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 1) {
            applier.applyByLocator(
                added[0].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals(0, cache.diagnostics().hits)
    }

    @Test
    fun `a saved Discover picture from a provider switched off since is not applied`() = runBlocking {
        val shown = wallpaper("w1")
        val fromPexels = wallpaper("p1").copy(source = ContentSource.PEXELS)
        val next = wallpaper("w2")
        coEvery { repo.getDiscover(any(), any()) } returns
            SearchResult(listOf(shown, fromPexels, next), totalCount = 3, currentPage = 1, hasMore = false)
        prefs.setSchedulerSource("discover")
        runWorker()
        val saved = cache.peek(rotationPrefetchSlot("discover", WallpaperTarget.BOTH))!!
        assertEquals("p1", saved.wallpaper.id)

        // Pexels is switched off. Discover stops returning its pictures, and the saved one goes too.
        prefs.setPexelsProviderEnabled(false)
        coEvery { repo.getDiscover(any(), any()) } returns
            SearchResult(listOf(shown, next), totalCount = 2, currentPage = 1, hasMore = false)
        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 0) {
            applier.applyByLocator(
                saved.file.absolutePath, any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        coVerify(exactly = 0) { history.record(match { it.id == "p1" }, any(), any(), any()) }
        coVerify(exactly = 1) {
            applier.applyByLocator(
                next.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals(0, cache.diagnostics().hits)
    }

    @Test
    fun `a saved Discover picture from a provider still on applies from its file`() = runBlocking {
        val shown = wallpaper("w1")
        val fromPexels = wallpaper("p1").copy(source = ContentSource.PEXELS)
        coEvery { repo.getDiscover(any(), any()) } returns
            SearchResult(listOf(shown, fromPexels, wallpaper("w2")), totalCount = 3, currentPage = 1, hasMore = false)
        prefs.setSchedulerSource("discover")
        runWorker()
        val saved = cache.peek(rotationPrefetchSlot("discover", WallpaperTarget.BOTH))!!
        // Another provider going off is nothing to a Pexels picture.
        prefs.setWallhavenProviderEnabled(false)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                saved.file.absolutePath, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals(1, cache.diagnostics().hits)
    }

    @Test
    fun `a favorite saved ahead applies whatever its provider's switch says`() = runBlocking {
        val pictures = listOf("f1", "f2", "f3").map { wallpaper(it).copy(source = ContentSource.PEXELS) }
        every { favorites.getWallpapers() } returns flowOf(pictures.map { it.asFavorite() })
        prefs.setSchedulerSource("favorites")
        runWorker()
        val saved = cache.peek(rotationPrefetchSlot("favorites", WallpaperTarget.BOTH))!!
        prefs.setPexelsProviderEnabled(false)

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                saved.file.absolutePath, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
    }

    @Test
    fun `a source stored as reddit rotates through Discover`() = runBlocking {
        val discover = listOf("d1", "d2", "d3").map { wallpaper(it) }
        coEvery { repo.getDiscover(any(), any()) } returns
            SearchResult(discover, totalCount = 3, currentPage = 1, hasMore = false)
        prefs.setSchedulerSource("reddit")

        assertEquals(ListenableWorker.Result.success(), runWorker())

        coVerify(exactly = 1) {
            applier.applyByLocator(
                discover[0].fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        // Saved ahead under Discover's name, the one the next run looks under.
        assertEquals("d2", cache.peek(rotationPrefetchSlot("discover", WallpaperTarget.BOTH))?.wallpaper?.id)
    }

    @Test
    fun `an automation's collection goes on the screen it named and the saved wallpaper waits its turn`() = runBlocking {
        runWorker()
        val savedAhead = cache.peek(slot)!!
        val picked = wallpaper("c1")
        every { collections.getItems(7L) } returns flowOf(listOf(picked.inCollection(7L)))

        val result = runWorker(
            workDataOf(
                AutoWallpaperWorker.REQUESTED_COLLECTION_KEY to 7L,
                AutoWallpaperWorker.REQUESTED_TARGET_KEY to WallpaperTarget.LOCK.name,
            ),
        )

        assertEquals(ListenableWorker.Result.success(), result)
        coVerify(exactly = 1) {
            applier.applyByLocator(
                picked.fullUrl, WallpaperTarget.LOCK, any(), any(), any(), any(), any(), any(), any(), any(),
            )
        }
        assertEquals("the user's own next wallpaper is still there", savedAhead.wallpaper, cache.peek(slot)?.wallpaper)
        assertTrue(savedAhead.file.exists())
    }

    @Test
    fun `an automation's collection keeps its credit and leaves the shared no-repeat list alone`() = runBlocking {
        val older = wallpaper("c1").inCollection(7L).copy(uploaderName = "Ann", license = "CC BY 4.0")
        val newer = wallpaper("c2").inCollection(7L)
        every { collections.getItems(7L) } returns flowOf(listOf(newer, older))
        // Both were shown already, and so was one from the user's own rotation.
        listOf(wallpaper("c1"), first, wallpaper("c2")).forEach { prefs.addRecentRotationId(it.stableKey()) }

        runWorker(workDataOf(AutoWallpaperWorker.REQUESTED_COLLECTION_KEY to 7L))

        coVerify(exactly = 1) {
            history.record(
                match { it.id == "c1" && it.uploaderName == "Ann" && it.license == "CC BY 4.0" },
                any(),
                any(),
                any(),
            )
        }
        assertTrue("the user's own rotation keeps its place", first.stableKey() in prefs.getRecentRotationIds())
    }

    @Test
    fun `an automation's change that can't reach the source isn't tried again hours later`() = runBlocking {
        coEvery { repo.getWallhaven(any(), any(), any(), any()) } throws java.io.IOException("reset")

        val result = runWorker(workDataOf(AutoWallpaperWorker.REQUESTED_TARGET_KEY to WallpaperTarget.LOCK.name))

        assertEquals(ListenableWorker.Result.failure(), result)
        verify(exactly = 1) { receipts.recordFailure(AutoWallpaperWorker.WORK_NAME, "IOException", any()) }
        assertEquals("a scheduled run still tries again", ListenableWorker.Result.retry(), runWorker())
    }

    @Test
    fun `a collection that isn't there changes nothing and isn't tried again`() = runBlocking {
        every { collections.getItems(99L) } returns flowOf(emptyList())

        val result = runWorker(workDataOf(AutoWallpaperWorker.REQUESTED_COLLECTION_KEY to 99L))

        assertEquals(ListenableWorker.Result.failure(), result)
        assertNothingApplied()
        coVerify(exactly = 0) { repo.getDiscover(any(), any()) }
    }

    @Test
    fun `a pause holds what runs on its own and nothing somebody asked for`() = runBlocking {
        ExternalAutomationGate.setRotationPaused(context, true)
        try {
            assertEquals(ListenableWorker.Result.success(), runWorker())
            assertEquals(
                ListenableWorker.Result.success(),
                runWorker(workDataOf(AutoWallpaperWorker.TRIGGERED_ROTATION_KEY to true)),
            )
            assertNothingApplied()
            verify(exactly = 2) { receipts.recordDeferred(any(), ROTATION_HOLD_PAUSED) }

            runWorker(workDataOf(AutoWallpaperWorker.RESTART_COUNTDOWN_KEY to true))
            coVerify(exactly = 1) {
                applier.applyByLocator(
                    first.fullUrl, WallpaperTarget.BOTH, any(), any(), any(), any(), any(), any(), any(), any(),
                )
            }
        } finally {
            ExternalAutomationGate.setRotationPaused(context, false)
        }
    }

    private fun assertNothingApplied() = coVerify(exactly = 0) {
        applier.applyByLocator(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
    }

    private fun collectionSlot(contents: String) =
        rotationPrefetchSlot("collection", WallpaperTarget.BOTH, contents)

    private fun Wallpaper.inCollection(collectionId: Long) = WallpaperCollectionItemEntity(
        collectionId = collectionId,
        wallpaperId = id,
        thumbnailUrl = thumbnailUrl,
        fullUrl = fullUrl,
        source = source.name,
        width = width,
        height = height,
    )

    private fun Wallpaper.asFavorite() = FavoriteEntity(
        id = id,
        source = source.name,
        type = "WALLPAPER",
        thumbnailUrl = thumbnailUrl,
        fullUrl = fullUrl,
        width = width,
        height = height,
    )

    private fun Wallpaper.asDownload(localPath: String) = DownloadEntity(
        id = downloadHistoryId("WALLPAPER", stableKey()),
        source = source.name,
        type = "WALLPAPER",
        localPath = localPath,
    )

    private fun localPicture(name: String): String {
        val file = File(temp.root, "$name.jpg").apply { writeBytes(ByteArray(8) { 1 }) }
        return Uri.fromFile(file).toString()
    }

    private fun waitingCatchUp(): List<WorkInfo> =
        WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(AutoWallpaperWorker.CATCH_UP_WORK_NAME)
            .get()
            .filter { it.state == WorkInfo.State.ENQUEUED }

    private suspend fun runWorker(input: Data = Data.EMPTY): ListenableWorker.Result =
        TestListenableWorkerBuilder<AutoWallpaperWorker>(context)
            .setInputData(input)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = AutoWallpaperWorker(
                        appContext,
                        workerParameters,
                        wallpaperRepo = repo,
                        favoritesRepo = favorites,
                        collectionRepo = collections,
                        rotationExclusions = exclusions,
                        wallpaperApplier = applier,
                        historyManager = history,
                        prefs = prefs,
                        localWallpaperCatalog = mockk(relaxed = true),
                        receiptStore = receipts,
                        prefetch = cache,
                        network = RotationNetworkGate { networkState },
                        downloadDao = downloads,
                        patterns = patterns,
                        ownSources = ownSources,
                    )
                },
            )
            .build()
            .doWork()

    private fun wallpaper(id: String) = Wallpaper(
        id = id,
        source = ContentSource.WALLHAVEN,
        thumbnailUrl = "https://example.test/$id-thumb.jpg",
        fullUrl = "https://example.test/$id.jpg",
        width = 1080,
        height = 2400,
    )
}
