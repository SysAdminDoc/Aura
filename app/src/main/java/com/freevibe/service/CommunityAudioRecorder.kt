package com.freevibe.service

import android.content.Context
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CommunityAudioRecorder @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null

    @Volatile
    private var maxDurationReached = false

    val isRecording: Boolean
        get() = recorder != null

    fun pruneStaleRecordings() {
        ShareOutbox.pruneStaleFiles(context)
    }

    /**
     * [onMaxDurationReached] fires (on the recorder's event thread) when the 60 s cap
     * auto-stops the recorder, so callers can finalize instead of showing a timer that
     * keeps counting with the mic already off.
     */
    fun start(
        fileName: String = "community_${System.currentTimeMillis()}",
        onMaxDurationReached: () -> Unit = {},
    ): Result<Unit> = runCatching {
        check(recorder == null) { "Recording is already in progress" }

        pruneStaleRecordings()
        maxDurationReached = false
        val directory = ShareOutbox.directory(context, "community_recordings")
        val file = File(directory, "$fileName.m4a")
        val activeRecorder = createRecorder()
        try {
            activeRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            activeRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            activeRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            activeRecorder.setAudioEncodingBitRate(128_000)
            activeRecorder.setAudioSamplingRate(44_100)
            activeRecorder.setOutputFile(file.absolutePath)
            activeRecorder.setMaxDuration(MAX_RECORDING_MS)
            activeRecorder.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    maxDurationReached = true
                    onMaxDurationReached()
                }
            }
            activeRecorder.prepare()
            activeRecorder.start()
        } catch (e: Exception) {
            runCatching { activeRecorder.reset() }
            runCatching { activeRecorder.release() }
            file.delete()
            throw e
        }

        outputFile = file
        recorder = activeRecorder
    }

    fun stop(): Result<Uri> {
        val activeRecorder = recorder ?: return Result.failure(IllegalStateException("No recording in progress"))
        val file = outputFile
        if (file == null) {
            release()
            return Result.failure(IllegalStateException("Recording output unavailable"))
        }

        return try {
            // Always call stop(): the max-duration auto-stop finalizes asynchronously,
            // so skipping stop() here could reset() a recorder whose moov finalization
            // is still in flight. If it already stopped, stop() throws and the
            // RuntimeException branch below keeps the finalized take.
            activeRecorder.stop()
            release()
            if (!file.exists() || file.length() <= MIN_RECORDING_BYTES) {
                file.delete()
                Result.failure(IllegalArgumentException("Recording was too short"))
            } else {
                Result.success(ShareOutbox.uriFor(context, file))
            }
        } catch (e: RuntimeException) {
            release()
            if (maxDurationReached && file.exists() && file.length() > MIN_RECORDING_BYTES) {
                // stop() raced the 60 s auto-stop — the file is complete, keep it.
                Result.success(ShareOutbox.uriFor(context, file))
            } else {
                file.delete()
                Result.failure(IllegalArgumentException("Recording was too short"))
            }
        } catch (e: Exception) {
            release()
            file.delete()
            Result.failure(e)
        }
    }

    fun cancel() {
        val file = outputFile
        release()
        file?.delete()
    }

    private fun release() {
        runCatching { recorder?.reset() }
        runCatching { recorder?.release() }
        recorder = null
        outputFile = null
    }

    @Suppress("DEPRECATION")
    private fun createRecorder(): MediaRecorder =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            MediaRecorder()
        }

    private companion object {
        const val MAX_RECORDING_MS = 60_000
        const val MIN_RECORDING_BYTES = 512L
    }
}
