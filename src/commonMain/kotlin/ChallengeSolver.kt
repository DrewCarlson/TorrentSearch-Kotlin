package torrentsearch

/**
 * Gets past a page that checks the browser before it shows the site, for
 * example with a separate service that runs a real browser.
 *
 * The library has no implementation. Without one, such a page is reported as
 * [torrentsearch.models.ProviderResult.Error.Blocked].
 */
public fun interface ChallengeSolver {
    /**
     * Returns what is needed to repeat the request, or null when it didn't work.
     */
    public suspend fun solve(request: ChallengeRequest): ChallengeSolution?
}

/** The request that was answered with a challenge. */
public class ChallengeRequest(
    public val providerName: String,
    /** The address to open, it never contains the key of an account. */
    public val url: String,
    /** The user agent that was used, a solution is often only valid together with it. */
    public val userAgent: String,
)

/** Used for the repeated request and all later ones of the same provider. */
public class ChallengeSolution(
    /** Each one as `name=value`. */
    public val cookies: List<String>,
    /** Set when the challenge was solved with another user agent. */
    public val userAgent: String? = null,
)
