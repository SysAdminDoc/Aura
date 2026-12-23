package com.freevibe.data.repository

import com.freevibe.data.model.withoutLogin
import com.squareup.moshi.Moshi
import java.util.Locale
import okhttp3.HttpUrl

/** One picture a list named. */
internal data class OwnSourcePicture(val url: HttpUrl, val thumbnail: HttpUrl? = null)

/**
 * The pictures a list names, in its order. The list can be JSON, a web server's folder page, or
 * plain text with one address per line. Names in it are read against [base], the address the list
 * came from. Only https pictures count.
 */
internal fun ownSourcePictures(body: String, base: HttpUrl): List<OwnSourcePicture> {
    val text = body.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
    val found = when (text.firstOrNull()) {
        '{', '[' -> fromJson(runCatching { Moshi.Builder().build().adapter(Any::class.java).fromJson(text) }.getOrNull(), base)
        '<' -> fromPage(text, base)
        else -> text.lineSequence().mapNotNull { pictureAt(it, base, anyName = true) }.map(::OwnSourcePicture).toList()
    }
    return found.distinctBy { it.url }.take(MAX_OWN_SOURCE_PICTURES)
}

/** True when the address ends in a picture's file name. */
internal fun HttpUrl.namesPicture(): Boolean =
    pathSegments.last().substringAfterLast('.', "").lowercase(Locale.ROOT) in PICTURE_EXTENSIONS

private fun fromJson(node: Any?, base: HttpUrl): List<OwnSourcePicture> = when (node) {
    is List<*> -> node.flatMap { item ->
        if (item is String) listOfNotNull(pictureAt(item, base, anyName = true)?.let(::OwnSourcePicture)) else fromJson(item, base)
    }
    is Map<*, *> -> {
        // One object is one picture, however many sizes of it the object names.
        val sizes = node.entries.mapNotNull { (key, value) ->
            val name = key.toString().lowercase(Locale.ROOT)
            (value as? String)?.let { pictureAt(it, base, anyName = name in PICTURE_KEYS) }?.let { name to it }
        }
        val (small, full) = sizes.partition { (name, _) -> isSmall(name) }
        val best = full.minWithOrNull(
            compareBy({ (_, url) -> !url.namesPicture() }, { (name, _) -> PICTURE_KEYS.indexOf(name).takeIf { it >= 0 } ?: PICTURE_KEYS.size }),
        ) ?: small.firstOrNull()
        listOfNotNull(best?.let { OwnSourcePicture(it.second, small.firstOrNull()?.second) }) +
            node.entries
                .filter { (key, _) -> best == null || !isSmall(key.toString().lowercase(Locale.ROOT)) }
                .flatMap { (_, value) -> if (value is String) emptyList() else fromJson(value, base) }
    }
    else -> emptyList()
}

private fun isSmall(key: String) = SMALL_WORDS.any { it in key }

/** A folder page links its files. Pictures shown in a page count only when it links none, since those can be icons. */
private fun fromPage(page: String, base: HttpUrl): List<OwnSourcePicture> {
    fun values(attribute: Regex) = attribute.findAll(page)
        .mapNotNull { pictureAt(it.groupValues.drop(1).joinToString("").replace("&amp;", "&"), base, anyName = false) }
        .map(::OwnSourcePicture)
        .toList()
    return values(HREF).ifEmpty { values(SRC) }
}

private fun pictureAt(text: String, base: HttpUrl, anyName: Boolean): HttpUrl? {
    val address = text.trim()
    if (address.isEmpty() || address.length > MAX_ADDRESS_CHARS) return null
    val url = base.resolve(address)?.takeIf { it.isHttps } ?: return null
    if (!url.namesPicture() && !(anyName && address.startsWith("https://", ignoreCase = true))) return null
    return url.withoutLogin()
}

internal const val MAX_OWN_SOURCE_PICTURES = 500
private const val MAX_ADDRESS_CHARS = 2_048
private val PICTURE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp", "avif", "heic", "heif")

/** What a list calls the picture itself, best first. Only these may hold an address with no file name in it. */
private val PICTURE_KEYS = listOf("original", "raw", "full", "url", "image", "image_url", "src")
private val SMALL_WORDS = listOf("thumb", "preview", "small")
private val HREF = Regex("""(?i)\bhref\s*=\s*(?:"([^"<>]*)"|'([^'<>]*)')""")
private val SRC = Regex("""(?i)\bsrc\s*=\s*(?:"([^"<>]*)"|'([^'<>]*)')""")
