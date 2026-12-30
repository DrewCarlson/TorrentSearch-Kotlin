package torrentsearch.models

import dev.drewhamilton.poko.Poko
import kotlinx.serialization.Serializable

/**
 * [TorrentQuery] contains all the required details to search for
 * a specific torrent across all enabled providers.
 */
@Poko
@Serializable
public class TorrentQuery internal constructor(
    /** The text query to run on each [torrentsearch.TorrentProvider]. */
    public var content: String? = null,
    /** The [Category] to filter torrent results for. */
    public var category: Category? = null,
    /** The imdb.com id to filter torrent results for. */
    public var imdbId: String? = null,
    /** The themoviedb.org id to filter torrent results for. */
    public var tmdbId: Int? = null,
    /** The thetvdb.com id to filter torrent results for. */
    public var tvdbId: Int? = null,
    /** When true, ignore cached results and do not cache results for this query. */
    public var skipCache: Boolean = false,
    /** The page to request from each provider, must greater than zero. */
    public var page: Int = 1,
    /**
     * The limit applied to each provider query, expect a higher
     * [TorrentDescription] count when more than one provider
     * is enabled.
     */
    public var limit: Int = -1,
    /** The season of a show, 0 for specials. */
    public var season: Int? = null,
    /** The episode of the [season]. Without it, everything of the season is searched. */
    public var episode: Int? = null,
    /** The day a daily show was aired instead of [season] and [episode], like `2026-12-27`. */
    public var airDate: String? = null,
    /** The year a movie was released. */
    public var year: Int? = null,
    /** The numeric movie.douban.com subject ID. */
    public var doubanId: Int? = null,
) {
    public constructor() : this(content = null)

    init {
        require(page > 0) { "Search query page must be greater than zero." }
        val date = airDate
        require(date == null || AIR_DATE.matches(date)) { "Air date must be formatted as yyyy-MM-dd." }
        require(episode == null || season != null) { "An episode requires a season." }
    }

    /**
     * The [content] followed by the episode, date or year in the way it's
     * usually written in titles, or null without any [content].
     *
     * This is what providers without separate parameters search for.
     */
    public fun searchText(): String? {
        val text = content?.trim()
        if (text.isNullOrEmpty()) return null
        return searchText(text)
    }

    internal fun searchText(text: String): String {
        val date = airDate
        val addition = when {
            date != null -> date.replace('-', ' ')
            season != null -> episodeText()
            year != null -> year.toString()
            else -> return text
        }
        return if (text.endsWith(addition, ignoreCase = true)) text else "$text $addition"
    }

    internal fun episodeText(): String = buildString {
        append('S').append(season.toString().padStart(2, '0'))
        episode?.let { append('E').append(it.toString().padStart(2, '0')) }
    }

    /** Checks the values, which can be changed until then. */
    internal fun copy(page: Int = this.page): TorrentQuery = TorrentQuery(
        content = content,
        category = category,
        imdbId = imdbId,
        tmdbId = tmdbId,
        tvdbId = tvdbId,
        skipCache = skipCache,
        page = page,
        limit = limit,
        season = season,
        episode = episode,
        airDate = airDate,
        year = year,
        doubanId = doubanId,
    )

    public companion object {
        private val AIR_DATE = Regex("""\d{4}-\d{2}-\d{2}""")
    }
}

/**
 * Creates a [TorrentQuery] for a single [torrentsearch.TorrentProvider].
 *
 * @throws IllegalArgumentException when the values don't fit together.
 */
public fun TorrentQuery(configure: TorrentQuery.() -> Unit): TorrentQuery = TorrentQuery().apply(configure).copy()
