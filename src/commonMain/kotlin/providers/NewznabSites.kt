package torrentsearch.providers

import torrentsearch.ProviderAccess
import torrentsearch.ProviderDefinition
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.Protocol

private val allGroups = (1..8).toSet()

internal val nzbGeek = newznab("nzbgeek", "NZBgeek", "https://api.nzbgeek.info", legacyHosts = setOf("nzbgeek.info"))

private fun newznab(
    name: String,
    displayName: String,
    address: String,
    groups: Set<Int> = allGroups,
    path: String = "/api",
    legacyHosts: Set<String> = emptySet(),
): ProviderDefinition {
    val categories = if (groups == allGroups) {
        standardCategories
    } else {
        buildMap {
            standardCategories.forEachEntry { category, values ->
                val ids = values.split(',').filter { it.toIntOrNull()?.div(1000) in groups }
                if (ids.isNotEmpty() || category == Category.ALL) put(category, ids.joinToString(","))
            }
        }
    }
    return znab(
        name, displayName, listOf(address), Protocol.USENET,
        path = path,
        categories = categories,
        access = ProviderAccess.PRIVATE,
        legacyHosts = legacyHosts,
        languages = setOf("en-US"),
    )
}

internal val newznabSites = listOf(
    newznab("abnzb", "abNZB", "https://abnzb.com", setOf(2, 3, 4, 5, 6, 7, 8)),
    newznab("althub", "altHUB", "https://api.althub.co.za", setOf(2, 3, 4, 5, 7)),
    znabDefinition(
        "animetosho-usenet", "AnimeTosho (Usenet)", listOf("https://feed.animetosho.net"), Protocol.USENET,
        path = "/api/newznab", serviceId = "animetosho",
        categories = mapOf(Category.ALL to "", Category.MOVIES to "2020", Category.ANIME to "5070"),
        access = ProviderAccess.PUBLIC,
        requiresApiKey = false,
        supportsShowImdb = false,
        languages = setOf("en-US"),
        legacyHosts = setOf("feed.animetosho.org"),
        options = ZnabOptions(key = KeyLocation.NONE, movieImdb = false, tvdb = false),
    ),
    newznab("dognzb", "DOGnzb", "https://api.dognzb.cr"),
    newznab("drunkenslug", "DrunkenSlug", "https://drunkenslug.com", setOf(1, 2, 3, 4, 5, 6, 7)),
    newznab("gingadaddy", "GingaDADDY", "https://www.gingadaddy.com"),
    newznab("miatrix", "Miatrix", "https://www.miatrix.com"),
    newznab("newz69", "Newz69", "https://newz69.keagaming.com"),
    newznab("ninjacentral", "NinjaCentral", "https://ninjacentral.co.za"),
    newznab("nzblife", "Nzb.life", "https://api.nzb.life"),
    newznab("nzbcat", "NZBCat", "https://nzb.cat", setOf(1, 2, 3, 4, 5, 6, 7)),
    newznab("nzbfinder", "NZBFinder", "https://nzbfinder.ws", setOf(2, 3, 5, 6, 7)),
    nzbGeek,
    newznab("nzbnoob", "NzbNoob", "https://www.nzbnoob.com", setOf(2, 3, 4, 5, 6, 7, 8)),
    newznab("nzbndx", "NZBNDX", "https://www.nzbndx.com"),
    newznab("nzbplanet", "NzbPlanet", "https://api.nzbplanet.net"),
    newznab("nzbstars", "NZBStars", "https://nzbstars.com", setOf(1, 2, 3, 4, 5, 6, 7)),
    newznab(
        "tabularasa",
        "Tabula Rasa",
        "https://www.tabula-rasa.pw",
        setOf(1, 2, 3, 4, 5, 6, 7),
        path = "/api/v1/api",
    ),
)
