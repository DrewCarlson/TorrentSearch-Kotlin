package torrentsearch.models

import io.ktor.http.HttpMethod

/** A ready-to-use download. Never log or persist its contents. */
public sealed interface Download

public class MagnetDownload(public val url: String) : Download {
    override fun toString(): String = "MagnetDownload(redacted)"
}

/** A short-lived file request. Keep the URL and headers out of logs and caches. */
public class DownloadRequest(
    public val url: String,
    public val headers: Map<String, String>,
    public val method: HttpMethod,
) : Download {
    public constructor(url: String, headers: Map<String, String> = emptyMap()) : this(url, headers, HttpMethod.Get)

    override fun toString(): String = "DownloadRequest(redacted)"
}
