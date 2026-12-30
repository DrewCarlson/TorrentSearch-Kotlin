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
    if (layout == Layout.VIDEO) {
        return TrackerStats(
            querySelector(".time_col").timestamp(),
            text(".video_size"),
            text(".seeder_col"),
            text(".leecher_col"),
            text(".snatched_col"),
        )
    }
    if (layout == Layout.INFO) {
        val info = querySelectorAll(".torrent-info-text")
        fun value(index: Int) = info.getOrNull(index)?.textContent()?.trim()
        return TrackerStats(info.getOrNull(1).timestamp(), value(0), value(2), value(3), value(4))
    }
    if (layout == Layout.MEDIA) {
        return TrackerStats(
            text("div[style=minfo]"),
            text(".mbottom div:nth-last-child(7)"),
            text("a[href$='#seeders']"),
            text("a[href$='#leechers']"),
            text("a[href*='viewsnatches?id=']"),
        )
    }
    if (layout == Layout.CARDS) {
        return TrackerStats(
            querySelector(".torrent-info-text-added").timestamp(),
            text(".torrent-info-text-size"),
            text(".torrent-info-text-seeders"),
            text(".torrent-info-text-leechers"),
            text(".torrent-info-text-finished"),
        )
    }
    if (layout == Layout.HD_CHINA) {
        return TrackerStats(
            querySelector(".t_time").timestamp(),
            text(".t_size"),
            text(".t_torrents"),
            text(".t_leech"),
            text(".t_completed"),
        )
    }
    val cells = children().filterIsInstance<KtSoupElement>().filter { it.tagName().equals("td", true) }
    fun value(index: Int) = cells.getOrNull(index)?.textContent()?.trim()
    if (xbtt) return TrackerStats(cells.getOrNull(5).timestamp(), value(6), value(8), value(9), value(7), value(3))
    if (layout == Layout.AZUSA) {
        return TrackerStats(
            cells.getOrNull(3).timestamp(),
            value(4),
            text("a[href$='#seeders']"),
            text("a[href$='#leechers']"),
            text("a[href*='viewsnatches.php']"),
        )
    }
    val index = when (layout) {
        Layout.SIXTH, Layout.SLUG -> 5

        Layout.SIX_FROM_END -> cells.size - 6

        Layout.TRAILING -> cells.size - 5

        Layout.STAFF -> if (querySelector("a[href*='edit.php?']") != null) 5 else 4

        Layout.COMMENTS -> cells.indexOfFirst {
            it.querySelector("a[href*='comment.php'], a[href$='startcomments']") != null
        }.let { if (it < 0) 4 else it + 2 }

        else -> 4
    }
    return TrackerStats(
        cells.getOrNull(index - 1).timestamp(),
        value(index),
        value(index + 1),
        value(index + 2),
        value(index + 3),
    )
}

internal class TransferFactors(val download: Double, val upload: Double)

internal fun KtSoupElement.multipliers(xbtt: Boolean): TransferFactors {
    if (xbtt) {
        return if (querySelector("font[color=green]") != null) {
            TransferFactors(0.0, 0.0)
        } else {
            TransferFactors(1.0, 1.0)
        }
    }
    var down = 1.0
    var up = 1.0
    val icons = querySelectorAll(
        "img[class], span[class*='torrent-pro-'], span[class*='promotion-tag-'], div[class^=b], font.promotion, span.label",
    )
    for (icon in icons) {
        for (key in icon.className().orEmpty().split(' ')) {
            when (key.removePrefix("promotion-tag-")) {
                "label" -> down = when (icon.textContent().trim()) {
                    "Free" -> 0.0
                    "50%" -> 0.5
                    "30%" -> 0.7
                    else -> down
                }

                "free", "bfree", "pro_free", "torrent-pro-free" -> down = 0.0

                "free2up", "twoupfree", "btwoupfree", "pro_free2up", "torrent-pro-twoupfree" ->
                    return TransferFactors(0.0, 2.0)

                "halfdown", "bhalfdown", "50pctdown", "pro_50pctdown", "torrent-pro-halfdown" -> down = 0.5

                "twouphalfdown", "btwouphalfdown", "50pctdown2up", "pro_50pctdown2up", "torrent-pro-twouphalfdown" ->
                    return TransferFactors(0.5, 2.0)

                "30pctdown", "bthirdown", "thirtypercent", "pro_30pctdown", "torrent-pro-thirtypercent" -> down = 0.3

                "2up", "twoup", "btwoup", "pro_2up", "torrent-pro-twoup" -> up = 2.0
            }
        }
    }
    return TransferFactors(down, up)
}
