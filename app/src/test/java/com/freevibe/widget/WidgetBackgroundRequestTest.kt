package com.freevibe.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import coil3.request.CachePolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WidgetBackgroundRequestTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `a redraw on a connection rotations may not use only reads the cache`() {
        val request = widgetBackgroundRequest(context, "https://example.test/t.jpg", allowNetwork = false)

        assertEquals(CachePolicy.DISABLED, request.networkCachePolicy)
        assertEquals(CachePolicy.ENABLED, request.diskCachePolicy)
    }

    @Test
    fun `any other redraw may load the thumbnail`() {
        val request = widgetBackgroundRequest(context, "https://example.test/t.jpg", allowNetwork = true)

        assertEquals(CachePolicy.ENABLED, request.networkCachePolicy)
    }
}
