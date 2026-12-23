package com.freevibe.service

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import org.robolectric.Robolectric

/**
 * The part of Android's media library that turns a sound's address into one that names its title and
 * back again, following MediaProvider: the address is kept when its title still matches, else the
 * first sound with that title is the answer, else there is none.
 */
class FakeMediaSounds : ContentProvider() {

    /** Titles by row number, the same for every volume. */
    val titles = mutableMapOf<Long, String>()

    /** False for a media library that predates these addresses and hands them back as they came. */
    var looksUpTitles = true

    override fun canonicalize(url: Uri): Uri? {
        val title = titles[ContentUris.parseId(url)] ?: return null
        return url.buildUpon().appendQueryParameter("title", title).appendQueryParameter("canonical", "1").build()
    }

    override fun uncanonicalize(url: Uri): Uri? {
        if (!looksUpTitles || url.getQueryParameter("canonical") != "1") return url
        val title = url.getQueryParameter("title") ?: return null
        val plain = url.buildUpon().clearQuery().build()
        if (titles[ContentUris.parseId(plain)] == title) return plain
        val id = titles.entries.firstOrNull { it.value == title }?.key ?: return null
        return plain.buildUpon().path(plain.path!!.substringBeforeLast('/')).appendPath(id.toString()).build()
    }

    val deleted = mutableListOf<Uri>()

    override fun onCreate() = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 1.also { deleted += uri }
    override fun getType(uri: Uri): String? = null

    companion object {
        /** Puts the phone's media library in place, holding [sounds]. */
        fun install(vararg sounds: Pair<Long, String>): FakeMediaSounds =
            Robolectric.setupContentProvider(FakeMediaSounds::class.java, "media").apply { titles.putAll(sounds) }
    }
}
