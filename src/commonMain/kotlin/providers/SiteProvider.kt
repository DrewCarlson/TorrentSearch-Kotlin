package torrentsearch.providers

import torrentsearch.ProviderDefinition
import torrentsearch.internal.forEachEntry
import torrentsearch.internal.httpPrefix
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription

internal abstract class SiteProvider(
    protected val definition: ProviderDefinition,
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

    protected suspend fun resolveDownloads(
        torrents: List<TorrentDescription>,
        resolveOne: suspend (TorrentDescription) -> Pair<TorrentDescription?, ProviderResult.Error?>,
    ): ResolveResult = resolveVariants(torrents) { item ->
        Downloads(resolveOne(item))
    }

    protected class Downloads(
        val items: List<TorrentDescription> = emptyList(),
        val error: ProviderResult.Error? = null,
    ) {
        constructor(result: Pair<TorrentDescription?, ProviderResult.Error?>) :
            this(listOfNotNull(result.first), result.second)
    }

    protected suspend fun resolveVariants(
        torrents: List<TorrentDescription>,
        resolveOne: suspend (TorrentDescription) -> Downloads,
    ): ResolveResult {
        val resolved = ArrayList<TorrentDescription>(torrents.size)
        val loaded = mutableMapOf<TorrentDescription, List<TorrentDescription>>()
        var problem: ProviderResult.Error? = null
        var stopped = false
        for (item in torrents) {
            if (!item.provider.equals(name, true)) {
                problem = problem ?: ProviderResult.Error.InvalidQueryError(name, "Wrong provider")
                continue
            }
            if (item.isResolved) {
                resolved.add(item)
                continue
            }
            val ready = loaded[item]
            if (ready != null) {
                resolved.addAll(ready)
                continue
            }
            if (stopped) continue
            val resolution = resolveOne(item)
            val result = resolution.items
            if (result.isNotEmpty() && result.all { it.isResolved }) {
                loaded[item] = result
                resolved.addAll(result)
            } else {
                problem = resolution.error ?: ProviderResult.Error.UnexpectedPage(name, "Missing download link")
                stopped = when (problem) {
                    is ProviderResult.Error.RequestError -> problem.httpStatusCode?.value != 404
                    is ProviderResult.Error.InvalidQueryError, is ProviderResult.Error.UnexpectedPage -> false
                    else -> true
                }
            }
        }
        return problem?.let { ResolveResult.Error.ProviderError(name, resolved, it) }
            ?: ResolveResult.Success(name, resolved)
    }

    protected fun privateFlag(value: String?): Boolean? =
        value?.let { it != "0" && !it.equals("false", ignoreCase = true) }

    protected fun pageSize(limit: Int): Int = if (limit < 0) resultsPerPage else limit.coerceIn(1, resultsPerPage)
}

/** An ID shared by several categories cannot identify one category. */
internal fun <T> Map<Category, List<T>>.uniqueCategories(): Map<T, Category?> = buildMap {
    this@uniqueCategories.forEachEntry { category, ids ->
        for (id in ids) put(id, if (containsKey(id)) null else category)
    }
}

/** Preserve HTTP-only sites and alternate addresses from the catalog. */
internal fun legacyHttp(host: String): String = httpPrefix + host
