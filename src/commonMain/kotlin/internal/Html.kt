package torrentsearch.internal

import io.ktor.http.Url
import io.ktor.util.PlatformUtils
import ktsoup.KtSoupDocument
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.providers.sameOrigin
import kotlin.time.Instant

internal fun parseHtml(html: String): KtSoupDocument {
    // KtSoup 0.7.0 passes the character count as the UTF-8 byte count on Native.
    if (!PlatformUtils.IS_NATIVE || html.all { it.code < 128 }) return KtSoupParser.parse(html)
    val bytes = html.encodeToByteArray()
    var offset = 0
    return KtSoupParser.parseChunked(minOf(bytes.size, 32768)) { buffer ->
        if (offset == bytes.size) return@parseChunked -1
        val count = minOf(buffer.size, bytes.size - offset)
        bytes.copyInto(buffer, startIndex = offset, endIndex = offset + count)
        offset += count
        count
    }
}

internal fun KtSoupElement.text(selector: String): String? =
    querySelector(selector)?.textContent()?.trim()?.ifEmpty { null }

internal fun KtSoupElement.href(selector: String): String? =
    querySelector(selector)?.attr("href")?.trim()?.ifEmpty { null }

internal fun KtSoupElement.titleOrText(): String = attr("title")?.trim()?.ifEmpty { null } ?: textContent().trim()

internal fun KtSoupElement.cell(column: Int): KtSoupElement? =
    if (column < 0) querySelector("td:nth-last-child(${-column})") else querySelector("td:nth-child($column)")

internal fun Url.localLink(href: String?): Url? {
    val link = href?.trim()?.removePrefix("./") ?: return null
    if (link.isEmpty() || link.startsWith("//") || '\\' in link || link.any { it < ' ' }) return null
    val address = when {
        link.takeIfWebAddress() != null -> link
        ':' in link.substringBefore('/') -> return null
        else -> toString().trimEnd('/') + "/" + link.trimStart('/')
    }
    return runCatching { Url(address) }.getOrNull()?.takeIf { it.sameOrigin(this) }
}

private val timestamp = Regex("""(\d{4}-\d\d-\d\d)[T\s]*(\d\d:\d\d)(:\d\d)?""")

internal fun trackerTime(text: String?, offset: String): Instant? {
    if (text.isNullOrBlank()) return null
    Instant.parseOrNull(text)?.let { return it }
    val match = timestamp.matchEntire(text.trim()) ?: return null
    val parts = match.groupValues
    val seconds = parts[3].ifEmpty { ":00" }
    return Instant.parseOrNull("${parts[1]}T${parts[2]}$seconds$offset")
}
