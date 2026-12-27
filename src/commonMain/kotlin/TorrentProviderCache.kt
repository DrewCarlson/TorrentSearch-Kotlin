package torrentsearch

import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

/**
 * A [TorrentProviderCache] enables saving and restoring search results.
 */
public interface TorrentProviderCache {

    /**
     * Save the [token] for [provider].
     */
    @Deprecated("No provider uses tokens, this is never called")
    public fun saveToken(provider: TorrentProvider, token: String) {
    }

    /**
     * Load the cached token or null for the [provider].
     */
    @Deprecated("No provider uses tokens, this is never called")
    public fun loadToken(provider: TorrentProvider): String? = null

    /**
     * Save the [results] from the [provider] and [query].
     */
    public fun saveResults(
        provider: TorrentProvider,
        query: TorrentQuery,
        results: List<TorrentDescription>,
    )

    /**
     * Load the cached results with the [provider] and [query].
     */
    public fun loadResults(
        provider: TorrentProvider,
        query: TorrentQuery,
    ): List<TorrentDescription>?
}
