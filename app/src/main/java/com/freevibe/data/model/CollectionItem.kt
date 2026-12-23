package com.freevibe.data.model

import com.freevibe.ui.screens.videowallpapers.VideoWallpaperItem

fun WallpaperCollectionItemEntity.isVideo(): Boolean = mediaType.equals(MEDIA_TYPE_VIDEO, ignoreCase = true)

fun WallpaperCollectionItemEntity.isSourceUnavailable(): Boolean = isSourceUnavailable(sourceAvailability)

fun Wallpaper.toCollectionItem(collectionId: Long) = WallpaperCollectionItemEntity(
    collectionId = collectionId,
    wallpaperId = id,
    thumbnailUrl = thumbnailUrl,
    fullUrl = webUrl,
    source = source.name,
    width = width,
    height = height,
    title = category,
    fileType = fileType,
    uploaderName = uploaderName,
    sourcePageUrl = sourcePageUrl,
    license = license,
    sourceAvailability = normalizeSourceAvailability(sourceAvailability),
    sourceAvailabilityReason = sourceAvailabilityReason,
)

/** The picture a collection row stands for, with the credit and license its action limits depend on. */
fun WallpaperCollectionItemEntity.toWallpaper() = Wallpaper(
    id = wallpaperId,
    source = try { ContentSource.valueOf(source) } catch (_: Exception) { ContentSource.WALLHAVEN },
    thumbnailUrl = thumbnailUrl,
    fullUrl = fullUrl,
    width = width,
    height = height,
    category = title,
    fileType = fileType,
    uploaderName = uploaderName,
    sourcePageUrl = sourcePageUrl,
    license = license,
    sourceAvailability = normalizeSourceAvailability(sourceAvailability),
    sourceAvailabilityReason = sourceAvailabilityReason,
)

/** The picture a history row stands for, with the credit and license it was applied under. */
fun WallpaperHistoryEntity.toWallpaper() = Wallpaper(
    id = wallpaperId,
    source = try { ContentSource.valueOf(source) } catch (_: Exception) { ContentSource.WALLHAVEN },
    thumbnailUrl = thumbnailUrl,
    fullUrl = fullUrl,
    width = width,
    height = height,
    uploaderName = uploaderName,
    sourcePageUrl = sourcePageUrl,
    license = license,
)

/** A saved video as a collection row. Both keep the same lasting address, so either one can be opened later. */
fun FavoriteEntity.toVideoCollectionItem(collectionId: Long) = WallpaperCollectionItemEntity(
    collectionId = collectionId,
    wallpaperId = id,
    thumbnailUrl = thumbnailUrl,
    fullUrl = fullUrl,
    source = source,
    width = width,
    height = height,
    mediaType = MEDIA_TYPE_VIDEO,
    title = name,
    durationSeconds = duration.toLong().coerceAtLeast(0L),
    fileType = fileType.orEmpty(),
    uploaderName = uploaderName.orEmpty(),
    sourcePageUrl = sourcePageUrl.orEmpty(),
    license = license.orEmpty(),
    sourceAvailability = normalizeSourceAvailability(sourceAvailability),
    sourceAvailabilityReason = sourceAvailabilityReason.orEmpty(),
)

/** The favorite this row would be, so a collected video opens, applies and is checked by the favorites rules. */
fun WallpaperCollectionItemEntity.toVideoFavorite(): FavoriteEntity? = if (!isVideo()) null else FavoriteEntity(
    id = wallpaperId,
    source = source,
    type = MEDIA_TYPE_VIDEO,
    thumbnailUrl = thumbnailUrl,
    fullUrl = fullUrl,
    name = title,
    width = width,
    height = height,
    duration = durationSeconds.toDouble(),
    addedAt = addedAt,
    fileType = fileType.takeIf { it.isNotBlank() },
    uploaderName = uploaderName.takeIf { it.isNotBlank() },
    sourcePageUrl = sourcePageUrl.takeIf { it.isNotBlank() },
    license = license.takeIf { it.isNotBlank() },
    sourceAvailability = sourceAvailability,
    sourceAvailabilityReason = sourceAvailabilityReason.takeIf { it.isNotBlank() },
)

/** The feed item a collected video stands for, or null when the row can't name a playable one. */
fun WallpaperCollectionItemEntity.toVideoWallpaperItem(): VideoWallpaperItem? = toVideoFavorite()?.toVideoWallpaperItem()
