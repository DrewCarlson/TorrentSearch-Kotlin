package torrentsearch.providers

import torrentsearch.ProviderDefinition
import torrentsearch.models.ProviderConfig

internal abstract class SiteProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
) : BaseTorrentProvider(enabled, config) {
    final override val name = definition.name
    final override val access = definition.access
    final override val protocol = definition.protocol
    final override val knownBaseUrls = definition.addresses
    final override val capabilities = definition.capabilities
    final override val searchPath = definition.searchPath
    final override val searchParams = definition.searchParams
    final override val categories = definition.categories
    final override val resultsPerPage = definition.resultsPerPage

    protected fun privateFlag(value: String?): Boolean? =
        value?.let { it != "0" && !it.equals("false", ignoreCase = true) }

    protected fun pageSize(limit: Int): Int = if (limit < 0) resultsPerPage else limit.coerceIn(1, resultsPerPage)
}
