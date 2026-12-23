package com.freevibe.ui.navigation

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import com.freevibe.R
import com.freevibe.data.model.Sound
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.repository.HiddenItemKind

sealed class Screen(
    val route: String,
    @StringRes val titleRes: Int,
    val icon: ImageVector,
    val selectedIcon: ImageVector,
    val destinationPattern: String = route,
) {
    fun matchesDestination(destinationRoute: String?): Boolean =
        destinationRoute == route || destinationRoute == destinationPattern

    // ── Bottom nav tabs ───────────────────────────────────────────
    data object Wallpapers : Screen(
        route = "wallpapers",
        titleRes = R.string.nav_wallpapers,
        icon = Icons.Outlined.Wallpaper,
        selectedIcon = Icons.Filled.Wallpaper,
        destinationPattern = "wallpapers?query={query}&color={color}&similarId={similarId}&similarSource={similarSource}&similarFullUrl={similarFullUrl}&request={request}",
    ) {
        fun createRoute(
            query: String? = null,
            color: String? = null,
            similarId: String? = null,
            similarSource: String? = null,
            similarFullUrl: String? = null,
        ): String {
            val params = buildList {
                query?.takeIf { it.isNotBlank() }?.let { add("query=${Uri.encode(it)}") }
                color?.takeIf { it.isNotBlank() }?.let { add("color=${Uri.encode(it)}") }
                similarId?.takeIf { it.isNotBlank() }?.let { add("similarId=${Uri.encode(it)}") }
                similarSource?.takeIf { it.isNotBlank() }?.let { add("similarSource=${Uri.encode(it)}") }
                similarFullUrl?.takeIf { it.isNotBlank() }?.let { add("similarFullUrl=${Uri.encode(it)}") }
                // Tells a second tap from the screen coming back: both arrive with the same filters.
                if (isNotEmpty()) add("request=${System.nanoTime()}")
            }
            return if (params.isEmpty()) route else "$route?${params.joinToString("&")}"
        }

        fun createSimilarRoute(wallpaper: Wallpaper): String =
            createRoute(
                similarId = wallpaper.id,
                similarSource = wallpaper.source.name,
                similarFullUrl = wallpaper.fullUrl,
            )
    }
    data object VideoWallpapers : Screen(
        route = "video_wallpapers",
        titleRes = R.string.nav_videos,
        icon = Icons.Outlined.VideoLibrary,
        selectedIcon = Icons.Filled.VideoLibrary,
        destinationPattern = "video_wallpapers?query={query}",
    ) {
        fun createRoute(query: String? = null): String {
            return if (query.isNullOrBlank()) route else "$route?query=${Uri.encode(query)}"
        }
    }
    data object Sounds : Screen(
        route = "sounds",
        titleRes = R.string.nav_sounds,
        icon = Icons.Outlined.MusicNote,
        selectedIcon = Icons.Filled.MusicNote,
        destinationPattern = "sounds?query={query}",
    ) {
        fun createRoute(query: String? = null): String {
            return if (query.isNullOrBlank()) route
            else "$route?query=${Uri.encode(query)}"
        }
    }
    data object Favorites : Screen(
        route = "favorites",
        titleRes = R.string.nav_favorites,
        icon = Icons.Outlined.FavoriteBorder,
        selectedIcon = Icons.Filled.Favorite,
    )
    data object Library : Screen(
        route = "library",
        titleRes = R.string.nav_library,
        icon = Icons.Outlined.Folder,
        selectedIcon = Icons.Filled.Folder,
    )
    data object UniversalSearch : Screen(
        route = "global_search",
        titleRes = R.string.nav_global_search,
        icon = Icons.Outlined.Search,
        selectedIcon = Icons.Filled.Search,
        destinationPattern = "global_search?query={query}",
    ) {
        fun createRoute(query: String? = null): String {
            return if (query.isNullOrBlank()) route else "$route?query=${Uri.encode(query)}"
        }
    }
    data object Settings : Screen(
        route = "settings",
        titleRes = R.string.nav_settings,
        icon = Icons.Outlined.Settings,
        selectedIcon = Icons.Filled.Settings,
        destinationPattern = "settings?section={section}",
    ) {
        const val BACKUP_SECTION = "backup"

        fun createRoute(section: String? = null): String =
            if (section == BACKUP_SECTION) "$route?section=$section" else route
    }
    data object CreatorProfile : Screen(
        route = "creator_profile",
        titleRes = R.string.nav_creator_profile,
        icon = Icons.Outlined.Person,
        selectedIcon = Icons.Filled.Person,
    )
    data object CommunityReports : Screen(
        route = "community_reports",
        titleRes = R.string.nav_community_reports,
        icon = Icons.Outlined.Report,
        selectedIcon = Icons.Filled.Report,
    )

    // ── Wallpaper detail + editor ─────────────────────────────────
    data object WallpaperDetail : Screen(
        route = "wallpaper/{id}",
        titleRes = R.string.nav_preview,
        icon = Icons.Filled.Wallpaper,
        selectedIcon = Icons.Filled.Wallpaper,
        destinationPattern = "wallpaper/{id}?source={source}&thumbnailUrl={thumbnailUrl}&fullUrl={fullUrl}&width={width}&height={height}",
    ) {
        fun createRoute(id: String) = "wallpaper/${Uri.encode(id)}"

        fun createRoute(wallpaper: Wallpaper): String {
            val queryParams = buildList {
                add("source=${Uri.encode(wallpaper.source.name)}")
                add("thumbnailUrl=${Uri.encode(wallpaper.thumbnailUrl)}")
                add("fullUrl=${Uri.encode(wallpaper.fullUrl)}")
                add("width=${wallpaper.width}")
                add("height=${wallpaper.height}")
            }.joinToString("&")
            return "${createRoute(wallpaper.id)}?$queryParams"
        }
    }
    data object WallpaperEditor : Screen(
        route = "wallpaper_editor/{id}",
        titleRes = R.string.nav_edit,
        icon = Icons.Filled.Edit,
        selectedIcon = Icons.Filled.Edit,
        destinationPattern = "wallpaper_editor/{id}?source={source}&thumbnailUrl={thumbnailUrl}&fullUrl={fullUrl}&width={width}&height={height}",
    ) {
        fun createRoute(id: String) = "wallpaper_editor/${Uri.encode(id)}"

        fun createRoute(wallpaper: Wallpaper): String {
            val queryParams = buildList {
                add("source=${Uri.encode(wallpaper.source.name)}")
                add("thumbnailUrl=${Uri.encode(wallpaper.thumbnailUrl)}")
                add("fullUrl=${Uri.encode(wallpaper.fullUrl)}")
                add("width=${wallpaper.width}")
                add("height=${wallpaper.height}")
            }.joinToString("&")
            return "${createRoute(wallpaper.id)}?$queryParams"
        }
    }

    // ── Sound detail + editor ─────────────────────────────────────
    data object SoundDetail : Screen(
        route = "sound/{id}",
        titleRes = R.string.nav_sound,
        icon = Icons.Filled.MusicNote,
        selectedIcon = Icons.Filled.MusicNote,
        destinationPattern = "sound/{id}?source={source}&name={name}&previewUrl={previewUrl}&downloadUrl={downloadUrl}",
    ) {
        fun createRoute(id: String) = "sound/${Uri.encode(id)}"

        fun createRoute(sound: Sound): String {
            val queryParams = buildList {
                add("source=${Uri.encode(sound.source.name)}")
                add("name=${Uri.encode(sound.name)}")
                add("previewUrl=${Uri.encode(sound.previewUrl)}")
                add("downloadUrl=${Uri.encode(sound.downloadUrl)}")
            }.joinToString("&")
            return "${createRoute(sound.id)}?$queryParams"
        }
    }
    data object SoundEditor : Screen(
        route = "sound_editor?soundId={soundId}",
        titleRes = R.string.nav_edit_sound,
        icon = Icons.Filled.ContentCut,
        selectedIcon = Icons.Filled.ContentCut,
        destinationPattern = "sound_editor?soundId={soundId}&source={source}&name={name}&previewUrl={previewUrl}&downloadUrl={downloadUrl}&localUri={localUri}&editConfirmed={editConfirmed}",
    ) {
        fun createRoute(soundId: String? = null) =
            soundId?.let { "sound_editor?soundId=${Uri.encode(it)}" } ?: "sound_editor"

        fun createLocalRoute(uri: Uri): String =
            "sound_editor?localUri=${Uri.encode(uri.toString())}"

        fun createRoute(sound: Sound, editConfirmed: Boolean = false): String {
            val queryParams = buildList {
                add("soundId=${Uri.encode(sound.id)}")
                add("source=${Uri.encode(sound.source.name)}")
                add("name=${Uri.encode(sound.name)}")
                add("previewUrl=${Uri.encode(sound.previewUrl)}")
                add("downloadUrl=${Uri.encode(sound.downloadUrl)}")
                add("editConfirmed=$editConfirmed")
            }.joinToString("&")
            return "sound_editor?$queryParams"
        }
    }

    // ── Preview (mock lock + home screen over the wallpaper) ────
    data object WallpaperPreview : Screen(
        route = "wallpaper_preview/{id}",
        titleRes = R.string.nav_preview,
        icon = Icons.Filled.Visibility,
        selectedIcon = Icons.Filled.Visibility,
        destinationPattern = "wallpaper_preview/{id}?source={source}&thumbnailUrl={thumbnailUrl}&fullUrl={fullUrl}&width={width}&height={height}",
    ) {
        fun createRoute(id: String) = "wallpaper_preview/${Uri.encode(id)}"

        fun createRoute(wallpaper: Wallpaper): String {
            val queryParams = buildList {
                add("source=${Uri.encode(wallpaper.source.name)}")
                add("thumbnailUrl=${Uri.encode(wallpaper.thumbnailUrl)}")
                add("fullUrl=${Uri.encode(wallpaper.fullUrl)}")
                add("width=${wallpaper.width}")
                add("height=${wallpaper.height}")
            }.joinToString("&")
            return "${createRoute(wallpaper.id)}?$queryParams"
        }
    }

    // ── Crop/Position ─────────────────────────────────────────────
    data object WallpaperCrop : Screen(
        route = "wallpaper_crop/{id}",
        titleRes = R.string.nav_crop,
        icon = Icons.Filled.Crop,
        selectedIcon = Icons.Filled.Crop,
        destinationPattern = "wallpaper_crop/{id}?source={source}&thumbnailUrl={thumbnailUrl}&fullUrl={fullUrl}&width={width}&height={height}",
    ) {
        fun createRoute(id: String) = "wallpaper_crop/${Uri.encode(id)}"

        fun createRoute(wallpaper: Wallpaper): String {
            val queryParams = buildList {
                add("source=${Uri.encode(wallpaper.source.name)}")
                add("thumbnailUrl=${Uri.encode(wallpaper.thumbnailUrl)}")
                add("fullUrl=${Uri.encode(wallpaper.fullUrl)}")
                add("width=${wallpaper.width}")
                add("height=${wallpaper.height}")
            }.joinToString("&")
            return "${createRoute(wallpaper.id)}?$queryParams"
        }
    }

    // ── Contact Ringtone Picker ───────────────────────────────────
    data object ContactPicker : Screen(
        route = "contact_picker/{soundId}",
        titleRes = R.string.nav_pick_contact,
        icon = Icons.Filled.Contacts,
        selectedIcon = Icons.Filled.Contacts,
        destinationPattern = "contact_picker/{soundId}?source={source}&name={name}&previewUrl={previewUrl}&downloadUrl={downloadUrl}",
    ) {
        fun createRoute(soundId: String) = "contact_picker/${Uri.encode(soundId)}"

        fun createRoute(sound: Sound): String {
            val queryParams = buildList {
                add("source=${Uri.encode(sound.source.name)}")
                add("name=${Uri.encode(sound.name)}")
                add("previewUrl=${Uri.encode(sound.previewUrl)}")
                add("downloadUrl=${Uri.encode(sound.downloadUrl)}")
            }.joinToString("&")
            return "${createRoute(sound.id)}?$queryParams"
        }
    }

    // ── Onboarding ────────────────────────────────────────────────
    data object Onboarding : Screen(
        route = "onboarding",
        titleRes = R.string.nav_setup,
        icon = Icons.Filled.PlayArrow,
        selectedIcon = Icons.Filled.PlayArrow,
    )

    // ── Downloads ─────────────────────────────────────────────────
    data object Downloads : Screen(
        route = "downloads",
        titleRes = R.string.nav_downloads,
        icon = Icons.Filled.Download,
        selectedIcon = Icons.Filled.Download,
        destinationPattern = "downloads?focus={focus}",
    ) {
        /** [focusDownloadId] scrolls to and highlights that history row. */
        fun createRoute(focusDownloadId: String? = null): String =
            focusDownloadId?.takeIf { it.isNotBlank() }?.let { "$route?focus=${Uri.encode(it)}" } ?: route
    }

    // ── Categories ────────────────────────────────────────────────
    data object Categories : Screen(
        route = "categories",
        titleRes = R.string.nav_categories,
        icon = Icons.Filled.Category,
        selectedIcon = Icons.Filled.Category,
    )

    // ── Licenses ──────────────────────────────────────────────────
    data object Licenses : Screen(
        route = "licenses",
        titleRes = R.string.nav_licenses,
        icon = Icons.Filled.Description,
        selectedIcon = Icons.Filled.Description,
    )

    // ── Collections ─────────────────────────────────────────────
    data object Collections : Screen(
        route = "collections",
        titleRes = R.string.nav_collections,
        icon = Icons.Filled.Folder,
        selectedIcon = Icons.Filled.Folder,
        destinationPattern = "collections?importToken={importToken}&importUri={importUri}",
    ) {
        fun createRoute(importToken: String? = null, importUri: String? = null): String {
            val params = buildList {
                importToken?.takeIf { it.isNotBlank() }?.let { add("importToken=${Uri.encode(it)}") }
                importUri?.takeIf { it.isNotBlank() }?.let { add("importUri=${Uri.encode(it)}") }
            }
            return if (params.isEmpty()) route else "$route?${params.joinToString("&")}"
        }
    }

    // ── Wallpaper History ───────────────────────────────────────
    data object WallpaperHistory : Screen(
        route = "wallpaper_history",
        titleRes = R.string.nav_wallpaper_history,
        icon = Icons.Filled.History,
        selectedIcon = Icons.Filled.History,
    )

    // ── Hidden items ────────────────────────────────────────────
    data object HiddenItems : Screen(
        route = "hidden_items",
        titleRes = R.string.nav_hidden_items,
        icon = Icons.Filled.VisibilityOff,
        selectedIcon = Icons.Filled.VisibilityOff,
        destinationPattern = "hidden_items?kind={kind}",
    ) {
        /** [kind] opens the list filtered to that feed. */
        fun createRoute(kind: HiddenItemKind? = null): String =
            if (kind == null) route else "$route?kind=${kind.name}"
    }

    // ── Sounds already on the phone ─────────────────────────────
    data object DeviceSounds : Screen(
        route = "device_sounds",
        titleRes = R.string.nav_device_sounds,
        icon = Icons.Filled.PhoneAndroid,
        selectedIcon = Icons.Filled.PhoneAndroid,
    )

    data object RotationHealth : Screen(
        route = "rotation_health",
        titleRes = R.string.nav_rotation_health,
        icon = Icons.Filled.MonitorHeart,
        selectedIcon = Icons.Filled.MonitorHeart,
    )

    // ── Patterns drawn on the phone ─────────────────────────────
    data object Patterns : Screen(
        route = "patterns",
        titleRes = R.string.nav_patterns,
        icon = Icons.Filled.Texture,
        selectedIcon = Icons.Filled.Texture,
    )

    // ── AI Wallpaper Generator ──────────────────────────────────
    data object AiWallpaper : Screen(
        route = "ai_wallpaper",
        titleRes = R.string.nav_ai_generate,
        icon = Icons.Filled.AutoAwesome,
        selectedIcon = Icons.Filled.AutoAwesome,
    )

    companion object {
        val bottomNavItems: List<Screen>
            get() = listOf(Wallpapers, VideoWallpapers, Sounds, Library, Settings)
    }
}
