package com.freevibe.service

import android.content.Context
import com.freevibe.di.IoDispatcher
import com.yausername.youtubedl_android.YoutubeDL
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipFile
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class YtDlpUpdateStatus {
    NEVER_RUN,
    CHECKING,
    ALREADY_UP_TO_DATE,
    UPDATED_PENDING_VALIDATION,
    VALIDATED,
    ROLLED_BACK,
    FAILED,
}

enum class YtDlpUpdateConsent {
    REPOSITORY_CHECKS_BYPASS_CONFIRMED,
}

data class YtDlpUpdateSnapshot(
    val activeVersion: String? = null,
    val activeVersionName: String? = null,
    val lastStatus: YtDlpUpdateStatus = YtDlpUpdateStatus.NEVER_RUN,
    val lastAttemptAtMs: Long = 0L,
    val lastSuccessAtMs: Long = 0L,
    val lastError: String? = null,
    val pendingValidation: Boolean = false,
    val rollbackAvailable: Boolean = false,
)

data class YtDlpUpdateResult(
    val status: YtDlpUpdateStatus,
    val snapshot: YtDlpUpdateSnapshot,
)

internal interface YtDlpRuntime {
    fun init(context: Context)
    fun updateStable(context: Context): YoutubeDL.UpdateStatus?
    fun version(context: Context): String?
    fun versionName(context: Context): String?
    fun initYtDlp(context: Context, runtimeDir: File)
    fun openBundled(context: Context): InputStream
}

private object RealYtDlpRuntime : YtDlpRuntime {
    override fun init(context: Context) {
        YoutubeDL.getInstance().init(context)
    }

    override fun updateStable(context: Context): YoutubeDL.UpdateStatus? =
        YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)

    override fun version(context: Context): String? =
        runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

    override fun versionName(context: Context): String? =
        runCatching { YoutubeDL.getInstance().versionName(context) }.getOrNull()

    override fun initYtDlp(context: Context, runtimeDir: File) {
        YoutubeDL.getInstance().init_ytdlp(context, runtimeDir)
    }

    override fun openBundled(context: Context): InputStream =
        context.resources.openRawResource(com.freevibe.R.raw.ytdlp)
}

@Singleton
class YtDlpUpdateManager @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    @Volatile
    internal var runtime: YtDlpRuntime = RealYtDlpRuntime

    private val mutex = Mutex()
    private val metadataPrefs by lazy {
        context.getSharedPreferences(METADATA_PREFS, Context.MODE_PRIVATE)
    }
    private val libraryPrefs by lazy {
        context.getSharedPreferences(LIBRARY_PREFS, Context.MODE_PRIVATE)
    }

    private val _changes = MutableStateFlow(0L)

    /** Ticks after every status write, so a screen that's already open can read the new [snapshot]. */
    val changes: StateFlow<Long> = _changes.asStateFlow()

    fun snapshot(): YtDlpUpdateSnapshot = readSnapshot()

    /**
     * Starts the wrapper on the newest yt-dlp this phone has.
     *
     * The wrapper copies its file only when there isn't one yet, so an app update would otherwise
     * leave the old extractor in place. An installed copy older than [BUNDLED_VERSION] is swapped
     * for the bundled one. A copy the user updated past it stays. If the swap fails, the previous
     * copy keeps running.
     */
    suspend fun startRuntime() = withContext(ioDispatcher) {
        mutex.withLock {
            try {
                replaceOlderRuntime()
            } catch (error: IOException) {
                // The installed copy still runs. Diagnostics says why the newer one isn't in use.
                writeMetadata {
                    putString(KEY_LAST_STATUS, YtDlpUpdateStatus.FAILED.name)
                    putString(KEY_LAST_ERROR, RequestRedactor.redact(error.message ?: error.javaClass.simpleName))
                }
            }
            runtime.init(context)
            // The file says what's running. The record beside it can come from another phone's backup.
            readYtDlpVersion(File(runtimeDir(), YTDLP_FILE_NAME))
                ?.takeIf { it != runtime.version(context) }
                ?.let(::recordLibraryVersion)
        }
    }

    suspend fun updateStable(consent: YtDlpUpdateConsent): YtDlpUpdateResult = withContext(ioDispatcher) {
        mutex.withLock {
            check(consent == YtDlpUpdateConsent.REPOSITORY_CHECKS_BYPASS_CONFIRMED) {
                "Explicit consent is required before downloading a replacement yt-dlp binary"
            }
            val existing = readSnapshot()
            if (existing.pendingValidation && rollbackDir().exists()) {
                return@withLock YtDlpUpdateResult(
                    YtDlpUpdateStatus.UPDATED_PENDING_VALIDATION,
                    existing,
                )
            }

            val attemptedAt = System.currentTimeMillis()
            writeMetadata {
                putString(KEY_LAST_STATUS, YtDlpUpdateStatus.CHECKING.name)
                putLong(KEY_LAST_ATTEMPT_AT_MS, attemptedAt)
                remove(KEY_LAST_ERROR)
            }

            try {
                runtime.init(context)
                val runtimeDir = runtimeDir()
                prepareRollback(runtimeDir)
                rememberPreviousLibraryVersion()

                val updateStatus = runtime.updateStable(context)
                    ?: throw IllegalStateException("yt-dlp update returned no status")
                val activeVersion = runtime.versionName(context).orNullIfBlank()
                    ?: runtime.version(context).orNullIfBlank()
                    ?: throw IllegalStateException("yt-dlp update did not report an active version")
                if (!isYtDlpVersionAtLeast(activeVersion, MINIMUM_SAFE_VERSION)) {
                    throw IllegalStateException(
                        "yt-dlp update stayed below the $MINIMUM_SAFE_VERSION security floor"
                    )
                }
                val mappedStatus = when (updateStatus) {
                    YoutubeDL.UpdateStatus.DONE -> YtDlpUpdateStatus.UPDATED_PENDING_VALIDATION
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> YtDlpUpdateStatus.ALREADY_UP_TO_DATE
                }
                val pendingValidation = updateStatus == YoutubeDL.UpdateStatus.DONE
                if (!pendingValidation) {
                    cleanupRollback()
                    forgetPreviousLibraryVersion()
                }
                writeMetadata {
                    putString(KEY_LAST_STATUS, mappedStatus.name)
                    putLong(KEY_LAST_ATTEMPT_AT_MS, attemptedAt)
                    putLong(KEY_LAST_SUCCESS_AT_MS, System.currentTimeMillis())
                    putBoolean(KEY_PENDING_VALIDATION, pendingValidation)
                    remove(KEY_LAST_ERROR)
                }
                YtDlpUpdateResult(mappedStatus, readSnapshot())
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                restoreRollbackIfAvailable()
                writeMetadata {
                    putString(KEY_LAST_STATUS, YtDlpUpdateStatus.FAILED.name)
                    putLong(KEY_LAST_ATTEMPT_AT_MS, attemptedAt)
                    putBoolean(KEY_PENDING_VALIDATION, false)
                    putString(KEY_LAST_ERROR, RequestRedactor.redact(error.message ?: error.javaClass.simpleName))
                }
                YtDlpUpdateResult(YtDlpUpdateStatus.FAILED, readSnapshot())
            }
        }
    }

    suspend fun recordExtractionSuccess() = withContext(ioDispatcher) {
        mutex.withLock {
            if (!metadataPrefs.getBoolean(KEY_PENDING_VALIDATION, false)) return@withLock
            cleanupRollback()
            forgetPreviousLibraryVersion()
            writeMetadata {
                putString(KEY_LAST_STATUS, YtDlpUpdateStatus.VALIDATED.name)
                putBoolean(KEY_PENDING_VALIDATION, false)
                remove(KEY_LAST_ERROR)
            }
        }
    }

    suspend fun recordExtractionFailure(error: Throwable): Boolean = withContext(ioDispatcher) {
        mutex.withLock {
            if (!metadataPrefs.getBoolean(KEY_PENDING_VALIDATION, false)) return@withLock false
            val restored = restoreRollbackIfAvailable()
            val status = if (restored) YtDlpUpdateStatus.ROLLED_BACK else YtDlpUpdateStatus.FAILED
            writeMetadata {
                putString(KEY_LAST_STATUS, status.name)
                putBoolean(KEY_PENDING_VALIDATION, false)
                putString(KEY_LAST_ERROR, RequestRedactor.redact(error.message ?: error.javaClass.simpleName))
            }
            restored
        }
    }

    private fun readSnapshot(): YtDlpUpdateSnapshot =
        YtDlpUpdateSnapshot(
            activeVersion = runtime.version(context).orNullIfBlank(),
            activeVersionName = runtime.versionName(context).orNullIfBlank(),
            lastStatus = metadataPrefs.getString(KEY_LAST_STATUS, null)
                ?.let { runCatching { YtDlpUpdateStatus.valueOf(it) }.getOrNull() }
                ?: YtDlpUpdateStatus.NEVER_RUN,
            lastAttemptAtMs = metadataPrefs.getLong(KEY_LAST_ATTEMPT_AT_MS, 0L),
            lastSuccessAtMs = metadataPrefs.getLong(KEY_LAST_SUCCESS_AT_MS, 0L),
            lastError = metadataPrefs.getString(KEY_LAST_ERROR, null).orNullIfBlank(),
            pendingValidation = metadataPrefs.getBoolean(KEY_PENDING_VALIDATION, false),
            rollbackAvailable = rollbackDir().exists(),
        )

    private fun replaceOlderRuntime() {
        val runtimeDir = runtimeDir()
        val installed = File(runtimeDir, YTDLP_FILE_NAME)
        // With no copy yet, the wrapper puts the bundled one there itself.
        if (!installed.exists()) return
        // A file that doesn't read as a release can't run either, whatever version was recorded for it.
        val installedVersion = readYtDlpVersion(installed)
        if (installedVersion != null && isYtDlpVersionAtLeast(installedVersion, BUNDLED_VERSION)) return

        val stagingDir = File(runtimeDir.parentFile, BUNDLED_STAGING_NAME)
        val staleDir = File(runtimeDir.parentFile, STALE_RUNTIME_NAME)
        try {
            deleteManagedRecursively(stagingDir)
            if (!stagingDir.mkdirs()) throw IOException("Failed to create ${stagingDir.name}")
            val staged = File(stagingDir, YTDLP_FILE_NAME)
            runtime.openBundled(context).use { input ->
                staged.outputStream().use { output -> input.copyTo(output) }
            }
            val stagedVersion = readYtDlpVersion(staged)
            if (stagedVersion != BUNDLED_VERSION) {
                throw IOException("The bundled yt-dlp reads as $stagedVersion, not $BUNDLED_VERSION")
            }
            deleteManagedRecursively(staleDir)
            moveManagedDirectory(runtimeDir, staleDir)
            try {
                moveManagedDirectory(stagingDir, runtimeDir)
            } catch (error: IOException) {
                restoreStaleRuntime(staleDir, runtimeDir)
                throw error
            }
        } finally {
            tryDeleteManagedRecursively(stagingDir)
        }
        tryDeleteManagedRecursively(staleDir)
        // Any rollback copy is older than what was just replaced.
        cleanupRollback()
        forgetPreviousLibraryVersion()
        // The last update's result was about that copy too.
        writeMetadata {
            putBoolean(KEY_PENDING_VALIDATION, false)
            remove(KEY_LAST_STATUS)
            remove(KEY_LAST_ERROR)
            remove(KEY_LAST_ATTEMPT_AT_MS)
        }
        recordLibraryVersion(BUNDLED_VERSION)
    }

    /** The wrapper compares this with the newest release, and Diagnostics shows it. */
    private fun recordLibraryVersion(version: String) {
        libraryPrefs.edit()
            .putString(LIBRARY_VERSION_KEY, version)
            .putString(LIBRARY_VERSION_NAME_KEY, "yt-dlp $version")
            .apply()
        _changes.update { it + 1 }
    }

    private fun prepareRollback(runtimeDir: File) {
        val rollbackDir = rollbackDir()
        val stagingDir = File(rollbackDir.parentFile, ROLLBACK_STAGING_NAME)
        deleteManagedRecursively(stagingDir)
        if (runtimeDir.exists()) {
            copyManagedDirectory(runtimeDir, stagingDir)
        }
        deleteManagedRecursively(rollbackDir)
        if (stagingDir.exists()) {
            moveManagedDirectory(stagingDir, rollbackDir)
        }
    }

    private fun restoreRollbackIfAvailable(): Boolean {
        val rollbackDir = rollbackDir()
        if (!rollbackDir.exists()) return false
        val runtimeDir = runtimeDir()
        val staleDir = File(runtimeDir.parentFile, STALE_RUNTIME_NAME)
        var movedCurrentRuntime = false
        var restoreTargetTouched = false
        return try {
            deleteManagedRecursively(staleDir)
            if (runtimeDir.exists()) {
                movedCurrentRuntime = runtimeDir.renameTo(staleDir)
                restoreTargetTouched = true
                if (!movedCurrentRuntime) {
                    deleteManagedRecursively(runtimeDir)
                }
            }
            restoreTargetTouched = true
            copyManagedDirectory(rollbackDir, runtimeDir)
            restorePreviousLibraryVersion()
            val initialized = runCatching {
                runtime.initYtDlp(context, runtimeDir)
            }.isSuccess
            if (!initialized) {
                tryDeleteManagedRecursively(staleDir)
                return false
            }
            tryDeleteManagedRecursively(staleDir)
            true
        } catch (_: IOException) {
            if (restoreTargetTouched) {
                tryDeleteManagedRecursively(runtimeDir)
            }
            if (movedCurrentRuntime) {
                runCatching { restoreStaleRuntime(staleDir, runtimeDir) }
            }
            return false
        }
    }

    private fun cleanupRollback() {
        tryDeleteManagedRecursively(rollbackDir())
    }

    private fun copyManagedDirectory(source: File, target: File) {
        requireManagedYtDlpPath(source)
        requireManagedYtDlpPath(target)
        if (!source.isDirectory) {
            throw IOException("${source.name} is not a directory")
        }
        if (!source.copyRecursively(target = target, overwrite = true)) {
            throw IOException("Failed to copy ${source.name} to ${target.name}")
        }
    }

    private fun moveManagedDirectory(source: File, target: File) {
        requireManagedYtDlpPath(source)
        requireManagedYtDlpPath(target)
        if (!source.renameTo(target)) {
            copyManagedDirectory(source, target)
            deleteManagedRecursively(source)
        }
    }

    private fun restoreStaleRuntime(staleDir: File, runtimeDir: File) {
        if (!staleDir.exists()) return
        deleteManagedRecursively(runtimeDir)
        moveManagedDirectory(staleDir, runtimeDir)
    }

    private fun deleteManagedRecursively(path: File) {
        requireManagedYtDlpPath(path)
        if (path.exists() && !path.deleteRecursively()) {
            throw IOException("Failed to delete ${path.name}")
        }
    }

    private fun tryDeleteManagedRecursively(path: File) {
        runCatching { deleteManagedRecursively(path) }
    }

    private fun requireManagedYtDlpPath(path: File) {
        val root = ytdlpRoot().canonicalFile
        val candidate = path.canonicalFile
        val rootPath = root.path.trimEnd(File.separatorChar)
        val candidatePath = candidate.path.trimEnd(File.separatorChar)
        require(candidatePath != rootPath && candidatePath.startsWith("$rootPath${File.separator}")) {
            "Refusing to modify unmanaged yt-dlp path: $candidatePath"
        }
    }

    private fun rememberPreviousLibraryVersion() {
        val previousVersion = libraryPrefs.getString(LIBRARY_VERSION_KEY, null)
        val previousVersionName = libraryPrefs.getString(LIBRARY_VERSION_NAME_KEY, null)
        writeMetadata {
            if (previousVersion == null) {
                remove(KEY_PREVIOUS_VERSION)
            } else {
                putString(KEY_PREVIOUS_VERSION, previousVersion)
            }
            if (previousVersionName == null) {
                remove(KEY_PREVIOUS_VERSION_NAME)
            } else {
                putString(KEY_PREVIOUS_VERSION_NAME, previousVersionName)
            }
        }
    }

    private fun restorePreviousLibraryVersion() {
        val previousVersion = metadataPrefs.getString(KEY_PREVIOUS_VERSION, null)
        val previousVersionName = metadataPrefs.getString(KEY_PREVIOUS_VERSION_NAME, null)
        libraryPrefs.edit()
            .apply {
                if (previousVersion == null) {
                    remove(LIBRARY_VERSION_KEY)
                } else {
                    putString(LIBRARY_VERSION_KEY, previousVersion)
                }
                if (previousVersionName == null) {
                    remove(LIBRARY_VERSION_NAME_KEY)
                } else {
                    putString(LIBRARY_VERSION_NAME_KEY, previousVersionName)
                }
            }
            .apply()
    }

    private fun forgetPreviousLibraryVersion() {
        writeMetadata {
            remove(KEY_PREVIOUS_VERSION)
            remove(KEY_PREVIOUS_VERSION_NAME)
        }
    }

    private fun ytdlpRoot(): File =
        File(context.noBackupFilesDir, YTDLP_ANDROID_DIR)

    private fun runtimeDir(): File =
        File(ytdlpRoot(), YTDLP_DIR_NAME)

    private fun rollbackDir(): File =
        File(ytdlpRoot(), ROLLBACK_DIR_NAME)

    private inline fun writeMetadata(block: android.content.SharedPreferences.Editor.() -> Unit) {
        metadataPrefs.edit().apply(block).apply()
        _changes.update { it + 1 }
    }

    private fun String?.orNullIfBlank(): String? = this?.takeIf { it.isNotBlank() }

    companion object {
        private const val METADATA_PREFS = "freevibe_ytdlp_update"
        private const val LIBRARY_PREFS = "youtubedl-android"
        private const val YTDLP_ANDROID_DIR = "youtubedl-android"
        private const val YTDLP_DIR_NAME = "yt-dlp"
        private const val YTDLP_FILE_NAME = "yt-dlp"
        private const val ROLLBACK_DIR_NAME = "yt-dlp.rollback"
        private const val ROLLBACK_STAGING_NAME = "yt-dlp.rollback.tmp"
        private const val STALE_RUNTIME_NAME = "yt-dlp.stale"
        private const val BUNDLED_STAGING_NAME = "yt-dlp.bundled.tmp"
        private const val KEY_LAST_STATUS = "lastStatus"
        private const val KEY_LAST_ATTEMPT_AT_MS = "lastAttemptAtMs"
        private const val KEY_LAST_SUCCESS_AT_MS = "lastSuccessAtMs"
        private const val KEY_LAST_ERROR = "lastError"
        private const val KEY_PENDING_VALIDATION = "pendingValidation"
        private const val KEY_PREVIOUS_VERSION = "previousVersion"
        private const val KEY_PREVIOUS_VERSION_NAME = "previousVersionName"
        private const val LIBRARY_VERSION_KEY = "dlpVersion"
        private const val LIBRARY_VERSION_NAME_KEY = "dlpVersionName"
        internal const val MINIMUM_SAFE_VERSION = "2026.07.04"

        /** The version of `res/raw/ytdlp`. Change both together. */
        internal const val BUNDLED_VERSION = "2026.12.12"
    }
}

/** Reads the version out of a yt-dlp release file, which is a zip behind a one-line launcher. */
internal fun readYtDlpVersion(file: File): String? = try {
    ZipFile(file).use { zip ->
        zip.getEntry("yt_dlp/version.py")?.let { entry ->
            val source = zip.getInputStream(entry).use { it.readBytes().decodeToString() }
            Regex("__version__\\s*=\\s*['\"]([^'\"]+)['\"]").find(source)?.groupValues?.get(1)
        }
    }
} catch (_: IOException) {
    null
}

internal fun isYtDlpVersionAtLeast(version: String, minimum: String): Boolean {
    fun parse(value: String): Triple<Int, Int, Int>? {
        val match = Regex("(?<!\\d)(\\d{4})\\.(\\d{2})\\.(\\d{2})(?!\\d)").find(value)
            ?: return null
        return Triple(
            match.groupValues[1].toInt(),
            match.groupValues[2].toInt(),
            match.groupValues[3].toInt(),
        )
    }

    val current = parse(version) ?: return false
    val floor = parse(minimum) ?: return false
    return compareValuesBy(current, floor, Triple<Int, Int, Int>::first, Triple<Int, Int, Int>::second, Triple<Int, Int, Int>::third) >= 0
}
