package torrentsearch

import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery

/** Cache anonymous public pages by provider name, base URL and complete query. */
public interface TorrentProviderCache {
    public suspend fun load(provider: TorrentProvider, query: TorrentQuery): ProviderResult.Success?

    public suspend fun save(provider: TorrentProvider, query: TorrentQuery, result: ProviderResult.Success)
}
