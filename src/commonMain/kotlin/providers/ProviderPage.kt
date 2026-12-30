package torrentsearch.providers

import torrentsearch.models.ProviderResult

/** A response body or a classified failure. */
public class ProviderPage private constructor(
    public val body: String?,
    public val error: ProviderResult.Error?,
    internal val address: String?,
    internal val localRedirect: Boolean = false,
) {
    internal constructor(body: String) : this(body, null, null)
    internal constructor(
        error: ProviderResult.Error,
        address: String? = null,
        localRedirect: Boolean = false,
    ) : this(null, error, address, localRedirect)

    public inline fun bodyOrElse(onError: (ProviderResult.Error) -> String): String =
        body ?: onError(checkNotNull(error))
}
