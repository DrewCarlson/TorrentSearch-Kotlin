package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.takeFrom
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.ProviderDefinition
import torrentsearch.internal.cell
import torrentsearch.internal.href
import torrentsearch.internal.localLink
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseSize
import torrentsearch.internal.titleOrText
import torrentsearch.internal.trackerTime
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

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
    private val filePath = Url(
        baseUrl + if (options.layout == Layout.MEDIA) {
            "/download"
        } else {
            "/download.php"
        },
    ).encodedPath
    private val rows = when {
        xbtt -> "tr.ttable"
        options.layout == Layout.VIDEO -> "div.group_content"
        options.layout == Layout.MEDIA -> "div.mitem"
        options.layout == Layout.INFO -> "div.w-full"
        options.layout == Layout.SLUG -> "tr"
        options.layout == Layout.CARDS -> "div.torrents > div > div.torrent-table-sub-info"
        options.layout == Layout.HD_CHINA -> "table.torrent_list > tbody > tr, table.torrent_list > tr"
        else -> "table.torrents > tbody > tr, table.torrents > tr"
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (!torrent.provider.equals(name, true)) return null
        val file = fileLink(torrent.torrentUrl) ?: return null
        val request = cookieDownload(file.toString()) ?: return null
        if (options.layout != Layout.DOWNLOAD_FORM) return request
        val headers = request.headers + (HttpHeaders.Referrer to baseUrl + searchPath)
        return DownloadRequest(request.url, headers, HttpMethod.Post)
    }

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult {
        if (!options.resolveDetails) return super.resolve(torrents)
        return resolveDownloads(torrents) { item ->
            val details = origin.localLink(item.infoUrl)
            if (details == null || details.encodedPath != Url("$baseUrl/details.php").encodedPath ||
                item.id == null || details.parameters["id"] != item.id
            ) {
                return@resolveDownloads null to unexpected()
            }
            ensureLogin(client, options.login)?.let { return@resolveDownloads null to it }
            val body = httpGet(client) { url.takeFrom(details) }.bodyOrElse { return@resolveDownloads null to it }
            KtSoupParser.parse(body).use { doc ->
                if (doc.querySelector("input[type=password]") != null) return@use null to login()
                val file = doc.querySelectorAll("a[href*='download.php?id=']").firstNotNullOfOrNull { link ->
                    fileLink(link.attr("href"))?.takeIf { it.parameters["id"] == item.id }
                } ?: return@use null to unexpected()
                item.toBuilder().apply { torrentUrl = file.toString() }.build() to null
            }
        }
    }

    private fun fileLink(href: String?): Url? {
        val file = origin.localLink(href) ?: return null
        val path = file.encodedPath
        if (xbtt) {
            if (!path.startsWith("$filePath/") ||
                file.segments.any { it == ".." || '/' in it || '\\' in it }
            ) {
                return null
            }
        } else if (path != filePath ||
            (file.parameters["id"].isNullOrBlank() && file.parameters["hash"].isNullOrBlank())
        ) {
            return null
        }
        return file
    }

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        ensureLogin(client, options.login)?.let { return it }
        if (options.special.isEmpty()) return loadPage(searchPath, query, text, area, ids)
        val special = mutableListOf<Int>()
        val regular = mutableListOf<Int>()
        for (id in ids) {
            if (id in options.special) special.add(id) else regular.add(id)
        }
        if (ids.isNotEmpty() && regular.isEmpty()) return loadPage(options.specialPath, query, text, area, special)
        val first = loadPage(searchPath, query, text, area, regular)
        if (first !is ProviderResult.Success || (ids.isNotEmpty() && special.isEmpty())) return first
        val second = loadPage(options.specialPath, query, text, area, special)
        if (second !is ProviderResult.Success) return second
        val items = (first.torrents + second.torrents).distinctBy { it.id }.sortedByDescending { it.publishedAt }
        return ProviderResult.Success(
            name,
            items,
            page = query.page,
            hasMoreResults = first.hasMoreResults || second.hasMoreResults,
        )
    }

    private suspend fun loadPage(
        path: String,
        query: TorrentQuery,
        text: String,
        area: Int,
        ids: List<Int>,
    ): ProviderResult {
        val body = httpGet(client) {
            url.takeFrom(baseUrl + path)
            parameter(searchParams.getValue(SearchParam.QUERY), text)
            parameter("page", query.page - 1)
            if (xbtt) xbttParams(ids) else nexusParams(ids, area)
        }.bodyOrElse { return it }
        return KtSoupParser.parse(body).use { document ->
            if (document.querySelector("input[type=password], form[action*=takelogin]") != null) return@use login()
            val candidates = document.querySelectorAll(rows)
            var filtered = false
            val matches = candidates.mapNotNull { row ->
                if (xbtt && (row.querySelector("font[color=blue]") != null || "*TCG*" in row.textContent())) {
                    filtered = true
                    null
                } else {
                    description(row, query.category)
                }
            }
            val items = if (options.layout == Layout.INFO) matches.distinctBy { it.id } else matches
            if (items.isEmpty() && !filtered && emptyMessages.none { body.contains(it, true) }) return@use unexpected()
            val more = document.querySelectorAll("a[href*='page=']").any {
                val page = origin.localLink(it.attr("href"))?.parameters?.get("page")?.toIntOrNull()
                page != null && page >= query.page
            }
            ProviderResult.Success(
                name,
                items,
                page = query.page,
                hasMoreResults = more,
                requiresResolution = options.resolveDetails,
            )
        }
    }

    private fun HttpRequestBuilder.xbttParams(ids: List<Int>) {
        url.parameters.categories("filter_cat", ids, CategoryEncoding.BRACKETS)
        parameter("incldead", 1)
        parameter("titleonly", 1)
        parameter("nonboolean", 0)
        parameter("sort", "added")
        parameter("d", "DESC")
    }

    private fun HttpRequestBuilder.nexusParams(ids: List<Int>, area: Int) {
        searchParams[SearchParam.CATEGORY]?.let { key ->
            val encoding = if (key == "cat[]" || key == "cat=") CategoryEncoding.REPEATED else CategoryEncoding.PREFIX
            url.parameters.categories(key.removeSuffix("="), ids, encoding)
        }
        parameter("incldead", options.includeDead)
        parameter("spstate", 0)
        parameter("search_area", area)
        if (options.searchMode) parameter("search_mode", 0)
        if (options.layout != Layout.AZUSA) parameter("notnewword", 1)
        if (options.sort) {
            parameter("sort", 4)
            parameter("type", "desc")
        }
        options.extra.forEach { (key, value) -> parameter(key, value) }
    }

    private fun description(row: KtSoupElement, requested: Category?): TorrentDescription? {
        val link = when (options.layout) {
            Layout.MEDIA -> row.querySelector(".mtop a[href^='t-']")

            Layout.SLUG -> row.querySelector("td.name a[href*='-torrent-']")

            Layout.VIDEO -> row.querySelector("a.video_name_str")

            Layout.DOWNLOAD_FORM -> row.querySelector("a[onmouseover*='details.php?id='], a[href*='details.php?id=']")

            else -> row.querySelector("a[title][href*='details.php?id='], a[title][href*='detailsgame.php?id=']")
                ?: row.querySelector("a[href*='details.php?id='], a[href*='detailsgame.php?id=']")
        } ?: return null
        val details = origin.localLink(link.attr("href"))
        val href = when (options.layout) {
            Layout.MEDIA -> row.href("a[href*='download?id=']")
            Layout.DOWNLOAD_FORM -> row.querySelector("form[action*='download.php?id=']")?.attr("action")
            else -> row.href("a[href*='download.php']")
        }
        val direct = fileLink(href)
        val rawId = when (options.layout) {
            Layout.SLUG -> details?.encodedPath?.substringAfterLast("-torrent-")?.substringBefore('.')
            Layout.DOWNLOAD_FORM, Layout.MEDIA -> direct?.parameters?.get("id")
            else -> details?.parameters?.get("id") ?: direct?.parameters?.get("id")
        }
        val id = rawId?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        if (details == null && options.layout != Layout.DOWNLOAD_FORM) return null
        val file = when {
            options.resolveDetails -> null
            options.deriveDownload -> Url("$baseUrl/download.php?id=$id")
            else -> direct ?: return null
        }
        val category = when (options.layout) {
            Layout.OPEN_CD -> openCdCategories[row.cell(1)?.attr("title")] ?: 9

            Layout.MEDIA -> row.querySelector(".mcontent")?.attr("style")?.substringBefore(".png")
                ?.substringAfterLast('/')?.toIntOrNull()

            Layout.INFO -> origin.localLink(row.href("a[href*='cat[]']"))?.parameters?.get("cat[]")?.toIntOrNull()

            else -> origin.localLink(row.href("a[href*='cat=']"))?.parameters?.get("cat")?.toIntOrNull()
        }
        val hitAndRun = options.hitAndRun?.takeIf { row.querySelector("img.hitandrun, img[title='H&R']") != null }
        val stats = row.readStats(options.layout, xbtt)
        val factors = row.multipliers(xbtt)
        return TorrentDescription(
            provider = name,
            title = link.titleOrText().ifEmpty { return null },
            id = id.toString(),
            isPrivate = true,
            infoUrl = if (options.layout == Layout.DOWNLOAD_FORM) "$baseUrl/details.php?id=$id" else details.toString(),
            torrentUrl = file?.toString(),
            category = categoryFor(category, requested),
            providerCategory = category?.toString(),
            size = stats.size?.let(::parseSize),
            seeds = parseCount(stats.seeds),
            leechers = parseCount(stats.leeches),
            grabs = if (stats.grabs == "Never") 0 else parseCount(stats.grabs),
            fileCount = parseCount(stats.files),
            publishedAt = trackerTime(stats.date, if (xbtt) "Z" else "+08:00"),
            minimumRatio = hitAndRun?.minimumRatio ?: options.minimumRatio,
            minimumSeedMinutes = hitAndRun?.seedMinutes ?: options.seedMinutes,
            downloadFactor = factors.download,
            uploadFactor = factors.upload,
        )
    }
}

internal val emptyMessages = listOf("No torrents found", "No results", "Nothing found", "没有种子", "没有找到", "沒有找到")

private val openCdCategories = mapOf(
    "华语流行" to 2, "古典音乐" to 3, "民族音乐" to 11, "原声配乐" to 4,
    "泛摇滚乐" to 5, "爵士乡村" to 8, "新世纪" to 12, "舞曲" to 13,
    "电子" to 14, "民谣" to 15, "独立" to 16, "嘻哈" to 17,
    "音乐剧" to 18, "乡村(Country)" to 19, "另类(Alternative)" to 20, "世界音樂(World)" to 21,
    "其它类型" to 9,
)
