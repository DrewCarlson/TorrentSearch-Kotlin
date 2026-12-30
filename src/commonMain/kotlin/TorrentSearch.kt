package torrentsearch

import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import torrentsearch.models.*

internal const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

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
    private val requests = Semaphore(8)
    private val disposed = MutableStateFlow(false)
    private val http = httpClient.config { }

    private val providersMap = buildMap<String, Lazy<TorrentProvider>> {
        val custom = providers.associateBy { it.name.lowercase() }
        val configs = providerConfigs.mapKeys { BuiltInProviders.find(it.key)?.id ?: it.key.lowercase() }
        for (site in BuiltInProviders.definitions) {
            if (site.id in custom) continue
            val enabled = enableDefaultProviders && site.enabledByDefault
            fun create() = site.create(http, configs[site.id].withUserAgent(userAgent), enabled)
            put(site.id, if (enabled) lazyOf(create()) else lazy { create() })
        }
        for ((id, provider) in custom) put(id, lazyOf(provider))
    }

    private fun provider(name: String): TorrentProvider? =
        (providersMap[name.lowercase()] ?: BuiltInProviders.find(name)?.let { providersMap[it.id] })?.value

    private fun enabled(): List<TorrentProvider> = providersMap.values.mapNotNull {
        if (it.isInitialized()) it.value.takeIf(TorrentProvider::isEnabled) else null
    }

    /**
     * Search all enabled providers with the [TorrentQuery].
     */
    public fun search(buildQuery: TorrentQuery.() -> Unit): SearchResult {
        checkIsNotDisposed()
        // The copy checks the values, and the caller can't change it anymore.
        val query = TorrentQuery().apply(buildQuery).copy()
        val selectedProviders = enabled().filter { provider ->
            query.category == null || query.category == Category.ALL || provider.categories.containsKey(query.category)
        }
        return SearchResult(
            parentScope = http,
            providers = selectedProviders,
            providerCache = providerCache,
            query = query,
            permits = requests,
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
        checkIsNotDisposed()
        val torrentsByProvider = torrents.groupBy { it.provider.lowercase() }
        val results = torrentsByProvider.mapNotNull { (providerName, torrentsList) ->
            try {
                provider(providerName)?.let { requests.withPermit { it.resolve(torrentsList) } }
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
        return enabled()
    }

    /**
     * Returns a list of available [TorrentProvider] instances.
     */
    public fun providers(): List<TorrentProvider> {
        checkIsNotDisposed()
        return providersMap.values.map { it.value }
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
        provider(name)
            ?.enable(username, password, cookies)
    }


    /**
     * Enable the provider [name] with the provided API key.
     */
    public fun enableProvider(name: String, apiKey: String?) {
        checkIsNotDisposed()
        provider(name)?.enable(apiKey = apiKey)
    }

    /**
     * Disable the provider [name], future queries will not be handled by this provider.
     */
    public fun disableProvider(name: String) {
        checkIsNotDisposed()
        provider(name)?.disable()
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
        credentials = config.credentials,
        allowTrackerThanks = config.allowTrackerThanks,
        trackerThanksComment = config.trackerThanksComment,
        baseUrl = config.baseUrl,
        apiKey = config.apiKey,
        cookies = config.cookies,
        userAgent = config.userAgent ?: default,
        timeout = config.timeout,
        challengeSolver = config.challengeSolver,
    )
}
