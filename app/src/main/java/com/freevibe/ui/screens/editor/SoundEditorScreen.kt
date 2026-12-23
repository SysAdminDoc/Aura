package com.freevibe.ui.screens.editor

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.freevibe.R
import com.freevibe.data.model.ContentType
import com.freevibe.data.model.Sound
import com.freevibe.data.model.stableKey
import com.freevibe.service.AudioFadeCurve
import com.freevibe.service.LOUDNESS_TARGET_LUFS
import com.freevibe.service.SoundVibration
import com.freevibe.service.VibrationSupport
import com.freevibe.service.decibelsToGain
import com.freevibe.ui.components.AuraSnackbarHost
import com.freevibe.ui.components.AuraStateAction
import com.freevibe.ui.components.AuraStateCard
import com.freevibe.ui.screens.sounds.PreviewPlaybackStatus
import com.freevibe.ui.theme.AuraShapes
import com.freevibe.util.tryStartActivity
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.max

// ── UI ────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoundEditorScreen(
    soundId: String? = null,
    fallbackSound: Sound? = null,
    initialLocalUri: Uri? = null,
    editConfirmed: Boolean = false,
    onBack: () -> Unit,
    recoveryViewModel: com.freevibe.ui.screens.sounds.SoundsViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
    viewModel: SoundEditorViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exportFormats by viewModel.exportFormats.collectAsStateWithLifecycle()
    val currentSelectedSound by recoveryViewModel.selectedSound.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val playPreviewLabel = stringResource(R.string.a11y_play_preview)
    val pausePreviewLabel = stringResource(R.string.a11y_pause_preview)
    val playingState = stringResource(R.string.a11y_preview_playing)
    val readyState = stringResource(R.string.a11y_ready)
    val fadeInLabel = stringResource(R.string.a11y_fade_in)
    val fadeOutLabel = stringResource(R.string.a11y_fade_out)
    val fadeInState = stringResource(R.string.a11y_duration_ms, state.fadeInMs)
    val fadeOutState = stringResource(R.string.a11y_duration_ms, state.fadeOutMs)
    val writeSettingsTitle = stringResource(R.string.write_settings_title)
    val writeSettingsBody = stringResource(R.string.write_settings_body)
    val openSettingsLabel = stringResource(R.string.write_settings_open)
    val writeSettingsUnavailable = stringResource(R.string.write_settings_unavailable)
    val soundSettingsUnavailable = stringResource(R.string.editor_sound_vibration_settings_unavailable)
    val context = LocalContext.current
    // Reading a string off LocalContext is not a composition read. LocalResources is.
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var writeSettingsRefresh by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                writeSettingsRefresh += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val canWriteSettings = remember(writeSettingsRefresh, state.isApplying) { viewModel.canWriteSettings() }
    val canOpenWriteSettings = remember(writeSettingsRefresh) { viewModel.canOpenWriteSettings() }
    fun openWriteSettings() {
        if (!canOpenWriteSettings) {
            scope.launch { snackbarHostState.showSnackbar(writeSettingsUnavailable) }
            return
        }
        runCatching { context.startActivity(viewModel.requestWriteSettings()) }
            .onFailure { scope.launch { snackbarHostState.showSnackbar(writeSettingsUnavailable) } }
    }
    val editorIdentityKey = remember(soundId, fallbackSound?.source, fallbackSound?.previewUrl, fallbackSound?.downloadUrl, initialLocalUri, editConfirmed) {
        listOf(
            soundId.orEmpty(),
            fallbackSound?.source?.name.orEmpty(),
            fallbackSound?.previewUrl.orEmpty(),
            fallbackSound?.downloadUrl.orEmpty(),
            initialLocalUri?.toString().orEmpty(),
            editConfirmed.toString(),
        ).joinToString("|")
    }
    var selectionResolved by remember(editorIdentityKey) {
        mutableStateOf<Boolean?>(if (soundId == null) true else null)
    }

    // Local file picker
    val filePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { viewModel.loadFromLocalUri(it) }
    }

    LaunchedEffect(initialLocalUri) {
        initialLocalUri?.let { viewModel.loadFromLocalUri(it) }
    }

    LaunchedEffect(state.success) {
        state.success?.let { snackbarHostState.showSnackbar(it); viewModel.clearMessages() }
    }
    LaunchedEffect(state.error) {
        state.error?.let {
            snackbarHostState.showSnackbar(resources.getString(R.string.common_error_format, it))
            viewModel.clearMessages()
        }
    }
    LaunchedEffect(soundId, fallbackSound?.source, fallbackSound?.previewUrl, fallbackSound?.downloadUrl, editConfirmed) {
        if (soundId == null) {
            selectionResolved = true
        } else {
            val sound = fallbackSound?.let {
                recoveryViewModel.resolveSound(
                    id = soundId,
                    source = it.source,
                    previewUrl = it.previewUrl.takeIf { url -> url.isNotBlank() },
                    downloadUrl = it.downloadUrl.takeIf { url -> url.isNotBlank() },
                ) ?: it
            } ?: recoveryViewModel.resolveSound(soundId)
            selectionResolved = sound?.let { viewModel.loadSound(it, editConfirmed = editConfirmed) } ?: false
        }
    }
    LaunchedEffect(soundId, currentSelectedSound?.stableKey(), initialLocalUri) {
        if (soundId == null && initialLocalUri == null) {
            currentSelectedSound?.let { viewModel.loadSound(it) }
        }
    }

    // NX-13: unsaved-changes guard. Backing out unintentionally loses a
    // careful trim, fade, or speed pass before platform export finishes.
    val hasUnsavedChanges = hasUnsavedSoundEdits(state)
    var showSoundDiscardConfirm by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = hasUnsavedChanges && !state.isApplying) {
        showSoundDiscardConfirm = true
    }
    if (showSoundDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showSoundDiscardConfirm = false },
            title = { Text(stringResource(R.string.editor_sound_discard_title)) },
            text = { Text(stringResource(R.string.editor_sound_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showSoundDiscardConfirm = false
                    onBack()
                }) { Text(stringResource(R.string.common_discard)) }
            },
            dismissButton = {
                TextButton(onClick = { showSoundDiscardConfirm = false }) { Text(stringResource(R.string.common_keep_editing)) }
            },
            shape = AuraShapes.Medium,
        )
    }

    Scaffold(
        snackbarHost = { AuraSnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (soundId == null) R.string.editor_sound_create_title else R.string.editor_sound_edit_title)) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (hasUnsavedChanges && !state.isApplying) showSoundDiscardConfirm = true else onBack()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) }
                },
                actions = {
                    if (viewModel.canUndo) {
                        IconButton(onClick = { viewModel.undo() }) {
                            Icon(Icons.AutoMirrored.Filled.Undo, stringResource(R.string.editor_sound_undo))
                        }
                    }
                    IconButton(onClick = { filePicker.launch("audio/*") }) {
                        Icon(Icons.Default.FolderOpen, stringResource(R.string.editor_sound_open_file))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
    ) { padding ->
        if (soundId != null && selectionResolved == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.editor_sound_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            return@Scaffold
        }

        if (soundId != null && selectionResolved == false) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                AuraStateCard(
                    icon = Icons.Default.MusicOff,
                    title = stringResource(R.string.editor_sound_unavailable_title),
                    description = stringResource(R.string.editor_sound_unavailable_body),
                    tone = MaterialTheme.colorScheme.tertiary,
                    primaryAction = AuraStateAction(stringResource(R.string.editor_sound_unavailable_action), Icons.AutoMirrored.Filled.ArrowBack, onBack),
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // File name
            Text(
                state.fileName.ifEmpty { stringResource(R.string.editor_sound_no_audio) },
                style = MaterialTheme.typography.titleLarge,
            )

            if (state.isLoading) {
                Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = AuraShapes.Medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            CircularProgressIndicator(strokeWidth = 2.dp)
                            Spacer(Modifier.height(10.dp))
                            Text(stringResource(R.string.editor_sound_preparing_waveform), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(R.string.editor_sound_preparing_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else if (state.waveform.isEmpty() && state.localFilePath == null) {
                Box(
                    Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    AuraStateCard(
                        icon = Icons.Default.AudioFile,
                        title = stringResource(R.string.editor_sound_open_title),
                        description = stringResource(R.string.editor_sound_open_body),
                        tone = MaterialTheme.colorScheme.primary,
                        primaryAction = AuraStateAction(
                            label = stringResource(R.string.editor_sound_browse),
                            icon = Icons.Default.FolderOpen,
                            onClick = { filePicker.launch("audio/*") },
                        ),
                    )
                }
            } else if (state.waveform.isNotEmpty()) {
                // Waveform with trim handles
                WaveformView(
                    waveform = state.waveform,
                    trimStart = state.trimStartFraction,
                    trimEnd = state.trimEndFraction,
                    playbackPosition = state.playbackPosition,
                    isPlaying = state.isPlaying,
                    fadeInFraction = if (state.durationMs > 0) state.fadeInMs.toFloat() / state.durationMs else 0f,
                    fadeOutFraction = if (state.durationMs > 0) state.fadeOutMs.toFloat() / state.durationMs else 0f,
                    exportStart = state.exportStartFraction,
                    gain = state.loudnessChange?.let { decibelsToGain(it.gainDb) } ?: 1f,
                    zoom = state.waveformZoom,
                    viewportStart = state.waveformViewportStart,
                    onDragStart = { viewModel.saveUndo() },
                    onTrimStartChange = { viewModel.setTrimStart(it) },
                    onTrimEndChange = { viewModel.setTrimEnd(it) },
                    onViewportTransform = { zoomChange, panFraction, focusFraction ->
                        viewModel.transformWaveformViewport(zoomChange, panFraction, focusFraction)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                )
                if (state.waveformUnavailable) {
                    Text(
                        stringResource(R.string.editor_sound_waveform_unavailable),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.editor_sound_zoom_hint, state.waveformZoom),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row {
                        IconButton(
                            onClick = { viewModel.transformWaveformViewport(1f / 1.5f, 0f, 0.5f) },
                            enabled = state.waveformZoom > 1f,
                        ) {
                            Icon(Icons.Default.ZoomOut, stringResource(R.string.editor_sound_zoom_out))
                        }
                        IconButton(
                            onClick = { viewModel.resetWaveformViewport() },
                            enabled = state.waveformZoom > 1f,
                        ) {
                            Icon(Icons.Default.CenterFocusStrong, stringResource(R.string.editor_sound_zoom_reset))
                        }
                        IconButton(
                            onClick = { viewModel.transformWaveformViewport(1.5f, 0f, 0.5f) },
                            enabled = state.waveformZoom < MAX_WAVEFORM_ZOOM,
                        ) {
                            Icon(Icons.Default.ZoomIn, stringResource(R.string.editor_sound_zoom_in))
                        }
                    }
                }

                // Exact millisecond bounds
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MillisecondField(
                        value = state.trimStartMs,
                        label = stringResource(R.string.editor_sound_trim_start),
                        onEditStart = viewModel::saveUndo,
                        onCommit = viewModel::setTrimStartMs,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        stringResource(R.string.editor_sound_duration, formatMs(state.trimDurationMs)),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    MillisecondField(
                        value = state.trimEndMs,
                        label = stringResource(R.string.editor_sound_trim_end),
                        onEditStart = viewModel::saveUndo,
                        onCommit = viewModel::setTrimEndMs,
                        modifier = Modifier.weight(1f),
                    )
                }

                TrimGuidance(trimDurationMs = state.trimDurationMs)

                // Playback controls
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    IconButton(
                        onClick = { viewModel.togglePlayback() },
                        modifier = Modifier
                            .size(64.dp)
                            .clip(AuraShapes.Medium)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .semantics {
                                contentDescription = if (state.isPlaying) pausePreviewLabel else playPreviewLabel
                                stateDescription = if (state.isPlaying) playingState else readyState
                                onClick(label = if (state.isPlaying) pausePreviewLabel else playPreviewLabel, action = null)
                            },
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }

                Text(
                    stringResource(R.string.editor_sound_playback_speed),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SOUND_EDITOR_PLAYBACK_SPEEDS.forEach { speed ->
                        FilterChip(
                            selected = state.playbackSpeed == speed,
                            onClick = {
                                viewModel.saveUndo()
                                viewModel.setPlaybackSpeed(speed)
                            },
                            label = { Text(formatPlaybackSpeed(speed)) },
                            enabled = !state.isApplying,
                        )
                    }
                }
                Text(
                    stringResource(R.string.editor_sound_pitch_preserved),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                // Fade controls
                Text(stringResource(R.string.editor_sound_fade_effects), style = MaterialTheme.typography.labelLarge)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // Fade In
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.editor_sound_fade_in, state.fadeInMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        var fadeInUndoSaved by remember { mutableStateOf(false) }
                        Slider(
                            value = state.fadeInMs.toFloat(),
                            onValueChange = {
                                if (!fadeInUndoSaved) { viewModel.saveUndo(); fadeInUndoSaved = true }
                                viewModel.setFadeIn(it.toLong())
                            },
                            onValueChangeFinished = { fadeInUndoSaved = false },
                            valueRange = 0f..state.maximumFadeMs.toFloat(),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .semantics {
                                    contentDescription = fadeInLabel
                                    stateDescription = fadeInState
                                    progressBarRangeInfo = ProgressBarRangeInfo(
                                        state.fadeInMs.toFloat(),
                                        0f..state.maximumFadeMs.toFloat(),
                                    )
                                },
                        )
                    }
                    // Fade Out
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.editor_sound_fade_out, state.fadeOutMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        var fadeOutUndoSaved by remember { mutableStateOf(false) }
                        Slider(
                            value = state.fadeOutMs.toFloat(),
                            onValueChange = {
                                if (!fadeOutUndoSaved) { viewModel.saveUndo(); fadeOutUndoSaved = true }
                                viewModel.setFadeOut(it.toLong())
                            },
                            onValueChangeFinished = { fadeOutUndoSaved = false },
                            valueRange = 0f..state.maximumFadeMs.toFloat(),
                            modifier = Modifier
                                .heightIn(min = 40.dp)
                                .semantics {
                                    contentDescription = fadeOutLabel
                                    stateDescription = fadeOutState
                                    progressBarRangeInfo = ProgressBarRangeInfo(
                                        state.fadeOutMs.toFloat(),
                                        0f..state.maximumFadeMs.toFloat(),
                                    )
                                },
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudioFadeCurve.entries.forEach { curve ->
                        val label = stringResource(
                            when (curve) {
                                AudioFadeCurve.LINEAR -> R.string.editor_sound_fade_curve_linear
                                AudioFadeCurve.SMOOTH -> R.string.editor_sound_fade_curve_smooth
                                AudioFadeCurve.EXPONENTIAL -> R.string.editor_sound_fade_curve_exponential
                            },
                        )
                        FilterChip(
                            selected = state.fadeCurve == curve,
                            onClick = {
                                viewModel.saveUndo()
                                viewModel.setFadeCurve(curve)
                            },
                            label = { Text(label) },
                        )
                    }
                }

                SilenceAndLoudness(
                    state = state,
                    onTrimLeadingSilence = {
                        viewModel.saveUndo()
                        viewModel.setTrimLeadingSilence(it)
                    },
                    onNormalizeLoudness = {
                        viewModel.saveUndo()
                        viewModel.setNormalizeLoudness(it)
                    },
                )

                VibrationPicker(
                    selected = state.vibration,
                    support = viewModel.vibrationSupport,
                    enabled = !state.isApplying,
                    onSelect = viewModel::setVibration,
                    onOpenSoundSettings = {
                        val opened = context.tryStartActivity(
                            Intent(android.provider.Settings.ACTION_SOUND_SETTINGS),
                            "sound settings",
                        )
                        if (!opened) scope.launch { snackbarHostState.showSnackbar(soundSettingsUnavailable) }
                    },
                )

                // Export settings
                Text(stringResource(R.string.editor_sound_export_settings), style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    exportFormats.forEach { format ->
                        FilterChip(
                            selected = state.exportFormat == format,
                            onClick = { viewModel.setExportFormat(format) },
                            label = { Text(format.name, style = MaterialTheme.typography.labelSmall) },
                            enabled = !state.isApplying && !state.losslessCut,
                        )
                    }
                }
                if (state.canUseLosslessCut) {
                    FilterChip(
                        selected = state.losslessCut,
                        onClick = { viewModel.setLosslessCut(!state.losslessCut) },
                        label = { Text(stringResource(R.string.editor_sound_lossless_cut)) },
                        enabled = !state.isApplying,
                    )
                    Text(
                        stringResource(R.string.editor_sound_lossless_cut_info),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.losslessCut && state.exportFormat.bitratesKbps.isNotEmpty()) {
                    Text(stringResource(R.string.editor_sound_export_bitrate), style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.exportFormat.bitratesKbps.forEach { bitrate ->
                            FilterChip(
                                selected = state.exportBitrateKbps == bitrate,
                                onClick = { viewModel.setExportBitrate(bitrate) },
                                label = { Text(stringResource(R.string.editor_sound_bitrate_value, bitrate)) },
                                enabled = !state.isApplying,
                            )
                        }
                    }
                } else if (!state.losslessCut) {
                    Text(
                        stringResource(R.string.editor_sound_lossless_export),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = viewModel::exportTrimmed,
                    enabled = !state.isApplying,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = AuraShapes.Medium,
                ) {
                    if (state.isApplying) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.SaveAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.editor_sound_export_to_music))
                    }
                }

                // Apply buttons
                Text(stringResource(R.string.editor_sound_apply_as), style = MaterialTheme.typography.labelLarge)
                if (!canWriteSettings) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                        contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        shape = AuraShapes.Medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.22f)),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Column(Modifier.weight(1f)) {
                                Text(writeSettingsTitle, style = MaterialTheme.typography.labelLarge)
                                Text(writeSettingsBody, style = MaterialTheme.typography.bodySmall)
                            }
                            TextButton(onClick = ::openWriteSettings, enabled = canOpenWriteSettings) {
                                Text(openSettingsLabel)
                            }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ApplyBtn(stringResource(R.string.editor_sound_apply_ringtone), Modifier.weight(1f), state.isApplying, enabled = canWriteSettings) {
                        viewModel.applyTrimmed(ContentType.RINGTONE)
                    }
                    ApplyBtn(stringResource(R.string.editor_sound_apply_notification), Modifier.weight(1f), state.isApplying, enabled = canWriteSettings) {
                        viewModel.applyTrimmed(ContentType.NOTIFICATION)
                    }
                    ApplyBtn(stringResource(R.string.editor_sound_apply_alarm), Modifier.weight(1f), state.isApplying, enabled = canWriteSettings) {
                        viewModel.applyTrimmed(ContentType.ALARM)
                    }
                }
            }
        }
        // Last, so the controls aren't drawn over it.
        PreviewPlaybackStatus(
            isPreparing = false,
            isPlaying = state.isPlaying,
            soundName = state.fileName,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun MillisecondField(
    value: Long,
    label: String,
    onEditStart: () -> Unit,
    onCommit: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    var wasFocused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    fun commit() {
        onCommit(text.toLongOrNull() ?: value)
    }
    OutlinedTextField(
        value = text,
        onValueChange = { updated ->
            text = updated.filter(Char::isDigit).take(10)
        },
        label = { Text(label) },
        suffix = { Text(stringResource(R.string.editor_sound_milliseconds_suffix)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                commit()
                focusManager.clearFocus()
            },
        ),
        modifier = modifier.onFocusChanged { focusState ->
            if (focusState.isFocused && !wasFocused) onEditStart()
            if (!focusState.isFocused && wasFocused) commit()
            wasFocused = focusState.isFocused
        },
    )
}

/** Both change the export only, so the waveform above and these lines are where the change shows first. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SilenceAndLoudness(
    state: SoundEditorState,
    onTrimLeadingSilence: (Boolean) -> Unit,
    onNormalizeLoudness: (Boolean) -> Unit,
) {
    val canChange = state.levels != null && !state.isApplying
    Text(stringResource(R.string.editor_sound_levels), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = state.trimLeadingSilence,
            onClick = { onTrimLeadingSilence(!state.trimLeadingSilence) },
            label = { Text(stringResource(R.string.editor_sound_trim_silence)) },
            enabled = canChange,
        )
        FilterChip(
            selected = state.normalizeLoudness,
            onClick = { onNormalizeLoudness(!state.normalizeLoudness) },
            label = { Text(stringResource(R.string.editor_sound_normalize)) },
            enabled = canChange,
        )
    }
    val change = state.loudnessChange
    val notes = buildList {
        if (state.levels == null) {
            add(
                stringResource(
                    if (state.waveformUnavailable) {
                        R.string.editor_sound_levels_unavailable
                    } else {
                        R.string.editor_sound_levels_measuring
                    },
                ),
            )
        }
        if (state.trimLeadingSilence) {
            val skippedMs = state.exportStartMs - state.trimStartMs
            add(
                if (skippedMs > 0L) {
                    stringResource(R.string.editor_sound_trim_silence_skips, skippedMs / 1_000f)
                } else {
                    stringResource(R.string.editor_sound_trim_silence_none)
                },
            )
        }
        if (state.normalizeLoudness) {
            add(
                when {
                    change == null -> stringResource(R.string.editor_sound_normalize_silent)
                    change.reachesTarget ->
                        stringResource(R.string.editor_sound_normalize_reaches, change.gainDb, LOUDNESS_TARGET_LUFS.toInt())
                    else -> stringResource(R.string.editor_sound_normalize_held_back, change.gainDb)
                },
            )
            add(stringResource(R.string.editor_sound_normalize_preview))
        }
    }
    notes.forEach { note ->
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The vibration patterns on offer for the loaded sound, and what Android does with the one picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VibrationPicker(
    selected: SoundVibration?,
    support: VibrationSupport,
    enabled: Boolean,
    onSelect: (SoundVibration?) -> Unit,
    onOpenSoundSettings: () -> Unit,
) {
    Text(stringResource(R.string.editor_sound_vibration), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(null) + SoundVibration.entries).forEach { vibration ->
            FilterChip(
                selected = selected == vibration,
                onClick = { onSelect(vibration) },
                label = {
                    Text(
                        stringResource(
                            when (vibration) {
                                null -> R.string.editor_sound_vibration_none
                                SoundVibration.PULSE -> R.string.editor_sound_vibration_pulse
                                SoundVibration.HEARTBEAT -> R.string.editor_sound_vibration_heartbeat
                                SoundVibration.RISING -> R.string.editor_sound_vibration_rising
                                SoundVibration.TRIPLE_TAP -> R.string.editor_sound_vibration_triple_tap
                            },
                        ),
                    )
                },
                enabled = enabled,
            )
        }
    }
    val notes = listOfNotNull(
        when (support) {
            VibrationSupport.SMOOTH -> null
            VibrationSupport.STEPPED -> stringResource(R.string.editor_sound_vibration_stepped)
            VibrationSupport.NONE -> stringResource(R.string.editor_sound_vibration_unavailable)
        },
        stringResource(R.string.editor_sound_vibration_limit),
    )
    notes.forEach { note ->
        Text(
            note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    TextButton(onClick = onOpenSoundSettings) {
        Text(stringResource(R.string.editor_sound_vibration_settings))
    }
}

@Composable
private fun TrimGuidance(trimDurationMs: Long) {
    val isIdealRingtoneLength = trimDurationMs in MIN_RINGTONE_TRIM_MS..MAX_RINGTONE_TRIM_MS
    val isVeryShort = trimDurationMs in 1 until MIN_RINGTONE_TRIM_MS
    val containerColor = when {
        isIdealRingtoneLength -> MaterialTheme.colorScheme.primaryContainer
        isVeryShort -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.errorContainer
    }
    val contentColor = when {
        isIdealRingtoneLength -> MaterialTheme.colorScheme.onPrimaryContainer
        isVeryShort -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onErrorContainer
    }
    val title = when {
        isIdealRingtoneLength -> stringResource(R.string.editor_sound_guidance_ready)
        isVeryShort -> stringResource(R.string.editor_sound_guidance_short)
        else -> stringResource(R.string.editor_sound_guidance_long)
    }
    val body = when {
        isIdealRingtoneLength -> stringResource(R.string.editor_sound_guidance_ready_body)
        isVeryShort -> stringResource(R.string.editor_sound_guidance_short_body)
        else -> stringResource(R.string.editor_sound_guidance_long_body)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = containerColor,
        contentColor = contentColor,
        shape = AuraShapes.Medium,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(22.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.labelLarge)
                Text(body, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ApplyBtn(text: String, modifier: Modifier, isLoading: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val applyLabel = stringResource(R.string.a11y_set_trimmed_audio_as, text)
    val applyState = if (isLoading) {
        stringResource(R.string.a11y_applying)
    } else if (!enabled) {
        stringResource(R.string.write_settings_required_short)
    } else {
        stringResource(R.string.a11y_ready)
    }
    Button(
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .semantics {
                stateDescription = applyState
                onClick(label = applyLabel, action = null)
            },
        enabled = enabled && !isLoading,
        shape = AuraShapes.Medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        if (isLoading) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        else Text(text, style = MaterialTheme.typography.labelMedium)
    }
}

/** Waveform visualization with draggable trim handles + fade overlays */
@Composable
private fun WaveformView(
    waveform: FloatArray,
    trimStart: Float,
    trimEnd: Float,
    playbackPosition: Float,
    isPlaying: Boolean,
    onTrimStartChange: (Float) -> Unit,
    onTrimEndChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    fadeInFraction: Float = 0f,
    fadeOutFraction: Float = 0f,
    exportStart: Float = trimStart,
    gain: Float = 1f,
    zoom: Float = 1f,
    viewportStart: Float = 0f,
    onDragStart: () -> Unit = {},
    onViewportTransform: (zoomChange: Float, panFraction: Float, focusFraction: Float) -> Unit = { _, _, _ -> },
) {
    val primary = MaterialTheme.colorScheme.primary
    val dimmed = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f)
    val playhead = MaterialTheme.colorScheme.tertiary
    val fadeColor = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)
    val trimStartPercent = (trimStart.coerceIn(0f, 1f) * 100).toInt()
    val trimEndPercent = (trimEnd.coerceIn(0f, 1f) * 100).toInt()
    val trimDescription = stringResource(R.string.a11y_trim_waveform)
    val trimState = stringResource(R.string.a11y_trim_range, trimStartPercent, trimEndPercent)
    val playbackState = if (isPlaying) {
        stringResource(R.string.a11y_playing_percent, (playbackPosition.coerceIn(0f, 1f) * 100).toInt())
    } else {
        stringResource(R.string.a11y_stopped)
    }
    val trimPlaybackState = stringResource(R.string.a11y_trim_playback_state, trimState, playbackState)
    val waveformState = stringResource(R.string.editor_sound_waveform_state, trimPlaybackState, zoom)
    val visibleSpan = 1f / zoom.coerceIn(1f, MAX_WAVEFORM_ZOOM)
    val clampedViewportStart = viewportStart.coerceIn(0f, (1f - visibleSpan).coerceAtLeast(0f))
    val currentTrimStart by rememberUpdatedState(trimStart)
    val currentTrimEnd by rememberUpdatedState(trimEnd)
    val currentVisibleSpan by rememberUpdatedState(visibleSpan)
    val currentViewportStart by rememberUpdatedState(clampedViewportStart)
    val currentOnTrimStartChange by rememberUpdatedState(onTrimStartChange)
    val currentOnTrimEndChange by rememberUpdatedState(onTrimEndChange)
    val currentOnViewportTransform by rememberUpdatedState(onViewportTransform)

    Box(
        modifier = modifier
            .clip(AuraShapes.Medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .semantics {
                contentDescription = trimDescription
                stateDescription = waveformState
                progressBarRangeInfo = ProgressBarRangeInfo(playbackPosition.coerceIn(0f, 1f), 0f..1f)
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var transformed = false
                        var undoSaved = false
                        var movingStartHandle: Boolean? = null
                        var hasPressedPointers = true
                        do {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.size >= 2) {
                                transformed = true
                                val zoomChange = event.calculateZoom()
                                val pan = event.calculatePan()
                                val centroid = event.calculateCentroid(useCurrent = true)
                                if (zoomChange != 1f || pan.x != 0f) {
                                    currentOnViewportTransform(
                                        zoomChange,
                                        pan.x / size.width.coerceAtLeast(1),
                                        centroid.x / size.width.coerceAtLeast(1),
                                    )
                                    pressed.forEach { it.consume() }
                                }
                            } else if (pressed.size == 1 && !transformed) {
                                if (!undoSaved) {
                                    onDragStart()
                                    undoSaved = true
                                }
                                val localFraction = (pressed.first().position.x / size.width.coerceAtLeast(1))
                                    .coerceIn(0f, 1f)
                                val fraction = currentViewportStart + localFraction * currentVisibleSpan
                                if (movingStartHandle == null) {
                                    movingStartHandle = abs(fraction - currentTrimStart) < abs(fraction - currentTrimEnd)
                                }
                                if (movingStartHandle == true) currentOnTrimStartChange(fraction)
                                else currentOnTrimEndChange(fraction)
                                pressed.first().consume()
                            }
                            hasPressedPointers = event.changes.any { it.pressed }
                        } while (hasPressedPointers)
                    }
                },
        ) {
            val w = size.width
            val h = size.height
            val centerY = h / 2
            val barWidth = w / (waveform.size * visibleSpan).coerceAtLeast(1f)
            val maxAmp = h * 0.45f
            fun sourceToX(fraction: Float): Float =
                ((fraction - clampedViewportStart) / visibleSpan) * w

            // Draw waveform bars
            for (i in waveform.indices) {
                val fraction = i.toFloat() / (waveform.size - 1).coerceAtLeast(1)
                if (fraction < clampedViewportStart || fraction > clampedViewportStart + visibleSpan) continue
                val x = sourceToX(fraction)
                val amplitude = (waveform[i] * gain).coerceAtMost(1f) * maxAmp
                val inTrim = fraction in exportStart..trimEnd
                val color = if (inTrim) primary else dimmed

                drawLine(
                    color = color,
                    start = Offset(x, centerY - amplitude),
                    end = Offset(x, centerY + amplitude),
                    strokeWidth = max(barWidth - 1f, 1f),
                )
            }

            // Dimmed overlay outside trim region
            drawRect(
                color = Color.Black.copy(alpha = 0.4f),
                topLeft = Offset(0f, 0f),
                size = androidx.compose.ui.geometry.Size(sourceToX(exportStart).coerceIn(0f, w), h),
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.4f),
                topLeft = Offset(sourceToX(trimEnd).coerceIn(0f, w), 0f),
                size = androidx.compose.ui.geometry.Size((w - sourceToX(trimEnd).coerceIn(0f, w)).coerceAtLeast(0f), h),
            )

            // Fade in overlay (triangle)
            if (fadeInFraction > 0f) {
                val fadeInX = sourceToX(exportStart + fadeInFraction).coerceIn(0f, w)
                val fadeStartX = sourceToX(exportStart).coerceIn(0f, w)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(fadeStartX, 0f)
                    lineTo(fadeStartX, h)
                    lineTo(fadeInX, h)
                    close()
                }
                drawPath(path, fadeColor)
            }

            // Fade out overlay (triangle)
            if (fadeOutFraction > 0f) {
                val fadeOutStartX = sourceToX(trimEnd - fadeOutFraction).coerceIn(0f, w)
                val trimEndX = sourceToX(trimEnd).coerceIn(0f, w)
                val path = androidx.compose.ui.graphics.Path().apply {
                    moveTo(trimEndX, 0f)
                    lineTo(trimEndX, h)
                    lineTo(fadeOutStartX, h)
                    close()
                }
                drawPath(path, fadeColor)
            }

            // Trim handles
            val trimStartX = sourceToX(trimStart)
            val trimEndX = sourceToX(trimEnd)
            if (trimStartX in 0f..w) drawTrimHandle(trimStartX, h, primary)
            if (trimEndX in 0f..w) drawTrimHandle(trimEndX, h, primary)

            // Playback position
            if (isPlaying) {
                drawLine(
                    color = playhead,
                    start = Offset(sourceToX(playbackPosition), 0f),
                    end = Offset(sourceToX(playbackPosition), h),
                    strokeWidth = 2.dp.toPx(),
                )
            }
        }
    }
}

private fun DrawScope.drawTrimHandle(x: Float, height: Float, color: Color) {
    drawLine(
        color = color,
        start = Offset(x, 0f),
        end = Offset(x, height),
        strokeWidth = 3.dp.toPx(),
    )
    drawCircle(
        color = color,
        radius = 8.dp.toPx(),
        center = Offset(x, 8.dp.toPx()),
    )
    drawCircle(
        color = color,
        radius = 8.dp.toPx(),
        center = Offset(x, height - 8.dp.toPx()),
    )
}

internal fun formatPlaybackSpeed(speed: Float): String = "${speed.toString().removeSuffix(".0")}×"

internal fun hasUnsavedSoundEdits(state: SoundEditorState): Boolean =
    state.trimStartMs != 0L ||
        state.trimEndMs != defaultRingtoneTrimEndMs(state.durationMs) ||
        state.fadeInMs != 0L ||
        state.fadeOutMs != 0L ||
        state.fadeCurve != AudioFadeCurve.LINEAR ||
        state.playbackSpeed != 1f ||
        state.trimLeadingSilence ||
        state.normalizeLoudness

private fun formatMs(ms: Long): String {
    val totalSec = ms / 1000
    val min = totalSec / 60
    val sec = totalSec % 60
    val frac = (ms % 1000) / 100
    // Locale.ROOT: this is a mm:ss.f timestamp, not a localized number — keep '.' as separator
    // so Arabic/Persian locales don't substitute Eastern-Arabic digits and confuse layout math.
    return String.format(java.util.Locale.ROOT, "%d:%02d.%d", min, sec, frac)
}
