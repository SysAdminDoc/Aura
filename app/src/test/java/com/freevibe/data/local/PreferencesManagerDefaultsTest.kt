package com.freevibe.data.local

import com.freevibe.data.legal.providerCapability
import com.freevibe.data.model.ContentSource
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesManagerDefaultsTest {

    @Test
    fun `fresh installs keep optional cloud surfaces disabled by default`() {
        assertFalse(PreferencesManager.DEFAULT_GENERATED_CONTENT_PROVIDER_ENABLED)
        assertFalse(PreferencesManager.DEFAULT_COMMUNITY_PROVIDER_ENABLED)
    }

    @Test
    fun `fresh installs start with the sources that work without a key`() {
        assertTrue(providerCapability(ContentSource.WIKIMEDIA).enabledByDefault)
        assertTrue(providerCapability(ContentSource.WALLHAVEN).enabledByDefault)
        assertFalse(providerCapability(ContentSource.REDDIT).enabledByDefault)
        assertFalse(providerCapability(ContentSource.BING).enabledByDefault)
        assertFalse(providerCapability(ContentSource.PEXELS).enabledByDefault)
        assertFalse(providerCapability(ContentSource.PIXABAY).enabledByDefault)
    }
}
