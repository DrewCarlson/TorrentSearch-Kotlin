package torrentsearch.providers

import io.ktor.http.encodeURLQueryComponent
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.models.Category
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.time.Duration

internal object LibreSite {
    private val categories: Map<Category, String> = mapOf(
        Category.ALL to "",
        Category.VIDEO to "",
        Category.MOVIES to "",
    )
    private val searchParams: Map<SearchParam, String> = emptyMap()

    val definition = ProviderDefinition(
        name = "libre",
        access = ProviderAccess.PUBLIC,
        displayName = "Libre",
        addresses = emptyList(),
        capabilities = ProviderCapabilities(
            searchParams = setOf(SearchParam.QUERY, SearchParam.IMDB_ID, SearchParam.TMDB_ID),
            categories = categories.keys,
            hasSearchPages = false,
            minimumDelay = Duration.ZERO,
        ),
        searchPath = "",
        searchParams = searchParams,
        categories = categories,
        isSample = true,
        factory = { _, enabled, _ -> LibreProvider(enabled) },
    )
}

private val webTorrentSources = buildString {
    val trackers = listOf(
        "udp://explodie.org:6969",
        "udp://tracker.coppersurfer.tk:6969",
        "udp://tracker.empire-js.us:1337",
        "udp://tracker.leechers-paradise.org:6969",
        "udp://tracker.opentrackr.org:1337",
        "wss://tracker.btorrent.xyz",
        "wss://tracker.fastcast.nz",
        "wss://tracker.openwebtorrent.com",
    )
    for (tracker in trackers) append("&tr=").append(tracker.encodeURLQueryComponent(encodeFull = true))
    val base = "https://webtorrent.io/torrents/".encodeURLQueryComponent(encodeFull = true)
    append("&ws=").append(base).append("&xs=").append(base)
}

internal class LibreProvider(enabled: Boolean = true) : SiteProvider(LibreSite.definition, enabled, ProviderConfig()) {
    override val baseUrl: String = ""

    private val torrents = listOf(
        movie("Sintel", "08ada5a7a6183aae1e09d831df6748d566095a10", 45745, "tt1727587"),
        movie("Big Buck Bunny", "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c", 10378, "tt1254207"),
        movie("Cosmos Laundromat", "c9e15763f722f23e98a29decdfae341b98d53056", 358332, "tt4957236"),
        movie("Tears of Steel", "209c8226b299b308beaf2b9cd3fb49212dbd13ec", 133701, "tt2285752"),
    )

    private fun movie(title: String, hash: String, tmdb: Int, imdb: String): TorrentDescription {
        val filename = title.lowercase().replace(' ', '-') + ".torrent"
        val displayName = title.replace(' ', '+')
        return TorrentDescription(
            provider = name,
            hash = hash,
            magnetUrl = "magnet:?xt=urn:btih:$hash&dn=$displayName$webTorrentSources$filename",
            title = title,
            category = Category.MOVIES,
            themoviedbId = tmdb,
            imdbId = imdb,
        )
    }

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        if (query.imdbId.isNullOrBlank() && query.tmdbId == null) {
            requireQueryContent(query)?.let { return it }
        }
        val text = query.content.orEmpty().trim()
        val results = torrents.filter { torrent ->
            when {
                query.page > 1 -> false
                !query.imdbId.isNullOrBlank() -> torrent.imdbId == query.imdbId
                query.tmdbId != null -> torrent.themoviedbId == query.tmdbId
                else -> torrent.title.contains(text, ignoreCase = true)
            }
        }
        return ProviderResult.Success(name, results, page = query.page)
    }
}
