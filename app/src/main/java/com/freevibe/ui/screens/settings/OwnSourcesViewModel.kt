package com.freevibe.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.OwnSourceAddress
import com.freevibe.data.repository.OwnSourceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Adds, checks and removes the addresses the user takes pictures from. */
@HiltViewModel
class OwnSourcesViewModel @Inject constructor(
    private val prefs: PreferencesManager,
    private val repository: OwnSourceRepository,
) : ViewModel() {
    val sources: StateFlow<List<OwnSource>> =
        prefs.ownSources.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val switchedOn: StateFlow<Boolean> =
        prefs.ownSourcesSwitchedOn.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val statuses = repository.statuses

    private var removed: Pair<OwnSource, String>? = null
    private val _removedSource = MutableStateFlow<OwnSource?>(null)

    /** The address Undo brings back, until another one is added or removed. */
    val removedSource: StateFlow<OwnSource?> = _removedSource.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)

    /** True when the phone couldn't keep the last password, so that address wasn't added. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    fun check() = viewModelScope.launch { checkIfOn(prefs.ownSources.first()) }

    fun setSwitchedOn(on: Boolean) = viewModelScope.launch {
        prefs.setOwnSourcesSwitchedOn(on)
        checkIfOn(prefs.ownSources.first())
    }

    /** The first address switches the sources on. Adding one again changes its login. */
    fun add(address: OwnSourceAddress.Usable) = viewModelScope.launch {
        val added = prefs.ownSources.first()
        if (added.isEmpty()) prefs.setOwnSourcesSwitchedOn(true)
        val id = added.firstOrNull { it.url == address.url }?.id ?: UUID.randomUUID().toString()
        save(OwnSource(id, address.url, address.userName), address.password)
    }

    fun remove(source: OwnSource) = viewModelScope.launch {
        withContext(NonCancellable) {
            removed = source to prefs.ownSourcePassword(source.id)
            prefs.removeOwnSource(source.id)
            _removedSource.value = source
        }
    }

    fun undoRemove() = viewModelScope.launch {
        val (source, password) = removed ?: return@launch
        save(source, password)
    }

    private suspend fun save(source: OwnSource, password: String) {
        val saved = withContext(NonCancellable) { prefs.saveOwnSource(source, password) }
        _saveFailed.value = !saved
        if (!saved) return
        removed = null
        _removedSource.value = null
        checkIfOn(listOf(source))
    }

    /** Switched off means no address is asked, not even to see whether it works. */
    private suspend fun checkIfOn(sources: List<OwnSource>) {
        if (prefs.ownSourcesSwitchedOn.first()) repository.check(sources)
    }
}
