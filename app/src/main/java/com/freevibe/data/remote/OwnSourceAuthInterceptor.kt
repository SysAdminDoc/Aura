package com.freevibe.data.remote

import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.OwnSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Signs in to an address the user added, for its list and for the pictures on it. The login goes
 * along to the folder of that address and below it (RFC 7617). Elsewhere on that server it goes
 * only when the server asks for it, and never to another scheme, host or port. OkHttp drops it when
 * a redirect leaves them.
 */
class OwnSourceAuthInterceptor(private val prefs: PreferencesManager) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val known = !request.url.isHttps || providerSourceForHost(request.url.host) != null
        if (known || request.header(AUTHORIZATION) != null) return chain.proceed(request)
        // OkHttp has no other hook for this, and it calls from its own threads or a background one.
        val source = runBlocking { ownSourceFor(request.url, prefs.ownSources.first()) } ?: return chain.proceed(request)
        if (!source.holds(request.url)) {
            val answer = chain.proceed(request)
            if (!answer.asksForBasicLogin()) return answer
            answer.close()
        }
        val login = Credentials.basic(source.userName, prefs.ownSourcePassword(source.id), Charsets.UTF_8)
        return chain.proceed(request.newBuilder().header(AUTHORIZATION, login).build())
    }

    private fun Response.asksForBasicLogin() =
        code == UNAUTHORIZED && challenges().any { it.scheme.equals("Basic", ignoreCase = true) }

    private companion object {
        const val AUTHORIZATION = "Authorization"
        const val UNAUTHORIZED = 401
    }
}

/**
 * The added address whose login fits [url]. Of several on one server that's the one whose folder
 * holds it, the deepest first, and nobody's login fits when that one has none. For a [url] in no
 * added folder it's the login that shares the most of the path.
 */
internal fun ownSourceFor(url: HttpUrl, sources: List<OwnSource>): OwnSource? {
    val sameServer = sources.filter { source ->
        val own = source.url.toHttpUrlOrNull()
        own?.isHttps == true && own.host == url.host && own.port == url.port
    }
    val holder = sameServer.filter { it.holds(url) }
        // Two for one address: the one with a login.
        .maxWithOrNull(compareBy({ it.folder().length }, { it.userName.isNotEmpty() }))
    val closest = holder
        ?: sameServer.filter { it.userName.isNotEmpty() }.maxByOrNull { it.url.commonPrefixWith(url.toString()).length }
    return closest?.takeIf { it.userName.isNotEmpty() }
}

private fun OwnSource.holds(url: HttpUrl): Boolean = url.encodedPath.startsWith(folder())

private fun OwnSource.folder(): String = url.toHttpUrlOrNull()?.encodedPath.orEmpty().substringBeforeLast('/') + "/"
