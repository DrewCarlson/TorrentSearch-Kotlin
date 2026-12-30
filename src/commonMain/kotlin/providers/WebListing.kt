package torrentsearch.providers

import io.ktor.http.parseQueryString
import ktsoup.KtSoupElement
import torrentsearch.internal.href
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseHtml
import torrentsearch.internal.parseSize
import torrentsearch.internal.titleOrText
import torrentsearch.models.TorrentDescription

internal fun wordpress(sorted: Boolean = false) = Endpoint("/", "s") {
    append("s", it.text)
    if (sorted) {
        append("orderby", "date")
        append("order", "DESC")
        append("post_type", "post")
    }
}

internal fun dataLife(
    path: String = "/index.php",
    latestPath: String? = null,
    charset: LegacyCharset? = null,
    categories: Boolean = false,
    imdb: Boolean = false,
    referer: String? = null,
    fallback: String? = null,
    extra: Map<String, String> = emptyMap(),
) = Endpoint(
    path,
    "story",
    category = if (categories) "catlist[]" else null,
    charset = charset,
    imdb = imdb,
    referer = referer,
    route = { if (latest) latestPath ?: path else path },
) { request ->
    if (!request.latest || latestPath == null) {
        append("do", "search")
        append("subaction", "search")
        append("story", request.text.ifEmpty { fallback ?: request.year })
        if (request.category.isNotEmpty()) request.category.split(',').forEach { append("catlist[]", it) }
        extra.forEach { (key, value) -> append(key, value) }
        if (request.imdb || (request.latest && !imdb && "titleonly" in extra)) set("titleonly", "0")
    }
}

internal enum class WebLink { DIRECT, HASH, DOWNLOAD_PATH, REDIRECT, CLIPBOARD }

private val noMatches = buildList {
    addAll(emptyMessages)
    addAll(emptyListings)
    add("No matching torrent records")
    add("couldn't find anything")
    add("no posts found")
}
private val swarmCount = Regex("[0-9,]+")
private val localizedSize = Regex("""([KMGT])o\b""", RegexOption.IGNORE_CASE)

internal class WebListing(
    private val row: String,
    private val title: String,
    private val info: String = title,
    private val file: String? = null,
    private val download: ((KtSoupElement, String?) -> String?)? = null,
    private val mode: WebLink = WebLink.DIRECT,
    private val stats: ListingStats = ListingStats(null, null, null),
    private val latestStats: ListingStats = stats,
    private val titleAttribute: String? = null,
    private val titleParameter: String? = null,
    private val attributeTitle: Boolean = false,
    private val matchWords: Boolean = false,
    private val paired: Boolean = false,
    private val detailTitle: Boolean = false,
) : Results {
    override fun DiscoveryProvider.parse(body: String, request: Lookup): List<TorrentDescription>? =
        parseHtml(body).use { doc ->
            val rows = doc.querySelectorAll(row)
            val fields = if (request.latest) latestStats else stats
            val matches = buildList {
                for (i in rows.indices step if (paired) 2 else 1) {
                    val item = rows[i]
                    val second = if (paired) rows.getOrNull(i + 1) else null
                    parseRow(item, second, fields)?.let(::add)
                }
            }
            if (matches.isEmpty() && noMatches.none { body.contains(it, true) }) return@use null
            if (!matchWords || request.latest || request.imdb) return@use matches
            val words = request.text.split(' ').filter(String::isNotEmpty)
            matches.filter { release -> words.all { release.title.contains(it, ignoreCase = true) } }
        }

    private fun DiscoveryProvider.parseRow(
        item: KtSoupElement,
        second: KtSoupElement?,
        fields: ListingStats,
    ): TorrentDescription? {
        val label = item.querySelector(title) ?: return null
        val name = if (titleParameter != null) {
            parseQueryString(label.attr("href").orEmpty().substringAfter('?'))[titleParameter] ?: label.titleOrText()
        } else if (titleAttribute != null) {
            label.attr(titleAttribute) ?: label.titleOrText()
        } else if (attributeTitle) {
            label.attr("title")?.takeIf { it.isNotBlank() }
                ?: label.querySelector(info)?.titleOrText() ?: label.textContent().trim()
        } else {
            label.textContent().trim()
        }
        val href = if (detailTitle) {
            item.querySelectorAll("a").firstOrNull {
                it.querySelector(title) != null
            }?.attr("href")
        } else {
            item.href(info) ?: second?.href(info)
        }
        val direct = file?.let { item.href(it) ?: second?.href(it) }
        val download = this@WebListing.download?.invoke(item, href) ?: when (mode) {
            WebLink.DOWNLOAD_PATH -> href?.replace("details.php?", "download.php?")
            WebLink.REDIRECT -> direct?.let { parseQueryString(it.substringAfter('?'))["url"] }
            else -> direct
        }
        val magnet = if (mode == WebLink.CLIPBOARD) {
            item.querySelector("a[data-clipboard-text]")?.attr("data-clipboard-text")
        } else {
            item.href("a[href^='magnet:?']") ?: second?.href("a[href^='magnet:?']")
        }
        val hash = href.takeIf { mode == WebLink.HASH }
        return release(name, href, download, magnet, hash) { readStats(second ?: item, fields) }
    }
}

private fun TorrentDescription.Builder.readStats(data: KtSoupElement, fields: ListingStats) {
    val raw = data.value(fields.size) ?: data.textContent()
    size = parseSize(localizedSize.replace(raw.replace('\u00a0', ' '), "$1B"))
        ?: if (fields.size != null) raw.toLongOrNull() else null
    seeds = data.count(fields.seeds)
    leechers = if (fields.seeds != null && fields.seeds == fields.leechers) {
        swarmCount.findAll(data.value(fields.seeds).orEmpty()).drop(1).firstOrNull()?.value?.let(::parseCount)
    } else {
        data.count(fields.leechers)
    }
    grabs = data.count(fields.grabs)
    val date = fields.date?.let { data.querySelector(it) }
    publishedAt = listingTime(date?.attr("title"), fields.offset)
        ?: listingTime(data.value(fields.date), fields.offset)
}
