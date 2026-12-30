package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.takeFrom
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.cleanBaseUrl
import torrentsearch.internal.normalizeImdbId
import torrentsearch.models.Category
import torrentsearch.models.CredentialField
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentQuery
import kotlin.time.Duration.Companion.seconds

internal val accountFields = setOf(CredentialField.USERNAME, CredentialField.PASSWORD)
internal val cookieFields = setOf(CredentialField.COOKIES)

internal enum class TrackerFormat(val path: String, val categoryKey: String) {
    NEXUS_JSON("/api/v1/torrents", "filter[category][in][]"),
    NEXUS_HTML("/torrents.php", "cat"),
    LUMINANCE("/torrents.php", "filter_cat"),
    TSUE("/", "cid[]"),
    XBTT("/browse.php", "filter_cat"),
}

internal enum class Layout {
    STANDARD,
    TRAILING,
    CARDS,
    HD_CHINA,
    STAFF,
    COMMENTS,
    OPEN_CD,
    AZUSA,
    SIX_FROM_END,
    SIXTH,
    VIDEO,
    MEDIA,
    INFO,
    SLUG,
    DOWNLOAD_FORM,
}

internal class HitAndRun(val seedMinutes: Int, val minimumRatio: Double? = null)

internal class TrackerOptions(
    val login: LoginForm? = null,
    val path: String? = null,
    val specialPath: String = "/special.php",
    val post: Boolean = false,
    val pid: Int = 32,
    val searchType: String = "name",
    val filter: Boolean = true,
    val searchMode: Boolean = true,
    val delaySeconds: Int = 2,
    val includeDead: Int = 0,
    val queryKey: String? = null,
    val minimumRatio: Double? = null,
    val seedMinutes: Int? = null,
    val imdbFormat: ImdbFormat = ImdbFormat.FULL,
    val imdbArea: Int? = null,
    val doubanArea: Int? = null,
    val searchArea: Int = 0,
    val special: Set<Int> = emptySet(),
    val hitAndRun: HitAndRun? = null,
    val layout: Layout = Layout.STANDARD,
    val categoryKey: String? = null,
    val resolveDetails: Boolean = false,
    val deriveDownload: Boolean = false,
    val sort: Boolean = true,
    val extra: Map<String, String> = emptyMap(),
)

internal fun tracker(
    format: TrackerFormat,
    name: String,
    displayName: String,
    addresses: List<String>,
    categories: Map<Category, List<Int>>,
    options: TrackerOptions,
    language: String = "zh-CN",
    legacyHosts: Set<String> = emptySet(),
    aliases: Set<String> = emptySet(),
    access: ProviderAccess = ProviderAccess.PRIVATE,
    serviceId: String = name.lowercase(),
    contentCategories: Set<Category> = categories.keys,
): ProviderDefinition {
    val json = format == TrackerFormat.NEXUS_JSON
    val params = buildMap {
        put(SearchParam.QUERY, options.queryKey ?: if (json) "filter[title]" else "search")
        if (options.filter) put(SearchParam.CATEGORY, options.categoryKey ?: format.categoryKey)
        put(SearchParam.PAGE, "page")
        if (json) put(SearchParam.LIMIT, "per_page")
        if (options.doubanArea != null) put(SearchParam.DOUBAN_ID, getValue(SearchParam.QUERY))
        if (options.imdbArea != null) {
            put(
                SearchParam.IMDB_ID,
                if (format == TrackerFormat.LUMINANCE) {
                    "searchtext"
                } else {
                    getValue(SearchParam.QUERY)
                },
            )
        }
    }
    val mapping = buildMap {
        put(Category.ALL, "")
        categories.forEach { put(it.key, it.value.joinToString(",")) }
    }
    return ProviderDefinition(
        name = name,
        displayName = displayName,
        serviceId = serviceId,
        optionalCredentials = if (options.login?.twoStep == true) setOf(CredentialField.PIN) else emptySet(),
        addresses = addresses,
        legacyHosts = legacyHosts,
        aliases = if (json) setOf("$name-api", "$displayName (API)") else aliases,
        languages = setOf(language),
        access = access,
        downloadOnly = if (json) setOf(CredentialField.PASSKEY) else emptySet(),
        downloads = setOf(DownloadType.TORRENT_FILE),
        searchPath = options.path ?: format.path,
        searchParams = params,
        categories = mapping,
        contentCategories = contentCategories,
        requiredCredentials = when {
            json -> setOf(CredentialField.API_KEY, CredentialField.PASSKEY)
            options.login != null -> accountFields
            else -> cookieFields
        },
        alternativeCredentials = if (options.login != null) listOf(cookieFields) else emptyList(),
        capabilities = ProviderCapabilities(
            searchParams = params.keys + setOf(
                SearchParam.SEASON,
                SearchParam.EPISODE,
                SearchParam.AIR_DATE,
                SearchParam.YEAR,
            ),
            categories = mapping.keys,
            latestCategories = mapping.keys,
            requiresApiKey = json,
            requiresResolution = json || options.resolveDetails,
            minimumDelay = options.delaySeconds.seconds,
        ),
        preferImdb = options.imdbArea != null,
        factory = { client, enabled, config ->
            when (format) {
                TrackerFormat.NEXUS_JSON -> NexusJsonProvider(this, enabled, config, options, categories, client)

                TrackerFormat.LUMINANCE, TrackerFormat.TSUE ->
                    BrowseProvider(this, enabled, config, options, categories, client, format == TrackerFormat.TSUE)

                else -> TrackerHtmlProvider(
                    this,
                    enabled,
                    config,
                    options,
                    categories,
                    client,
                    format == TrackerFormat.XBTT,
                )
            }
        },
    )
}

internal abstract class TrackerProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    protected val options: TrackerOptions,
    private val ids: Map<Category, List<Int>>,
) : SiteProvider(definition, enabled, config) {
    final override val baseUrl = cleanBaseUrl(config.baseUrl ?: knownBaseUrls.first(), searchPath)

    private val byId = ids.uniqueCategories()

    final override val loginPagePath: String? get() = options.login?.page

    internal val loginPin: String? get() = config.credentials.pin

    internal suspend fun loginPage(client: HttpClient, path: String) = httpGet(client) {
        url.takeFrom(baseUrl + path)
    }

    internal suspend fun submitLogin(client: HttpClient, form: LoginForm, fields: Parameters, target: String) =
        httpPostForm(client, fields) {
            url.takeFrom(target)
            headers[HttpHeaders.Referrer] = baseUrl + (form.page ?: form.submit)
            form.initialCookie?.let { headers[HttpHeaders.Cookie] = it }
            if (form.securityToken) headers["X-Requested-With"] = "XMLHttpRequest"
        }

    protected fun cookieDownload(url: String): DownloadRequest? {
        val cookies = currentSession.downloadCookies(Url(url)).takeIf { it.isNotBlank() } ?: return null
        return DownloadRequest(url, mapOf(HttpHeaders.Cookie to cookies, HttpHeaders.UserAgent to userAgent))
    }

    protected fun categoryFor(id: Int?, requested: Category?): Category? = when {
        !options.filter && ids.size == 1 -> ids.keys.first()
        requested == null || requested == Category.ALL -> byId[id]
        id == null || id in ids[requested].orEmpty() -> requested
        else -> byId[id]
    }

    final override suspend fun latest(category: Category, page: Int): ProviderResult {
        if (page < 1) return invalid()
        return load(TorrentQuery(category = category, page = page), "", null)
    }

    final override suspend fun search(query: TorrentQuery): ProviderResult {
        val ids = definition.idSearchMode(query)?.let(definition::supportedIds).orEmpty()
        val imdb = if (SearchParam.IMDB_ID in ids) normalizeImdbId(query.imdbId) else null
        if (imdb != null) return load(query, options.imdbFormat.encode(imdb), options.imdbArea ?: 1)
        val douban = query.doubanId
        if (douban != null && douban > 0 && options.doubanArea != null) {
            return load(query, douban.toString(), options.doubanArea)
        }
        val hasId = (SearchParam.TMDB_ID in ids && (query.tmdbId ?: 0) > 0) ||
            (SearchParam.TVDB_ID in ids && (query.tvdbId ?: 0) > 0)
        val text = query.searchText() ?: if (hasId) "" else return invalid()
        return load(query, text, null)
    }

    private suspend fun load(query: TorrentQuery, text: String, area: Int?): ProviderResult {
        if (query.page < 1) return invalid()
        requireCategory(query.category)?.let { return it }
        val session = currentSession
        val cookies = session.formCookies
        val result = fetch(query, text, area ?: options.searchArea, ids[query.category].orEmpty())
        if (result is ProviderResult.Error.LoginRefused) session.invalidateLogin(cookies)
        return result
    }

    protected abstract suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult

    protected fun unexpected() = ProviderResult.Error.UnexpectedPage(name, "Unexpected results from $name")
    protected fun login() = ProviderResult.Error.LoginRefused(name, "$name requires valid credentials")
    private fun invalid() = ProviderResult.Error.InvalidQueryError(name, "Invalid search or page for $name")
}
