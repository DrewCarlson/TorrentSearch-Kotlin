package torrentsearch

import io.ktor.client.HttpClient
import torrentsearch.models.*

public enum class ProviderAccess { PUBLIC, SEMI_PRIVATE, PRIVATE, UNKNOWN }

public enum class DownloadType { MAGNET, TORRENT_FILE, NZB }

/** Describes a site without creating a client or opening a session. */
public class ProviderDefinition internal constructor(
    public val name: String,
    public val displayName: String,
    public val addresses: List<String>,
    public val capabilities: ProviderCapabilities,
    public val searchPath: String,
    public val searchParams: Map<SearchParam, String>,
    public val categories: Map<Category, String>,
    public val requiredCredentials: Set<CredentialField> =
        if (capabilities.requiresApiKey) setOf(CredentialField.API_KEY) else emptySet(),
    /** Accepted alternatives to the primary credentials, for example a signed-in session. */
    public val alternativeCredentials: List<Set<CredentialField>> = emptyList(),
    public val requiresTrackerThanks: Boolean = false,
    /** Resolving a file requires an explicit [ProviderConfig.trackerThanksComment]. */
    public val requiresThanksComment: Boolean = false,
    public val resultsPerPage: Int = 100,
    public val protocol: Protocol = Protocol.TORRENT,
    public val access: ProviderAccess = ProviderAccess.UNKNOWN,
    /** Possible download methods after any required resolution. */
    public val downloads: Set<DownloadType> = setOf(DownloadType.MAGNET),
    public val languages: Set<String> = emptySet(),
    public val aliases: Set<String> = emptySet(),
    public val legacyHosts: Set<String> = emptySet(),
    public val enabledByDefault: Boolean = false,
    public val isSample: Boolean = false,
    public val sharedLatest: Boolean = false,
    /** Prefer an IMDb search over text when both are available. */
    public val preferImdb: Boolean = false,
    public val showsRequireTvdb: Boolean = false,
    private val factory: ProviderDefinition.(HttpClient, Boolean, ProviderConfig) -> TorrentProvider,
) {
    public val id: String = name.lowercase()

    init {
        require(name.isNotBlank() && displayName.isNotBlank())
        require(resultsPerPage > 0)
        require(isSample || addresses.isNotEmpty())
    }

    public fun create(
        httpClient: HttpClient,
        config: ProviderConfig = ProviderConfig(),
        enabled: Boolean = true,
    ): TorrentProvider = factory(httpClient, enabled, config)
}
