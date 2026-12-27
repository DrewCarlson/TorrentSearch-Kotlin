package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.http.takeFrom
import torrentsearch.internal.*
import torrentsearch.models.*

internal class NzbGeekProvider(
    private val httpClient: HttpClient,
    enabled: Boolean = false,
    config: ProviderConfig = ProviderConfig(),
) : BaseTorrentProvider(enabled, config) {
    override val name: String = "nzbgeek"
    override val protocol: Protocol = Protocol.USENET
    override val knownBaseUrls: List<String> = listOf("https://api.nzbgeek.info")
    override val searchPath: String = "/api"
    override val baseUrl: String = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath)
    override val searchParams: Map<SearchParam, String> = mapOf(
        SearchParam.QUERY to "q",
        SearchParam.LIMIT to "limit",
        SearchParam.PAGE to "offset",
        SearchParam.TOKEN to "apikey",
        SearchParam.CATEGORY to "cat",
        SearchParam.IMDB_ID to "imdbid",
        SearchParam.TVDB_ID to "tvdbid",
        SearchParam.SEASON to "season",
        SearchParam.EPISODE to "ep",
    )
    override val categories: Map<Category, String> = mapOf(
        Category.ALL to "",
        Category.VIDEO to "$MOVIES,$TV",
        Category.MOVIES to MOVIES,
        Category.TV to TV,
        Category.ANIME to "5070",
        Category.DOCUMENTARIES to "5080",
        Category.AUDIO to "3000,3010,3020,3030,3040",
        Category.MUSIC to "3010,3040",
        Category.AUDIOBOOKS to "3030",
        Category.APPS to "4000,4010,4020,4030,4040,4060,4070",
        Category.GAMES to "1000,1010,1020,1030,1035,1040,1050,1060,1070,1080,1090,1100,1110,4050",
        Category.XXX to "6000,6010,6020,6030,6040,6050,6060,6070",
        Category.BOOKS to "7000,7010,7020,7030",
        Category.COMICS to "7030",
        Category.OTHER to "8000,8010",
    )
    override val resultsPerPage: Int = 100

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        searchParams = searchParams.keys + setOf(SearchParam.AIR_DATE, SearchParam.YEAR),
        categories = categories.keys,
        latestCategories = categories.keys,
        requiresApiKey = true,
    )

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        val parameters = findParameters(query) ?: return ProviderResult.Error.InvalidQueryError(
            name, "$name requires a query string, the imdbId of a movie or the tvdbId of a show",
        )
        return load(parameters, query.category, query.page, query.limit)
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        requireCategory(category)?.let { return it }
        return load(mapOf("t" to "search"), category, page, limit = -1)
    }

    /** Ids are preferred, as the site then finds all spellings. Null when nothing in [query] can be searched. */
    private fun findParameters(query: TorrentQuery): Map<String, String>? {
        val text = query.content?.trim()?.ifEmpty { null }
        val season = query.season
        val airDate = query.airDate
        val tvdbId = query.tvdbId
        val isShow = season != null || airDate != null || tvdbId != null || query.category in SHOW_CATEGORIES
        val imdbId = normalizeImdbId(query.imdbId)?.removePrefix("tt")
        return when {
            isShow -> buildMap {
                put("t", "tvsearch")
                when {
                    tvdbId != null -> put("tvdbid", tvdbId.toString())
                    text != null -> put("q", text)
                    else -> return null
                }
                if (airDate != null) {
                    // The form for daily shows, like season=2026 and ep=12/27.
                    put("season", airDate.take(4))
                    put("ep", airDate.drop(5).replace('-', '/'))
                } else if (season != null) {
                    // A single zero is taken for a missing number.
                    put("season", if (season == 0) "00" else season.toString())
                    query.episode?.let { put("ep", it.toString()) }
                }
            }
            imdbId != null && (query.category == null || query.category in MOVIE_CATEGORIES) ->
                mapOf("t" to "movie", "imdbid" to imdbId)
            text != null -> mapOf(
                "t" to if (query.category == Category.MOVIES) "movie" else "search",
                "q" to query.searchText()!!,
            )
            else -> null
        }
    }

    private suspend fun load(
        parameters: Map<String, String>,
        category: Category?,
        page: Int,
        limit: Int,
    ): ProviderResult {
        val key = apiKey ?: return ProviderResult.Error.LoginRefused(name, "$name requires an API key")
        val pageSize = if (limit > -1) limit.coerceIn(1, resultsPerPage) else resultsPerPage
        val offset = (page - 1) * pageSize
        val (body, error) = httpGet(httpClient) {
            url.takeFrom(baseUrl + searchPath)
            parameters.forEach { (name, value) -> parameter(name, value) }
            parameter("extended", "1")
            categories[category]?.ifEmpty { null }?.let {
                parameter(searchParams.getValue(SearchParam.CATEGORY), it)
            }
            parameter(searchParams.getValue(SearchParam.LIMIT), pageSize)
            parameter(searchParams.getValue(SearchParam.PAGE), offset)
            parameter(searchParams.getValue(SearchParam.TOKEN), key)
        }
        if (body == null) return error!!

        val document = parseXml(body)
        if (document?.name == "error") return toError(document)
        val channel = document?.takeIf { it.name == "rss" }?.child("channel")
            ?: return ProviderResult.Error.UnexpectedPage(name, "$name didn't answer with a feed")
        channel.child("error")?.let { return toError(it) }

        val items = channel.children.filter { it.name == "item" }
        val results = items.mapNotNull(::toDescription)
        if (results.isEmpty() && items.isNotEmpty()) {
            return ProviderResult.Error.UnexpectedPage(name, "The results of $name have no address of an .nzb file")
        }
        val total = channel.child("newznab:response")?.attributes?.get("total")?.toIntOrNull()
        return ProviderResult.Success(
            providerName = name,
            torrents = results,
            page = page,
            pageSize = pageSize,
            totalTorrents = total ?: (offset + results.size),
            hasMoreResults = items.isNotEmpty() && if (total == null) items.size >= pageSize else offset + items.size < total,
        )
    }

    /** Errors are sent with the status 200. */
    private fun toError(element: XmlElement): ProviderResult.Error {
        val code = element.attributes["code"]?.toIntOrNull() ?: 0
        val description = hideSecrets(element.attributes["description"].orEmpty())
        val message = "$name answered: ${description.ifEmpty { "error $code" }}"
        return when {
            code == 429 || code in 500..599 || "limit reached" in description.lowercase() ->
                ProviderResult.Error.RateLimited(name, message)
            code in 100..199 -> ProviderResult.Error.LoginRefused(name, message)
            code in 200..299 -> ProviderResult.Error.InvalidQueryError(name, message)
            else -> ProviderResult.Error.RequestError(name, HttpStatusCode.OK, body = null, message = message)
        }
    }

    private fun toDescription(item: XmlElement): TorrentDescription? {
        val title = item.child("title")?.text?.ifEmpty { null } ?: return null
        val file = item.children.firstOrNull { it.name == "enclosure" && it.attributes["type"] == "application/x-nzb" }
        val nzbUrl = (file?.attributes?.get("url") ?: item.child("link")?.text)?.takeIfWebAddress() ?: return null
        val attributes = item.children.filter { it.name == "newznab:attr" }
            .groupBy({ it.attributes["name"].orEmpty() }, { it.attributes["value"].orEmpty() })
        fun find(name: String): String? = attributes[name]?.firstOrNull()?.trim()?.ifEmpty { null }

        // The first one is often only the group, like 5000 for all shows.
        val categoryIds = attributes["category"].orEmpty()
        val categoryId = categoryIds.firstOrNull { !it.endsWith("000") } ?: categoryIds.firstOrNull()

        return TorrentDescription(
            provider = name,
            protocol = Protocol.USENET,
            id = find("guid") ?: item.child("guid")?.text?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null },
            title = title,
            nzbUrl = nzbUrl,
            size = (find("size") ?: file?.attributes?.get("length"))?.toLongOrNull()?.takeIf { it > 0 },
            // The day it was posted counts for the retention, not the day the site found it.
            publishedAt = (find("usenetdate") ?: item.child("pubDate")?.text)?.let(::parseMailDate),
            grabs = parseCount(find("grabs")),
            fileCount = parseCount(find("files"))?.takeIf { it > 0 },
            uploader = find("poster"),
            category = categoryId?.toIntOrNull()?.let(::findCategory),
            providerCategory = categoryId,
            imdbId = normalizeImdbId(find("imdb") ?: find("imdbid")),
            tvdbId = find("tvdbid")?.toIntOrNull()?.takeIf { it > 0 },
            themoviedbId = find("tmdbid")?.toIntOrNull()?.takeIf { it > 0 },
            season = find("season")?.trimStart('S', 's')?.toIntOrNull(),
            episode = find("episode")?.trimStart('E', 'e')?.toIntOrNull(),
            infoUrl = item.child("comments")?.text?.substringBefore('#')?.takeIfWebAddress(),
            hasPassword = when (find("password")) {
                "0" -> false
                "1" -> true
                else -> null
            },
        )
    }

    private fun findCategory(id: Int): Category? = when (id) {
        5070 -> Category.ANIME
        5080 -> Category.DOCUMENTARIES
        3010, 3040 -> Category.MUSIC
        3030 -> Category.AUDIOBOOKS
        4050 -> Category.GAMES
        7030 -> Category.COMICS
        in 1000..1999 -> Category.GAMES
        in 2000..2999 -> Category.MOVIES
        in 3000..3999 -> Category.AUDIO
        in 4000..4999 -> Category.APPS
        in 5000..5999 -> Category.TV
        in 6000..6999 -> Category.XXX
        in 7000..7999 -> Category.BOOKS
        in 8000..8999 -> Category.OTHER
        else -> null
    }

    private companion object {
        private const val MOVIES = "2000,2010,2020,2030,2040,2045,2050,2060"
        private const val TV = "5000,5020,5030,5040,5045,5050,5060,5070,5080"
        private val SHOW_CATEGORIES = setOf(Category.TV, Category.ANIME, Category.DOCUMENTARIES)
        private val MOVIE_CATEGORIES = setOf(Category.ALL, Category.MOVIES, Category.VIDEO)
    }
}
