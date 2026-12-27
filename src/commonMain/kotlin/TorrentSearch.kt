package torrentsearch

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import torrentsearch.models.*

internal const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

private val DEFAULT_PROVIDERS = setOf("PirateBay", "yts", "eztv", "1337x")

/**
 *
 * @param httpClient The [HttpClient] to use for [TorrentProvider] search requests.
 * NOTE: If providing a [HttpClient] used elsewhere in your app,
 * do not call [dispose] as this will close your [HttpClient]
 * @param enableDefaultProviders When false, the built-in default providers will be disabled.
 * They can be enabled later with [enableProvider].
 * @param providers An optional list of custom [TorrentProvider] implementations. One with the
 * name of a built-in provider replaces it.
 * @param providerCache An optional [TorrentProviderCache] for caching.
 * @param userAgent An optional User Agent string to use for all requests of the built-in providers.
 * @param dispatcher The coroutine dispatcher to process results on, default [Dispatchers.Default].
 * @param providerConfigs Addresses, keys and other settings of built-in providers by their name.
 */
public class TorrentSearch public constructor(
    httpClient: HttpClient = HttpClient(),
    enableDefaultProviders: Boolean = true,
    providers: List<TorrentProvider> = emptyList(),
    private val providerCache: TorrentProviderCache? = null,
    userAgent: String = USER_AGENT,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    providerConfigs: Map<String, ProviderConfig> = emptyMap(),
) {
    private val disposed = MutableStateFlow(false)
    private val http = httpClient.config {
        install(HttpCookies) {
            storage = AcceptAllCookiesStorage()
        }
    }

    private val providersMap = BuiltInProviders.names.map { name ->
        val config = providerConfigs.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        BuiltInProviders.create(
            name = name,
            httpClient = http,
            config = config.withUserAgent(userAgent),
            enabled = enableDefaultProviders && name in DEFAULT_PROVIDERS,
        )
    }.plus(providers).associateBy { it.name }

    private val providers = providersMap.values.toList()

    /**
     * Search all enabled providers with the [TorrentQuery].
     */
    public fun search(buildQuery: TorrentQuery.() -> Unit): SearchResult {
        checkIsNotDisposed()
        // The copy checks the values, and the caller can't change it anymore.
        val query = TorrentQuery().apply(buildQuery).copy()
        val selectedProviders = providers.filter { provider ->
            provider.isEnabled && (
                query.category == null ||
                    query.category == Category.ALL ||
                    provider.categories.containsKey(query.category)
                )
        }
        return SearchResult(
            parentScope = http,
            providers = selectedProviders,
            providerCache = providerCache,
            query = query,
            previousResults = null,
            dispatcher = dispatcher,
        )
    }

    /**
     * Resolve missing details such as the torrent hash/magnetUrl for
     * [TorrentDescription]s which require an additional request to obtain.
     *
     * This is typically required for some HTML scraping based providers which
     * do not provide full details in the initial search results.
     *
     * @see TorrentDescription.isResolved to determine if a torrent needs additional resolution.
     */
    public suspend fun resolve(torrents: List<TorrentDescription>): ResolveResultSet {
        val torrentsByProvider = torrents.groupBy { it.provider }
        val results = torrentsByProvider.mapNotNull { (providerName, torrentsList) ->
            try {
                providersMap[providerName]?.resolve(torrentsList)
            } catch (e: Throwable) {
                currentCoroutineContext().ensureActive()
                ResolveResult.Error.UnknownError(
                    providerName = providerName,
                    message = e.message,
                    exception = e,
                    torrents = torrentsList.filter(TorrentDescription::isResolved),
                )
            }
        }
        return ResolveResultSet(results)
    }

    /**
     * Returns a list of enabled providers.
     */
    public fun enabledProviders(): List<TorrentProvider> {
        checkIsNotDisposed()
        return providers.filter(TorrentProvider::isEnabled).toList()
    }

    /**
     * Returns a list of available [TorrentProvider] instances.
     */
    public fun providers(): List<TorrentProvider> {
        checkIsNotDisposed()
        return providers.toList()
    }

    /**
     * Enable the provider [name] with the included credentials and [cookies].
     */
    public fun enableProvider(
        name: String,
        username: String? = null,
        password: String? = null,
        cookies: List<String> = emptyList(),
    ) {
        checkIsNotDisposed()
        providers.singleOrNull { it.name.equals(name, ignoreCase = true) }
            ?.enable(username, password, cookies)
    }


    /**
     * Enable the provider [name] with the provided API key.
     */
    public fun enableProvider(name: String, apiKey: String?) {
        checkIsNotDisposed()
        providers.singleOrNull { it.name.equals(name, ignoreCase = true) }?.enable(apiKey = apiKey)
    }

    /**
     * Disable the provider [name], future queries will not be handled by this provider.
     */
    public fun disableProvider(name: String) {
        checkIsNotDisposed()
        providers.singleOrNull { it.name.equals(name, ignoreCase = true) }?.disable()
    }

    /**
     * Release the [http] client and prevent future use of this instance.
     */
    public fun dispose() {
        disposed.value = true
        http.close()
    }

    private fun checkIsNotDisposed() {
        check(!disposed.value) { "TorrentSearch instance is disposed and cannot be reused." }
    }
}

private fun ProviderConfig?.withUserAgent(default: String): ProviderConfig {
    val config = this ?: ProviderConfig()
    return ProviderConfig(
        baseUrl = config.baseUrl,
        apiKey = config.apiKey,
        cookies = config.cookies,
        userAgent = config.userAgent ?: default,
        timeout = config.timeout,
        challengeSolver = config.challengeSolver,
    )
}
