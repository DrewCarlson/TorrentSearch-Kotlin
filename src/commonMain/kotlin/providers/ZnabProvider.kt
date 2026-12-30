package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.SearchMode
import torrentsearch.internal.XmlElement
import torrentsearch.internal.cleanBaseUrl
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.forEachEntry
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.int
import torrentsearch.internal.localLink
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.obj
import torrentsearch.internal.pageOffset
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseJson
import torrentsearch.internal.parseMailDate
import torrentsearch.internal.parseXml
import torrentsearch.internal.releases
import torrentsearch.internal.takeIfWebAddress
import torrentsearch.internal.text
import torrentsearch.models.Category
import torrentsearch.models.CredentialField
import torrentsearch.models.DownloadRequest
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.io.encoding.Base64

private const val MOVIES = "2000,2010,2020,2030,2040,2045,2050,2060"
private const val TV = "5000,5020,5030,5040,5045,5050,5060,5070,5080"
private val MOVIE_CATEGORIES = setOf(Category.ALL, Category.MOVIES, Category.VIDEO)

internal val standardCategories = mapOf(
    Category.ALL to "",
    Category.VIDEO to "$MOVIES,$TV",
    Category.MOVIES to MOVIES,
    Category.TV to TV,
    Category.ANIME to "5070",
    Category.DOCUMENTARIES to "5080",
    Category.AUDIO to "3000,3010,3020,3030,3040",
    Category.MUSIC to "3010,3040",
    Category.AUDIOBOOKS to "3030",
    Category.APPS to "4000,4010,4020,4030,4040,4060,4070",
    Category.GAMES to "1000,1010,1020,1030,1035,1040,1050,1060,1070,1080,1090,1100,1110,4050",
    Category.XXX to "6000,6010,6020,6030,6040,6050,6060,6070",
    Category.BOOKS to "7000,7010,7020,7030",
    Category.COMICS to "7030",
    Category.OTHER to "8000,8010",
)

/** A direct Newznab or Torznab site. Category values are comma-separated site IDs. */
public fun znab(
    name: String,
    displayName: String,
    addresses: List<String>,
    protocol: Protocol,
    path: String = "/api",
    categories: Map<Category, String> = standardCategories,
    requiresApiKey: Boolean = true,
    pageSize: Int = 100,
    legacyHosts: Set<String> = emptySet(),
    supportsShowImdb: Boolean = protocol == Protocol.TORRENT,
    supportsTmdb: Boolean = false,
    access: ProviderAccess = ProviderAccess.UNKNOWN,
    languages: Set<String> = emptySet(),
    aliases: Set<String> = emptySet(),
): ProviderDefinition = znabDefinition(
    name, displayName, addresses, protocol, path, categories, requiresApiKey, pageSize, legacyHosts,
    supportsShowImdb, supportsTmdb, access, languages, aliases,
)

internal enum class KeyLocation { QUERY, HEADER, BEARER, NONE }

internal class ZnabOptions(
    val basic: Boolean = false,
    val key: KeyLocation = KeyLocation.QUERY,
    val feeds: Map<Category, String> = emptyMap(),
    val json: Boolean = false,
    val imdbFormat: ImdbFormat = ImdbFormat.DIGITS,
    val movieImdb: Boolean = true,
    val tvdb: Boolean = true,
    val showTmdb: Boolean = true,
    val episodes: Boolean = true,
    val searchOnly: Boolean = false,
    val textSearch: Boolean = false,
    val year: Boolean = false,
    val filterCategories: Boolean = true,
    val localFilter: Boolean = false,
    val extra: Map<String, String> = emptyMap(),
    val minimumRatio: Double? = null,
    val seedMinutes: Int? = null,
)

internal fun znabDefinition(
    name: String,
    displayName: String,
    addresses: List<String>,
    protocol: Protocol,
    path: String = "/api",
    categories: Map<Category, String> = standardCategories,
    requiresApiKey: Boolean = true,
    pageSize: Int = 100,
    legacyHosts: Set<String> = emptySet(),
    supportsShowImdb: Boolean = protocol == Protocol.TORRENT,
    supportsTmdb: Boolean = false,
    access: ProviderAccess = ProviderAccess.UNKNOWN,
    languages: Set<String> = emptySet(),
    aliases: Set<String> = emptySet(),
    options: ZnabOptions = ZnabOptions(),
    serviceId: String = name.lowercase(),
): ProviderDefinition {
    require(path.startsWith('/') && '?' !in path && '#' !in path)
    val params = buildMap {
        put(SearchParam.QUERY, "q")
        if (options.feeds.isEmpty()) {
            put(SearchParam.LIMIT, "limit")
            put(SearchParam.PAGE, "offset")
        }
        if (requiresApiKey && options.key == KeyLocation.QUERY) put(SearchParam.TOKEN, "apikey")
        if (options.filterCategories) put(SearchParam.CATEGORY, "cat")
        if (options.movieImdb || supportsShowImdb) put(SearchParam.IMDB_ID, if (options.json) "imdb" else "imdbid")
        if (options.tvdb) put(SearchParam.TVDB_ID, "tvdbid")
        if (supportsTmdb) put(SearchParam.TMDB_ID, if (options.json) "tmdb" else "tmdbid")
        if (options.episodes) {
            put(SearchParam.SEASON, "season")
            put(SearchParam.EPISODE, "ep")
        }
        if (options.year) put(SearchParam.YEAR, "year")
    }
    val movieIds = buildSet {
        if (options.movieImdb) add(SearchParam.IMDB_ID)
        if (supportsTmdb) add(SearchParam.TMDB_ID)
    }
    val showIds = buildSet {
        if (supportsShowImdb) add(SearchParam.IMDB_ID)
        if (options.tvdb) add(SearchParam.TVDB_ID)
        if (supportsTmdb && options.showTmdb) add(SearchParam.TMDB_ID)
    }
    val mapping = categories.toMap()
    return ProviderDefinition(
        name = name,
        displayName = displayName,
        addresses = addresses.toList(),
        access = access,
        languages = languages.toSet(),
        aliases = aliases.toSet(),
        protocol = protocol,
        downloads = when (protocol) {
            Protocol.USENET -> setOf(DownloadType.NZB)
            Protocol.TORRENT -> setOf(DownloadType.MAGNET, DownloadType.TORRENT_FILE)
        },
        searchPath = path,
        searchParams = params,
        categories = mapping,
        requiredCredentials = buildSet {
            if (requiresApiKey) add(CredentialField.API_KEY)
            if (options.basic) addAll(accountFields)
        },
        resultsPerPage = pageSize,
        capabilities = ProviderCapabilities(
            searchParams = params.keys + setOf(
                SearchParam.SEASON,
                SearchParam.EPISODE,
                SearchParam.AIR_DATE,
                SearchParam.YEAR,
            ),
            categories = mapping.keys,
            latestCategories = mapping.keys,
            hasSearchPages = options.feeds.isEmpty(),
            hasLatestPages = options.feeds.isEmpty(),
            requiresApiKey = requiresApiKey,
        ),
        serviceId = serviceId,
        optionalCredentials = if (!requiresApiKey && options.key != KeyLocation.NONE) {
            setOf(CredentialField.API_KEY)
        } else {
            emptySet()
        },
        movieCategories = MOVIE_CATEGORIES,
        movieSearch = movieIds,
        showSearch = showIds,
        episodeSearch = if (options.episodes) showIds else emptySet(),
        localCategories = if (options.localFilter) mapping.keys else emptySet(),
        serverCategories = if (options.filterCategories || options.feeds.isNotEmpty()) mapping.keys else emptySet(),
        preferImdb = options.movieImdb || supportsShowImdb,
        showsRequireTvdb = options.tvdb && !supportsShowImdb,
        legacyHosts = legacyHosts.toSet(),
        factory = { client, enabled, config -> ZnabProvider(this, client, enabled, config, options) },
    )
}

internal class ZnabProvider(
    definition: ProviderDefinition,
    private val httpClient: HttpClient,
    enabled: Boolean,
    config: ProviderConfig,
    private val options: ZnabOptions,
) : SiteProvider(definition, enabled, config) {
    override val baseUrl = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath)

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        val file = super.downloadRequest(torrent) ?: return null
        if (!options.basic) return file
        val url = Url(baseUrl).localLink(file.url) ?: return null
        val authorization = basicAuthorization() ?: return null
        return DownloadRequest(url.toString(), mapOf(HttpHeaders.Authorization to authorization))
    }

    private fun basicAuthorization(): String? {
        val user = username
        val secret = password
        if (user.isNullOrBlank() || secret.isNullOrEmpty()) return null
        val token = Base64.encode("$user:$secret".encodeToByteArray())
        return "Basic $token"
    }

    override suspend fun search(query: TorrentQuery): ProviderResult {
        requireCategory(query.category)?.let { return it }
        val parameters = findParameters(query) ?: return ProviderResult.Error.InvalidQueryError(
            name,
            "$name requires a title or a supported ID",
        )
        return load(parameters, query.category, query.page, query.limit)
    }

    override suspend fun latest(category: Category, page: Int): ProviderResult {
        requireCategory(category)?.let { return it }
        return load(mapOf("t" to "search"), category, page, limit = -1)
    }

    /** Ids are preferred, as the site then finds all spellings. Null when nothing in [query] can be searched. */
    private fun findParameters(query: TorrentQuery): Map<String, String>? {
        val text = query.content?.trim()?.ifEmpty { null }
        val season = query.season
        val airDate = query.airDate
        val tvdbId = query.tvdbId?.takeIf { it > 0 }
        val media = definition.idSearchMode(query)
        val isShow = media != null && media != SearchMode.MOVIE
        val ids = media?.let(definition::supportedIds).orEmpty()
        val imdbId = normalizeImdbId(query.imdbId)?.let(options.imdbFormat::encode)
        val tmdbId = query.tmdbId?.takeIf { it > 0 && SearchParam.TMDB_ID in searchParams }
        val mode = when {
            options.searchOnly -> "search"
            isShow -> "tvsearch"
            else -> "movie"
        }
        return when {
            isShow && !options.episodes && (season != null || airDate != null) ->
                mapOf("t" to "search", "q" to (query.searchText() ?: return null))

            isShow -> buildMap {
                put("t", mode)
                when {
                    tvdbId != null && SearchParam.TVDB_ID in ids -> put("tvdbid", tvdbId.toString())

                    imdbId != null && SearchParam.IMDB_ID in ids -> put("imdbid", imdbId)

                    tmdbId != null && SearchParam.TMDB_ID in ids -> put("tmdbid", tmdbId.toString())

                    text != null -> {
                        if (options.textSearch && season == null && airDate == null) put("t", "search")
                        put("q", text)
                    }

                    else -> return null
                }
                if (airDate != null) {
                    // The form for daily shows, like season=2026 and ep=12/27.
                    put("season", airDate.take(4))
                    put("ep", airDate.drop(5).replace('-', '/'))
                } else if (season != null) {
                    // A single zero is taken for a missing number.
                    put("season", if (season == 0) "00" else season.toString())
                    query.episode?.let { put("ep", it.toString()) }
                }
            }

            imdbId != null && SearchParam.IMDB_ID in ids -> mapOf(
                "t" to mode,
                searchParams.getValue(SearchParam.IMDB_ID) to imdbId,
            )

            tmdbId != null && SearchParam.TMDB_ID in ids -> mapOf(
                "t" to mode,
                searchParams.getValue(SearchParam.TMDB_ID) to tmdbId.toString(),
            )

            text != null -> buildMap {
                put("t", if (query.category == Category.MOVIES && !options.textSearch) mode else "search")
                if (options.year && query.year != null) {
                    put("q", text)
                    put("year", query.year.toString())
                } else {
                    put("q", query.searchText(text))
                }
            }

            else -> null
        }
    }

    private suspend fun load(
        parameters: Map<String, String>,
        category: Category?,
        page: Int,
        limit: Int,
    ): ProviderResult {
        if (page < 1) return ProviderResult.Error.InvalidQueryError(name, "Page must be positive")
        val key = apiKey
        if (key == null && capabilities.requiresApiKey) {
            return ProviderResult.Error.LoginRefused(name, "$name requires an API key")
        }
        if (!capabilities.hasSearchPages && page > 1) return ProviderResult.Success(name, emptyList(), page = page)
        val pageSize = pageSize(limit)
        val offset = pageOffset(page, pageSize)
        if (offset > Int.MAX_VALUE - pageSize) return ProviderResult.Error.InvalidQueryError(name, "Page is too large")
        val authorization = if (options.basic) basicAuthorization() else null
        if (options.basic && authorization == null) {
            return ProviderResult.Error.LoginRefused(name, "$name requires an account")
        }
        val body = httpGet(httpClient) {
            if (authorization != null) headers[HttpHeaders.Authorization] = authorization
            url.takeFrom(baseUrl + (options.feeds[category] ?: searchPath))
            if (options.feeds.isNotEmpty()) {
                parameters["q"]?.let { parameter("q", it) }
                return@httpGet
            }
            parameters.forEach { parameter(it.key, it.value) }
            if (!options.json) parameter("extended", "1")
            if (options.filterCategories) {
                categories[category]?.ifEmpty { null }?.let { parameter("cat", it) }
            }
            parameter(searchParams.getValue(SearchParam.LIMIT), pageSize)
            parameter(searchParams.getValue(SearchParam.PAGE), offset)
            options.extra.forEach { parameter(it.key, it.value) }
            if (key != null) {
                when (options.key) {
                    KeyLocation.QUERY -> parameter("apikey", key)
                    KeyLocation.HEADER -> headers["X-API-Key"] = key
                    KeyLocation.BEARER -> bearerAuth(key)
                    KeyLocation.NONE -> Unit
                }
            }
        }.bodyOrElse { return it }

        if (options.json && body.trimStart().startsWith("{")) {
            val feed = parseJson(body) as? JsonObject
            val items = feed?.get("item") as? JsonArray
                ?: return ProviderResult.Error.UnexpectedPage(name, "$name didn't answer with a feed")
            val total = feed.obj("response")?.int("total")
            val results = items.releases(::jsonItem)
                ?: return ProviderResult.Error.UnexpectedPage(name, "Invalid feed entries from $name")
            return pageResult(results, items.size, total, page, pageSize, offset, category)
        }
        val document = parseXml(body)
        if (document?.name == "error") return toError(document)
        val channel = document?.takeIf { it.name == "rss" }?.child("channel")
            ?: return ProviderResult.Error.UnexpectedPage(name, "$name didn't answer with a feed")
        channel.child("error")?.let { return toError(it) }

        val items = channel.children.filter { it.name == "item" }
        val total = (channel.child("newznab:response") ?: channel.child("torznab:response"))
            ?.attributes?.get("total")?.toIntOrNull()
        return pageResult(items.mapNotNull(::toDescription), items.size, total, page, pageSize, offset, category)
    }

    private fun pageResult(
        results: List<TorrentDescription>,
        count: Int,
        total: Int?,
        page: Int,
        pageSize: Int,
        offset: Long,
        category: Category?,
    ): ProviderResult {
        if (results.isEmpty() && count > 0) {
            return ProviderResult.Error.UnexpectedPage(name, "The results of $name have no download links")
        }
        return ProviderResult.Success(
            providerName = name,
            torrents = if (options.localFilter && category != null && category != Category.ALL) {
                results.filter { it.category == category }
            } else {
                results
            },
            page = page,
            pageSize = pageSize,
            totalTorrents = total ?: (offset + results.size).toInt(),
            hasMoreResults = capabilities.hasSearchPages &&
                hasNextPage(page, pageSize, count, nextLink = total?.let { offset + count < it }),
        )
    }

    private fun jsonItem(item: JsonObject): TorrentDescription? {
        val title = item.text("releaseName") ?: return null
        val link = item.text("link")?.replace("&amp;", "&")?.takeIfWebAddress() ?: return null
        val info = item.text("guid")?.takeIfWebAddress()
        val categoryId = item.text("category")?.substringAfterLast(',')?.trim()
        return TorrentDescription(
            provider = name,
            id = item.text("id") ?: info,
            title = title,
            torrentUrl = link,
            infoUrl = info,
            hash = item.text("infohash")?.let(::normalizeInfoHash),
            size = item.long("size"),
            seeds = item.int("seeders"),
            leechers = item.int("leechers"),
            grabs = item.int("grabs"),
            fileCount = item.int("fileCount"),
            publishedAt = item.text("pubDate")?.let(::parseMailDate),
            category = categoryById[categoryId] ?: Category.MOVIES,
            providerCategory = categoryId,
            imdbId = normalizeImdbId(item.text("imdb")),
            themoviedbId = item.int("tmdb")?.takeIf { it > 0 },
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            downloadFactor = item.text("downloadvolumefactor")?.toDoubleOrNull(),
            uploadFactor = item.text("uploadvolumefactor")?.toDoubleOrNull(),
        )
    }

    /** Errors are sent with the status 200. */
    private fun toError(element: XmlElement): ProviderResult.Error {
        val code = element.attributes["code"]?.toIntOrNull() ?: 0
        val description = hideSecrets(element.attributes["description"].orEmpty())
        val message = "$name answered: ${description.ifEmpty { "error $code" }}"
        return when {
            code == 429 || code in 500..599 || "limit reached" in description.lowercase() ->
                ProviderResult.Error.RateLimited(name, message)

            code in 100..199 -> ProviderResult.Error.LoginRefused(name, message)

            code in 200..299 -> ProviderResult.Error.InvalidQueryError(name, message)

            else -> ProviderResult.Error.RequestError(name, HttpStatusCode.OK, body = null, message = message)
        }
    }

    private fun toDescription(item: XmlElement): TorrentDescription? {
        val title = item.child("title")?.text?.ifEmpty { null } ?: return null
        val torrent = protocol == Protocol.TORRENT
        val mime = if (torrent) "application/x-bittorrent" else "application/x-nzb"
        val file = item.children.firstOrNull { it.name == "enclosure" && it.attributes["type"] == mime }
            ?: item.children.firstOrNull {
                it.name == "enclosure" && (
                    it.attributes["type"].isNullOrEmpty() ||
                        (torrent && it.attributes["url"]?.startsWith("magnet:?", true) == true)
                    )
            }
        val enclosure = file?.attributes?.get("url")
        val link = item.child("link")?.text
        val address = enclosure?.takeIfWebAddress()
            ?: link?.takeIfWebAddress()?.takeIf { enclosure == null && options.feeds.isEmpty() }
        val attributes = mutableMapOf<String, String>()
        var categoryId: String? = null
        for (child in item.children) {
            if (child.name != "newznab:attr" && child.name != "torznab:attr") continue
            val key = child.attributes["name"]?.lowercase() ?: continue
            val value = child.attributes["value"]?.trim()?.ifEmpty { null } ?: continue
            if (key == "category") {
                if (categoryId == null || categoryId.endsWith("000")) categoryId = value
            } else if (key !in attributes) {
                attributes[key] = value
            }
        }
        fun find(name: String) = attributes[name]

        val supplied = if (torrent) {
            sequenceOf(find("magneturl"), link, enclosure).filterNotNull().firstOrNull { findInfoHash(it) != null }
        } else {
            null
        }
        val hash = if (torrent) find("infohash")?.let(::normalizeInfoHash) ?: supplied?.let(::findInfoHash) else null
        val isPrivate = if (torrent) privateFlag(find("private")) else null
        val magnet = supplied ?: hash?.let { buildPublicMagnet(it, title, isPrivate) }
        if (address == null && magnet == null) return null
        if (categoryId == null) categoryId = item.child("category")?.text ?: item.child("type")?.text
        val details = item.child("comments")?.text?.takeIfWebAddress()
            ?: link?.takeIfWebAddress()?.takeUnless { it == address }
            ?: item.child("guid")?.text?.takeIfWebAddress()
        val seeds = parseCount(find("seeders"))

        return TorrentDescription(
            provider = name,
            protocol = protocol,
            id = find("guid") ?: item.child("guid")?.text?.trimEnd('/')?.substringAfterLast('/')?.ifEmpty { null },
            title = title,
            nzbUrl = address.takeUnless { torrent },
            torrentUrl = address.takeIf { torrent },
            magnetUrl = magnet,
            hash = hash,
            isPrivate = isPrivate,
            seeds = seeds,
            leechers = parseCount(find("leechers")) ?: parseCount(find("peers"))?.let { peers ->
                seeds?.let { (peers - it).coerceAtLeast(0) }
            },
            downloadFactor = find("downloadvolumefactor")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 },
            uploadFactor = find("uploadvolumefactor")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 },
            minimumRatio =
            find("minimumratio")?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 } ?: options.minimumRatio,
            minimumSeedMinutes = parseCount(find("minimumseedtime"))?.let { it / 60 + if (it % 60 == 0) 0 else 1 }
                ?: options.seedMinutes,
            size = (
                find("size") ?: item.child("size")?.text ?: item.child("fileSize")?.text
                    ?: file?.attributes?.get("length")
                )?.toLongOrNull()?.takeIf { it > 0 },
            // The day it was posted counts for the retention, not the day the site found it.
            publishedAt = (find("usenetdate") ?: item.child("pubDate")?.text)?.let(::parseMailDate),
            grabs = parseCount(find("grabs")),
            fileCount = parseCount(find("files"))?.takeIf { it > 0 },
            uploader = find("poster"),
            category = categoryId?.let { categoryById[it] ?: it.toIntOrNull()?.let(::findCategory) },
            providerCategory = categoryId,
            imdbId = normalizeImdbId(find("imdb") ?: find("imdbid")),
            tvdbId = find("tvdbid")?.toIntOrNull()?.takeIf { it > 0 },
            themoviedbId = find("tmdbid")?.toIntOrNull()?.takeIf { it > 0 },
            season = find("season")?.trimStart('S', 's')?.toIntOrNull(),
            episode = find("episode")?.trimStart('E', 'e')?.toIntOrNull(),
            infoUrl = details?.takeUnless { it == address }?.substringBefore('#'),
            hasPassword = when (find("password")) {
                "0" -> false
                "1" -> true
                else -> null
            },
        )
    }

    private val categoryById = buildMap {
        categories.forEachEntry { category, ids ->
            if (category != Category.ALL && (category != Category.VIDEO || options.feeds.isNotEmpty())) {
                for (id in ids.split(',')) put(id, category)
            }
        }
    }

    private fun findCategory(id: Int): Category? = when (id) {
        5070 -> Category.ANIME
        5080 -> Category.DOCUMENTARIES
        3010, 3040 -> Category.MUSIC
        3030 -> Category.AUDIOBOOKS
        4050 -> Category.GAMES
        7030 -> Category.COMICS
        in 1000..1999 -> Category.GAMES
        in 2000..2999 -> Category.MOVIES
        in 3000..3999 -> Category.AUDIO
        in 4000..4999 -> Category.APPS
        in 5000..5999 -> Category.TV
        in 6000..6999 -> Category.XXX
        in 7000..7999 -> Category.BOOKS
        in 8000..8999 -> Category.OTHER
        else -> null
    }
}
