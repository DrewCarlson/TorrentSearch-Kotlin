package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.internal.*
import torrentsearch.models.Category
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.time.Instant

internal class PirateBayProvider(
    private val httpClient: HttpClient,
    enabled: Boolean = true,
    config: ProviderConfig = ProviderConfig(),
) : BaseTorrentProvider(enabled, config) {

    override val name: String = "PirateBay"
    override val knownBaseUrls: List<String> = listOf("https://apibay.org")
    override val searchPath: String = "/q.php"
    override val baseUrl: String = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath)

    /** The newest torrents of all categories, only covers the last hours. There's no other list by date. */
    private val latestPath = "/precompiled/data_top100_recent.json"

    // HD and UHD have categories of their own. Those ending in 00 contain all others of the group.
    override val categories: Map<Category, String> = mapOf(
        Category.ALL to "",
        Category.AUDIO to "100",
        Category.MUSIC to "101,104",
        Category.AUDIOBOOKS to "102",
        Category.VIDEO to "200",
        Category.MOVIES to "201,202,207,209,210,211",
        Category.TV to "205,208,212",
        Category.APPS to "300",
        Category.GAMES to "400",
        Category.XXX to "500",
        Category.BOOKS to "601",
        Category.COMICS to "602",
        Category.OTHER to "600",
    )

    override val searchParams: Map<SearchParam, String> = mapOf(
        SearchParam.QUERY to "q",
        SearchParam.IMDB_ID to "q",
        SearchParam.CATEGORY to "cat",
    )

    override val resultsPerPage: Int = 100

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        searchParams = searchParams.keys + setOf(
            SearchParam.SEASON, SearchParam.EPISODE, SearchParam.AIR_DATE, SearchParam.YEAR, SearchParam.LIMIT,
        ),
        categories = categories.keys,
        latestCategories = categories.keys,
        hasSearchPages = false,
        hasLatestPages = false,
    )

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        // Only few torrents have an id, so it's used when there's nothing else.
        val text = query.searchText() ?: normalizeImdbId(query.imdbId)
            ?: return ProviderResult.Error.InvalidQueryError(name, "$name requires a query string or an imdbId")
        if (query.page > 1) return emptyPage(query.page)

        return load(query.limit) {
            url.takeFrom(baseUrl + searchPath)
            parameter(searchParams.getValue(SearchParam.QUERY), text)
            parameter(searchParams.getValue(SearchParam.CATEGORY), categories[query.category].orEmpty())
        }
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        requireCategory(category)?.let { return it }
        if (page > 1) return emptyPage(page)
        val result = load(limit = -1) { url.takeFrom(baseUrl + latestPath) }
        if (category == Category.ALL || result !is ProviderResult.Success) return result
        val wanted = categories.getValue(category).split(',')
        val torrents = result.torrents.filter { torrent ->
            val id = torrent.providerCategory.orEmpty()
            wanted.any { it == id || (it.endsWith("00") && it.first() == id.firstOrNull()) }
        }
        return ProviderResult.Success(name, torrents)
    }

    private fun emptyPage(page: Int) = ProviderResult.Success(name, emptyList(), page = page)

    private suspend fun load(limit: Int, request: HttpRequestBuilder.() -> Unit): ProviderResult {
        val (body, error) = httpGet(httpClient, request)
        if (body == null) return error!!

        val entries = (parseJson(body) as? JsonArray)
            ?: return ProviderResult.Error.UnexpectedPage(name, "$name didn't answer with a list of torrents")
        // Without results there's a single entry with a hash of zeros.
        if (entries.none { (it as? JsonObject)?.text("info_hash") != null } && entries.isNotEmpty()) {
            return ProviderResult.Error.UnexpectedPage(name, "The list of torrents from $name has changed")
        }
        val torrents = entries.mapNotNull { (it as? JsonObject)?.run(::toDescription) }
        return ProviderResult.Success(name, if (limit > -1) torrents.take(limit) else torrents)
    }

    private fun toDescription(torrent: JsonObject): TorrentDescription? {
        val hash = torrent.text("info_hash")?.let(::normalizeInfoHash) ?: return null
        val title = torrent.text("name") ?: return null
        val id = torrent.text("id")
        val categoryId = torrent.text("category")
        return TorrentDescription(
            provider = name,
            id = id,
            title = title,
            magnetUrl = formatMagnet(hash, title),
            hash = hash,
            size = torrent.long("size")?.takeIf { it > 0 },
            seeds = torrent.int("seeders")?.takeIf { it >= 0 },
            leechers = torrent.int("leechers")?.takeIf { it >= 0 },
            imdbId = normalizeImdbId(torrent.text("imdb")),
            infoUrl = id?.let { "https://thepiratebay.org/description.php?id=$it" },
            publishedAt = torrent.long("added")?.takeIf { it > 0 }?.let(Instant::fromEpochSeconds),
            category = categoryId?.let(::findCategory),
            providerCategory = categoryId,
            fileCount = torrent.int("num_files")?.takeIf { it > 0 },
            uploader = torrent.text("username"),
            isTrusted = torrent.text("status")?.let { it != "member" },
        )
    }

    private fun findCategory(id: String): Category? {
        val exact = categories.entries.firstOrNull { (_, ids) -> id in ids.split(',') }?.key
        return exact ?: when (id.firstOrNull()) {
            '1' -> Category.AUDIO
            '2' -> Category.VIDEO
            '3' -> Category.APPS
            '4' -> Category.GAMES
            '5' -> Category.XXX
            '6' -> Category.OTHER
            else -> null
        }
    }
}
