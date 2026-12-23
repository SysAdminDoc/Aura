package com.freevibe.service

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import java.io.File
import org.robolectric.Robolectric

/**
 * The part of Android's media library that turns a sound's address into one that names its title and
 * back again, following MediaProvider: the address is kept when its title still matches, else the
 * first sound with that title is the answer, else there is none.
 */
class FakeMediaSounds : ContentProvider() {

    /** Titles by row number, the same for every volume. */
    val titles = mutableMapOf<Long, String>()

    /** Titles of the sounds apps added, which only the external volume has. */
    val added = mutableMapOf<Long, String>()

    /** False for a media library that predates these addresses and hands them back as they came. */
    var looksUpTitles = true

    override fun canonicalize(url: Uri): Uri? {
        val title = titlesIn(url)[ContentUris.parseId(url)] ?: return null
        return url.buildUpon().appendQueryParameter("title", title).appendQueryParameter("canonical", "1").build()
    }

    override fun uncanonicalize(url: Uri): Uri? {
        if (!looksUpTitles || url.getQueryParameter("canonical") != "1") return url
        val title = url.getQueryParameter("title") ?: return null
        val plain = url.buildUpon().clearQuery().build()
        val here = titlesIn(plain)
        if (here[ContentUris.parseId(plain)] == title) return plain
        val id = here.entries.firstOrNull { it.value == title }?.key ?: return null
        return plain.buildUpon().path(plain.path!!.substringBeforeLast('/')).appendPath(id.toString()).build()
    }

    private fun titlesIn(url: Uri) = if (url.pathSegments.first() == "internal") titles else titles + added

    val deleted = mutableListOf<Uri>()

    /** Where a sound's bytes are. It can be played, and packed, once there's something in it. */
    fun file(id: Long) = File(context!!.cacheDir, "media-sound-$id")

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(ContentUris.parseId(uri)), ParcelFileDescriptor.parseMode(mode))

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        val id = FIRST_ADDED + added.size
        added[id] = values!!.getAsString(MediaStore.MediaColumns.TITLE)
        return ContentUris.withAppendedId(uri, id)
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 1
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 1.also { deleted += uri }
    override fun getType(uri: Uri): String? = null

    companion object {
        const val FIRST_ADDED = 70L

        /** Puts the phone's media library in place, holding [sounds]. */
        fun install(vararg sounds: Pair<Long, String>): FakeMediaSounds =
            Robolectric.setupContentProvider(FakeMediaSounds::class.java, "media").apply { titles.putAll(sounds) }
    }
}
