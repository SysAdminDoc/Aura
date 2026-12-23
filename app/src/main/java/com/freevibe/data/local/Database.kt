package com.freevibe.data.local

import androidx.room.*
import com.freevibe.data.model.DownloadEntity
import com.freevibe.data.model.FavoriteEntity
import com.freevibe.data.model.FavoriteIdentity
import com.freevibe.data.model.SearchHistoryEntity
import com.freevibe.data.model.WallpaperCacheEntity
import com.freevibe.data.model.WallpaperCollectionEntity
import com.freevibe.data.model.WallpaperCollectionItemEntity
import com.freevibe.data.model.WallpaperHistoryEntity
import com.freevibe.data.model.LocalWallpaperEntity
import com.freevibe.data.model.LocalWallpaperFolderEntity
import com.freevibe.data.model.RotationExclusionEntity
import kotlinx.coroutines.flow.Flow

// -- Database --

/**
 * The schema version this build knows how to open.
 *
 * Duplicated as a literal in the `@Database` annotation below because an
 * annotation argument has to be a compile-time constant the Room processor can
 * see. `tools/room_schema_history_check.py` fails when the two disagree, so the
 * duplication cannot drift.
 *
 * Read by [DatabaseDowngradeGuard] to recognise a database written by a newer
 * Aura before Room tries to open it and throws.
 */
const val FREEVIBE_DATABASE_VERSION = 21

@Database(
    entities = [
        FavoriteEntity::class,
        DownloadEntity::class,
        SearchHistoryEntity::class,
        WallpaperCacheEntity::class,
        WallpaperHistoryEntity::class,
        WallpaperCollectionEntity::class,
        WallpaperCollectionItemEntity::class,
        LocalWallpaperFolderEntity::class,
        LocalWallpaperEntity::class,
        RotationExclusionEntity::class,
    ],
    version = 21,
    exportSchema = true,
)
abstract class FreeVibeDatabase : RoomDatabase() {
    abstract fun favoriteDao(): FavoriteDao
    abstract fun downloadDao(): DownloadDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun wallpaperCacheDao(): WallpaperCacheDao
    abstract fun wallpaperHistoryDao(): WallpaperHistoryDao
    abstract fun collectionDao(): CollectionDao
    abstract fun localWallpaperFolderDao(): LocalWallpaperFolderDao
    abstract fun localWallpaperDao(): LocalWallpaperDao
    abstract fun rotationExclusionDao(): RotationExclusionDao
}

@Dao
interface RotationExclusionDao {
    @Query("SELECT * FROM rotation_exclusions ORDER BY excludedAt DESC")
    fun observeAll(): Flow<List<RotationExclusionEntity>>

    @Query("SELECT * FROM rotation_exclusions ORDER BY excludedAt DESC")
    suspend fun getAll(): List<RotationExclusionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(exclusion: RotationExclusionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(exclusions: List<RotationExclusionEntity>)

    @Query("DELETE FROM rotation_exclusions WHERE stableId = :stableId")
    suspend fun deleteByStableId(stableId: String)

    @Query("DELETE FROM rotation_exclusions")
    suspend fun clearAll()
}

// -- Favorite DAO --

@Dao
interface FavoriteDao {

    @Query("SELECT * FROM favorites ORDER BY addedAt DESC")
    fun getAll(): Flow<List<FavoriteEntity>>

    @Query("SELECT * FROM favorites WHERE type = :type ORDER BY addedAt DESC")
    fun getByType(type: String): Flow<List<FavoriteEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorites WHERE id = :id AND source = :source AND type = :type)")
    fun isFavorite(id: String, source: String, type: String): Flow<Boolean>

    @Query("SELECT * FROM favorites WHERE id = :id AND source = :source AND type = :type LIMIT 1")
    suspend fun getByIdentity(id: String, source: String, type: String): FavoriteEntity?

    @Query("SELECT * FROM favorites WHERE id = :id AND type = :type ORDER BY addedAt DESC LIMIT 1")
    suspend fun getLatestByIdAndType(id: String, type: String): FavoriteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(favorite: FavoriteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    @Transaction
    suspend fun insertAll(favorites: List<FavoriteEntity>)

    @Delete
    suspend fun delete(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE id = :id AND source = :source AND type = :type")
    suspend fun deleteByIdentity(id: String, source: String, type: String)

    @Query("UPDATE favorites SET offlinePath = :path WHERE id = :id AND source = :source AND type = :type")
    suspend fun updateOfflinePath(id: String, source: String, type: String, path: String)

    @Query(
        "UPDATE favorites SET localMediaStatus = :status, localMediaReason = :reason " +
            "WHERE id = :id AND source = :source AND type = :type",
    )
    suspend fun updateLocalMediaStatus(
        id: String,
        source: String,
        type: String,
        status: String,
        reason: String?,
    )

    @Query(
        "UPDATE favorites SET " +
            "offlinePath = :newLocator, " +
            "fullUrl = CASE WHEN fullUrl = :oldLocator OR fullUrl = '' THEN :newLocator ELSE fullUrl END, " +
            "thumbnailUrl = CASE WHEN thumbnailUrl = :oldLocator OR thumbnailUrl = '' THEN :newLocator ELSE thumbnailUrl END, " +
            "localMediaStatus = 'AVAILABLE', localMediaReason = NULL, localMediaSha256 = :sha256, " +
            "fileSize = :sizeBytes, fileType = :mimeType, " +
            "width = CASE WHEN :width > 0 THEN :width ELSE width END, " +
            "height = CASE WHEN :height > 0 THEN :height ELSE height END, " +
            "duration = CASE WHEN :durationSeconds > 0 THEN :durationSeconds ELSE duration END " +
            "WHERE id = :id AND source = :source AND type = :type",
    )
    suspend fun relinkLocalMedia(
        id: String,
        source: String,
        type: String,
        oldLocator: String,
        newLocator: String,
        sha256: String,
        mimeType: String,
        sizeBytes: Long,
        width: Int,
        height: Int,
        durationSeconds: Double,
    )

    @Query("UPDATE favorites SET sourceAvailability = :availability, sourceAvailabilityReason = :reason WHERE id = :id AND source = :source AND type = :type")
    suspend fun updateSourceAvailability(
        id: String,
        source: String,
        type: String,
        availability: String,
        reason: String?,
    )

    @Query("SELECT id, source, type FROM favorites")
    fun allIdentities(): Flow<List<FavoriteIdentity>>

    @Query("SELECT COUNT(*) FROM favorites")
    fun count(): Flow<Int>

    /** Reference count for a managed local asset. See `GeneratedAssetReferenceIndex`. */
    @Query(
        "SELECT COUNT(*) FROM favorites WHERE fullUrl IN (:locators) " +
            "OR thumbnailUrl IN (:locators) OR offlinePath IN (:locators)"
    )
    suspend fun countReferencingLocators(locators: List<String>): Int
}

// -- Download DAO --

@Dao
interface DownloadDao {

    @Query("SELECT * FROM downloads ORDER BY downloadedAt DESC")
    fun getAll(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE type = :type ORDER BY downloadedAt DESC")
    fun getByType(type: String): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE localPath = :localPath ORDER BY downloadedAt DESC LIMIT 1")
    suspend fun getByLocalPath(localPath: String): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE type = :type AND (id = :legacyId OR id = :scopedId) ORDER BY downloadedAt DESC")
    suspend fun findMatching(type: String, legacyId: String, scopedId: String): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE downloads SET sourceAvailability = :availability, sourceAvailabilityReason = :reason WHERE id = :id")
    suspend fun updateSourceAvailability(id: String, availability: String, reason: String?)

    @Query("UPDATE downloads SET localPath = :path WHERE id = :id")
    suspend fun updateLocalPath(id: String, path: String)

    @Query(
        "UPDATE downloads SET localMediaStatus = :status, localMediaReason = :reason WHERE id = :id",
    )
    suspend fun updateLocalMediaStatus(id: String, status: String, reason: String?)

    @Query(
        "UPDATE downloads SET localPath = :newLocator, localMediaStatus = 'AVAILABLE', " +
            "localMediaReason = NULL WHERE localPath = :oldLocator",
    )
    suspend fun relinkLocatorReferences(oldLocator: String, newLocator: String)

    /** Reference count for a managed local asset. See `GeneratedAssetReferenceIndex`. */
    @Query("SELECT COUNT(*) FROM downloads WHERE localPath IN (:locators)")
    suspend fun countReferencingLocators(locators: List<String>): Int
}

// -- Search History DAO --

@Dao
interface SearchHistoryDao {

    @Query("SELECT * FROM search_history ORDER BY timestamp DESC")
    suspend fun getAll(): List<SearchHistoryEntity>

    @Query("SELECT * FROM search_history WHERE type = :type ORDER BY timestamp DESC LIMIT :limit")
    fun getRecent(type: String, limit: Int = 20): Flow<List<SearchHistoryEntity>>

    @Query("SELECT * FROM search_history WHERE type = :type AND query LIKE '%' || :prefix || '%' ORDER BY timestamp DESC LIMIT :limit")
    fun search(type: String, prefix: String, limit: Int = 10): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE query = :query AND type = :type")
    suspend fun delete(query: String, type: String)

    @Query("DELETE FROM search_history WHERE type = :type")
    suspend fun clearAll(type: String)

    @Query("SELECT COUNT(*) FROM search_history WHERE type = :type")
    suspend fun count(type: String): Int
}

// -- Wallpaper Cache DAO --

@Dao
interface WallpaperCacheDao {

    @Query("SELECT * FROM wallpaper_cache WHERE cacheKey = :cacheKey ORDER BY rowid ASC")
    suspend fun getByCacheKey(cacheKey: String): List<WallpaperCacheEntity>

    @Query("SELECT * FROM wallpaper_cache WHERE rowid IN (SELECT MAX(rowid) FROM wallpaper_cache WHERE id IN (:ids) GROUP BY id, source)")
    suspend fun getByIds(ids: List<String>): List<WallpaperCacheEntity>

    @Query("SELECT MAX(cachedAt) FROM wallpaper_cache WHERE cacheKey = :cacheKey")
    suspend fun getCacheTimestamp(cacheKey: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<WallpaperCacheEntity>)

    @Query("DELETE FROM wallpaper_cache WHERE cacheKey = :cacheKey")
    suspend fun evictByKey(cacheKey: String)

    @Query("DELETE FROM wallpaper_cache WHERE cachedAt < :threshold")
    suspend fun evictOlderThan(threshold: Long)

    @Query("DELETE FROM wallpaper_cache WHERE rowid NOT IN (SELECT rowid FROM wallpaper_cache ORDER BY cachedAt DESC LIMIT :maxEntries)")
    suspend fun pruneToMaxEntries(maxEntries: Int)

    @Query("DELETE FROM wallpaper_cache WHERE cacheKey = :cacheKey AND rowid NOT IN (SELECT rowid FROM wallpaper_cache WHERE cacheKey = :cacheKey ORDER BY cachedAt DESC LIMIT :maxEntries)")
    suspend fun pruneCacheKey(cacheKey: String, maxEntries: Int)

    @Query("DELETE FROM wallpaper_cache")
    suspend fun clearAll()

    @Query("SELECT COUNT(*) FROM wallpaper_cache")
    suspend fun countEntries(): Int

    /** Reference count for a managed local asset. See `GeneratedAssetReferenceIndex`. */
    @Query(
        "SELECT COUNT(*) FROM wallpaper_cache WHERE fullUrl IN (:locators) " +
            "OR thumbnailUrl IN (:locators)"
    )
    suspend fun countReferencingLocators(locators: List<String>): Int
}

// -- Wallpaper History DAO (#11) --

@Dao
interface WallpaperHistoryDao {

    @Query("SELECT * FROM wallpaper_history ORDER BY appliedAt DESC LIMIT :limit")
    fun getRecent(limit: Int = 50): Flow<List<WallpaperHistoryEntity>>

    @Query("SELECT * FROM wallpaper_history ORDER BY appliedAt DESC LIMIT :limit")
    suspend fun getRecentSnapshot(limit: Int): List<WallpaperHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entry: WallpaperHistoryEntity)

    @Query("DELETE FROM wallpaper_history WHERE historyId NOT IN (SELECT historyId FROM wallpaper_history ORDER BY appliedAt DESC LIMIT 100)")
    suspend fun pruneOld()

    @Query("DELETE FROM wallpaper_history")
    suspend fun clearAll()

    /** Reference count for a managed local asset. See `GeneratedAssetReferenceIndex`. */
    @Query(
        "SELECT COUNT(*) FROM wallpaper_history WHERE fullUrl IN (:locators) " +
            "OR thumbnailUrl IN (:locators)"
    )
    suspend fun countReferencingLocators(locators: List<String>): Int

    /** Wallpaper ids recorded in history, used to resolve day/night slot ids. */
    @Query("SELECT COUNT(*) FROM wallpaper_history WHERE wallpaperId = :wallpaperId")
    suspend fun countByWallpaperId(wallpaperId: String): Int

    @Query(
        "UPDATE wallpaper_history SET " +
            "fullUrl = CASE WHEN fullUrl = :oldLocator OR fullUrl = '' THEN :newLocator ELSE fullUrl END, " +
            "thumbnailUrl = CASE WHEN thumbnailUrl = :oldLocator OR thumbnailUrl = '' THEN :newLocator ELSE thumbnailUrl END " +
            "WHERE wallpaperId = :wallpaperId AND source = :source",
    )
    suspend fun relinkWallpaper(
        wallpaperId: String,
        source: String,
        oldLocator: String,
        newLocator: String,
    )
}

// -- Wallpaper Collections DAO --

@Dao
interface CollectionDao {

    @Query("SELECT * FROM wallpaper_collections ORDER BY createdAt DESC")
    fun getAllCollections(): Flow<List<WallpaperCollectionEntity>>

    @Query("SELECT * FROM wallpaper_collection_items WHERE collectionId = :collectionId ORDER BY addedAt DESC")
    fun getCollectionItems(collectionId: Long): Flow<List<WallpaperCollectionItemEntity>>

    @Query("SELECT COUNT(*) FROM wallpaper_collection_items WHERE collectionId = :collectionId")
    fun getItemCount(collectionId: Long): Flow<Int>

    @Query("SELECT thumbnailUrl FROM wallpaper_collection_items WHERE collectionId = :collectionId ORDER BY addedAt DESC LIMIT 4")
    fun getCoverThumbnails(collectionId: Long): Flow<List<String>>

    @Insert
    suspend fun createCollection(collection: WallpaperCollectionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addItem(item: WallpaperCollectionItemEntity)

    @Transaction
    suspend fun importCollection(
        collection: WallpaperCollectionEntity,
        items: List<WallpaperCollectionItemEntity>,
    ): Long {
        val collectionId = createCollection(collection)
        items.forEach { item ->
            addItem(item.copy(collectionId = collectionId))
        }
        return collectionId
    }

    @Query("DELETE FROM wallpaper_collection_items WHERE collectionId = :collectionId AND wallpaperId = :wallpaperId AND source = :source AND mediaType = :mediaType")
    suspend fun removeItem(collectionId: Long, wallpaperId: String, source: String, mediaType: String)

    @Query("DELETE FROM wallpaper_collections WHERE collectionId = :collectionId")
    suspend fun deleteCollection(collectionId: Long)

    @Query("DELETE FROM wallpaper_collection_items WHERE collectionId = :collectionId")
    suspend fun deleteCollectionItems(collectionId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM wallpaper_collection_items WHERE collectionId = :collectionId AND wallpaperId = :wallpaperId AND source = :source AND mediaType = :mediaType)")
    suspend fun isInCollection(collectionId: Long, wallpaperId: String, source: String, mediaType: String): Boolean

    /** Marks every copy of an item in every collection, so a removed picture reads as removed wherever it was saved. */
    @Query(
        "UPDATE wallpaper_collection_items SET sourceAvailability = :availability, sourceAvailabilityReason = :reason " +
            "WHERE wallpaperId = :wallpaperId AND source = :source AND mediaType = :mediaType",
    )
    suspend fun updateSourceAvailability(
        wallpaperId: String,
        source: String,
        mediaType: String,
        availability: String,
        reason: String,
    )

    @Query("UPDATE wallpaper_collections SET name = :name WHERE collectionId = :collectionId")
    suspend fun renameCollection(collectionId: Long, name: String)

    /** Reference count for a managed local asset. See `GeneratedAssetReferenceIndex`. */
    @Query(
        "SELECT COUNT(*) FROM wallpaper_collection_items WHERE fullUrl IN (:locators) " +
            "OR thumbnailUrl IN (:locators)"
    )
    suspend fun countReferencingLocators(locators: List<String>): Int

    @Query(
        "UPDATE wallpaper_collection_items SET " +
            "fullUrl = CASE WHEN fullUrl = :oldLocator OR fullUrl = '' THEN :newLocator ELSE fullUrl END, " +
            "thumbnailUrl = CASE WHEN thumbnailUrl = :oldLocator OR thumbnailUrl = '' THEN :newLocator ELSE thumbnailUrl END " +
            "WHERE wallpaperId = :wallpaperId AND source = :source",
    )
    suspend fun relinkWallpaper(
        wallpaperId: String,
        source: String,
        oldLocator: String,
        newLocator: String,
    )
}
