package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.HttpHeaders
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.parameters
import io.ktor.http.takeFrom
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.pageOffset
import torrentsearch.models.Category
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.CSRF_TOKEN
import torrentsearch.models.CredentialField.PASSKEY
import torrentsearch.models.CredentialField.PIN
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.SearchParam.AIR_DATE
import torrentsearch.models.SearchParam.CATEGORY
import torrentsearch.models.SearchParam.EPISODE
import torrentsearch.models.SearchParam.IMDB_ID
import torrentsearch.models.SearchParam.PAGE
import torrentsearch.models.SearchParam.QUERY
import torrentsearch.models.SearchParam.SEASON
import torrentsearch.models.SearchParam.TMDB_ID
import torrentsearch.models.SearchParam.TVDB_ID
import torrentsearch.models.SearchParam.YEAR
import torrentsearch.models.TorrentQuery
import kotlin.time.Duration.Companion.seconds

internal enum class CategoryFilter(val key: String, val encoding: CategoryEncoding = CategoryEncoding.CSV) {
    NONE(""),
    CHECKBOX("c", CategoryEncoding.PREFIX),
    PREFIX("cat", CategoryEncoding.PREFIX),
    GAZELLE("filter_cat", CategoryEncoding.BRACKETS),
    ARRAY("categories[]", CategoryEncoding.REPEATED),
    FORUM("f[]", CategoryEncoding.REPEATED),
    FORUM_LIST("f"),
    PHPBB("fid[]", CategoryEncoding.REPEATED),
    XBT("category", CategoryEncoding.SEMICOLON),
    SINGLE("category", CategoryEncoding.SINGLE),
    CAT("cat", CategoryEncoding.SINGLE),
    CATS("cats"),
    SUBCATEGORY("scat"),
}

internal enum class Paging(val key: String) {
    ZERO("page"),
    ONE("page"),
    START("start"),
    INDEX("index"),
    XBT("pages"),
    SHORT("p"),
}

internal class SearchRoute(
    val path: String,
    val query: String,
    val filter: CategoryFilter,
    val paging: Paging = Paging.ZERO,
    val fields: Map<String, String> = emptyMap(),
    val post: Boolean = false,
    val charset: LegacyCharset? = null,
    val imdb: String? = null,
    val tmdb: String? = null,
    val tvdb: String? = null,
    val imdbFormat: ImdbFormat = ImdbFormat.FULL,
    val imdbFields: Map<String, String> = emptyMap(),
    val pageSize: Int = 50,
    val delay: Int = 2,
    val ajax: Boolean = false,
    val csrf: Boolean = false,
    val cookie: String? = null,
) {
    fun parameters(text: String, ids: List<Int>, request: TorrentQuery, byImdb: Boolean): Parameters = parameters {
        val page = request.page
        if (tmdb != null) request.tmdbId?.takeIf { it > 0 }?.let { append(tmdb, it.toString()) }
        if (tvdb != null) request.tvdbId?.takeIf { it > 0 }?.let { append(tvdb, it.toString()) }
        fields.forEach { (key, value) -> append(key, value) }
        if (byImdb) imdbFields.forEach { (key, value) -> set(key, value) }
        val key = if (byImdb) imdb ?: query else query
        set(key, if (byImdb) imdbFormat.encode(text) else text)
        if (key != query) set(query, "")
        val index = when (paging) {
            Paging.START, Paging.INDEX -> pageOffset(page, pageSize)
            Paging.ONE -> page.toLong()
            else -> page - 1L
        }
        set(paging.key, index.toString())
        if (filter != CategoryFilter.NONE) categories(filter.key, ids, filter.encoding)
    }
}

internal enum class Feed { HTML, THX, THX_ITEMS, RAR_COOKIE, RAR_KEY, RAR_PASSKEY }

internal fun classic(
    name: String,
    displayName: String,
    addresses: List<String>,
    language: String,
    categories: Map<Category, String>,
    route: SearchRoute,
    layout: Listing? = null,
    feed: Feed = Feed.HTML,
    login: LoginForm? = null,
    access: ProviderAccess = ProviderAccess.PRIVATE,
    aliases: Set<String> = emptySet(),
    legacyHosts: Set<String> = emptySet(),
    ratio: Double? = null,
    minutes: Int? = null,
    xmlApi: Boolean = false,
): ProviderDefinition {
    val api = feed == Feed.RAR_KEY || feed == Feed.RAR_PASSKEY
    val public = access == ProviderAccess.PUBLIC
    val required = when {
        public -> emptySet()
        feed == Feed.RAR_KEY -> setOf(API_KEY)
        feed == Feed.RAR_PASSKEY -> setOf(API_KEY, PASSKEY)
        route.csrf -> cookieFields + CSRF_TOKEN
        login == null -> cookieFields
        login.pinField != null -> accountFields + PIN
        else -> accountFields
    }
    val params = buildMap {
        put(QUERY, route.query)
        put(PAGE, route.paging.key)
        if (route.filter != CategoryFilter.NONE) put(CATEGORY, route.filter.key)
        route.imdb?.let { put(IMDB_ID, it) }
        route.tmdb?.let { put(TMDB_ID, it) }
        route.tvdb?.let { put(TVDB_ID, it) }
        if (xmlApi) put(TMDB_ID, "tmdbid")
    }
    val mapping = mapOf(Category.ALL to "") + categories
    val options = TrackerOptions(login = login, minimumRatio = ratio, seedMinutes = minutes)
    return ProviderDefinition(
        name = name, displayName = displayName, addresses = addresses, languages = setOf(language),
        access = access, aliases = aliases, legacyHosts = legacyHosts,
        downloads = setOf(DownloadType.TORRENT_FILE),
        searchPath = route.path, searchParams = params, categories = mapping,
        resultsPerPage = route.pageSize, requiredCredentials = required,
        alternativeCredentials = buildList {
            if (login != null || (public && layout?.optionalCookies == true)) add(cookieFields)
            if (public && login != null) add(accountFields)
            if (xmlApi) add(setOf(API_KEY))
        },
        downloadOnly = if (feed == Feed.RAR_PASSKEY) setOf(PASSKEY) else emptySet(),
        apiSearchPath = if (xmlApi) "/api.php" else null,
        apiOnlyIds = if (xmlApi) setOf(TMDB_ID) else emptySet(),
        localCategories = when (route.filter) {
            CategoryFilter.SINGLE, CategoryFilter.CAT -> categories.filterValues { ',' in it }.keys
            CategoryFilter.NONE -> if (categories.size > 1) categories.keys else emptySet()
            else -> emptySet()
        },
        requiresTrackerThanks = layout?.thanks != null,
        capabilities = ProviderCapabilities(
            searchParams = params.keys + setOf(SEASON, EPISODE, YEAR, AIR_DATE),
            categories = mapping.keys,
            latestCategories = mapping.keys,
            requiresApiKey = api,
            minimumDelay = route.delay.seconds,
            requiresResolution = layout?.deferred == true || feed == Feed.RAR_PASSKEY,
        ),
        preferImdb = route.imdb != null,
        factory = { client, enabled, config ->
            val ids = categories.mapValues { it.value.split(',').mapNotNull(String::toIntOrNull) }
            if (layout != null) {
                ListingProvider(this, enabled, config, options, ids, client, route, layout)
            } else {
                FeedProvider(this, enabled, config, options, ids, client, route, feed, xmlApi)
            }
        },
    )
}

internal abstract class ClassicProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    protected val client: HttpClient,
    protected val route: SearchRoute,
) : TrackerProvider(definition, enabled, config, options, categories) {
    protected val origin = Url(baseUrl)
    override val pageCharset = route.charset

    protected suspend fun browse(
        fields: Parameters,
        headers: Map<String, String> = emptyMap(),
        path: String = searchPath,
    ): ProviderPage {
        if (route.post) {
            return httpPostForm(client, fields) {
                url.takeFrom(baseUrl + path)
                this.headers[HttpHeaders.Referrer] = baseUrl + path
                if (route.ajax) this.headers["X-Requested-With"] = "XMLHttpRequest"
            }
        }
        return httpGet(client) {
            url.takeFrom(baseUrl + path)
            val charset = pageCharset
            if (charset == null) {
                url.parameters.appendAll(fields)
            } else {
                fields.forEach { key, values ->
                    for (value in values) url.encodedParameters.append(key.encodeURLParameter(), charset.encode(value))
                }
            }
            if (route.ajax) this.headers["X-Requested-With"] = "XMLHttpRequest"
            route.cookie?.let { this.headers.append(HttpHeaders.Cookie, it) }
            headers.forEach { (key, value) -> this.headers[key] = value }
        }
    }
}
