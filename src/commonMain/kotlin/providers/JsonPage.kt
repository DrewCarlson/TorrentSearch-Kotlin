package torrentsearch.providers

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.int
import torrentsearch.internal.releases
import torrentsearch.internal.text
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentDescription

internal inline fun JsonArray.releasePage(
    name: String,
    page: Int,
    limit: Int,
    metadata: JsonObject?,
    links: JsonObject? = null,
    requiresResolution: Boolean = false,
    parse: (JsonObject) -> TorrentDescription?,
): ProviderResult.Success? {
    val results = releases(parse) ?: return null
    val size = metadata?.int("per_page")?.takeIf { it > 0 } ?: limit
    val total = metadata?.int("total")?.takeIf { it >= 0 }
    val next = when {
        links != null && "next" in links -> links.text("next") != null
        metadata != null && "next_page_url" in metadata -> metadata.text("next_page_url") != null
        else -> null
    }
    return ProviderResult.Success(
        name,
        results,
        page = page,
        pageSize = size,
        totalTorrents = total ?: results.size,
        requiresResolution = requiresResolution,
        hasMoreResults = hasNextPage(page, size, this.size, total, metadata?.int("last_page"), next),
    )
}
