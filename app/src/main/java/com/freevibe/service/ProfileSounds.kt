package com.freevibe.service

import android.content.ContentResolver
import android.net.Uri
import android.provider.MediaStore

/**
 * Set on a media library address that also carries the sound's title. Android's own sound picker
 * hands out this form, and [ContentResolver.uncanonicalize] reads it.
 */
private const val CANONICAL_PARAMETER = "canonical"

/**
 * The profiles in [raw] with each sound's title added to its address, for a file another phone may
 * open. Without the title the address is only a row number, and there that row can be another sound.
 */
internal fun ContentResolver.withSoundTitles(raw: String): String {
    val profiles = parseProfiles(raw)
    val titled = profiles.map { profile ->
        profile.copy(
            ringtoneUri = titledAddress(profile.ringtoneUri),
            notificationUri = titledAddress(profile.notificationUri),
            alarmUri = titledAddress(profile.alarmUri),
        )
    }
    return if (titled == profiles) raw else serializeProfiles(titled)
}

/** The title of the sound a media library address names, when it carries one. */
internal fun soundTitleIn(uri: String): String? =
    Uri.parse(uri).takeIf { it.isHierarchical }?.getQueryParameter("title")?.takeIf { it.isNotBlank() }

/** [uri] with its sound's title added, or as it is when it isn't in the media library. */
internal fun ContentResolver.titledAddress(uri: String): String {
    val address = Uri.parse(uri)
    if (address.host != MediaStore.AUTHORITY || address.getQueryParameter(CANONICAL_PARAMETER) != null) return uri
    return runCatching { canonicalize(address) }.getOrNull()?.toString() ?: uri
}

/**
 * This profile from a backup or a theme pack, with only the sounds this phone has. Each one is looked
 * up by the title its address carries, then [addCarried] may add the copy a theme pack brought. One
 * that isn't here either way is taken out and noted in [SoundProfile.repick], so the profile asks for
 * it again instead of playing whatever sound has that row number on this phone.
 *
 * A sound the same profile already has in [here] was picked or checked on this phone, so it stays.
 */
internal fun SoundProfile.withSoundsFrom(
    resolver: ContentResolver,
    here: List<SoundProfile>,
    addCarried: (SoundShuffleTarget) -> Uri? = { null },
): SoundProfile =
    SoundShuffleTarget.entries.fold(this) { profile, target ->
        val uri = soundFor(target).trim()
        if (uri.isBlank() || here.any { it.id == id && it.soundFor(target) == uri }) return@fold profile
        val found = resolver.addressHere(uri) ?: addCarried(target)?.toString()
        if (found != null) {
            profile.withSound(target, found)
        } else {
            profile.withSound(target, "").let { it.copy(repick = it.repick + target.name) }
        }
    }

/**
 * Where the sound that [uri] names is on this phone, or null when it isn't here or can't be told. A
 * sound Android came with on the other phone is among the added ones here once a pack brought it.
 */
private fun ContentResolver.addressHere(uri: String): String? {
    val address = Uri.parse(uri)
    if (address.host != MediaStore.AUTHORITY || address.getQueryParameter(CANONICAL_PARAMETER) != "1") return null
    return addressInItsVolume(address) ?: address.path
        ?.takeIf { it.startsWith("/internal/") }
        ?.let { addressInItsVolume(address.buildUpon().path(it.replaceFirst("/internal/", "/external/")).build()) }
}

/** Android looks a title up only among the sounds of the volume the address names. */
private fun ContentResolver.addressInItsVolume(address: Uri): String? {
    val found = runCatching { uncanonicalize(address) }.getOrNull() ?: return null
    // A media library that doesn't know this form hands the address back unread.
    if (found.getQueryParameter(CANONICAL_PARAMETER) != null) return null
    return found.buildUpon().encodedQuery(address.encodedQuery).build().toString()
}
