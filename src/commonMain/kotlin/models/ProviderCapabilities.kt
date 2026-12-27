package torrentsearch.models

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * What a [torrentsearch.TorrentProvider] can do, known without asking its site.
 */
public class ProviderCapabilities(
    /**
     * The parts of a [TorrentQuery] that are used, either as a parameter of
     * the site or as a part of the searched text. Others are ignored.
     */
    public val searchParams: Set<SearchParam>,
    /** The categories that can be searched. */
    public val categories: Set<Category>,
    /** The categories that [torrentsearch.TorrentProvider.latest] accepts. */
    public val latestCategories: Set<Category> = emptySet(),
    /** False when a search has a single page only. */
    public val hasSearchPages: Boolean = true,
    /** False when the newest results have a single page only. */
    public val hasLatestPages: Boolean = latestCategories.isNotEmpty(),
    /**
     * True when results have no download link until they were passed to
     * [torrentsearch.TorrentProvider.resolve].
     */
    public val requiresResolution: Boolean = false,
    /** True when nothing works without [ProviderConfig.apiKey]. */
    public val requiresApiKey: Boolean = false,
    /**
     * The time to wait between two requests. Only kept by the provider itself
     * when a single call needs several requests, otherwise it's up to the caller.
     */
    public val minimumDelay: Duration = 2.seconds,
) {
    /** True when [torrentsearch.TorrentProvider.latest] is supported. */
    public val hasLatest: Boolean get() = latestCategories.isNotEmpty()
}
