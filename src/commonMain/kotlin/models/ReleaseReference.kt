package torrentsearch.models

import kotlinx.serialization.Serializable
import torrentsearch.TorrentProvider
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.normalizeInfoHash

/** A bookmark for a search or latest listing. Store the account identifier separately. */
@Serializable
public class ReleaseReference internal constructor(
    public val providerId: String,
    public val protocol: Protocol,
    public val title: String,
    public val id: String?,
    private val hash: String?,
    private val size: Long?,
    private val query: TorrentQuery,
    private val latest: Boolean,
    public val variantId: String? = null,
) {
    /** Pin one of the files returned by [TorrentProvider.resolve] across refreshes. */
    public fun selectVariant(variant: TorrentDescription): ReleaseReference {
        require(variant.provider.lowercase() == providerId && variant.protocol == protocol && variant.isResolved)
        val key = requireNotNull(variant.stableId()) { "Variant has no stable ID" }
        return ReleaseReference(providerId, protocol, title, id, hash, size, query, latest, key)
    }

    internal suspend fun resolveWith(provider: TorrentProvider): ResolveResult {
        fun failure(error: ProviderResult.Error) = ResolveResult.Error.ProviderError(provider.name, emptyList(), error)
        fun invalid(message: String) = failure(ProviderResult.Error.InvalidQueryError(provider.name, message))

        if (providerId != provider.name.lowercase() || protocol != provider.protocol) return invalid("Wrong provider")
        val direct = (provider as? ReleaseRestorer)?.restore(this)
        val item = direct ?: run {
            val page = if (latest) {
                provider.latest(query.category ?: Category.ALL, query.page)
            } else {
                provider.search(query.copy().apply { skipCache = true })
            }
            when (page) {
                is ProviderResult.Error -> return failure(page)

                is ProviderResult.Success -> page.torrents.singleOrNull(::matches)
                    ?: return ResolveResult.Error.Unavailable(provider.name, "Release is missing or ambiguous")
            }
        }
        val result = if (item.isResolved) {
            ResolveResult.Success(provider.name, listOf(item))
        } else {
            provider.resolve(listOf(item))
        }
        if (variantId == null || result is ResolveResult.Error) return result
        val file = result.torrents.singleOrNull { it.id == variantId }
            ?: return ResolveResult.Error.Unavailable(provider.name, "Variant is missing or ambiguous")
        return ResolveResult.Success(provider.name, listOf(file))
    }

    private fun matches(item: TorrentDescription): Boolean =
        item.provider.lowercase() == providerId && item.protocol == protocol &&
            (id == null || item.id == id) && (hash == null || item.infoHash() == hash) &&
            (hash != null || (item.title == title && (size == null || item.size == size)))

    override fun toString(): String = "ReleaseReference(providerId=$providerId, protocol=$protocol)"
}

internal interface ReleaseRestorer {
    fun restore(reference: ReleaseReference): TorrentDescription?
}

/** Capture the actual page and filters that produced this result. */
public fun TorrentDescription.reference(query: TorrentQuery): ReleaseReference =
    ReleaseReference(provider.lowercase(), protocol, title, stableId(), infoHash(), size, query.copy(), false)

public fun TorrentDescription.latestReference(category: Category = Category.ALL, page: Int = 1): ReleaseReference =
    ReleaseReference(
        provider.lowercase(),
        protocol,
        title,
        stableId(),
        infoHash(),
        size,
        TorrentQuery(category = category, page = page),
        latest = true,
    )

private val releaseId = Regex("[a-zA-Z0-9_-]{1,128}")
private fun TorrentDescription.stableId(): String? = id?.takeIf(releaseId::matches)

internal fun TorrentDescription.infoHash(): String? =
    if (protocol == Protocol.TORRENT) hash?.let(::normalizeInfoHash) ?: magnetUrl?.let(::findInfoHash) else null
