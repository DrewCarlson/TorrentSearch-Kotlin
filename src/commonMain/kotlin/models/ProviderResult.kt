package torrentsearch.models

import dev.drewhamilton.poko.Poko
import io.ktor.http.HttpStatusCode
import torrentsearch.internal.hasNextPage
import kotlin.time.Duration

/**
 * A container for the result of a single [torrentsearch.TorrentProvider] query.
 * [ProviderResult] is either a [Success] instance or any number of [Error] types.
 */
public sealed class ProviderResult {
    /** The name of the provider which produced this result. */
    public abstract val providerName: String

    /**
     * The data acquired from a successful [torrentsearch.TorrentProvider] query.
     */
    @Poko
    public class Success(
        override val providerName: String,
        /** The torrents found on the provider. */
        public val torrents: List<TorrentDescription>,
        /** True if this result is from a [torrentsearch.TorrentProviderCache]. */
        public val fromCache: Boolean = false,
        /** The page number containing the [torrents].  */
        public val page: Int = 1,
        /** The size (or limit) of each page. */
        public val pageSize: Int = torrents.size,
        /** The total number of torrents available on the provider. */
        public val totalTorrents: Int = torrents.size,
        /** Indicates if the [TorrentDescription]s must be resolved to retrieve download information. */
        public val requiresResolution: Boolean = false,
        /**
         * True when the provider indicated more results are available
         * with additional requests.
         */
        public val hasMoreResults: Boolean = hasNextPage(page, pageSize, torrents.size, totalTorrents),
    ) : ProviderResult()

    /**
     * The data acquired when an error occurred during a
     * [torrentsearch.TorrentProvider] query.
     */
    public sealed class Error : ProviderResult() {
        /** Describes the problem for people, without the keys of an account. */
        public abstract val message: String?

        /** How long the provider asked to wait before the next request, null when it didn't say. */
        public open val retryAfter: Duration? get() = null

        /**
         * The provider couldn't be reached or didn't answer in time.
         */
        @Poko
        public class NetworkError(
            override val providerName: String,
            override val message: String?,
            public val exception: Throwable? = null,
        ) : Error()

        /**
         * The provider refuses to answer us, which is not the same as having
         * no results.
         */
        @Poko
        public class Blocked(
            override val providerName: String,
            public val reason: BlockReason,
            public val httpStatusCode: HttpStatusCode,
            override val message: String?,
            override val retryAfter: Duration? = null,
        ) : Error()

        /**
         * There were too many requests, or the limit of the account is reached.
         */
        @Poko
        public class RateLimited(
            override val providerName: String,
            override val message: String?,
            override val retryAfter: Duration? = null,
        ) : Error()

        /**
         * The account or key is missing, wrong or not allowed to do this.
         */
        @Poko
        public class LoginRefused(
            override val providerName: String,
            override val message: String?,
        ) : Error()

        /**
         * The provider answered with something else than expected. Either the
         * site has changed, or the address belongs to another one.
         */
        @Poko
        public class UnexpectedPage(
            override val providerName: String,
            override val message: String?,
            public val exception: Throwable? = null,
        ) : Error()

        /**
         * The provider answered with an error, for example since it's
         * overloaded.
         */
        @Poko
        public class RequestError(
            override val providerName: String,
            public val httpStatusCode: HttpStatusCode?,
            /** The start of the answer. */
            public val body: String?,
            override val message: String? = body,
            override val retryAfter: Duration? = null,
        ) : Error()

        /**
         * Indicates an error when creating the query details for the
         * provider's API.  This usually occurs when the query string
         * or id search method is not available for the provider.
         */
        @Poko
        public class InvalidQueryError(
            override val providerName: String,
            override val message: String?,
        ) : Error()

        /**
         * Indicates an unhandled error occurred.
         */
        @Poko
        public class UnknownError(
            override val providerName: String,
            override val message: String?,
            public val exception: Throwable?,
        ) : Error()
    }
}

/** Why a provider doesn't answer. */
public enum class BlockReason {
    /** The site checks the browser first, see [torrentsearch.ChallengeSolver]. */
    CHALLENGE,

    /** The site refuses our address, or this kind of request. */
    FORBIDDEN,

    /** The site isn't available for legal reasons. */
    LEGAL,
}
