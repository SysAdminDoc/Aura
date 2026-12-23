package com.freevibe.ui.screens.favorites

import android.Manifest
import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.freevibe.R
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.LocalMediaStatus
import com.freevibe.data.model.isSourceUnavailable
import com.freevibe.data.model.needsLocalMediaRelink
import com.freevibe.data.model.stableKey
import com.freevibe.data.model.toVideoWallpaperItem
import com.freevibe.service.LocalMediaRelinkOutcome
import com.freevibe.ui.components.AuraSnackbarHost
import com.freevibe.ui.components.AuraStateAction
import com.freevibe.ui.components.AuraStateCard
import com.freevibe.ui.components.ContactsPermissionDialog
import com.freevibe.ui.screens.videowallpapers.SavedVideoCropEditor
import com.freevibe.ui.screens.videowallpapers.SavedVideoPreview
import com.freevibe.ui.screens.videowallpapers.VideoWallpaperItem
import com.freevibe.ui.theme.AuraShapes
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FavoritesScreen(
    onWallpaperClick: (FavoriteEntity) -> Unit,
    onSoundClick: (FavoriteEntity) -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val wallpapers by viewModel.wallpapers.collectAsStateWithLifecycle()
    val sounds by viewModel.sounds.collectAsStateWithLifecycle()
    val videos by viewModel.videos.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val batchState by viewModel.batchState.collectAsStateWithLifecycle()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var sortBy by rememberSaveable { mutableStateOf("recent") } // recent, name, oldest
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Reading a string off LocalContext is not a composition read. LocalResources is.
    val resources = LocalResources.current
    val tabs = listOf(
        stringResource(R.string.favorites_tab_wallpapers, wallpapers.size),
        stringResource(R.string.favorites_tab_sounds, sounds.size),
        stringResource(R.string.favorites_tab_videos, videos.size),
    )

    // -- Bulk selection state (wallpaper tab only in v1) --
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(emptySet<String>()) }
    fun exitSelection() { selectionMode = false; selectedKeys = emptySet() }
    fun toggleSelect(key: String) {
        selectedKeys = if (key in selectedKeys) selectedKeys - key else selectedKeys + key
        if (selectedKeys.isEmpty()) selectionMode = false
    }
    // Exit selection on back before closing the screen.
    BackHandler(enabled = selectionMode) { exitSelection() }
    // Also exit if the user switches tabs — selection is scoped to the wallpaper tab.
    LaunchedEffect(selectedTab) { if (selectedTab != 0) exitSelection() }

    val sortedWallpapers = remember(wallpapers, sortBy) {
        when (sortBy) {
            "name" -> wallpapers.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
            "oldest" -> wallpapers.sortedBy { it.addedAt }
            else -> wallpapers.sortedByDescending { it.addedAt }
        }
    }
    val sortedSounds = remember(sounds, sortBy) {
        when (sortBy) {
            "name" -> sounds.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
            "oldest" -> sounds.sortedBy { it.addedAt }
            else -> sounds.sortedByDescending { it.addedAt }
        }
    }
    val sortedVideos = remember(videos, sortBy) {
        when (sortBy) {
            "name" -> videos.sortedBy { it.name.lowercase(java.util.Locale.ROOT) }
            "oldest" -> videos.sortedBy { it.addedAt }
            else -> videos.sortedByDescending { it.addedAt }
        }
    }
    // The saved video whose full-screen preview is open, and the one in the crop editor.
    var savedVideoPreviewId by remember { mutableStateOf<String?>(null) }
    var savedVideoCrop by remember { mutableStateOf<Pair<VideoWallpaperItem, String>?>(null) }

    // Export launcher
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri -> uri?.let { viewModel.exportFavorites(it) } }

    // Import launcher
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let { viewModel.importFavorites(it) } }

    val contactsPermissionRequest by viewModel.contactsPermissionRequest.collectAsStateWithLifecycle()
    val contactsPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        // Allowed or not, the import goes ahead. Without access the report names the contacts left out.
        contactsPermissionRequest?.let { viewModel.importFavoritesAfterContactsPrompt(it.backupUri) }
    }
    contactsPermissionRequest?.let { request ->
        ContactsPermissionDialog(
            contactCount = request.contactCount,
            onContinue = { contactsPermissionLauncher.launch(Manifest.permission.WRITE_CONTACTS) },
            onSkip = { viewModel.importFavoritesAfterContactsPrompt(request.backupUri) },
        )
    }
    val contactRingtoneReport by viewModel.contactRingtoneReport.collectAsStateWithLifecycle()
    if (contactRingtoneReport.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::clearContactRingtoneReport,
            title = { Text(stringResource(R.string.favorites_import_contact_ringtones_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    contactRingtoneReport.forEach { Text(it) }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearContactRingtoneReport) { Text(stringResource(R.string.common_done)) }
            },
        )
    }

    var pendingRelink by remember { mutableStateOf<FavoriteEntity?>(null) }
    suspend fun finishRelink(favorite: FavoriteEntity, uri: android.net.Uri, acceptMismatch: Boolean = false) {
        when (val outcome = viewModel.relinkFavorite(favorite, uri, acceptMismatch)) {
            is LocalMediaRelinkOutcome.Relinked ->
                snackbarHostState.showSnackbar(resources.getString(R.string.media_relink_success))
            is LocalMediaRelinkOutcome.Rejected -> snackbarHostState.showSnackbar(outcome.message)
            is LocalMediaRelinkOutcome.ReviewRequired -> {
                val result = snackbarHostState.showSnackbar(
                    message = resources.getString(
                        R.string.media_relink_mismatch,
                        outcome.differences.joinToString(", "),
                    ),
                    actionLabel = resources.getString(R.string.media_relink_use_anyway),
                    duration = SnackbarDuration.Long,
                )
                if (result == SnackbarResult.ActionPerformed) finishRelink(favorite, uri, acceptMismatch = true)
            }
        }
    }
    val relinkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val favorite = pendingRelink
        pendingRelink = null
        if (uri != null && favorite != null) scope.launch { finishRelink(favorite, uri) }
    }

    LaunchedEffect(message) {
        message?.let { snackbarHostState.showSnackbar(it); viewModel.clearMessage() }
    }

    // The crop editor for a saved video takes the screen over, as it does on the Videos tab.
    savedVideoCrop?.let { (item, streamUrl) ->
        SavedVideoCropEditor(
            item = item,
            streamUrl = streamUrl,
            scope = scope,
            onDone = { savedVideoCrop = null },
        )
        return
    }

    Scaffold(snackbarHost = { AuraSnackbarHost(snackbarHostState) }) { scaffoldPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(scaffoldPadding)) {
            if (selectionMode) {
                TopAppBar(
                    title = { Text(stringResource(R.string.favorites_selection_count, selectedKeys.size), style = MaterialTheme.typography.titleMedium) },
                    navigationIcon = {
                        IconButton(onClick = { exitSelection() }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.favorites_exit_selection))
                        }
                    },
                    actions = {
                        val allKeys = sortedWallpapers.map { it.stableKey() }.toSet()
                        val allSelected = allKeys.isNotEmpty() && selectedKeys.containsAll(allKeys)
                        IconButton(onClick = {
                            selectedKeys = if (allSelected) emptySet() else allKeys
                            if (selectedKeys.isEmpty()) selectionMode = false
                        }) {
                            Icon(
                                if (allSelected) Icons.Default.Deselect else Icons.Default.SelectAll,
                                contentDescription = stringResource(if (allSelected) R.string.favorites_deselect_all else R.string.favorites_select_all),
                            )
                        }
                        IconButton(
                            enabled = selectedKeys.isNotEmpty(),
                            onClick = {
                                viewModel.bulkDownload(selectedKeys)
                                exitSelection()
                            },
                        ) {
                            Icon(
                                Icons.Default.CloudDownload,
                                contentDescription = stringResource(
                                    if (selectedKeys.size == 1) R.string.favorites_download_selected_one
                                    else R.string.favorites_download_selected_many,
                                    selectedKeys.size,
                                ),
                            )
                        }
                        IconButton(
                            enabled = selectedKeys.isNotEmpty(),
                            onClick = {
                                val snapshot = selectedKeys
                                val snapshotItems = sortedWallpapers.filter { it.stableKey() in snapshot }
                                viewModel.bulkDelete(snapshot)
                                exitSelection()
                                scope.launch {
                                    val removedMsg = if (snapshot.size == 1) {
                                        resources.getString(R.string.favorites_removed_one, snapshot.size)
                                    } else {
                                        resources.getString(R.string.favorites_removed_many, snapshot.size)
                                    }
                                    val undoLabel = resources.getString(R.string.favorites_undo)
                                    val result = snackbarHostState.showSnackbar(
                                        message = removedMsg,
                                        actionLabel = undoLabel,
                                        duration = SnackbarDuration.Short,
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        snapshotItems.forEach { viewModel.restoreFavorite(it) }
                                    } else {
                                        viewModel.deleteGeneratedWallpaperFiles(snapshotItems)
                                    }
                                }
                            },
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(
                                    if (selectedKeys.size == 1) R.string.favorites_remove_selected_one
                                    else R.string.favorites_remove_selected_many,
                                    selectedKeys.size,
                                ),
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        navigationIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        actionIconContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                )
            } else {
            TopAppBar(
                title = { Text(stringResource(R.string.favorites_title)) },
                actions = {
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Default.MoreVert, stringResource(R.string.collections_more))
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_export)) },
                                onClick = {
                                    showMenu = false
                                    exportLauncher.launch("freevibe_favorites.json")
                                },
                                leadingIcon = { Icon(Icons.Default.Upload, null) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_import)) },
                                onClick = {
                                    showMenu = false
                                    importLauncher.launch(arrayOf("application/json"))
                                },
                                leadingIcon = { Icon(Icons.Default.Download, null) },
                            )
                            if (wallpapers.isNotEmpty()) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.favorites_download_all)) },
                                    onClick = {
                                        showMenu = false
                                        viewModel.downloadAllWallpapers()
                                    },
                                    leadingIcon = { Icon(Icons.Default.CloudDownload, null) },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_sort_recent)) },
                                onClick = { sortBy = "recent"; showMenu = false },
                                leadingIcon = { Icon(Icons.Default.Schedule, null) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_sort_name)) },
                                onClick = { sortBy = "name"; showMenu = false },
                                leadingIcon = { Icon(Icons.Default.SortByAlpha, null) },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.favorites_sort_oldest)) },
                                onClick = { sortBy = "oldest"; showMenu = false },
                                leadingIcon = { Icon(Icons.Default.History, null) },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
            }

            TabRow(selectedTabIndex = selectedTab, containerColor = MaterialTheme.colorScheme.surface) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    )
                }
            }

            // Batch-download progress banner: a compact linear indicator + counts whenever the
            // batch's WorkManager job is queued or running, including after process death.
            if (batchState.isRunning || (batchState.totalCount > 0 && !batchState.isComplete)) {
                val batchProgressDescription = favoritesBatchProgressSummary(
                    resources = resources,
                    processed = batchState.processedCount,
                    total = batchState.totalCount,
                    failed = batchState.failedCount,
                    blocked = batchState.blockedCount,
                    currentItem = batchState.currentItem,
                )
                val batchProgressText = if (batchState.failedCount > 0 || batchState.blockedCount > 0) {
                    stringResource(
                        R.string.favorites_batch_downloading_with_outcomes,
                        batchState.processedCount,
                        batchState.totalCount,
                        batchState.failedCount,
                        batchState.blockedCount,
                    )
                } else {
                    stringResource(
                        R.string.favorites_batch_downloading,
                        batchState.processedCount,
                        batchState.totalCount,
                    )
                }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = batchProgressDescription
                            stateDescription = batchProgressText
                        },
                    color = MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.86f),
                    shape = AuraShapes.Medium,
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = AuraShapes.Medium,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(9.dp)
                                    .size(20.dp),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = batchProgressText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (batchState.currentItem.isNotBlank()) {
                                    Text(
                                        text = batchState.currentItem,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 150.dp),
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { batchState.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(AuraShapes.Hairline)
                                    .semantics {
                                        progressBarRangeInfo = ProgressBarRangeInfo(
                                            batchState.progress.coerceIn(0f, 1f),
                                            0f..1f,
                                        )
                                    },
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            )
                        }
                        if (batchState.isRunning) {
                            TextButton(onClick = viewModel::cancelBatch) {
                                Text(stringResource(R.string.common_cancel))
                            }
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    if (sortedWallpapers.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.favorites_empty_wallpapers_title),
                            description = stringResource(R.string.favorites_empty_wallpapers_description),
                            icon = Icons.Default.Wallpaper,
                            primaryAction = AuraStateAction(
                                label = stringResource(R.string.favorites_import_backup),
                                icon = Icons.Default.Download,
                                onClick = { importLauncher.launch(arrayOf("application/json")) },
                            ),
                        )
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(2),
                            contentPadding = PaddingValues(8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(sortedWallpapers, key = { it.stableKey() }, contentType = { "favorite_card" }) { fav ->
                                val key = fav.stableKey()
                                val isSelected = key in selectedKeys
                                val sourceUnavailable = fav.isSourceUnavailable()
                                val needsRelink = fav.needsLocalMediaRelink()
                                val selectedDescription = stringResource(
                                    if (isSelected) R.string.a11y_selected else R.string.a11y_not_selected,
                                )
                                val displayName = favoriteDisplayName(fav)
                                val openLabel = stringResource(R.string.favorites_open_item, displayName)
                                val selectionLabel = stringResource(
                                    if (isSelected) R.string.favorites_deselect_item else R.string.favorites_select_item,
                                    displayName,
                                )
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(AuraShapes.Medium)
                                        .then(
                                            if (isSelected) {
                                                Modifier.border(
                                                    width = 3.dp,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = AuraShapes.Medium,
                                                )
                                            } else Modifier,
                                        )
                                        .combinedClickable(
                                            onClickLabel = if (selectionMode) selectionLabel else openLabel,
                                            onClick = {
                                                if (selectionMode) {
                                                    toggleSelect(key)
                                                } else {
                                                    viewModel.selectWallpaper(fav, sortedWallpapers)
                                                    onWallpaperClick(fav)
                                                }
                                            },
                                            onLongClickLabel = selectionLabel,
                                            onLongClick = {
                                                if (!selectionMode) selectionMode = true
                                                toggleSelect(key)
                                            },
                                        )
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = favoriteWallpaperSummary(
                                                resources = resources,
                                                favorite = fav,
                                                isSelected = isSelected,
                                                sourceUnavailable = sourceUnavailable,
                                            )
                                            stateDescription = selectedDescription
                                            onClick(label = if (selectionMode) selectionLabel else openLabel, action = null)
                                            customActions = listOf(
                                                CustomAccessibilityAction(openLabel) {
                                                    viewModel.selectWallpaper(fav, sortedWallpapers)
                                                    onWallpaperClick(fav)
                                                    true
                                                },
                                                CustomAccessibilityAction(selectionLabel) {
                                                    if (!selectionMode) selectionMode = true
                                                    toggleSelect(key)
                                                    true
                                                },
                                            )
                                        },
                                    shape = AuraShapes.Medium,
                                ) {
                                    Box {
                                        AsyncImage(
                                            // Prefer the managed offline copy so the grid
                                            // still renders with no network.
                                            model = favoriteThumbnailModel(fav),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(0.67f),
                                        )
                                        if (sourceUnavailable) {
                                            SourceUnavailableBadge(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(8.dp),
                                            )
                                        }
                                        if (needsRelink) {
                                            LocalMediaIssueBadge(
                                                status = fav.localMediaStatus,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(8.dp),
                                            )
                                            FilledTonalButton(
                                                onClick = {
                                                    pendingRelink = fav
                                                    relinkLauncher.launch(arrayOf("image/*"))
                                                },
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .padding(8.dp),
                                                shape = AuraShapes.Medium,
                                            ) {
                                                Icon(Icons.Default.FindReplace, contentDescription = null)
                                                Text(stringResource(R.string.media_relink_action))
                                            }
                                        }
                                        if (selectionMode) {
                                            // Dim unselected cards to emphasize the selection.
                                            if (!isSelected) {
                                                Box(
                                                    modifier = Modifier
                                                        .matchParentSize()
                                                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f)),
                                                )
                                            }
                                            // Selection indicator: filled check for selected, outlined circle otherwise.
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .padding(8.dp)
                                                    .size(26.dp)
                                                    .clip(AuraShapes.Medium)
                                                    .background(
                                                        if (isSelected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                                    ),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                if (isSelected) {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                1 -> {
                    if (sortedSounds.isEmpty()) {
                        EmptyState(
                            title = stringResource(R.string.favorites_empty_sounds_title),
                            description = stringResource(R.string.favorites_empty_sounds_description),
                            icon = Icons.Default.MusicNote,
                            primaryAction = AuraStateAction(
                                label = stringResource(R.string.favorites_import_backup),
                                icon = Icons.Default.Download,
                                onClick = { importLauncher.launch(arrayOf("application/json")) },
                            ),
                        )
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            items(sortedSounds, key = { it.stableKey() }, contentType = { "favorite_card" }) { fav ->
                                val sourceUnavailable = fav.isSourceUnavailable()
                                val needsRelink = fav.needsLocalMediaRelink()
                                val soundSummary = favoriteSoundSummary(resources, fav, sourceUnavailable)
                                val soundDisplayName = favoriteDisplayName(fav)
                                val openLabel = stringResource(R.string.favorites_open_item, soundDisplayName)
                                val removeLabel = stringResource(R.string.favorites_remove_item, soundDisplayName)
                                val removedMsg = stringResource(R.string.favorites_removed_item, soundDisplayName)
                                val undoLabel = stringResource(R.string.favorites_undo)
                                val dismissState = rememberSwipeToDismissBoxState(
                                    confirmValueChange = { value ->
                                        if (value != SwipeToDismissBoxValue.Settled) {
                                            viewModel.removeFavorite(fav)
                                            scope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = removedMsg,
                                                    actionLabel = undoLabel,
                                                    duration = SnackbarDuration.Short,
                                                )
                                                if (result == SnackbarResult.ActionPerformed) {
                                                    viewModel.restoreFavorite(fav)
                                                }
                                            }
                                            true
                                        } else false
                                    },
                                )
                                SwipeToDismissBox(
                                    state = dismissState,
                                    backgroundContent = {
                                        Box(
                                            Modifier
                                                .fillMaxSize()
                                                .clip(AuraShapes.Medium)
                                                .background(MaterialTheme.colorScheme.errorContainer)
                                                .padding(horizontal = 20.dp),
                                            contentAlignment = Alignment.CenterEnd,
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = removeLabel,
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    },
                                    enableDismissFromStartToEnd = false,
                                ) {
                                    Surface(
                                        onClick = {
                                            viewModel.selectSound(fav)
                                            onSoundClick(fav)
                                        },
                                        modifier = Modifier.semantics(mergeDescendants = true) {
                                            contentDescription = soundSummary
                                            stateDescription = if (needsRelink) {
                                                resources.getString(localMediaStatusLabelResource(fav.localMediaStatus))
                                            } else if (sourceUnavailable) {
                                                resources.getString(R.string.favorites_state_source_unavailable)
                                            } else {
                                                resources.getString(R.string.favorites_state_saved_sound)
                                            }
                                            onClick(label = openLabel, action = null)
                                        },
                                        shape = AuraShapes.Medium,
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.24f)),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Icon(Icons.Default.MusicNote, null, tint = MaterialTheme.colorScheme.primary)
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(fav.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                if (fav.duration > 0 || sourceUnavailable || needsRelink) {
                                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                        if (fav.duration > 0) {
                                                            Text(
                                                                stringResource(R.string.favorites_duration_seconds, fav.duration.toInt()),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            )
                                                        }
                                                        if (sourceUnavailable) {
                                                            Text(
                                                                stringResource(R.string.favorites_source_unavailable),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        }
                                                        if (needsRelink) {
                                                            Text(
                                                                stringResource(localMediaStatusLabelResource(fav.localMediaStatus)),
                                                                style = MaterialTheme.typography.labelSmall,
                                                                color = MaterialTheme.colorScheme.error,
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            if (needsRelink) {
                                                IconButton(onClick = {
                                                    pendingRelink = fav
                                                    relinkLauncher.launch(arrayOf("audio/*"))
                                                }) {
                                                    Icon(
                                                        Icons.Default.FindReplace,
                                                        contentDescription = stringResource(R.string.media_relink_action),
                                                    )
                                                }
                                            } else {
                                                Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> FavoriteVideosTab(
                    videos = sortedVideos,
                    onOpen = { fav ->
                        if (fav.toVideoWallpaperItem() == null) {
                            scope.launch {
                                snackbarHostState.showSnackbar(resources.getString(R.string.video_wp_preview_unavailable))
                            }
                        } else {
                            savedVideoPreviewId = fav.id
                        }
                    },
                    onRemove = { fav ->
                        viewModel.removeFavorite(fav)
                        scope.launch {
                            val result = snackbarHostState.showSnackbar(
                                message = resources.getString(R.string.favorites_removed_item, favoriteDisplayName(fav)),
                                actionLabel = resources.getString(R.string.favorites_undo),
                                duration = SnackbarDuration.Short,
                            )
                            if (result == SnackbarResult.ActionPerformed) viewModel.restoreFavorite(fav)
                        }
                    },
                    onImportBackup = { importLauncher.launch(arrayOf("application/json")) },
                )
            }
        }
    }

    // A saved video opens in the Videos tab's own preview, with its Apply, Download and license checks.
    savedVideoPreviewId?.let { startId ->
        key(startId) {
            SavedVideoPreview(
                favorites = sortedVideos,
                startId = startId,
                onCrop = { item, streamUrl ->
                    savedVideoPreviewId = null
                    savedVideoCrop = item to streamUrl
                },
                onDismiss = { savedVideoPreviewId = null },
            )
        }
    }
}

/**
 * The Videos tab: saved motion wallpapers in a grid. A card opens the video preview, and its heart
 * removes the video, which the caller follows with an Undo snackbar.
 */
@Composable
internal fun FavoriteVideosTab(
    videos: List<FavoriteEntity>,
    onOpen: (FavoriteEntity) -> Unit,
    onRemove: (FavoriteEntity) -> Unit,
    onImportBackup: () -> Unit,
) {
    if (videos.isEmpty()) {
        EmptyState(
            title = stringResource(R.string.favorites_empty_videos_title),
            description = stringResource(R.string.favorites_empty_videos_description),
            icon = Icons.Default.Movie,
            primaryAction = AuraStateAction(
                label = stringResource(R.string.favorites_import_backup),
                icon = Icons.Default.Download,
                onClick = onImportBackup,
            ),
        )
        return
    }
    // Reading a string off LocalContext is not a composition read. LocalResources is.
    val resources = LocalResources.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(videos, key = { it.stableKey() }, contentType = { "favorite_video_card" }) { fav ->
            // A row the preview can't read is shown as unavailable instead of opening to nothing.
            val sourceUnavailable = remember(fav) { fav.isSourceUnavailable() || fav.toVideoWallpaperItem() == null }
            val displayName = favoriteDisplayName(fav)
            val openLabel = stringResource(R.string.favorites_open_item, displayName)
            val removeLabel = stringResource(R.string.favorites_remove_item, displayName)
            val summary = favoriteVideoSummary(resources, fav, sourceUnavailable)
            val caption = favoriteVideoCaption(resources, fav)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AuraShapes.Medium)
                    .clickable(onClickLabel = openLabel) { onOpen(fav) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = summary
                        customActions = listOf(
                            CustomAccessibilityAction(removeLabel) {
                                onRemove(fav)
                                true
                            },
                        )
                    },
                shape = AuraShapes.Medium,
            ) {
                Box {
                    AsyncImage(
                        model = fav.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().aspectRatio(0.67f),
                    )
                    if (sourceUnavailable) {
                        SourceUnavailableBadge(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp),
                        )
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            shape = AuraShapes.Medium,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                if (caption.isNotBlank()) {
                                    Text(
                                        caption,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                    IconButton(
                        onClick = { onRemove(fav) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(4.dp)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.78f), AuraShapes.Medium),
                    ) {
                        Icon(
                            Icons.Default.Favorite,
                            contentDescription = removeLabel,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                Text(
                    displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun SourceUnavailableBadge(modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = AuraShapes.Medium,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(stringResource(R.string.favorites_source_unavailable), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun LocalMediaIssueBadge(status: String, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = AuraShapes.Medium,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(14.dp))
            Text(stringResource(localMediaStatusLabelResource(status)), style = MaterialTheme.typography.labelSmall)
        }
    }
}

internal fun localMediaStatusLabelResource(status: String): Int = when (status) {
    LocalMediaStatus.PERMISSION_REVOKED -> R.string.media_status_permission_revoked
    LocalMediaStatus.CORRUPT -> R.string.media_status_corrupt
    else -> R.string.media_status_missing
}

@Composable
private fun EmptyState(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primaryAction: AuraStateAction? = null,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AuraStateCard(
            icon = icon,
            title = title,
            description = description,
            modifier = Modifier.padding(24.dp),
            primaryAction = primaryAction,
        )
    }
}

/** A favorite's title. Reddit and Bing leave the name blank and keep the title in the category. */
private fun favoriteTitle(favorite: FavoriteEntity): String =
    favorite.name.ifBlank { favorite.category.orEmpty() }

internal fun favoriteDisplayName(favorite: FavoriteEntity): String =
    favoriteTitle(favorite).ifBlank { favorite.id }

internal fun favoriteWallpaperSummary(
    resources: Resources,
    favorite: FavoriteEntity,
    isSelected: Boolean,
    sourceUnavailable: Boolean,
): String {
    val status = when {
        favorite.needsLocalMediaRelink() -> favoriteLocalMediaHealthLabel(resources, favorite.localMediaStatus)
        sourceUnavailable -> resources.getString(R.string.favorites_state_source_unavailable)
        isSelected -> resources.getString(R.string.a11y_selected)
        else -> resources.getString(R.string.favorites_state_saved_wallpaper)
    }
    val details = buildList {
        favorite.category?.takeIf { it.isNotBlank() }?.let(::add)
        if (favorite.width > 0 && favorite.height > 0) {
            add(resources.getString(R.string.favorites_dimensions, favorite.width, favorite.height))
        }
        favorite.source.takeIf { it.isNotBlank() }?.let { add(sourceDisplayLabel(resources, it)) }
    }.joinToString(", ")
    return listOf(favorite.name, status, details)
        .filter { it.isNotBlank() }
        .joinToString(". ")
}

internal fun favoriteSoundSummary(
    resources: Resources,
    favorite: FavoriteEntity,
    sourceUnavailable: Boolean,
): String {
    val status = when {
        favorite.needsLocalMediaRelink() -> favoriteLocalMediaHealthLabel(resources, favorite.localMediaStatus)
        sourceUnavailable -> resources.getString(R.string.favorites_state_source_unavailable)
        else -> resources.getString(R.string.favorites_state_saved_sound)
    }
    val seconds = favorite.duration.toInt()
    val duration = if (favorite.duration > 0) {
        resources.getQuantityString(R.plurals.favorites_duration_spoken, seconds, seconds)
    } else {
        ""
    }
    return listOf(favoriteTitle(favorite), status, duration, sourceDisplayLabel(resources, favorite.source))
        .filter { it.isNotBlank() }
        .joinToString(". ")
}

/** What TalkBack reads for a saved video: its name, state, length, size and provider. */
internal fun favoriteVideoSummary(
    resources: Resources,
    favorite: FavoriteEntity,
    sourceUnavailable: Boolean,
): String {
    val status = resources.getString(
        if (sourceUnavailable) R.string.favorites_state_source_unavailable else R.string.favorites_state_saved_video,
    )
    val seconds = favorite.duration.toInt()
    val duration = if (seconds > 0) {
        resources.getQuantityString(R.plurals.favorites_duration_spoken, seconds, seconds)
    } else {
        ""
    }
    val dimensions = if (favorite.width > 0 && favorite.height > 0) {
        resources.getString(R.string.favorites_dimensions, favorite.width, favorite.height)
    } else {
        ""
    }
    return listOf(
        favoriteTitle(favorite),
        status,
        duration,
        dimensions,
        sourceDisplayLabel(resources, favorite.source),
    ).filter { it.isNotBlank() }.joinToString(". ")
}

/** The short line on a saved video's card: its provider and, when known, its length. */
internal fun favoriteVideoCaption(resources: Resources, favorite: FavoriteEntity): String {
    val seconds = favorite.duration.toInt()
    return listOfNotNull(
        sourceDisplayLabel(resources, favorite.source).takeIf { it.isNotBlank() },
        resources.getString(R.string.favorites_duration_seconds, seconds).takeIf { seconds > 0 },
    ).joinToString(" · ")
}

internal fun favoriteLocalMediaHealthLabel(resources: Resources, status: String): String = resources.getString(
    when (status) {
        LocalMediaStatus.PERMISSION_REVOKED -> R.string.favorites_local_file_revoked
        LocalMediaStatus.CORRUPT -> R.string.favorites_local_file_corrupt
        else -> R.string.favorites_local_file_missing
    },
)

internal fun favoritesBatchProgressSummary(
    resources: Resources,
    processed: Int,
    total: Int,
    failed: Int,
    blocked: Int,
    currentItem: String,
): String {
    val outcomes = buildList {
        if (failed > 0) add(resources.getString(R.string.favorites_batch_failed_count, failed))
        if (blocked > 0) add(resources.getString(R.string.favorites_batch_blocked_count, blocked))
    }.joinToString(", ")
    val current = currentItem.takeIf { it.isNotBlank() }
        ?.let { resources.getString(R.string.favorites_batch_current_item, it) }
        .orEmpty()
    return listOf(
        resources.getString(R.string.favorites_batch_progress, processed, total),
        outcomes,
        current,
    ).filter { it.isNotBlank() }.joinToString(". ")
}

/** Provider brands keep their own spelling; Aura's bundled pack reads in the user's language. */
private fun sourceDisplayLabel(resources: Resources, source: String): String =
    when (source.uppercase(java.util.Locale.ROOT)) {
        "YOUTUBE" -> "YouTube"
        "TIKTOK" -> "TikTok"
        "CCMIXTER" -> "ccMixter"
        "SOUNDCLOUD" -> "SoundCloud"
        "BUNDLED" -> resources.getString(R.string.sound_shuffle_originals_title)
        else -> source.split('_', '-')
            .filter { it.isNotBlank() }
            .joinToString(" ") { part ->
                part.lowercase(java.util.Locale.ROOT)
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
        }
