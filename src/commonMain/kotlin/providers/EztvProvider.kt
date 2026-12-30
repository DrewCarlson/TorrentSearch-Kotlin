package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.cleanBaseUrl
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.int
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.pageOffset
import torrentsearch.internal.parseJson
import torrentsearch.internal.releases
import torrentsearch.internal.text
import torrentsearch.models.Category
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.time.Instant

internal object EztvSite {
    private val categories: Map<Category, String> = mapOf(
        Category.ALL to "",
        Category.VIDEO to "",
        Category.TV to "",
    )
    private val searchParams: Map<SearchParam, String> = mapOf(
        SearchParam.IMDB_ID to "imdb_id",
        SearchParam.PAGE to "page",
        SearchParam.LIMIT to "limit",
    )

    val definition = ProviderDefinition(
        name = "eztv",
        access = ProviderAccess.PUBLIC,
        displayName = "EZTV",
        addresses = listOf(
            "https://eztvx.to",
            "https://eztv.wf",
            "https://eztv.tf",
            "https://eztv.yt",
            "https://eztv1.xyz",
        ),
        capabilities = ProviderCapabilities(
            searchParams = searchParams.keys + setOf(SearchParam.SEASON, SearchParam.EPISODE, SearchParam.AIR_DATE),
            categories = categories.keys,
            latestCategories = categories.keys,
        ),
        searchPath = "/api/get-torrents",
        searchParams = searchParams,
        categories = categories,
        enabledByDefault = true,
        preferImdb = true,
        movieSearch = emptySet(),
        factory = { client, enabled, config -> EztvProvider(client, enabled, config) },
    )
}

internal class EztvProvider(
    private val httpClient: HttpClient,
    enabled: Boolean = true,
    config: ProviderConfig = ProviderConfig(),
) : SiteProvider(EztvSite.definition, enabled, config) {
    override val baseUrl: String = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath, "/api")

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        requireImdbId(query)?.let { return it }
        // Other ids would return the newest torrents of all shows.
        val imdbId = normalizeImdbId(query.imdbId)
            ?: return ProviderResult.Error.InvalidQueryError(name, "The imdbId isn't valid: ${query.imdbId}")
        return if (query.season == null && query.airDate == null) {
            load(imdbId, query.page, query.limit)
        } else {
            searchEpisodes(imdbId, query)
        }
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        requireCategory(category)?.let { return it }
        return load(imdbId = null, page, limit = -1)
    }

    /**
     * The site can only list the whole show, so this goes through its pages.
     * A page of [query] stands for [PAGES_PER_SEARCH] of them. When one of them
     * fails, there is only an error if nothing was found before.
     */
    private suspend fun searchEpisodes(imdbId: String, query: TorrentQuery): ProviderResult {
        val found = mutableListOf<TorrentDescription>()
        val start = pageOffset(query.page, PAGES_PER_SEARCH)
        if (start > Int.MAX_VALUE - PAGES_PER_SEARCH) {
            return ProviderResult.Error.InvalidQueryError(name, "Page is too large")
        }
        var hasMore = true
        for (page in start.toInt() + 1..start.toInt() + PAGES_PER_SEARCH) {
            val result = load(imdbId, page, limit = -1)
            if (result !is ProviderResult.Success) {
                if (found.isEmpty()) return result
                hasMore = true
                break
            }
            found += result.torrents.filter { it.matches(query) }
            hasMore = result.hasMoreResults
            if (!hasMore) break
        }
        val torrents = if (query.limit > -1) found.take(query.limit) else found
        return ProviderResult.Success(
            providerName = name,
            torrents = torrents,
            page = query.page,
            hasMoreResults = hasMore,
        )
    }

    private fun TorrentDescription.matches(query: TorrentQuery): Boolean {
        query.airDate?.let { airDate ->
            return AIR_DATE.findAll(title).any { it.groupValues.drop(1).joinToString("-") == airDate }
        }
        return season == query.season && (query.episode == null || episode == query.episode)
    }

    private suspend fun load(imdbId: String?, page: Int, limit: Int): ProviderResult {
        val pageSize = pageSize(limit)
        val body = httpGet(httpClient) {
            url.takeFrom(baseUrl + searchPath)
            parameter(searchParams.getValue(SearchParam.PAGE), page)
            parameter(searchParams.getValue(SearchParam.LIMIT), pageSize)
            imdbId?.let { parameter(searchParams.getValue(SearchParam.IMDB_ID), ImdbFormat.DIGITS.encode(it)) }
        }.bodyOrElse { return it }

        val response = parseJson(body) as? JsonObject
        val total = response?.int("torrents_count")
        val entries = response?.get("torrents") as? JsonArray
        if (total == null || (entries == null && total > 0)) {
            return ProviderResult.Error.UnexpectedPage(name, "$name didn't answer with a list of torrents")
        }
        val torrents = if (entries == null) {
            emptyList()
        } else {
            entries.releases(::toDescription)
                ?: return ProviderResult.Error.UnexpectedPage(name, "The list of torrents from $name has changed")
        }
        return ProviderResult.Success(
            providerName = name,
            torrents = torrents,
            page = page,
            pageSize = pageSize,
            totalTorrents = total,
            hasMoreResults = hasNextPage(page, pageSize, entries?.size ?: 0, total),
        )
    }

    private fun toDescription(torrent: JsonObject): TorrentDescription? {
        val siteTitle = torrent.text("title") ?: return null
        val magnetUrl = torrent.text("magnet_url")?.takeIf { findInfoHash(it) != null }
        val hash = torrent.text("hash")?.let(::normalizeInfoHash) ?: magnetUrl?.let(::findInfoHash) ?: return null
        val id = torrent.text("id")
        val title = siteTitle.replace(SITE_NAME, "")
        // Zero stands for "unknown" as well, unless the title says otherwise.
        val season = torrent.int("season")?.takeIf { it > 0 || SEASON_0.containsMatchIn(title) }
        val episode = torrent.int("episode")?.takeIf { it > 0 || EPISODE_0.containsMatchIn(title) }
        return TorrentDescription(
            provider = name,
            id = id,
            title = title,
            magnetUrl = magnetUrl ?: buildPublicMagnet(hash, title),
            hash = hash,
            size = torrent.long("size_bytes")?.takeIf { it > 0 },
            seeds = torrent.int("seeds"),
            leechers = torrent.int("peers"),
            imdbId = normalizeImdbId(torrent.text("imdb_id")),
            infoUrl = id?.let { "$baseUrl/ep/$it/${formatPath(title)}/" },
            publishedAt = torrent.long("date_released_unix")?.takeIf { it > 0 }?.let(Instant::fromEpochSeconds),
            category = Category.TV,
            season = season,
            episode = episode,
        )
    }

    private fun formatPath(title: String): String = title.lowercase().replace(' ', '-').replace('_', '-')

    private companion object {
        private const val PAGES_PER_SEARCH = 5

        /** Added to each title by the site, behind the name of the group. */
        private val SITE_NAME = Regex("""\s*\[?eztv(x?\.\w+)?\x5D?$""", RegexOption.IGNORE_CASE)
        private val SEASON_0 = Regex("""\bS0+(E|\b)""", RegexOption.IGNORE_CASE)
        private val EPISODE_0 = Regex("""\bS\d+E0+(\D|$)""", RegexOption.IGNORE_CASE)
        private val AIR_DATE = Regex("""\b(\d{4})[ ._-](\d{2})[ ._-](\d{2})\b""")
    }
}
