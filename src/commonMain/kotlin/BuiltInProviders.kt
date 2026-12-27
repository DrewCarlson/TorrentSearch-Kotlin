package torrentsearch

import io.ktor.client.HttpClient
import torrentsearch.models.ProviderConfig
import torrentsearch.providers.*

/**
 * The providers that come with the library, for using a single one without
 * [TorrentSearch].
 *
 * ```kotlin
 * val provider = BuiltInProviders.create("nyaa", httpClient)
 * val result = provider.search(TorrentQuery { content = "big buck bunny" })
 * ```
 */
public object BuiltInProviders {

    private val constructors: Map<String, (HttpClient, Boolean, ProviderConfig) -> TorrentProvider> = mapOf(
        "PirateBay" to ::PirateBayProvider,
        "yts" to ::YtsProvider,
        "eztv" to ::EztvProvider,
        "1337x" to ::X1337Provider,
        "nyaa" to ::NyaaProvider,
        "libre" to { _, enabled, _ -> LibreProvider(enabled) },
        "nzbgeek" to ::NzbGeekProvider,
    )

    /** The [TorrentProvider.name]s of all built-in providers. */
    public val names: List<String> = constructors.keys.toList()

    /**
     * Create the provider [name], ignoring its case.
     *
     * No plugins are required in the [httpClient], and it's never closed. The
     * provider can be used at once, [TorrentProvider.isEnabled] only matters
     * within [TorrentSearch].
     *
     * @throws IllegalArgumentException when there is no such provider or the
     * [ProviderConfig.baseUrl] isn't an address.
     */
    public fun create(
        name: String,
        httpClient: HttpClient,
        config: ProviderConfig = ProviderConfig(),
        enabled: Boolean = true,
    ): TorrentProvider {
        val constructor = constructors.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        return requireNotNull(constructor) { "There is no built-in provider named $name" }
            .invoke(httpClient, enabled, config)
    }
}
