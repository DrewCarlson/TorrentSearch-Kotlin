package torrentsearch.models

import dev.drewhamilton.poko.Poko
import io.ktor.http.*

/**
 * [ResolveResult] contains details and resolved torrents from a single provider.
 *
 * Because resolution may require a request for each [TorrentDescription], a
 * [ResolveResult] may be an [Error] but still contain [torrents] for any requests
 * that completed successfully.
 */
public sealed class ResolveResult {
    public abstract val providerName: String
    public abstract val torrents: List<TorrentDescription>

    /**
     * Indicates that all requested [TorrentDescription]s have been successfully
     * resolved.
     */
    @Poko
    public class Success(
        override val providerName: String,
        override val torrents: List<TorrentDescription>,
    ) : ResolveResult()

    /**
     * Indicates that there was an error resolving at least one [TorrentDescription].
     *
     * Note that the [Error] may still contain some successfully resolved
     * [TorrentDescription]s in [torrents].
     */
    public sealed class Error : ResolveResult() {
        public abstract val message: String?

        /** A saved release or selected file no longer has a unique match. */
        public class Unavailable(
            override val providerName: String,
            override val message: String,
        ) : Error() {
            override val torrents: List<TorrentDescription> = emptyList()
        }

        /**
         * The provider didn't answer as expected, [error] has the reason.
         * The remaining results weren't requested anymore when it would
         * have been pointless.
         */
        @Poko
        public class ProviderError(
            override val providerName: String,
            override val torrents: List<TorrentDescription>,
            public val error: ProviderResult.Error,
            override val message: String? = error.message,
        ) : Error()

        /**
         * Indicates a network error when attempting to resolve one or more results.
         */
        @Poko
        public class RequestError(
            override val providerName: String,
            override val torrents: List<TorrentDescription>,
            public val httpStatusCode: HttpStatusCode?,
            public val body: String?,
            override val message: String? = body,
        ) : Error()

        /**
         * Indicates an unhandled error occurred.
         */
        @Poko
        public class UnknownError(
            override val providerName: String,
            override val message: String?,
            public val exception: Throwable?,
            override val torrents: List<TorrentDescription>,
        ) : Error()
    }
}
