package com.freevibe.ui.screens.patterns

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.repository.PatternWallpaperRepository
import com.freevibe.data.repository.patternPalette
import com.freevibe.data.repository.patternStyle
import com.freevibe.service.PatternPalette
import com.freevibe.service.PatternRecipe
import com.freevibe.service.PatternStyle
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.Random
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PatternState(
    /** Null for a mix. */
    val style: PatternStyle? = null,
    val palette: PatternPalette? = null,
    /** The picture on screen and what it was drawn from. The last one stays up while the next is drawn. */
    val recipe: PatternRecipe? = null,
    val picture: Bitmap? = null,
    val isBusy: Boolean = true,
    val failed: Boolean = false,
    /** A picture that was just saved, for the screen to open once. */
    val opened: Wallpaper? = null,
)

@HiltViewModel
class PatternViewModel @Inject constructor(
    private val patterns: PatternWallpaperRepository,
    private val prefs: PreferencesManager,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    val palettes: List<PatternPalette> = patterns.palettes

    private val _state = MutableStateFlow(PatternState())
    val state = _state.asStateFlow()

    // Kept, so the same picture comes back when Android has closed the app in the meantime.
    private val seed = savedState.getStateFlow(SEED, 0L)

    init {
        if (seed.value == 0L) drawAnother()
        viewModelScope.launch {
            combine(prefs.patternStyle, prefs.patternPalette, seed, ::Triple)
                .distinctUntilChanged()
                .collectLatest { (style, palette, seed) -> draw(patternStyle(style), patternPalette(palette), seed) }
        }
    }

    fun setStyle(style: PatternStyle?) {
        viewModelScope.launch { prefs.setPatternStyle(style?.key.orEmpty()) }
    }

    fun setPalette(palette: PatternPalette?) {
        viewModelScope.launch { prefs.setPatternPalette(palette?.key.orEmpty()) }
    }

    fun drawAnother() {
        savedState[SEED] = Random().nextLong()
    }

    /** Saves the picture on screen at full size, ready for the usual wallpaper screen. */
    fun open() {
        val recipe = _state.value.recipe ?: return
        val picture = _state.value.picture ?: return
        if (_state.value.isBusy) return
        _state.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                val wallpaper = patterns.save(recipe, picture)
                _state.update { it.copy(isBusy = false, opened = wallpaper) }
            } catch (_: IOException) {
                _state.update { it.copy(isBusy = false, failed = true) }
            }
        }
    }

    fun onOpened() = _state.update { it.copy(opened = null) }

    fun onFailureShown() = _state.update { it.copy(failed = false) }

    private suspend fun draw(style: PatternStyle?, palette: PatternPalette?, seed: Long) {
        _state.update { it.copy(style = style, palette = palette, isBusy = true) }
        try {
            val recipe = patterns.recipe(style, palette, seed)
            val picture = withContext(Dispatchers.Default) { patterns.draw(recipe) }
            _state.update { it.copy(recipe = recipe, picture = picture, isBusy = false) }
        } catch (_: IOException) {
            _state.update { it.copy(isBusy = false, failed = true) }
        }
    }

    private companion object {
        const val SEED = "seed"
    }
}
