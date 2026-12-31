package torrentsearch.providers

import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import ktsoup.KtSoupElement
import ktsoup.KtSoupParser
import torrentsearch.ProviderAccess
import torrentsearch.internal.href
import torrentsearch.internal.parseCount
import torrentsearch.internal.parseSize
import torrentsearch.internal.text
import torrentsearch.internal.titleOrText
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

private fun showPaths(body: String): List<String> = KtSoupParser.parse(body).use { doc ->
    doc.querySelectorAll("div.show[data-id]").mapNotNull { show ->
        val id = show.attr("data-id")?.toLongOrNull() ?: return@mapNotNull null
        "/show?id=$id&show_mode=torrents&portlet=true&tab=true"
    }
}

private fun animeFiles(body: String): List<DownloadVariant> = KtSoupParser.parse(body).use { doc ->
    val labels = buildMap {
        for (link in doc.querySelectorAll("#tabs a[href^='#']")) {
            val tab = link.attr("href")?.removePrefix("#") ?: continue
            val label = link.textContent().trim()
            if (label.isNotEmpty()) put(tab, label)
        }
    }
    val seen = mutableSetOf<Long>()
    doc.querySelectorAll("#tabs .torrent_c > div[id^='torrent_']").mapNotNull { node ->
        val id = node.attr("id")?.removePrefix("torrent_")?.removeSuffix("_info")?.toLongOrNull()
        if (id == null || id <= 0 || !seen.add(id)) return@mapNotNull null
        val tab = (node.parent() as? KtSoupElement)?.attr("id")?.trim()?.ifEmpty { null }
        val label = tab?.let { labels[it] ?: animeQuality(it) }
        DownloadVariant(id.toString(), "/engine/download.php?id=$id", label)
    }
}

private fun animeQuality(tab: String): String = when (tab.lowercase()) {
    "tv720" -> "HDTV 720p"
    "tv1080" -> "HDTV 1080p"
    "bd720" -> "BDRip 720p"
    "bd1080" -> "BDRip 1080p"
    "hwp" -> "SDTV"
    else -> tab.uppercase()
}

private val otakuResults = jsonResults { root, _ ->
    val rows = (root as? JsonObject)?.get("data") as? JsonArray ?: return@jsonResults null
    rows.mapNotNull { element ->
        val cells = element as? JsonArray ?: return@mapNotNull null
        fun field(index: Int) = (cells.getOrNull(index) as? JsonPrimitive)?.contentOrNull
        val html = field(0) ?: return@mapNotNull null
        KtSoupParser.parse(html).use { doc ->
            val anchor = doc.querySelector("a[href^='torrents-details.php?id=']") ?: return@use null
            release(anchor.titleOrText(), anchor.attr("href")) {
                size = field(2)?.let(::parseSize)
                seeds = parseCount(field(3))
                leechers = parseCount(field(4))
            }
        }
    }
}

private val libbleListings = Results { body, _ ->
    KtSoupParser.parse(body).use { doc ->
        val table = doc.querySelector("table#torrent_table") ?: return@use null
        var group: String? = null
        table.querySelectorAll("tr").mapNotNull { row ->
            val heading = row.text("td:nth-child(4) > strong")
            if (heading != null) group = heading
            val file = row.href("a[href^='torrents.php?action=download']") ?: return@mapNotNull null
            val info = row.querySelector("a[href^='torrents.php?id=']") ?: return@mapNotNull null
            val title = listOfNotNull(group, info.textContent().trim()).joinToString(" ").trim()
            release(title, info.attr("href"), file) {
                size = parseSize(row.textContent())
                seeds = row.count("td:nth-child(6)")
                leechers = row.count("td:nth-child(7)")
            }
        }
    }
}

internal val customWebSites = listOf(
    member(
        "bakabt",
        "BakaBT",
        listOf("https://bakabt.me"),
        memberSearch(
            query = "q",
            fields = mapOf(
                "only" to "0",
                "incomplete" to "1",
                "lossless" to "1",
                "hd" to "1",
                "multiaudio" to "1",
                "bonus" to "1",
                "reorder" to "1",
            ),
        ),
        WebListing(
            "tr.torrent, tr.torrent_alt",
            "a.title, a.alt_title",
            file = ".peers a",
            stats = ListingStats(".size", ".peers a:first-of-type", ".peers a:last-of-type"),
        ),
        login = LoginForm("/login.php", "/login.php", fields = mapOf("returnto" to "/index.php"), selector = "form"),
        contentCategories = setOf(ANIME),
    ),
    member(
        "bithdtv",
        "BitHDTV",
        listOf("https://www.bit-hdtv.com"),
        memberSearch("/torrents.php", imdb = true),
        WebListing(
            "tr",
            "td:nth-child(3) a",
            file = "a[href*='download.php']",
            stats = ListingStats(null, "td:nth-child(9)", "td:nth-child(10)"),
            attributeTitle = true,
        ),
        contentCategories = setOf(MOVIES, TV, ANIME, DOCUMENTARIES, AUDIO, MUSIC, OTHER, XXX),
    ),
    member(
        "immortalseed",
        "ImmortalSeed",
        listOf("https://immortalseed.me"),
        memberSearch(category = "selectedcats2", query = "keywords", fields = mapOf("search_type" to "t_name")),
        WebListing(
            "tr",
            "a[href*='details.php?id=']",
            file = "a[href*='download.php']",
            stats = ListingStats(null, "td:nth-child(7)", "td:nth-child(8)"),
        ),
        login = passwordLogin,
        categories = mapOf(
            OTHER to "3,45",
            ANIME to "32",
            APPS to "23,49,51,50,52",
            AUDIOBOOKS to "35",
            TV to "31,7,44,58,67,47,64,8,48,9,63,4,6",
            DOCUMENTARIES to "54,53",
            BOOKS to "22,46",
            COMICS to "41",
            GAMES to "25,61,26,28,29",
            MOVIES to "59,60,16,18,17,34,62,14,33",
            AUDIO to "30,37,36,39,38",
        ),
    ),
    member(
        "xspeeds",
        "XSpeeds",
        listOf("https://www.xspeeds.eu"),
        memberSearch(query = "keywords", fields = mapOf("search_type" to "t_name")),
        WebListing(
            "tr",
            "a[href*='details.php?id=']",
            file = "a[href*='download.php']",
            stats = ListingStats(null, "td:nth-child(7)", "td:nth-child(8)"),
        ),
        login = passwordLogin,
    ),
    member(
        "iptorrents",
        "IPTorrents",
        listOf("https://iptorrents.com"),
        Endpoint("/t", "q", category = "category", imdb = true) {
            if (it.category.isNotEmpty()) it.category.split(',').forEach { id -> append(id, "") }
            if (!it.latest) append("q", "+(" + it.text + ")")
            if (it.imdb) append("qf", "all")
        },
        WebListing(
            "tr",
            "a.hv",
            file = "a[href^='/download.php/']",
        ),
        categories = mapOf(
            MOVIES to "72,87,77,101,89,90,96,6,48,54,62,38,68,20,7,100",
            TV to "73,55,78,23,24,25,66,82,65,83,79,22,5,99,4",
            DOCUMENTARIES to "26",
            GAMES to "74,2,47,45,71,50,44",
            APPS to "43,1,86,69,58",
            AUDIO to "75,3,80,93,37,21",
            OTHER to "76,98,36",
            ANIME to "60",
            AUDIOBOOKS to "64",
            BOOKS to "35,102,95,92",
            COMICS to "94",
            XXX to "88,85,8,81,91,84",
        ),
    ),
    member(
        "libble",
        "Libble",
        listOf("https://libble.me"),
        memberSearch("/torrents.php", "searchstr"),
        libbleListings,
        login = LoginForm(null, "/login.php", fields = mapOf("keeplogged" to "1")),
        categories = mapOf(MUSIC to ""),
    ),
    member(
        "norbits",
        "NorBits",
        listOf("https://norbits.net"),
        Endpoint("/browse.php", "search", imdbKey = "imdbsearch") {
            append(if (it.imdb) "imdbsearch" else "search", it.text)
            append("incldead", "1")
            append("fullsearch", "0")
            append("scenerelease", "0")
        },
        WebListing(
            "tr",
            "a[href*='details.php?id=']",
            file = "a[href*='download.php']",
            stats = ListingStats(null, "td:nth-child(9)", "td:nth-child(10)"),
            attributeTitle = true,
        ),
        login = LoginForm(null, "/login.php", fields = mapOf("logout" to "no", "returnto" to "/")),
    ),
    member(
        "pixelhd",
        "PiXELHD",
        listOf("https://pixelhd.me"),
        Endpoint("/torrents.php", "groupname", imdbKey = "imdbid") {
            append(if (it.imdb) "imdbid" else "groupname", it.text)
            append("order_by", "time")
            append("order_way", "desc")
        },
        WebListing(
            "tr.group_torrent",
            "a[href^='torrents.php?id=']",
            file = "a[href^='torrents.php?action=download']",
            stats = ListingStats(null, "td:nth-child(7)", "td:nth-child(8)"),
        ),
        categories = mapOf(MOVIES to ""),
    ),
    member(
        "pretome",
        "PreToMe",
        listOf("https://pretome.info"),
        memberSearch(fields = mapOf("incldead" to "1"), imdb = true),
        WebListing(
            "tr",
            "a[href*='details.php?id=']",
            file = "a[href*='download.php']",
            stats = ListingStats(null, "td:nth-child(10)", "td:nth-child(11)"),
            attributeTitle = true,
        ),
        login = LoginForm(null, pinField = "login_pin"),
    ),
    member(
        "revolutiontt",
        "RevolutionTT",
        listOf("https://revott.me"),
        memberSearch(category = "c#", fields = mapOf("incldead" to "1"), imdb = true),
        WebListing(
            "tr",
            ".br_right > a",
            file = "td:nth-child(4) > a",
            stats = ListingStats(null, "td:nth-child(9)", "td:nth-child(10)"),
        ),
        login = passwordLogin,
        categories = mapOf(
            ANIME to "23",
            APPS to "22,1,2",
            BOOKS to "36",
            GAMES to "4,21,16,40,39,35,34",
            MOVIES to "10,20,12,44,11,19",
            AUDIO to "6,8,46,29",
            TV to "43,42,45,41,7",
            XXX to "9,49,47,48",
        ),
    ),
    member(
        "speedcd",
        "SpeedCD",
        listOf("https://speed.cd"),
        Endpoint("/browse/", "q", imdb = true, route = {
            when {
                latest -> "/browse/"

                imdb -> {
                    val suffix = query.airDate ?: query.season?.let { query.episodeText() }
                    val term = if (suffix == null) text else "$text $suffix"
                    "/browse/deep/q/" + term.encodeURLPathPart()
                }

                else -> "/browse/q/$segment"
            }
        }) {},
        WebListing(
            "tr",
            "a[href^='/t/']",
            file = "a[href^='/download/']",
            stats = ListingStats(null, "td:nth-child(8)", "td:nth-child(9)"),
        ),
    ),
    member(
        "torrent-bytes",
        "Torrent Bytes",
        listOf("https://www.torrentbytes.net"),
        memberSearch(category = "c#", fields = mapOf("incldead" to "1"), imdb = true),
        WebListing(
            "tr",
            "td:nth-of-type(2) a:nth-of-type(2)",
            file = "td:nth-of-type(2) a",
            stats = ListingStats(null, "td:nth-child(9)", "td:nth-child(10)"),
        ),
        login = passwordLogin,
        aliases = setOf("torrentbytes"),
        categories = mapOf(
            ANIME to "23",
            APPS to "52,22,1,51",
            TV to "28,37,38,41,33,32",
            GAMES to "50,42,4",
            OTHER to "31",
            MOVIES to "20,12,5,40,19,49,45,46,44",
            AUDIO to "25,48,6,43,34",
            XXX to "39,24,21,9,29",
        ),
    ),
    member(
        "shazbat",
        "Shazbat",
        listOf("https://www.shazbat.tube"),
        Endpoint("/search", "search", ajax = true, referer = "/", follow = ::showPaths) {
            append("search", it.text)
            append("portlet", "true")
        },
        WebListing(
            "tr.eprow",
            "td:nth-of-type(3)",
            info = "a[href^='torrent_info?']",
            file = "a[href^='load_torrent?']",
        ),
        login = LoginForm(null, "/login", fields = mapOf("tv_timezone" to "0")),
        categories = mapOf(TV to ""),
    ),
    member(
        "anidub", "Anidub", listOf("https://tr.anidub.com"),
        Endpoint("/index.php", "story", post = true, route = { "/index.php?do=search" }) {
            append("do", "search")
            append("subaction", "search")
            append("story", it.text)
            append("search_start", "1")
            append("full_search", "1")
            append("result_from", "1")
        },
        WebListing(".searchitem h3, #dle-content .story_h h2", "a"),
        login = LoginForm(null, "/", "login_name", "login_password", mapOf("login" to "submit")),
        detail = Detail(variants = ::animeFiles),
        language = "ru-RU",
        categories = mapOf(ANIME to ""),
        access = ProviderAccess.SEMI_PRIVATE,
    ),
    member(
        "uniotaku", "UniOtaku", listOf("https://tracker.uniotaku.com"),
        Endpoint("/torrents_.php", "search[value]", page = "start") {
            append("draw", "1")
            append("start", it.offset.toString())
            append("length", it.limit.toString())
            append("search[value]", it.text)
            append("search[regex]", "false")
        },
        otakuResults,
        login = LoginForm(null, "/account-login.php"),
        detail = Detail("a[href^='download.php?id=']"),
        categories = mapOf(ANIME to ""),
        access = ProviderAccess.SEMI_PRIVATE,
    ),
)
