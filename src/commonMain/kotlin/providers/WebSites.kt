package torrentsearch.providers

import io.ktor.http.encodeURLPathPart
import torrentsearch.DownloadType.MAGNET
import torrentsearch.DownloadType.TORRENT_FILE
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

internal val webSites = listOf(
    discovery(
        "bigfangroup",
        "BigFANGroup",
        listOf("https://bigfangroup.org", "https://www.freebfg.org"),
        Endpoint("/browse.php", "search", charset = LegacyCharset.CYRILLIC) {
            append("ajax", "1")
            append("search", it.text)
            append("year", if (it.latest) "1" else "0")
            if (!it.latest) {
                append("cat", "0")
                append("incldead", "1")
                append("format", "0")
                append("s", "added")
                append("d", "desc")
            }
        },
        WebListing(
            "table tr",
            "a[href^='details.php?id=']",
            mode = WebLink.DOWNLOAD_PATH,
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                null,
                "img[src='pic/time.png']",
            ),
        ),
        setOf(TORRENT_FILE),
        language = "ru-RU",
    ),
    discovery(
        "megapeer",
        "MegaPeer",
        listOf("https://megapeer.vip"),
        Endpoint("/browse.php", "search", charset = LegacyCharset.CYRILLIC, referer = "/browse.php") {
            append("search", it.text.ifEmpty { it.year })
            for (key in listOf("cat", "stype", "sort", "ascdesc")) append(key, "0")
        },
        WebListing(
            "tr.table_fon",
            "a[href^='/torrent/']",
            file = "a[href^='/download/']",
            stats = ListingStats(
                "td:nth-last-child(2)",
                "td:last-child font:first-of-type",
                "td:last-child font:last-of-type",
                null,
                "td:first-child",
            ),
        ),
        setOf(TORRENT_FILE),
        language = "ru-RU",
        legacyHosts = setOf("megapeer.ru", "alt.megapeer.ru"),
    ),
    discovery(
        "0magnet", "0Magnet", listOf("https://16mag.net"),
        Endpoint("/search", "q") {
            append("q", it.text.ifEmpty { it.year + "." })
        },
        WebListing(
            "table tr",
            "a",
            stats = ListingStats("td.result-meta > div", null, null, null, "div.result-date"),
            matchWords = true,
        ),
        setOf(MAGNET),
        categories = mapOf(XXX to ""),
        language = "zh-CN",
        legacyHosts = setOf("0magnet.com", "9mag.net", "0magnet.co", "13mag.net"),
        detail = Detail(),
    ),
    discovery(
        "52bt",
        "52BT",
        listOf("https://8vney4ul.529075.xyz", "https://9e2bmuve.529076.xyz"),
        Endpoint("/search-", "path", route = {
            "/search-" + (if (latest) year else segment) + "-0-2-1.html?lang=en"
        }) {},
        WebListing(
            "article.resource-card",
            "a[href^='/hash/']",
            mode = WebLink.HASH,
            stats = ListingStats("div.meta span:nth-child(2)", null, null, null, "div.meta span:nth-child(1)"),
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "www.52btbt.icu", "b66htcsm.529075.xyz", "2qvpkvjj.529076.xyz", "kniqgmy2.529075.xyz",
            "h38jny4v.529076.xyz", "0i8durjc.529075.xyz", "ytow713o.529076.xyz", "wk98up47.529075.xyz",
            "8nxcbp6u.529076.xyz", "71zlavfb.529075.xyz", "ft28p1q8.529076.xyz", "ytxwhdnw.529075.xyz",
            "u5m2egbz.529076.xyz", "m31770xb.529075.xyz", "mpm8gwt5.529076.xyz", "4hedkwid.529075.xyz",
            "f108jg09.529076.xyz", "g6dvq6ii.529075.xyz", "rxc3rcm0.529076.xyz", "is290ll2.529075.xyz",
            "xrzocy76.529076.xyz",
        ),
    ),
    discovery(
        "acgrip",
        "ACG.RIP",
        listOf("https://acg.rip"),
        Endpoint("/", "term"),
        WebListing(
            "table tr",
            "td.title > span.title a",
            file = "td.action a",
            stats = ListingStats("td.size", null, null, null, "td.date time"),
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(TV to ""),
        language = "zh-CN",
    ),
    discovery(
        "anisource",
        "AniSource",
        listOf("https://asnet.pw"),
        Endpoint("/", "search"),
        WebListing(
            "div[class^='item']",
            "a[href*='/showprofile/']",
            mode = WebLink.HASH,
            stats = ListingStats("font[color='Black']", null, null, null, "font[color='Black']"),
        ),
        setOf(MAGNET),
        categories = mapOf(ANIME to ""),
    ),
    discovery(
        "blueroms",
        "BlueRoms",
        listOf("https://www.blueroms.ws"),
        Endpoint("/search", "q", page = "page", fixedPageSize = true) {
            append("page", it.page.toString())
            append("q", it.text)
            append("g", "0")
            append("p", "0")
            append("ord", "desc")
            append("at", "date")
        },
        WebListing(
            "div.row > div.col-xs-12",
            "h4.card-title a",
            info = "div.card-footer a",
            stats = ListingStats("p.card-text", null, null),
        ),
        setOf(MAGNET),
        categories = mapOf(GAMES to ""),
        detail = Detail(encodedMagnet = true),
    ),
    discovery(
        "btetree",
        "BT.etree",
        listOf("https://bt.etree.org"),
        Endpoint("/", "searchzzzz") {
            append("searchzzzz", it.text)
            append("cat", "0")
            append("sort", "added")
        },
        WebListing(
            "table[bgcolor='#CCCCCC'] tr",
            "a.details_link",
            file = "a[href^='download.php']",
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-child(8)",
                "td:nth-child(9)",
                "td:nth-child(7)",
                "td:nth-child(5)",
            ),
            matchWords = true,
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(MUSIC to ""),
        legacyHosts = setOf("bt.etree.org"),
    ),
    discovery(
        "btdirectory",
        "BTdirectory",
        listOf(
            "https://btmulu.live",
            "https://www.btmulu.cyou",
            "https://www.btmulu.cfd",
            "https://www.btmulu.help",
            "https://www.btmulu.beauty",
        ),
        Endpoint("/en/search.html", "name", route = { if (latest) "/en/hash-new.html" else "/en/search.html" }) {
            append("name", it.text.replace(' ', '+'))
        },
        WebListing(
            "article.item",
            "h4",
            info = "a[href^='/en/hash/']",
            mode = WebLink.HASH,
            stats = ListingStats("p", null, null, null, "time"),
            matchWords = true,
        ),
        setOf(MAGNET),
        categories = mapOf(OTHER to ""),
        legacyHosts = setOf(
            "www.btmulu.asia",
            "www.btmulu.digital",
            "www.btmulu.pw",
            "www.btmulu.one",
            "btmulu.work",
            "www.btmulu.quest",
        ),
    ),
    discovery(
        "damagnet",
        "DaMagNet",
        listOf("https://damag.net"),
        Endpoint("/", "q", referer = "/") {
            append("q", it.text.ifEmpty { it.year })
            append("wanted", "100")
        },
        WebListing(
            "table.table-striped tr",
            "a",
            stats = ListingStats("span[id^='size']", null, null),
            matchWords = true,
        ),
        setOf(MAGNET),
        categories = mapOf(OTHER to ""),
        detail = Detail(),
    ),
    discovery(
        "dmhy",
        "dmhy",
        listOf("https://share.dmhy.org"),
        Endpoint("/topics/list", "keyword") {
            append("keyword", it.text)
            append("sort_id", "0")
            append("order", "date-desc")
            append("team_id", "0")
        },
        WebListing(
            "table tr",
            "a[href^='/topics/view/']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(6)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(1) span",
            ),
        ),
        setOf(MAGNET),
        language = "zh-TW",
        contentCategories = setOf(ANIME),
    ),
    discovery(
        "ehentai",
        "E-Hentai",
        listOf("https://e-hentai.org"),
        Endpoint("/torrents.php", "search"),
        WebListing(
            "table.itg tr",
            "a[href*='/gallerytorrents.php?gid=']",
            stats = ListingStats(
                "td:nth-child(4)",
                "td:nth-child(5)",
                "td:nth-child(6)",
                "td:nth-child(7)",
                "td:first-child",
            ),
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(ANIME to ""),
        detail = Detail("a[href*='/get/']"),
    ),
    discovery(
        "extratorrent-st",
        "ExtraTorrent.st",
        listOf(
            "https://extratorrent.st",
            "https://extratorrent.ninjaproxy1.com",
            "https://extratorrent.proxyninja.org",
        ),
        Endpoint("/search/", "search", route = { if (latest) "/" else "/search/" }) {
            if (!it.latest) {
                append("search", it.text)
                append("srt", "added")
                append("order", "desc")
                append("new", "1")
                append("x", "0")
                append("y", "0")
            }
        },
        WebListing(
            "tr[class^='tl']",
            "a[href^='/torrent/']",
            stats = ListingStats(
                "td:nth-last-of-type(4)",
                "td.sy, td.sn",
                "td.ly, td.ln",
                null,
                "td:nth-last-of-type(5)",
            ),
            matchWords = true,
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "extratorrent.mrunblock.bond",
            "extratorrent.nocensor.cloud",
            "extratorrent.unblockit.download",
            "extratorrent.proxyninja.net",
        ),
    ),
    discovery(
        "filemood",
        "FileMood",
        listOf("https://filemood.com"),
        Endpoint("/result", "q", referer = "/") {
            append("q", if (it.latest) "" else it.text + " in:title")
        },
        WebListing(
            "table tr",
            "a",
            mode = WebLink.HASH,
            stats = ListingStats("td.dn-size", "td.dn-status", "td.dn-status"),
            attributeTitle = true,
        ),
        setOf(MAGNET),
        categories = mapOf(OTHER to ""),
    ),
    discovery(
        "freejavtorrent",
        "Free JAV Torrent",
        listOf("https://www.freejavtorrent.com"),
        Endpoint("/s.php", "search", route = { if (latest) "/" else "/s.php" }) {
            if (!it.latest) append("search", it.text)
        },
        WebListing("div.image-wrapper", "a.overlay"),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(XXX to ""),
        detail = Detail("a.download-button", intermediate = "/dl.php?t="),
    ),
    discovery(
        "kickasstorrents-to",
        "kickasstorrents.to",
        listOf(
            "https://kickass.torrentbay.st",
            "https://kickass.torrentsbay.org",
            "https://kickasstorrents.ninjaproxy1.com",
            "https://kickasstorrents.proxyninja.org",
        ),
        Endpoint("/search/", "q", route = { if (latest) "/17/all/" else "/search/" }) {
            if (!it.latest) append("q", it.text)
        },
        WebListing(
            "table.data tr",
            "a.cellMainLink",
            stats = ListingStats("td:nth-child(2)", "td:nth-child(5)", "td:nth-child(6)", null, "td.timeago"),
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "kat.root.yt",
            "kickasstorrents.abcproxy.org",
            "kickasstorrents.to",
            "kickasstorrent.cr",
            "katcr.to",
            "www.kickasstorrents.do",
            "kickasstorrents.unblockninja.com",
            "kickasstorrents.proxyninja.net",
        ),
    ),
    discovery(
        "kickasstorrents-ws",
        "kickasstorrents.ws",
        listOf(
            "https://kickass.ws", "https://kickasstorrents.bz", "https://kkickass.com", "https://kkat.net",
            "https://kick4ss.com", "https://kickasst.net", "https://kickasstorrents.id", "https://thekat.cc",
            "https://kattracker.com",
        ),
        Endpoint("/usearch/", "path", route = {
            (if (latest) "/new/" else "/usearch/$segment/") + "?field=time_add&sorder=desc"
        }) {},
        WebListing(
            "table.data tr[id]",
            "a[class='cellMainLink']",
            file = "td:nth-child(1) > div > a[data-download]",
            mode = WebLink.REDIRECT,
            stats = ListingStats("td:nth-child(2)", "td:nth-child(4)", "td:nth-child(5)", null, "td:nth-child(3)"),
        ),
        setOf(MAGNET, TORRENT_FILE),
        legacyHosts = setOf(
            "kickass.gg", "katcr.io", "thekat.nz", "thekat.se", "kat.how", "kat.li", "katcr.to",
            "kickasstorrent.cr", "kickasstorrents.unblockninja.com", "kickass-kat.com", "kickass.sh",
            "kickasshydra.dev",
        ),
    ),
    discovery(
        "limetorrents",
        "LimeTorrents",
        listOf(
            "https://www.limetorrents.fun",
            "https://limetorrents.ninjaproxy1.com",
            "https://limetorrents.proxyninja.org",
            "https://limetorrents.torrentbay.st",
            "https://limetorrents.torrentsbay.org",
        ),
        Endpoint("/search/all/", "path", route = {
            if (latest) "/latest100" else "/search/all/$segment/date/1/"
        }) {},
        WebListing(
            ".table2 tr[bgcolor]",
            "div.tt-name > a[href^='/']",
            stats = ListingStats("td:nth-child(3)", ".tdseed", ".tdleech", null, "td:nth-child(2)"),
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "limetorrents.mrunblock.bond",
            "limetorrents.nocensor.cloud",
            "limetorrents.abcproxy.org",
            "limetorrents.unblockit.download",
            "www.limetorrents.lol",
            "limetorrents.unblockninja.com",
            "limetorrents.proxyninja.net",
        ),
        detail = Detail(),
    ),
    discovery(
        "linuxtracker",
        "LinuxTracker",
        listOf("https://linuxtracker.org"),
        Endpoint("/torrents/", "q"),
        WebListing(
            "table.torrent-table tr",
            "a.torrent-name",
            mode = WebLink.HASH,
            stats = ListingStats("td:nth-child(4)", "td.seeds", "td.leeches", "td:last-child", "td:nth-child(3)"),
        ),
        setOf(MAGNET),
        categories = mapOf(APPS to ""),
    ),
    discovery(
        "magnetcat",
        "Magnet Cat",
        listOf(
            "https://magnetcatcat.com",
            "https://clmclm.com",
            "https://u7ngg047.8800591.xyz",
            "https://iwnczqz9.8800592.xyz",
            "https://k1dmgrpo.8800593.xyz",
            "https://i5s2o6zc.8800594.xyz",
        ),
        Endpoint("/search-", "path", route = {
            "/search-" + (if (latest) year else segment) + "-0-2-1.html"
        }) {},
        WebListing(
            "article.zsky-result-row",
            "a[href^='/hash/']",
            mode = WebLink.HASH,
            stats = ListingStats(
                "div.zsky-result-meta span:nth-child(2)",
                null,
                null,
                null,
                "div.zsky-result-meta span:nth-child(1)",
            ),
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "h1nce2b5.8800591.xyz", "oxcz5mr1.8800592.xyz", "lv5rtav0.8800593.xyz", "ypbxaab6.8800594.xyz",
            "zcl69txv.8800591.xyz", "mnoc5g40.8800592.xyz", "vvxtg2gy.8800593.xyz", "1x3f6jqi.8800594.xyz",
            "18lryceh.8800591.xyz", "kkx5zcmu.8800592.xyz", "ibt72otb.8800593.xyz", "rag60oy1.8800594.xyz",
            "b6aidhan.8800591.xyz", "0ayvvwct.8800592.xyz", "sby3uegc.8800593.xyz", "70e0xqab.8800594.xyz",
            "5tyib0j0.8800591.xyz", "rxp35fpe.8800592.xyz", "8byg6vf0.8800593.xyz", "o4vpt0sw.8800594.xyz",
            "5vv5ha0z.8800591.xyz", "8ggojnwu.8800592.xyz", "e8zdvd91.8800593.xyz", "zr2pgx8x.8800594.xyz",
            "9gwf1eio.8800591.xyz", "s215j3wt.8800592.xyz", "blra74eg.8800593.xyz", "xjlv7dn5.8800594.xyz",
            "n2cklec9.8800591.xyz", "6p3fzz7t.8800592.xyz", "dbjh7j5s.8800593.xyz", "9564k96l.8800594.xyz",
        ),
    ),
    discovery(
        "magnetdownload",
        "MagnetDownload",
        listOf("https://www.magnetdownload.com"),
        Endpoint("/search/", "path", route = {
            "/search/" + (if (latest) year else segment) + "/"
        }) {},
        WebListing(
            "tr > td.x-item",
            "a",
            stats = ListingStats("div.tail", null, null, "div.tail", "span.ctime"),
            attributeTitle = true,
        ),
        setOf(MAGNET),
        categories = mapOf(OTHER to ""),
        detail = Detail(hashApi = "/api/json_info"),
    ),
    discovery(
        "mikan",
        "Mikan",
        listOf("https://mikanani.me"),
        Endpoint("/Home/Search", "searchstr", route = { if (latest) "/Home/Classic" else "/Home/Search" }) {
            if (!it.latest) append("searchstr", it.text)
        },
        WebListing(
            "table.table-striped tr",
            "a[href^='/Home/Episode/']",
            file = "a[href^='/Download/']",
            mode = WebLink.CLIPBOARD,
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(ANIME to ""),
        language = "zh-CN",
    ),
    discovery(
        "mixtapetorrent",
        "MixtapeTorrent",
        listOf(legacyHttp("www.mixtapetorrent.com")),
        Endpoint("/search/node/", "path", route = {
            "/search/node/" + (if (latest) "2020" else segment) + "%20type:story"
        }) {},
        WebListing(
            "dl.search-results > dt, dl.search-results > dd",
            "a",
            stats = ListingStats(null, null, null, null, "p.search-info"),
            paired = true,
            matchWords = true,
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(AUDIO to ""),
        detail = Detail("table#attachments tr.odd td a"),
    ),
    discovery(
        "mypornclub",
        "MyPornClub",
        listOf("https://myporn.club"),
        Endpoint("/s/", "path", route = {
            if (latest) "/ts" else "/s/" + segment.replace("%20", "-")
        }) {},
        WebListing(
            "div.torrents_list > div.torrent_element",
            "a[href^='/t/']",
            stats = ListingStats(
                "div.torrent_element_info span:nth-child(4)",
                "div.torrent_element_info span:nth-child(10)",
                "div.torrent_element_info span:nth-child(12)",
                "div.torrent_element_info span:nth-child(8)",
                "div.torrent_element_info span:nth-child(2)",
            ),
            matchWords = true,
        ),
        setOf(MAGNET),
        categories = mapOf(XXX to ""),
        detail = Detail(),
    ),
    discovery(
        "nipponsei",
        "Nipponsei",
        listOf("https://nipponsei.minglong.org"),
        Endpoint("/index.php", "search") {
            append("section", "Tracker")
            append("search", it.text)
        },
        WebListing(
            "tr.odd, tr.even",
            "a",
            file = "a",
            stats = ListingStats("td.bytes", "td:nth-child(2)", "td:nth-child(3)", "td.number", "td.date"),
            latestStats = ListingStats("td.bytes", "td:nth-child(4)", "td:nth-child(5)", "td.number", "td.date"),
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(AUDIO to ""),
    ),
    discovery(
        "onejav",
        "OneJAV",
        listOf("https://onejav.com"),
        Endpoint("/search/", "path", route = {
            if (latest) "/new" else "/search/$segment"
        }) {},
        WebListing(
            "div.mb-3",
            "a[href^='/torrent/']",
            file = "a[href*='/download/']",
            stats = ListingStats("span.is-size-6", null, null, null, "p.is-6 > a"),
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(XXX to ""),
    ),
    discovery(
        "pornxlab", "PornXLab", listOf("https://www.pornxlab.com"),
        Endpoint("/s.php", "search", route = { if (latest) "/" else "/s.php" }) {
            if (!it.latest) append("search", it.text)
        },
        WebListing(
            "div.image-wrapper",
            "a.overlay",
            stats = ListingStats("span.size", null, null),
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(XXX to ""),
        legacyHosts = setOf("www.ptorrents.com"),
        detail = Detail("a.download-button", intermediate = "/dl.php?t="),
    ),
    discovery(
        "postman",
        "Postman",
        listOf(legacyHttp("tracker2.postman.i2p")),
        Endpoint("/index.php", "search") {
            append("view", "Main")
            append("search", it.text)
            append("category", "-1")
            append("orderby", "1")
            append("lastactive", "-1")
            append("lang", "-1")
        },
        WebListing(
            "table#torrentView tr",
            "td.torrentname a",
            file = "a[href^='index.php?action=Download&id=']",
            stats = ListingStats("span.size", "span.swarm", "span.swarm", "span.badge.downloadcount", "td.added"),
            attributeTitle = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
    ),
    discovery(
        "rutor",
        "RuTor",
        listOf("https://rutor.info", "https://rutor.is", legacyHttp("6tor.org")),
        Endpoint("/search/", "path", imdb = true, route = {
            when {
                latest -> "/"
                imdb -> "/search/0/0/010/0/$segment"
                else -> "/search/0/0/100/0/$segment/"
            }
        }) {},
        WebListing(
            "tr",
            "td:nth-of-type(2) a[href^='/torrent/']",
            file = "a.downgif",
            stats = ListingStats(null, "td span.green", "td span.red", null, "td:nth-of-type(1)"),
        ),
        setOf(MAGNET, TORRENT_FILE),
        language = "ru-RU",
        legacyHosts = setOf(
            "rutor.uk-unblock.xyz", "rutor.ind-unblock.xyz", "rutor.unblocked.bar", "rutor.proxyportal.pw",
            "rutor.uk-unblock.pro", "rutor.root.yt", "rutor.unblocked.rest", "rutor.unblocked.monster",
            "rutor.mrunblock.bond", "rutor.nocensor.cloud", "new-rutor.org", "rutor.info", "rutor.is",
        ),
    ),
    discovery(
        "sexypics",
        "Sexy-Pics",
        listOf("https://www.sexy-pics.us"),
        Endpoint("/", "path", route = {
            if (latest) "/browse/all/age/desc/" else "/" + text.take(1).encodeURLPathPart() + "/$segment/age/desc/"
        }) {},
        WebListing(
            "tr",
            "td.n a",
            stats = ListingStats("td:nth-child(6)", "td.s", "td.l", null, "td:nth-child(3)"),
            attributeTitle = true,
        ),
        setOf(MAGNET),
        categories = mapOf(XXX to ""),
    ),
    discovery(
        "shanaproject",
        "Shana Project",
        listOf("https://www.shanaproject.com"),
        Endpoint("/search/", "title") {
            append("title", it.text)
            append("subber", "")
            append("sort", "date")
            append("dir", "Descending")
        },
        WebListing(
            "div.release_block",
            "div.release_original_text",
            info = "a[href^='/series/']",
            file = "a.release_download",
            stats = ListingStats("div.release_size", null, null),
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(ANIME to ""),
    ),
    discovery(
        "sukebeinyaasi",
        "sukebei.nyaa.si",
        listOf("https://sukebei.nyaa.si", "https://sukebei.nyaa.wiki"),
        Endpoint("/", "q") {
            append("q", it.text)
            append("f", "0")
            append("c", "0")
            append("s", "id")
            append("o", "desc")
        },
        WebListing(
            "tr.default,tr.danger,tr.success",
            "td:nth-child(2) a:last-of-type",
            file = "td:nth-child(3) a[href$='.torrent']",
            stats = ListingStats(
                "td:nth-child(4)",
                "td:nth-child(6)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(5)",
            ),
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(XXX to ""),
        legacyHosts = setOf("sukebei.nyaa.lol", "sukebei.nyaa.mom"),
    ),
    discovery(
        "tokyotosho",
        "Tokyo Toshokan",
        listOf(
            "https://www.tokyotosho.info",
            "https://www.tokyotosho.se",
            "https://tokyo-tosho.net",
        ),
        Endpoint("/search.php", "terms", route = { if (latest) "/index.php" else "/search.php" }) {
            append("terms", it.text)
            append("cat", "0")
        },
        WebListing(
            "table.listing tr.category_0, table.listing tr.category_0 + tr",
            "td.desc-top a[type='application/x-bittorrent']",
            info = "a[href^='details.php?id=']",
            file = "td.desc-top a[type='application/x-bittorrent']",
            stats = ListingStats(
                "td.desc-bot",
                "td.stats > span:nth-child(1)",
                "td.stats > span:nth-child(2)",
                null,
                "td.desc-bot",
            ),
            paired = true,
            matchWords = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
        legacyHosts = setOf(
            "tokyotosho.proxyportal.fun", "tokyotosho.uk-unblock.xyz", "tokyotosho.ind-unblock.xyz",
            "tokyotosho.unblocked.bar", "tokyotosho.proxyportal.pw", "tokyotosho.uk-unblock.pro",
            "tokyotosho.unblocked.rest", "tokyotosho.unblocked.monster", "tokyotosho.mrunblock.bond",
            "tokyotosho.nocensor.cloud",
        ),
        contentCategories = setOf(ANIME),
    ),
    discovery(
        "torrentby", "torrent.by", listOf("https://torrent.by"),
        Endpoint("/search/", "search", route = { if (latest) "/today/" else "/search/" }) {
            if (!it.latest) append("search", it.text)
            if (!it.latest) append("category", "0")
        },
        WebListing(
            "tr[class^='ttable_col']",
            "td:nth-child(3) a",
            file = "a.dwnld",
            stats = ListingStats("td:nth-child(5)", "font[color='green']", "font[color='red']"),
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(OTHER to ""),
        language = "ru-RU",
        legacyHosts = setOf("torrent.by"),
    ),
    discovery(
        "torrent9", "Torrent9", listOf("https://www7.torrent9.to"),
        Endpoint("/search_torrent/", "path", route = {
            if (latest) "/home/" else "/search_torrent/$segment.html"
        }) {},
        WebListing(
            "table.table-striped tr",
            "td:nth-child(1) a",
            stats = ListingStats("td:nth-child(3)", "td:nth-child(4)", "td:nth-child(5)"),
            latestStats = ListingStats("td:nth-child(2)", "td:nth-child(3)", "td:nth-child(4)"),
            matchWords = true,
        ),
        setOf(MAGNET),
        language = "fr-FR",
        legacyHosts = setOf(
            "www.torrent9.pl", "www.torrent9.fi", "www.torrent9.is", "torrent9.li", "www.oxtorrent.me",
            "www.torrent9.gg", "www.torrent9.fm", "torrent9.se", "www.torrent9.se", "ww1.torrent9.fm",
            "www.torrent9.zone", "torrent9.to", "ww2.torrent9.to", "www5.torrent9.to", "www.torrent9.club",
            "www6.torrent9.to", "torrent9.la",
        ),
        detail = Detail(),
    ),
    discovery(
        "torrentbyte",
        "TorrentByte",
        listOf("https://torrentbyte.cc"),
        Endpoint("/", "q"),
        WebListing(
            "table tr",
            "td:nth-child(1)",
            info = "a[href^='?view=']",
            stats = ListingStats("td:nth-child(3)", null, null, null, "td:nth-child(5)"),
            attributeTitle = true,
        ),
        setOf(MAGNET),
    ),
    discovery(
        "torrentdownload",
        "TorrentDownload",
        listOf("https://www.torrentdownload.info"),
        Endpoint("/searchd", "q", route = { if (latest) "/" else "/searchd" }) {
            if (!it.latest) append("q", it.text)
        },
        WebListing(
            "table.table2 tr",
            "div.tt-name > a[href^='/']",
            stats = ListingStats("td:nth-child(3)", "td.tdseed", "td.tdleech", null, "td:nth-child(2)"),
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "torrentdownload.mrunblock.bond",
            "torrentdownload.nocensor.cloud",
            "torrentdownload.unblockit.download",
        ),
        detail = Detail(),
    ),
    discovery(
        "torrentdownloads",
        "Torrent Downloads",
        listOf(
            "https://www.torrentdownloads.pro",
            "https://torrentdownloads.ninjaproxy1.com",
            "https://torrentdownloads.proxyninja.org",
        ),
        Endpoint("/search/", "search") {
            append("s_cat", "0")
            append("search", it.text.ifEmpty { it.year })
        },
        WebListing(
            "div.inner_container > div",
            "p:nth-child(1) > a",
            info = "p:nth-child(1) > a[href^='/torrent/']",
            stats = ListingStats("span:nth-child(5)", "span:nth-child(4)", "span:nth-child(3)"),
            attributeTitle = true,
        ),
        setOf(MAGNET),
        legacyHosts = setOf(
            "www.torrentdownloads.me",
            "www.torrentdownloads.info",
            "torrentdownloads.mrunblock.bond",
            "torrentdownloads.nocensor.cloud",
            "torrentdownloads.unblockit.download",
            "torrentdownloads.unblockninja.com",
            "torrentdownloads.proxyninja.net",
        ),
        detail = Detail(),
    ),
    discovery(
        "torrentkitty",
        "TorrentKitty",
        listOf(
            "https://www.torrentkitty.cam", "https://www.torrentkitty.ink", "https://www.torrentkitty.io",
            "https://www.torrentkitty.vip", "https://www.torrentkitty.app", "https://www.torrentkitty.red",
            "https://www.torrentkitty.lol", "https://www.torrentkitty.best", "https://www.torrentkitty.tv",
            "https://torkitty.com",
        ),
        Endpoint("/search/", "path", route = {
            "/search/" + (if (latest) year else segment) + "/"
        }) {},
        WebListing(
            "table#archiveResult tr",
            "td.name",
            info = "td.action a",
            stats = ListingStats("td.size", null, null, null, "td.date"),
        ),
        setOf(MAGNET),
        categories = mapOf(OTHER to ""),
        legacyHosts = setOf("www.torrentkitty.se"),
    ),
    discovery(
        "torrentproject2", "TorrentProject2", listOf("https://torrentproject.cc"),
        Endpoint("/", "t", route = { if (latest) "/browse" else "/" }) {
            if (!it.latest) {
                append("t", it.text)
                append("orderby", "latest")
            }
        },
        WebListing(
            "#similarfiles div",
            "span > a",
            stats = ListingStats("span:nth-child(5)", "span:nth-child(2)", "span:nth-child(3)"),
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(OTHER to ""),
        legacyHosts = setOf(
            "torrentproject2.se",
            "torrentproject2.com",
            "torrentproject.torrentbay.st",
            "torrentproject2.net",
            "torrentproject2.org",
            "torrentproject.info",
            "torrentproject.biz",
            "torrentproject.xyz",
        ),
        detail = Detail("#download div:nth-child(2) > div:nth-child(1) > a", parameter = "url"),
    ),
    discovery(
        "torrentsome", "Torrentsome", listOf("https://torrentsome276.com"),
        Endpoint("/search/index", "keywords", page = "page", fixedPageSize = true) {
            append("page", it.page.toString())
            append("keywords", it.text.ifEmpty { it.year })
            append("search_type", "0")
            append("order", "time")
        },
        WebListing(
            "div.topic-item",
            "a[href^='/v/']",
            stats = ListingStats("div:nth-last-child(2)", null, null, null, "div:last-child"),
            attributeTitle = true,
            matchWords = true,
        ),
        setOf(MAGNET),
        language = "ko-KR",
        legacyHosts = setOf(
            "torrentsome261.com", "torrentsome262.com", "torrentsome263.com", "torrentsome264.com",
            "torrentsome265.com", "torrentsome266.com", "torrentsome267.com", "torrentsome268.com",
            "torrentsome269.com", "torrentsome270.com", "torrentsome271.com", "torrentsome272.com",
            "torrentsome273.com", "torrentsome274.com", "torrentsome275.com",
        ),
        detail = Detail(),
    ),
    discovery(
        "torrenttip", "Torrenttip", listOf("https://torrenttip256.top"),
        Endpoint("/search", "q", page = "page", fixedPageSize = true) {
            append("page", it.page.toString())
            append("q", it.text.ifEmpty { it.year })
            append("sort", "time")
        },
        WebListing(
            "ul.page-list > li",
            "a[href$='.html'][title]",
            stats = ListingStats(null, null, null, null, "div:nth-child(3)"),
            attributeTitle = true,
            matchWords = true,
        ),
        setOf(MAGNET),
        language = "ko-KR",
        legacyHosts = setOf(
            "torrenttip241.top", "torrenttip242.top", "torrenttip243.top", "torrenttip244.top",
            "torrenttip245.top", "torrenttip246.top", "torrenttip247.top", "torrenttip248.top",
            "torrenttip249.top", "torrenttip250.top", "torrenttip251.top", "torrenttip252.top",
            "torrenttip253.top", "torrenttip254.top", "torrenttip255.top",
        ),
        detail = Detail("div.p-2", hashText = true),
    ),
    discovery(
        "u3c3",
        "U3C3",
        listOf(
            "https://u3c3.com",
            "https://u001.25img.com",
            "https://u002.25img.com",
            "https://u003.25img.com",
            "https://u3c3u3c3.u3c3u3c3u3c3.com",
        ),
        Endpoint("/", "search") {
            append("search2", if (it.latest) "" else "eelja3lfe1a1")
            append("search", it.text)
        },
        WebListing(
            "table.torrent-list tr",
            "a[href^='/view?id=']",
            file = "a[href^='/torrent/']",
            stats = ListingStats("td:nth-child(4)", null, null, null, "td:nth-child(5)"),
            matchWords = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
        language = "zh-CN",
        legacyHosts = setOf("u3c3.in", "a.u3c3.life", "m0m0m0m.mnmnmnmnmn.com", "m0m0m1m.mnmnmnmnmn.com"),
        contentCategories = setOf(XXX),
    ),
    discovery(
        "uindex",
        "Uindex",
        listOf("https://uindex.org"),
        Endpoint("/search.php", "search") {
            append("search", it.text)
            append("c", "0")
        },
        WebListing(
            "table.uk-table tr",
            "a[href^='/details.php?id=']",
            stats = ListingStats("td.c-size", "td.c-seed", "td.c-leech", null, "td.c-age > time"),
        ),
        setOf(MAGNET),
    ),
    discovery(
        "vsthouse", "VSTHouse", listOf("https://vsthouse.ru"),
        Endpoint("/search", "q") {
            append("q", it.text.ifEmpty { it.year })
            append("m", "load")
            append("t", "0")
        },
        WebListing(
            "table.eBlock",
            "div.eTitle a",
            stats = ListingStats(null, null, null, null, "div.eDetails"),
            matchWords = true,
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(APPS to ""),
        language = "ru-RU",
        legacyHosts = setOf("vsthouse.ru", "vsthouse.org"),
        detail = Detail(titlePrefix = "Скачать:"),
    ),
    discovery(
        "world-torrent", "World-torrent",
        listOf(
            "https://www.darkfox8.cc",
            "https://www.vidlox.mom",
            "https://www.wikibox.mom",
            "https://www.sharkibox.mom",
            "https://www.worldivx.mom",
            "https://www.workino.mom",
            "https://www.oxtorrent8.cc",
            "https://www.torrent911.mom",
        ),
        Endpoint("/recherche/", "path", route = {
            if (latest) "/derniers" else "/recherche/$segment"
        }) {},
        WebListing(
            "table.table tr",
            "a[href^='/detail/']",
            stats = ListingStats(
                "td:nth-child(3)",
                "td:nth-child(4)",
                "td:nth-child(5)",
                "td:nth-child(6)",
                "td:nth-child(7)",
            ),
        ),
        setOf(MAGNET),
        language = "fr-FR",
        legacyHosts = setOf(
            "www.torrent-site.my", "www.torrent-p2p.my", "www.protege-liens.net", "www.torrent.onl",
            "www.site-torrent.com", "www.rantop.my", "www.torrent-site.com", "www.rantop.org",
            "www.site-torrent.cc", "www.torrent-p2p.cc", "www.rantop.xyz", "www.torrent-site.cc", "ww1.fit",
            "darkfox.store", "www-darkfox.officiel.cc", "www.darkfox.cc", "www.darkfox4.cc", "www.darkfox6.cc",
            "darkfox.proxy-site.cc", "darkfox.proxy-site2.cc", "ww1-darkfox.officiel.pw", "ww1.darkfox.run",
            "ww1-darkfox.officiel.cc", "ww2-darkfox.officiel.cc", "ww3-darkfox.officiel.cc",
            "ww4-darkfox.officiel.cc", "www.darkfox.ws", "vidlox.ws", "vidlox.store", "www-vidlox.officiel.cc",
            "www.vidlox6.cc", "www.vidlox7.cc", "vidlox.proxy-site.cc", "vidlox.proxy-site2.cc",
            "ww1-vidlox.officiel.pw", "ww1.vidlox.run", "ww1-vidlox.officiel.cc", "ww2-vidlox.officiel.cc",
            "ww3-vidlox.officiel.cc", "ww4-vidlox.officiel.cc", "www.vidlox.ws", "wikibox.ws", "wikibox.store",
            "www-wikibox.officiel.cc", "www.wikibox3.cc", "www.wikibox4.cc", "wikibox.proxy-site.cc",
            "wikibox.proxy-site2.cc", "ww1-wikibox.officiel.pw", "ww1.wikibox.run", "ww1-wikibox.officiel.cc",
            "ww2-wikibox.officiel.cc", "ww3-wikibox.officiel.cc", "ww4-wikibox.officiel.cc", "www.wikibox.ws",
            "sharkibox.store", "www-sharkibox.officiel.cc", "www.sharkibox1.cc", "www.sharkibox.cc",
            "sharkibox.proxy-site.cc", "sharkibox.proxy-site2.cc", "ww1-sharkibox.officiel.pw",
            "ww1.sharkibox.run", "ww1-sharkibox.officiel.cc", "ww2-sharkibox.officiel.cc",
            "ww3-sharkibox.officiel.cc", "ww4-sharkibox.officiel.cc", "sharkibox.officiel.cc", "www.sharkibox.ws",
            "worldivx.ws", "worldivx.store", "www-worldivx.officiel.cc", "www.worldivx1.cc", "www.worldivx.cc",
            "worldivx.proxy-site.cc", "worldivx.proxy-site2.cc", "ww1-worldivx.officiel.pw", "ww1.worldivx.run",
            "ww1-worldivx.officiel.cc", "ww2-worldivx.officiel.cc", "ww3-worldivx.officiel.cc",
            "ww4-worldivx.officiel.cc", "www.worldivx.ws", "workino.ws", "workino.store",
            "www-workino.officiel.cc", "workino.run", "ww1-workino.officiel.cc", "www.workino.cc",
            "workino.proxy-site.cc", "workino.proxy-site2.cc", "ww1-workino.officiel.pw", "ww1.workino.run",
            "ww2-workino.officiel.cc", "ww3-workino.officiel.cc", "ww4-workino.officiel.cc", "www.workino.ws",
            "oxtorrent.ml", "oxtorrent.store", "www-oxtorrent.officiel.cc", "www.oxtorrent5.ws",
            "www.oxtorrent2.my", "oxtorrent.proxy-site.cc", "oxtorrent.proxy-site2.cc",
            "ww1-oxtorrent.officiel.pw", "ww1.oxtorrent.run", "ww1-oxtorrent.officiel.cc",
            "ww2-oxtorrent.officiel.cc", "ww3-oxtorrent.officiel.cc", "ww4-oxtorrent.officiel.cc",
            "www.oxtorrent.ws", "torrent911.store", "www-torrent911.officiel.cc", "torrent911.run",
            "ww1-torrent911.officiel.cc", "www.torrent911.wiki", "www.torrent911.store",
            "torrent911.proxy-site.cc", "torrent911.proxy-site2.cc", "ww1-torrent911.officiel.pw",
            "ww1.torrent911.run", "ww2-torrent911.officiel.cc", "ww3-torrent911.officiel.cc",
            "ww4-torrent911.officiel.cc", "www.torrent911.pw",
        ),
        detail = Detail(),
    ),
    discovery(
        "xxxclub",
        "XXXClub",
        listOf("https://xxxclub.to", "https://xxxclub.cc", "https://xxxclub.me"),
        Endpoint("/torrents/search/all/", "path", route = {
            if (latest) "/torrents/browse/all/" else "/torrents/search/all/$segment"
        }) {},
        WebListing(
            "div.browsetableinside > ul > li",
            "a[href^='/torrents/details/']",
            stats = ListingStats("span.siz", "span.see", "span.lee", null, "span.adde"),
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(XXX to ""),
        detail = Detail("a[href*='/torrents/download/'], a[href^='magnet:?']"),
    ),
    discovery(
        "xxxtor", "xxxtor", listOf("https://xxxtor.com"),
        Endpoint("/b.php", "search") {
            append("search", it.text.ifEmpty { it.year })
        },
        WebListing(
            "table tr.gai",
            "a[href^='/torrent/']",
            file = "a[href^='/download/']",
            stats = ListingStats(
                "td:nth-of-type(3)",
                "td:last-of-type span:first-of-type",
                "td:last-of-type span:last-of-type",
                null,
                "td:first-of-type",
            ),
            matchWords = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(XXX to ""),
        language = "ru-RU",
        legacyHosts = setOf("xxxtor.org", "xxxtor.info"),
    ),
    discovery(
        "anidex",
        "AniDex",
        listOf("https://anidex.info"),
        Endpoint("/", "q", category = "id") {
            append("page", "search")
            append("s", "upload_timestamp")
            append("o", "desc")
            append("group_id", "0")
            append("q", it.text)
            if (it.category.isNotEmpty()) append("id", it.category)
        },
        WebListing(
            "div#content table tr",
            "td:nth-child(3) span",
            info = "td:nth-child(3) a",
            file = "a[href^='/dl/']",
            stats = ListingStats(
                "td:nth-child(7)",
                "td:nth-child(9)",
                "td:nth-child(10)",
                "td:nth-child(11)",
                "td:nth-child(8)",
            ),
            attributeTitle = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(
            ANIME to "1,2,3,4,5",
            BOOKS to "6",
            COMICS to "7,8",
            MUSIC to "9,10,11",
            GAMES to "12",
            APPS to "13",
            XXX to "14,15",
            OTHER to "16",
        ),
    ),
)
