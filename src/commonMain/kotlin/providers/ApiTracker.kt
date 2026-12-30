package torrentsearch.providers

import io.ktor.http.Url
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.models.Category
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.PASSKEY
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.SearchParam.AIR_DATE
import torrentsearch.models.SearchParam.CATEGORY
import torrentsearch.models.SearchParam.EPISODE
import torrentsearch.models.SearchParam.IMDB_ID
import torrentsearch.models.SearchParam.LIMIT
import torrentsearch.models.SearchParam.PAGE
import torrentsearch.models.SearchParam.QUERY
import torrentsearch.models.SearchParam.SEASON
import torrentsearch.models.SearchParam.TMDB_ID
import torrentsearch.models.SearchParam.TVDB_ID
import torrentsearch.models.SearchParam.YEAR
import torrentsearch.showIds
import kotlin.time.Duration.Companion.milliseconds

internal enum class ApiFormat(val path: String) {
    GAZELLE("/ajax.php"),
    AVISTAZ("/api/v1/jackett/torrents"),
    SPEED_APP("/api/torrent"),
}

internal enum class ApiAuth { SESSION, RAW, TOKEN, QUERY, HEADER, BEARER }

internal class ApiOptions(
    val format: ApiFormat = ApiFormat.GAZELLE,
    val auth: ApiAuth = ApiAuth.SESSION,
    val imdb: Boolean = false,
    val catalogueNumber: Boolean = false,
    val tmdb: Boolean = false,
    val anime: Boolean = false,
    val flat: Boolean = false,
    val offset: String = "Z",
    val delayMillis: Int = if (format == ApiFormat.AVISTAZ) 6100 else 2000,
    val categoryNames: Map<String, Int> = emptyMap(),
)

internal val animeFormats =
    listOf("TV", "TV_SHORT", "MOVIE", "SPECIAL", "OVA", "ONA", "MUSIC", "MANGA", "NOVEL", "ONE_SHOT")

internal fun apiTracker(
    name: String,
    displayName: String,
    addresses: List<String>,
    categories: Map<Category, List<Int>>,
    api: ApiOptions,
    options: TrackerOptions = TrackerOptions(),
    language: String = "en-US",
    aliases: Set<String> = emptySet(),
    legacyHosts: Set<String> = emptySet(),
): ProviderDefinition {
    val gazelle = api.format == ApiFormat.GAZELLE
    val speed = api.format == ApiFormat.SPEED_APP
    val credentials = when (api.auth) {
        ApiAuth.BEARER -> if (speed) accountFields else accountFields + PASSKEY
        ApiAuth.SESSION -> if (options.login == null) cookieFields else accountFields
        else -> setOf(API_KEY)
    }
    val params = buildMap {
        put(QUERY, if (gazelle) "searchstr" else "search")
        put(PAGE, "page")
        if (options.filter) {
            put(
                CATEGORY,
                when {
                    api.anime -> "format[]"
                    speed -> "categories[]"
                    gazelle -> "filter_cat"
                    else -> "type"
                },
            )
        }
        if (!gazelle || api.auth == ApiAuth.HEADER) put(LIMIT, if (speed) "itemsPerPage" else "limit")
        if (api.imdb) {
            put(
                IMDB_ID,
                when {
                    speed -> "imdbId"
                    api.catalogueNumber -> "cataloguenumber"
                    gazelle -> "searchstr"
                    else -> "imdb"
                },
            )
        }
        if (api.tmdb) put(TMDB_ID, if (api.auth == ApiAuth.HEADER) "searchstr" else "tmdb")
        if (api.format == ApiFormat.AVISTAZ) put(TVDB_ID, "tvdb")
        if (speed) {
            put(SEASON, "season")
            put(EPISODE, "episode")
        }
    }
    val mapping = buildMap {
        put(Category.ALL, "")
        categories.forEach { entry ->
            put(entry.key, entry.value.joinToString(",") { if (api.anime) animeFormats[it] else it.toString() })
        }
    }
    return ProviderDefinition(
        name = name,
        displayName = displayName,
        addresses = addresses,
        aliases = aliases,
        legacyHosts = legacyHosts,
        languages = setOf(language),
        access = ProviderAccess.PRIVATE,
        downloads = setOf(DownloadType.TORRENT_FILE),
        searchPath = options.path ?: api.format.path,
        searchParams = params,
        categories = mapping,
        resultsPerPage = if (speed) 100 else 50,
        requiredCredentials = credentials,
        localCategories = if (gazelle && !options.filter) categories.keys else emptySet(),
        serverCategories = when {
            !options.filter -> emptySet()
            api.format == ApiFormat.AVISTAZ && !api.anime -> categories.filterValues { it.size == 1 }.keys
            else -> categories.keys
        },
        alternativeCredentials = when {
            api.auth == ApiAuth.BEARER -> listOf(setOf(API_KEY))
            options.login != null -> listOf(cookieFields)
            else -> emptyList()
        },
        capabilities = ProviderCapabilities(
            searchParams = params.keys + setOf(SEASON, EPISODE, AIR_DATE, YEAR),
            categories = mapping.keys,
            latestCategories = mapping.keys,
            requiresApiKey = API_KEY in credentials,
            minimumDelay = api.delayMillis.milliseconds,
        ),
        preferImdb = api.imdb,
        showSearch = if (api.catalogueNumber) emptySet() else params.keys.intersect(showIds),
        factory = { client, enabled, config ->
            if (gazelle) {
                GazelleProvider(this, enabled, config, options, categories, client, api)
            } else {
                TokenProvider(this, enabled, config, options, categories, client, api)
            }
        },
    )
}

internal fun Url.matchesFile(path: String, id: String?): Boolean =
    encodedPath == path && parameters["action"] == "download" && parameters["id"] == id && id != null
