package com.freevibe.data.repository

import android.content.Context
import android.net.Uri
import com.freevibe.R
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.data.remote.purpose
import com.freevibe.service.HttpStatusException
import com.freevibe.service.MediaCopyStore
import com.freevibe.service.MediaFamily
import com.freevibe.service.MediaIngestionLimitExceeded
import com.freevibe.service.ShareOutbox
import com.freevibe.service.cancelCallWithCoroutine
import com.freevibe.service.copyStreamCapped
import com.freevibe.service.isLocalMediaLocator
import com.freevibe.service.moveStagedFileIntoPlace
import com.freevibe.service.normalizeMediaFileName
import com.freevibe.service.requireSniffedMediaFile
import com.freevibe.service.sha256File
import com.freevibe.service.stageLocalMediaLocator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton

/** An edited sound on disk. A [temporary] one belongs to a single apply or export and is deleted after it. */
data class EditedSoundCopy(val path: String, val temporary: Boolean)

/** The sound editor's working files: what it opens, and what it has rendered. Callers only see paths. */
@Singleton
class SoundEditorFileRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val okHttpClient: OkHttpClient,
    private val mediaCopyStore: MediaCopyStore,
) {
    /**
     * Brings [locator] into the editor's cache under [cacheFileName] and returns its path. A web
     * address fetched before is reused, and a sound the app already holds is copied without the web.
     */
    suspend fun fetchSound(locator: String, cacheFileName: String): String = withContext(Dispatchers.IO) {
        if (isLocalMediaLocator(locator)) {
            return@withContext withinEditorLimit {
                stageLocalSoundForEditing(context, locator, cacheFileName, MAX_EDIT_DOWNLOAD_BYTES)
            }.absolutePath
        }
        val file = File(editorCacheDirectory(), cacheFileName)
        if (!file.exists()) {
            val tmpFile = File(file.parentFile, file.name + ".tmp")
            try {
                val request = Request.Builder().purpose(RequestPurpose.EDIT).url(locator).build()
                val call = okHttpClient.newCall(request)
                cancelCallWithCoroutine(call) { call.execute().use { response -> saveBody(response, tmpFile) } }
                if (tmpFile.length() <= 0) throw Exception(context.getString(R.string.editor_sound_download_empty))
                // A half-copied final file would be reused by the exists() check above.
                moveStagedFileIntoPlace(tmpFile, file)
            } catch (e: Exception) {
                tmpFile.delete()
                throw e
            }
        }
        file.absolutePath
    }

    /** Copies a picked or shared file into the editor's cache, named for what it holds. */
    suspend fun importSound(uri: Uri): String = withContext(Dispatchers.IO) {
        val cacheDir = editorCacheDirectory()
        val fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "local_audio"
        val safeName = fileName.replace(FILE_SANITIZE_REGEX, "_")
        val tempFile = File(cacheDir, ".${safeName}.${System.nanoTime()}.part")
        try {
            context.contentResolver.openInputStream(uri)?.use { input -> copyToFile(input, tempFile) }
                ?: throw IllegalStateException(context.getString(R.string.editor_sound_cannot_read))
            if (tempFile.length() <= 0L) {
                throw IllegalStateException(context.getString(R.string.editor_sound_file_empty))
            }

            val sniffed = requireSniffedMediaFile(tempFile, MediaFamily.AUDIO, "Sound")
            val file = File(cacheDir, normalizeMediaFileName(safeName, sniffed))
            moveStagedFileIntoPlace(tempFile, file)
            ShareOutbox.deleteExternalMedia(context, uri)
            file.absolutePath
        } catch (error: Exception) {
            tempFile.delete()
            throw error
        }
    }

    /**
     * The edited version of [inputPath] to apply or export. A sound saved in Aura keeps its edit beside
     * the untouched original, so the same settings twice render once. Anything else gets a temporary file.
     *
     * @param optimizationKey names the edit, given the hash of the sound it starts from.
     * @param render makes the edit and returns the path it wrote.
     */
    suspend fun prepareEditedCopy(
        inputPath: String,
        savedSoundId: String?,
        originalLocator: String,
        extension: String,
        optimizationKey: (sourceHash: String) -> String,
        render: suspend () -> String,
    ): EditedSoundCopy = withContext(Dispatchers.IO) {
        val (candidateOriginal, _) = mediaCopyStore.findOriginal(savedSoundId, originalLocator)
        val inputHash = sha256File(File(inputPath))
        val savedOriginal = candidateOriginal?.takeIf { original ->
            original.originalSha256.isNotBlank() &&
                original.originalSha256.equals(inputHash, ignoreCase = true)
        }
        val sourceHash = savedOriginal?.originalSha256 ?: inputHash
        val key = optimizationKey(sourceHash)
        mediaCopyStore.reusableCopy(savedOriginal?.id, key)?.let {
            return@withContext EditedSoundCopy(it.file.absolutePath, temporary = false)
        }

        val rendered = File(render())
        if (savedOriginal == null) return@withContext EditedSoundCopy(rendered.path, temporary = true)
        try {
            val copy = mediaCopyStore.prepareCopy(
                downloadId = savedOriginal.id,
                sourceIdentity = sourceHash,
                optimizationKey = key,
                reason = "Edited sound",
                extension = extension,
                expectedBytes = rendered.length(),
                maxBytes = MAX_EDITED_COPY_BYTES,
            ) { pending ->
                rendered.inputStream().use { input ->
                    pending.outputStream().use { output -> copyStreamCapped(input, output, MAX_EDITED_COPY_BYTES) }
                }
            }
            EditedSoundCopy(copy.file.absolutePath, temporary = false)
        } finally {
            rendered.delete()
        }
    }

    fun deleteAfterUse(copy: EditedSoundCopy) {
        if (copy.temporary) discard(copy.path)
    }

    /** Drops a working file the editor turned out not to be able to use. */
    fun discard(path: String) {
        File(path).delete()
    }

    private fun saveBody(response: Response, destination: File) {
        if (!response.isSuccessful) {
            throw HttpStatusException(response.code, context.getString(R.string.editor_sound_download_http, response.code))
        }
        val body = response.body ?: throw Exception(context.getString(R.string.editor_sound_empty_body))
        // Editing is for short clips, so a hostile or misresolved address can't fill the cache
        // while someone waits on the editor.
        val advertised = body.contentLength()
        if (advertised > MAX_EDIT_DOWNLOAD_BYTES) {
            throw Exception(context.getString(R.string.editor_sound_too_large, advertised / BYTES_PER_MB))
        }
        body.byteStream().use { input -> copyToFile(input, destination) }
    }

    private fun copyToFile(input: InputStream, destination: File) {
        FileOutputStream(destination).use { output ->
            withinEditorLimit { copyStreamCapped(input, output, MAX_EDIT_DOWNLOAD_BYTES) }
        }
    }

    private inline fun <T> withinEditorLimit(copy: () -> T): T = try {
        copy()
    } catch (e: MediaIngestionLimitExceeded) {
        throw Exception(context.getString(R.string.editor_sound_over_limit, MAX_EDIT_DOWNLOAD_BYTES / BYTES_PER_MB), e)
    }

    private fun editorCacheDirectory(): File = File(context.cacheDir, EDITOR_CACHE_DIRECTORY).apply { mkdirs() }

    private companion object {
        /** Max size for an audio file brought into the editor's cache. */
        const val MAX_EDIT_DOWNLOAD_BYTES = 96L * 1024 * 1024
        const val MAX_EDITED_COPY_BYTES = 64L * 1024 * 1024
        const val BYTES_PER_MB = 1024 * 1024
        val FILE_SANITIZE_REGEX = Regex("[^a-zA-Z0-9._-]")
    }
}

private const val EDITOR_CACHE_DIRECTORY = "audio_edit"

/**
 * Copies a sound the app already holds, such as an Aura Original, into the editor's cache. The real
 * format names the copy, since a locator like `rawresource:///123` has no extension to go by.
 */
internal fun stageLocalSoundForEditing(
    context: Context,
    locator: String,
    baseName: String,
    maxBytes: Long,
): File {
    val staged = stageLocalMediaLocator(
        context = context,
        locator = locator,
        tempDirectoryName = EDITOR_CACHE_DIRECTORY,
        prefix = "local_",
        maxBytes = maxBytes,
    )
    try {
        val sniffed = requireSniffedMediaFile(staged, MediaFamily.AUDIO, "Sound")
        val file = File(staged.parentFile, normalizeMediaFileName(baseName, sniffed))
        moveStagedFileIntoPlace(staged, file)
        return file
    } catch (error: Exception) {
        staged.delete()
        throw error
    }
}
