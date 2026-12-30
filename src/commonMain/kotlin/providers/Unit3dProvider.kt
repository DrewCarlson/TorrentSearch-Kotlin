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
import torrentsearch.internal.cleanBaseUrl
import torrentsearch.internal.failed
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.forEachEntry
import torrentsearch.internal.int
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.obj
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseJson
import torrentsearch.internal.takeIfWebAddress
import torrentsearch.internal.text
import torrentsearch.models.Category
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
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
): ProviderDefinition = unit3dDefinition(
    name, displayName, addresses, categories, pageSize, path, useBearerToken, access, languages, aliases,
)

internal class Unit3dOptions(
    val ids: Boolean = true,
    val tvdb: Boolean = ids,
    val episodes: Boolean = true,
    val filterCategories: Boolean = true,
    val categoryNames: Map<String, Category> = emptyMap(),
    val minimumRatio: Double? = null,
    val seedMinutes: Int? = null,
)

internal fun unit3dDefinition(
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
    options: Unit3dOptions = Unit3dOptions(),
): ProviderDefinition {
    require(path.startsWith('/') && '?' !in path && '#' !in path)
    val mapping = buildMap {
        put(Category.ALL, "")
        categories.forEachEntry { category, ids ->
            require(category != Category.ALL && ids.isNotEmpty() && ids.all { it > 0 })
            put(category, ids.distinct().joinToString(","))
        }
    }
    val params = buildMap {
        put(SearchParam.QUERY, "name")
        if (options.filterCategories) put(SearchParam.CATEGORY, "categories[]")
        put(SearchParam.PAGE, "page")
        put(SearchParam.LIMIT, "perPage")
        if (options.ids) {
            put(SearchParam.IMDB_ID, "imdbId")
            put(SearchParam.TMDB_ID, "tmdbId")
        }
        if (options.tvdb) put(SearchParam.TVDB_ID, "tvdbId")
        if (options.episodes) {
            put(SearchParam.SEASON, "seasonNumber")
            put(SearchParam.EPISODE, "episodeNumber")
        }
    }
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
            searchParams = params.keys + setOf(
                SearchParam.SEASON,
                SearchParam.EPISODE,
                SearchParam.AIR_DATE,
                SearchParam.YEAR,
            ),
            categories = mapping.keys,
            latestCategories = mapping.keys,
            requiresApiKey = true,
        ),
        episodeSearch = if (options.episodes) {
            params.keys.intersect(
                setOf(SearchParam.IMDB_ID, SearchParam.TVDB_ID, SearchParam.TMDB_ID),
            )
        } else {
            emptySet()
        },
        dailySearch = emptySet(),
        preferImdb = options.ids,
        factory = { client, enabled, config -> Unit3dProvider(this, client, enabled, config, useBearerToken, options) },
    )
}

private class Unit3dProvider(
    definition: ProviderDefinition,
    private val client: HttpClient,
    enabled: Boolean,
    config: ProviderConfig,
    private val useBearerToken: Boolean,
    private val options: Unit3dOptions,
) : SiteProvider(definition, enabled, config) {
    override val baseUrl = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath)
    private val ids = categories.mapValues { it.value.split(',').filter(String::isNotEmpty) }
    private val categoryById = ids.uniqueCategories()

    override suspend fun search(query: TorrentQuery): ProviderResult {
        val params = buildMap {
            val imdb = normalizeImdbId(query.imdbId)
            val text = query.content?.trim()?.ifEmpty { null }
            val needsText = query.airDate != null || (!options.episodes && query.season != null)
            when {
                needsText && text != null -> put(SearchParam.QUERY, query.searchText(text))
                needsText -> return invalidQuery()
                options.ids && (query.tmdbId ?: 0) > 0 -> put(SearchParam.TMDB_ID, query.tmdbId.toString())
                options.tvdb && (query.tvdbId ?: 0) > 0 -> put(SearchParam.TVDB_ID, query.tvdbId.toString())
                options.ids && imdb != null -> put(SearchParam.IMDB_ID, ImdbFormat.DIGITS.encode(imdb))
                text != null -> put(SearchParam.QUERY, text)
                else -> return invalidQuery()
            }
            if (options.episodes) {
                query.season?.let { put(SearchParam.SEASON, it.toString()) }
                query.episode?.let { put(SearchParam.EPISODE, it.toString()) }
            }
        }
        return load(query, params)
    }

    private fun invalidQuery() =
        ProviderResult.Error.InvalidQueryError(name, "$name requires a title or a supported ID")

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        if (page < 1) return ProviderResult.Error.InvalidQueryError(name, "Page must be positive")
        return load(TorrentQuery(category = category, page = page), emptyMap())
    }

    private suspend fun load(query: TorrentQuery, params: Map<SearchParam, String>): ProviderResult {
        if (query.page < 1) return ProviderResult.Error.InvalidQueryError(name, "Page must be positive")
        requireCategory(query.category)?.let { return it }
        val key = apiKey ?: return ProviderResult.Error.LoginRefused(name, "$name requires an API key")
        val limit = pageSize(query.limit)
        val body = httpGet(client) {
            url.takeFrom(baseUrl + searchPath)
            headers[HttpHeaders.Accept] = "application/json"
            if (useBearerToken) bearerAuth(key) else parameter("api_token", key)
            params.forEach { parameter(searchParams.getValue(it.key), it.value) }
            if (options.filterCategories) {
                url.parameters.categories(
                    "categories[]",
                    ids[query.category].orEmpty(),
                    CategoryEncoding.REPEATED,
                )
            }
            query.year?.let {
                parameter("startYear", it)
                parameter("endYear", it)
            }
            parameter("page", query.page)
            parameter("perPage", limit)
            parameter("sortField", "created_at")
            parameter("sortDirection", "desc")
        }.bodyOrElse { return it }
        val document = parseJson(body) as? JsonObject ?: return unexpected()
        if (document.failed()) return unexpected()
        val rows = document["data"] as? JsonArray ?: return unexpected()
        return rows.releasePage(name, query.page, limit, document.obj("meta"), links = document.obj("links")) {
            it.toDescription(query.category)
        } ?: unexpected()
    }

    private fun unexpected() = ProviderResult.Error.UnexpectedPage(name, "$name didn't return a torrent list")

    private fun JsonObject.toDescription(requested: Category?): TorrentDescription? {
        val attributes = obj("attributes") ?: return null
        val title = attributes.text("name") ?: return null
        val link = attributes.text("download_link")?.takeIfWebAddress()
        val supplied = attributes.text("magnet_link")?.takeIf { findInfoHash(it) != null }
        val hash = attributes.text("info_hash")?.let(::normalizeInfoHash) ?: supplied?.let(::findInfoHash)
        val isPrivate = privateFlag(attributes.text("is_private") ?: attributes.text("private"))
        val magnet = supplied ?: hash?.let { buildPublicMagnet(it, title, isPrivate) }
        if (link == null && magnet == null) return null
        val categoryId = attributes.text("category_id")
        val categoryName = attributes.text("category")
        val featured = attributes.text("featured").let { it == "true" || it == "1" }
        val discount = when (val free = attributes.text("freeleech")) {
            "true" -> 100
            "false" -> 0
            else -> free?.removeSuffix("%")?.toIntOrNull()?.takeIf { it in 0..100 }
        }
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
            category = categoryById[categoryId] ?: categoryName?.let { options.categoryNames[it.lowercase()] }
                ?: requested?.takeIf { categoryId in ids[it].orEmpty() },
            providerCategory = categoryId ?: categoryName,
            year = attributes.int("release_year")?.takeIf { it > 0 },
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            imdbId = normalizeImdbId(attributes.text("imdb_id")),
            themoviedbId = attributes.int("tmdb_id")?.takeIf { it > 0 },
            tvdbId = attributes.int("tvdb_id")?.takeIf { it > 0 },
            season = attributes.int("season_number"),
            episode = attributes.int("episode_number"),
            downloadFactor = if (featured) 0.0 else discount?.let { (100 - it) / 100.0 },
            uploadFactor = if (featured) {
                2.0
            } else {
                when (attributes.text("double_upload")) {
                    "true", "1" -> 2.0
                    "false", "0" -> 1.0
                    else -> null
                }
            },
        )
    }
}
