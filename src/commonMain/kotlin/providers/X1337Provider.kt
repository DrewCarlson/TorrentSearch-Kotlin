package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.appendPathSegments
import io.ktor.http.decodeURLQueryComponent
import io.ktor.http.takeFrom
import kotlinx.coroutines.delay
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.*
import torrentsearch.models.*
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

internal object X1337Site {
    val categorySearchPath = "category-search"
    val latestPath = "cat"

    private val categories: Map<Category, String> = mapOf(
        Category.ALL to "",
        Category.TV to "TV",
        Category.MOVIES to "Movies",
        Category.GAMES to "Games",
        Category.MUSIC to "Music",
        Category.APPS to "Apps",
        Category.XXX to "XXX",
        Category.ANIME to "Anime",
        Category.DOCUMENTARIES to "Documentaries",
        Category.OTHER to "Other",
    )

    /** Everything is a part of the path. */
    private val searchParams: Map<SearchParam, String> = emptyMap()

    val definition = ProviderDefinition(
        name = "1337x",
        access = ProviderAccess.PUBLIC,
        displayName = "1337x",
        addresses = listOf(
            "https://1337x.to",
            "https://1337x.st",
            "https://x1337x.ws",
            "https://x1337x.eu",
            "https://x1337x.cc",
        ),
        capabilities = ProviderCapabilities(
            searchParams = setOf(
                SearchParam.QUERY, SearchParam.CATEGORY, SearchParam.PAGE,
                SearchParam.SEASON, SearchParam.EPISODE, SearchParam.AIR_DATE, SearchParam.YEAR,
            ),
            categories = categories.keys,
            // The site has no list with everything.
            latestCategories = categories.keys - Category.ALL,
            requiresResolution = true,
            minimumDelay = 3.seconds,
        ),
        searchPath = "search",
        searchParams = searchParams,
        categories = categories,
        enabledByDefault = true,
        factory = { client, enabled, config -> X1337Provider(client, enabled, config) },
    )
}

internal class X1337Provider(
    private val httpClient: HttpClient,
    enabled: Boolean = true,
    config: ProviderConfig = ProviderConfig(),
) : SiteProvider(X1337Site.definition, enabled, config) {
    override val baseUrl: String = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first())

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        requireQueryContent(query)?.let { return it }
        // A slash would end the path of the search.
        val text = query.searchText()!!.replace('/', ' ')
        val category = query.category?.takeIf { it != Category.ALL }
        return if (category == null) {
            load(null, query.page, searchPath, text)
        } else {
            load(category, query.page, X1337Site.categorySearchPath, text, categories.getValue(category))
        }
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        if (category !in capabilities.latestCategories) {
            return ProviderResult.Error.InvalidQueryError(name, "$name has no list of the newest entries in $category")
        }
        return load(category, page, X1337Site.latestPath, categories.getValue(category))
    }

    /** Stops at the first problem of the site, as all other requests would have the same one. */
    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult {
        val resolved = mutableListOf<TorrentDescription>()
        var problem: ProviderResult.Error? = null
        var isFirst = true
        for (torrent in torrents) {
            if (torrent.isResolved) {
                resolved += torrent
                continue
            }
            // The address may have changed since the search.
            val path = torrent.infoUrl?.let { TORRENT_PATH.find(it) }?.value
            if (path == null) {
                problem = ProviderResult.Error.InvalidQueryError(name, "The result has no valid infoUrl: ${torrent.title}")
                continue
            }
            if (!isFirst) delay(capabilities.minimumDelay)
            isFirst = false
            val (body, error) = httpGet(httpClient) { url.takeFrom(baseUrl + path) }
            if (body == null) {
                problem = error
                // A single one may have been deleted.
                if (error is ProviderResult.Error.RequestError && error.httpStatusCode?.value == 404) continue
                break
            }
            val details = try {
                parseDetails(torrent, body)
            } catch (_: Exception) {
                null
            }
            if (details == null) {
                problem = ProviderResult.Error.UnexpectedPage(name, "The page of the torrent has no magnet link: ${torrent.title}")
            } else {
                resolved += details
            }
        }
        return problem?.let { ResolveResult.Error.ProviderError(name, resolved, it) }
            ?: ResolveResult.Success(name, resolved)
    }

    private fun parseDetails(torrent: TorrentDescription, html: String): TorrentDescription? {
        return KtSoupParser.parse(html).use { document ->
            val magnetUrl = document.querySelector("a[href^=\"magnet:\"]")?.attr("href") ?: return@use null
            val hash = findInfoHash(magnetUrl) ?: return@use null
            val details = document.querySelectorAll("ul.list li").mapNotNull { item ->
                val label = item.querySelector("strong")?.textContent()?.trim() ?: return@mapNotNull null
                label to item.querySelector("span")?.textContent()?.trim().orEmpty()
            }.toMap()
            torrent.toBuilder().apply {
                title = findExactTitle(torrent.title, magnetUrl)
                this.hash = hash
                this.magnetUrl = magnetUrl
                category = details["Category"]?.let(::findCategory) ?: category
                size = size ?: details["Total size"]?.let(::parseFileSizeToBytes)
                grabs = parseCount(details["Downloads"]) ?: grabs
                uploader = details["Uploaded By"]?.ifEmpty { null } ?: uploader
            }.build()
        }
    }

    /** The magnet link has the name of the torrent with all its dots and dashes. */
    private fun findExactTitle(title: String, magnetUrl: String): String {
        val name = magnetUrl.substringAfter("&dn=", "").substringBefore('&')
            .let { runCatching { it.decodeURLQueryComponent(plusIsSpace = true) }.getOrDefault("") }
            .trim()
        val isSame = name.isNotEmpty() && name.filter(Char::isLetterOrDigit).equals(title.filter(Char::isLetterOrDigit), true)
        return if (isSame) name else title
    }

    private fun findCategory(siteName: String): Category? =
        categories.entries.firstOrNull { it.value.isNotEmpty() && it.value.equals(siteName, ignoreCase = true) }?.key

    private suspend fun load(category: Category?, page: Int, vararg path: String): ProviderResult {
        val (body, error) = httpGet(httpClient) {
            url {
                takeFrom(baseUrl)
                appendPathSegments(*path, page.toString(), "")
            }
        }
        if (body == null) return error!!
        return try {
            parseResultsList(body, category, page)
        } catch (e: Exception) {
            ProviderResult.Error.UnexpectedPage(name, "The page of $name can't be read", e)
        }
    }

    private fun parseResultsList(html: String, category: Category?, page: Int): ProviderResult {
        return KtSoupParser.parse(html).use { document ->
            val rows = document.querySelectorAll("table.table-list tbody tr")
            val now = Clock.System.now()
            val torrents = rows.mapNotNull { extractRowDetails(it, category, now) }
            if (torrents.isEmpty()) {
                val isEmptyResult = rows.isEmpty() && html.contains("No results were returned", ignoreCase = true)
                return@use if (isEmptyResult) {
                    ProviderResult.Success(name, emptyList(), page = page)
                } else {
                    ProviderResult.Error.UnexpectedPage(name, "The page of $name has no list of torrents")
                }
            }
            val pageCount = document.querySelector(".pagination ul li.last a, .pagination li.last a")?.attr("href")
                ?.trim('/')
                ?.split('/')
                ?.lastOrNull()
                ?.toIntOrNull() ?: page

            ProviderResult.Success(
                providerName = name,
                torrents = torrents,
                page = page,
                totalTorrents = torrents.size * maxOf(page, pageCount),
                requiresResolution = true,
                hasMoreResults = page < pageCount,
            )
        }
    }

    private fun extractRowDetails(row: KtSoupElement, category: Category?, now: Instant): TorrentDescription? {
        val nameTd = row.querySelector("td.name") ?: return null
        val nameLink = nameTd.querySelector("a[href*=\"/torrent/\"]") ?: return null
        val path = nameLink.attr("href")?.let { TORRENT_PATH.find(it) } ?: return null
        val (id, slug) = path.destructured

        return TorrentDescription(
            provider = name,
            id = id,
            title = completeTitle(nameLink.textContent().trim(), slug),
            // The cell also contains the seeds, but behind the size.
            size = row.querySelector("td.size")?.textContent()?.let(::parseFileSizeToBytes),
            seeds = parseCount(row.querySelector("td.seeds")?.textContent()),
            leechers = parseCount(row.querySelector("td.leeches")?.textContent()),
            infoUrl = baseUrl + path.value,
            publishedAt = row.querySelector("td.coll-date")?.textContent()?.let { parse1337xDate(it, now) },
            category = category,
            providerCategory = nameTd.querySelector("a[href^=\"/sub/\"]")?.attr("href")?.split('/')?.getOrNull(2),
        )
    }
}

private val TORRENT_PATH = Regex("""/torrent/(\d+)/([^/?#]+)/?""")

/**
 * The visible title of long names ends with dots, and the missing end has the
 * quality and group. The link has all words, but only dashes between them.
 */
internal fun completeTitle(title: String, slug: String): String {
    val start = title.removeSuffix("...").removeSuffix("…")
    if (start.length == title.length) return title
    val known = start.count(Char::isLetterOrDigit)
    var position = 0
    var count = 0
    while (position < slug.length && count < known) {
        if (slug[position].isLetterOrDigit()) count++
        position++
    }
    val isSame = slug.take(position).filter(Char::isLetterOrDigit).equals(start.filter(Char::isLetterOrDigit), true)
    if (count < known || !isSame) return title
    val rest = slug.drop(position)
    val separator = if (' ' in start) ' ' else '.'
    // The last dash is most likely the one in front of the group.
    val group = rest.lastIndexOf('-')
    val end = if (group < 0) rest else rest.take(group).replace('-', separator) + rest.drop(group)
    // The cut may be right behind a separator.
    return if (start.last().isLetterOrDigit()) start + end else start + end.trimStart('-', separator)
}

private val DATE_WITH_YEAR = Regex("""([A-Za-z]{3})[a-z]*\.? (\d{1,2})[a-z]{2} '(\d{2})""")
private val DATE_WITH_HOUR = Regex("""(\d{1,2})(am|pm) ([A-Za-z]{3})[a-z]*\.? (\d{1,2})[a-z]{2}""")
private val TIME_ONLY = Regex("""^(\d{1,2}):(\d{2})(am|pm)$""")

/**
 * The older a torrent, the less exact its date: "9:05am", "10pm Dec. 26th" or
 * "Oct. 19th '21". The site doesn't say its time zone, so it may be off by some hours.
 */
internal fun parse1337xDate(text: String, now: Instant): Instant? {
    val value = text.trim()
    DATE_WITH_YEAR.find(value)?.destructured?.let { (month, day, year) ->
        return instantOf(2000 + year.toInt(), findMonth(month), day.toInt())
    }
    val today = now.toString().substringBefore('T').split('-').map(String::toInt)
    DATE_WITH_HOUR.find(value)?.destructured?.let { (hour, half, month, day) ->
        val time = formatTime(hour, "00", half)
        val date = instantOf(today[0], findMonth(month), day.toInt(), time) ?: return null
        // Without a year it's the latest one that isn't in the future.
        return if (date > now + 1.days) instantOf(today[0] - 1, findMonth(month), day.toInt(), time) else date
    }
    TIME_ONLY.find(value)?.destructured?.let { (hour, minute, half) ->
        val date = instantOf(today[0], today[1], today[2], formatTime(hour, minute, half)) ?: return null
        return if (date > now) date - 1.days else date
    }
    return null
}

private fun formatTime(hour: String, minute: String, half: String): String {
    val hours = hour.toInt() % 12 + if (half == "pm") 12 else 0
    return "${hours.toString().padStart(2, '0')}:$minute:00"
}
