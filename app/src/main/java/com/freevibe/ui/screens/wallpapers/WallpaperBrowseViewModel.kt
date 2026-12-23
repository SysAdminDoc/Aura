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
import com.freevibe.data.repository.RedditRepository
import com.freevibe.data.repository.RedditSearchPage
import com.freevibe.data.repository.VoteRepository
import com.freevibe.data.repository.WallpaperRepository
import com.freevibe.data.repository.WallpaperUploadRepository
import com.freevibe.service.SourceMetrics
import com.freevibe.service.WallpaperStyleLearningProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull

internal fun mergeRedditFirstHomeResults(
    reddit: SearchResult<Wallpaper>?,
    secondary: SearchResult<Wallpaper>,
    page: Int,
): SearchResult<Wallpaper> {
    val items = buildList {
        addAll(reddit?.items.orEmpty())
        addAll(secondary.items)
    }.distinctBy { it.stableKey() }
    val knownTotal = listOfNotNull(
        reddit?.totalCount?.takeIf { it >= 0 },
        secondary.totalCount.takeIf { it >= 0 },
    ).sum()
    return SearchResult(
        items = items,
        totalCount = maxOf(knownTotal, items.size),
        currentPage = page,
        hasMore = reddit?.hasMore == true || secondary.hasMore,
    )
}

/** No switched-on source can look for these words. */
private class NoSearchSourceException : Exception()

/** Every source that was asked failed. */
private class SearchFailedException(val failures: Map<ContentSource, Exception>) : Exception()

internal class WallpaperBrowseViewModel(
    private val context: android.content.Context,
    private val wallpaperRepo: WallpaperRepository,
    private val redditRepo: RedditRepository,
    private val prefs: PreferencesManager,
    private val cacheManager: WallpaperCacheManager,
    private val voteRepo: VoteRepository,
    private val wallpaperUploadRepo: WallpaperUploadRepository,
    private val ownSources: OwnSourceRepository,
    private val sourceMetrics: SourceMetrics,
    private val wallhavenProviderEnabled: StateFlow<Boolean>,
    private val redditProviderEnabled: StateFlow<Boolean>,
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
    private val redditRetry = WallpaperRedditRetryCoordinator(
        redditRepo = redditRepo,
        prefs = prefs,
        cacheManager = cacheManager,
        state = state,
        scope = scope,
        categorizeError = ::categorizeError,
    )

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
        redditRetry.cancel()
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
                    it.copy(isLoading = true, waitingForReddit = false, searchNeedsSource = false, error = null, errorSource = null)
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
            val currentPage = state.value.currentPage
            try {
                val userStyles = loadUserStyles()
                val styleLearningProfile = loadStyleLearningProfile()
                if (currentTab == WallpaperTab.REDDIT && !isRedditProviderEnabled()) {
                    redditRepo.getMultiSubreddit()
                    state.update {
                        it.copy(
                            wallpapers = emptyList(),
                            isLoading = false,
                            isLoadingMore = false,
                            isRefreshing = false,
                            hasMore = false,
                            error = redditDisabledMessage(),
                            errorSource = WallpaperTab.REDDIT.name,
                        )
                    }
                    return@launch
                }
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
                var searchWaiting = false
                val result = when (currentTab) {
                    WallpaperTab.DISCOVER -> loadRedditFirstDiscover(
                        page = currentPage,
                        userStyles = userStyles,
                    )
                    WallpaperTab.NEWEST -> wallpaperRepo.getNewest(currentPage)
                    WallpaperTab.PIXABAY -> wallpaperRepo.getPixabay(currentPage)
                    WallpaperTab.PEXELS -> wallpaperRepo.getPexelsCurated(currentPage)
                    WallpaperTab.REDDIT -> redditRepo.getMultiSubreddit(page = currentPage)
                    WallpaperTab.WALLHAVEN -> wallpaperRepo.getWallhaven(page = currentPage, topRange = state.value.topRange)
                    WallpaperTab.COMMUNITY -> wallpaperUploadRepo.getCommunityWallpapers()
                    WallpaperTab.OWN -> ownSources.getWallpapers()
                    WallpaperTab.SEARCH -> loadSearch(state.value.query, currentPage).also { searchWaiting = it.waiting }.result
                    WallpaperTab.COLOR -> wallpaperRepo.searchByColor(state.value.selectedColor ?: "", currentPage)
                }
                if (
                    currentTab == WallpaperTab.REDDIT &&
                    result.hasMore &&
                    (result.items.isEmpty() || redditRepo.hasDeferredRequest())
                ) {
                    redditRetry.schedule(redditRepo.retryDelayMs(), currentTab, currentPage)
                }
                val preferredResolution = prefs.preferredResolution.first()
                val activeFilter = if (currentTab == WallpaperTab.DISCOVER) {
                    state.value.discoverFilter
                } else {
                    WallpaperDiscoverFilter.FOR_YOU
                }
                val combined = if (loadMore) state.value.wallpapers + result.items else result.items
                val rankedWallpapers = if (currentTab == WallpaperTab.COMMUNITY || currentTab == WallpaperTab.OWN) {
                    combined.distinctBy { it.stableKey() }
                } else {
                    rankWallpapers(
                        wallpapers = combined,
                        filter = activeFilter,
                        preferredResolution = preferredResolution,
                        userStyles = userStyles,
                        styleLearningProfile = styleLearningProfile,
                    )
                }
                val preserveExistingDiscoverFeed =
                    currentTab == WallpaperTab.DISCOVER &&
                        !loadMore &&
                        result.items.isEmpty() &&
                        state.value.wallpapers.isNotEmpty()
                state.update {
                    it.copy(
                        wallpapers = if (preserveExistingDiscoverFeed) it.wallpapers else rankedWallpapers,
                        isLoading = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        hasMore = result.hasMore,
                        waitingForReddit = searchWaiting && rankedWallpapers.isEmpty(),
                        searchNeedsSource = false,
                        error = null,
                        errorSource = null,
                    )
                }
                if (currentTab == WallpaperTab.DISCOVER && (!loadMore || topVoted.value.isEmpty())) {
                    fetchTopVoted(result.items)
                }
                if (currentTab == WallpaperTab.DISCOVER && result.items.isNotEmpty()) {
                    // Persist the final Reddit-first mix, not only the secondary
                    // repository page, so relaunches keep the desired source order.
                    cacheManager.cache("discover_home_v2_$currentPage", result.items)
                }
                if (currentTab == WallpaperTab.COMMUNITY && result.items.isNotEmpty()) {
                    cacheManager.cache("community_wallpapers_$currentPage", result.items)
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                state.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        isRefreshing = false,
                        waitingForReddit = false,
                        searchNeedsSource = e is NoSearchSourceException,
                        error = categorizeError(e),
                        errorSource = currentTab.name,
                    )
                }
            }
        }
    }

    // The rest of the Popular mix is asked at the same time as Reddit when any source with a switch is on.
    // With all of them off, the sources without one (NASA, Lemmy) only stand in for a Reddit page that
    // comes back with nothing in it (defaultSourcesInPlaceOfReddit).
    private suspend fun anySecondaryProviderEnabled(): Boolean =
        prefs.wikimediaProviderEnabled.first() ||
            wallhavenProviderEnabled.value ||
            pexelsProviderEnabled.value ||
            pixabayProviderEnabled.value ||
            prefs.bingProviderEnabled.first()

    private suspend fun loadRedditFirstDiscover(
        page: Int,
        userStyles: List<String>,
    ): SearchResult<Wallpaper> = supervisorScope {
        val secondary = if (anySecondaryProviderEnabled()) {
            async { wallpaperRepo.getDiscover(page = page, userStyles = userStyles) }
        } else {
            null
        }
        val reddit = if (isRedditProviderEnabled()) {
            async { redditOutcome { redditRepo.getMultiSubreddit(page = page) } }
        } else {
            null
        }
        val redditAttempt = reddit?.await()
        val redditResult = redditAttempt?.getOrNull()
        val standInAttempt = if (secondary == null) {
            defaultSourcesInPlaceOfReddit(redditAttempt, page, userStyles)
        } else {
            null
        }
        val secondaryResult = secondary?.await()
            ?: standInAttempt?.getOrNull()
            ?: SearchResult(
                items = emptyList(),
                totalCount = 0,
                currentPage = page,
                hasMore = false,
            )
        redditRetry.recordSecondaryPage(page, secondaryResult.hasMore)
        if (
            redditResult?.hasMore == true &&
            (redditResult.items.isEmpty() || redditRepo.hasDeferredRequest())
        ) {
            redditRetry.schedule(redditRepo.retryDelayMs(), WallpaperTab.DISCOVER, page)
        }
        mergeRedditFirstHomeResults(
            reddit = redditResult,
            secondary = secondaryResult,
            page = page,
        ).also { merged ->
            redditAttempt?.throwIfItLeftNothing(merged)
            standInAttempt?.throwIfItLeftNothing(merged)
        }
    }

    /**
     * Reddit refuses anonymous listings from every network now, so with every other switch off a Reddit
     * page with nothing in it would leave Popular empty. That covers a failed request and also a page
     * held back by Reddit's one-request-a-minute budget, which comes back empty without asking (a Retry
     * right after a failed first load). NASA's picture of the day and Lemmy's wallpaper community fill it.
     */
    private suspend fun defaultSourcesInPlaceOfReddit(
        redditAttempt: Result<SearchResult<Wallpaper>>?,
        page: Int,
        userStyles: List<String>,
    ): Result<SearchResult<Wallpaper>>? {
        if (redditAttempt == null) return null
        if (redditAttempt.getOrNull()?.items?.isNotEmpty() == true) return null
        return redditOutcome { wallpaperRepo.getDiscover(page = page, userStyles = userStyles) }
    }

    /** Runs a request, keeping its failure so the caller can still show the other sources. */
    private suspend fun <T> redditOutcome(request: suspend () -> T): Result<T> = try {
        Result.success(request())
    } catch (error: Throwable) {
        if (error is kotlinx.coroutines.CancellationException) throw error
        Result.failure(error)
    }

    /**
     * Another source's wallpapers stand in for a Reddit that failed. With nothing to show, the
     * failure itself goes up, so the screen can say Reddit turned the app away (or the phone is
     * offline) instead of a bare "nothing here".
     */
    private fun Result<*>.throwIfItLeftNothing(merged: SearchResult<Wallpaper>) {
        val failure = exceptionOrNull()
        if (failure is Exception && merged.items.isEmpty()) throw failure
    }

    // searchAll() doesn't cover Reddit. A page Reddit's request budget held back fills in by retry.
    private suspend fun loadSearch(query: String, page: Int): RedditSearchPage = supervisorScope {
        val secondary = async { wallpaperRepo.searchAll(query, page = page) }
        val reddit = if (isRedditProviderEnabled()) {
            async { redditOutcome { redditRepo.searchWallpapers(query, page) } }
        } else {
            null
        }
        val redditAttempt = reddit?.await()
        val redditPage = redditAttempt?.getOrNull()
        val search = secondary.await()
        val secondaryResult = search.result
        redditRetry.recordSecondaryPage(page, secondaryResult.hasMore)
        if (redditPage?.waiting == true) {
            redditRetry.schedule(redditRepo.retryDelayMs(), WallpaperTab.SEARCH, page, query)
        }
        val merged = mergeRedditFirstHomeResults(redditPage?.result, secondaryResult, page)
        if (merged.items.isEmpty()) {
            val asked = if (redditAttempt == null) search.asked else search.asked + ContentSource.REDDIT
            val redditFailure = redditAttempt?.exceptionOrNull() as? Exception
            val failures = if (redditFailure == null) search.failures else search.failures + (ContentSource.REDDIT to redditFailure)
            if (asked.isEmpty()) throw NoSearchSourceException()
            if (failures.keys == asked) throw SearchFailedException(failures)
        }
        RedditSearchPage(result = merged, waiting = redditPage?.waiting == true)
    }

    fun isProviderDisabledTab(tab: WallpaperTab): Boolean = when (tab) {
        WallpaperTab.NEWEST -> !newestReachable(providerSetup.value)
        WallpaperTab.WALLHAVEN -> !wallhavenProviderEnabled.value
        WallpaperTab.REDDIT -> !redditProviderEnabled.value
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
        is com.freevibe.data.repository.RedditHttpException -> when {
            e.blocked -> context.getString(com.freevibe.R.string.wallpaper_error_reddit_blocked)
            e.code == 429 -> context.getString(com.freevibe.R.string.wallpaper_error_rate_limited)
            e.code in 500..599 -> context.getString(com.freevibe.R.string.wallpaper_error_server)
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

    private suspend fun isRedditProviderEnabled(): Boolean = prefs.redditProviderEnabled.first()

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
        else -> redditDisabledMessage()
    }

    private fun communityDisabledMessage(): String =
        if (!communityProviderEnabled.value) {
            context.getString(com.freevibe.R.string.sound_feedback_community_disabled)
        } else {
            context.getString(com.freevibe.R.string.community_guidelines_action_required)
        }

    private fun redditDisabledMessage(): String =
        context.getString(com.freevibe.R.string.wallpaper_reddit_disabled)

    private fun wallhavenDisabledMessage(): String =
        context.getString(com.freevibe.R.string.wallpaper_source_disabled, "Wallhaven")

    private companion object {
        const val SOURCE_WALLHAVEN = "wallhaven"
        const val SOURCE_COMMUNITY = "community"
    }
}
