package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.parameters
import io.ktor.http.takeFrom
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.CategoryFiltering
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.href
import torrentsearch.internal.localLink
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseMailDate
import torrentsearch.internal.parseSize
import torrentsearch.internal.titleOrText
import torrentsearch.internal.trackerTime
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.time.Instant

internal enum class Thanks { TORRENT, HASH, CHECK, PATH }
internal enum class FileLink { DIRECT, BY_ID, BY_TORRENT, BY_HASH, DETAILS }
internal class Listing(
    val row: String,
    val details: String,
    val stats: ListingStats,
    val title: String? = null,
    val file: FileLink = FileLink.DIRECT,
    val thanks: Thanks? = null,
    val free: String? = null,
    val optionalCookies: Boolean = false,
    val reverseDetails: Boolean = false,
) {
    val deferred = thanks != null || file == FileLink.DETAILS
}

internal class ListingStats(
    val size: String?,
    val seeds: String?,
    val leechers: String?,
    val grabs: String? = null,
    val date: String? = null,
    val offset: String = "Z",
)

private const val DOWNLOAD_SELECTOR =
    "a[href*='download'], a[href*='dl.php'], a[href*='/dl/'], a[href*='/dl?'], a.tr-dl"
private val filePath = Regex("""(?:^|/)(?:dl|download(?:_ssl|-torrent-\d+)?)(?:\.php)?(?:/|$|-)""")
private val hashPattern = Regex("""[a-fA-F0-9]{40}""")
private val number = Regex("""\d+""")
private val categoryKey = Regex("""(?:filter_cat|c|cat)\[?(\d+)""")
private val localTime = Regex("""(\d\d)[./-](\d\d)[./-](\d{4})[, ]+(\d\d:\d\d(?::\d\d)?)""")
private val shortDate = Regex("""(\d{4}-\d\d-\d\d)\s*(\d\d:\d\d(?::\d\d)?)""")

internal fun listingTime(value: String?, offset: String): Instant? {
    val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    if (text.length == 10) text.toLongOrNull()?.let { return Instant.fromEpochSeconds(it) }
    if (text.length == 13) text.toLongOrNull()?.let { return Instant.fromEpochMilliseconds(it) }
    trackerTime(text, offset)?.let { return it }
    shortDate.find(text)?.let { return trackerTime(it.value, offset) }
    val fields = localTime.find(text)?.groupValues ?: return parseMailDate(text)
    return trackerTime("${fields[3]}-${fields[2]}-${fields[1]} ${fields[4]}", offset)
}

private fun KtSoupElement.field(selector: String): KtSoupElement? {
    if (selector == ":row") return this
    if (!selector.startsWith("title:")) return querySelector(selector)
    val label = selector.removePrefix("title:")
    return querySelectorAll("[title]").firstOrNull { it.attr("title") == label }
}

internal fun KtSoupElement.value(selector: String?): String? {
    val element = field(selector ?: return null) ?: return null
    return element.attr("data-ts_text") ?: element.attr("data-sort-value") ?: element.attr("data-tor-date")
        ?: element.attr("datetime") ?: element.attr("data-time") ?: element.textContent().trim()
}

internal fun KtSoupElement.count(selector: String?): Int? {
    val raw = value(selector) ?: return null
    return parseCount(raw) ?: number.find(raw.replace(",", ""))?.value?.toIntOrNull()
}

internal class ListingProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    client: HttpClient,
    route: SearchRoute,
    private val listing: Listing,
) : ClassicProvider(definition, enabled, config, options, categories, client, route) {
    private val directory = Url(baseUrl + searchPath.substringBeforeLast('/'))
    private val public = access == ProviderAccess.PUBLIC

    private fun local(href: String?): Url? =
        if (href?.startsWith('/') == true) origin.localLink(href) else directory.localLink(href)

    private fun file(href: String?): Url? {
        val link = local(href) ?: return null
        if (link.segments.any { it == ".." || '/' in it || '\\' in it }) return null
        return link.takeIf {
            filePath.containsMatchIn(it.encodedPath) ||
                (it.encodedPath.endsWith("/torrents.php") && it.parameters["action"] == "download")
        }
    }

    private suspend fun authenticate(): ProviderResult.Error? =
        if (public && username == null) null else ensureLogin(client, options.login)

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        val url = file(torrent.torrentUrl)?.toString() ?: return null
        return cookieDownload(url) ?: if (public) DownloadRequest(url) else null
    }

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        authenticate()?.let { return it }
        val fields = route.parameters(text, ids, query, area != 0)
        val headers = if (route.csrf) {
            val token = config.credentials.csrfToken?.takeIf { it.isNotBlank() } ?: return login()
            mapOf("X-CSRF-Token" to token)
        } else {
            emptyMap()
        }
        val html = browse(fields, headers).bodyOrElse { return it }
        return KtSoupParser.parse(html).use { doc ->
            val matches = doc.querySelectorAll(listing.row).mapNotNull { parse(it, query.category) }
            if (matches.isEmpty()) {
                if (doc.querySelector("input[type=password]") != null) return@use login()
                if (emptyMessages.none { html.contains(it, true) } && emptyListings.none { html.contains(it, true) }) {
                    return@use unexpected()
                }
            }
            val localFilter = definition.categoryFiltering(query.category ?: Category.ALL) == CategoryFiltering.LOCAL
            val items = matches.asSequence()
                .filter { !localFilter || it.providerCategory?.toIntOrNull() in ids }
                .distinctBy { it.id }
                .toList()
            val key = route.paging.key
            val index = fields[key]?.toLongOrNull() ?: 0
            val more = doc.querySelectorAll("a[href*='$key=']").any {
                (local(it.attr("href"))?.parameters?.get(key)?.toLongOrNull() ?: -1) > index
            }
            ProviderResult.Success(
                name,
                items,
                page = query.page,
                pageSize = resultsPerPage,
                requiresResolution = listing.deferred,
                hasMoreResults = more,
            )
        }
    }

    private fun parse(row: KtSoupElement, requested: Category?): TorrentDescription? {
        val anchor = row.querySelector(listing.details) ?: return null
        val action = anchor.attr("onclick")
        val href = when {
            listing.file == FileLink.BY_HASH -> "torrents/" + (hashPattern.find(action.orEmpty())?.value ?: return null)

            listing.reverseDetails -> anchor.attr("href")?.replace("download.php?", "index.php?page=torrent-details&")

            anchor.attr("href").isNullOrBlank() && action != null ->
                "details.php?id=" + (number.find(action)?.value ?: return null)

            else -> anchor.attr("href")
        }
        val info = local(href) ?: return null
        val titleNode = listing.title?.let { row.querySelector(it) } ?: anchor
        val title = titleNode.titleOrText().ifBlank { anchor.titleOrText() }.ifBlank { return null }
        val params = info.parameters
        val id =
            params["torrentid"] ?: params["t"] ?: params["id"] ?: info.encodedPath.trimEnd('/').substringAfterLast('/')
        if (id.isBlank()) return null
        val direct = when (listing.file) {
            FileLink.BY_ID -> file("download.php?id=" + id.encodeURLParameter())
            FileLink.BY_TORRENT -> file("download.php?torrent=" + id.encodeURLParameter() + "&ssl=1")
            FileLink.BY_HASH -> file("download.php?id=$id&f=" + title.encodeURLParameter() + ".torrent")
            FileLink.DETAILS -> null
            FileLink.DIRECT -> row.querySelectorAll(DOWNLOAD_SELECTOR).firstNotNullOfOrNull { file(it.attr("href")) }
        }
        if (direct == null && !listing.deferred) return null
        val category = categoryId(row)
        val stats = listing.stats
        val size = row.value(stats.size)?.replace('\u00a0', ' ')
        val date = stats.date?.let { row.field(it) }
        val free = listing.free?.let { row.querySelector(it) != null }
        val magnet = row.href("a[href^='magnet:?']")
        return TorrentDescription(
            provider = name, title = title, id = direct?.parameters?.get("id") ?: id,
            infoUrl = info.toString(), torrentUrl = direct?.takeUnless { listing.deferred }?.toString(),
            magnetUrl = magnet?.takeUnless { listing.deferred },
            isPrivate = !public || hasCookies || currentSession.formCookies.isNotEmpty(),
            hash = normalizeInfoHash(id) ?: magnet?.let(::findInfoHash),
            category = categoryFor(category, requested), providerCategory = category?.toString(),
            size = size?.toLongOrNull() ?: size?.let(::parseSize) ?: parseSize(row.textContent()),
            seeds = row.count(stats.seeds), leechers = row.count(stats.leechers), grabs = row.count(stats.grabs),
            publishedAt =
            listingTime(date?.attr("title"), stats.offset) ?: listingTime(row.value(stats.date), stats.offset),
            minimumRatio = options.minimumRatio, minimumSeedMinutes = options.seedMinutes,
            downloadFactor = free?.let { if (it) 0.0 else 1.0 },
        )
    }

    private fun categoryId(row: KtSoupElement): Int? {
        val link = local(
            row.href(
                "a[href*='cat='], a[href*='viewforum'], a[href*='filter_cat'], a[href*='category='], a[href*='/torrent-category-']",
            ),
        ) ?: return null
        if ("/torrent-category-" in link.encodedPath) {
            return link.encodedPath.substringAfter("/torrent-category-").substringBefore('/').toIntOrNull()
        }
        val params = link.parameters
        return (params["cat"] ?: params["category"] ?: params["f"])?.substringBefore(';')?.toIntOrNull()
            ?: params.names().firstNotNullOfOrNull { categoryKey.find(it)?.groupValues?.get(1)?.toIntOrNull() }
    }

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult {
        if (!listing.deferred) return super.resolve(torrents)
        return resolveDownloads(torrents) { item ->
            val details = local(item.infoUrl) ?: return@resolveDownloads null to unexpected()
            val id = item.id ?: return@resolveDownloads null to unexpected()
            if (listing.thanks != null && !config.allowTrackerThanks) {
                return@resolveDownloads null to
                    ProviderResult.Error.InvalidQueryError(name, "$name requires opt-in tracker thanks")
            }
            authenticate()?.let { return@resolveDownloads null to it }
            if (route.csrf && config.credentials.csrfToken.isNullOrBlank()) return@resolveDownloads null to login()
            if (listing.thanks != null) {
                val failure = currentSession.thanks.sendOnce(id) { acknowledge(details, id, listing.thanks) }
                if (failure != null) return@resolveDownloads null to failure
            }
            val target = if (listing.thanks == Thanks.CHECK) {
                Url("$baseUrl/index.php?page=downloadcheck&id=" + id.encodeURLParameter())
            } else {
                details
            }
            val body = httpGet(client) { url.takeFrom(target) }.bodyOrElse { return@resolveDownloads null to it }
            val result = KtSoupParser.parse(body).use { doc ->
                doc.querySelectorAll(DOWNLOAD_SELECTOR).firstNotNullOfOrNull { link ->
                    val href = link.attr("href") ?: return@firstNotNullOfOrNull null
                    val url = file(href.replace("index.php?page=downloadcheck&id=", "download.php?id="))
                    url?.takeIf { it.parameters["id"] == null || it.parameters["id"] == id || listing.thanks == null }
                }
            } ?: return@resolveDownloads null to unexpected()
            item.toBuilder().apply { torrentUrl = result.toString() }.build() to null
        }
    }

    private suspend fun acknowledge(details: Url, id: String, kind: Thanks): ProviderResult.Error? {
        val path = when (kind) {
            Thanks.PATH -> {
                if (!details.encodedPath.startsWith("/torrents/")) return unexpected()
                details.encodedPath.trimEnd('/') + "/thanks"
            }

            Thanks.TORRENT -> "/takethanks.php"

            else -> "/thanks.php"
        }
        val fields = parameters {
            when (kind) {
                Thanks.TORRENT -> append("torrentid", id)

                Thanks.HASH, Thanks.CHECK -> {
                    append("infohash", id)
                    append("thanks", "1")
                    if (kind == Thanks.CHECK) append("rndval", "1487013827343")
                }

                Thanks.PATH -> Unit
            }
        }
        return httpPostForm(client, fields) {
            url.takeFrom(baseUrl + path)
            if (route.csrf) headers["X-CSRF-Token"] = config.credentials.csrfToken.orEmpty()
        }.error
    }
}

internal val emptyListings = listOf("ничего не найдено", "нет результатов", "Keine Treffer", "no matches found")
