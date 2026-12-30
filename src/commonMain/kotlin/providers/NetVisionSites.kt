package torrentsearch.providers

import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

private val sharedLogin = LoginForm(
    page = "/login.php",
    submit = "/login.php",
    fields = mapOf("returnto" to "/"),
    selector = "form",
    useAction = true,
    initialCookie = "JAVA=OK",
    pinField = "secure_pin",
)

private val sharedRoute = SearchRoute(
    path = "/browse.php",
    query = "search",
    filter = CategoryFilter.CHECKBOX,
    fields = mapOf(
        "showsearch" to "1",
        "incldead" to "1",
        "orderby" to "added",
        "sort" to "desc",
    ),
)

private val sharedLayout = Listing(
    row = "table.tableinborder tr",
    details = "a[href*='details.php?']",
    stats = ListingStats(
        "td.content_wrap > table tr:nth-child(2) > td:nth-child(1) > b:nth-child(1)",
        "td.content_wrap > table tr:nth-child(2) > td:nth-child(2) > b:nth-child(1)",
        "td.content_wrap > table tr:nth-child(2) > td:nth-child(2) > b:nth-child(3)",
        "td.content_wrap > table tr:nth-child(2) > td:nth-child(3) > b",
        "td.content_wrap > table tr:nth-child(2) > td:nth-child(5)",
        offset = "+01:00",
    ),
    free = "img[src='pic/oupic.gif']",
)

internal val netVisionSites = listOf(
    classic(
        "houseofdevil", "House of Devil",
        addresses = listOf("https://h-o-d.org"),
        language = "de-DE",
        categories = mapOf(
            TV to "117,118,142",
            OTHER to "119,129",
            BOOKS to "120",
            MOVIES to "102,103,104,105,106,127,130,131,132,134,135,136,138",
            ANIME to "101",
            APPS to "109,113,114,115,121",
            AUDIO to "123,124,141",
            AUDIOBOOKS to "122",
            MUSIC to "125,133",
            DOCUMENTARIES to "116",
            GAMES to "110,111,112,137",
            XXX to "69",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "table.tableinborder tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td.tablea table tr:nth-child(2) td:nth-child(1) b:nth-child(1)",
                "td.tablea table tr:nth-child(2) td:nth-child(2) b:nth-child(1)",
                "td.tablea table tr:nth-child(2) td:nth-child(2) > b:nth-child(2)",
                "td.tablea table tr:nth-child(2) td:nth-child(3) b:nth-child(1)",
                "td.tablea table tr:nth-child(2) td:nth-child(5)",
                offset = "+01:00",
            ),
            free = "img[src='/pic/free.gif']",
        ),
        login = LoginForm(page = null, submit = "/takelogin.php", pinField = "pin"),
        minutes = 7200,
        ratio = 0.8,
    ),
    classic(
        "thenewfun", "The-New-Fun",
        addresses = listOf("https://the-new-fun.com"),
        language = "de-DE",
        legacyHosts = setOf("the-new-fun.spdns.eu"),
        categories = mapOf(
            OTHER to "119,129",
            DOCUMENTARIES to "139,140,141,142",
            BOOKS to "120",
            MOVIES to "101,102,104,105,106,127,130,134,135,136,147,149,150",
            ANIME to "131",
            APPS to "109,113,114,115,121",
            AUDIO to "123,124,146",
            AUDIOBOOKS to "122",
            MUSIC to "125,133",
            TV to "116,118,137,138,143,144",
            GAMES to "110,111,112",
            XXX to "69",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "table.tableinborder tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td.tablea table tr:nth-child(2) td:nth-child(1) b:nth-child(1)",
                "td.tablea table tr:nth-child(2) td:nth-child(2) b:nth-child(1)",
                "td.tablea table tr:nth-child(2) td:nth-child(2) > b:nth-child(2)",
                "td.tablea table tr:nth-child(2) td:nth-child(3) b:nth-child(1)",
                "td.tablea table tr:nth-child(2) td:nth-child(5)",
                offset = "+01:00",
            ),
            free = "img[src='pic/oupic.gif']",
        ),
        login = LoginForm(page = null, submit = "/takelogin.php"),
        minutes = 2880,
        ratio = 0.7,
    ),
    classic(
        "newretro", "The New Retro",
        addresses = listOf("https://new-retro.eu"),
        language = "de-DE",
        categories = mapOf(
            OTHER to "119,121,127,129",
            DOCUMENTARIES to "139,140,141",
            TV to "116,118,137,138,142,143,144",
            BOOKS to "120",
            ANIME to "131",
            MOVIES to "101,102,103,104,105,106,130,134,135,136",
            AUDIO to "123,124",
            AUDIOBOOKS to "122",
            MUSIC to "125,133",
            APPS to "109,113,114,115",
            GAMES to "110,111,112",
            XXX to "69",
        ),
        route = sharedRoute,
        layout = sharedLayout,
        login = sharedLogin,
        minutes = 2880,
        ratio = 0.7,
    ),
    classic(
        "thewordmusic", "The Word Music",
        addresses = listOf("https://thewordmusic.org"),
        language = "de-DE",
        categories = mapOf(
            MOVIES to "105,106,139,140,141,153,154,165,166",
            DOCUMENTARIES to "155,156,157",
            BOOKS to "151,152",
            AUDIOBOOKS to "118",
            AUDIO to "112,129",
            TV to "113,116,125,133,137,138,163,167,168",
            OTHER to "161",
            APPS to "150",
            GAMES to "149",
            XXX to "69,146,147,148",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "table.tableinborder tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(1) > b:nth-child(1)",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(2) > b:nth-child(1)",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(2) > b:nth-child(3)",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(3) > b",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(5)",
                offset = "+01:00",
            ),
            free = "span.ou-badge",
        ),
        login = sharedLogin,
        minutes = 2880,
    ),
    classic(
        "torrenttrader", "Torrent Trader",
        addresses = listOf("https://the-torrent-trader.com"),
        language = "de-DE",
        categories = mapOf(
            OTHER to "119,121,129,151",
            DOCUMENTARIES to "142",
            BOOKS to "120",
            MOVIES to "105,127,130,134,135,146,148,149,150",
            AUDIO to "123,124",
            AUDIOBOOKS to "122",
            MUSIC to "125,133",
            APPS to "109,113,114,115",
            TV to "116,118,137,138,143,144",
            GAMES to "110,111,112",
            XXX to "69",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "table.tableinborder tr",
            details = "a[href*='details.php?id=']",
            stats = ListingStats(
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(1) > b:nth-child(1)",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(2) > b:nth-child(1)",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(2) > b:nth-child(3)",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(3) > b",
                "td.content_wrap > table tr:nth-child(2) > td:nth-child(5)",
                offset = "+01:00",
            ),
            free = "img[src='pic/oupic.gif']",
        ),
        login = sharedLogin,
        minutes = 2880,
        ratio = 0.7,
    ),
    classic(
        "unbreakable", "Unbreakable",
        addresses = listOf("https://unbreakable5.eu"),
        language = "de-DE",
        categories = mapOf(
            DOCUMENTARIES to "135,155,156,157,163,164,165,167",
            BOOKS to "151,152",
            MOVIES to "102,103,104,105,106,119,127,139,140,141,153,154,166,168",
            AUDIOBOOKS to "118",
            MUSIC to "109,111,112,129,170",
            GAMES to "149,161,162",
            ANIME to "115,144",
            TV to "113,114,116,125,133,137,138,143,169",
            APPS to "150",
            XXX to "69",
        ),
        route = sharedRoute,
        layout = sharedLayout,
        login = sharedLogin,
        minutes = 2880,
        ratio = 0.7,
    ),
)
