package com.freevibe.ui.screens.wallpapers

import android.content.Context
import com.freevibe.R
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.model.stableKey
import com.freevibe.service.WallpaperStyleLearningProfile
import com.freevibe.service.WallpaperStyleLearningSignal
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Owns the local wallpaper style-learning profile: signal recording, reset, and
 * the Discover filter. What it learns orders the pages still to come and leaves the
 * cards already shown where they are. Signal writes are serialized behind a [Mutex]
 * because apply, favorite, and skip signals arrive from independent coroutines whose
 * DataStore read-modify-write would otherwise interleave and drop signals.
 */
internal class WallpaperStyleActions(
    private val context: Context,
    private val prefs: PreferencesManager,
    private val browse: WallpaperBrowseViewModel,
    private val state: MutableStateFlow<WallpapersUiState>,
    private val scope: CoroutineScope,
) {
    private val styleLearningMutex = Mutex()

    /** Where each skipped card stood, so undoing puts it back there. */
    private val skippedFrom = mutableMapOf<String, Int>()

    fun skipWallpaper(wallpaper: Wallpaper) {
        scope.launch {
            recordSignal(wallpaper, WallpaperStyleLearningSignal.SKIPPED)
            skippedFrom[wallpaper.stableKey()] =
                state.value.wallpapers.indexOfFirst { it.stableKey() == wallpaper.stableKey() }
            state.update { s ->
                s.copy(
                    wallpapers = s.wallpapers.filterNot { it.stableKey() == wallpaper.stableKey() },
                )
            }
        }
    }

    fun undoSkipWallpaper(wallpaper: Wallpaper) {
        scope.launch {
            recordSignal(wallpaper, WallpaperStyleLearningSignal.UNSKIPPED)
            val place = skippedFrom.remove(wallpaper.stableKey())
            state.update { s ->
                if (s.wallpapers.any { it.stableKey() == wallpaper.stableKey() }) return@update s
                val index = place?.takeIf { it in s.wallpapers.indices } ?: s.wallpapers.size
                s.copy(wallpapers = s.wallpapers.take(index) + wallpaper + s.wallpapers.drop(index))
            }
        }
    }

    fun resetStyleLearning() {
        scope.launch {
            prefs.clearWallpaperStyleLearning()
        }
    }

    fun setDiscoverFilter(filter: WallpaperDiscoverFilter) {
        scope.launch {
            val preferredResolution = prefs.preferredResolution.first()
            val userStyles = browse.loadUserStyles()
            val styleLearningProfile = browse.loadStyleLearningProfile()
            val ranked = rankWallpapers(
                wallpapers = state.value.wallpapers,
                filter = filter,
                preferredResolution = preferredResolution,
                userStyles = userStyles,
                styleLearningProfile = styleLearningProfile,
            )
            state.update {
                it.copy(
                    discoverFilter = filter,
                    wallpapers = ranked,
                )
            }
        }
    }

    suspend fun recordSignal(
        wallpaper: Wallpaper,
        signal: WallpaperStyleLearningSignal,
    ) {
        styleLearningMutex.withLock {
            val current = WallpaperStyleLearningProfile.parse(prefs.wallpaperStyleLearningJson.first())
            val updated = current.record(wallpaper, signal)
            prefs.setWallpaperStyleLearningJson(WallpaperStyleLearningProfile.serialize(updated))
        }
    }
}
