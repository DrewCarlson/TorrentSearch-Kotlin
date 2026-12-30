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
        addAll(pairedNexusSites)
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

    private val byService by lazy { definitions.groupBy { it.serviceId } }

    public fun routesFor(serviceId: String): List<ProviderDefinition> = byService[serviceId.lowercase()].orEmpty()

    private class HostRoutes {
        val current = mutableListOf<ProviderDefinition>()
        val legacy = mutableListOf<ProviderDefinition>()

        fun matches(protocol: Protocol?, includeLegacy: Boolean): List<ProviderDefinition> = buildList {
            for (site in current) if (protocol == null || site.protocol == protocol) add(site)
            if (includeLegacy || isEmpty()) {
                for (site in legacy) if (protocol == null || site.protocol == protocol) add(site)
            }
        }
    }

    private val byHost by lazy {
        buildMap<String, HostRoutes> {
            for (site in definitions) {
                val hosts = site.addresses.mapTo(mutableSetOf()) { Url(it).host.hostKey() }
                for (host in hosts) getOrPut(host, ::HostRoutes).current.add(site)
                for (host in site.legacyHosts) {
                    val key = host.hostKey()
                    if (hosts.add(key)) getOrPut(key, ::HostRoutes).legacy.add(site)
                }
            }
        }
    }

    private fun String.hostKey() = lowercase().trimEnd('.')

    /** Exact matches only, with current addresses before legacy names. */
    public fun candidatesByHost(host: String, protocol: Protocol? = null): List<ProviderDefinition> =
        byHost[host.hostKey()]?.matches(protocol, includeLegacy = true).orEmpty()

    /** Matches an exact known host. Ambiguous hosts have no match. */
    public fun findByHost(host: String): ProviderDefinition? = candidatesByHost(host).singleOrNull()

    public fun findByHost(host: String, protocol: Protocol): ProviderDefinition? =
        candidatesByHost(host, protocol).singleOrNull()

    /** An explicit ID must match the host. Otherwise prefer current addresses and reject ties. */
    public fun resolveByHost(
        host: String,
        protocol: Protocol? = null,
        providerId: String? = null,
        download: DownloadType? = null,
        config: ProviderConfig? = null,
        searchPath: String? = null,
    ): ProviderDefinition? {
        val routes = byHost[host.hostKey()] ?: return null
        val requested = providerId?.let { find(it) ?: return null }
        val matches = routes.matches(protocol, includeLegacy = requested != null)
        var result: ProviderDefinition? = null
        val requireAccount = matches.size > 1 && requested == null && config != null &&
            (!config.apiKey.isNullOrBlank() || config.cookies.isNotEmpty() ||
                !config.credentials.username.isNullOrBlank() || !config.credentials.password.isNullOrEmpty() ||
                !config.credentials.passkey.isNullOrBlank())
        for (site in matches) {
            if (requested != null && site !== requested) continue
            if (download != null && download !in site.downloads) continue
            if (config == null) {
                if (searchPath != null && site.authenticationOptions.none { it.searchPath == searchPath }) continue
            } else {
                val option = site.authenticationFor(config) ?: continue
                if (requireAccount && option.credentials.isEmpty()) continue
                if (searchPath != null && option.searchPath != searchPath) continue
            }
            if (result != null) return null
            result = site
        }
        return result
    }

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
