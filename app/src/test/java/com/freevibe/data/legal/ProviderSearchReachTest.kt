package com.freevibe.data.legal

import com.freevibe.data.model.ContentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderSearchReachTest {

    private val full = ProviderBuild.FULL
    private val github = ProviderChannel.GITHUB

    private fun setup(on: Set<ContentSource> = emptySet()) = ProviderSetup(
        enabled = SWITCHED.associateWith { it in on },
    )

    @Test
    fun `search sources follow the registry plus each feed's local filter`() {
        assertEquals(
            setOf(ContentSource.WIKIMEDIA, ContentSource.WALLHAVEN),
            searchSourcesFor(ProviderMediaType.WALLPAPER, full, github).toSet(),
        )
        assertEquals(listOf(ContentSource.YOUTUBE), searchSourcesFor(ProviderMediaType.VIDEO, full, github))
        assertEquals(listOf(ContentSource.BUNDLED, ContentSource.YOUTUBE), searchSourcesFor(ProviderMediaType.SOUND, full, github))
        assertTrue(
            "YouTube isn't in Play builds",
            ContentSource.YOUTUBE !in searchSourcesFor(ProviderMediaType.SOUND, full, ProviderChannel.PLAY),
        )
    }

    @Test
    fun `a switch or the build blocks a provider, and a retired one stays out even when switched on`() {
        assertNull(setup(on = setOf(ContentSource.WALLHAVEN)).blockFor(ContentSource.WALLHAVEN, full, github))
        assertEquals(ProviderBlock.TURNED_OFF, setup().blockFor(ContentSource.WALLHAVEN, full, github))
        assertEquals(ProviderBlock.NOT_IN_BUILD, setup(on = SWITCHED).blockFor(ContentSource.COMMUNITY, ProviderBuild.FOSS, github))
        for (retired in listOf(ContentSource.PEXELS, ContentSource.PIXABAY)) {
            val switchedOn = ProviderSetup(enabled = mapOf(retired to true))
            for (build in ProviderBuild.entries) for (channel in ProviderChannel.entries) {
                assertEquals("$retired in $build/$channel", ProviderBlock.NOT_IN_BUILD, switchedOn.blockFor(retired, build, channel))
            }
        }
    }

    @Test
    fun `wallpaper search reaches only usable providers`() {
        val nothingOn = setup().searchReach(ProviderMediaType.WALLPAPER, true, full, github)
        assertEquals(ProviderBlock.TURNED_OFF, nothingOn.block)
        assertEquals(emptyList<ContentSource>(), nothingOn.sources)

        val wallhaven = setup(on = setOf(ContentSource.WALLHAVEN)).searchReach(ProviderMediaType.WALLPAPER, true, full, github)
        assertEquals(listOf(ContentSource.WALLHAVEN), wallhaven.sources)
        assertNull(wallhaven.block)
    }

    @Test
    fun `the video feed has nothing to search once YouTube is off`() {
        val youtubeOff = setup().searchReach(ProviderMediaType.VIDEO, true, full, github)
        assertEquals(ProviderBlock.TURNED_OFF, youtubeOff.block)

        val withYouTube = setup(on = setOf(ContentSource.YOUTUBE)).searchReach(ProviderMediaType.VIDEO, true, full, github)
        assertEquals(listOf(ContentSource.YOUTUBE), withYouTube.sources)
    }

    @Test
    fun `sound search keeps working offline on Aura Originals`() {
        val offline = setup(on = setOf(ContentSource.YOUTUBE)).searchReach(ProviderMediaType.SOUND, false, full, github)
        assertEquals(listOf(ContentSource.BUNDLED), offline.sources)
        assertTrue(offline.worksOffline)

        val online = setup(on = setOf(ContentSource.YOUTUBE)).searchReach(ProviderMediaType.SOUND, true, full, github)
        assertEquals(listOf(ContentSource.BUNDLED, ContentSource.YOUTUBE), online.sources)
    }

    @Test
    fun `every build and channel reaches only sources it ships and has switched on`() {
        val everything = setup(on = SWITCHED)
        for (build in ProviderBuild.entries) for (channel in ProviderChannel.entries) for (type in ProviderMediaType.entries) {
            val cell = "$build/$channel/$type"
            val candidates = searchSourcesFor(type, build, channel)
            val all = everything.searchReach(type, true, build, channel)
            all.sources.forEach { source ->
                assertTrue("$cell: $source isn't a search source", source in candidates)
                assertNull("$cell: $source", everything.blockFor(source, build, channel))
            }
            assertEquals(cell, candidates.filter { everything.blockFor(it, build, channel) == null }, all.sources)
            setup().searchReach(type, true, build, channel).sources.forEach { source ->
                assertTrue("$cell: $source has a switch that's off", source !in SWITCHED)
            }
        }
    }

    @Test
    fun `display names come from the disclosures`() {
        assertEquals("Aura Originals", ContentSource.BUNDLED.providerDisplayName())
        assertEquals("Pixabay", ContentSource.PIXABAY.providerDisplayName())
    }

    private companion object {
        val SWITCHED = setOf(
            ContentSource.WALLHAVEN,
            ContentSource.WIKIMEDIA,
            ContentSource.BING,
            ContentSource.YOUTUBE,
            ContentSource.COMMUNITY,
        )
    }
}
