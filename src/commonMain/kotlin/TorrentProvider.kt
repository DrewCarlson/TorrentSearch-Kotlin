package torrentsearch

import torrentsearch.models.Category
import torrentsearch.models.Download
import torrentsearch.models.DownloadRequest
import torrentsearch.models.MagnetDownload
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ReleaseReference
import torrentsearch.models.ResolveResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

/**
 * [TorrentProvider]s define how to communicate with a single torrent provider.
 */
public interface TorrentProvider : AutoCloseable {

    /** Release this session after its last operation. The caller owns the HTTP client. */
    override fun close() {}

    /** Only anonymous public searches are eligible for a shared results cache. */
    public val canCacheResults: Boolean get() = access == ProviderAccess.PUBLIC

    /** The Provider's name. */
    public val name: String

    /** Only explicitly public sites may generate magnets with public trackers. */
    public val access: ProviderAccess get() = ProviderAccess.UNKNOWN

    /** How results of this provider are downloaded. */
    public val protocol: Protocol get() = Protocol.TORRENT

    /** The Provider's base url in use. (ex. `https://provider.link`) */
    public val baseUrl: String

    /**
     * Addresses of this provider that are known to have worked, the default
     * first. Another one can be set with [ProviderConfig.baseUrl].
     */
    public val knownBaseUrls: List<String> get() = listOf(baseUrl).filter(String::isNotBlank)

    /** What this provider can do. */
    public val capabilities: ProviderCapabilities
        get() = ProviderCapabilities(searchParams.keys, categories.keys)

    /** The Provider's path to search data. */
    public val searchPath: String

    /** The Provider's available query parameters and names. */
    public val searchParams: Map<SearchParam, String>

    /** Maps a url safe string of provider categories to a [Category]. */
    public val categories: Map<Category, String>

    /** The result limit for search requests. */
    public val resultsPerPage: Int get() = 100

    /** True if the provider is enabled. */
    public val isEnabled: Boolean

    /**
     * Execute a search for the given [query] in [category], returning
     * [TorrentDescription]s for each of the Provider's entries.
     *
     * Problems are returned as a [ProviderResult.Error], not thrown. "Nothing
     * found" is a [ProviderResult.Success] without torrents, and only
     * returned when the provider really said so.
     */
    public suspend fun search(query: TorrentQuery): ProviderResult

    /**
     * Load the newest entries in [category], the latest one first.
     *
     * @see ProviderCapabilities.latestCategories for the supported categories.
     */
    public suspend fun latest(category: Category = Category.ALL, page: Int = 1): ProviderResult =
        ProviderResult.Error.InvalidQueryError(name, "$name has no list of the newest entries")

    /**
     * Resolve missing details such as the torrent hash/magnetUrl for
     * [TorrentDescription]s which require an additional request to obtain.
     *
     * This is typically required for some HTML scraping based providers which
     * do not provide full details in the initial search results.
     * [torrents] that are already resolved are returned unchanged.
     *
     * @see TorrentDescription.isResolved to determine if a torrent needs additional resolution.
     */
    public suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult =
        ResolveResult.Success(name, torrents)

    /** Refresh a saved release using this account, returning all variants unless one was selected. */
    public suspend fun resolve(reference: ReleaseReference): ResolveResult = reference.resolveWith(this)

    /** Select a magnet or prepare the authenticated file request for a resolved release. */
    public fun download(torrent: TorrentDescription): Download? {
        if (!torrent.provider.equals(name, true) || protocol != torrent.protocol) return null
        val link = torrent.preferredDownloadUrl(access) ?: return null
        return if (protocol == Protocol.TORRENT && link == torrent.magnetUrl) {
            MagnetDownload(link)
        } else {
            downloadRequest(torrent)
        }
    }

    /** Call after resolving a selected file. Magnets do not need HTTP. */
    public fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (!torrent.provider.equals(name, true)) return null
        val url = if (torrent.protocol == Protocol.USENET) torrent.nzbUrl else torrent.torrentUrl
        return url?.takeIf(String::isNotBlank)?.let { DownloadRequest(it) }
    }

    /**
     * Enable this provider using the provided authentication details.
     */
    public fun enable(username: String? = null, password: String? = null, cookies: List<String> = emptyList())

    /**
     * Enable this provider using the provided api key.
     */
    public fun enable(apiKey: String?)

    /**
     * Disable this provider, so it cannot be used until [enable] is called.
     */
    public fun disable()
}
