package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.ProviderDefinition
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.int
import torrentsearch.internal.localLink
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.obj
import torrentsearch.internal.objects
import torrentsearch.internal.parseJson
import torrentsearch.internal.text
import torrentsearch.internal.trackerTime
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

internal class GazelleProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    private val client: HttpClient,
    private val api: ApiOptions,
) : TrackerProvider(definition, enabled, config, options, categories) {
    private val origin = Url(baseUrl)
    private val downloadPath = if (api.auth == ApiAuth.SESSION) "/torrents.php" else "/ajax.php"

    private fun authHeaders(): Map<String, String> = when (api.auth) {
        ApiAuth.RAW -> mapOf(HttpHeaders.Authorization to checkNotNull(apiKey))
        ApiAuth.TOKEN -> mapOf(HttpHeaders.Authorization to "token " + checkNotNull(apiKey))
        ApiAuth.HEADER -> mapOf("X-Api-Key" to checkNotNull(apiKey))
        else -> emptyMap()
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        val file = origin.localLink(torrent.torrentUrl) ?: return null
        if (api.auth != ApiAuth.HEADER &&
            !file.matchesFile(Url(baseUrl + downloadPath).encodedPath, torrent.id)
        ) {
            return null
        }
        if (api.auth == ApiAuth.SESSION) return cookieDownload(file.toString())
        val key = apiKey ?: return null
        if (api.auth == ApiAuth.QUERY) {
            val url = URLBuilder(file).apply { parameters["apikey"] = key }
            return DownloadRequest(url.buildString())
        }
        return DownloadRequest(file.toString(), authHeaders())
    }

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        if (api.auth == ApiAuth.SESSION) {
            ensureLogin(client, options.login)?.let { return it }
        } else if (apiKey == null) {
            return login()
        }
        val body = httpGet(client) {
            url.takeFrom(baseUrl + searchPath)
            headers[HttpHeaders.Accept] = "application/json"
            authHeaders().forEach { (key, value) -> headers[key] = value }
            val endpoint = api.auth == ApiAuth.HEADER
            parameter(if (endpoint) "endpoint" else "action", "browse")
            parameter("order_by", "time")
            parameter("order_way", "desc")
            parameter("page", query.page)
            if (api.flat) parameter("group_results", 0)
            if (api.auth == ApiAuth.QUERY) parameter("apikey", apiKey)
            if (endpoint) {
                parameter("limit", pageSize(query.limit))
                url.parameters.categories("filter_cat", ids, CategoryEncoding.CSV)
            } else if (options.filter) {
                url.parameters.categories("filter_cat", ids, CategoryEncoding.BRACKETS)
            }
            val tmdb = query.tmdbId?.takeIf { it > 0 && api.tmdb }
            if (tmdb != null && !endpoint) parameter("tmdb", tmdb)
            if (endpoint && tmdb != null && area == 0) {
                parameter("searchstr", tmdb)
            } else if (text.isNotEmpty()) {
                parameter(
                    if (area != 0 &&
                        api.catalogueNumber
                    ) {
                        "cataloguenumber"
                    } else {
                        "searchstr"
                    },
                    text,
                )
            }
            options.extra.forEach { (key, value) -> parameter(key, value) }
        }.bodyOrElse { return it }
        val root = parseJson(body) as? JsonObject ?: return unexpected()
        if (root.text("status") == "failure" || root.text("error") != null) return login()
        val response = root.obj("response") ?: return unexpected()
        val rows = response["results"] as? JsonArray ?: return unexpected()
        val items = buildList {
            for (row in rows) {
                val group = row as? JsonObject ?: continue
                if (group.text("groupName") == "wrong-creds") return login()
                val torrents = group.objects("torrents")
                if (torrents.isNullOrEmpty()) {
                    description(group, group.obj("group") ?: group, query.category)?.let(::add)
                } else {
                    for (torrent in torrents) description(torrent, group, query.category)?.let(::add)
                }
            }
        }
        if (rows.isNotEmpty() && items.isEmpty()) return unexpected()
        val limit = if (api.auth == ApiAuth.HEADER) pageSize(query.limit) else resultsPerPage
        return ProviderResult.Success(
            name,
            if (options.filter ||
                ids.isEmpty()
            ) {
                items
            } else {
                items.filter { it.providerCategory?.toIntOrNull() in ids }
            },
            page = query.page,
            pageSize = limit,
            hasMoreResults = hasNextPage(query.page, limit, rows.size, lastPage = response.int("pages")),
        )
    }

    private fun description(row: JsonObject, group: JsonObject, requested: Category?): TorrentDescription? {
        val id = row.long("torrentId")?.takeIf { it > 0 } ?: return null
        val groupId = group.long("groupId")
        val category = row.int("categoryId") ?: group.int("categoryId") ?: group.int("categoryID")
            ?: api.categoryNames[row.text("category") ?: group.text("category")]
        val name = row.text("fileName") ?: row.text("releaseName") ?: row.text("release")
            ?: group.text("groupName")?.let { title ->
                val artist = group.text("artist")
                val edition = listOfNotNull(row.text("format"), row.text("encoding"), row.text("media"))
                buildString {
                    if (artist != null) append("$artist - ")
                    append(title)
                    group.int("groupYear")?.takeIf { it > 0 }?.let { append(" ($it)") }
                    if (edition.isNotEmpty()) append(edition.joinToString(" ", " [", "]"))
                }
            } ?: return null
        val details = origin.localLink(row.text("detailsUrl"))?.toString()
            ?: if (groupId == null) {
                "$baseUrl/torrents.php?torrentid=$id"
            } else {
                "$baseUrl/torrents.php?id=$groupId&torrentid=$id"
            }
        val file = if (api.auth == ApiAuth.HEADER) {
            origin.localLink(row.text("downloadUrl"))?.toString() ?: return null
        } else {
            "$baseUrl$downloadPath?action=download&id=$id"
        }
        fun flag(key: String) = row.text(key) in trueValues
        val neutral = flag("isNeutralLeech")
        return TorrentDescription(
            provider = this.name,
            title = name.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\""),
            id = id.toString(),
            infoUrl = details,
            torrentUrl = file,
            isPrivate = true,
            category = categoryFor(category, requested),
            providerCategory = category?.toString() ?: row.text("category"),
            size = row.long("size"),
            seeds = row.int("seeders"),
            leechers = row.int("leechers"),
            grabs = row.int("snatches"),
            fileCount = row.int("fileCount"),
            imdbId = normalizeImdbId(row.text("imdbId") ?: group.text("catalogue")),
            themoviedbId = row.int("tmdbId") ?: group.int("tmdb"),
            year = group.int("groupYear"),
            publishedAt = trackerTime(row.text("time"), api.offset),
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            downloadFactor = when {
                neutral || flag("isFreeleech") || flag("isFreeLeech") || flag("isPersonalFreeleech") ||
                    flag("isPersonalFreeLeech") || row.text("leechType") == "Freeleech" -> 0.0

                row.text("leechType") == "-25%" -> 0.75

                flag("isHalfFreeleech") || row.text("leechType") == "-50%" -> 0.5

                flag("isQuarterLeech") || row.text("leechType") == "-75%" -> 0.25

                else -> 1.0
            },
            uploadFactor = when {
                neutral -> 0.0
                flag("isUploadX3") -> 3.0
                flag("isUploadX2") -> 2.0
                else -> 1.0
            },
        )
    }
}

private val trueValues = setOf("1", "true")
