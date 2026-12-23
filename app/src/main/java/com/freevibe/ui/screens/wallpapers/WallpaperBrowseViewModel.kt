package com.freevibe.ui.screens.wallpapers

import com.freevibe.data.legal.ProviderSetup
import com.freevibe.data.legal.providerDisplayName
import com.freevibe.data.legal.blockFor
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.model.stableKey
import com.freevibe.data.repository.OwnSourceException
import com.freevibe.data.repository.OwnSourceRepository
import com.freevibe.data.repository.VoteRepository
import com.freevibe.data.repository.WallpaperRepository
import com.freevibe.data.repository.WallpaperUploadRepository
import com.freevibe.service.SourceMetrics
import com.freevibe.service.WallpaperStyleLearningProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** No switched-on source can look for these words. */
private class NoSearchSourceException : Exception()

/** Every source that was asked failed. */
private class SearchFailedException(val failures: Map<ContentSource, Exception>) : Exception()

internal class WallpaperBrowseViewModel(
    private val context: android.content.Context,
    private val wallpaperRepo: WallpaperRepository,
    private val prefs: PreferencesManager,
    private val cacheManager: WallpaperCacheManager,
    private val voteRepo: VoteRepository,
    private val wallpaperUploadRepo: WallpaperUploadRepository,
    private val ownSources: OwnSourceRepository,
    private val sourceMetrics: SourceMetrics,
    private val wallhavenProviderEnabled: StateFlow<Boolean>,
    private val pexelsProviderEnabled: StateFlow<Boolean>,
    private val pixabayProviderEnabled: StateFlow<Boolean>,
    private val providerSetup: StateFlow<ProviderSetup>,
    private val communityProviderEnabled: StateFlow<Boolean>,
    private val communityGuidelinesAccepted: StateFlow<Boolean>,
    private val state: MutableStateFlow<WallpapersUiState>,
    private val topVoted: MutableStateFlow<List<Pair<Wallpaper, Int>>>,
    private val dailyPick: MutableStateFlow<Wallpaper?>,
    private val scope: CoroutineScope,
) {
    private var loadJob: Job? = null

    fun start() {
        fetchDailyPick()
        fetchTopVoted()
        scope.launch {
            sourceMetrics.version.collect {
                state.update { s -> s.copy(degradedSources = sourceMetrics.degradedSources()) }
            }
        }
        scope.launch {
            providerSetup
                .map { setup -> newestReachable(setup) }
                .distinctUntilChanged()
                .collect { reachable -> state.update { s -> s.copy(newestAvailable = reachable) } }
        }
    }

    fun cancel() {
        loadJob?.cancel()
    }

    fun fetchTopVoted(seedWallpapers: List<Wallpaper> = emptyList()) {
        scope.launch {
            try {
                if (!isCommunityProviderEnabled()) {
                    sourceMetrics.recordDisabled(SOURCE_COMMUNITY)
                    topVoted.value = emptyList()
                    return@launch
                }
                val topIds = withTimeoutOrNull(5000L) { voteRepo.getTopVotedIds(50) } ?: return@launch
                if (com.freevibe.BuildConfig.DEBUG) android.util.Log.d(
                    "WallpapersVM",
                    "Top voted IDs from Firebase: ${topIds.size} entries, first=${topIds.firstOrNull()}",
                )
                if (topIds.isEmpty()) return@launch

                val allIds = topIds.flatMap { (voteKey, _) -> extractWallpaperLookupIds(voteKey) }.distinct()
                val cachedWallpapers = cacheManager.getByIds(allIds)
                val resolvedIds = (seedWallpapers + cachedWallpapers).map { it.id }.toSet()
                val missingCommunityKeys = allIds
                    .filter { it.startsWith("cw_") && it !in resolvedIds }
                    .map { it.removePrefix("cw_") }
                    .toSet()
                val remoteWallpapers = if (missingCommunityKeys.isNotEmpty()) {
                    wallpaperUploadRepo.fetchWallpapersByKeys(missingCommunityKeys)
                } else {
                    emptyList()
                }
                val wallpapers = (seedWallpapers + cachedWallpapers + remoteWallpapers).distinctBy { it.stableKey() }
                if (com.freevibe.BuildConfig.DEBUG) android.util.Log.d(
                    "WallpapersVM",
                    "Resolved ${wallpapers.size} wallpapers (${remoteWallpapers.size} hydrated from RTDB) for ${allIds.size} ID variants",
                )

                val voteMap = topIds.toMap()
                val ambiguousLegacyIds = wallpapers
                    .groupBy { it.id }
                    .filterValues { matches -> matches.size > 1 }
                    .keys
                val sorted = wallpapers
                    .mapNotNull { wallpaper ->
                        resolveWallpaperVoteCount(
                            wallpaper = wallpaper,
                            voteMap = voteMap,
                            ambiguousLegacyIds = ambiguousLegacyIds,
                            sanitizeKey = voteRepo::sanitizeKey,
                        )?.let { wallpaper to it }
                    }
                    .distinctBy { it.first.stableKey() }
                    .sortedByDescending { it.second }
                if (com.freevibe.BuildConfig.DEBUG) android.util.Log.d(
                    "WallpapersVM",
                    "Final top voted: ${sorted.size} wallpapers, top=${sorted.firstOrNull()?.let { "${it.first.id}=${it.second}" }}",
                )
                topVoted.value = sorted
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (com.freevibe.BuildConfig.DEBUG) {
                    android.util.Log.e("WallpapersVM", "fetchTopVoted failed: ${e.message}", e)
                }
            }
        }
    }

    fun loadWallpapers(loadMore: Boolean = false, isRefresh: Boolean = false) {
        if (!loadMore) loadJob?.cancel()
        loadJob = scope.launch {
            val s = state.value
            if (!isRefresh && !loadMore) {
                state.update {
                    it.copy(isLoading = true, searchNeedsSource = false, error = null, errorSource = null)
                }
            } else if (loadMore) {
                state.update { it.copy(isLoadingMore = true) }
            }

            if (s.selectedTab == WallpaperTab.DISCOVER && !loadMore && !isRefresh) {
                val cached = wallpaperRepo.getCachedDiscover(s.currentPage)
                val visibleCached = cached
                    ?.filter { wallpaper -> providerSetup.value.enabled[wallpaper.source] != false }
                    .orEmpty()
                if (visibleCached.isNotEmpty()) {
                    val preferredResolution = prefs.preferredResolution.first()
                    val userStyles = loadUserStyles()
                    val styleLearningProfile = loadStyleLearningProfile()
                    val rankedCached = rankWallpapers(
                        wallpapers = visibleCached,
                        filter = state.value.discoverFilter,
                        preferredResolution = preferredResolution,
                        userStyles = userStyles,
                        styleLearningProfile = styleLearningProfile,
                    )
                    state.update {
                        it.copy(
                            wallpapers = rankedCached,
                            hasMore = true,
                        )
                    }
                }
            }

            val currentTab = state.value.selectedTab
            var currentPage = state.value.currentPage
            try {
                val userStyles = loadUserStyles()
                val styleLearningProfile = loadStyleLearningProfile()
                if (isProviderDisabledTab(currentTab)) {
                    recordDisabledProvider(currentTab)
                    state.update {
                        it.copy(
                            wallpapers = emptyList(),
                            isLoading = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            hasMore = false,
                            error = providerDisabledMessage(currentTab),
                            errorSource = currentTab.name,
                        )
                    }
                    return@launch
                }
                val preferredResolution = prefs.preferredResolution.first()
                var result = loadPage(currentTab, currentPage, userStyles)
                // Popular shows the best of each page first. Every other tab keeps the order its source sent.
                fun arrange(items: List<Wallpaper>): List<Wallpaper> {
                    if (currentTab != WallpaperTab.DISCOVER) return items
                    val filter = state.value.discoverFilter
                    return rankWallpapers(
                        wallpapers = if (loadMore) items.filter { it.matchesDiscoverFilter(filter) } else items,
                        filter = filter,
                        preferredResolution = preferredResolution,
                        userStyles = userStyles,
                        styleLearningProfile = styleLearningProfile,
                    )
                }
                var arranged = arrange(result.items)
                // The grid asks again only once it has grown, so a page that adds nothing leads straight to the next.
                var pagesLeft = MAX_EMPTY_PAGES
                while (result.hasMore && pagesLeft-- > 0) {
                    val shown = if (loadMore) state.value.wallpapers else emptyList()
                    if (appendNewWallpapers(shown, arranged).size > shown.size) break
                    currentPage++
                    result = loadPage(currentTab, currentPage, userStyles)
                    arranged = arrange(result.items)
                }
                val preserveExistingDiscoverFeed =
                    currentTab == WallpaperTab.DISCOVER &&
                        !loadMore &&
                        result.items.isEmpty() &&
                        state.value.wallpapers.isNotEmpty()
                state.update {
                    it.copy(
                        wallpapers = when {
                            preserveExistingDiscoverFeed -> it.wallpapers
                            loadMore -> appendNewWallpapers(it.wallpapers, arranged)
                            else -> appendNewWallpapers(emptyList(), arranged)
                        },
                        currentPage = currentPage,
                        isLoading = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        hasMore = result.hasMore,
                        searchNeedsSource = false,
                        error = null,
                        errorSource = null,
                    )
                }
                if (currentTab == WallpaperTab.DISCOVER && (!loadMore || topVoted.value.isEmpty())) {
                    fetchTopVoted(result.items)
                }
                if (currentTab == WallpaperTab.COMMUNITY && result.items.isNotEmpty()) {
                    cacheManager.cache("community_wallpapers_$currentPage", result.items)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                state.update {
                    it.copy(
                        // The next try asks for the page that failed, not the one after it.
                        currentPage = if (loadMore) (currentPage - 1).coerceAtLeast(1) else it.currentPage,
                        isLoading = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        searchNeedsSource = e is NoSearchSourceException,
                        error = categorizeError(e),
                        errorSource = currentTab.name,
                    )
                }
            }
        }
    }

    private suspend fun loadPage(tab: WallpaperTab, page: Int, userStyles: List<String>): SearchResult<Wallpaper> =
        when (tab) {
            WallpaperTab.DISCOVER -> wallpaperRepo.getDiscover(page = page, userStyles = userStyles)
            WallpaperTab.NEWEST -> wallpaperRepo.getNewest(page)
            WallpaperTab.PIXABAY -> wallpaperRepo.getPixabay(page)
            WallpaperTab.PEXELS -> wallpaperRepo.getPexelsCurated(page)
            WallpaperTab.WALLHAVEN -> wallpaperRepo.getWallhaven(page = page, topRange = state.value.topRange)
            WallpaperTab.COMMUNITY -> wallpaperUploadRepo.getCommunityWallpapers()
            WallpaperTab.OWN -> ownSources.getWallpapers()
            WallpaperTab.SEARCH -> loadSearch(state.value.query, page)
            WallpaperTab.COLOR -> wallpaperRepo.searchByColor(state.value.selectedColor ?: "", page)
        }

    /** What the search found. With nothing to show, the reason goes up so the screen can say it. */
    private suspend fun loadSearch(query: String, page: Int): SearchResult<Wallpaper> {
        val search = wallpaperRepo.searchAll(query, page = page)
        if (search.result.items.isEmpty()) {
            if (search.asked.isEmpty()) throw NoSearchSourceException()
            if (search.failures.keys == search.asked) throw SearchFailedException(search.failures)
        }
        return search.result
    }

    fun isProviderDisabledTab(tab: WallpaperTab): Boolean = when (tab) {
        WallpaperTab.NEWEST -> !newestReachable(providerSetup.value)
        WallpaperTab.WALLHAVEN -> !wallhavenProviderEnabled.value
        WallpaperTab.PEXELS -> !pexelsProviderEnabled.value
        WallpaperTab.PIXABAY -> !pixabayProviderEnabled.value
        WallpaperTab.COMMUNITY -> !communityProviderEnabled.value || !communityGuidelinesAccepted.value
        WallpaperTab.OWN -> providerSetup.value.blockFor(ContentSource.SELF_HOSTED) != null
        else -> false
    }

    private fun fetchDailyPick() {
        scope.launch {
            try {
                dailyPick.value = withTimeoutOrNull(5000L) { wallpaperRepo.getWallpaperOfTheDay() }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
            }
        }
    }

    private fun categorizeError(e: Exception): String = when (e) {
        is NoSearchSourceException -> context.getString(com.freevibe.R.string.wallpaper_search_needs_source)
        is SearchFailedException -> context.getString(
            com.freevibe.R.string.wallpaper_search_failed,
            e.failures.keys.joinToString { it.providerDisplayName() },
            categorizeError(e.failures.values.first()),
        )
        is java.net.UnknownHostException -> context.getString(com.freevibe.R.string.wallpaper_error_no_internet)
        is java.net.SocketTimeoutException -> context.getString(com.freevibe.R.string.wallpaper_error_timed_out)
        is java.net.ConnectException -> context.getString(com.freevibe.R.string.wallpaper_error_connect_failed)
        is retrofit2.HttpException -> when (e.code()) {
            401, 403 -> context.getString(com.freevibe.R.string.wallpaper_error_key_invalid)
            404 -> context.getString(com.freevibe.R.string.wallpaper_error_not_found)
            429 -> context.getString(com.freevibe.R.string.wallpaper_error_rate_limited)
            in 500..599 -> context.getString(com.freevibe.R.string.wallpaper_error_server)
            else -> context.getString(com.freevibe.R.string.wallpaper_error_service_unavailable)
        }
        is OwnSourceException -> context.getString(
            com.freevibe.R.string.wallpaper_own_failed,
            e.source.label,
            context.getString(e.problem.message),
        )
        else -> e.message ?: context.getString(com.freevibe.R.string.wallpaper_error_load_failed)
    }

    suspend fun loadUserStyles(): List<String> =
        prefs.userStyles.first()
            .split(",")
            .map { it.trim().lowercase(java.util.Locale.ROOT) }
            .filter { it.isNotBlank() }

    suspend fun loadStyleLearningProfile(): WallpaperStyleLearningProfile =
        WallpaperStyleLearningProfile.parse(prefs.wallpaperStyleLearningJson.first())

    private suspend fun isCommunityProviderEnabled(): Boolean =
        prefs.communityProviderEnabled.first() && prefs.communityGuidelinesAccepted.first()

    private fun recordDisabledProvider(tab: WallpaperTab) {
        val source = when (tab) {
            WallpaperTab.WALLHAVEN -> SOURCE_WALLHAVEN
            WallpaperTab.PEXELS -> "pexels"
            WallpaperTab.PIXABAY -> "pixabay"
            WallpaperTab.COMMUNITY -> SOURCE_COMMUNITY
            WallpaperTab.OWN -> OwnSourceRepository.METRICS_NAME
            else -> return
        }
        sourceMetrics.recordDisabled(source)
    }

    private fun providerDisabledMessage(tab: WallpaperTab): String = when (tab) {
        WallpaperTab.WALLHAVEN -> wallhavenDisabledMessage()
        WallpaperTab.PEXELS -> context.getString(com.freevibe.R.string.wallpaper_source_disabled, "Pexels")
        WallpaperTab.PIXABAY -> context.getString(com.freevibe.R.string.wallpaper_source_disabled, "Pixabay")
        WallpaperTab.COMMUNITY -> communityDisabledMessage()
        WallpaperTab.OWN -> context.getString(com.freevibe.R.string.wallpapers_own_off)
        else -> context.getString(com.freevibe.R.string.wallpapers_empty_default_description)
    }

    private fun communityDisabledMessage(): String =
        if (!communityProviderEnabled.value) {
            context.getString(com.freevibe.R.string.sound_feedback_community_disabled)
        } else {
            context.getString(com.freevibe.R.string.community_guidelines_action_required)
        }

    private fun wallhavenDisabledMessage(): String =
        context.getString(com.freevibe.R.string.wallpaper_source_disabled, "Wallhaven")

    private companion object {
        const val SOURCE_WALLHAVEN = "wallhaven"
        const val SOURCE_COMMUNITY = "community"

        /** How many pages in a row may bring nothing new before the feed waits for another scroll. */
        const val MAX_EMPTY_PAGES = 5
    }
}
