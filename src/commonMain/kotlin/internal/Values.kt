package torrentsearch.internal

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
    val hex = when {
        lower.length == 40 && lower.all { it in '0'..'9' || it in 'a'..'f' } -> lower
        lower.length == 32 && lower.all { it in BASE_32 } -> buildString {
            // Eight characters with five bits each are ten hexadecimal digits.
            lower.chunked(8).forEach { group ->
                val bits = group.fold(0L) { value, char -> (value shl 5) or BASE_32.indexOf(char).toLong() }
                append(bits.toString(16).padStart(10, '0'))
            }
        }
        else -> return null
    }
    return hex.takeUnless { digits -> digits.all { it == '0' } }
}

private val DIGITS = Regex("""\d+""")

/** Reads ids like "tt0080339", "0080339" or "80339". Null for the values that sites use for "unknown". */
internal fun normalizeImdbId(id: String?): String? {
    val digits = id?.trim()?.removePrefix("tt")?.trimStart('0')?.ifEmpty { null } ?: return null
    return if (digits.length <= 18 && DIGITS.matches(digits)) "tt${digits.padStart(7, '0')}" else null
}

internal fun String.takeIfWebAddress(): String? =
    trim().takeIf { it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true) }

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

/** The number of a month from its English name, or 0. */
internal fun findMonth(name: String): Int = MONTHS.indexOf(name.take(3).lowercase()) + 1

internal fun instantOf(year: Int, month: Int, day: Int, time: String = "00:00:00", offset: String = "Z"): Instant? {
    val date = "${year.toString().padStart(4, '0')}-${month.toString().padStart(2, '0')}-${day.toString().padStart(2, '0')}"
    return Instant.parseOrNull("${date}T$time$offset")
}

private val MAIL_DATE = Regex("""(\d{1,2}) ([A-Za-z]{3})[a-z]* (\d{4}) (\d{2}:\d{2}:\d{2})(?: ([+-]\d{2}):?(\d{2}))?""")

/** Reads dates like "Sun, 27 Dec 2026 10:15:00 +0100", as in feeds and HTTP headers. */
internal fun parseMailDate(text: String): Instant? {
    val (day, month, year, time, hours, minutes) = MAIL_DATE.find(text)?.destructured ?: return null
    val offset = if (hours.isEmpty()) "Z" else "$hours:$minutes"
    return instantOf(year.toInt(), findMonth(month), day.toInt(), time, offset)
}

/** The address without a slash at the end and without one of the [paths] that belong to requests. */
internal fun cleanBaseUrl(baseUrl: String, vararg paths: String): String {
    val address = baseUrl.trim()
    require(address.takeIfWebAddress() != null && address.substringAfter("://").trimStart('/').isNotEmpty()) {
        "The address of a provider has to start with http:// or https://"
    }
    return paths.fold(address.trimEnd('/')) { url, path -> url.removeSuffix(path.trimEnd('/')) }.trimEnd('/')
}
