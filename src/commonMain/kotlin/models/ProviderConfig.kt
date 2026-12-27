package torrentsearch.models

import torrentsearch.ChallengeSolver
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * The settings of a single [torrentsearch.TorrentProvider].
 */
public class ProviderConfig(
    /**
     * Replaces the provider's own address, like `https://provider.link`.
     * Known ones are in [torrentsearch.TorrentProvider.knownBaseUrls].
     */
    public val baseUrl: String? = null,
    /** The key for providers with an account. */
    public val apiKey: String? = null,
    /** Cookies to send with each request, each one as `name=value`. */
    public val cookies: List<String> = emptyList(),
    /** Replaces the default user agent. */
    public val userAgent: String? = null,
    /** The longest time a single request may take. */
    public val timeout: Duration = 30.seconds,
    /** Asked when the site wants to check the browser first. */
    public val challengeSolver: ChallengeSolver? = null,
) {
    /** Leaves out the key and the cookies. */
    override fun toString(): String {
        return "ProviderConfig(baseUrl=$baseUrl, hasApiKey=${!apiKey.isNullOrBlank()}, " +
            "cookies=${cookies.size}, userAgent=$userAgent, timeout=$timeout)"
    }
}
