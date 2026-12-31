package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.basicAuth
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.ParametersBuilder
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import io.ktor.http.parameters
import io.ktor.http.parseQueryString
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import ktsoup.KtSoupParser
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.PageWindow
import torrentsearch.internal.failed
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.localLink
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.pageOffset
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
import torrentsearch.models.ResolveResult
import torrentsearch.models.SearchParam.AIR_DATE
import torrentsearch.models.SearchParam.CATEGORY
import torrentsearch.models.SearchParam.EPISODE
import torrentsearch.models.SearchParam.IMDB_ID
import torrentsearch.models.SearchParam.PAGE
import torrentsearch.models.SearchParam.QUERY
import torrentsearch.models.SearchParam.SEASON
import torrentsearch.models.SearchParam.TMDB_ID
import torrentsearch.models.SearchParam.TOKEN
import torrentsearch.models.SearchParam.TVDB_ID
import torrentsearch.models.SearchParam.YEAR
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.showIds
import kotlin.concurrent.Volatile
import kotlin.io.encoding.Base64
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

internal class Lookup(
    val text: String,
    val page: Int,
    val limit: Int,
    val category: String,
    val imdb: Boolean,
    val key: String,
    val passkey: String,
    val user: String,
    val query: TorrentQuery,
    val tmdbId: Int?,
) {
    var total: Int? = null
    var sourceCount: Int? = null

    inline fun releases(
        root: JsonElement?,
        key: String,
        parse: (JsonObject) -> TorrentDescription?,
    ): List<TorrentDescription>? {
        val rows = (root as? JsonObject)?.get(key) as? JsonArray ?: return null
        sourceCount = rows.size
        return rows.releases(parse)
    }

    val offset: Long get() = pageOffset(page, limit)
    val latest: Boolean get() = text.isEmpty()
    val year: String get() = Clock.System.now().toString().take(4)
    val segment: String get() = text.encodeURLPathPart()
}

internal class Endpoint(
    val path: String,
    val query: String,
    val category: String? = null,
    val page: String? = null,
    val fixedPageSize: Boolean = false,
    val post: Boolean = false,
    val ajax: Boolean = false,
    val follow: ((String) -> List<String>)? = null,
    val cookie: String? = null,
    val minimumLength: Int = 1,
    val key: String? = null,
    imdb: Boolean = false,
    val imdbKey: String? = if (imdb) query else null,
    val tmdb: String? = null,
    val tvdb: String? = null,
    val movieOnlyTmdb: Boolean = false,
    val alternate: Endpoint? = null,
    val alternateCategories: Set<Category> = emptySet(),
    val charset: LegacyCharset? = null,
    val referer: String? = null,
    val route: Lookup.() -> String = { path },
    val json: (Lookup.() -> JsonObject?)? = null,
    val fields: ParametersBuilder.(Lookup) -> Unit = { append(query, it.text) },
)

internal class DownloadVariant(val id: String, val path: String, val label: String? = null)

internal class Detail(
    val selector: String? = null,
    val parameter: String? = null,
    val hashText: Boolean = false,
    val hashApi: String? = null,
    val intermediate: String? = null,
    val titlePrefix: String? = null,
    val target: ((String) -> String)? = null,
    val tokenPath: String? = null,
    val thanksPath: String? = null,
    val comment: Boolean = false,
    val extract: ((String) -> String?)? = null,
    val variants: ((String) -> List<DownloadVariant>)? = null,
    val encodedMagnet: Boolean = false,
)

internal fun interface Results {
    fun DiscoveryProvider.parse(body: String, request: Lookup): List<TorrentDescription>?
}

internal fun jsonResults(read: DiscoveryProvider.(JsonElement, Lookup) -> List<TorrentDescription>?) =
    Results { body, request ->
        val root = parseJson(body) ?: return@Results null
        if (root is JsonObject && root.failed()) return@Results null
        read(root, request)
    }

internal fun rssResults(titleField: String = "title") = Results { body, request ->
    val channel = parseXml(body)?.child("channel") ?: return@Results null
    val words = request.text.split(' ').filter(String::isNotEmpty)
    channel.children.mapNotNull { item ->
        if (item.name != "item") return@mapNotNull null
        val title = item.child(titleField)?.text ?: item.child("title")?.text ?: return@mapNotNull null
        if (!words.all { title.contains(it, ignoreCase = true) }) return@mapNotNull null
        val enclosure = item.child("enclosure")?.attributes
        release(title, file = enclosure?.get("url") ?: item.child("link")?.text) {
            size = enclosure?.get("length")?.toLongOrNull()
            publishedAt = item.child("pubDate")?.text?.let(::parseMailDate)
        }
    }
}

internal fun discovery(
    name: String,
    display: String,
    addresses: List<String>,
    endpoint: Endpoint,
    results: Results,
    downloads: Set<DownloadType>,
    categories: Map<Category, String> = emptyMap(),
    language: String = "en-US",
    access: ProviderAccess = ProviderAccess.PUBLIC,
    aliases: Set<String> = emptySet(),
    legacyHosts: Set<String> = emptySet(),
    detail: Detail? = null,
    login: LoginForm? = null,
    pageSize: Int = 100,
    latest: Boolean = true,
    auth: MemberAuth? = null,
    ratio: Double? = null,
    seedMinutes: Int? = null,
    serviceId: String = name.lowercase(),
    contentCategories: Set<Category> = categories.keys,
): ProviderDefinition {
    val params = buildMap {
        put(QUERY, endpoint.query)
        endpoint.category?.let { put(CATEGORY, it) }
        endpoint.page?.let { put(PAGE, it) }
        endpoint.key?.let { put(TOKEN, it) }
        endpoint.imdbKey?.let { put(IMDB_ID, it) }
        endpoint.tmdb?.let { put(TMDB_ID, it) }
        endpoint.tvdb?.let { put(TVDB_ID, it) }
    }
    val credentials = when {
        login?.pinField != null -> accountFields + CredentialField.PIN
        login != null -> accountFields
        else -> auth?.required.orEmpty()
    }
    val mapping = mapOf(Category.ALL to "") + categories
    return ProviderDefinition(
        name, display, addresses,
        capabilities = ProviderCapabilities(
            searchParams = params.keys + setOf(SEASON, EPISODE, AIR_DATE, YEAR),
            categories = mapping.keys,
            latestCategories = if (latest) mapping.keys else emptySet(),
            hasSearchPages = endpoint.page != null,
            hasLatestPages = latest && endpoint.page != null,
            requiresResolution = detail != null,
            requiresApiKey = CredentialField.API_KEY in credentials,
        ),
        searchPath = endpoint.path, searchParams = params, categories = mapping,
        access = access, downloads = downloads, languages = setOf(language),
        protocol = if (DownloadType.NZB in downloads) Protocol.USENET else Protocol.TORRENT,
        aliases = aliases, legacyHosts = legacyHosts, resultsPerPage = pageSize,
        serviceId = serviceId,
        contentCategories = contentCategories,
        minimumQueryLength = endpoint.minimumLength,
        showSearch = params.keys.intersect(if (endpoint.movieOnlyTmdb) setOf(IMDB_ID) else showIds),
        optionalCredentials = if (endpoint.key != null && CredentialField.API_KEY !in credentials) {
            setOf(CredentialField.API_KEY)
        } else {
            emptySet()
        },
        requiredCredentials = credentials,
        alternativeCredentials = when {
            login != null -> listOf(cookieFields)
            auth?.visitorPage != null -> listOf(setOf(CredentialField.CHALLENGE_SOLVER))
            else -> emptyList()
        },
        requiresTrackerThanks = detail?.thanksPath != null,
        requiresThanksComment = detail?.comment == true,
        preferImdb = endpoint.imdbKey != null,
        factory = { client, enabled, config ->
            DiscoveryProvider(
                this, enabled, config, client, endpoint, results, detail, auth,
                TrackerOptions(login = login, minimumRatio = ratio, seedMinutes = seedMinutes),
            )
        },
    )
}

private val hexHash = Regex("[a-fA-F0-9]{40}")
private val embeddedMagnet = Regex("""magnet:\?[^"'<>\s]+""")

internal class DiscoveryProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    private val client: HttpClient,
    private val endpoint: Endpoint,
    private val results: Results,
    private val detail: Detail?,
    private val auth: MemberAuth?,
    options: TrackerOptions,
) : TrackerProvider(definition, enabled, config, options, emptyMap()) {
    private val required = definition.requiredCredentials
    override val pageCharset get() = endpoint.charset
    private val origin = Url(baseUrl)
    private val singleCategory = categories.keys.filterNot { it == Category.ALL }.singleOrNull()

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        if (text.isEmpty() && !capabilities.hasLatest) {
            return ProviderResult.Error.InvalidQueryError(name, "$name requires a search term")
        }
        if (text.isNotEmpty() && text.length < endpoint.minimumLength) {
            return ProviderResult.Error.InvalidQueryError(name, "Search term too short for $name")
        }
        if (query.page > 1 && endpoint.page == null) {
            return ProviderResult.Success(name, emptyList(), page = query.page, hasMoreResults = false)
        }
        val visitorPage = auth?.visitorPage
        if (visitorPage != null && !hasCookies && !solveChallenge(baseUrl + visitorPage, requireCookies = true)) {
            return login()
        }
        if (options.login != null || CredentialField.COOKIES in required) {
            ensureLogin(client, options.login)?.let { return it }
        }
        if (CredentialField.API_KEY in required && apiKey == null) return login()
        if (CredentialField.PASSKEY in required && passkey == null) return login()
        if (options.login == null) {
            if (CredentialField.USERNAME in required && username.isNullOrBlank()) return login()
            if (CredentialField.PASSWORD in required && password.isNullOrEmpty()) return login()
        }
        val limit = pageSize(query.limit)
        val alternate = endpoint.alternate
        if (alternate != null) {
            val category = query.category
            if (category in endpoint.alternateCategories) return fetchPage(query, text, area, limit, alternate)
            val first = fetchPage(query, text, area, limit)
            if (first !is ProviderResult.Success || (category != null && category != Category.ALL)) return first
            val second = fetchPage(query, text, area, limit, alternate)
            if (second !is ProviderResult.Success) return second
            val items = (first.torrents + second.torrents)
                .distinctBy { it.hash ?: it.id ?: it.preferredDownloadUrl() ?: it.infoUrl }
                .sortedByDescending { it.publishedAt }
            return ProviderResult.Success(
                name,
                items.take(limit),
                pageSize = limit,
                totalTorrents = items.size,
                requiresResolution = detail != null,
                hasMoreResults = false,
            )
        }
        if (!endpoint.fixedPageSize) return fetchPage(query, text, area, limit)
        if (limit == resultsPerPage) {
            continuation = null
            return fetchPage(query, text, area, limit)
        }

        val window = PageWindow(query.page, limit, resultsPerPage)
        val serverQuery = query.copy(page = window.serverPage)
        val session = currentSession
        val cached = continuation?.takeIf {
            window.start > 0 && !query.skipCache && it.session === session && it.query == serverQuery &&
                it.created.elapsedNow() < 30.seconds
        }
        if (cached == null) continuation = null
        val result = cached?.page ?: fetchPage(serverQuery, text, area, resultsPerPage)
        if (result !is ProviderResult.Success) return result
        val items = result.torrents
        if (cached == null && !query.skipCache && items.size > limit) {
            continuation = ContinuationPage(session, serverQuery, result)
        }
        return window.slice(result)
    }

    private class ContinuationPage(
        val session: ProviderSession,
        val query: TorrentQuery,
        val page: ProviderResult.Success,
    ) {
        val created = TimeSource.Monotonic.markNow()
    }

    @Volatile private var continuation: ContinuationPage? = null

    private suspend fun fetchPage(
        query: TorrentQuery,
        text: String,
        area: Int,
        limit: Int,
        endpoint: Endpoint = this.endpoint,
    ): ProviderResult {
        val request = Lookup(
            text, query.page, limit, categories[query.category].orEmpty(), area != 0,
            apiKey.orEmpty(), passkey.orEmpty(), username.orEmpty(), query,
            query.tmdbId?.takeIf {
                it > 0 &&
                    definition.idSearchMode(query)?.let(definition::supportedIds)?.contains(TMDB_ID) == true
            },
        )
        val target = baseUrl + endpoint.route(request)
        val json = endpoint.json?.invoke(request)
        fun HttpRequestBuilder.prepare(address: String = target) {
            url.takeFrom(address)
            if (auth?.basic == true) basicAuth(request.user, request.passkey)
            if (auth?.userHeader != null) headers[auth.userHeader] = request.user
            if (endpoint.ajax) headers["X-Requested-With"] = "XMLHttpRequest"
            endpoint.referer?.let { headers[HttpHeaders.Referrer] = baseUrl + it }
            endpoint.cookie?.let { extra ->
                val cookies = headers[HttpHeaders.Cookie]
                headers[HttpHeaders.Cookie] = if (cookies == null) extra else "$cookies; $extra"
            }
            if (auth?.header != null) headers[auth.header] = auth.value(request.key)
        }
        val fields = if (json == null) parameters { endpoint.fields(this, request) } else Parameters.Empty
        val reply = when {
            json != null -> httpPostJson(client, json.toString()) { prepare() }

            endpoint.post -> httpPostForm(client, fields) { prepare() }

            else -> httpGet(client) {
                prepare()
                val charset = endpoint.charset
                if (charset == null) {
                    url.parameters.appendAll(fields)
                } else {
                    fields.forEach { key, values ->
                        for (value in values) {
                            url.encodedParameters.append(
                                key.encodeURLParameter(),
                                charset.encode(value),
                            )
                        }
                    }
                }
                if (endpoint.key != null) apiKey?.let { url.parameters.append(endpoint.key, it) }
            }
        }
        val body = reply.bodyOrElse { return it }
        val pages = endpoint.follow?.invoke(body).orEmpty()
        val items = if (pages.isEmpty()) {
            with(results) { parse(body, request) }
        } else {
            val releases = mutableListOf<TorrentDescription>()
            for (path in pages.distinct().take(5)) {
                val page = httpGet(client) { prepare(baseUrl + path) }.bodyOrElse { return it }
                releases.addAll(with(results) { parse(page, request) } ?: return unexpected())
                if (releases.size >= request.limit) break
            }
            releases
        }
        if (items == null) {
            return when {
                options.login != null && body.contains("type=\"password\"", true) -> login()
                else -> unexpected()
            }
        }
        val distinct = items.asSequence()
            .distinctBy { it.hash ?: it.id ?: it.preferredDownloadUrl() ?: it.infoUrl }
            .take(limit)
            .toList()
        val more = hasNextPage(query.page, limit, request.sourceCount ?: items.size, request.total)
        return ProviderResult.Success(
            name,
            distinct,
            page = query.page,
            pageSize = limit,
            totalTorrents = request.total ?: distinct.size,
            requiresResolution = detail != null,
            hasMoreResults = endpoint.page != null && more,
        )
    }

    private fun link(value: String?): String? {
        if (value.isNullOrBlank() || value.startsWith('#')) return null
        if (access == ProviderAccess.PUBLIC) value.takeIfWebAddress()?.let { return it }
        if (auth?.website != null && value.startsWith(auth.website + "/")) return value
        return origin.localLink(value)?.toString()
    }

    fun release(
        title: String?,
        info: String? = null,
        file: String? = null,
        magnet: String? = null,
        hash: String? = null,
        configure: TorrentDescription.Builder.() -> Unit = {},
    ): TorrentDescription? {
        if (title.isNullOrBlank()) return null
        val supplied = magnet ?: file?.takeIf { it.startsWith("magnet:?") }
        val suppliedHash = supplied?.let(::findInfoHash)
        val digest = suppliedHash ?: hash?.let { normalizeInfoHash(it) ?: hexHash.find(it)?.value?.lowercase() }
        val uri = when {
            suppliedHash != null -> supplied
            digest == null -> null
            auth?.hashOnly == true -> "magnet:?xt=urn:btih:$digest"
            else -> buildPublicMagnet(digest, title)
        }
        val download = if (file == supplied) null else link(file)
        val details = if (detail == null || detail.tokenPath != null) {
            link(info)
        } else {
            origin.localLink(info)?.toString() ?: return null
        }
        if (detail == null && uri == null && download == null) return null
        return TorrentDescription(name, title) {
            this.protocol = this@DiscoveryProvider.protocol
            this.hash = digest
            magnetUrl = uri
            if (protocol == Protocol.USENET) nzbUrl = download else torrentUrl = download
            infoUrl = details
            category = singleCategory
            minimumRatio = options.minimumRatio
            minimumSeedMinutes = options.seedMinutes
            isPrivate = if (protocol == Protocol.USENET) null else access != ProviderAccess.PUBLIC
            configure()
        }
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        val url = torrent.torrentUrl ?: torrent.nzbUrl ?: return null
        if (access == ProviderAccess.PUBLIC) return DownloadRequest(url)
        if (auth?.website != null && url.startsWith(auth.website + "/")) return DownloadRequest(url)
        val target = origin.localLink(url) ?: return null
        if (target.segments.any { it == ".." || '/' in it || '\\' in it }) return null
        if (auth == null && !target.encodedPath.contains("/download/")) return null
        val headers = buildMap {
            if (options.login != null || CredentialField.COOKIES in required) {
                putAll(cookieDownload(url)?.headers ?: return null)
            }
            if (auth?.downloadHeader == true && auth.header != null) {
                put(auth.header, auth.value(apiKey ?: return null))
                if (auth.userHeader != null) put(auth.userHeader, username ?: return null)
            }
            auth?.downloadReferer?.let { put(HttpHeaders.Referrer, baseUrl + it) }
        }
        return DownloadRequest(target.toString(), headers)
    }

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult {
        val variants = detail?.variants ?: return resolveFiles(torrents)
        return resolveVariants(torrents) { item ->
            val details =
                origin.localLink(item.infoUrl) ?: return@resolveVariants Downloads(error = unexpected())
            ensureLogin(client, options.login)?.let { return@resolveVariants Downloads(error = it) }
            val body = httpGet(client) { url.takeFrom(details) }.bodyOrElse {
                return@resolveVariants Downloads(error = it)
            }
            val files = variants(body).mapNotNull { variant ->
                val target = origin.localLink(variant.path) ?: return@mapNotNull null
                item.toBuilder().apply {
                    id = variant.id
                    variant.label?.let { title = "${item.title} [$it]" }
                    torrentUrl = target.toString()
                }.build()
            }
            Downloads(files)
        }
    }

    private suspend fun resolveFiles(torrents: List<TorrentDescription>): ResolveResult =
        resolveDownloads(torrents) { item ->
            if (detail?.tokenPath != null) {
                val id = item.id?.toLongOrNull() ?: return@resolveDownloads null to unexpected()
                val header = auth?.header ?: return@resolveDownloads null to unexpected()
                val key = apiKey ?: return@resolveDownloads null to login()
                val response = httpPostForm(client, Parameters.Empty) {
                    url.takeFrom(baseUrl + detail.tokenPath)
                    url.parameters.append("id", id.toString())
                    headers[header] = key
                }.bodyOrElse { return@resolveDownloads null to it }
                val file =
                    (parseJson(response) as? JsonObject)?.text("data") ?: return@resolveDownloads null to unexpected()
                val target = link(file) ?: return@resolveDownloads null to unexpected()
                return@resolveDownloads item.toBuilder().apply { torrentUrl = target }.build() to null
            }
            val details = origin.localLink(item.infoUrl)
            if (detail == null || details == null) return@resolveDownloads null to unexpected()
            if (options.login != null) ensureLogin(client, options.login)?.let { return@resolveDownloads null to it }
            if (detail.thanksPath != null) {
                if (!config.allowTrackerThanks) {
                    return@resolveDownloads null to
                        ProviderResult.Error.InvalidQueryError(name, "Tracker thanks require opt-in")
                }
                val id = details.parameters["id"]?.toLongOrNull() ?: return@resolveDownloads null to unexpected()
                val failure = currentSession.thanks.sendOnce(id.toString()) {
                    acknowledge(id, detail.thanksPath, detail.comment)
                }
                if (failure != null) return@resolveDownloads null to failure
            }
            val body = httpGet(client) {
                if (detail.target != null) {
                    url.takeFrom(detail.target.invoke(details.toString()))
                } else if (detail.intermediate != null) {
                    val id = details.encodedPath.substringAfterLast('-').removeSuffix(".html")
                    url.takeFrom(baseUrl + detail.intermediate + id.encodeURLParameter())
                } else if (detail.hashApi == null) {
                    url.takeFrom(details)
                } else {
                    url.takeFrom(baseUrl + detail.hashApi)
                    url.parameters.append("hashes", details.segments.lastOrNull().orEmpty())
                }
            }.bodyOrElse { return@resolveDownloads null to it }
            val raw = when {
                detail.extract != null -> detail.extract.invoke(body)

                detail.hashApi != null -> hexHash.find(body)?.value

                detail.hashText -> KtSoupParser.parse(body).use { doc ->
                    doc.querySelectorAll(checkNotNull(detail.selector)).firstNotNullOfOrNull {
                        hexHash.find(it.textContent())?.value
                    }
                }

                detail.titlePrefix != null -> KtSoupParser.parse(body).use { doc ->
                    doc.querySelectorAll("a[title]").firstOrNull {
                        it.attr("title")?.startsWith(detail.titlePrefix) == true
                    }?.attr("href")
                }

                else -> KtSoupParser.parse(body).use { doc ->
                    if (detail.encodedMagnet) {
                        val data = doc.querySelector("button#magnet-button")?.attr("data-link")
                        if (data != null) {
                            return@use try {
                                Base64.decode(data).decodeToString().takeIf { it.startsWith("magnet:?") }
                            } catch (_: IllegalArgumentException) {
                                null
                            }
                        }
                    }
                    doc.querySelector(detail.selector ?: "a[href^='magnet:?']")?.attr("href")
                        ?: if (detail.selector == null) embeddedMagnet.find(body)?.value else null
                }
            } ?: return@resolveDownloads null to unexpected()
            val value = if (detail.parameter == null) {
                raw
            } else {
                parseQueryString(raw.substringAfter('?'))[detail.parameter]
                    ?: return@resolveDownloads null to unexpected()
            }
            val resolved = item.toBuilder().apply {
                when {
                    detail.hashText || detail.hashApi != null -> {
                        hash = normalizeInfoHash(value)
                        magnetUrl =
                            if (auth?.hashOnly == true) "magnet:?xt=urn:btih:$hash" else buildPublicMagnet(value, title)
                    }

                    value.startsWith("magnet:?") -> {
                        hash = findInfoHash(value) ?: return@resolveDownloads null to unexpected()
                        magnetUrl = value
                    }

                    else -> torrentUrl = link(value)
                }
            }.build()
            resolved to null
        }

    private suspend fun acknowledge(id: Long, path: String, comment: Boolean): ProviderResult.Error? {
        val reply = if (comment) {
            val text = config.trackerThanksComment?.takeIf { it.isNotBlank() }
                ?: return ProviderResult.Error.InvalidQueryError(name, "Missing thanks comment")
            httpPostForm(
                client,
                parameters {
                    append("action", "add")
                    append("tid", id.toString())
                    append("text", text)
                    append("submit", "Opslaan")
                },
            ) { url.takeFrom(baseUrl + path) }
        } else {
            httpGet(client) {
                url.takeFrom(baseUrl + path)
                url.parameters.append("id", id.toString())
            }
        }
        return reply.error
    }
}
