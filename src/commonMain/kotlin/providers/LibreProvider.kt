package torrentsearch.providers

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
        addresses = emptyList<String>(),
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

internal class LibreProvider(
    enabled: Boolean = true,
) : SiteProvider(LibreSite.definition, enabled, ProviderConfig()) {
    override val baseUrl: String = ""

    private val torrents = listOf(
        TorrentDescription(
            provider = name,
            hash = "08ada5a7a6183aae1e09d831df6748d566095a10",
            magnetUrl = "magnet:?xt=urn:btih:08ada5a7a6183aae1e09d831df6748d566095a10&dn=Sintel&tr=udp%3A%2F%2Fexplodie.org%3A6969&tr=udp%3A%2F%2Ftracker.coppersurfer.tk%3A6969&tr=udp%3A%2F%2Ftracker.empire-js.us%3A1337&tr=udp%3A%2F%2Ftracker.leechers-paradise.org%3A6969&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337&tr=wss%3A%2F%2Ftracker.btorrent.xyz&tr=wss%3A%2F%2Ftracker.fastcast.nz&tr=wss%3A%2F%2Ftracker.openwebtorrent.com&ws=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2F&xs=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2Fsintel.torrent",
            title = "Sintel",
            category = Category.MOVIES,
            themoviedbId = 45745,
            imdbId = "tt1727587",
        ),
        TorrentDescription(
            provider = name,
            hash = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c",
            magnetUrl = "magnet:?xt=urn:btih:dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c&dn=Big+Buck+Bunny&tr=udp%3A%2F%2Fexplodie.org%3A6969&tr=udp%3A%2F%2Ftracker.coppersurfer.tk%3A6969&tr=udp%3A%2F%2Ftracker.empire-js.us%3A1337&tr=udp%3A%2F%2Ftracker.leechers-paradise.org%3A6969&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337&tr=wss%3A%2F%2Ftracker.btorrent.xyz&tr=wss%3A%2F%2Ftracker.fastcast.nz&tr=wss%3A%2F%2Ftracker.openwebtorrent.com&ws=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2F&xs=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2Fbig-buck-bunny.torrent",
            title = "Big Buck Bunny",
            category = Category.MOVIES,
            themoviedbId = 10378,
            imdbId = "tt1254207",
        ),
        TorrentDescription(
            provider = name,
            hash = "c9e15763f722f23e98a29decdfae341b98d53056",
            magnetUrl = "magnet:?xt=urn:btih:c9e15763f722f23e98a29decdfae341b98d53056&dn=Cosmos+Laundromat&tr=udp%3A%2F%2Fexplodie.org%3A6969&tr=udp%3A%2F%2Ftracker.coppersurfer.tk%3A6969&tr=udp%3A%2F%2Ftracker.empire-js.us%3A1337&tr=udp%3A%2F%2Ftracker.leechers-paradise.org%3A6969&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337&tr=wss%3A%2F%2Ftracker.btorrent.xyz&tr=wss%3A%2F%2Ftracker.fastcast.nz&tr=wss%3A%2F%2Ftracker.openwebtorrent.com&ws=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2F&xs=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2Fcosmos-laundromat.torrent",
            title = "Cosmos Laundromat",
            category = Category.MOVIES,
            themoviedbId = 358332,
            imdbId = "tt4957236",
        ),
        TorrentDescription(
            provider = name,
            hash = "209c8226b299b308beaf2b9cd3fb49212dbd13ec",
            magnetUrl = "magnet:?xt=urn:btih:209c8226b299b308beaf2b9cd3fb49212dbd13ec&dn=Tears+of+Steel&tr=udp%3A%2F%2Fexplodie.org%3A6969&tr=udp%3A%2F%2Ftracker.coppersurfer.tk%3A6969&tr=udp%3A%2F%2Ftracker.empire-js.us%3A1337&tr=udp%3A%2F%2Ftracker.leechers-paradise.org%3A6969&tr=udp%3A%2F%2Ftracker.opentrackr.org%3A1337&tr=wss%3A%2F%2Ftracker.btorrent.xyz&tr=wss%3A%2F%2Ftracker.fastcast.nz&tr=wss%3A%2F%2Ftracker.openwebtorrent.com&ws=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2F&xs=https%3A%2F%2Fwebtorrent.io%2Ftorrents%2Ftears-of-steel.torrent",
            title = "Tears of Steel",
            category = Category.MOVIES,
            themoviedbId = 133701,
            imdbId = "tt2285752",
        ),
    )

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        if (query.imdbId.isNullOrBlank() && query.tmdbId == null) {
            requireQueryContent(query)?.let { return it }
        }
        val results = torrents.filter { torrent ->
            when {
                query.page > 1 -> false
                !query.imdbId.isNullOrBlank() -> torrent.imdbId == query.imdbId
                query.tmdbId != null -> torrent.themoviedbId == query.tmdbId
                else -> torrent.title.contains(query.content!!.trim(), true)
            }
        }
        return ProviderResult.Success(name, results, page = query.page)
    }
}
