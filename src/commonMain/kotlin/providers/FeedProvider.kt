package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import io.ktor.http.parameters
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.ProviderDefinition
import torrentsearch.internal.failed
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.int
import torrentsearch.internal.localLink
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseJson
import torrentsearch.internal.parseMailDate
import torrentsearch.internal.parseSize
import torrentsearch.internal.parseXml
import torrentsearch.internal.releases
import torrentsearch.internal.text
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

internal class FeedProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    client: HttpClient,
    route: SearchRoute,
    private val feed: Feed,
    private val xmlApi: Boolean,
) : ClassicProvider(definition, enabled, config, options, categories, client, route) {
    private val xml get() = xmlApi && apiKey != null
    private val thx = feed == Feed.THX || feed == Feed.THX_ITEMS
    private val download = "$baseUrl/api/v1/torrents/download/"

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        if (xml) return xmlPage(query, text, area, ids)
        if (xmlApi && text.isEmpty() && (query.tmdbId ?: 0) > 0) {
            return ProviderResult.Error.InvalidQueryError(name, "TMDB search requires the XML API key")
        }
        val headers = when (feed) {
            Feed.RAR_KEY -> mapOf("X-API-KEY" to (apiKey ?: return login()))

            Feed.RAR_PASSKEY -> mapOf(HttpHeaders.Authorization to "Bearer " + (apiKey ?: return login()))

            else -> {
                ensureLogin(client, options.login)?.let { return it }
                emptyMap()
            }
        }
        val body = browse(route.parameters(text, ids, query, area != 0), headers).bodyOrElse { return it }
        val root = parseJson(body)
        val obj = root as? JsonObject
        if (obj?.failed() == true) return unexpected()
        val data = when (feed) {
            Feed.THX -> obj?.get("data")
            Feed.THX_ITEMS -> obj?.get("items")
            else -> root
        } as? JsonArray ?: return unexpected()
        val items = data.releases { it.description(query.category) } ?: return unexpected()
        val total = obj?.int("total") ?: obj?.int("recordsFiltered")
        return ProviderResult.Success(
            name,
            items,
            page = query.page,
            pageSize = resultsPerPage,
            totalTorrents = total ?: items.size,
            requiresResolution = capabilities.requiresResolution,
            hasMoreResults = hasNextPage(query.page, resultsPerPage, data.size, total),
        )
    }

    private fun JsonObject.description(requested: Category?): TorrentDescription? {
        val id = long("id")?.takeIf { it > 0 } ?: return null
        val file = when {
            thx -> origin.localLink(text("download_link"))?.toString() ?: return null
            feed == Feed.RAR_PASSKEY -> null
            else -> download + id
        }
        val cat = text("category_id") ?: text("category")
        val free = text("frileech") == "1" || text("frileech") == "true" ||
            text("free_button")?.contains("Only Upload", true) == true
        return TorrentDescription(
            provider = name,
            title = text("name") ?: return null,
            id = id.toString(),
            infoUrl = if (thx) "$baseUrl/details.php?id=$id" else "$baseUrl/torrent/$id/",
            torrentUrl = file,
            isPrivate = true,
            category = categoryFor(cat?.toIntOrNull(), requested),
            providerCategory = cat,
            size = long("size") ?: text("size")?.let(::parseSize),
            fileCount = int("numfiles"),
            seeds = int("seeders"),
            leechers = int("leechers"),
            grabs = int("times_completed") ?: int("timesCompleted"),
            publishedAt = listingTime(text("added"), if (thx || feed == Feed.RAR_COOKIE) "+01:00" else "+02:00"),
            imdbId = normalizeImdbId(text("imdbid2") ?: text("imdbid")),
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            downloadFactor = if (free) 0.0 else 1.0,
            uploadFactor = 1.0,
        )
    }

    private suspend fun xmlPage(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        val fields = parameters {
            append("apikey", checkNotNull(apiKey))
            append(if (area == 0) "q" else "imdbid", text)
            query.tmdbId?.takeIf { it > 0 }?.let { append("tmdbid", it.toString()) }
            ids.forEach { append("c$it", "1") }
            append("page", query.page.toString())
            append("limit", "100")
        }
        val body = browse(fields, path = "/api.php").bodyOrElse { return it }
        val root = parseXml(body) ?: return unexpected()
        if (root.name == "error") return login()
        val channel = root.child("channel") ?: root.takeIf { it.name == "channel" } ?: return unexpected()
        val rows = channel.children.filter { it.name == "item" }
        val items = rows.mapNotNull { item ->
            fun field(key: String) = item.child(key)?.text?.ifBlank { null }
            val id = field("guid")?.toLongOrNull() ?: return@mapNotNull null
            TorrentDescription(
                provider = name, title = field("title") ?: return@mapNotNull null, id = id.toString(),
                infoUrl = "$baseUrl/details.php?id=$id", isPrivate = true,
                torrentUrl = origin.localLink(field("link"))?.toString() ?: return@mapNotNull null,
                size = field("size")?.toLongOrNull(), seeds = parseCount(field("seeders")),
                leechers = parseCount(field("leechers")), publishedAt = field("pubDate")?.let(::parseMailDate),
                category = categoryFor(field("category")?.toIntOrNull(), query.category),
                providerCategory = field("category"), imdbId = normalizeImdbId(field("imdb")),
                themoviedbId = field("tmdb")?.toIntOrNull(), minimumRatio = options.minimumRatio,
                minimumSeedMinutes = options.seedMinutes,
            )
        }
        if (rows.isNotEmpty() && items.isEmpty()) return unexpected()
        return ProviderResult.Success(
            name,
            items,
            page = query.page,
            pageSize = 100,
            hasMoreResults = hasNextPage(query.page, 100, rows.size),
        )
    }

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult {
        if (feed != Feed.RAR_PASSKEY) return super.resolve(torrents)
        return resolveDownloads(torrents) { item ->
            val id = item.id?.toLongOrNull()?.takeIf { it > 0 } ?: return@resolveDownloads null to unexpected()
            val key = passkey ?: return@resolveDownloads null to login()
            val file = URLBuilder(download + id).apply { appendPathSegments(key, encodeSlash = true) }
            item.toBuilder().apply { torrentUrl = file.buildString() }.build() to null
        }
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        val file = origin.localLink(torrent.torrentUrl)?.toString() ?: return null
        if (!thx && !file.startsWith(download)) return null
        return when {
            xml || feed == Feed.RAR_PASSKEY -> DownloadRequest(file)
            feed == Feed.RAR_KEY -> DownloadRequest(file, mapOf("X-API-KEY" to (apiKey ?: return null)))
            else -> cookieDownload(file)
        }
    }
}
