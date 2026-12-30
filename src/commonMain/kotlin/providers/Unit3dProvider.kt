package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.*
import torrentsearch.models.*
import kotlin.time.Instant

/** Category IDs vary by tracker. An empty mapping allows unrestricted searches only. */
public fun unit3d(
    name: String,
    displayName: String,
    addresses: List<String>,
    categories: Map<Category, List<Int>>,
    pageSize: Int = 25,
    path: String = "/api/torrents/filter",
    useBearerToken: Boolean = true,
    access: ProviderAccess = ProviderAccess.UNKNOWN,
    languages: Set<String> = emptySet(),
    aliases: Set<String> = emptySet(),
): ProviderDefinition {
    require(path.startsWith('/') && '?' !in path && '#' !in path)
    val mapping = buildMap {
        put(Category.ALL, "")
        for ((category, ids) in categories) {
            require(category != Category.ALL && ids.isNotEmpty() && ids.all { it > 0 })
            put(category, ids.distinct().joinToString(","))
        }
    }
    val params = mapOf(
        SearchParam.QUERY to "name",
        SearchParam.CATEGORY to "categories[]",
        SearchParam.PAGE to "page",
        SearchParam.LIMIT to "perPage",
        SearchParam.IMDB_ID to "imdbId",
        SearchParam.TMDB_ID to "tmdbId",
        SearchParam.TVDB_ID to "tvdbId",
        SearchParam.SEASON to "seasonNumber",
        SearchParam.EPISODE to "episodeNumber",
    )
    return ProviderDefinition(
        name = name,
        displayName = displayName,
        addresses = addresses.toList(),
        access = access,
        languages = languages.toSet(),
        aliases = aliases.toSet(),
        searchPath = path,
        searchParams = params,
        categories = mapping,
        resultsPerPage = pageSize,
        downloads = setOf(DownloadType.MAGNET, DownloadType.TORRENT_FILE),
        capabilities = ProviderCapabilities(
            searchParams = params.keys + SearchParam.YEAR,
            categories = mapping.keys,
            latestCategories = mapping.keys,
            requiresApiKey = true,
        ),
        preferImdb = true,
        factory = { client, enabled, config -> Unit3dProvider(this, client, enabled, config, useBearerToken) },
    )
}

private class Unit3dProvider(
    definition: ProviderDefinition,
    private val client: HttpClient,
    enabled: Boolean,
    config: ProviderConfig,
    private val useBearerToken: Boolean,
) : SiteProvider(definition, enabled, config) {
    override val baseUrl = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath)
    private val ids = categories.mapValues { (_, ids) -> ids.split(',').filter(String::isNotEmpty) }
    private val categoryById = buildMap {
        for ((category, values) in ids) for (value in values) put(value, category)
    }

    override suspend fun search(query: TorrentQuery): ProviderResult {
        val params = buildMap {
            val imdb = normalizeImdbId(query.imdbId)
            val text = query.content?.trim()?.ifEmpty { null }
            when {
                query.airDate != null && text != null -> put(SearchParam.QUERY, query.searchText()!!)
                query.airDate != null -> return invalidQuery()
                (query.tmdbId ?: 0) > 0 -> put(SearchParam.TMDB_ID, query.tmdbId.toString())
                (query.tvdbId ?: 0) > 0 -> put(SearchParam.TVDB_ID, query.tvdbId.toString())
                imdb != null -> put(SearchParam.IMDB_ID, imdb.removePrefix("tt"))
                text != null -> put(SearchParam.QUERY, text)
                else -> return invalidQuery()
            }
            query.season?.let { put(SearchParam.SEASON, it.toString()) }
            query.episode?.let { put(SearchParam.EPISODE, it.toString()) }
        }
        return load(query, params)
    }

    private fun invalidQuery() = ProviderResult.Error.InvalidQueryError(name, "$name requires a title or a supported ID")

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        if (page < 1) return ProviderResult.Error.InvalidQueryError(name, "Page must be positive")
        return load(TorrentQuery(category = category, page = page), emptyMap())
    }

    private suspend fun load(query: TorrentQuery, params: Map<SearchParam, String>): ProviderResult {
        if (query.page < 1) return ProviderResult.Error.InvalidQueryError(name, "Page must be positive")
        requireCategory(query.category)?.let { return it }
        val key = apiKey ?: return ProviderResult.Error.LoginRefused(name, "$name requires an API key")
        val limit = pageSize(query.limit)
        val (body, error) = httpGet(client) {
            url.takeFrom(baseUrl + searchPath)
            headers[HttpHeaders.Accept] = "application/json"
            if (useBearerToken) bearerAuth(key) else parameter("api_token", key)
            params.forEach { (field, value) -> parameter(searchParams.getValue(field), value) }
            ids[query.category].orEmpty().forEach { parameter("categories[]", it) }
            query.year?.let {
                parameter("startYear", it)
                parameter("endYear", it)
            }
            parameter("page", query.page)
            parameter("perPage", limit)
            parameter("sortField", "created_at")
            parameter("sortDirection", "desc")
        }
        if (body == null) return error!!
        val document = parseJson(body) as? JsonObject ?: return unexpected()
        val rows = document["data"] as? JsonArray ?: return unexpected()
        val results = rows.mapNotNull { (it as? JsonObject)?.toDescription() }
        if (rows.isNotEmpty() && results.isEmpty()) return unexpected()
        val meta = document.obj("meta")
        val last = meta?.int("last_page")
        val links = document.obj("links")
        val more = when {
            last != null -> query.page < last
            links != null && "next" in links -> links.text("next") != null
            else -> rows.size >= limit
        }
        return ProviderResult.Success(
            providerName = name,
            torrents = results,
            page = query.page,
            pageSize = meta?.int("per_page") ?: limit,
            totalTorrents = meta?.int("total") ?: results.size,
            hasMoreResults = rows.isNotEmpty() && more,
        )
    }

    private fun unexpected() = ProviderResult.Error.UnexpectedPage(name, "$name didn't return a torrent list")

    private fun JsonObject.toDescription(): TorrentDescription? {
        val attributes = obj("attributes") ?: return null
        val title = attributes.text("name") ?: return null
        val link = attributes.text("download_link")?.takeIfWebAddress()
        val supplied = attributes.text("magnet_link")?.takeIf { findInfoHash(it) != null }
        val hash = attributes.text("info_hash")?.let(::normalizeInfoHash) ?: supplied?.let(::findInfoHash)
        val isPrivate = privateFlag(attributes.text("is_private") ?: attributes.text("private"))
        val magnet = supplied ?: hash?.let { buildPublicMagnet(it, title, isPrivate) }
        if (link == null && magnet == null) return null
        val categoryId = attributes.text("category_id")
        val discount = attributes.text("freeleech")?.removeSuffix("%")?.toIntOrNull()?.takeIf { it in 0..100 }
        return TorrentDescription(
            provider = name,
            title = title,
            id = text("id"),
            torrentUrl = link,
            magnetUrl = magnet,
            hash = hash,
            isPrivate = isPrivate,
            infoUrl = attributes.text("details_link")?.takeIfWebAddress(),
            size = attributes.long("size")?.takeIf { it > 0 },
            fileCount = attributes.int("num_file") ?: (attributes["files"] as? JsonArray)?.size,
            seeds = parseCount(attributes.text("seeders")),
            leechers = parseCount(attributes.text("leechers")),
            grabs = parseCount(attributes.text("times_completed")),
            uploader = attributes.text("uploader"),
            publishedAt = attributes.text("created_at")?.let(Instant::parseOrNull),
            category = categoryById[categoryId],
            providerCategory = categoryId,
            imdbId = normalizeImdbId(attributes.text("imdb_id")),
            themoviedbId = attributes.int("tmdb_id")?.takeIf { it > 0 },
            tvdbId = attributes.int("tvdb_id")?.takeIf { it > 0 },
            season = attributes.int("season_number"),
            episode = attributes.int("episode_number"),
            downloadFactor = discount?.let { (100 - it) / 100.0 },
            uploadFactor = when (attributes.text("double_upload")) {
                "true", "1" -> 2.0
                "false", "0" -> 1.0
                else -> null
            },
        )
    }
}
