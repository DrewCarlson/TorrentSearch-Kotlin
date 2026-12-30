package torrentsearch

import io.ktor.client.HttpClient
import torrentsearch.internal.normalizeImdbId
import torrentsearch.models.Category
import torrentsearch.models.CredentialField
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.CHALLENGE_SOLVER
import torrentsearch.models.CredentialField.COOKIES
import torrentsearch.models.CredentialField.CSRF_TOKEN
import torrentsearch.models.CredentialField.PASSKEY
import torrentsearch.models.CredentialField.PASSWORD
import torrentsearch.models.CredentialField.PIN
import torrentsearch.models.CredentialField.USERNAME
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.SearchParam
import torrentsearch.models.SearchParam.AIR_DATE
import torrentsearch.models.SearchParam.CATEGORY
import torrentsearch.models.SearchParam.DOUBAN_ID
import torrentsearch.models.SearchParam.IMDB_ID
import torrentsearch.models.SearchParam.QUERY
import torrentsearch.models.SearchParam.SEASON
import torrentsearch.models.SearchParam.TMDB_ID
import torrentsearch.models.SearchParam.TVDB_ID
import torrentsearch.models.TorrentQuery

public enum class ProviderAccess { PUBLIC, SEMI_PRIVATE, PRIVATE, UNKNOWN }

public enum class DownloadType { MAGNET, TORRENT_FILE, NZB }

public enum class CategoryFiltering { UNSUPPORTED, NONE, SERVER, LOCAL }

public enum class SearchMode { MOVIE, SHOW, EPISODE, DAILY }

/** One complete sign-in option. No credential values are stored here. */
public class ProviderAuthentication internal constructor(
    public val credentials: Set<CredentialField>,
    public val searchCredentials: Set<CredentialField>,
    public val access: ProviderAccess,
    public val searchPath: String,
) {
    /** Checks for supplied values without contacting the site. */
    public fun accepts(config: ProviderConfig, searchOnly: Boolean = false): Boolean =
        (if (searchOnly) searchCredentials else credentials).all { field ->
            val account = config.credentials
            when (field) {
                API_KEY -> !config.apiKey.isNullOrBlank()
                PASSKEY -> !account.passkey.isNullOrBlank()
                COOKIES -> config.cookies.any { it.isSessionCookie() }
                USERNAME -> !account.username.isNullOrBlank()
                PASSWORD -> !account.password.isNullOrEmpty()
                PIN -> !account.pin.isNullOrBlank()
                CHALLENGE_SOLVER -> config.challengeSolver != null
                CSRF_TOKEN -> !account.csrfToken.isNullOrBlank()
            }
        }
}

internal fun String.isSessionCookie(): Boolean =
    substringBefore('=').isNotBlank() && substringAfter('=', "").isNotBlank()

private val movieIds = setOf(IMDB_ID, TMDB_ID, DOUBAN_ID)
internal val showIds = movieIds + TVDB_ID

/** Describes a site without creating a client or opening a session. */
public class ProviderDefinition internal constructor(
    public val name: String,
    public val displayName: String,
    public val addresses: List<String>,
    public val capabilities: ProviderCapabilities,
    public val searchPath: String,
    public val searchParams: Map<SearchParam, String>,
    public val categories: Map<Category, String>,
    public val requiredCredentials: Set<CredentialField> =
        if (capabilities.requiresApiKey) setOf(API_KEY) else emptySet(),
    /** Accepted alternatives to the primary credentials, for example a signed-in session. */
    public val alternativeCredentials: List<Set<CredentialField>> = emptyList(),
    public val requiresTrackerThanks: Boolean = false,
    /** Resolving a file requires an explicit [ProviderConfig.trackerThanksComment]. */
    public val requiresThanksComment: Boolean = false,
    public val resultsPerPage: Int = 100,
    public val protocol: Protocol = Protocol.TORRENT,
    public val access: ProviderAccess = ProviderAccess.UNKNOWN,
    /** Possible download methods after any required resolution. */
    public val downloads: Set<DownloadType> = setOf(DownloadType.MAGNET),
    public val languages: Set<String> = emptySet(),
    public val aliases: Set<String> = emptySet(),
    public val legacyHosts: Set<String> = emptySet(),
    public val enabledByDefault: Boolean = false,
    public val isSample: Boolean = false,
    public val sharedLatest: Boolean = false,
    /** Prefer an IMDb search over text when both are available. */
    public val preferImdb: Boolean = false,
    public val showsRequireTvdb: Boolean = false,
    /** Routes share a service ID only when explicitly grouped. */
    public val serviceId: String = name.lowercase(),
    public val optionalCredentials: Set<CredentialField> = emptySet(),
    downloadOnly: Set<CredentialField> = emptySet(),
    apiSearchPath: String? = null,
    private val apiOnlyIds: Set<SearchParam> = emptySet(),
    public val minimumQueryLength: Int = 1,
    private val movieCategories: Set<Category>? = null,
    private val movieSearch: Set<SearchParam> = capabilities.searchParams.intersect(movieIds),
    private val showSearch: Set<SearchParam> = capabilities.searchParams.intersect(showIds),
    private val episodeSearch: Set<SearchParam> = showSearch,
    private val dailySearch: Set<SearchParam> = episodeSearch,
    private val localCategories: Set<Category> = emptySet(),
    private val serverCategories: Set<Category> = if (CATEGORY in capabilities.searchParams) {
        categories.keys
    } else {
        emptySet()
    },
    private val localLatest: Set<Category> = localCategories,
    contentCategories: Set<Category> = capabilities.categories,
    private val factory: ProviderDefinition.(HttpClient, Boolean, ProviderConfig) -> TorrentProvider,
) {
    /** Stable ID of this specific route. */
    public val id: String = name.lowercase()

    /** Descriptive content only. ALL alone means general or unknown coverage. */
    public val contentCategories: Set<Category> =
        when {
            contentCategories.isEmpty() -> setOf(Category.ALL)
            contentCategories.size > 1 && Category.ALL in contentCategories -> contentCategories - Category.ALL
            else -> contentCategories
        }

    public val authenticationOptions: List<ProviderAuthentication> =
        (listOf(requiredCredentials) + alternativeCredentials).map { fields ->
            ProviderAuthentication(
                fields,
                if (downloadOnly.isEmpty()) fields else fields - downloadOnly,
                if (access == ProviderAccess.PUBLIC && fields.isNotEmpty()) ProviderAccess.SEMI_PRIVATE else access,
                if (API_KEY in fields && apiSearchPath != null) apiSearchPath else searchPath,
            )
        }

    /** Prefer an existing token or session over a password login. */
    public fun authenticationFor(config: ProviderConfig, searchOnly: Boolean = false): ProviderAuthentication? =
        authenticationOptions.asSequence().filter { it.accepts(config, searchOnly) }.maxByOrNull {
            when {
                API_KEY in it.credentials -> 3
                COOKIES in it.credentials -> 2
                it.credentials.isNotEmpty() -> 1
                else -> 0
            }
        }

    public fun categoryFiltering(category: Category, latest: Boolean = false): CategoryFiltering = when (category) {
        !in (if (latest) capabilities.latestCategories else capabilities.categories) -> CategoryFiltering.UNSUPPORTED
        Category.ALL -> CategoryFiltering.NONE
        in (if (latest) localLatest else localCategories) -> CategoryFiltering.LOCAL
        in serverCategories -> CategoryFiltering.SERVER
        else -> CategoryFiltering.NONE
    }

    /** IDs accepted without a title for this kind of search. */
    public fun supportedIds(mode: SearchMode): Set<SearchParam> = when (mode) {
        SearchMode.MOVIE -> movieSearch
        SearchMode.SHOW -> showSearch
        SearchMode.EPISODE -> episodeSearch
        SearchMode.DAILY -> dailySearch
    }

    /** Checks query eligibility independently of account configuration. */
    public fun canSearch(query: TorrentQuery): Boolean = canSearchWithIds(query, emptySet())

    /** Checks query eligibility with the selected sign-in method. */
    public fun canSearch(query: TorrentQuery, config: ProviderConfig): Boolean {
        val auth = authenticationFor(config, searchOnly = true) ?: return false
        return canSearchWithIds(query, if (API_KEY in auth.searchCredentials) emptySet() else apiOnlyIds)
    }

    private fun canSearchWithIds(query: TorrentQuery, excluded: Set<SearchParam>): Boolean {
        if (query.page < 1 || (query.page > 1 && !capabilities.hasSearchPages)) return false
        val category = query.category
        if (category != null && category !in capabilities.categories) return false
        val params = capabilities.searchParams
        if (query.season != null && SEASON !in params) return false
        if (query.airDate != null && AIR_DATE !in params) return false
        if (QUERY in params && !query.content.isNullOrBlank()) {
            if (minimumQueryLength == 1 || (query.searchText()?.length ?: 0) >= minimumQueryLength) return true
        }
        val mode = idSearchMode(query) ?: return false
        val ids = if (excluded.isEmpty()) supportedIds(mode) else supportedIds(mode) - excluded
        return (IMDB_ID in ids && normalizeImdbId(query.imdbId) != null) ||
            (TMDB_ID in ids && (query.tmdbId ?: 0) > 0) ||
            (TVDB_ID in ids && (query.tvdbId ?: 0) > 0) ||
            (DOUBAN_ID in ids && (query.doubanId ?: 0) > 0)
    }

    internal fun idSearchMode(query: TorrentQuery): SearchMode? {
        val category = query.category
        return when {
            query.airDate != null -> SearchMode.DAILY

            query.season != null -> SearchMode.EPISODE

            category == Category.TV || category == Category.ANIME || category == Category.DOCUMENTARIES ||
                (query.tvdbId ?: 0) > 0 -> SearchMode.SHOW

            QUERY !in capabilities.searchParams && Category.TV in categories -> SearchMode.SHOW

            movieCategories != null && category != null && category !in movieCategories -> null

            else -> SearchMode.MOVIE
        }
    }

    init {
        require(name.isNotBlank() && displayName.isNotBlank() && serviceId.isNotBlank())
        require(minimumQueryLength > 0)
        require(resultsPerPage > 0)
        require(isSample || addresses.isNotEmpty())
    }

    public fun create(
        httpClient: HttpClient,
        config: ProviderConfig = ProviderConfig(),
        enabled: Boolean = true,
    ): TorrentProvider = factory(httpClient, enabled, config)
}
