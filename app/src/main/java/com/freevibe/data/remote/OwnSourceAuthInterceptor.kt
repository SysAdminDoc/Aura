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
 * Signs in to an address the user added, for its list and for the pictures on it. The login goes to
 * that scheme, host and port and nowhere else, and OkHttp drops it when a redirect leaves them.
 */
class OwnSourceAuthInterceptor(private val prefs: PreferencesManager) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val known = !request.url.isHttps || providerSourceForHost(request.url.host) != null
        if (known || request.header(AUTHORIZATION) != null) return chain.proceed(request)
        // OkHttp has no other hook for this, and it calls from its own threads or a background one.
        val login = runBlocking {
            ownSourceFor(request.url, prefs.ownSources.first())
                ?.let { Credentials.basic(it.userName, prefs.ownSourcePassword(it.id), Charsets.UTF_8) }
        } ?: return chain.proceed(request)
        return chain.proceed(request.newBuilder().header(AUTHORIZATION, login).build())
    }

    private companion object {
        const val AUTHORIZATION = "Authorization"
    }
}

/** The added address whose login fits [url]. Of two on one server, the one that shares more of the path. */
internal fun ownSourceFor(url: HttpUrl, sources: List<OwnSource>): OwnSource? = sources
    .filter { source ->
        val own = source.url.toHttpUrlOrNull()
        source.userName.isNotEmpty() && own?.isHttps == true && own.host == url.host && own.port == url.port
    }
    .maxByOrNull { it.url.commonPrefixWith(url.toString()).length }
