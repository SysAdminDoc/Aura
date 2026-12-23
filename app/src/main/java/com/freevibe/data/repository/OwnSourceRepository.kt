package com.freevibe.data.repository

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.annotation.StringRes
import com.freevibe.R
import com.freevibe.data.local.PreferencesManager
import com.freevibe.data.model.ContentSource
import com.freevibe.data.model.OwnSource
import com.freevibe.data.model.SearchResult
import com.freevibe.data.model.Wallpaper
import com.freevibe.data.remote.RequestPurpose
import com.freevibe.data.remote.purpose
import com.freevibe.di.IoDispatcher
import com.freevibe.service.SourceMetrics
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** The rotation source that takes its pictures from the addresses the user added. */
const val WALLPAPER_SOURCE_OWN = "own"

/** Why an added address gave no pictures, in words for its row in Settings. */
enum class OwnSourceProblem(@param:StringRes val message: Int) {
    LOCAL_NETWORK(R.string.own_sources_problem_local_network),
    UNREACHABLE(R.string.own_sources_problem_unreachable),
    CERTIFICATE(R.string.own_sources_problem_certificate),
    CLEARTEXT(R.string.own_sources_problem_cleartext),
    SIGN_IN(R.string.own_sources_problem_sign_in),
    SERVER_ERROR(R.string.own_sources_problem_server),
    NO_PICTURES(R.string.own_sources_problem_no_pictures),
}

/** The message goes to diagnostics, so it says what went wrong and not where. */
class OwnSourceException(val source: OwnSource, val problem: OwnSourceProblem, cause: Throwable? = null) :
    IOException("An added source failed: $problem", cause)

/** What an added address last answered. */
sealed interface OwnSourceStatus {
    data object Checking : OwnSourceStatus
    data class Ready(val pictures: Int) : OwnSourceStatus
    data class Failed(val problem: OwnSourceProblem) : OwnSourceStatus
}

/** Reads the pictures at the https addresses the user added. It asks nothing until there is one and it's switched on. */
@Singleton
class OwnSourceRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    client: OkHttpClient,
    private val prefs: PreferencesManager,
    private val sourceMetrics: SourceMetrics,
    @IoDispatcher private val io: CoroutineDispatcher,
) {
    // An https address that sends Aura on to http stops there.
    private val client = client.newBuilder()
        .followSslRedirects(false)
        .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    private val _statuses = MutableStateFlow<Map<String, OwnSourceStatus>>(emptyMap())

    /** By [OwnSource.id]. An address that hasn't been asked since Aura started isn't in it. */
    val statuses: StateFlow<Map<String, OwnSourceStatus>> = _statuses.asStateFlow()

    /**
     * Every picture the added addresses have, address by address. One that fails keeps its reason in
     * [statuses] and the rest still show. It throws only when there is nothing to show at all.
     */
    suspend fun getWallpapers(): SearchResult<Wallpaper> {
        val started = System.currentTimeMillis()
        val answers = check(if (prefs.ownSourcesEnabled.first()) prefs.ownSources.first() else emptyList())
        val wallpapers = answers.flatMap { it.getOrNull().orEmpty() }.distinctBy { it.id }
        val failure = answers.firstNotNullOfOrNull { it.exceptionOrNull() }
        if (failure == null) {
            sourceMetrics.recordSuccess(METRICS_NAME, System.currentTimeMillis() - started)
        } else {
            sourceMetrics.recordFailure(METRICS_NAME, failure)
            if (wallpapers.isEmpty()) throw failure
        }
        return SearchResult(items = wallpapers, totalCount = wallpapers.size, currentPage = 1, hasMore = false)
    }

    /** Asks each of [sources] now and keeps what it answered in [statuses]. */
    suspend fun check(sources: List<OwnSource>): List<Result<List<Wallpaper>>> = coroutineScope {
        sources.map { source ->
            async {
                _statuses.update { it + (source.id to OwnSourceStatus.Checking) }
                val answer = try {
                    Result.success(read(source))
                } catch (e: OwnSourceException) {
                    Result.failure(e)
                }
                val status = answer.fold(
                    onSuccess = { OwnSourceStatus.Ready(it.size) },
                    onFailure = { OwnSourceStatus.Failed((it as OwnSourceException).problem) },
                )
                _statuses.update { it + (source.id to status) }
                answer
            }
        }.awaitAll()
    }

    private suspend fun read(source: OwnSource): List<Wallpaper> = withContext(io) {
        val address = source.url.toHttpUrl()
        if (isLocalNetworkBlocked(address.host)) throw OwnSourceException(source, OwnSourceProblem.LOCAL_NETWORK)
        val request = Request.Builder().purpose(RequestPurpose.CATALOG).url(address).build()
        try {
            client.newCall(request).execute().use { response -> pictures(source, response) }
        } catch (e: OwnSourceException) {
            throw e
        } catch (e: SSLException) {
            throw OwnSourceException(source, OwnSourceProblem.CERTIFICATE, e)
        } catch (e: IOException) {
            throw OwnSourceException(source, OwnSourceProblem.UNREACHABLE, e)
        }
    }

    private fun pictures(source: OwnSource, response: Response): List<Wallpaper> {
        val problem = when {
            response.isRedirect -> OwnSourceProblem.CLEARTEXT
            response.code == 401 || response.code == 403 -> OwnSourceProblem.SIGN_IN
            !response.isSuccessful -> OwnSourceProblem.SERVER_ERROR
            else -> null
        }
        if (problem != null) throw OwnSourceException(source, problem)
        // Where the answer came from, so an address that redirects to a new picture each time names that picture.
        val from = response.request.url
        if (isPicture(response, from)) return listOf(wallpaper(source, OwnSourcePicture(from)))
        val body = response.body.source().apply { request(MAX_LIST_BYTES) }.buffer
        val charset = response.body.contentType()?.charset() ?: Charsets.UTF_8
        return ownSourcePictures(body.readString(minOf(body.size, MAX_LIST_BYTES), charset), from)
            .ifEmpty { throw OwnSourceException(source, OwnSourceProblem.NO_PICTURES) }
            .map { wallpaper(source, it) }
    }

    /** A server that doesn't know what a file is sends no type or a general one. Then its name decides. */
    private fun isPicture(response: Response, from: HttpUrl): Boolean {
        val type = response.body.contentType() ?: return from.namesPicture()
        return (type.type == "image" && !type.subtype.startsWith("svg")) ||
            (type.subtype == "octet-stream" && from.namesPicture())
    }

    private fun wallpaper(source: OwnSource, picture: OwnSourcePicture) = Wallpaper(
        id = "own-" + sha256(picture.url.toString()).take(ID_CHARS),
        source = ContentSource.SELF_HOSTED,
        thumbnailUrl = (picture.thumbnail ?: picture.url).toString(),
        fullUrl = picture.url.toString(),
        width = 0,
        height = 0,
        uploaderName = source.url.toHttpUrl().host,
    )

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /** Android 17 keeps an app off the home network until the user allows it, and a try just times out. */
    private fun isLocalNetworkBlocked(host: String): Boolean =
        Build.VERSION.SDK_INT >= LOCAL_NETWORK_PERMISSION_SDK &&
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) != PackageManager.PERMISSION_GRANTED &&
            isLocalNetworkHost(host, client.dns::lookup)

    internal companion object {
        const val METRICS_NAME = "self_hosted"
        const val LOCAL_NETWORK_PERMISSION_SDK = 37
        const val MAX_LIST_BYTES = 2L * 1024 * 1024
        private const val CALL_TIMEOUT_SECONDS = 30L
        private const val ID_CHARS = 32
    }
}

/** True for a host on the phone's own network, by its name or by where that name leads. */
internal fun isLocalNetworkHost(host: String, lookup: (String) -> List<InetAddress>): Boolean {
    val name = host.trimEnd('.').lowercase()
    if (name == "localhost") return false
    val bareName = '.' !in name && ':' !in name
    if (bareName || name.substringAfterLast('.') == "local") return true
    return try {
        lookup(name).any { it.isOnLocalNetwork() }
    } catch (_: IOException) {
        // Nobody knows the name. The request says so in its own words.
        false
    }
}

private fun InetAddress.isOnLocalNetwork(): Boolean {
    val first = address[0].toInt() and 0xFF
    val second = address[1].toInt() and 0xFF
    val uniqueLocal = this is Inet6Address && first and 0xFE == 0xFC
    val carrierShared = this !is Inet6Address && first == 100 && second and 0xC0 == 64
    return isSiteLocalAddress || isLinkLocalAddress || uniqueLocal || carrierShared
}
