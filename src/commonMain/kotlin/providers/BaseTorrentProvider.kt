package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ResponseException
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.encodeURLQueryComponent
import torrentsearch.TorrentProvider
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery

@Suppress("HttpUrlsUsage")
internal val trackers = listOf(
    "udp://p4p.arenabg.ch:1337",
    "udp://tracker.leechers-paradise.org:6969",
    "udp://tracker.opentrackr.org:1337/announce",
    "udp://tracker.coppersurfer.tk:6969/announce",
    "udp://9.rarbg.to:2920/announce",
    "udp://tracker.internetwarriors.net:1337",
    "udp://tracker.leechers-paradise.org:6969/announce",
    "udp://tracker.pirateparty.gr:6969/announce",
    "udp://tracker.cyberia.is:6969/announce",
    "udp://open.tracker.cl:1337/announce",
    "http://p4p.arenabg.com:1337/announce",
    "udp://torrent.gresille.org:80/announce",
    "udp://tracker.openbittorrent.com:80",
    "udp://glotorrents.pw:6969/announce",
).map { it.encodeURLQueryComponent() }

/**
 * The base class for creating new [TorrentProvider]s.
 *
 * @param enabledByDefault If the provider requires authentication credentials, set
 * to false and the user will be required to call [enable] with authentication details.
 */
public abstract class BaseTorrentProvider(
    enabledByDefault: Boolean = true,
) : TorrentProvider {

    final override var isEnabled: Boolean = enabledByDefault
        private set

    override fun enable(
        username: String?,
        password: String?,
        cookies: List<String>,
    ) {
        isEnabled = true
    }

    override fun enable(apiKey: String?) {
        isEnabled = true
    }

    override fun disable() {
        isEnabled = false
    }

    /**
     * Combine the torrent [name] and [infoHash] hash to create a usable magnet link.
     */
    protected fun formatMagnet(infoHash: String, name: String): String {
        val trackersQueryString = "&tr=${trackers.joinToString("&tr=")}"
        return "magnet:?xt=urn:btih:$infoHash&dn=${name.encodeURLQueryComponent()}$trackersQueryString"
    }

    protected fun hashFromMagnetUrl(magnetUrl: String): String {
        return magnetUrl.substringBefore("&").substringAfter("xt=urn:btih:").uppercase()
    }

    protected fun requireQueryContent(query: TorrentQuery): ProviderResult.Error.InvalidQueryError? {
        return if (query.content.isNullOrBlank()) {
            ProviderResult.Error.InvalidQueryError(name, "$name requires a query string")
        } else null
    }

    protected fun requireImdbId(query: TorrentQuery): ProviderResult.Error.InvalidQueryError? {
        return if (query.imdbId.isNullOrBlank()) {
            ProviderResult.Error.InvalidQueryError(name, "$name requires an imdbId")
        } else null
    }

    protected fun parseFileSizeToBytes(fileSize: String): Long {
        val parts = fileSize.split(' ')
        require(parts.size == 2) { "Invalid file size format: $fileSize" }
        val sizeValue = requireNotNull(parts[0].toDoubleOrNull()) {
            "File size string did not contain a size number: $fileSize"
        }
        return when (val unit = parts[1].uppercase()) {
            "B" -> sizeValue.toLong()
            "KB", "KIB" -> (sizeValue * 1024).toLong()
            "MB", "MIB" -> (sizeValue * 1024 * 1024).toLong()
            "GB", "GIB" -> (sizeValue * 1024 * 1024 * 1024).toLong()
            "TB", "TIB" -> (sizeValue * 1024 * 1024 * 1024 * 1024).toLong()
            else -> throw IllegalArgumentException("Invalid file size unit: $unit")
        }
    }

    protected suspend fun httpGet(
        httpClient: HttpClient,
        block: HttpRequestBuilder.() -> Unit,
    ): Pair<HttpResponse?, ProviderResult.Error.RequestError?> {
        val response = try {
            httpClient.get(block)
        } catch (e: ResponseException) {
            return null to ProviderResult.Error.RequestError(name, e.response.status, e.response.bodyAsText())
        }
        return if (response.status == HttpStatusCode.OK) {
            response to null
        } else {
            null to ProviderResult.Error.RequestError(name, response.status, response.bodyAsText())
        }
    }
}
