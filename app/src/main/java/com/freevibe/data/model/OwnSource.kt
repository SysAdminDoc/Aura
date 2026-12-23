package com.freevibe.data.model

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONArray
import org.json.JSONObject

/**
 * An address the user added that answers with a picture or a list of pictures. Its password isn't
 * here, because this is stored in plain settings.
 */
data class OwnSource(val id: String, val url: String, val userName: String = "") {
    /** How the address is named on screen: enough to tell two apart, without what a query may carry. */
    val label: String
        get() = url.toHttpUrlOrNull()?.let { it.host + it.encodedPath.trimEnd('/') } ?: url
}

/** A typed address, checked. A login written into it is moved out, so it's never stored or shown with it. */
sealed interface OwnSourceAddress {
    data class Usable(val url: String, val userName: String, val password: String) : OwnSourceAddress
    data object Cleartext : OwnSourceAddress
    data object Invalid : OwnSourceAddress
}

internal fun parseOwnSourceAddress(typed: String): OwnSourceAddress {
    val text = typed.trim()
    if (text.startsWith("http://", ignoreCase = true)) return OwnSourceAddress.Cleartext
    val url: HttpUrl = (if ("://" in text) text else "https://$text").toHttpUrlOrNull()
        ?: return OwnSourceAddress.Invalid
    return OwnSourceAddress.Usable(
        url = url.withoutLogin().toString(),
        userName = url.username,
        password = url.password,
    )
}

/** The address with no login and no fragment in it. */
internal fun HttpUrl.withoutLogin(): HttpUrl = newBuilder().username("").password("").fragment(null).build()

internal fun List<OwnSource>.toOwnSourcesJson(): String = JSONArray(
    map { JSONObject().put("id", it.id).put("url", it.url).put("user", it.userName) },
).toString()

internal fun parseOwnSources(json: String): List<OwnSource> {
    if (json.isBlank()) return emptyList()
    val rows = runCatching { JSONArray(json) }.getOrNull() ?: return emptyList()
    return (0 until rows.length()).mapNotNull { index ->
        val row = rows.optJSONObject(index) ?: return@mapNotNull null
        OwnSource(row.optString("id"), row.optString("url"), row.optString("user"))
            .takeIf { it.id.isNotBlank() && it.url.startsWith("https://") }
    }
}
