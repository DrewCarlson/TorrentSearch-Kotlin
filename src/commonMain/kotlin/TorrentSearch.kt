package torrentsearch

import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ReleaseReference
import torrentsearch.models.ResolveResult
import torrentsearch.models.ResolveResultSet
import torrentsearch.models.SearchResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

internal const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

/**
 *
 * @param httpClient The [HttpClient] to use for [TorrentProvider] search requests.
 * A supplied client and custom providers remain owned by the caller.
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
    httpClient: HttpClient? = null,
    enableDefaultProviders: Boolean = true,
    providers: List<TorrentProvider> = emptyList(),
    private val providerCache: TorrentProviderCache? = null,
    private val userAgent: String = USER_AGENT,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
    providerConfigs: Map<String, ProviderConfig> = emptyMap(),
) : AutoCloseable {
    private val requests = Semaphore(8)
    private val ownsClient = httpClient == null
    private val http = httpClient ?: HttpClient { followRedirects = false }
    private val scope = CoroutineScope(http.coroutineContext + SupervisorJob())
    private val onClientClose = http.coroutineContext.job.invokeOnCompletion { scope.cancel() }
    private val custom = providers.associateBy { it.name.lowercase() }

    private val configs = providerConfigs.mapKeys { BuiltInProviders.find(it.key)?.id ?: it.key.lowercase() }
    private val instances = MutableStateFlow<Map<String, TorrentProvider>?>(
        buildMap {
            if (enableDefaultProviders) {
                for (site in BuiltInProviders.definitions) {
                    if (site.enabledByDefault && site.id !in custom) put(site.id, create(site, true))
                }
            }
            putAll(custom)
        },
    )

    private fun create(site: ProviderDefinition, enabled: Boolean) =
        site.create(http, configs[site.id].withUserAgent(userAgent), enabled)

    private fun active() = checkNotNull(instances.value) { "TorrentSearch is closed" }

    /** Get a shared instance by route ID or alias without enabling it for searches. */
    public fun provider(name: String): TorrentProvider? {
        active()[name.lowercase()]?.let { return it }
        val site = BuiltInProviders.find(name) ?: return null
        return initialize(listOf(site))[site.id]
    }

    private fun initialize(sites: List<ProviderDefinition>): Map<String, TorrentProvider> {
        while (true) {
            val current = active()
            val missing = sites.filterNot { it.id in current }
            if (missing.isEmpty()) return current
            val added = missing.associate { it.id to create(it, false) }
            val updated = current + added
            if (instances.compareAndSet(current, updated)) return updated
            added.values.forEach(TorrentProvider::close)
        }
    }

    /**
     * Search all enabled providers with the [TorrentQuery].
     */
    public fun search(buildQuery: TorrentQuery.() -> Unit): SearchResult {
        // The copy checks the values, and the caller can't change it anymore.
        val query = TorrentQuery().apply(buildQuery).copy()
        val category = query.category
        val selectedProviders = active().values.filter { provider ->
            provider.isEnabled && (category == null || category == Category.ALL || category in provider.categories)
        }
        return SearchResult(
            parentScope = scope,
            providers = selectedProviders,
            providerCache = providerCache,
            query = query,
            permits = requests,
            dispatcher = dispatcher,
        )
    }

    /** Refresh a saved release with the configured provider for its route. */
    public suspend fun resolve(reference: ReleaseReference): ResolveResult {
        val site = provider(reference.providerId) ?: return ResolveResult.Error.ProviderError(
            reference.providerId,
            emptyList(),
            ProviderResult.Error.InvalidQueryError(reference.providerId, "Unknown provider"),
        )
        return requests.withPermit { site.resolve(reference) }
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
        active()
        val torrentsByProvider = torrents.groupBy { it.provider.lowercase() }
        val results = torrentsByProvider.mapNotNull { entry ->
            val providerName = entry.key
            val torrentsList = entry.value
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
    public fun enabledProviders(): List<TorrentProvider> = active().values.filter(TorrentProvider::isEnabled)

    /**
     * Returns a list of available [TorrentProvider] instances.
     */
    public fun providers(): List<TorrentProvider> = initialize(BuiltInProviders.definitions).values.toList()

    /**
     * Enable the provider [name] with the included credentials and [cookies].
     */
    public fun enableProvider(
        name: String,
        username: String? = null,
        password: String? = null,
        cookies: List<String> = emptyList(),
    ) {
        provider(name)?.enable(username, password, cookies)
    }

    /**
     * Enable the provider [name] with the provided API key.
     */
    public fun enableProvider(name: String, apiKey: String?) {
        provider(name)?.enable(apiKey = apiKey)
    }

    /**
     * Disable the provider [name], future queries will not be handled by this provider.
     */
    public fun disableProvider(name: String) {
        provider(name)?.disable()
    }

    /**
     * Release the [http] client and prevent future use of this instance.
     */
    override fun close() {
        val current = instances.getAndUpdate { null } ?: return
        onClientClose.dispose()
        scope.cancel()
        current.forEachEntry { id, provider ->
            if (id !in custom) provider.close()
        }
        if (ownsClient) http.close()
    }

    public fun dispose(): Unit = close()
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
