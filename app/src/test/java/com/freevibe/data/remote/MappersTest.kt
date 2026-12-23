package com.freevibe.data.remote

import com.freevibe.data.model.*
import com.freevibe.data.remote.lemmy.LemmyPerson
import com.freevibe.data.remote.lemmy.LemmyPost
import com.freevibe.data.remote.lemmy.LemmyPostCounts
import com.freevibe.data.remote.lemmy.LemmyPostView
import com.freevibe.data.remote.wikimedia.WikimediaPotdImage
import com.freevibe.data.remote.wikimedia.WikimediaText
import com.freevibe.data.remote.wikimedia.WikimediaThumbnail
import org.junit.Assert.*
import org.junit.Test

class MappersTest {

    // ── A favorite's offline copy ──

    private val favoriteWithCopy = FavoriteEntity(
        id = "rd_1",
        source = "REDDIT",
        type = "WALLPAPER",
        thumbnailUrl = "https://example.com/t.jpg",
        fullUrl = "https://example.com/full.jpg",
        offlinePath = "/data/user/0/com.freevibe/files/offline_favorites/rd_1.jpg",
    )

    @Test
    fun `a favorite with an offline copy reads the copy and remembers its web address`() {
        val wallpaper = favoriteWithCopy.toWallpaper()

        assertEquals(favoriteWithCopy.offlinePath, wallpaper.fullUrl)
        assertEquals("https://example.com/full.jpg", wallpaper.remoteFullUrl)
        assertEquals("https://example.com/full.jpg", wallpaper.webUrl)
    }

    @Test
    fun `saving a favorite again keeps its web address instead of the local path`() {
        val saved = favoriteWithCopy.toWallpaper().toFavoriteEntity()

        assertEquals("https://example.com/full.jpg", saved.fullUrl)
    }

    @Test
    fun `a favorite with no offline copy has one address`() {
        val wallpaper = favoriteWithCopy.copy(offlinePath = "").toWallpaper()

        assertEquals("https://example.com/full.jpg", wallpaper.fullUrl)
        assertEquals("", wallpaper.remoteFullUrl)
        assertEquals("https://example.com/full.jpg", wallpaper.webUrl)
    }

    // ── Wallpaper.toFavoriteEntity ──

    @Test
    fun `Wallpaper toFavoriteEntity maps all fields`() {
        val wp = Wallpaper(
            id = "wh_123", source = ContentSource.WALLHAVEN,
            thumbnailUrl = "https://thumb.jpg", fullUrl = "https://full.jpg",
            width = 1920, height = 1080, category = "nature",
            tags = listOf("forest", "green"), colors = listOf("#ff0000"),
            fileSize = 500_000, fileType = "image/jpeg",
            sourcePageUrl = "https://wallhaven.cc/w/123",
            uploaderName = "artist", views = 100, favorites = 50,
        )
        val entity = wp.toFavoriteEntity()
        assertEquals("wh_123", entity.id)
        assertEquals("WALLHAVEN", entity.source)
        assertEquals("WALLPAPER", entity.type)
        assertEquals("forest ||| green", entity.tags)
        assertEquals("#ff0000", entity.colors)
        assertEquals(500_000L, entity.fileSize)
        assertEquals(100L, entity.views)
        assertEquals(50L, entity.favoritesCount)
        assertEquals(SOURCE_AVAILABILITY_AVAILABLE, entity.sourceAvailability)
    }

    @Test
    fun `Wallpaper toFavoriteEntity nulls out empty strings and zero values`() {
        val wp = Wallpaper(
            id = "test", source = ContentSource.WALLHAVEN,
            thumbnailUrl = "t", fullUrl = "f", width = 0, height = 0,
        )
        val entity = wp.toFavoriteEntity()
        assertNull(entity.tags)
        assertNull(entity.colors)
        assertNull(entity.category)
        assertNull(entity.uploaderName)
        assertNull(entity.sourcePageUrl)
        assertNull(entity.fileSize)
        assertNull(entity.fileType)
        assertNull(entity.views)
        assertNull(entity.favoritesCount)
    }

    // ── FavoriteEntity.toWallpaper ──

    @Test
    fun `FavoriteEntity toWallpaper round-trips correctly`() {
        val original = Wallpaper(
            id = "wh_99", source = ContentSource.WALLHAVEN,
            thumbnailUrl = "https://t.jpg", fullUrl = "https://f.jpg",
            width = 2560, height = 1440, category = "anime",
            tags = listOf("art", "digital"), colors = listOf("#000", "#fff"),
            fileSize = 1_000_000, fileType = "image/png",
            sourcePageUrl = "https://wallhaven.cc/w/99",
            license = "CC BY",
            uploaderName = "creator", views = 42, favorites = 7,
        )
        val restored = original.toFavoriteEntity().toWallpaper()
        assertEquals(original.id, restored.id)
        assertEquals(original.source, restored.source)
        assertEquals(original.width, restored.width)
        assertEquals(original.height, restored.height)
        assertEquals(original.tags, restored.tags)
        assertEquals(original.colors, restored.colors)
        assertEquals(original.category, restored.category)
        assertEquals(original.uploaderName, restored.uploaderName)
        assertEquals(original.license, restored.license)
        assertEquals(original.fileSize, restored.fileSize)
        assertEquals(original.views, restored.views)
        assertEquals(original.favorites, restored.favorites)
    }

    @Test
    fun `FavoriteEntity toWallpaper handles unknown source gracefully`() {
        val entity = FavoriteEntity(
            id = "x", source = "DELETED_SOURCE", type = "WALLPAPER",
            thumbnailUrl = "t", fullUrl = "f",
        )
        val wp = entity.toWallpaper()
        assertEquals(ContentSource.WALLHAVEN, wp.source) // fallback
    }

    @Test
    fun `FavoriteEntity toWallpaper splits tags by delimiter`() {
        val entity = FavoriteEntity(
            id = "x", source = "WALLHAVEN", type = "WALLPAPER",
            thumbnailUrl = "t", fullUrl = "f",
            tags = "alpha ||| beta ||| gamma",
        )
        assertEquals(listOf("alpha", "beta", "gamma"), entity.toWallpaper().tags)
    }

    @Test
    fun `FavoriteEntity toWallpaper handles null tags`() {
        val entity = FavoriteEntity(
            id = "x", source = "WALLHAVEN", type = "WALLPAPER",
            thumbnailUrl = "t", fullUrl = "f", tags = null,
        )
        assertEquals(emptyList<String>(), entity.toWallpaper().tags)
    }

    @Test
    fun `FavoriteEntity toWallpaper carries source unavailable state and offline path`() {
        val entity = FavoriteEntity(
            id = "rd_missing",
            source = "REDDIT",
            type = "WALLPAPER",
            thumbnailUrl = "https://example.com/thumb.jpg",
            fullUrl = "https://i.redd.it/missing.jpg",
            offlinePath = "file:///data/user/0/com.freevibe/files/favorites/rd_missing.jpg",
            sourceAvailability = SOURCE_AVAILABILITY_UNAVAILABLE,
            sourceAvailabilityReason = "Post was removed",
        )

        val restored = entity.toWallpaper()

        assertEquals("file:///data/user/0/com.freevibe/files/favorites/rd_missing.jpg", restored.fullUrl)
        assertTrue(restored.isSourceUnavailable())
        assertEquals("Post was removed", restored.sourceAvailabilityReason)
    }

    // ── Sound.toFavoriteEntity + FavoriteEntity.toSound ──

    @Test
    fun `Sound round-trips through FavoriteEntity`() {
        val original = Sound(
            id = "fs_42", source = ContentSource.FREESOUND,
            name = "bird chirp", previewUrl = "https://preview.mp3",
            downloadUrl = "https://download.mp3", duration = 3.5,
            tags = listOf("nature", "bird"), uploaderName = "recorder",
            sourcePageUrl = "https://freesound.org/s/42",
            license = "CC BY",
            fileSize = 50_000, fileType = "audio/mp3",
        )
        val restored = original.toFavoriteEntity().toSound()
        assertEquals(original.id, restored.id)
        assertEquals(original.source, restored.source)
        assertEquals(original.name, restored.name)
        assertEquals(original.downloadUrl, restored.downloadUrl)
        assertEquals(original.duration, restored.duration, 0.001)
        assertEquals(original.tags, restored.tags)
        assertEquals(original.license, restored.license)
        assertEquals(original.uploaderName, restored.uploaderName)
        assertEquals(SOURCE_AVAILABILITY_AVAILABLE, restored.sourceAvailability)
    }

    @Test
    fun `saved rows from retired sound providers keep their attribution`() {
        val saved = listOf(
            Sound(
                id = "fs_42", source = ContentSource.FREESOUND,
                name = "bird chirp", previewUrl = "https://cdn.freesound.org/previews/42.mp3",
                downloadUrl = "https://cdn.freesound.org/previews/42.mp3",
                uploaderName = "recorder", license = "CC BY",
                sourcePageUrl = "https://freesound.org/s/42/",
            ),
            Sound(
                id = "au_7", source = ContentSource.AUDIUS,
                name = "night drive", previewUrl = "https://audius.co/stream/7",
                downloadUrl = "https://audius.co/stream/7",
                uploaderName = "an artist", license = "Audius",
                sourcePageUrl = "https://audius.co/artist/night-drive",
            ),
        )

        saved.forEach { original ->
            val restored = original.toFavoriteEntity().toSound()

            assertEquals(original.source, restored.source)
            assertEquals(original.uploaderName, restored.uploaderName)
            assertEquals(original.license, restored.license)
            assertEquals(original.sourcePageUrl, restored.sourcePageUrl)
        }
    }

    @Test
    fun `YouTube favorites store page urls and restore with fresh resolution fields`() {
        val original = Sound(
            id = "yt_focus12345",
            source = ContentSource.YOUTUBE,
            name = "Focus Loop",
            previewUrl = "https://redirect.googlevideo.com/stale-preview",
            downloadUrl = "https://redirect.googlevideo.com/stale-download",
            duration = 18.0,
            sourcePageUrl = "https://www.youtube.com/watch?v=focus12345",
        )

        val entity = original.toFavoriteEntity()
        val restored = entity.toSound()

        assertEquals(original.sourcePageUrl, entity.fullUrl)
        assertEquals("", restored.previewUrl)
        assertEquals("", restored.downloadUrl)
        assertEquals(original.sourcePageUrl, restored.sourcePageUrl)
    }

    @Test
    fun `FavoriteEntity toSound recovers YouTube page urls from legacy fullUrl`() {
        val entity = FavoriteEntity(
            id = "yt_focus12345",
            source = "YOUTUBE",
            type = "SOUND",
            thumbnailUrl = "",
            fullUrl = "https://youtu.be/focus12345",
            name = "Focus Loop",
        )

        val restored = entity.toSound()

        assertEquals(ContentSource.YOUTUBE, restored.source)
        assertEquals("https://youtu.be/focus12345", restored.sourcePageUrl)
        assertEquals("", restored.previewUrl)
        assertEquals("", restored.downloadUrl)
    }

    @Test
    fun `FavoriteEntity toSound handles unknown source with FREESOUND fallback`() {
        val entity = FavoriteEntity(
            id = "x", source = "NONEXISTENT", type = "SOUND",
            thumbnailUrl = "", fullUrl = "url",
        )
        assertEquals(ContentSource.FREESOUND, entity.toSound().source)
    }

    // ── WikimediaPotdImage.toWallpaper ──

    @Test
    fun `WikimediaPotdImage toWallpaper maps all fields`() {
        val potd = WikimediaPotdImage(
            title = "File:Sunset.jpg",
            description = WikimediaText("A beautiful sunset"),
            artist = WikimediaText("<a href=\"//commons\">John Doe</a>"),
            thumbnail = WikimediaThumbnail("https://upload.wikimedia.org/thumb.jpg", 320, 240),
            image = WikimediaThumbnail("https://upload.wikimedia.org/full.jpg", 3840, 2160),
            filePage = "https://commons.wikimedia.org/wiki/File:Sunset.jpg",
        )
        val wp = potd.toWallpaper("2026-06-20")!!
        assertEquals("wiki_potd_2026-06-20", wp.id)
        assertEquals(ContentSource.WIKIMEDIA, wp.source)
        assertEquals("https://upload.wikimedia.org/thumb.jpg", wp.thumbnailUrl)
        assertEquals("https://upload.wikimedia.org/full.jpg", wp.fullUrl)
        assertEquals(3840, wp.width)
        assertEquals(2160, wp.height)
        assertEquals("John Doe", wp.uploaderName)
        assertEquals("https://commons.wikimedia.org/wiki/File:Sunset.jpg", wp.sourcePageUrl)
        assertTrue(wp.tags.contains("wikipedia"))
        assertTrue(wp.tags.contains("potd"))
    }

    @Test
    fun `WikimediaPotdImage toWallpaper returns null when image source is blank`() {
        val potd = WikimediaPotdImage(
            title = "File:Missing.jpg",
            image = WikimediaThumbnail("", 0, 0),
        )
        assertNull(potd.toWallpaper("2026-06-20"))
    }

    @Test
    fun `WikimediaPotdImage toWallpaper returns null when image is null`() {
        val potd = WikimediaPotdImage(title = "File:NoImage.jpg")
        assertNull(potd.toWallpaper("2026-06-20"))
    }

    @Test
    fun `WikimediaPotdImage toWallpaper strips HTML from artist`() {
        val potd = WikimediaPotdImage(
            title = "File:Art.jpg",
            artist = WikimediaText("<span class=\"fn\"><a href=\"//u\">Artist <b>Name</b></a></span>"),
            image = WikimediaThumbnail("https://img.jpg", 100, 100),
        )
        val wp = potd.toWallpaper("2026-01-01")!!
        assertFalse(wp.uploaderName.contains("<"))
        assertEquals("Artist Name", wp.uploaderName)
    }

    @Test
    fun `WikimediaPotdImage toWallpaper defaults uploaderName when artist is null`() {
        val potd = WikimediaPotdImage(
            title = "File:NoArtist.jpg",
            image = WikimediaThumbnail("https://img.jpg", 100, 100),
        )
        val wp = potd.toWallpaper("2026-01-01")!!
        assertEquals("Wikimedia Commons", wp.uploaderName)
    }

    // ── LemmyPostView.toWallpaper ──

    @Test
    fun `LemmyPostView toWallpaper maps image post correctly`() {
        val post = LemmyPostView(
            post = LemmyPost(
                id = 12345,
                name = "Mountain sunset",
                url = "https://i.example.com/sunset.jpg",
                thumbnailUrl = "https://i.example.com/sunset_thumb.jpg",
                apId = "https://lemmy.world/post/12345",
            ),
            counts = LemmyPostCounts(score = 42, upvotes = 50, downvotes = 8),
            creator = LemmyPerson(name = "photographer", displayName = "John Doe"),
        )
        val wp = post.toWallpaper()!!
        assertEquals("lemmy_12345", wp.id)
        assertEquals(ContentSource.LEMMY, wp.source)
        assertEquals("https://i.example.com/sunset_thumb.jpg", wp.thumbnailUrl)
        assertEquals("https://i.example.com/sunset.jpg", wp.fullUrl)
        assertEquals("https://lemmy.world/post/12345", wp.sourcePageUrl)
        assertEquals("John Doe", wp.uploaderName)
        assertEquals(42, wp.views)
        assertEquals(50, wp.favorites)
    }

    @Test
    fun `LemmyPostView toWallpaper returns null for non-image URL`() {
        val post = LemmyPostView(
            post = LemmyPost(id = 1, name = "Text post", url = "https://example.com/article"),
        )
        assertNull(post.toWallpaper())
    }

    @Test
    fun `LemmyPostView toWallpaper goes by what Lemmy says the link holds`() {
        fun picture(url: String, contentType: String?) =
            LemmyPostView(post = LemmyPost(id = 1, url = url, urlContentType = contentType)).toWallpaper()

        assertNotNull(picture("https://gram.example/storage/R6uSFN", "image/jpeg"))
        assertNotNull(picture("https://i.example.com/a.png", null))
        assertNull("AVIF needs Android 12", picture("https://lemmy.example/pictrs/image/a.avif", "image/avif"))
        assertNull("AVIF needs Android 12", picture("https://lemmy.example/pictrs/image/a.avif", null))
        assertNull(picture("https://photos.example/a.jpg", "text/html; charset=utf-8"))
        assertNull("Aura only loads https", picture("http://i.example.com/a.jpg", "image/jpeg"))
    }

    @Test
    fun `LemmyPostView toWallpaper returns null for null URL`() {
        val post = LemmyPostView(
            post = LemmyPost(id = 2, name = "No link"),
        )
        assertNull(post.toWallpaper())
    }

    @Test
    fun `LemmyPostView toWallpaper returns null for NSFW post`() {
        val post = LemmyPostView(
            post = LemmyPost(id = 3, name = "NSFW", url = "https://i.example.com/nsfw.jpg", nsfw = true),
        )
        assertNull(post.toWallpaper())
    }

    @Test
    fun `LemmyPostView toWallpaper falls back to creator name when displayName is null`() {
        val post = LemmyPostView(
            post = LemmyPost(id = 4, name = "Test", url = "https://i.example.com/test.png"),
            creator = LemmyPerson(name = "username123", displayName = null),
        )
        val wp = post.toWallpaper()!!
        assertEquals("username123", wp.uploaderName)
    }

    @Test
    fun `LemmyPostView toWallpaper uses post URL as thumbnail fallback`() {
        val post = LemmyPostView(
            post = LemmyPost(id = 5, name = "No thumb", url = "https://i.example.com/nothumb.webp", thumbnailUrl = null),
        )
        val wp = post.toWallpaper()!!
        assertEquals("https://i.example.com/nothumb.webp", wp.thumbnailUrl)
    }
}
