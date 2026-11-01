package com.freevibe.ui.screens.wallpapers

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.local.WallpaperCacheManager
import com.freevibe.data.model.stableKey
import com.freevibe.data.repository.RedditRepository
import com.freevibe.service.WallpaperStyleLearningProfile
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class WallpaperRedditRetryCoordinator(
    private val redditRepo: RedditRepository,
    private val prefs: PreferencesManager,
    private val cacheManager: WallpaperCacheManager,
    private val state: MutableStateFlow<WallpapersUiState>,
    private val scope: CoroutineScope,
    private val categorizeError: (Exception) -> String,
) {
    private var retryJob: Job? = null
    private var secondaryPage = 0
    private var secondaryHasMore = false

    fun cancel() {
        retryJob?.cancel()
    }

    fun recordSecondaryPage(page: Int, hasMore: Boolean) {
        secondaryPage = page
        secondaryHasMore = hasMore
    }

    /** [expectedQuery] is the words of a search, so typing new ones ends the retry for the old ones. */
    fun schedule(delayMs: Long, expectedTab: WallpaperTab, expectedPage: Int, expectedQuery: String? = null) {
        retryJob?.cancel()
        retryJob = scope.launch {
            var nextDelayMs = delayMs
            while (true) {
                delay(nextDelayMs.coerceAtLeast(250L) + 100L)
                val current = state.value
                if (
                    !current.isShowing(expectedTab, expectedPage, expectedQuery) ||
                    !current.hasMore ||
                    current.isLoading ||
                    current.isLoadingMore
                ) {
                    break
                }
                if (!retryPage(expectedTab, expectedPage, expectedQuery)) break
                nextDelayMs = redditRepo.retryDelayMs()
            }
        }
    }

    private fun WallpapersUiState.isShowing(tab: WallpaperTab, page: Int, query: String?): Boolean =
        selectedTab == tab && currentPage == page && (query == null || this.query == query)

    private suspend fun retryPage(expectedTab: WallpaperTab, expectedPage: Int, expectedQuery: String?): Boolean {
        return try {
            // A search goes by its own page, since hasDeferredRequest() also counts every other feed.
            val searchPage = if (expectedTab == WallpaperTab.SEARCH) {
                redditRepo.searchWallpapers(expectedQuery.orEmpty(), expectedPage)
            } else {
                null
            }
            val redditResult = searchPage?.result ?: redditRepo.getMultiSubreddit(page = expectedPage)
            val retryAgain = searchPage?.waiting
                ?: (redditResult.hasMore && (redditResult.items.isEmpty() || redditRepo.hasDeferredRequest()))
            val snapshot = state.value
            if (!snapshot.isShowing(expectedTab, expectedPage, expectedQuery)) return false

            val rankedWallpapers = if (redditResult.items.isEmpty()) {
                snapshot.wallpapers
            } else {
                rankWallpapers(
                    wallpapers = (snapshot.wallpapers + redditResult.items).distinctBy { it.stableKey() },
                    filter = if (expectedTab == WallpaperTab.DISCOVER) {
                        snapshot.discoverFilter
                    } else {
                        WallpaperDiscoverFilter.FOR_YOU
                    },
                    preferredResolution = prefs.preferredResolution.first(),
                    userStyles = prefs.userStyles.first()
                        .split(',')
                        .map { it.trim().lowercase(Locale.ROOT) }
                        .filter { it.isNotBlank() },
                    styleLearningProfile = WallpaperStyleLearningProfile.parse(
                        prefs.wallpaperStyleLearningJson.first(),
                    ),
                )
            }
            state.update { current ->
                if (!current.isShowing(expectedTab, expectedPage, expectedQuery)) {
                    current
                } else {
                    current.copy(
                        wallpapers = rankedWallpapers,
                        hasMore = if (expectedTab == WallpaperTab.DISCOVER || expectedTab == WallpaperTab.SEARCH) {
                            redditResult.hasMore ||
                                (secondaryPage == expectedPage && secondaryHasMore)
                        } else {
                            redditResult.hasMore
                        },
                        waitingForReddit = retryAgain && expectedTab == WallpaperTab.SEARCH,
                        error = null,
                        errorSource = null,
                    )
                }
            }
            cacheDiscoverRetry(expectedTab, expectedPage, redditResult.items.isNotEmpty())
            retryAgain
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            val current = state.value
            if (current.isShowing(expectedTab, expectedPage, expectedQuery)) {
                state.update {
                    it.copy(
                        waitingForReddit = false,
                        error = if (it.wallpapers.isEmpty()) categorizeError(error) else it.error,
                        errorSource = if (it.wallpapers.isEmpty()) expectedTab.name else it.errorSource,
                    )
                }
            }
            false
        }
    }

    private suspend fun cacheDiscoverRetry(tab: WallpaperTab, page: Int, hasNewItems: Boolean) {
        if (tab != WallpaperTab.DISCOVER || !hasNewItems) return
        val current = state.value
        if (current.selectedTab != tab || current.currentPage != page) return
        try {
            cacheManager.cache("discover_home_v2_$page", current.wallpapers)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
        }
    }
}
