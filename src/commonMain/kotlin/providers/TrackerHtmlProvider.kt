package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.http.*
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.ProviderDefinition
import torrentsearch.internal.*
import torrentsearch.models.*

internal class TrackerHtmlProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    private val client: HttpClient,
    private val xbtt: Boolean,
) : TrackerProvider(definition, enabled, config, options, categories) {
    private val origin = Url(baseUrl)
    private val filePath = Url("$baseUrl/download.php").encodedPath
    private val rows = when {
        xbtt -> "tr.ttable"
        options.layout == Layout.CARDS -> "div.torrents > div > div.torrent-table-sub-info"
        options.layout == Layout.HD_CHINA -> "table.torrent_list > tbody > tr, table.torrent_list > tr"
        else -> "table.torrents > tbody > tr, table.torrents > tr"
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (!hasCookies || !torrent.provider.equals(name, true)) return null
        val file = fileLink(torrent.torrentUrl) ?: return null
        return DownloadRequest(file.toString(), mapOf(HttpHeaders.Cookie to cookieHeader, HttpHeaders.UserAgent to userAgent))
    }

    private fun fileLink(href: String?): Url? {
        val file = origin.localLink(href) ?: return null
        val path = file.encodedPath
        if (xbtt) {
            if (!path.startsWith("$filePath/") || file.segments.any { it == ".." || '/' in it || '\\' in it }) return null
        } else if (path != filePath || (file.parameters["id"].isNullOrBlank() && file.parameters["hash"].isNullOrBlank())) {
            return null
        }
        return file
    }

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        if (!hasCookies) return login()
        if (options.special.isEmpty()) return loadPage(searchPath, query, text, area, ids)
        val (special, regular) = ids.partition { it in options.special }
        if (ids.isNotEmpty() && regular.isEmpty()) return loadPage("/special.php", query, text, area, special)
        val first = loadPage(searchPath, query, text, area, regular)
        if (first !is ProviderResult.Success || (ids.isNotEmpty() && special.isEmpty())) return first
        val second = loadPage("/special.php", query, text, area, special)
        if (second !is ProviderResult.Success) return second
        val items = (first.torrents + second.torrents).distinctBy { it.id }.sortedByDescending { it.publishedAt }
        return ProviderResult.Success(
            name, items, page = query.page, hasMoreResults = first.hasMoreResults || second.hasMoreResults,
        )
    }

    private suspend fun loadPage(
        path: String, query: TorrentQuery, text: String, area: Int, ids: List<Int>,
    ): ProviderResult {
        val (body, error) = httpGet(client) {
            url.takeFrom(baseUrl + path)
            parameter("search", text)
            parameter("page", query.page - 1)
            if (xbtt) xbttParams(ids) else nexusParams(ids, area)
        }
        if (body == null) return error!!
        return KtSoupParser.parse(body).use { document ->
            if (document.querySelector("input[type=password], form[action*=takelogin]") != null) return@use login()
            val candidates = document.querySelectorAll(rows)
            var filtered = false
            val items = candidates.mapNotNull { row ->
                if (xbtt && (row.querySelector("font[color=blue]") != null || "*TCG*" in row.textContent())) {
                    filtered = true
                    null
                } else description(row, query.category)
            }
            if (items.isEmpty() && !filtered && emptyMessages.none { body.contains(it, true) }) return@use unexpected()
            val more = document.querySelectorAll("a[href*='page=']").any {
                val page = origin.localLink(it.attr("href"))?.parameters?.get("page")?.toIntOrNull()
                page != null && page >= query.page
            }
            ProviderResult.Success(name, items, page = query.page, hasMoreResults = more)
        }
    }

    private fun HttpRequestBuilder.xbttParams(ids: List<Int>) {
        for (id in ids) parameter("filter_cat[$id]", 1)
        parameter("incldead", 1)
        parameter("titleonly", 1)
        parameter("nonboolean", 0)
        parameter("sort", "added")
        parameter("d", "DESC")
    }

    private fun HttpRequestBuilder.nexusParams(ids: List<Int>, area: Int) {
        val prefix = searchParams.getValue(SearchParam.CATEGORY)
        for (id in ids) {
            if (prefix == "cat[]") parameter(prefix, id) else parameter("$prefix$id", 1)
        }
        parameter("incldead", 0)
        parameter("spstate", 0)
        parameter("search_area", area)
        parameter("search_mode", 0)
        if (options.layout != Layout.AZUSA) parameter("notnewword", 1)
        if (options.sort) {
            parameter("sort", 4)
            parameter("type", "desc")
        }
        options.extra.forEach { (key, value) -> parameter(key, value) }
    }

    private fun description(row: KtSoupElement, requested: Category?): TorrentDescription? {
        val link = row.querySelector("a[title][href*='details.php?id='], a[title][href*='detailsgame.php?id=']")
            ?: row.querySelector("a[href*='details.php?id='], a[href*='detailsgame.php?id=']") ?: return null
        val details = origin.localLink(link.attr("href")) ?: return null
        val id = details.parameters["id"]?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        val href = if (options.deriveDownload) "download.php?id=$id" else row.href("a[href*='download.php']")
        val file = fileLink(href) ?: return null
        val category = if (options.layout == Layout.OPEN_CD) openCdCategories[row.cell(1)?.attr("title")] ?: 9
            else origin.localLink(row.href("a[href*='cat=']"))?.parameters?.get("cat")?.toIntOrNull()
        val stats = row.readStats(options.layout, xbtt)
        val (down, up) = row.multipliers(xbtt)
        return TorrentDescription(
            provider = name,
            title = link.titleOrText().ifEmpty { return null },
            id = id.toString(),
            isPrivate = true,
            infoUrl = details.toString(),
            torrentUrl = file.toString(),
            category = categoryFor(category, requested),
            providerCategory = category?.toString(),
            size = stats.size?.let(::parseSize),
            seeds = parseCount(stats.seeds),
            leechers = parseCount(stats.leeches),
            grabs = if (stats.grabs == "Never") 0 else parseCount(stats.grabs),
            fileCount = parseCount(stats.files),
            publishedAt = trackerTime(stats.date, if (xbtt) "Z" else "+08:00"),
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            downloadFactor = down,
            uploadFactor = up,
        )
    }
}

private val emptyMessages = listOf("No torrents found", "No results", "Nothing found", "没有种子", "没有找到", "沒有找到")

private val openCdCategories = mapOf(
    "华语流行" to 2, "古典音乐" to 3, "民族音乐" to 11, "原声配乐" to 4,
    "泛摇滚乐" to 5, "爵士乡村" to 8, "新世纪" to 12, "舞曲" to 13,
    "电子" to 14, "民谣" to 15, "独立" to 16, "嘻哈" to 17,
    "音乐剧" to 18, "乡村(Country)" to 19, "另类(Alternative)" to 20, "世界音樂(World)" to 21,
    "其它类型" to 9,
)
