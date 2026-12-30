package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.Url
import io.ktor.http.parameters
import io.ktor.http.takeFrom
import ktsoup.KtSoupElement
import torrentsearch.ProviderDefinition
import torrentsearch.internal.cell
import torrentsearch.internal.findMonth
import torrentsearch.internal.href
import torrentsearch.internal.instantOf
import torrentsearch.internal.localLink
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseHtml
import torrentsearch.internal.parseSize
import torrentsearch.internal.text
import torrentsearch.internal.titleOrText
import torrentsearch.internal.trackerTime
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.time.Instant

internal class BrowseProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    private val client: HttpClient,
    private val tsue: Boolean,
) : TrackerProvider(definition, enabled, config, options, categories) {
    private val origin = Url(baseUrl)
    private val filePath = Url(baseUrl + if (tsue) "/" else "/torrents.php").encodedPath

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        ensureLogin(client, options.login)?.let { return it }
        val params = parameters {
            append("page", query.page.toString())
            if (tsue) {
                if (!options.post) {
                    append("p", "torrents")
                    append("pid", options.pid.toString())
                }
                append("keywords", text)
                append("search_type", if (area == 1) "description" else options.searchType)
                append("sortOptions[sortBy]", "added")
                append("sortOptions[sortOrder]", "desc")
                if (options.filter) categories("cid[]", ids, CategoryEncoding.REPEATED)
            } else {
                append("action", "advanced")
                append("order_by", "time")
                append("order_way", "desc")
                append("title", if (area == 1) "" else text)
                if (area == 1) append("searchtext", text)
                categories("filter_cat", ids, CategoryEncoding.BRACKETS)
            }
            options.extra.forEach { (key, value) -> append(key, value) }
        }
        val reply = if (options.post) {
            httpPostForm(client, params) { url.takeFrom("$baseUrl/?p=torrents&pid=10") }
        } else {
            httpGet(client) {
                url.takeFrom(baseUrl + searchPath)
                url.parameters.appendAll(params)
            }
        }
        val body = reply.bodyOrElse { return it }
        return parseHtml(body).use { doc ->
            if (doc.querySelector("input[type=password]") != null) return@use login()
            val selector = when {
                !tsue -> "table#torrent_table tr.torrent"
                options.post -> "div.torrent-box, tr"
                else -> "div.torrent-box, table#torrents_table_classic tr, table#torrents_tables_classic tr"
            }
            val rows = doc.querySelectorAll(selector).mapNotNull { parse(it, query.category) }
            val items = if (options.post) rows.distinctBy { it.id } else rows
            if (items.isEmpty() && emptyMessages.none { body.contains(it, true) }) return@use unexpected()
            val more = doc.querySelectorAll("a[href*='page=']").any {
                val next = origin.localLink(it.attr("href"))?.parameters?.get("page")?.toIntOrNull()
                next != null && next > query.page
            }
            ProviderResult.Success(name, items, page = query.page, hasMoreResults = more)
        }
    }

    private fun file(href: String?): Url? {
        val link = origin.localLink(href) ?: return null
        if (link.encodedPath != filePath || link.parameters["action"] != "download") return null
        if (tsue && link.parameters["p"] != "torrents") return null
        return link.takeIf { (it.parameters[if (tsue) "tid" else "id"]?.toLongOrNull() ?: 0) > 0 }
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        return cookieDownload(file(torrent.torrentUrl)?.toString() ?: return null)
    }

    private fun parse(row: KtSoupElement, requested: Category?): TorrentDescription? {
        val link = row.querySelector(
            if (tsue) {
                "a[href*='action=details'], td.torrent_name > a"
            } else {
                "a[href*='torrents.php?id=']"
            },
        ) ?: return null
        val details = origin.localLink(link.attr("href")) ?: return null
        val download = file(row.href("a[href*='action=download']")) ?: return null
        val category = if (tsue) {
            origin.localLink(row.href("a[href*='cid=']"))?.parameters?.get("cid")?.toIntOrNull()
        } else {
            origin.localLink(row.href("a[href*='filter_cat']"))?.parameters?.names()
                ?.firstOrNull { it.startsWith("filter_cat[") }?.substringAfter('[')?.substringBefore(']')?.toIntOrNull()
        }
        fun value(column: Int, rel: String) = if (tsue) row.text("a[rel='$rel']") else row.cell(column)?.textContent()
        val free = row.querySelector(
            "img[src*='torrent_free'], img[src*='freedownload'], img[title='FREE!'], span[title*='Freeleech'], img[alt=Freeleech]",
        ) != null
        val date = row.querySelector("abbr[data-time]")?.attr("data-time")?.toLongOrNull()
            ?.let(Instant::fromEpochSeconds) ?: browseTime(row.cell(5)?.querySelector("span")?.titleOrText())
        return TorrentDescription(
            provider = name,
            title = link.textContent().trim().ifEmpty { link.titleOrText().ifEmpty { return null } },
            id = download.parameters[if (tsue) "tid" else "id"],
            infoUrl = details.toString(),
            torrentUrl = download.toString(),
            isPrivate = true,
            category = categoryFor(category, requested),
            providerCategory = category?.toString(),
            size = value(6, "torrent_size")?.let(::parseSize),
            grabs = parseCount(value(7, "times_completed")),
            seeds = parseCount(value(8, "torrent_seeders")),
            leechers = parseCount(value(9, "torrent_leechers")),
            publishedAt = date,
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            downloadFactor = if (free) 0.0 else 1.0,
        )
    }
}

private val monthDate = Regex("""([A-Za-z]{3}) (\d{1,2}) (\d{4}), (\d\d:\d\d)""")

private fun browseTime(value: String?): Instant? {
    if (value == null) return null
    val parts = monthDate.matchEntire(value)?.groupValues ?: return trackerTime(value, "Z")
    val month = findMonth(parts[1])
    return if (month == 0) null else instantOf(parts[3].toInt(), month, parts[2].toInt(), parts[4] + ":00")
}
