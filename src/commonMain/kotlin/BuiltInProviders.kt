package torrentsearch

import io.ktor.client.HttpClient
import io.ktor.http.Url
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.providers.*

public object BuiltInProviders {
    public val definitions: List<ProviderDefinition> = buildList {
        add(PirateBaySite.definition)
        add(YtsSite.definition)
        add(EztvSite.definition)
        add(X1337Site.definition)
        add(NyaaSite.definition)
        add(LibreSite.definition)
        addAll(newznabSites)
        addAll(torznabSites)
        addAll(unit3dSites)
        addAll(nexusJsonSites)
        addAll(xbttSites)
        addAll(nexusHtmlSites)
        addAll(nexusFormSites)
        addAll(luminanceSites)
        addAll(tsueSites)
        addAll(gazelleSites)
        addAll(avistaZSites)
        addAll(speedAppSites)
        addAll(thxSites)
        addAll(rarTrackerSites)
        addAll(torrentPierSites)
        addAll(forumSites)
        addAll(phpBBSites)
        addAll(tsSpecialSites)
        addAll(xbtitSites)
        addAll(tbDevSites)
        addAll(u232Sites)
        addAll(netVisionSites)
        addAll(xwtSites)
        addAll(threeXtSites)
        addAll(torrentTraderSites)
        addAll(gazelleHtmlSites)
        addAll(unit3dHtmlSites)
        addAll(blogSites)
        addAll(webSites)
        addAll(discoverySites)
        addAll(memberApiSites)
        addAll(memberBrowseSites)
        addAll(memberWebSites)
        addAll(customApiSites)
        addAll(customWebSites)
    }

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
        buildMap<String, MutableList<ProviderDefinition>> {
            for (site in definitions) {
                for (host in site.addresses.map { Url(it).host } + site.legacyHosts) {
                    val sites = getOrPut(host.hostKey()) { mutableListOf() }
                    if (site !in sites) sites.add(site)
                }
            }
        }
    }

    private fun String.hostKey() = lowercase().trimEnd('.')

    /** Matches an exact known host. Ambiguous hosts have no match. */
    public fun findByHost(host: String): ProviderDefinition? = byHost[host.hostKey()]?.singleOrNull()

    public fun findByHost(host: String, protocol: Protocol): ProviderDefinition? =
        byHost[host.hostKey()]?.singleOrNull { it.protocol == protocol }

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
