package torrentsearch.internal

import torrentsearch.models.ProviderResult

internal fun pageOffset(page: Int, size: Int): Long = (page - 1L) * size

/** Count source rows before local filtering or expanding groups. */
internal fun hasNextPage(
    page: Int,
    size: Int,
    count: Int,
    total: Int? = null,
    lastPage: Int? = null,
    nextLink: Boolean? = null,
): Boolean = when {
    count <= 0 || size <= 0 || page == Int.MAX_VALUE -> false
    lastPage != null -> page < lastPage
    nextLink != null -> nextLink
    total != null -> page.toLong() * size < total
    else -> count >= size
}

/** A short final slice belongs to the same fixed-size server page. */
internal class PageWindow(private val page: Int, private val limit: Int, serverSize: Int) {
    private val slices = 1 + (serverSize - 1) / limit
    val serverPage = 1 + (page - 1) / slices
    val start = (page - 1) % slices * limit

    fun slice(result: ProviderResult.Success): ProviderResult.Success {
        val items = result.torrents
        val from = minOf(start, items.size)
        val end = from + minOf(limit, items.size - from)
        return ProviderResult.Success(
            result.providerName,
            items.subList(from, end),
            page = page,
            pageSize = limit,
            totalTorrents = result.totalTorrents,
            requiresResolution = result.requiresResolution,
            hasMoreResults = page < Int.MAX_VALUE && (end < items.size || result.hasMoreResults),
        )
    }
}
