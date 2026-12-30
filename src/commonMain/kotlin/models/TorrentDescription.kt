package torrentsearch.models

import dev.drewhamilton.poko.Poko
import kotlinx.serialization.Serializable
import torrentsearch.ProviderAccess
import kotlin.time.Instant

/**
 * Represents a result listed on a [torrentsearch.TorrentProvider], which is
 * downloaded with the [protocol]. Everything the provider doesn't tell is null.
 *
 * Own providers create it with a [Builder] or the function of the same name, so that
 * they still work with later versions that have more properties.
 */
@Poko
@Serializable
public class TorrentDescription internal constructor(
    /** The provider which returned the torrent. */
    public val provider: String,
    /** The Bittorrent magnet url to download the torrent. */
    public val magnetUrl: String? = null,
    /** The provider's name for this torrent, not always the actual torrent file name. */
    public val title: String,
    /** The size in bytes of the torrent contents. */
    public val size: Long? = null,
    /** The number of users seeding the torrent. */
    public val seeds: Int? = null,
    /** The number of users downloading the torrent, without [seeds]. */
    public val leechers: Int? = null,
    /** The themoviedb.org id for the content of the torrent. */
    public val themoviedbId: Int? = null,
    /** The thetvdb.com id for the content of the torrent. */
    public val tvdbId: Int? = null,
    /** The imdb.com id for the content of the torrent, like `tt1254207`. */
    public val imdbId: String? = null,
    /** The providers HTML info page for the torrent. */
    public val infoUrl: String? = null,
    /** The torrent's hash, always 40 lower case hexadecimal digits. */
    public val hash: String? = null,
    /** How the result is downloaded. */
    public val protocol: Protocol = Protocol.TORRENT,
    /** The provider's own id for this result. */
    public val id: String? = null,
    /** The address of the .torrent file. */
    public val torrentUrl: String? = null,
    /** The address of the .nzb file. It may contain the key of the user's account. */
    public val nzbUrl: String? = null,
    /** When it was uploaded, for [Protocol.USENET] when it was posted. */
    public val publishedAt: Instant? = null,
    /** The kind of content according to the provider. */
    public val category: Category? = null,
    /** The category as the provider names it, an id or a name. */
    public val providerCategory: String? = null,
    /** The number of files in the torrent contents. */
    public val fileCount: Int? = null,
    /** How often it was downloaded. */
    public val grabs: Int? = null,
    /** The name of the user who uploaded it. */
    public val uploader: String? = null,
    /** True when the provider marks the [uploader] as trustworthy. */
    public val isTrusted: Boolean? = null,
    /** The season number, when the provider has it separately from the [title]. */
    public val season: Int? = null,
    /** The episode number, when the provider has it separately from the [title]. */
    public val episode: Int? = null,
    /** The year the content was released, when the provider has it separately from the [title]. */
    public val year: Int? = null,
    /** The ratio the provider asks for before the torrent is removed. */
    public val minimumRatio: Double? = null,
    /** How long the provider asks to seed the torrent before it is removed. */
    public val minimumSeedMinutes: Int? = null,
    /** True when the content can't be unpacked without a password. */
    public val hasPassword: Boolean? = null,
    /** Multiplier applied to credited upload bytes. */
    public val uploadFactor: Double? = null,
    /** Multiplier applied to charged download bytes, zero for freeleech. */
    public val downloadFactor: Double? = null,
    /** Release-level privacy reported by the source, when available. */
    public val isPrivate: Boolean? = null,
) {

    /** False when [torrentsearch.TorrentProvider.resolve] is required to get a download link. */
    public val isResolved: Boolean
        get() = !magnetUrl.isNullOrBlank() || !torrentUrl.isNullOrBlank() || !nzbUrl.isNullOrBlank()

    /** Prefer the original file unless the source is known to be public. */
    public fun preferredDownloadUrl(access: ProviderAccess = ProviderAccess.UNKNOWN): String? {
        if (protocol == Protocol.USENET) return nzbUrl?.takeIf(String::isNotBlank)
        val file = torrentUrl?.takeIf(String::isNotBlank)
        val magnet = magnetUrl?.takeIf(String::isNotBlank)
        return if (access == ProviderAccess.PUBLIC && isPrivate != true) magnet ?: file else file ?: magnet
    }

    @Deprecated("Use leechers, which is null when unknown", ReplaceWith("leechers"))
    public val peers: Int
        get() = leechers ?: 0

    /** Download and details URLs can contain credentials, including in their paths. */
    override fun toString(): String =
        "TorrentDescription(provider=$provider, title=$title, protocol=$protocol, size=$size, " +
            "seeds=$seeds, leechers=$leechers, grabs=$grabs, publishedAt=$publishedAt, category=$category, " +
            "hash=$hash, isResolved=$isResolved, imdbId=$imdbId)"

    /** To change some of the properties, the others stay. */
    public fun toBuilder(): Builder = Builder(provider, title).also {
        it.magnetUrl = magnetUrl
        it.size = size
        it.seeds = seeds
        it.leechers = leechers
        it.themoviedbId = themoviedbId
        it.tvdbId = tvdbId
        it.imdbId = imdbId
        it.infoUrl = infoUrl
        it.hash = hash
        it.protocol = protocol
        it.id = id
        it.torrentUrl = torrentUrl
        it.nzbUrl = nzbUrl
        it.publishedAt = publishedAt
        it.category = category
        it.providerCategory = providerCategory
        it.fileCount = fileCount
        it.grabs = grabs
        it.uploader = uploader
        it.isTrusted = isTrusted
        it.season = season
        it.episode = episode
        it.year = year
        it.minimumRatio = minimumRatio
        it.minimumSeedMinutes = minimumSeedMinutes
        it.hasPassword = hasPassword
        it.uploadFactor = uploadFactor
        it.downloadFactor = downloadFactor
        it.isPrivate = isPrivate
    }

    /** The properties are described in [TorrentDescription]. */
    public class Builder(
        public var provider: String,
        public var title: String,
    ) {
        public var magnetUrl: String? = null
        public var size: Long? = null
        public var seeds: Int? = null
        public var leechers: Int? = null
        public var themoviedbId: Int? = null
        public var tvdbId: Int? = null
        public var imdbId: String? = null
        public var infoUrl: String? = null
        public var hash: String? = null
        public var protocol: Protocol = Protocol.TORRENT
        public var id: String? = null
        public var torrentUrl: String? = null
        public var nzbUrl: String? = null
        public var publishedAt: Instant? = null
        public var category: Category? = null
        public var providerCategory: String? = null
        public var fileCount: Int? = null
        public var grabs: Int? = null
        public var uploader: String? = null
        public var isTrusted: Boolean? = null
        public var season: Int? = null
        public var episode: Int? = null
        public var year: Int? = null
        public var minimumRatio: Double? = null
        public var minimumSeedMinutes: Int? = null
        public var hasPassword: Boolean? = null
        public var uploadFactor: Double? = null
        public var downloadFactor: Double? = null
        public var isPrivate: Boolean? = null

        public fun build(): TorrentDescription = TorrentDescription(
            provider = provider,
            magnetUrl = magnetUrl,
            title = title,
            size = size,
            seeds = seeds,
            leechers = leechers,
            themoviedbId = themoviedbId,
            tvdbId = tvdbId,
            imdbId = imdbId,
            infoUrl = infoUrl,
            hash = hash,
            protocol = protocol,
            id = id,
            torrentUrl = torrentUrl,
            nzbUrl = nzbUrl,
            publishedAt = publishedAt,
            category = category,
            providerCategory = providerCategory,
            fileCount = fileCount,
            grabs = grabs,
            uploader = uploader,
            isTrusted = isTrusted,
            season = season,
            episode = episode,
            year = year,
            minimumRatio = minimumRatio,
            minimumSeedMinutes = minimumSeedMinutes,
            hasPassword = hasPassword,
            uploadFactor = uploadFactor,
            downloadFactor = downloadFactor,
            isPrivate = isPrivate,
        )
    }
}

/** Creates a [TorrentDescription], where everything but these two is optional. */
public fun TorrentDescription(
    provider: String,
    title: String,
    configure: TorrentDescription.Builder.() -> Unit,
): TorrentDescription = TorrentDescription.Builder(provider, title).apply(configure).build()
