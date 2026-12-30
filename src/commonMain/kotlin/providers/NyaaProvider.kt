package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.takeFrom
import ktsoup.KtSoupElement
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.cleanBaseUrl
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseHtml
import torrentsearch.internal.text
import torrentsearch.internal.titleOrText
import torrentsearch.models.Category
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal object NyaaSite {

    // The site is about anime, movies and shows aren't separated.
    private val categories: Map<Category, String> = mapOf(
        Category.ALL to "0_0",
        Category.AUDIO to "2_0",
        Category.MOVIES to "1_0",
        Category.TV to "1_0",
        Category.ANIME to "1_0",
        Category.VIDEO to "4_0",
        Category.GAMES to "6_2",
        Category.MUSIC to "2_0",
        Category.APPS to "6_1",
        Category.BOOKS to "3_0",
        Category.COMICS to "3_0",
        Category.OTHER to "5_0",
    )

    private val searchParams: Map<SearchParam, String> = mapOf(
        SearchParam.CATEGORY to "c",
        SearchParam.QUERY to "q",
        SearchParam.PAGE to "p",
    )

    val definition = ProviderDefinition(
        name = "nyaa",
        access = ProviderAccess.PUBLIC,
        displayName = "Nyaa",
        addresses = listOf("https://nyaa.si", "https://nyaa.land"),
        downloads = setOf(DownloadType.MAGNET, DownloadType.TORRENT_FILE),
        capabilities = ProviderCapabilities(
            searchParams = searchParams.keys +
                setOf(SearchParam.SEASON, SearchParam.EPISODE, SearchParam.AIR_DATE, SearchParam.YEAR),
            categories = categories.keys,
            latestCategories = categories.keys,
            minimumDelay = 3.seconds,
        ),
        searchPath = "/",
        searchParams = searchParams,
        categories = categories,
        resultsPerPage = 75,
        aliases = setOf("nyaasi"),
        sharedLatest = true,
        factory = { client, enabled, config -> NyaaProvider(client, enabled, config) },
    )
}

internal class NyaaProvider(
    private val httpClient: HttpClient,
    enabled: Boolean = true,
    config: ProviderConfig = ProviderConfig(),
) : SiteProvider(NyaaSite.definition, enabled, config) {
    override val baseUrl: String = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first())

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        val text = query.searchText() ?: return missingQuery()
        return load(text, query.category, query.page)
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        requireCategory(category)?.let { return it }
        return load(text = null, category, page)
    }

    private suspend fun load(text: String?, category: Category?, page: Int): ProviderResult {
        val body = httpGet(httpClient) {
            url.takeFrom(baseUrl + searchPath)
            parameter("f", "0")
            parameter(
                searchParams.getValue(SearchParam.CATEGORY),
                categories[category] ?: categories[Category.ALL],
            )
            text?.let { parameter(searchParams.getValue(SearchParam.QUERY), it) }
            parameter(searchParams.getValue(SearchParam.PAGE), page)
        }.bodyOrElse { return it }
        return try {
            parseResultsList(body, page)
        } catch (e: Exception) {
            ProviderResult.Error.UnexpectedPage(name, "The page of $name can't be read", e)
        }
    }

    private fun parseResultsList(html: String, page: Int): ProviderResult {
        return parseHtml(html).use { document ->
            val rows = document.querySelectorAll("table.torrent-list tbody tr")
            val torrents = rows.mapNotNull(::extractRowDetails)
            if (torrents.isEmpty()) {
                val isEmptyResult = rows.isEmpty() && "No results found" in html
                return@use if (isEmptyResult) {
                    ProviderResult.Success(name, emptyList(), page = page, pageSize = resultsPerPage)
                } else {
                    ProviderResult.Error.UnexpectedPage(name, "The page of $name has no list of torrents")
                }
            }
            val pageInfo = document.querySelector(".pagination-page-info")?.textContent()
            val total = pageInfo?.let { parseCount(TOTAL.find(it)?.groupValues?.get(1)) }
            ProviderResult.Success(
                providerName = name,
                torrents = torrents,
                page = page,
                pageSize = resultsPerPage,
                totalTorrents = total ?: torrents.size,
                hasMoreResults = hasNextPage(page, resultsPerPage, rows.size, total),
            )
        }
    }

    private fun extractRowDetails(row: KtSoupElement): TorrentDescription? {
        val nameLink = row.querySelector("td:nth-child(2) a:last-child") ?: return null
        val path = nameLink.attr("href")?.takeIf { it.startsWith("/view/") } ?: return null
        val links = row.querySelectorAll("td:nth-child(3) a").mapNotNull { it.attr("href") }
        val magnetUrl = links.firstOrNull { findInfoHash(it) != null }
        val torrentPath = links.firstOrNull { it.startsWith("/download/") }
        if (magnetUrl == null && torrentPath == null) return null
        val categoryId = row.querySelector("td:nth-child(1) a")?.attr("href")?.substringAfter("c=", "")?.ifEmpty {
            null
        }

        return TorrentDescription(
            provider = name,
            id = path.removePrefix("/view/").substringBefore('#').trim('/'),
            title = nameLink.titleOrText(),
            magnetUrl = magnetUrl,
            torrentUrl = torrentPath?.let { baseUrl + it },
            hash = magnetUrl?.let(::findInfoHash),
            size = row.text("td:nth-child(4)")?.let(::parseFileSizeToBytes),
            publishedAt = row.querySelector("td:nth-child(5)")?.attr("data-timestamp")?.toLongOrNull()
                ?.let(Instant::fromEpochSeconds),
            seeds = parseCount(row.text("td:nth-child(6)")),
            leechers = parseCount(row.text("td:nth-child(7)")),
            grabs = parseCount(row.text("td:nth-child(8)")),
            infoUrl = baseUrl + path,
            category = categoryId?.let(::findCategory),
            providerCategory = categoryId,
            isTrusted = "success" in row.attr("class").orEmpty().split(' '),
        )
    }

    private fun findCategory(id: String): Category? = when {
        id.startsWith("1_") -> Category.ANIME
        id.startsWith("2_") -> Category.MUSIC
        id.startsWith("3_") -> Category.BOOKS
        id.startsWith("4_") -> Category.VIDEO
        id.startsWith("5_") -> Category.OTHER
        id == "6_1" -> Category.APPS
        id == "6_2" -> Category.GAMES
        else -> null
    }

    private companion object {
        private val TOTAL = Regex("""out of ([\d,]+)""")
    }
}
