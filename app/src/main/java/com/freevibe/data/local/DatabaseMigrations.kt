package com.freevibe.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {

    // v1→2: Added wallpaper_cache + wallpaper_history tables
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallpaper_cache` (`id` TEXT NOT NULL, `source` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `fullUrl` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `category` TEXT NOT NULL DEFAULT '', `tags` TEXT NOT NULL DEFAULT '', `fileSize` INTEGER NOT NULL DEFAULT 0, `fileType` TEXT NOT NULL DEFAULT '', `uploaderName` TEXT NOT NULL DEFAULT '', `cacheKey` TEXT NOT NULL DEFAULT '', `cachedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallpaper_history` (`historyId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `wallpaperId` TEXT NOT NULL, `source` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `fullUrl` TEXT NOT NULL, `width` INTEGER NOT NULL DEFAULT 0, `height` INTEGER NOT NULL DEFAULT 0, `target` TEXT NOT NULL DEFAULT 'BOTH', `appliedAt` INTEGER NOT NULL DEFAULT 0)")
        }
    }

    // v2→3: Added ia_audio_cache table
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `ia_audio_cache` (`identifier` TEXT NOT NULL, `audioUrl` TEXT NOT NULL, `duration` REAL NOT NULL DEFAULT 0.0, `fileSize` INTEGER NOT NULL DEFAULT 0, `cachedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`identifier`))")
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallpaper_collections` (`collectionId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL DEFAULT 0)")
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallpaper_collection_items` (`collectionId` INTEGER NOT NULL, `wallpaperId` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `fullUrl` TEXT NOT NULL, `source` TEXT NOT NULL, `width` INTEGER NOT NULL DEFAULT 0, `height` INTEGER NOT NULL DEFAULT 0, `addedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`collectionId`, `wallpaperId`))")
        }
    }

    // v4→5: Composite PK for search_history (query+type) and wallpaper_cache (id+cacheKey)
    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `search_history_new` (`query` TEXT NOT NULL, `type` TEXT NOT NULL, `timestamp` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`query`, `type`))")
            db.execSQL("INSERT OR IGNORE INTO `search_history_new` SELECT `query`, `type`, `timestamp` FROM `search_history`")
            db.execSQL("DROP TABLE `search_history`")
            db.execSQL("ALTER TABLE `search_history_new` RENAME TO `search_history`")

            db.execSQL("CREATE TABLE IF NOT EXISTS `wallpaper_cache_new` (`id` TEXT NOT NULL, `source` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `fullUrl` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `category` TEXT NOT NULL DEFAULT '', `tags` TEXT NOT NULL DEFAULT '', `fileSize` INTEGER NOT NULL DEFAULT 0, `fileType` TEXT NOT NULL DEFAULT '', `uploaderName` TEXT NOT NULL DEFAULT '', `cacheKey` TEXT NOT NULL DEFAULT '', `cachedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`, `cacheKey`))")
            db.execSQL("INSERT OR IGNORE INTO `wallpaper_cache_new` SELECT `id`, `source`, `thumbnailUrl`, `fullUrl`, `width`, `height`, `category`, `tags`, `fileSize`, `fileType`, `uploaderName`, `cacheKey`, `cachedAt` FROM `wallpaper_cache`")
            db.execSQL("DROP TABLE `wallpaper_cache`")
            db.execSQL("ALTER TABLE `wallpaper_cache_new` RENAME TO `wallpaper_cache`")
        }
    }

    // v5→6: Add ForeignKey + index on wallpaper_collection_items.collectionId
    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS `wallpaper_collection_items_new` (`collectionId` INTEGER NOT NULL, `wallpaperId` TEXT NOT NULL, `thumbnailUrl` TEXT NOT NULL, `fullUrl` TEXT NOT NULL, `source` TEXT NOT NULL, `width` INTEGER NOT NULL DEFAULT 0, `height` INTEGER NOT NULL DEFAULT 0, `addedAt` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`collectionId`, `wallpaperId`), FOREIGN KEY(`collectionId`) REFERENCES `wallpaper_collections`(`collectionId`) ON DELETE CASCADE)")
            db.execSQL("INSERT OR IGNORE INTO `wallpaper_collection_items_new` SELECT `collectionId`, `wallpaperId`, `thumbnailUrl`, `fullUrl`, `source`, `width`, `height`, `addedAt` FROM `wallpaper_collection_items`")
            db.execSQL("DROP TABLE `wallpaper_collection_items`")
            db.execSQL("ALTER TABLE `wallpaper_collection_items_new` RENAME TO `wallpaper_collection_items`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallpaper_collection_items_collectionId` ON `wallpaper_collection_items` (`collectionId`)")
        }
    }

    // v6→7: Drop ia_audio_cache table (Internet Archive removed)
    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("DROP TABLE IF EXISTS `ia_audio_cache`")
        }
    }

    // v7→8: Add metadata columns to favorites table
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `tags` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `colors` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `category` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `uploaderName` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `sourcePageUrl` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `fileSize` INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `fileType` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `views` INTEGER DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `favoritesCount` INTEGER DEFAULT NULL")
        }
    }

    // v8→9: Add colors, sourcePageUrl, views, favorites columns to wallpaper_cache
    val MIGRATION_8_9 = object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `wallpaper_cache` ADD COLUMN `colors` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `wallpaper_cache` ADD COLUMN `sourcePageUrl` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `wallpaper_cache` ADD COLUMN `views` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `wallpaper_cache` ADD COLUMN `favorites` INTEGER NOT NULL DEFAULT 0")
        }
    }

    // v9→10: Add missing indices on favorites.type, downloads.type, wallpaper_cache.cacheKey
    val MIGRATION_9_10 = object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_type` ON `favorites` (`type`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_type` ON `downloads` (`type`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallpaper_cache_cacheKey` ON `wallpaper_cache` (`cacheKey`)")
        }
    }

    // v10→11: Add performance indexes on addedAt, downloadedAt, appliedAt
    val MIGRATION_10_11 = object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_addedAt` ON `favorites` (`addedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_type_addedAt` ON `favorites` (`type`, `addedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_downloads_downloadedAt` ON `downloads` (`downloadedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallpaper_history_appliedAt` ON `wallpaper_history` (`appliedAt`)")
        }
    }

    // v11→12: Composite favorites identity (id + source + type)
    val MIGRATION_11_12 = object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `favorites_new` (" +
                    "`id` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`type` TEXT NOT NULL, " +
                    "`thumbnailUrl` TEXT NOT NULL, " +
                    "`fullUrl` TEXT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`width` INTEGER NOT NULL, " +
                    "`height` INTEGER NOT NULL, " +
                    "`duration` REAL NOT NULL, " +
                    "`addedAt` INTEGER NOT NULL, " +
                    "`offlinePath` TEXT NOT NULL, " +
                    "`tags` TEXT, " +
                    "`colors` TEXT, " +
                    "`category` TEXT, " +
                    "`uploaderName` TEXT, " +
                    "`sourcePageUrl` TEXT, " +
                    "`fileSize` INTEGER, " +
                    "`fileType` TEXT, " +
                    "`views` INTEGER, " +
                    "`favoritesCount` INTEGER, " +
                    "PRIMARY KEY(`id`, `source`, `type`))"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO `favorites_new` " +
                    "SELECT `id`, `source`, `type`, `thumbnailUrl`, `fullUrl`, `name`, `width`, `height`, `duration`, `addedAt`, `offlinePath`, `tags`, `colors`, `category`, `uploaderName`, `sourcePageUrl`, `fileSize`, `fileType`, `views`, `favoritesCount` " +
                    "FROM `favorites`"
            )
            db.execSQL("DROP TABLE `favorites`")
            db.execSQL("ALTER TABLE `favorites_new` RENAME TO `favorites`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_type` ON `favorites` (`type`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_addedAt` ON `favorites` (`addedAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_type_addedAt` ON `favorites` (`type`, `addedAt`)")
        }
    }

    // v12→13: Collections become source-aware so duplicate ids from different providers can coexist
    val MIGRATION_12_13 = object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `wallpaper_collection_items_new` (" +
                    "`collectionId` INTEGER NOT NULL, " +
                    "`wallpaperId` TEXT NOT NULL, " +
                    "`thumbnailUrl` TEXT NOT NULL, " +
                    "`fullUrl` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`width` INTEGER NOT NULL DEFAULT 0, " +
                    "`height` INTEGER NOT NULL DEFAULT 0, " +
                    "`addedAt` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`collectionId`, `wallpaperId`, `source`), " +
                    "FOREIGN KEY(`collectionId`) REFERENCES `wallpaper_collections`(`collectionId`) ON DELETE CASCADE)"
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `wallpaper_collection_items_new` " +
                    "SELECT `collectionId`, `wallpaperId`, `thumbnailUrl`, `fullUrl`, `source`, `width`, `height`, `addedAt` " +
                    "FROM `wallpaper_collection_items`"
            )
            db.execSQL("DROP TABLE `wallpaper_collection_items`")
            db.execSQL("ALTER TABLE `wallpaper_collection_items_new` RENAME TO `wallpaper_collection_items`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallpaper_collection_items_collectionId` ON `wallpaper_collection_items` (`collectionId`)")
        }
    }

    // v13→14: wallpaper_cache becomes source-aware so mixed-source discover results can cache duplicate raw ids safely
    val MIGRATION_13_14 = object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `wallpaper_cache_new` (" +
                    "`id` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`thumbnailUrl` TEXT NOT NULL, " +
                    "`fullUrl` TEXT NOT NULL, " +
                    "`width` INTEGER NOT NULL, " +
                    "`height` INTEGER NOT NULL, " +
                    "`category` TEXT NOT NULL DEFAULT '', " +
                    "`tags` TEXT NOT NULL DEFAULT '', " +
                    "`fileSize` INTEGER NOT NULL DEFAULT 0, " +
                    "`fileType` TEXT NOT NULL DEFAULT '', " +
                    "`uploaderName` TEXT NOT NULL DEFAULT '', " +
                    "`colors` TEXT NOT NULL DEFAULT '', " +
                    "`sourcePageUrl` TEXT NOT NULL DEFAULT '', " +
                    "`views` INTEGER NOT NULL DEFAULT 0, " +
                    "`favorites` INTEGER NOT NULL DEFAULT 0, " +
                    "`cacheKey` TEXT NOT NULL DEFAULT '', " +
                    "`cachedAt` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`, `source`, `cacheKey`))"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO `wallpaper_cache_new` " +
                    "SELECT `id`, `source`, `thumbnailUrl`, `fullUrl`, `width`, `height`, `category`, `tags`, `fileSize`, `fileType`, `uploaderName`, `colors`, `sourcePageUrl`, `views`, `favorites`, `cacheKey`, `cachedAt` " +
                    "FROM `wallpaper_cache`"
            )
            db.execSQL("DROP TABLE `wallpaper_cache`")
            db.execSQL("ALTER TABLE `wallpaper_cache_new` RENAME TO `wallpaper_cache`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallpaper_cache_cacheKey` ON `wallpaper_cache` (`cacheKey`)")
        }
    }

    // v14->15: Persist source availability for saved local copies whose remote provider item disappears
    val MIGRATION_14_15 = object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `sourceAvailability` TEXT NOT NULL DEFAULT 'AVAILABLE'")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `sourceAvailabilityReason` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `sourceAvailability` TEXT NOT NULL DEFAULT 'AVAILABLE'")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `sourceAvailabilityReason` TEXT DEFAULT NULL")
        }
    }

    // v15->16: Preserve sound license metadata through favorites restore/export paths.
    val MIGRATION_15_16 = object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `license` TEXT DEFAULT NULL")
        }
    }

    // v16→17: Add the indexed multi-folder local wallpaper catalog.
    val MIGRATION_16_17 = object : Migration(16, 17) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `local_wallpaper_folders` (" +
                    "`folderUri` TEXT NOT NULL, " +
                    "`displayName` TEXT NOT NULL, " +
                    "`target` TEXT NOT NULL DEFAULT 'BOTH', " +
                    "`addedAt` INTEGER NOT NULL, " +
                    "`lastScannedAt` INTEGER NOT NULL DEFAULT 0, " +
                    "`scanStatus` TEXT NOT NULL DEFAULT 'NEVER_SCANNED', " +
                    "`lastError` TEXT NOT NULL DEFAULT '', " +
                    "`itemCount` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`folderUri`))",
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `local_wallpapers` (" +
                    "`documentUri` TEXT NOT NULL, " +
                    "`folderUri` TEXT NOT NULL, " +
                    "`documentId` TEXT NOT NULL, " +
                    "`displayName` TEXT NOT NULL, " +
                    "`mimeType` TEXT NOT NULL, " +
                    "`sizeBytes` INTEGER NOT NULL, " +
                    "`modifiedAt` INTEGER NOT NULL, " +
                    "`contentHash` TEXT NOT NULL DEFAULT '', " +
                    "`tags` TEXT NOT NULL DEFAULT '', " +
                    "`lastSeenScanToken` TEXT NOT NULL DEFAULT '', " +
                    "`addedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`documentUri`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_wallpapers_folderUri` ON `local_wallpapers` (`folderUri`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_wallpapers_contentHash` ON `local_wallpapers` (`contentHash`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_wallpapers_displayName` ON `local_wallpapers` (`displayName`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_wallpapers_folderUri_lastSeenScanToken` ON `local_wallpapers` (`folderUri`, `lastSeenScanToken`)")
        }
    }

    // v17->18: Keep rotation exclusions separate from feed Hide state.
    val MIGRATION_17_18 = object : Migration(17, 18) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `rotation_exclusions` (" +
                    "`stableId` TEXT NOT NULL, " +
                    "`mediaType` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`contentId` TEXT NOT NULL, " +
                    "`contentHash` TEXT NOT NULL DEFAULT '', " +
                    "`title` TEXT NOT NULL DEFAULT '', " +
                    "`thumbnailUrl` TEXT NOT NULL DEFAULT '', " +
                    "`locatorDigest` TEXT NOT NULL DEFAULT '', " +
                    "`excludedAt` INTEGER NOT NULL, " +
                    "PRIMARY KEY(`stableId`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_rotation_exclusions_mediaType` ON `rotation_exclusions` (`mediaType`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_rotation_exclusions_source` ON `rotation_exclusions` (`source`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_rotation_exclusions_contentHash` ON `rotation_exclusions` (`contentHash`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_rotation_exclusions_excludedAt` ON `rotation_exclusions` (`excludedAt`)")
        }
    }

    // v18->19: Keep untouched saved media separate from device-optimized apply copies.
    val MIGRATION_18_19 = object : Migration(18, 19) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `provenanceUrl` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalSha256` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalMimeType` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalCodec` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalWidth` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalHeight` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalDurationMs` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalSizeBytes` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `originalHdr` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedPath` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedSha256` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedMimeType` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedCodec` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedWidth` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedHeight` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedDurationMs` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedSizeBytes` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedHdr` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizationKey` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizationReason` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `optimizedAt` INTEGER NOT NULL DEFAULT 0")
        }
    }

    // v19->20: Preserve broken local locators and make them safely relinkable.
    val MIGRATION_19_20 = object : Migration(19, 20) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `localMediaStatus` TEXT NOT NULL DEFAULT 'AVAILABLE'")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `localMediaReason` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `favorites` ADD COLUMN `localMediaSha256` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `localMediaStatus` TEXT NOT NULL DEFAULT 'AVAILABLE'")
            db.execSQL("ALTER TABLE `downloads` ADD COLUMN `localMediaReason` TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE `local_wallpapers` ADD COLUMN `stableId` TEXT NOT NULL DEFAULT ''")
            db.execSQL("UPDATE `local_wallpapers` SET `stableId` = `documentUri` WHERE `stableId` = ''")
            db.execSQL("ALTER TABLE `local_wallpapers` ADD COLUMN `width` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `local_wallpapers` ADD COLUMN `height` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE `local_wallpapers` ADD COLUMN `localMediaStatus` TEXT NOT NULL DEFAULT 'AVAILABLE'")
            db.execSQL("ALTER TABLE `local_wallpapers` ADD COLUMN `localMediaReason` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `local_wallpapers` ADD COLUMN `isStandalone` INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_local_wallpapers_stableId` ON `local_wallpapers` (`stableId`)")
        }
    }

    // v20→21: Keep an item's license and credit wherever it's stored, and let videos join collections.
    // The media type joins the collection key, so that table is rebuilt.
    val MIGRATION_20_21 = object : Migration(20, 21) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `wallpaper_cache` ADD COLUMN `license` TEXT NOT NULL DEFAULT ''")
            // These are no longer sources. Their feed pages go; favorites, collections and history stay.
            db.execSQL("DELETE FROM `wallpaper_cache` WHERE `source` IN ('REDDIT', 'PEXELS', 'PIXABAY')")
            db.execSQL("ALTER TABLE `wallpaper_history` ADD COLUMN `uploaderName` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `wallpaper_history` ADD COLUMN `sourcePageUrl` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `wallpaper_history` ADD COLUMN `license` TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE `wallpaper_history` ADD COLUMN `darkenPercent` INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `wallpaper_collection_items_new` (" +
                    "`collectionId` INTEGER NOT NULL, " +
                    "`wallpaperId` TEXT NOT NULL, " +
                    "`thumbnailUrl` TEXT NOT NULL, " +
                    "`fullUrl` TEXT NOT NULL, " +
                    "`source` TEXT NOT NULL, " +
                    "`width` INTEGER NOT NULL, " +
                    "`height` INTEGER NOT NULL, " +
                    "`addedAt` INTEGER NOT NULL, " +
                    "`mediaType` TEXT NOT NULL, " +
                    "`title` TEXT NOT NULL, " +
                    "`durationSeconds` INTEGER NOT NULL, " +
                    "`fileType` TEXT NOT NULL, " +
                    "`uploaderName` TEXT NOT NULL, " +
                    "`sourcePageUrl` TEXT NOT NULL, " +
                    "`license` TEXT NOT NULL, " +
                    "`sourceAvailability` TEXT NOT NULL, " +
                    "`sourceAvailabilityReason` TEXT NOT NULL, " +
                    "PRIMARY KEY(`collectionId`, `wallpaperId`, `source`, `mediaType`), " +
                    "FOREIGN KEY(`collectionId`) REFERENCES `wallpaper_collections`(`collectionId`) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)"
            )
            // A picture that's also a favorite still has its credit and license there; the rest start blank.
            db.execSQL(
                "INSERT OR IGNORE INTO `wallpaper_collection_items_new` " +
                    "SELECT i.`collectionId`, i.`wallpaperId`, i.`thumbnailUrl`, i.`fullUrl`, i.`source`, i.`width`, " +
                    "i.`height`, i.`addedAt`, 'WALLPAPER', COALESCE(f.`category`, ''), 0, COALESCE(f.`fileType`, ''), " +
                    "COALESCE(f.`uploaderName`, ''), COALESCE(f.`sourcePageUrl`, ''), COALESCE(f.`license`, ''), " +
                    "COALESCE(f.`sourceAvailability`, 'AVAILABLE'), COALESCE(f.`sourceAvailabilityReason`, '') " +
                    "FROM `wallpaper_collection_items` AS i LEFT JOIN `favorites` AS f " +
                    "ON f.`id` = i.`wallpaperId` AND f.`source` = i.`source` AND f.`type` = 'WALLPAPER'"
            )
            db.execSQL("DROP TABLE `wallpaper_collection_items`")
            db.execSQL("ALTER TABLE `wallpaper_collection_items_new` RENAME TO `wallpaper_collection_items`")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_wallpaper_collection_items_collectionId` ON `wallpaper_collection_items` (`collectionId`)")
            db.execSQL(
                "UPDATE `wallpaper_history` SET " +
                    "`uploaderName` = COALESCE((SELECT f.`uploaderName` FROM `favorites` AS f WHERE f.`id` = `wallpaperId` " +
                    "AND f.`source` = `wallpaper_history`.`source` AND f.`type` = 'WALLPAPER'), ''), " +
                    "`sourcePageUrl` = COALESCE((SELECT f.`sourcePageUrl` FROM `favorites` AS f WHERE f.`id` = `wallpaperId` " +
                    "AND f.`source` = `wallpaper_history`.`source` AND f.`type` = 'WALLPAPER'), ''), " +
                    "`license` = COALESCE((SELECT f.`license` FROM `favorites` AS f WHERE f.`id` = `wallpaperId` " +
                    "AND f.`source` = `wallpaper_history`.`source` AND f.`type` = 'WALLPAPER'), '')"
            )
        }
    }

    val ALL_MIGRATIONS = arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15,
        MIGRATION_15_16,
        MIGRATION_16_17,
        MIGRATION_17_18,
        MIGRATION_18_19,
        MIGRATION_19_20,
        MIGRATION_20_21,
    )
}
