package torrentsearch.providers

import torrentsearch.DownloadType.MAGNET
import torrentsearch.DownloadType.TORRENT_FILE
import torrentsearch.ProviderAccess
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

internal val blogSites = listOf(
    discovery(
        "crackingpatching",
        "CrackingPatching",
        listOf("https://crackingpatching.com"),
        wordpress(),
        WebListing("article.post-entry", "h2 > a", matchWords = true),
        setOf(MAGNET),
        detail = Detail(),
        contentCategories = setOf(APPS),
    ),
    discovery(
        "crnaberza", "CrnaBerza", listOf("https://www.crnaberza.com"),
        Endpoint("/t/", "search", category = "category[]") { request ->
            append("search", request.text)
            append("sort", "added")
            append("dir", "desc")
            if (request.category.isNotEmpty()) request.category.split(',').forEach { append("category[]", it) }
        },
        WebListing(
            "table.min-w-full tr",
            "a[href*='/td/']",
            file = "a[href*='/download/']",
            stats = ListingStats(
                "td:nth-of-type(6)",
                "td:nth-of-type(7)",
                "td:nth-of-type(8)",
                null,
                "td:nth-of-type(4)",
            ),
            attributeTitle = true,
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(
            MOVIES to "64,83,84,52,73,29,61,65,82,37,20,48,54", TV to "80,62,38,78,75,30,77,34",
            MUSIC to
                "58,5,39,59,57",
            APPS to "79,49", GAMES to "50", BOOKS to "44", AUDIO to "46", COMICS to "45",
            OTHER to
                "28",
            DOCUMENTARIES to "43", XXX to "60,63",
        ),
        language = "sr-SP",
        aliases = setOf("crnaberza2fa"),
        access = ProviderAccess.PRIVATE,
        login = LoginForm(
            "/prijava/",
            "/prijava/",
            selector = "form#crna-login-form",
            useAction = true,
            fields = mapOf("rememberme" to "1", "_wp_http_referer" to "/prijava/"),
        ),
        legacyHosts = setOf("www.crnaberza.com"),
    ),
    discovery(
        "ebookbay",
        "EBookBay",
        listOf("https://ebb.la"),
        wordpress(),
        WebListing(
            "div#content > div.poststuff, div#content > div.entry",
            "div.postname a",
            info = "a.detail",
            paired = true,
            matchWords = true,
        ),
        setOf(MAGNET),
        legacyHosts = setOf("ebb.la"),
        detail = Detail("td", hashText = true),
        contentCategories = setOf(BOOKS, AUDIOBOOKS, COMICS),
    ),
    discovery(
        "mactorrentsdownload",
        "Mac Torrents Download",
        listOf("https://www.torrentmac.net"),
        wordpress(),
        WebListing(
            "article[id^='post-'][class*='type-post']",
            "a",
            stats = ListingStats(null, null, null, null, "time"),
            attributeTitle = true,
            matchWords = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
        detail = Detail("a.download-btn"),
        contentCategories = setOf(APPS),
    ),
    discovery(
        "plugintorrent",
        "plugintorrent",
        listOf("https://plugintorrent.com"),
        wordpress(sorted = true),
        WebListing(
            "article",
            ".entry-title",
            info = ".entry-title > a",
            stats = ListingStats(null, null, null, null, "span.date"),
            matchWords = true,
        ),
        setOf(MAGNET),
        categories = mapOf(APPS to ""),
        detail = Detail(),
    ),
    discovery(
        "pornrips",
        "PornRips",
        listOf("https://pornrips.to"),
        wordpress(),
        WebListing(
            "article",
            ".entry-title",
            info = ".entry-title > a",
            stats = ListingStats("p", null, null, null, "time"),
            matchWords = true,
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(XXX to ""),
        detail = Detail("a[href*='/torrents/']"),
    ),
    discovery(
        "vstorrent",
        "VSTorrent",
        listOf("https://vstorrent.org"),
        wordpress(sorted = true),
        WebListing(
            "article",
            ".entry-title",
            info = ".entry-title > a",
            stats = ListingStats(null, null, null, null, "span.date"),
            matchWords = true,
        ),
        setOf(MAGNET),
        categories = mapOf(APPS to ""),
        detail = Detail(),
    ),
    discovery(
        "vsttorrents", "VST Torrentz", listOf("https://vsttorrentz.net"),
        wordpress(),
        WebListing(
            "article",
            ".entry-title",
            info = ".entry-title > a",
            matchWords = true,
        ),
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(APPS to ""),
        legacyHosts = setOf("vsttorrents.net", "looptorrent.net"),
        detail = Detail("a.wp-block-button__link", parameter = "file"),
    ),
    discovery(
        "catorrent", "Catorrent", listOf("https://catorrent.net"),
        dataLife(
            referer = "/",
            extra = mapOf("search_start" to "0", "result_from" to "1"),
        ),
        WebListing(
            "div.short_game_search",
            "div.short_game_title",
            info = "a[href$='.html']",
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(GAMES to ""),
        language = "ru-RU",
        legacyHosts = setOf("catorrent.org"),
        detail = Detail("a[href*='index.php?do=download&id=']"),
    ),
    discovery(
        "pctorrent", "PC-torrent", listOf("https://pc-torrents.games"),
        dataLife(
            path = "/",
            latestPath = "/",
            charset = LegacyCharset.CYRILLIC,
            extra = mapOf("search_start" to "0", "full_search" to "1", "result_from" to "1"),
        ),
        WebListing(
            "div.dshort",
            "div.d3-title",
            info = "a",
            stats = ListingStats("div.d3-raz", null, null),
            matchWords = true,
        ),
        setOf(TORRENT_FILE),
        categories = mapOf(GAMES to ""),
        language = "ru-RU",
        legacyHosts = setOf("pc-torrent.org", "pc-torrent.pro"),
        detail = Detail("a[href*='engine/download.php?id=']"),
    ),
    discovery(
        "proporno", "ProPorno", listOf("https://proporno.org"),
        dataLife(
            categories = true,
            extra = mapOf("titleonly" to "3", "sortby" to "date", "resorder" to "desc", "showposts" to "0"),
        ),
        WebListing("div.goods-777, div.goods-7777", "div.news_text > a"),
        setOf(MAGNET),
        categories = mapOf(XXX to "2,4,5,19,20,16,22,24,25,28,29,32,33,21,3,30,31,7,27,26"),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        login = LoginForm(
            "/",
            "/",
            "login_name",
            "login_password",
            mapOf("login" to "submit"),
            "form[onsubmit]",
            useAction = true,
        ),
        detail = Detail(),
    ),
    discovery(
        "selezen", "seleZen",
        listOf(
            "https://use.selezen.club",
            "https://www.selezen.club",
            "https://selezen.net",
            "https://www.selezen.net",
            "https://selezen.org",
        ),
        dataLife(
            categories = true,
            imdb = true,
            extra = mapOf("showposts" to "1", "titleonly" to "3", "sortby" to "date", "resorder" to "desc"),
        ),
        WebListing(
            "div.card",
            "h4",
            info = "a",
            detailTitle = true,
        ),
        setOf(MAGNET),
        categories = mapOf(
            MOVIES to
                "0,40,45,46,47,48,49,50,51,52,53,54,55,56,57,58,59,60,61,62,63,64,65,74,75,76,77,69,70,71,72",
            OTHER to
                "78",
        ),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        login = LoginForm(
            "/login.html",
            "/login.html",
            "login_name",
            "login_password",
            mapOf("login" to "submit", "login_not_save" to ""),
            "form[role=form]",
            useAction = true,
        ),
        legacyHosts = setOf(
            "www.selezen.site",
            "mel.selezen.net",
            "s1.selezen.site",
            "open.selezen.org",
            "open.selezen.top",
            "www.selezen.top",
        ),
        detail = Detail(),
    ),
    discovery(
        "sosulki", "sosulki", listOf("https://sosulka.bosk.cc"),
        dataLife(
            path = "/",
            latestPath = "/lastnews/",
            extra = mapOf(
                "search_start" to "0",
                "full_search" to "1",
                "result_from" to "1",
                "titleonly" to "3",
                "catlist[]" to
                    "0",
                "searchdate" to "0",
                "resorder" to "desc",
            ),
        ),
        WebListing(
            "tr.fr_viewn_in",
            "td.titlelast a",
            stats = ListingStats("td.frs", "td.frsl_s", "td.frsl_p", null, "i"),
            attributeTitle = true,
        ),
        setOf(MAGNET),
        categories = mapOf(XXX to ""),
        language = "ru-RU",
        legacyHosts = setOf("sosulki.net", "sosulki.com", "sosulki.hlom.ru", "sosulki.bosk.cc"),
        detail = Detail(),
    ),
    discovery(
        "rintornet", "RinTor.NeT", listOf("https://www.rintor.net"),
        dataLife(
            categories = true,
            extra = mapOf("titleonly" to "3", "sortby" to "date", "resorder" to "desc", "showposts" to "0"),
        ),
        WebListing("div.entry", "div.entry__title > h3 > a"),
        setOf(MAGNET),
        categories = mapOf(XXX to "27,20,1,12,30,9,10,24,22,26,29,23,21,17,19,28,25,16,11,14,13,15"),
        language = "ru-RU",
        detail = Detail(),
    ),
    discovery(
        "skidrowrepack",
        "SkidrowRepack",
        listOf("https://skidrowrepack.com"),
        dataLife(
            categories = true,
            referer = "/",
            fallback = "game",
            extra = mapOf(
                "search_start" to "0",
                "full_search" to "1",
                "result_from" to "1",
                "showposts" to "1",
                "titleonly" to
                    "3",
                "searchdate" to "0",
                "sortby" to "date",
                "resorder" to "desc",
            ),
        ),
        WebListing("div.mov", "a.mov-t"),
        setOf(TORRENT_FILE),
        categories = mapOf(GAMES to "9,10,21,11,12,13,14,15,16,17,18,19,20"),
        detail = Detail("a.dwn-load"),
    ),
)
