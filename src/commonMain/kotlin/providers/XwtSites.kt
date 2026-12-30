package torrentsearch.providers

import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

private val sharedLogin = LoginForm(page = null, submit = "/takelogin.php", fields = mapOf("returnto" to "/"))

private val sharedRoute = SearchRoute(
    path = "/browse.php",
    query = "search",
    filter = CategoryFilter.CHECKBOX,
    fields = mapOf("incldead" to "1", "sort" to "4", "type" to "desc"),
)

internal val xwtSites = listOf(
    classic(
        "xtremebytes", "Xtreme Bytes",
        addresses = listOf("https://xtremebytes.net"),
        language = "en-US",
        categories = mapOf(
            ANIME to "1",
            APPS to "3,13",
            TV to "24,25,30,35,43,44",
            COMICS to "28",
            BOOKS to "4",
            GAMES to "33,39",
            OTHER to "27",
            MOVIES to "14,18,19,37,41,42",
            AUDIO to "29",
            XXX to "36",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-last-child(3)",
                "td:nth-last-child(2)",
                "td:nth-child(7)",
                "td:nth-child(5)",
                offset = "-07:00",
            ),
            free = "img[src='pic/freeleech.png']",
        ),
        login = sharedLogin,
        ratio = 0.8,
    ),
    classic(
        "xwtclassics", "XWT-Classics",
        addresses = listOf("https://xwt-classics.net"),
        language = "en-US",
        aliases = setOf("xwtclassics2fa"),
        categories = mapOf(
            TV to "1,2,4,5,6,7,8,9,10,11,12,13",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-last-child(3)",
                "td:nth-last-child(2)",
                "td:nth-child(7)",
                "td:nth-child(5)",
                offset = "-02:00",
            ),
            free = "img[src='pic/freeleech.png']",
        ),
        login = LoginForm(page = null, submit = "/takelogin.php"),
        minutes = 1440,
        ratio = 0.7,
    ),
    classic(
        "xwtorrents", "XWtorrents",
        addresses = listOf("https://xtremewrestlingtorrents.net"),
        language = "en-US",
        aliases = setOf("xwtorrents2fa"),
        categories = mapOf(
            TV to (
                "2,4,6,7,9,10,11,12,15,16,18,19,20,21,22,23,24,26," +
                    "29,30,31,43,45,46,47,49,50,51,52,53,54,55,56,57,58,59," +
                    "63,64,65,66,67,68,69,70,71,72,73,74,75,76,77,78,79,82," +
                    "83,86,87,89,90"
                ),
            MOVIES to "14",
            BOOKS to "88",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            charset = LegacyCharset.WESTERN,
            fields = mapOf("incldead" to "1", "sort" to "4", "type" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-last-child(3)",
                "td:nth-last-child(2)",
                "td:nth-child(7)",
                "td:nth-child(5)",
            ),
            free = "img[src='pic/freeleech.png']",
        ),
        login = sharedLogin,
        minutes = 1440,
        ratio = 0.7,
    ),
)
