package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.*
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.*
import torrentsearch.models.*
import torrentsearch.models.SearchParam.*
import kotlin.time.Clock

internal class Lookup(
    val text: String,
    val page: Int,
    val limit: Int,
    val category: String,
    val imdb: Boolean,
) {
    val offset: Long get() = (page - 1L) * limit
    val latest: Boolean get() = text.isEmpty()
    val year: String get() = Clock.System.now().toString().take(4)
    val segment: String get() = text.encodeURLPathPart()
}

internal class Endpoint(
    val path: String,
    val query: String,
    val category: String? = null,
    val page: String? = null,
    val minimumLength: Int = 1,
    val key: String? = null,
    val imdb: Boolean = false,
    val charset: LegacyCharset? = null,
    val referer: String? = null,
    val route: Lookup.() -> String = { path },
    val json: (Lookup.() -> JsonObject?)? = null,
    val fields: ParametersBuilder.(Lookup) -> Unit = { append(query, it.text) },
)

internal class Detail(
    val selector: String? = null,
    val parameter: String? = null,
    val hashText: Boolean = false,
    val hashApi: String? = null,
    val intermediate: String? = null,
    val titlePrefix: String? = null,
)

internal fun interface Results {
    fun DiscoveryProvider.parse(body: String, request: Lookup): List<TorrentDescription>?
}

internal fun jsonResults(
    read: DiscoveryProvider.(JsonElement, Lookup) -> List<TorrentDescription>?,
) = Results { body, request -> parseJson(body)?.let { read(it, request) } }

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
): ProviderDefinition {
    val params = buildMap {
        put(QUERY, endpoint.query)
        endpoint.category?.let { put(CATEGORY, it) }
        endpoint.page?.let { put(PAGE, it) }
        endpoint.key?.let { put(TOKEN, it) }
        if (endpoint.imdb) put(IMDB_ID, endpoint.query)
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
        ),
        searchPath = endpoint.path, searchParams = params, categories = mapping,
        access = access, downloads = downloads, languages = setOf(language),
        protocol = if (DownloadType.NZB in downloads) Protocol.USENET else Protocol.TORRENT,
        aliases = aliases, legacyHosts = legacyHosts, resultsPerPage = pageSize,
        requiredCredentials = if (login == null) emptySet() else accountFields,
        alternativeCredentials = if (login == null) emptyList() else listOf(cookieFields),
        preferImdb = endpoint.imdb,
        factory = { client, enabled, config ->
            DiscoveryProvider(this, enabled, config, client, endpoint, results, detail, login)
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
    login: LoginForm?,
) : TrackerProvider(definition, enabled, config, TrackerOptions(login = login), emptyMap()) {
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
        if (options.login != null) ensureLogin(client, options.login)?.let { return it }
        val request = Lookup(text, query.page, pageSize(query.limit), categories[query.category].orEmpty(), area != 0)
        val target = baseUrl + endpoint.route(request)
        val json = endpoint.json?.invoke(request)
        val (body, error) = if (json == null) httpGet(client) {
            url.takeFrom(target)
            endpoint.referer?.let { headers[HttpHeaders.Referrer] = baseUrl + it }
            val fields = parameters { endpoint.fields(this, request) }
            val charset = endpoint.charset
            if (charset == null) url.parameters.appendAll(fields)
            else fields.forEach { key, values ->
                for (value in values) url.encodedParameters.append(key.encodeURLParameter(), charset.encode(value))
            }
            if (endpoint.key != null) apiKey?.let { url.parameters.append(endpoint.key, it) }
        } else httpPostJson(client, json.toString()) { url.takeFrom(target) }
        if (body == null) return error!!
        val items = with(results) { parse(body, request) } ?: return when {
            options.login != null && body.contains("type=\"password\"", true) -> login()
            else -> unexpected()
        }
        val distinct = items.asSequence().distinctBy { it.hash ?: it.id ?: it.preferredDownloadUrl() ?: it.infoUrl }
            .take(request.limit).toList()
        return ProviderResult.Success(
            name, distinct, page = request.page, pageSize = request.limit,
            requiresResolution = detail != null, hasMoreResults = endpoint.page != null && items.size >= request.limit,
        )
    }

    private fun link(value: String?): String? {
        if (value.isNullOrBlank() || value.startsWith('#')) return null
        if (access == ProviderAccess.PUBLIC) value.takeIfWebAddress()?.let { return it }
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
        val uri = if (suppliedHash != null) supplied else digest?.let { buildPublicMagnet(it, title) }
        val download = if (file == supplied) null else link(file)
        val details = if (detail == null) link(info) else origin.localLink(info)?.toString() ?: return null
        if (detail == null && uri == null && download == null) return null
        return TorrentDescription(name, title) {
            this.protocol = this@DiscoveryProvider.protocol
            this.hash = digest
            magnetUrl = uri
            if (protocol == Protocol.USENET) nzbUrl = download else torrentUrl = download
            infoUrl = details
            category = singleCategory
            isPrivate = if (protocol == Protocol.USENET) null else access != ProviderAccess.PUBLIC
            configure()
        }
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        val url = torrent.torrentUrl ?: torrent.nzbUrl ?: return null
        if (access == ProviderAccess.PUBLIC) return DownloadRequest(url)
        if (origin.localLink(url)?.encodedPath?.contains("/download/") != true) return null
        return cookieDownload(url)
    }

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult = resolveDownloads(torrents) { item ->
        val details = origin.localLink(item.infoUrl)
        if (detail == null || details == null) return@resolveDownloads null to unexpected()
        if (options.login != null) ensureLogin(client, options.login)?.let { return@resolveDownloads null to it }
        val (body, error) = httpGet(client) {
            if (detail.intermediate != null) {
                val id = details.encodedPath.substringAfterLast('-').removeSuffix(".html")
                url.takeFrom(baseUrl + detail.intermediate + id.encodeURLParameter())
            } else if (detail.hashApi == null) url.takeFrom(details)
            else {
                url.takeFrom(baseUrl + detail.hashApi)
                url.parameters.append("hashes", details.segments.lastOrNull().orEmpty())
            }
        }
        if (body == null) return@resolveDownloads null to error
        val raw = when {
            detail.hashApi != null -> hexHash.find(body)?.value
            detail.hashText -> parseHtml(body).use { doc ->
                doc.querySelectorAll(checkNotNull(detail.selector)).firstNotNullOfOrNull { hexHash.find(it.textContent())?.value }
            }
            detail.titlePrefix != null -> parseHtml(body).use { doc ->
                doc.querySelectorAll("a[title]").firstOrNull {
                    it.attr("title")?.startsWith(detail.titlePrefix) == true
                }?.attr("href")
            }
            else -> parseHtml(body).use { doc ->
                doc.querySelector(detail.selector ?: "a[href^='magnet:?']")?.attr("href")
                    ?: if (detail.selector == null) embeddedMagnet.find(body)?.value else null
            }
        } ?: return@resolveDownloads null to unexpected()
        val value = if (detail.parameter == null) raw else parseQueryString(raw.substringAfter('?'))[detail.parameter]
            ?: return@resolveDownloads null to unexpected()
        val resolved = item.toBuilder().apply {
            when {
                detail.hashText || detail.hashApi != null -> {
                    hash = normalizeInfoHash(value)
                    magnetUrl = buildPublicMagnet(value, title)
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
}
