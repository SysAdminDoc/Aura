package com.freevibe.ui.screens.editor

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freevibe.R
import com.freevibe.data.model.ContentType
import com.freevibe.data.model.Sound
import com.freevibe.data.model.SoundAction
import com.freevibe.data.model.SoundActionDecision
import com.freevibe.data.model.mediaOptimizationKey
import com.freevibe.data.model.soundLicenseCapabilities
import com.freevibe.data.model.stableKey
import com.freevibe.data.repository.EditedSoundCopy
import com.freevibe.data.repository.SoundEditorFileRepository
import com.freevibe.service.AudioExportFormat
import com.freevibe.service.AudioFadeCurve
import com.freevibe.service.AudioLevelReader
import com.freevibe.service.AudioLevels
import com.freevibe.service.AudioTrimmer
import com.freevibe.service.LoudnessChange
import com.freevibe.service.SoundApplier
import com.freevibe.service.SoundUrlResolver
import com.freevibe.service.fetch
import com.freevibe.service.SoundVibration
import com.freevibe.service.SoundVibrations
import com.freevibe.service.VibrationSupport
import com.freevibe.service.downloadHistoryId
import com.freevibe.service.isLosslessCutAllowed
import com.freevibe.service.losslessCutExportFormat
import com.freevibe.service.speedAdjustedDurationMs
import com.freevibe.util.UiTextException
import com.freevibe.util.displayMessage
import com.freevibe.util.rethrowIfCancelled
import com.freevibe.util.uiText
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.roundToLong

data class SoundEditorState(
    val isLoading: Boolean = false,
    val waveform: FloatArray = floatArrayOf(),
    /** True when [waveform] is a flat stand-in because the file's amplitudes could not be read. */
    val waveformUnavailable: Boolean = false,
    /** Null until the sound has been measured, and for good when it can't be. */
    val levels: AudioLevels? = null,
    val durationMs: Long = 0,
    val frameDurationMs: Long = 1,
    val trimStartMs: Long = 0,
    val trimEndMs: Long = 0,
    val playbackPosition: Float = 0f,
    val isPlaying: Boolean = false,
    val isApplying: Boolean = false,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    val fadeCurve: AudioFadeCurve = AudioFadeCurve.LINEAR,
    val playbackSpeed: Float = 1f,
    val trimLeadingSilence: Boolean = false,
    val normalizeLoudness: Boolean = false,
    val losslessCut: Boolean = false,
    val exportFormat: AudioExportFormat = AudioExportFormat.M4A,
    val exportBitrateKbps: Int? = AudioExportFormat.M4A.defaultBitrateKbps,
    /** The pattern kept with this sound, or null for none. */
    val vibration: SoundVibration? = null,
    val waveformZoom: Float = 1f,
    val waveformViewportStart: Float = 0f,
    val fileName: String = "",
    val localFilePath: String? = null,
    val isLocalFile: Boolean = false,
    val success: String? = null,
    val error: String? = null,
) {
    val trimStartFraction: Float get() = if (durationMs > 0L) trimStartMs.toFloat() / durationMs else 0f
    val trimEndFraction: Float get() = if (durationMs > 0L) trimEndMs.toFloat() / durationMs else 1f

    /** Where the exported sound starts: [trimStartMs], or the first thing to hear after it. A lossless cut keeps the silence. */
    val exportStartMs: Long
        get() = if (trimLeadingSilence && !losslessCut) {
            levels?.firstAudibleMs(trimStartMs, trimEndMs) ?: trimStartMs
        } else {
            trimStartMs
        }
    val exportStartFraction: Float get() = if (durationMs > 0L) exportStartMs.toFloat() / durationMs else 0f

    /** What evening out the loudness does to the export. Null when it's off, or nothing in the selection is loud enough. */
    val loudnessChange: LoudnessChange?
        get() = if (normalizeLoudness && !losslessCut) levels?.loudnessChange(exportStartMs, trimEndMs) else null
    val trimDurationMs: Long get() = trimEndMs - exportStartMs
    val processedDurationMs: Long get() = speedAdjustedDurationMs(trimDurationMs, playbackSpeed)
    val maximumFadeMs: Long get() = (processedDurationMs / 2L).coerceAtLeast(1L)
    val canUseLosslessCut: Boolean
        get() = isLosslessCutAllowed(fadeInMs, fadeOutMs, playbackSpeed) &&
            !trimLeadingSilence && !normalizeLoudness &&
            losslessCutExportFormat(localFilePath) != null
    val effectiveExportFormat: AudioExportFormat
        get() = if (losslessCut) losslessCutExportFormat(localFilePath) ?: exportFormat else exportFormat

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SoundEditorState) return false
        return isLoading == other.isLoading && waveform.contentEquals(other.waveform) &&
            waveformUnavailable == other.waveformUnavailable && levels === other.levels &&
            durationMs == other.durationMs && frameDurationMs == other.frameDurationMs &&
            trimStartMs == other.trimStartMs && trimEndMs == other.trimEndMs &&
            playbackPosition == other.playbackPosition &&
            isPlaying == other.isPlaying && isApplying == other.isApplying &&
            fadeInMs == other.fadeInMs && fadeOutMs == other.fadeOutMs &&
            fadeCurve == other.fadeCurve && playbackSpeed == other.playbackSpeed &&
            trimLeadingSilence == other.trimLeadingSilence && normalizeLoudness == other.normalizeLoudness &&
            losslessCut == other.losslessCut && exportFormat == other.exportFormat &&
            exportBitrateKbps == other.exportBitrateKbps && vibration == other.vibration &&
            waveformZoom == other.waveformZoom &&
            waveformViewportStart == other.waveformViewportStart &&
            fileName == other.fileName && localFilePath == other.localFilePath &&
            isLocalFile == other.isLocalFile && success == other.success && error == other.error
    }

    override fun hashCode(): Int {
        var result = isLoading.hashCode()
        result = 31 * result + waveform.contentHashCode()
        result = 31 * result + waveformUnavailable.hashCode()
        result = 31 * result + (levels?.hashCode() ?: 0)
        result = 31 * result + durationMs.hashCode()
        result = 31 * result + frameDurationMs.hashCode()
        result = 31 * result + trimStartMs.hashCode()
        result = 31 * result + trimEndMs.hashCode()
        result = 31 * result + playbackPosition.hashCode()
        result = 31 * result + isPlaying.hashCode()
        result = 31 * result + isApplying.hashCode()
        result = 31 * result + fadeInMs.hashCode()
        result = 31 * result + fadeOutMs.hashCode()
        result = 31 * result + fadeCurve.hashCode()
        result = 31 * result + playbackSpeed.hashCode()
        result = 31 * result + trimLeadingSilence.hashCode()
        result = 31 * result + normalizeLoudness.hashCode()
        result = 31 * result + losslessCut.hashCode()
        result = 31 * result + exportFormat.hashCode()
        result = 31 * result + (exportBitrateKbps ?: 0)
        result = 31 * result + (vibration?.hashCode() ?: 0)
        result = 31 * result + waveformZoom.hashCode()
        result = 31 * result + waveformViewportStart.hashCode()
        result = 31 * result + fileName.hashCode()
        result = 31 * result + (localFilePath?.hashCode() ?: 0)
        result = 31 * result + isLocalFile.hashCode()
        result = 31 * result + (success?.hashCode() ?: 0)
        result = 31 * result + (error?.hashCode() ?: 0)
        return result
    }
}

private val NAME_SANITIZE_REGEX = Regex("[^a-zA-Z0-9]")

@HiltViewModel
class SoundEditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val editorFiles: SoundEditorFileRepository,
    private val soundApplier: SoundApplier,
    private val audioTrimmer: AudioTrimmer,
    private val audioLevelReader: AudioLevelReader,
    private val soundUrlResolver: SoundUrlResolver,
    private val soundVibrations: SoundVibrations,
) : ViewModel() {

    private val _state = MutableStateFlow(SoundEditorState())
    val state = _state.asStateFlow()

    private val _exportFormats = MutableStateFlow(AudioExportFormat.entries.toList())
    val exportFormats = _exportFormats.asStateFlow()

    val vibrationSupport: VibrationSupport get() = soundVibrations.support

    init {
        viewModelScope.launch(Dispatchers.IO) {
            _exportFormats.value = audioTrimmer.availableExportFormats()
        }
    }

    private var player: android.media.MediaPlayer? = null
    private var playbackJob: kotlinx.coroutines.Job? = null
    private var loadJob: kotlinx.coroutines.Job? = null
    private var undoState: UndoSnapshot? = null
    private var loadedSoundKey: String? = null
    private var loadedDownloadCandidateId: String? = null
    private var loadedOriginalLocator: String = ""

    /** What this sound's vibration pattern is stored under. */
    private val vibrationLocator: String get() = loadedDownloadCandidateId ?: loadedOriginalLocator

    private data class UndoSnapshot(
        val trimStartMs: Long,
        val trimEndMs: Long,
        val fadeIn: Long,
        val fadeOut: Long,
        val fadeCurve: AudioFadeCurve,
        val playbackSpeed: Float,
        val trimLeadingSilence: Boolean,
        val normalizeLoudness: Boolean,
    )

    fun loadSound(sound: Sound, editConfirmed: Boolean = false): Boolean {
        val currentState = _state.value
        val soundKey = sound.stableKey()
        if (shouldReuseLoadedSound(loadedSoundKey, soundKey, currentState)) {
            return true
        }
        soundEditorEditGateMessage(sound, editConfirmed)?.let { message ->
            _state.update { it.copy(error = message) }
            return false
        }
        loadedSoundKey = soundKey
        loadedDownloadCandidateId = downloadHistoryId("SOUND", soundKey)
        loadedOriginalLocator = sound.downloadUrl.ifBlank { sound.previewUrl }
        if (sound.downloadUrl.isBlank() && sound.previewUrl.isBlank() && sound.sourcePageUrl.isBlank()) return false
        loadRemoteSound(sound.name) {
            val resolvedUrl = soundUrlResolver.resolve(sound)
                ?: throw IllegalStateException(context.getString(com.freevibe.R.string.editor_sound_err_no_url))
            soundUrlResolver.fetch(context, sound, resolvedUrl) { address ->
                runCatching { editorFiles.fetchSound(address, buildRemoteAudioCacheFileName(sound.name, soundKey, address)) }
                    .onFailure { it.rethrowIfCancelled() }
            }.getOrThrow()
        }
        return true
    }

    fun loadFromUrl(url: String, name: String) {
        val cacheIdentity = buildRemoteAudioCacheIdentity(url, name)
        loadedSoundKey = cacheIdentity
        loadedDownloadCandidateId = null
        loadedOriginalLocator = url
        loadRemoteSound(name) { editorFiles.fetchSound(url, buildRemoteAudioCacheFileName(name, cacheIdentity, url)) }
    }

    private fun loadRemoteSound(name: String, loader: suspend () -> String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            stopPlayback()
            _state.update {
                it.copy(
                    isLoading = true,
                    waveform = floatArrayOf(),
                    waveformUnavailable = false,
                    levels = null,
                    durationMs = 0,
                    frameDurationMs = 1,
                    trimStartMs = 0,
                    trimEndMs = 0,
                    playbackPosition = 0f,
                    isPlaying = false,
                    isApplying = false,
                    fadeInMs = 0,
                    fadeOutMs = 0,
                    fadeCurve = AudioFadeCurve.LINEAR,
                    playbackSpeed = 1f,
                    trimLeadingSilence = false,
                    normalizeLoudness = false,
                    losslessCut = false,
                    vibration = null,
                    waveformZoom = 1f,
                    waveformViewportStart = 0f,
                    fileName = name,
                    localFilePath = null,
                    isLocalFile = false,
                    success = null,
                    error = null,
                )
            }
            try {
                val path = withContext(Dispatchers.IO) { loader() }
                showLoadedSound(path, name)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = context.getString(
                            R.string.editor_sound_load_failed,
                            e.displayMessage(context) ?: context.getString(R.string.sound_error_generic),
                        ),
                    )
                }
            }
        }
    }

    /** Opens the editor as soon as the length is known. Measuring decodes the whole sound, so it follows. */
    private suspend fun showLoadedSound(path: String, name: String) {
        val timing = withContext(Dispatchers.IO) { getAudioTiming(path) }
        val vibration = soundVibrations.patternFor(vibrationLocator)
        _state.update {
            it.copy(
                isLoading = false,
                fileName = name,
                waveform = unavailableWaveform(),
                durationMs = timing.durationMs,
                frameDurationMs = timing.frameDurationMs,
                localFilePath = path,
                trimStartMs = 0,
                trimEndMs = defaultRingtoneTrimEndMs(timing.durationMs),
                vibration = vibration,
            )
        }
        val levels = audioLevelReader.read(path, WAVEFORM_SAMPLES)
        _state.update {
            it.copy(
                waveform = levels?.waveform ?: unavailableWaveform(),
                waveformUnavailable = levels == null,
                levels = levels,
            )
        }
    }

    fun loadFromLocalUri(uri: Uri) {
        val localKey = buildLocalAudioEditorIdentity(uri.toString())
        if (shouldReuseLoadedLocalUri(loadedSoundKey, localKey, _state.value)) {
            return
        }
        loadedSoundKey = localKey
        loadedDownloadCandidateId = null
        loadedOriginalLocator = uri.toString()
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            stopPlayback()
            _state.update {
                it.copy(
                    isLoading = true,
                    waveform = floatArrayOf(),
                    waveformUnavailable = false,
                    levels = null,
                    durationMs = 0,
                    frameDurationMs = 1,
                    trimStartMs = 0,
                    trimEndMs = 0,
                    playbackPosition = 0f,
                    isPlaying = false,
                    isApplying = false,
                    fadeInMs = 0,
                    fadeOutMs = 0,
                    fadeCurve = AudioFadeCurve.LINEAR,
                    playbackSpeed = 1f,
                    trimLeadingSilence = false,
                    normalizeLoudness = false,
                    losslessCut = false,
                    vibration = null,
                    waveformZoom = 1f,
                    waveformViewportStart = 0f,
                    error = null,
                    isLocalFile = true,
                    success = null,
                )
            }
            var cachedPath: String? = null
            try {
                val path = editorFiles.importSound(uri).also { cachedPath = it }
                showLoadedSound(path, name = path.substringAfterLast('/').substringBeforeLast('.'))
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                // A revoked or malformed local URI can fail after the bounded copy
                // succeeds. Do not leave that unusable cache entry behind.
                cachedPath?.let(editorFiles::discard)
                _state.update {
                    it.copy(
                        isLoading = false,
                        error = context.getString(
                            R.string.editor_sound_file_load_failed,
                            e.displayMessage(context) ?: context.getString(R.string.sound_error_generic),
                        ),
                    )
                }
            }
        }
    }

    fun saveUndo() {
        val s = _state.value
        undoState = UndoSnapshot(
            s.trimStartMs,
            s.trimEndMs,
            s.fadeInMs,
            s.fadeOutMs,
            s.fadeCurve,
            s.playbackSpeed,
            s.trimLeadingSilence,
            s.normalizeLoudness,
        )
    }

    fun undo() {
        undoState?.let { snap ->
            _state.update {
                it.copy(
                    trimStartMs = snap.trimStartMs, trimEndMs = snap.trimEndMs,
                    fadeInMs = snap.fadeIn, fadeOutMs = snap.fadeOut,
                    fadeCurve = snap.fadeCurve,
                    playbackSpeed = snap.playbackSpeed,
                    trimLeadingSilence = snap.trimLeadingSilence,
                    normalizeLoudness = snap.normalizeLoudness,
                ).let { restored ->
                    // Turned on since, a lossless cut would save the sound without the changes just brought back.
                    restored.copy(losslessCut = restored.losslessCut && restored.canUseLosslessCut)
                }
            }
            undoState = null
        }
    }

    val canUndo: Boolean get() = undoState != null

    fun setTrimStart(fraction: Float) {
        val state = _state.value
        setTrimStartMs((state.durationMs * fraction.coerceIn(0f, 1f)).roundToLong())
    }

    fun setTrimEnd(fraction: Float) {
        val state = _state.value
        setTrimEndMs((state.durationMs * fraction.coerceIn(0f, 1f)).roundToLong())
    }

    fun setTrimStartMs(milliseconds: Long) {
        _state.update { state ->
            val start = clampTrimStartMs(
                requestedMs = milliseconds,
                trimEndMs = state.trimEndMs,
                durationMs = state.durationMs,
                frameDurationMs = state.frameDurationMs,
            )
            state.copy(trimStartMs = start).withFadesThatFit()
        }
    }

    fun setTrimEndMs(milliseconds: Long) {
        _state.update { state ->
            val end = clampTrimEndMs(
                requestedMs = milliseconds,
                trimStartMs = state.trimStartMs,
                durationMs = state.durationMs,
                frameDurationMs = state.frameDurationMs,
            )
            state.copy(trimEndMs = end).withFadesThatFit()
        }
    }

    fun setFadeIn(ms: Long) {
        _state.update { state ->
            val fadeInMs = ms.coerceIn(0L, state.maximumFadeMs)
            state.copy(
                fadeInMs = fadeInMs,
                losslessCut = state.losslessCut &&
                    isLosslessCutAllowed(fadeInMs, state.fadeOutMs, state.playbackSpeed),
            )
        }
    }

    fun setFadeOut(ms: Long) {
        _state.update { state ->
            val fadeOutMs = ms.coerceIn(0L, state.maximumFadeMs)
            state.copy(
                fadeOutMs = fadeOutMs,
                losslessCut = state.losslessCut &&
                    isLosslessCutAllowed(state.fadeInMs, fadeOutMs, state.playbackSpeed),
            )
        }
    }

    fun setFadeCurve(curve: AudioFadeCurve) {
        _state.update { it.copy(fadeCurve = curve) }
    }

    fun setPlaybackSpeed(speed: Float) {
        if (speed !in SOUND_EDITOR_PLAYBACK_SPEEDS) return
        _state.update { state ->
            val maximumFadeMs = (speedAdjustedDurationMs(state.trimDurationMs, speed) / 2L)
                .coerceAtLeast(1L)
            state.copy(
                playbackSpeed = speed,
                fadeInMs = state.fadeInMs.coerceAtMost(maximumFadeMs),
                fadeOutMs = state.fadeOutMs.coerceAtMost(maximumFadeMs),
                losslessCut = state.losslessCut &&
                    isLosslessCutAllowed(state.fadeInMs, state.fadeOutMs, speed),
            )
        }
        player?.let { activePlayer ->
            runCatching {
                activePlayer.playbackParams = activePlayer.playbackParams
                    .setSpeed(speed)
                    .setPitch(1f)
            }
        }
    }

    fun setTrimLeadingSilence(enabled: Boolean) {
        _state.update { state ->
            state.copy(trimLeadingSilence = enabled, losslessCut = state.losslessCut && !enabled).withFadesThatFit()
        }
    }

    fun setNormalizeLoudness(enabled: Boolean) {
        _state.update { state ->
            state.copy(normalizeLoudness = enabled, losslessCut = state.losslessCut && !enabled)
        }
    }

    /** Keeps [vibration] with this sound and plays it once, or for as long as the preview runs. */
    fun setVibration(vibration: SoundVibration?) {
        val locator = vibrationLocator
        _state.update { it.copy(vibration = vibration) }
        soundVibrations.play(vibration, repeating = _state.value.isPlaying)
        viewModelScope.launch { soundVibrations.save(locator, vibration) }
    }

    fun setExportFormat(format: AudioExportFormat) {
        _state.update {
            it.copy(
                exportFormat = format,
                exportBitrateKbps = format.defaultBitrateKbps,
                losslessCut = false,
            )
        }
    }

    fun setExportBitrate(kbps: Int) {
        _state.update { state ->
            if (kbps in state.exportFormat.bitratesKbps) state.copy(exportBitrateKbps = kbps) else state
        }
    }

    fun setLosslessCut(enabled: Boolean) {
        _state.update { state ->
            if (!enabled) state.copy(losslessCut = false)
            else if (state.canUseLosslessCut) state.copy(losslessCut = true)
            else state
        }
    }

    fun transformWaveformViewport(zoomChange: Float, panFraction: Float, focusFraction: Float) {
        _state.update { state ->
            val viewport = updateWaveformViewport(
                zoom = state.waveformZoom,
                startFraction = state.waveformViewportStart,
                zoomChange = zoomChange,
                panFraction = panFraction,
                focusFraction = focusFraction,
            )
            state.copy(
                waveformZoom = viewport.zoom,
                waveformViewportStart = viewport.startFraction,
            )
        }
    }

    fun resetWaveformViewport() {
        _state.update { it.copy(waveformZoom = 1f, waveformViewportStart = 0f) }
    }

    fun togglePlayback() {
        if (_state.value.isPlaying) stopPlayback() else startPlayback()
    }

    fun canWriteSettings(): Boolean = soundApplier.canWriteSettings()

    fun canOpenWriteSettings(): Boolean = soundApplier.canOpenWriteSettings()

    fun requestWriteSettings() = soundApplier.requestWriteSettings()

    fun applyTrimmed(type: ContentType) {
        val s = _state.value
        val path = s.localFilePath ?: return
        viewModelScope.launch {
            if (!soundApplier.canWriteSettings()) {
                _state.update { it.copy(error = context.getString(com.freevibe.R.string.sound_apply_write_settings_required)) }
                return@launch
            }
            _state.update { it.copy(isApplying = true) }
            try {
                val prepared = prepareEditedSoundCopy(s, path)
                val applyResult = try {
                    soundApplier.applyFromLocalFile(prepared.path, s.fileName, type)
                } finally {
                    editorFiles.deleteAfterUse(prepared)
                }
                applyResult
                    .onSuccess { uri ->
                        soundVibrations.save(uri.toString(), s.vibration)
                        val setAsLabel = context.getString(
                            when (type) {
                                ContentType.RINGTONE -> com.freevibe.R.string.sounds_quick_apply_set_ringtone
                                ContentType.NOTIFICATION -> com.freevibe.R.string.sounds_quick_apply_set_notification
                                ContentType.ALARM -> com.freevibe.R.string.sounds_quick_apply_set_alarm
                                else -> com.freevibe.R.string.sound_set_as_sound
                            },
                        )
                        _state.update { it.copy(isApplying = false, success = setAsLabel) }
                    }
                    .onFailure { e ->
                        _state.update { it.copy(isApplying = false, error = e.displayMessage(context)) }
                    }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update { it.copy(isApplying = false, error = e.displayMessage(context)) }
            }
        }
    }

    fun exportTrimmed() {
        val state = _state.value
        val path = state.localFilePath ?: return
        viewModelScope.launch {
            _state.update { it.copy(isApplying = true, success = null, error = null) }
            try {
                val prepared = prepareEditedSoundCopy(state, path)
                try {
                    val uri = soundApplier.exportFromLocalFile(prepared.path, state.fileName)
                        .getOrThrow()
                    soundVibrations.save(uri.toString(), state.vibration)
                } finally {
                    editorFiles.deleteAfterUse(prepared)
                }
                _state.update {
                    it.copy(
                        isApplying = false,
                        success = context.getString(
                            R.string.editor_sound_export_success,
                            state.effectiveExportFormat.name,
                        ),
                    )
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.update {
                    it.copy(
                        isApplying = false,
                        error = context.getString(
                            R.string.editor_sound_export_failed,
                            e.displayMessage(context) ?: e.javaClass.simpleName,
                        ),
                    )
                }
            }
        }
    }

    fun clearMessages() = _state.update { it.copy(success = null, error = null) }

    private suspend fun prepareEditedSoundCopy(
        state: SoundEditorState,
        inputPath: String,
    ): EditedSoundCopy = editorFiles.prepareEditedCopy(
        inputPath = inputPath,
        savedSoundId = loadedDownloadCandidateId,
        originalLocator = loadedOriginalLocator,
        extension = state.effectiveExportFormat.extension,
        optimizationKey = { sourceHash ->
            mediaOptimizationKey(
                "edited-sound",
                sourceHash,
                state.exportStartMs,
                state.trimEndMs,
                state.fadeInMs,
                state.fadeOutMs,
                state.fadeCurve.name,
                state.playbackSpeed,
                state.loudnessChange?.gainDb,
                state.effectiveExportFormat.name,
                state.exportBitrateKbps,
                state.losslessCut,
            )
        },
        render = {
            audioTrimmer.trim(
                inputPath = inputPath,
                startMs = state.exportStartMs,
                endMs = state.trimEndMs,
                outputFileName = state.fileName,
                fadeInMs = state.fadeInMs,
                fadeOutMs = state.fadeOutMs,
                fadeCurve = state.fadeCurve,
                playbackSpeed = state.playbackSpeed,
                gainDb = state.loudnessChange?.gainDb ?: 0f,
                exportFormat = state.exportFormat,
                bitrateKbps = state.exportBitrateKbps,
                losslessCut = state.losslessCut,
            ).getOrElse { error ->
                Log.w(TAG, "Audio render failed: ${error.javaClass.simpleName}")
                throw UiTextException(uiText(R.string.editor_sound_render_failed), "Audio render failed", error)
            }
        },
    )

    private fun startPlayback() {
        val path = _state.value.localFilePath ?: return
        val startMs = _state.value.exportStartMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
        val endMs = _state.value.trimEndMs.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

        stopPlayback()
        try {
            player = android.media.MediaPlayer().apply {
                setDataSource(path)
                setOnPreparedListener { mp ->
                    if (player == null) return@setOnPreparedListener
                    try {
                        mp.seekTo(startMs)
                        mp.playbackParams = android.media.PlaybackParams()
                            .setSpeed(_state.value.playbackSpeed)
                            .setPitch(1f)
                        mp.start()
                    } catch (_: IllegalStateException) {
                        return@setOnPreparedListener
                    }
                    _state.update { it.copy(isPlaying = true) }
                    soundVibrations.play(_state.value.vibration, repeating = true)

                    playbackJob?.cancel()
                    playbackJob = viewModelScope.launch {
                        try {
                            while (_state.value.isPlaying) {
                                val p = player ?: break
                                val pos = try { p.currentPosition } catch (_: IllegalStateException) { break }
                                val dur = try { p.duration } catch (_: IllegalStateException) { break }
                                if (shouldLoopTrimPreview(pos, startMs, endMs)) {
                                    try {
                                        p.seekTo(startMs)
                                        p.start()
                                        if (dur > 0) _state.update { it.copy(playbackPosition = startMs.toFloat() / dur) }
                                    } catch (_: IllegalStateException) {
                                        break
                                    }
                                    kotlinx.coroutines.delay(20)
                                    continue
                                }
                                if (dur > 0) _state.update { it.copy(playbackPosition = pos.toFloat() / dur) }
                                kotlinx.coroutines.delay(50)
                            }
                        } catch (e: Exception) {
                            if (e is kotlinx.coroutines.CancellationException) throw e
                        }
                        stopPlayback()
                    }
                }
                setOnCompletionListener { mp ->
                    if (_state.value.isPlaying && endMs > startMs) {
                        try {
                            mp.seekTo(startMs)
                            mp.start()
                        } catch (_: IllegalStateException) {
                            stopPlayback()
                        }
                    } else {
                        stopPlayback()
                    }
                }
                setOnErrorListener { _, _, _ -> stopPlayback(); true }
                prepareAsync()
            }
        } catch (_: Exception) {
            stopPlayback()
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        try {
            player?.apply {
                try { setOnPreparedListener(null) } catch (_: Exception) {}
                try { setOnCompletionListener(null) } catch (_: Exception) {}
                try { setOnErrorListener(null) } catch (_: Exception) {}
                try { stop() } catch (_: Exception) {}
                try { release() } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        player = null
        soundVibrations.stop()
        _state.update { it.copy(isPlaying = false) }
    }

    override fun onCleared() {
        loadJob?.cancel()
        stopPlayback()
        super.onCleared()
    }

    private companion object {
        private const val TAG = "SoundEditor"
    }

    private data class AudioTiming(val durationMs: Long, val frameDurationMs: Long)

    private fun getAudioTiming(path: String): AudioTiming {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            val trackIndex = (0 until extractor.trackCount).firstOrNull { index ->
                extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return AudioTiming(0L, 1L)
            val format = extractor.getTrackFormat(trackIndex)
            val durationMs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                (format.getLong(MediaFormat.KEY_DURATION) / 1_000L).coerceAtLeast(0L)
            } else {
                0L
            }
            extractor.selectTrack(trackIndex)
            val firstSampleUs = extractor.sampleTime
            val frameDurationMs = if (firstSampleUs >= 0L && extractor.advance()) {
                val secondSampleUs = extractor.sampleTime
                if (secondSampleUs > firstSampleUs) {
                    ((secondSampleUs - firstSampleUs + 999L) / 1_000L).coerceAtLeast(1L)
                } else {
                    1L
                }
            } else {
                1L
            }
            AudioTiming(durationMs, frameDurationMs)
        } catch (_: Exception) {
            AudioTiming(0L, 1L)
        } finally {
            try { extractor.release() } catch (_: Exception) {}
        }
    }
}

internal fun buildRemoteAudioCacheIdentity(url: String, name: String): String = "$name::$url"

internal fun buildLocalAudioEditorIdentity(uri: String): String = "local::$uri"

internal const val MIN_RINGTONE_TRIM_MS: Long = 8_000L
internal const val MAX_RINGTONE_TRIM_MS: Long = 30_000L

internal fun shouldLoopTrimPreview(positionMs: Int, startMs: Int, endMs: Int): Boolean =
    endMs > startMs && positionMs >= endMs

internal fun defaultRingtoneTrimEndMs(durationMs: Long): Long =
    when {
        durationMs <= 0L -> 0L
        else -> durationMs.coerceAtMost(MAX_RINGTONE_TRIM_MS)
    }

internal fun defaultRingtoneTrimEndFraction(durationMs: Long): Float =
    when {
        durationMs <= 0L -> 1f
        durationMs <= MAX_RINGTONE_TRIM_MS -> 1f
        else -> (MAX_RINGTONE_TRIM_MS.toFloat() / durationMs).coerceIn(0.02f, 1f)
    }

internal fun clampTrimStartMs(
    requestedMs: Long,
    trimEndMs: Long,
    durationMs: Long,
    frameDurationMs: Long,
): Long {
    if (durationMs <= 0L || trimEndMs <= 0L) return 0L
    val maximum = (trimEndMs - frameDurationMs.coerceAtLeast(1L)).coerceAtLeast(0L)
    return requestedMs.coerceIn(0L, maximum)
}

internal fun clampTrimEndMs(
    requestedMs: Long,
    trimStartMs: Long,
    durationMs: Long,
    frameDurationMs: Long,
): Long {
    if (durationMs <= 0L) return 0L
    val minimum = (trimStartMs + frameDurationMs.coerceAtLeast(1L)).coerceAtMost(durationMs)
    return requestedMs.coerceIn(minimum, durationMs)
}

/** A shorter selection can leave no room for the fades it had. */
internal fun SoundEditorState.withFadesThatFit(): SoundEditorState = copy(
    fadeInMs = fadeInMs.coerceAtMost(maximumFadeMs),
    fadeOutMs = fadeOutMs.coerceAtMost(maximumFadeMs),
)

internal data class WaveformViewport(val zoom: Float, val startFraction: Float)

internal fun updateWaveformViewport(
    zoom: Float,
    startFraction: Float,
    zoomChange: Float,
    panFraction: Float,
    focusFraction: Float,
): WaveformViewport {
    val oldZoom = zoom.coerceIn(1f, MAX_WAVEFORM_ZOOM)
    val oldSpan = 1f / oldZoom
    val focus = focusFraction.coerceIn(0f, 1f)
    val focusInSource = startFraction + focus * oldSpan
    val newZoom = (oldZoom * zoomChange).coerceIn(1f, MAX_WAVEFORM_ZOOM)
    val newSpan = 1f / newZoom
    val maximumStart = (1f - newSpan).coerceAtLeast(0f)
    val newStart = (focusInSource - focus * newSpan - panFraction * oldSpan)
        .coerceIn(0f, maximumStart)
    return WaveformViewport(newZoom, newStart)
}

internal const val MAX_WAVEFORM_ZOOM = 8f

internal const val WAVEFORM_SAMPLES = 200
private const val UNAVAILABLE_WAVEFORM_LEVEL = 0.08f

/**
 * A flat line that keeps trimming usable when amplitudes can't be read. It replaces a sine wave
 * that looked like real audio; the screen pairs it with a notice.
 */
internal fun unavailableWaveform(samples: Int = WAVEFORM_SAMPLES): FloatArray =
    FloatArray(samples) { UNAVAILABLE_WAVEFORM_LEVEL }

internal val SOUND_EDITOR_PLAYBACK_SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

internal fun shouldReuseLoadedSound(
    loadedSoundKey: String?,
    requestedSoundKey: String,
    state: SoundEditorState,
): Boolean =
    loadedSoundKey == requestedSoundKey &&
        !state.isLocalFile &&
        (state.localFilePath != null || state.isLoading)

internal fun shouldReuseLoadedLocalUri(
    loadedSoundKey: String?,
    requestedLocalKey: String,
    state: SoundEditorState,
): Boolean =
    loadedSoundKey == requestedLocalKey &&
        state.isLocalFile &&
        (state.localFilePath != null || state.isLoading)

internal fun soundEditorEditGateMessage(sound: Sound, editConfirmed: Boolean): String? {
    val capability = sound.soundLicenseCapabilities().capability(SoundAction.EDIT)
    return when (capability.decision) {
        SoundActionDecision.ALLOWED -> null
        SoundActionDecision.CONFIRMATION_REQUIRED -> capability.reason.takeUnless { editConfirmed }
        SoundActionDecision.DISABLED -> capability.reason
    }
}

internal fun buildRemoteAudioCacheFileName(name: String, cacheIdentity: String, url: String): String {
    val ext = when {
        url.contains(".ogg", ignoreCase = true) -> ".ogg"
        url.contains(".wav", ignoreCase = true) -> ".wav"
        url.contains(".flac", ignoreCase = true) -> ".flac"
        else -> ".mp3"
    }
    val safeName = name.replace(NAME_SANITIZE_REGEX, "_").trim('_').ifBlank { "audio" }
    val scopedSuffix = cacheIdentity.hashCode().toUInt().toString(16)
    return "${safeName}_$scopedSuffix$ext"
}
