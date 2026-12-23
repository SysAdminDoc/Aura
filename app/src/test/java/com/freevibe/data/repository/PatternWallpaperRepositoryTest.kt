package com.freevibe.data.repository

import android.app.Application
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.Surface
import androidx.room.Room
import com.freevibe.data.local.FreeVibeDatabase
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.Wallpaper
import com.freevibe.service.PatternPalette
import com.freevibe.service.PatternStyle
import io.mockk.every
import io.mockk.mockk
import java.io.File
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDisplay

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PatternWallpaperRepositoryTest {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val dir get() = File(context.filesDir, "ai_wallpapers/patterns")

    private lateinit var db: FreeVibeDatabase
    private lateinit var repository: PatternWallpaperRepository
    private var style = ""
    private var palette = ""

    @Before
    fun setUp() {
        dir.deleteRecursively()
        db = Room.inMemoryDatabaseBuilder(context, FreeVibeDatabase::class.java).allowMainThreadQueries().build()
        val prefs = mockk<PreferencesManager>()
        every { prefs.darkModeWallpaperId } returns flowOf("")
        every { prefs.lightModeWallpaperId } returns flowOf("")
        every { prefs.lastNightVariantWallpaperLocator } returns flowOf("")
        every { prefs.wallpaperPackJson } returns flowOf("")
        every { prefs.patternStyle } answers { flowOf(style) }
        every { prefs.patternPalette } answers { flowOf(palette) }
        repository = PatternWallpaperRepository(
            context = context,
            referenceIndex = GeneratedAssetReferenceIndex(
                favoriteDao = db.favoriteDao(),
                collectionDao = db.collectionDao(),
                historyDao = db.wallpaperHistoryDao(),
                cacheDao = db.wallpaperCacheDao(),
                downloadDao = db.downloadDao(),
                prefs = prefs,
            ),
            prefs = prefs,
        )
    }

    @After
    fun tearDown() {
        db.close()
        dir.deleteRecursively()
    }

    @Test
    fun `rotation gets a new picture the size of the screen each time, in the pattern and colors picked`() = runBlocking {
        style = "waves"
        palette = "forest"

        val first = repository.next()
        val second = repository.next()

        assertNotEquals(first.id, second.id)
        listOf(first, second).forEach { wallpaper ->
            val file = File(requireNotNull(Uri.parse(wallpaper.fullUrl).path))
            val saved = BitmapFactory.decodeFile(file.path)
            assertEquals(720 to 1600, saved.width to saved.height)
            assertEquals(720 to 1600, wallpaper.width to wallpaper.height)
            assertEquals(listOf("pattern", "waves"), wallpaper.tags)
            assertEquals("#0E1F17", wallpaper.colors.first())
        }
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `a phone held sideways still gets a picture for its upright screen when the screen says it's turned`() {
        shadowOf(ShadowDisplay.getDefaultDisplay()).setRotation(Surface.ROTATION_90)

        val recipe = repository.recipe(PatternStyle.GLOW, PatternPalette.BLACK, 1)

        assertEquals(720 to 1600, recipe.width to recipe.height)
    }

    @Test
    fun `a saved pattern says it was made here, not by a provider and not by AI`() = runBlocking {
        val wallpaper = save(seed = 5)

        assertEquals(ContentSource.PROCEDURAL, wallpaper.source)
        assertEquals(false, wallpaper.isAiGenerated)
        assertEquals("Made in Aura", wallpaper.license)
        assertEquals("", wallpaper.uploaderName)
        assertTrue(wallpaper.fullUrl.startsWith("file:"))
    }

    @Test
    fun `the same choices and seed give the same picture and one file`() = runBlocking {
        val first = save(seed = 9)
        val again = save(seed = 9)

        assertEquals(first, again)
        assertEquals(1, dir.list()!!.size)
        val mixed = repository.recipe(null, null, 11)
        assertEquals(mixed, repository.recipe(null, null, 11))
        assertTrue((1L..40L).map { repository.recipe(null, null, it).style }.toSet().size > 1)
    }

    @Test
    fun `old pictures nothing uses are cleaned up and a favorite's stays`() = runBlocking {
        val favorite = save(seed = 100)
        db.favoriteDao().insert(
            FavoriteEntity(
                id = favorite.id,
                source = favorite.source.name,
                type = "WALLPAPER",
                thumbnailUrl = favorite.thumbnailUrl,
                fullUrl = favorite.fullUrl,
            ),
        )
        val unused = save(seed = 101)
        age(favorite, 0)
        age(unused, 1)
        (1..PatternWallpaperRepository.KEPT_UNREFERENCED).forEach { age(save(seed = it.toLong()), it + 1) }
        File(dir, "left-behind.jpg.tmp").writeText("x")

        val newest = save(seed = 200)

        assertTrue("a favorite's picture was deleted", fileOf(favorite).isFile)
        assertFalse(fileOf(unused).exists())
        assertTrue(fileOf(newest).isFile)
        assertEquals(PatternWallpaperRepository.KEPT_UNREFERENCED + 2, dir.list()!!.size)
    }

    private suspend fun save(seed: Long): Wallpaper {
        val recipe = repository.recipe(PatternStyle.RINGS, PatternPalette.SAND, seed)
        return repository.save(recipe, repository.draw(recipe))
    }

    private fun fileOf(wallpaper: Wallpaper) = File(requireNotNull(Uri.parse(wallpaper.fullUrl).path))

    private fun age(wallpaper: Wallpaper, order: Int) {
        assertTrue(fileOf(wallpaper).setLastModified(1_000_000L + order * 1_000L))
    }
}
