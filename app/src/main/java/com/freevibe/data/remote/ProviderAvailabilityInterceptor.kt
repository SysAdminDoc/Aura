package com.freevibe.data.remote

import com.freevibe.data.legal.isProviderAvailableInCurrentArtifact
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.providerNetworkPolicies
import com.freevibe.data.model.providerNetworkPoliciesBySource
import java.io.IOException
import java.util.Locale
import okhttp3.Interceptor
import okhttp3.Response

/** Final network-layer guard for providers excluded by lifecycle, build, or channel. */
class ProviderAvailabilityInterceptor(
    private val isAvailable: (ContentSource) -> Boolean = ::isProviderAvailableInCurrentArtifact,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val host = request.url.host
        if (!isProviderHostAllowed(host, isAvailable)) {
            throw IOException("Provider ${providerSourceForHost(host)?.name} is unavailable in this Aura artifact")
        }
        return chain.proceed(request)
    }
}

/**
 * True for a host no provider owns, one whose provider this build can use, or one that still serves
 * what people saved from a retired source.
 */
internal fun isProviderHostAllowed(
    rawHost: String,
    isAvailable: (ContentSource) -> Boolean = ::isProviderAvailableInCurrentArtifact,
): Boolean {
    val source = providerSourceForHost(rawHost) ?: return true
    return isAvailable(source) || providerNetworkPoliciesBySource[source]
        ?.savedMediaHostSuffixes
        .orEmpty()
        .any { suffix -> hostMatches(rawHost, suffix) }
}

internal fun providerSourceForHost(rawHost: String): ContentSource? {
    return providerNetworkPolicies
        .asSequence()
        .flatMap { policy -> policy.hostSuffixes.asSequence().map { suffix -> suffix to policy.source } }
        .filter { (suffix, _) -> hostMatches(rawHost, suffix) }
        .maxByOrNull { (suffix, _) -> suffix.length }
        ?.second
}

private fun hostMatches(rawHost: String, suffix: String): Boolean {
    val host = rawHost.lowercase(Locale.ROOT).trimEnd('.')
    return host == suffix || host.endsWith(".$suffix")
}
