package com.freevibe.ui.screens.videowallpapers

import android.os.SystemClock
import android.util.Log
import androidx.media3.common.Player
import com.freevibe.BuildConfig

/** Debug builds log how long a preview took to show its first frame, as sound previews do for playback. */
internal class VideoPreviewTimer : Player.Listener {
    private val startedAtMs = SystemClock.elapsedRealtime()
    private var shown = false

    override fun onRenderedFirstFrame() {
        if (shown) return
        shown = true
        if (BuildConfig.DEBUG) Log.d("VideoPreview", "First frame in ${SystemClock.elapsedRealtime() - startedAtMs}ms")
    }
}
