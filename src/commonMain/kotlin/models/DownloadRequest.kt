package torrentsearch.models

/** A short-lived file request. Keep the URL and headers out of logs and caches. */
public class DownloadRequest(
    public val url: String,
    public val headers: Map<String, String> = emptyMap(),
) {
    override fun toString(): String = "DownloadRequest(redacted)"
}
