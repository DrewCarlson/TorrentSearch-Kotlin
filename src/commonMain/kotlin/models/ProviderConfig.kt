package torrentsearch.models

import torrentsearch.ChallengeSolver
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

public enum class CredentialField { API_KEY, PASSKEY, COOKIES, USERNAME, PASSWORD }

public class ProviderCredentials(
    public val passkey: String? = null,
    public val username: String? = null,
    public val password: String? = null,
) {
    override fun toString(): String = "ProviderCredentials(redacted)"
}

/**
 * The settings of a single [torrentsearch.TorrentProvider].
 */
public class ProviderConfig(
    public val credentials: ProviderCredentials,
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
    public constructor() : this(ProviderCredentials())

    public constructor(
        baseUrl: String? = null,
        apiKey: String? = null,
        cookies: List<String> = emptyList(),
        userAgent: String? = null,
        timeout: Duration = 30.seconds,
        challengeSolver: ChallengeSolver? = null,
    ) : this(ProviderCredentials(), baseUrl, apiKey, cookies, userAgent, timeout, challengeSolver)

    override fun toString(): String =
        "ProviderConfig(hasApiKey=${!apiKey.isNullOrBlank()}, cookies=${cookies.size}, timeout=$timeout)"
}
