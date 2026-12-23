package com.freevibe.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * Screens and ViewModels ask a repository for a file or a feed. One that holds the web client itself
 * can't be tested without a server, so nothing new under `ui/` may name it.
 */
class UiNetworkClientContractTest {

    /** The files still to move. Take a name off when its requests do; never add one. */
    private val stillToMove = setOf(
        "WallpaperCropViewModel.kt",
        "WallpaperEditorViewModel.kt",
        "VideoCropScreen.kt",
        "VideoDownloadActions.kt",
        "VideoFeedActions.kt",
        "VideoWallpapersViewModel.kt",
    )

    @Test
    fun `nothing under ui holds the web client except the files still to move`() {
        val holders = File("src/main/java/com/freevibe/ui").walkTopDown()
            .filter { it.isFile && it.extension == "kt" && "OkHttpClient" in it.readText() }
            .map { it.name }
            .toSortedSet()

        assertEquals(stillToMove.toSortedSet(), holders)
    }
}
