package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.takeFrom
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

internal class YtsProvider(
    private val httpClient: HttpClient,
    enabled: Boolean = true,
    config: ProviderConfig = ProviderConfig(),
) : BaseTorrentProvider(enabled, config) {

    override val name: String = "yts"

    /** The site changes its domain often. The first address is the one its API asks to use instead. */
    override val knownBaseUrls: List<String> = listOf(
        "https://movies-api.accel.li",
        "https://yts.pw",
        "https://yts.bz",
        "https://yts.lt",
        "https://yts.it",
    )
    override val searchPath: String = "/api/v2/list_movies.json"
    override val baseUrl: String = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath, "/api/v2")
    override val categories: Map<Category, String> = mapOf(
        Category.ALL to "",
        Category.VIDEO to "",
        Category.MOVIES to "",
    )
    override val searchParams: Map<SearchParam, String> = mapOf(
        SearchParam.QUERY to "query_term",
        SearchParam.IMDB_ID to "query_term",
        SearchParam.LIMIT to "limit",
        SearchParam.PAGE to "page",
    )

    /** The number of movies, each of them has several torrents. */
    override val resultsPerPage: Int = 50

    override val capabilities: ProviderCapabilities = ProviderCapabilities(
        searchParams = searchParams.keys + SearchParam.YEAR,
        categories = categories.keys,
        latestCategories = categories.keys,
    )

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        if (query.season != null || query.airDate != null) {
            return ProviderResult.Error.InvalidQueryError(name, "$name only has movies")
        }
        val imdbId = normalizeImdbId(query.imdbId)
        val text = imdbId ?: query.content?.trim()?.ifEmpty { null }
            ?: return ProviderResult.Error.InvalidQueryError(name, "$name requires a query string or an imdbId")
        return load(text, query.page, query.limit) { movie ->
            if (imdbId != null) {
                normalizeImdbId(movie.text("imdb_code")) == imdbId
            } else {
                query.year == null || movie.int("year") == query.year
            }
        }
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        requireCategory(category)?.let { return it }
        return load(text = null, page, limit = -1) { true }
    }

    private suspend fun load(
        text: String?,
        page: Int,
        limit: Int,
        isWanted: (JsonObject) -> Boolean,
    ): ProviderResult {
        val pageSize = if (limit > -1) limit.coerceIn(1, resultsPerPage) else resultsPerPage
        val (body, error) = httpGet(httpClient) {
            url.takeFrom(baseUrl + searchPath)
            text?.let { parameter(searchParams.getValue(SearchParam.QUERY), it) }
            parameter("sort_by", "date_added")
            parameter(searchParams.getValue(SearchParam.LIMIT), pageSize)
            parameter(searchParams.getValue(SearchParam.PAGE), page)
        }
        if (body == null) return error!!

        val response = parseJson(body) as? JsonObject
        val data = response?.obj("data")
        val movieCount = data?.int("movie_count")
        if (response?.text("status") != "ok" || movieCount == null) {
            val reason = response?.text("status_message")?.let { ": $it" }.orEmpty()
            return ProviderResult.Error.UnexpectedPage(name, "$name didn't answer with a list of movies$reason")
        }
        // The list is missing when there are no movies.
        val movies = data.objects("movies").orEmpty()
        return ProviderResult.Success(
            providerName = name,
            torrents = movies.filter(isWanted).flatMap(::toDescriptions),
            page = page,
            pageSize = pageSize,
            totalTorrents = movieCount,
            hasMoreResults = movies.isNotEmpty() && page * pageSize < movieCount,
        )
    }

    private fun toDescriptions(movie: JsonObject): List<TorrentDescription> {
        val movieTitle = movie.text("title_long") ?: movie.text("title") ?: return emptyList()
        return movie.objects("torrents").orEmpty().mapNotNull { torrent ->
            val hash = torrent.text("hash")?.let(::normalizeInfoHash) ?: return@mapNotNull null
            val title = formatTitle(movieTitle, torrent)
            TorrentDescription(
                provider = name,
                id = hash,
                title = title,
                magnetUrl = formatMagnet(hash, title),
                torrentUrl = torrent.text("url")?.takeIfWebAddress(),
                hash = hash,
                size = torrent.long("size_bytes")?.takeIf { it > 0 } ?: torrent.text("size")?.let(::parseSize),
                seeds = torrent.int("seeds"),
                leechers = torrent.int("peers"),
                imdbId = normalizeImdbId(movie.text("imdb_code")),
                infoUrl = movie.text("url")?.takeIfWebAddress(),
                publishedAt = torrent.long("date_uploaded_unix")?.takeIf { it > 0 }?.let(Instant::fromEpochSeconds),
                category = Category.MOVIES,
                year = movie.int("year")?.takeIf { it > 0 },
            )
        }
    }

    /** The API has no names for torrents, so this builds one the way they're usually written. */
    private fun formatTitle(movieTitle: String, torrent: JsonObject): String {
        val source = when (val type = torrent.text("type")) {
            "bluray" -> "BluRay"
            "web" -> "WEB"
            else -> type
        }
        val parts = listOfNotNull(
            movieTitle,
            "REPACK".takeIf { torrent.text("is_repack") == "1" },
            torrent.text("quality"),
            source,
            torrent.text("video_codec"),
            torrent.text("bit_depth")?.takeIf { it != "8" }?.let { "${it}bit" },
            torrent.text("audio_channels"),
        )
        return parts.joinToString(" ") + "-YTS"
    }
}
