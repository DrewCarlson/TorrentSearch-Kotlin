package torrentsearch

import io.ktor.client.HttpClient
import io.ktor.http.Url
import torrentsearch.models.ProviderConfig
import torrentsearch.providers.*

public object BuiltInProviders {
    public val definitions: List<ProviderDefinition> = listOf(
        PirateBaySite.definition,
        YtsSite.definition,
        EztvSite.definition,
        X1337Site.definition,
        NyaaSite.definition,
        LibreSite.definition,
        nzbGeek,
    )

    public val names: List<String> = definitions.map { it.name }

    private val byName = buildMap<String, ProviderDefinition> {
        for (definition in definitions) {
            for (key in definition.aliases + definition.name + definition.displayName) {
                val previous = put(key.lowercase(), definition)
                check(previous == null || previous === definition) { "Duplicate provider name: $key" }
            }
        }
    }

    private val byHost by lazy {
        buildMap<String, ProviderDefinition?> {
            for (site in definitions) {
                for (host in site.addresses.map { Url(it).host } + site.legacyHosts) {
                    val key = host.lowercase().trimEnd('.')
                    val previous = if (containsKey(key)) get(key) else site
                    put(key, if (previous === site) site else null)
                }
            }
        }
    }

    /** Matches an exact known host. Ambiguous hosts have no match. */
    public fun findByHost(host: String): ProviderDefinition? = byHost[host.lowercase().trimEnd('.')]

    public fun find(name: String): ProviderDefinition? = byName[name.lowercase()]

    /** The caller owns the client. No client plugins are required. */
    public fun create(
        name: String,
        httpClient: HttpClient,
        config: ProviderConfig = ProviderConfig(),
        enabled: Boolean = true,
    ): TorrentProvider = requireNotNull(find(name)) { "There is no built-in provider named $name" }
        .create(httpClient, config, enabled)
}
