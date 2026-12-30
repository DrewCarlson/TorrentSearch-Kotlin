package torrentsearch

import io.ktor.client.HttpClient
import io.ktor.http.Url
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.providers.EztvSite
import torrentsearch.providers.LibreSite
import torrentsearch.providers.NyaaSite
import torrentsearch.providers.PirateBaySite
import torrentsearch.providers.X1337Site
import torrentsearch.providers.YtsSite
import torrentsearch.providers.avistaZSites
import torrentsearch.providers.blogSites
import torrentsearch.providers.customApiSites
import torrentsearch.providers.customWebSites
import torrentsearch.providers.discoverySites
import torrentsearch.providers.forumSites
import torrentsearch.providers.gazelleHtmlSites
import torrentsearch.providers.gazelleSites
import torrentsearch.providers.luminanceSites
import torrentsearch.providers.memberApiSites
import torrentsearch.providers.memberBrowseSites
import torrentsearch.providers.memberWebSites
import torrentsearch.providers.netVisionSites
import torrentsearch.providers.newznabSites
import torrentsearch.providers.nexusFormSites
import torrentsearch.providers.nexusHtmlSites
import torrentsearch.providers.pairedNexusSites
import torrentsearch.providers.phpBBSites
import torrentsearch.providers.rarTrackerSites
import torrentsearch.providers.speedAppSites
import torrentsearch.providers.tbDevSites
import torrentsearch.providers.threeXtSites
import torrentsearch.providers.thxSites
import torrentsearch.providers.torrentPierSites
import torrentsearch.providers.torrentTraderSites
import torrentsearch.providers.torznabSites
import torrentsearch.providers.tsSpecialSites
import torrentsearch.providers.tsueSites
import torrentsearch.providers.u232Sites
import torrentsearch.providers.unit3dHtmlSites
import torrentsearch.providers.unit3dSites
import torrentsearch.providers.webSites
import torrentsearch.providers.xbtitSites
import torrentsearch.providers.xbttSites
import torrentsearch.providers.xwtSites

public object BuiltInProviders {
    public val definitions: List<ProviderDefinition> = buildList {
        add(PirateBaySite.definition)
        add(YtsSite.definition)
        add(EztvSite.definition)
        add(X1337Site.definition)
        add(NyaaSite.definition)
        add(LibreSite.definition)
        val families = listOf(
            newznabSites,
            torznabSites,
            unit3dSites,
            pairedNexusSites,
            xbttSites,
            nexusHtmlSites,
            nexusFormSites,
            luminanceSites,
            tsueSites,
            gazelleSites,
            avistaZSites,
            speedAppSites,
            thxSites,
            rarTrackerSites,
            torrentPierSites,
            forumSites,
            phpBBSites,
            tsSpecialSites,
            xbtitSites,
            tbDevSites,
            u232Sites,
            netVisionSites,
            xwtSites,
            threeXtSites,
            torrentTraderSites,
            gazelleHtmlSites,
            unit3dHtmlSites,
            blogSites,
            webSites,
            discoverySites,
            memberApiSites,
            memberBrowseSites,
            memberWebSites,
            customApiSites,
            customWebSites,
        )
        families.forEach(::addAll)
    }

    public val names: List<String> = definitions.map { it.name }

    private val byName: Map<String, ProviderDefinition> = buildMap {
        for (definition in definitions) {
            fun register(key: String) {
                val previous = put(key.lowercase(), definition)
                check(previous == null || previous === definition) { "Duplicate provider name: $key" }
            }
            register(definition.name)
            register(definition.displayName)
            definition.aliases.forEach(::register)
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
        buildMap {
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

    private fun routesByHost(host: String): HostRoutes? {
        val key = host.hostKey()
        byHost[key]?.let { return it }
        if (key.startsWith("www.www.")) return null
        return byHost[if (key.startsWith("www.")) key.removePrefix("www.") else "www.$key"]
    }

    /** Exact spelling first, then a single www prefix added or removed. */
    public fun candidatesByHost(host: String, protocol: Protocol? = null): List<ProviderDefinition> =
        routesByHost(host)?.matches(protocol, includeLegacy = true).orEmpty()

    /** Matches a known host. Ambiguous hosts have no match. */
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
        val routes = routesByHost(host) ?: return null
        val requested = providerId?.let { find(it) ?: return null }
        val matches = routes.matches(protocol, includeLegacy = requested != null)
        var result: ProviderDefinition? = null
        val requireAccount = matches.size > 1 && requested == null && config != null &&
            (
                !config.apiKey.isNullOrBlank() || config.cookies.isNotEmpty() ||
                    !config.credentials.username.isNullOrBlank() || !config.credentials.password.isNullOrEmpty() ||
                    !config.credentials.passkey.isNullOrBlank()
                )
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
