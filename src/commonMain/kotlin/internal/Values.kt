package torrentsearch.internal

import io.ktor.http.URLProtocol
import kotlin.time.Instant

private val SIZE = Regex("""(?<![\d.,])([\d.,]*\d)\s*([KMGT]?)i?B""", RegexOption.IGNORE_CASE)

/** Reads sizes like "1.4 GB", "1,023.4 MiB" or "700MB". Null when there is none. */
internal fun parseSize(text: String): Long? {
    val match = SIZE.find(text) ?: return null
    val value = match.groupValues[1].replace(",", "").toDoubleOrNull() ?: return null
    val power = "KMGT".indexOf(match.groupValues[2].uppercase().ifEmpty { "?" }) + 1
    var bytes = value
    repeat(power) { bytes *= 1024 }
    return bytes.toLong()
}

/** The number in texts like "1,023". */
internal fun parseCount(text: String?): Int? = text?.trim()?.replace(",", "")?.toIntOrNull()?.takeIf { it >= 0 }

private val INFO_HASH = Regex("""[?&]xt=urn:btih:([^&]+)""", RegexOption.IGNORE_CASE)
private const val BASE_32 = "abcdefghijklmnopqrstuvwxyz234567"

/** The hash of a magnet link as 40 lower case hexadecimal digits. */
internal fun findInfoHash(magnetUrl: String): String? {
    if (!magnetUrl.startsWith("magnet:?", ignoreCase = true)) return null
    return INFO_HASH.find(magnetUrl)?.groupValues?.get(1)?.let(::normalizeInfoHash)
}

/** Null when it isn't a hash, or the hash that sites use for "nothing". */
internal fun normalizeInfoHash(hash: String): String? {
    val lower = hash.trim().lowercase()
    val hex = when (lower.length) {
        40 -> lower.takeIf { it.all { digit -> digit in '0'..'9' || digit in 'a'..'f' } } ?: return null
        32 -> decodeBase32(lower) ?: return null
        else -> return null
    }
    return hex.takeUnless { digits -> digits.all { it == '0' } }
}

private fun decodeBase32(value: String): String? = buildString(40) {
    var bits = 0
    var remaining = 0
    for (char in value) {
        val digit = BASE_32.indexOf(char)
        if (digit < 0) return null
        bits = (bits shl 5) or digit
        remaining += 5
        while (remaining >= 4) {
            remaining -= 4
            append("0123456789abcdef"[(bits ushr remaining) and 15])
        }
    }
}

private val DIGITS = Regex("""\d+""")

/** Reads ids like "tt0080339", "0080339" or "80339". Null for the values that sites use for "unknown". */
internal fun normalizeImdbId(id: String?): String? {
    val digits = id?.trim()?.removePrefix("tt")?.trimStart('0')?.ifEmpty { null } ?: return null
    return if (digits.length <= 18 && DIGITS.matches(digits)) "tt${digits.padStart(7, '0')}" else null
}

internal val httpPrefix = URLProtocol.HTTP.name + "://"

internal fun String.takeIfWebAddress(): String? =
    trim().takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith(httpPrefix, ignoreCase = true) }

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** The number of a month from its English name, or 0. */
internal fun findMonth(name: String): Int = MONTHS.indexOf(name.take(3).lowercase()) + 1

internal fun instantOf(year: Int, month: Int, day: Int, time: String = "00:00:00", offset: String = "Z"): Instant? {
    val yyyy = year.toString().padStart(4, '0')
    val mm = month.toString().padStart(2, '0')
    val dd = day.toString().padStart(2, '0')
    val date = "$yyyy-$mm-$dd"
    return Instant.parseOrNull("${date}T$time$offset")
}

private val MAIL_DATE = Regex("""(\d{1,2}) ([A-Za-z]{3})[a-z]* (\d{4}) (\d{2}:\d{2}:\d{2})(?: ([+-]\d{2}):?(\d{2}))?""")

/** Reads dates like "Sun, 27 Dec 2026 10:15:00 +0100", as in feeds and HTTP headers. */
internal fun parseMailDate(text: String): Instant? {
    val parts = MAIL_DATE.find(text)?.groupValues ?: return null
    val offset = if (parts[5].isEmpty()) "Z" else "${parts[5]}:${parts[6]}"
    return instantOf(parts[3].toInt(), findMonth(parts[2]), parts[1].toInt(), parts[4], offset)
}

/** The address without a slash at the end and without one of the [paths] that belong to requests. */
internal fun cleanBaseUrl(baseUrl: String, vararg paths: String): String {
    val address = baseUrl.trim()
    require(address.takeIfWebAddress() != null && address.substringAfter("://").trimStart('/').isNotEmpty()) {
        "The address of a provider has to use the HTTP or HTTPS scheme"
    }
    return paths.fold(address.trimEnd('/')) { url, path -> url.removeSuffix(path.trimEnd('/')) }.trimEnd('/')
}

internal inline fun <K, V> Map<K, V>.forEachEntry(action: (K, V) -> Unit) {
    forEach { action(it.key, it.value) }
}
