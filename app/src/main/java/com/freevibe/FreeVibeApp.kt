package com.freevibe

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.annotation.ExperimentalCoilApi
import coil3.memoryCacheMaxSizePercentWhileInBackground
import coil3.request.crossfade
import com.freevibe.data.legal.isProviderAvailableInCurrentArtifact
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.remote.DefaultRequestPurposeInterceptor
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.service.NotificationChannels
import com.freevibe.service.CrashDiagnosticsCollector
import com.freevibe.service.CrashDiagnosticsText
import com.freevibe.service.AppCheckInstaller
import com.freevibe.service.DownloadManager
import com.freevibe.service.OfflineFavoritesManager
import com.freevibe.service.PathBackedRecordReconciler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

internal const val IMAGE_MEMORY_CACHE_MAX_FRACTION = 0.125
internal const val IMAGE_MEMORY_CACHE_BACKGROUND_FRACTION = 0.15

@HiltAndroidApp
class FreeVibeApp : Application(), Configuration.Provider, SingletonImageLoader.Factory {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var wallpaperCacheManager: WallpaperCacheManager

    @Inject
    lateinit var offlineFavoritesManager: OfflineFavoritesManager

    @Inject
    lateinit var systemThemeListener: com.freevibe.service.SystemThemeListener

    @Inject
    lateinit var pathBackedRecordReconciler: PathBackedRecordReconciler

    @Inject
    lateinit var ytDlpUpdateManager: dagger.Lazy<com.freevibe.service.YtDlpUpdateManager>

    @Inject
    lateinit var downloadManager: dagger.Lazy<DownloadManager>

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    @OptIn(ExperimentalCoilApi::class)
    override fun newImageLoader(context: android.content.Context): ImageLoader = ImageLoader.Builder(context)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = {
                        okHttpClient.newBuilder()
                            .apply { interceptors().add(0, DefaultRequestPurposeInterceptor(RequestPurpose.IMAGE)) }
                            .build()
                    },
                ),
            )
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                add(AnimatedImageDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        .memoryCache {
            MemoryCache.Builder()
                // Wallpaper grids can keep several screen-sized bitmaps alive outside Coil.
                // Bound Coil to 12.5% so scrolling has headroom for Compose and decoders.
                .maxSizePercent(context, IMAGE_MEMORY_CACHE_MAX_FRACTION)
                .build()
        }
        // Shrink the bitmap cache to 15% of its max while backgrounded so a wallpaper app
        // that holds many large images does not retain foreground-sized RAM off-screen.
        .memoryCacheMaxSizePercentWhileInBackground(IMAGE_MEMORY_CACHE_BACKGROUND_FRACTION)
        .diskCache {
            DiskCache.Builder()
                .directory(File(context.cacheDir, "coil_cache").toOkioPath())
                .maxSizeBytes(256L * 1024 * 1024) // 256 MB — wallpaper app needs generous image cache
                .build()
        }
        .crossfade(true)
        .build()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) installStrictMode()
        setupCrashLogging()
        installAppCheck()
        NotificationChannels.createAll(this)
        evictStaleCaches()
        startSystemThemeListener()
        retireLegacyProviderCredentials()
        initYtDlp()
        enqueueAuraOriginalsDownload()
        reconcileSoundProfileWork()
        reconcileWallpaperPackWork()
        publishWidgetPreview()
        reconcileRotationTriggers()
        relaxRotationNetworkConstraint()
        restoreUnfinishedDownloads()
    }

    private fun installStrictMode() {
        android.os.StrictMode.setThreadPolicy(
            android.os.StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .detectNetwork()
                .penaltyLog()
                .build(),
        )
        android.os.StrictMode.setVmPolicy(
            android.os.StrictMode.VmPolicy.Builder()
                .detectLeakedClosableObjects()
                .detectActivityLeaks()
                .apply { if (android.os.Build.VERSION.SDK_INT >= 37) detectImplicitUriPermissionGrant() }
                .penaltyLog()
                .build(),
        )
    }

    private fun installAppCheck() {
        try {
            AppCheckInstaller.install(this)
        } catch (e: Exception) {
            Log.w("FreeVibeApp", "App Check init failed: ${e.javaClass.simpleName}")
        }
    }

    /**
     * NX-6: on cold start, read the rotate-on-unlock + rotate-on-screen-off prefs
     * and reconcile the foreground [RotationTriggerService]. The service stays
     * idle (no notification, no work) until at least one trigger is opted in.
     * Settings UI calls [RotationTriggerService.reconcile] directly on toggle.
     */
    private fun reconcileRotationTriggers() {
        appScope.launch {
            try {
                val prefs = com.freevibe.data.local.PreferencesManager(this@FreeVibeApp)
                val unlock = prefs.rotateOnUnlock.first()
                val screenOff = prefs.rotateOnScreenOff.first()
                if (unlock || screenOff) {
                    com.freevibe.service.RotationTriggerService.reconcile(
                        this@FreeVibeApp, unlock = unlock, screenOff = screenOff,
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "Rotation trigger reconcile failed: ${e.message}")
            }
        }
    }

    /**
     * Building the manager is what brings back the downloads the last process left unfinished, so
     * it happens now and not when a screen first asks for one.
     */
    private fun restoreUnfinishedDownloads() {
        appScope.launch { downloadManager.get() }
    }

    /**
     * Rotation scheduled before this build still waits on a WorkManager network constraint, which
     * keeps a wallpaper saved ahead of time from applying offline. Re-arms it once without one.
     */
    private fun relaxRotationNetworkConstraint() {
        appScope.launch {
            com.freevibe.service.AutoWallpaperWorker.relaxStoredNetworkConstraint(this@FreeVibeApp)
        }
    }

    /**
     * With the sound profile switch on, makes the 15 minute worker match what the profiles can do:
     * scheduled when one can change a sound (an import may have brought it in), cancelled when
     * none can (builds before the editor scheduled it with nothing to apply). Off means no work
     * exists, so nothing is touched.
     */
    private fun reconcileSoundProfileWork() {
        appScope.launch {
            try {
                val prefs = com.freevibe.data.local.PreferencesManager(this@FreeVibeApp)
                if (!prefs.soundProfilesEnabled.first()) return@launch
                val profiles = com.freevibe.service.parseProfiles(prefs.soundProfilesJson.first())
                com.freevibe.service.SoundProfileWorker.sync(
                    this@FreeVibeApp,
                    com.freevibe.service.soundProfilesNeedWorker(enabled = true, profiles = profiles),
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "Sound profile reconcile failed: ${e.message}")
            }
        }
    }

    /** The same start-up repair for the 24H pack, which had none and could stay unscheduled for good. */
    private fun reconcileWallpaperPackWork() {
        appScope.launch {
            try {
                com.freevibe.service.reconcileWallpaperPackSchedule(
                    this@FreeVibeApp,
                    com.freevibe.data.local.PreferencesManager(this@FreeVibeApp),
                )
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "24H pack reconcile failed: ${e.message}")
            }
        }
    }

    private fun retireLegacyProviderCredentials() {
        appScope.launch {
            try {
                com.freevibe.data.local.PreferencesManager(this@FreeVibeApp)
                    .retireLegacyProviderCredentials()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "Legacy credential cleanup failed", e)
            }
        }
    }

    /**
     * Roadmap N-5: schedule the Aura Originals CC0 sound pack download on Wi-Fi.
     * Worker is enqueued every cold start with KEEP policy, so existing successful
     * downloads aren't redone and the pack converges idempotently.
     */
    private fun enqueueAuraOriginalsDownload() {
        try {
            com.freevibe.service.AuraOriginalsDownloader.enqueue(this)
        } catch (e: Exception) {
            // Must never crash app startup on a WorkManager queue failure.
            if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "AuraOriginals enqueue failed: ${e.message}")
        }
    }

    private fun publishWidgetPreview() {
        appScope.launch {
            try {
                com.freevibe.widget.WidgetPreviewPublisher.publishIfNeeded(this@FreeVibeApp)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "Widget preview publish failed", e)
            }
        }
    }

    private fun initYtDlp() {
        if (!isProviderAvailableInCurrentArtifact(ContentSource.YOUTUBE)) return
        appScope.launch {
            try {
                ytDlpUpdateManager.get().startRuntime()
                if (BuildConfig.DEBUG) Log.d("AuraApp", "yt-dlp initialized")
            } catch (e: Throwable) {
                // Must catch CancellationException-as-Throwable here? Throwable catches it, but
                // we never cancel appScope before process death, so swallowing is OK. We do NOT
                // rethrow: init-failure of yt-dlp should degrade the YouTube tab, not kill the app.
                if (BuildConfig.DEBUG) Log.e("AuraApp", "yt-dlp init failed: ${e.message}")
            }
        }
    }


    private fun setupCrashLogging() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val logFile = File(filesDir, CrashDiagnosticsCollector.CRASH_LOG_FILE_NAME)
                val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
                logFile.appendText(
                    CrashDiagnosticsText.formatCrashEntry(timestamp, thread.name, throwable),
                    Charsets.UTF_8,
                )
                // Keep log file reasonable (max 500KB) — trim tail without full read
                if (logFile.length() > 512_000) {
                    try {
                        java.io.RandomAccessFile(logFile, "r").use { raf ->
                            val keepBytes = 256_000
                            val skipTo = raf.length() - keepBytes
                            raf.seek(skipTo.coerceAtLeast(0))
                            val tail = ByteArray(keepBytes.coerceAtMost(raf.length().toInt()))
                            raf.readFully(tail)
                            logFile.writeBytes(tail)
                        }
                    } catch (_: Exception) {}
                }
            } catch (_: Exception) {
                // Don't let crash logging itself crash
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }

    private fun evictStaleCaches() {
        appScope.launch {
            try {
                wallpaperCacheManager.evictExpired()
                offlineFavoritesManager.pruneOrphans()
                pathBackedRecordReconciler.reconcile()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "Cache eviction failed", e)
            }
        }
    }

    private fun startSystemThemeListener() {
        appScope.launch {
            try {
                systemThemeListener.startListening()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // Dark/light mode auto-switch is optional; never crash on startup
                if (BuildConfig.DEBUG) Log.w("FreeVibeApp", "System theme listener failed", e)
            }
        }
    }
}
