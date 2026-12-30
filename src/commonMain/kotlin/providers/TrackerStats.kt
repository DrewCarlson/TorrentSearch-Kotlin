package torrentsearch.providers

import ktsoup.KtSoupElement
import torrentsearch.internal.text

internal class TrackerStats(
    val date: String?,
    val size: String?,
    val seeds: String?,
    val leeches: String?,
    val grabs: String?,
    val files: String? = null,
)

private fun KtSoupElement?.timestamp(): String? =
    this?.querySelector("span[title]")?.attr("title") ?: this?.textContent()?.trim()

internal fun KtSoupElement.readStats(layout: Layout, xbtt: Boolean): TrackerStats {
    if (layout == Layout.CARDS) return TrackerStats(
        querySelector(".torrent-info-text-added").timestamp(), text(".torrent-info-text-size"),
        text(".torrent-info-text-seeders"), text(".torrent-info-text-leechers"), text(".torrent-info-text-finished"),
    )
    if (layout == Layout.HD_CHINA) return TrackerStats(
        querySelector(".t_time").timestamp(), text(".t_size"), text(".t_torrents"), text(".t_leech"), text(".t_completed"),
    )
    val cells = children().filterIsInstance<KtSoupElement>().filter { it.tagName().equals("td", true) }
    fun value(index: Int) = cells.getOrNull(index)?.textContent()?.trim()
    if (xbtt) return TrackerStats(cells.getOrNull(5).timestamp(), value(6), value(8), value(9), value(7), value(3))
    if (layout == Layout.AZUSA) return TrackerStats(
        cells.getOrNull(3).timestamp(), value(4), text("a[href$='#seeders']"), text("a[href$='#leechers']"),
        text("a[href*='viewsnatches.php']"),
    )
    val index = when (layout) {
        Layout.TRAILING -> cells.size - 5
        Layout.STAFF -> if (querySelector("a[href*='edit.php?']") != null) 5 else 4
        Layout.COMMENTS -> cells.indexOfFirst {
            it.querySelector("a[href*='comment.php'], a[href$='startcomments']") != null
        }.let { if (it < 0) 4 else it + 2 }
        else -> 4
    }
    return TrackerStats(
        cells.getOrNull(index - 1).timestamp(), value(index), value(index + 1), value(index + 2), value(index + 3),
    )
}

internal fun KtSoupElement.multipliers(xbtt: Boolean): Pair<Double, Double> {
    if (xbtt) return if (querySelector("font[color=green]") != null) 0.0 to 0.0 else 1.0 to 1.0
    var down = 1.0
    var up = 1.0
    for (icon in querySelectorAll("img[class*='pro_'], span[class*='torrent-pro-']")) {
        for (key in icon.className().orEmpty().split(' ')) {
            when (key) {
                "pro_free", "torrent-pro-free" -> down = 0.0
                "pro_free2up", "torrent-pro-twoupfree" -> return 0.0 to 2.0
                "pro_50pctdown", "torrent-pro-halfdown" -> down = 0.5
                "pro_50pctdown2up", "torrent-pro-twouphalfdown" -> return 0.5 to 2.0
                "pro_30pctdown", "torrent-pro-thirtypercent" -> down = 0.3
                "pro_2up", "torrent-pro-twoup" -> up = 2.0
            }
        }
    }
    return down to up
}
