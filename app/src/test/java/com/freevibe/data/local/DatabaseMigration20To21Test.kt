package com.freevibe.data.local

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.freevibe.data.model.toWallpaper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Opens a version 20 database made from its exported schema, so Room itself checks the result of the migration. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DatabaseMigration20To21Test {

    private val context: Context get() = RuntimeEnvironment.getApplication()
    private lateinit var db: FreeVibeDatabase

    @Before
    fun setUp() {
        context.getDatabasePath(NAME).also { it.parentFile?.mkdirs() }.let { file ->
            SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
                createVersion20(old)
                fill(old)
                old.version = 20
            }
        }
        db = Room.databaseBuilder(context, FreeVibeDatabase::class.java, NAME)
            .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(NAME)
    }

    @Test
    fun `collection pictures survive, with the credit of the favorite they match`() = runTest {
        val items = db.collectionDao().getCollectionItems(1).first().associateBy { it.wallpaperId to it.source }

        assertEquals(3, items.size)
        val credited = items.getValue("both" to "PEXELS")
        assertEquals("WALLPAPER", credited.mediaType)
        assertEquals(1_700_000_005L, credited.addedAt)
        assertEquals("Ann", credited.toWallpaper().uploaderName)
        assertEquals("Pexels License", credited.toWallpaper().license)
        assertEquals("https://pexels.example/both", credited.toWallpaper().sourcePageUrl)

        val sameIdElsewhere = items.getValue("both" to "WALLHAVEN")
        assertEquals("a favorite from another source isn't its credit", "", sameIdElsewhere.uploaderName)
        val soundWithSameId = items.getValue("tone" to "PIXABAY")
        assertEquals("nor is a sound's", "", soundWithSameId.license)
        assertEquals("AVAILABLE", soundWithSameId.sourceAvailability)
    }

    @Test
    fun `history keeps its rows and gains the credit it can still find`() = runTest {
        val history = db.wallpaperHistoryDao().getRecent(10).first().associateBy { it.wallpaperId }

        assertEquals(setOf("both", "gone"), history.keys)
        assertEquals("Ann", history.getValue("both").uploaderName)
        assertEquals("Pexels License", history.getValue("both").license)
        assertEquals("", history.getValue("gone").license)
        assertEquals(1_700_000_007L, history.getValue("gone").appliedAt)
        assertEquals("nothing says how dark an old one was, so it goes back as it came", 0, history.getValue("gone").darkenPercent)
    }

    @Test
    fun `a video and a picture with the same ID can share a collection, and still go with it`() = runTest {
        val picture = db.collectionDao().getCollectionItems(1).first().first { it.source == "PEXELS" }
        db.collectionDao().addItem(picture.copy(mediaType = "VIDEO"))
        assertEquals(4, db.collectionDao().getCollectionItems(1).first().size)

        db.openHelper.writableDatabase.execSQL("DELETE FROM wallpaper_collections WHERE collectionId = 1")
        assertEquals(0, db.collectionDao().getCollectionItems(1).first().size)
    }

    @Test
    fun `pages saved from the Reddit, Pexels and Pixabay feeds go and the other sources' pages stay`() {
        val sources = db.openHelper.readableDatabase.query("SELECT source FROM wallpaper_cache").use { rows ->
            buildList { while (rows.moveToNext()) add(rows.getString(0)) }
        }

        assertEquals(listOf("WALLHAVEN"), sources)
    }

    private fun createVersion20(db: SQLiteDatabase) {
        val schema = File("schemas/com.freevibe.data.local.FreeVibeDatabase/20.json").readText()
        val database = JSONObject(schema).getJSONObject("database")
        val entities = database.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i)
            val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace(TABLE, table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) {
                db.execSQL(indices.getJSONObject(j).getString("createSql").replace(TABLE, table))
            }
        }
        val setup = database.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
    }

    private fun fill(db: SQLiteDatabase) {
        fun favorite(id: String, source: String, type: String) = db.execSQL(
            "INSERT INTO favorites (id, source, type, thumbnailUrl, fullUrl, name, width, height, duration, addedAt, " +
                "offlinePath, uploaderName, sourcePageUrl, license, sourceAvailability, localMediaStatus, localMediaSha256) " +
                "VALUES ('$id', '$source', '$type', 't', 'f', 'n', 1, 2, 0, 3, '', 'Ann', 'https://pexels.example/$id', " +
                "'Pexels License', 'AVAILABLE', 'AVAILABLE', '')",
        )
        favorite("both", "PEXELS", "WALLPAPER")
        favorite("tone", "PIXABAY", "SOUND")
        db.execSQL("INSERT INTO wallpaper_collections (collectionId, name, createdAt) VALUES (1, 'Trips', 5)")
        listOf("both" to "PEXELS", "both" to "WALLHAVEN", "tone" to "PIXABAY").forEach { (id, source) ->
            db.execSQL(
                "INSERT INTO wallpaper_collection_items " +
                    "(collectionId, wallpaperId, thumbnailUrl, fullUrl, source, width, height, addedAt) " +
                    "VALUES (1, '$id', 't', 'f', '$source', 1080, 1920, 1700000005)",
            )
        }
        listOf("REDDIT", "PEXELS", "PIXABAY", "WALLHAVEN").forEach { source ->
            db.execSQL(
                "INSERT INTO wallpaper_cache (id, source, thumbnailUrl, fullUrl, width, height, category, tags, fileSize, " +
                    "fileType, uploaderName, colors, sourcePageUrl, views, favorites, cacheKey, cachedAt) " +
                    "VALUES ('feed', '$source', 't', 'f', 1080, 1920, '', '', 0, '', '', '', '', 0, 0, 'discover_home_v2_1', 5)",
            )
        }
        listOf("both" to 1_700_000_006L, "gone" to 1_700_000_007L).forEach { (id, at) ->
            db.execSQL(
                "INSERT INTO wallpaper_history (wallpaperId, source, thumbnailUrl, fullUrl, width, height, target, appliedAt) " +
                    "VALUES ('$id', 'PEXELS', 't', 'f', 1080, 1920, 'BOTH', $at)",
            )
        }
    }

    private companion object {
        const val NAME = "migration-20-21.db"
        const val TABLE = "\${TABLE_NAME}"
    }
}
