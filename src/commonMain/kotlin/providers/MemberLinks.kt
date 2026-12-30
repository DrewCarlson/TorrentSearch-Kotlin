package torrentsearch.providers

import io.ktor.http.encodeURLPathPart
import io.ktor.http.parseQueryString
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.internal.href
import torrentsearch.internal.text

private val quoted = Regex("'([^']+)'")
private val digits = Regex("[0-9]+")

private fun String.queryId() = parseQueryString(substringAfter('?'))["id"]?.toLongOrNull()

internal val detailsFile: (KtSoupElement, String?) -> String? = { _, href ->
    href?.replace("details.php?", "download.php?")
}
internal val bithumenFile: (KtSoupElement, String?) -> String? = { _, href ->
    href?.queryId()?.let { "download.php/$it/invalid.torrent" }
}
internal val fileById: (KtSoupElement, String?) -> String? = { _, href ->
    href?.queryId()?.let { "download.php?id=$it" }
}
internal val exitFile: (KtSoupElement, String?) -> String? = { row, _ ->
    val action = row.querySelector("a[onclick^='return downloadTorrent']")?.attr("onclick")
    val values = quoted.findAll(action.orEmpty()).take(2).map { it.groupValues[1].encodeURLPathPart() }.toList()
    if (values.size == 2) "download.php/" + values.joinToString("/") + ".torrent" else null
}
internal val metalFile: (KtSoupElement, String?) -> String? = { row, _ ->
    row.href("a[href^='download2.php?id=']")?.queryId()?.let {
        val title = row.text("a[href^='details.php']")?.encodeURLPathPart() ?: "release"
        "download.php/$it/$title.torrent"
    }
}
internal val confirmedFile: (KtSoupElement, String?) -> String? = { row, _ ->
    row.href("a[href^='download.php?id=']")?.plus("&ok=")
}
internal val unionFile: (KtSoupElement, String?) -> String? = { _, href ->
    href?.replace("details.php?id=", "download.php?torrent=")?.replace("&hit=", "&aviso=")
}
internal val layerFile: (KtSoupElement, String?) -> String? = { _, href -> href?.trimEnd('/')?.plus("/download/") }
internal val torrentFile: (KtSoupElement, String?) -> String? = { _, href -> href?.replace("torrent/", "download/") }
internal val rowFile: (KtSoupElement, String?) -> String? = { row, _ ->
    row.attr("id")?.removePrefix("torrent_")?.toLongOrNull()?.let { "download.php?id=$it" }
}
internal val threadFile: (KtSoupElement, String?) -> String? = { _, href -> href?.plus("&do=download") }
internal val dataFile: (KtSoupElement, String?) -> String? = { row, _ ->
    row.querySelector("a.torrent-title")?.attr("data-dl")
}
internal val bookmarkFile: (KtSoupElement, String?) -> String? = { row, _ ->
    row.querySelector("span[id^='span_bookmark_']")?.attr("id")?.replace("span_bookmark_", "download.php?id=")
}
internal val actionFile: (KtSoupElement, String?) -> String? = { _, href ->
    href?.replace("strWebAction=details", "strWebAction=download")
}
internal val snowFile: (KtSoupElement, String?) -> String? = { row, _ ->
    row.href("a[href*='bookmark(']")?.let { digits.find(it)?.value }?.let { "download.php?id=$it" }
}
internal val masterFile: (KtSoupElement, String?) -> String? = { _, href ->
    href?.let { digits.find(it.substringAfter("/details/"))?.value }?.let { "/download/$it/" }
}

internal fun buttonFile(html: String): String? = KtSoupParser.parse(html).use { doc ->
    val action = doc.querySelector("button.border-success")?.attr("onclick") ?: return@use null
    quoted.find(action)?.groupValues?.get(1)
}

internal fun alertFile(html: String): String? = KtSoupParser.parse(html).use { doc ->
    doc.querySelector("a[href^='d.php?keyalert1=']")?.attr("href")
        ?.replace("d.php?keyalert1=", "/dI.php/")?.replace("&keyalert2=", "/")
}
