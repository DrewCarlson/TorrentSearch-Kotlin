package torrentsearch.models

import io.ktor.http.HttpMethod

/** A short-lived file request. Keep the URL and headers out of logs and caches. */
public class DownloadRequest(
    public val url: String,
    public val headers: Map<String, String>,
    public val method: HttpMethod,
) {
    public constructor(url: String, headers: Map<String, String> = emptyMap()) : this(url, headers, HttpMethod.Get)

    override fun toString(): String = "DownloadRequest(redacted)"
}
