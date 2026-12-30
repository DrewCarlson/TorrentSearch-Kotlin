package torrentsearch.providers

import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.cleanBaseUrl
import torrentsearch.internal.normalizeImdbId
import torrentsearch.models.*

internal enum class TrackerFormat(val path: String, val categoryKey: String) {
    NEXUS_JSON("/api/v1/torrents", "filter[category][in][]"),
    NEXUS_HTML("/torrents.php", "cat"),
    XBTT("/browse.php", "filter_cat"),
}

internal enum class Layout { STANDARD, TRAILING, CARDS, HD_CHINA, STAFF, COMMENTS, OPEN_CD, AZUSA }

internal class TrackerOptions(
    val minimumRatio: Double? = null,
    val seedMinutes: Int? = null,
    val imdbArea: Int? = null,
    val searchArea: Int = 0,
    val special: Set<Int> = emptySet(),
    val layout: Layout = Layout.STANDARD,
    val categoryKey: String? = null,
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
): ProviderDefinition {
    val json = format == TrackerFormat.NEXUS_JSON
    val params = buildMap {
        put(SearchParam.QUERY, if (json) "filter[title]" else "search")
        put(SearchParam.CATEGORY, options.categoryKey ?: format.categoryKey)
        put(SearchParam.PAGE, "page")
        if (json) put(SearchParam.LIMIT, "per_page")
        if (options.imdbArea != null) put(SearchParam.IMDB_ID, "search")
    }
    val mapping = buildMap {
        put(Category.ALL, "")
        categories.forEach { (category, ids) -> put(category, ids.joinToString(",")) }
    }
    return ProviderDefinition(
        name = name,
        displayName = displayName,
        addresses = addresses,
        legacyHosts = legacyHosts,
        aliases = if (json) setOf("$name-api", "$displayName (API)") else emptySet(),
        languages = setOf(language),
        access = ProviderAccess.PRIVATE,
        downloads = setOf(DownloadType.TORRENT_FILE),
        searchPath = format.path,
        searchParams = params,
        categories = mapping,
        requiredCredentials = if (json) {
            setOf(CredentialField.API_KEY, CredentialField.PASSKEY)
        } else {
            setOf(CredentialField.COOKIES)
        },
        capabilities = ProviderCapabilities(
            searchParams = params.keys + setOf(
                SearchParam.SEASON, SearchParam.EPISODE, SearchParam.AIR_DATE, SearchParam.YEAR,
            ),
            categories = mapping.keys,
            latestCategories = mapping.keys,
            requiresApiKey = json,
            requiresResolution = json,
        ),
        preferImdb = options.imdbArea != null,
        factory = { client, enabled, config ->
            if (json) NexusJsonProvider(this, enabled, config, options, categories, client)
            else TrackerHtmlProvider(this, enabled, config, options, categories, client, format == TrackerFormat.XBTT)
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

    private val byId = buildMap<Int, Category?> {
        for ((category, values) in ids) {
            for (id in values) put(id, if (containsKey(id)) null else category)
        }
    }

    protected fun categoryFor(id: Int?, requested: Category?): Category? = when {
        requested == null || requested == Category.ALL -> byId[id]
        id == null || id in ids[requested].orEmpty() -> requested
        else -> byId[id]
    }

    final override suspend fun latest(category: Category, page: Int): ProviderResult {
        if (page < 1) return invalid()
        return load(TorrentQuery(category = category, page = page), "", null)
    }

    final override suspend fun search(query: TorrentQuery): ProviderResult {
        val imdb = options.imdbArea?.let { normalizeImdbId(query.imdbId) }
        val text = imdb ?: query.searchText() ?: return invalid()
        return load(query, text, imdb?.let { options.imdbArea })
    }

    private suspend fun load(query: TorrentQuery, text: String, area: Int?): ProviderResult {
        if (query.page < 1) return invalid()
        requireCategory(query.category)?.let { return it }
        return fetch(query, text, area ?: options.searchArea, ids[query.category].orEmpty())
    }

    protected abstract suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult

    protected fun unexpected() = ProviderResult.Error.UnexpectedPage(name, "Unexpected results from $name")
    protected fun login() = ProviderResult.Error.LoginRefused(name, "$name requires valid credentials")
    private fun invalid() = ProviderResult.Error.InvalidQueryError(name, "Invalid search or page for $name")
}
