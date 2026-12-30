package torrentsearch.providers

import torrentsearch.ProviderAccess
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

internal val torrentTraderSites = listOf(
    classic(
        "aidoruonline", "Aidoru!Online",
        addresses = listOf("https://aidoru-online.me"),
        language = "en-US",
        legacyHosts = setOf("aidoru-online.org"),
        categories = mapOf(
            MOVIES to "1,2",
            TV to "3,4,5,6",
            OTHER to "7,12",
            AUDIO to "8,9,10,11",
        ),
        route = SearchRoute(
            path = "/get_ttable.php",
            query = "searchstr",
            filter = CategoryFilter.SUBCATEGORY,
            paging = Paging.SHORT,
            fields = mapOf(
                "pcat" to "Show+All",
                "deadlive" to "1",
                "sortcol" to "id",
                "sortorder" to "desc",
            ),
            ajax = true,
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='torrents-details.php']",
            stats = ListingStats(
                "td.ttable_size",
                "td:nth-last-child(4)",
                "td:nth-last-child(3)",
                "td:nth-last-child(2)",
                "td:last-child",
            ),
            free = "img[src='images/freeleech.png']",
        ),
        ratio = 0.8,
    ),
    classic(
        "krazyzone",
        "KrazyZone",
        addresses = listOf("https://krazyzone.net"),
        language = "en-US",
        categories = mapOf(
            AUDIO to "24,74,76,79,80,81,94,106",
            MUSIC to "46,98,99",
            MOVIES to "22,47,93,107,109,110",
            TV to "7,26,42",
            DOCUMENTARIES to "112",
            AUDIOBOOKS to "84",
            BOOKS to "85",
            APPS to "87",
            ANIME to "88",
            GAMES to "90",
            OTHER to "91",
        ),
        route = SearchRoute(
            path = "/torrents-search.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf(
                "incldead" to "1",
                "freeleech" to "0",
                "inclrosub" to "0",
                "sort" to "id",
                "order" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='torrents-details.php']",
            stats = ListingStats(
                "td:nth-child(4)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(9)",
                "td:nth-child(5)",
            ),
            free = "img[src='images/free.gif']",
        ),
        minutes = 1440,
    ),
    classic(
        "mma-torrents",
        "MMA-torrents",
        addresses = listOf("https://mma-torrents.com"),
        language = "en-US",
        categories = mapOf(
            AUDIO to "92,93",
            TV to (
                "47,59,61,63,64,66,67,69,70,71,72,77,83,84,85,89,90,91," +
                    "94,95,96,97,99,101,103,104,105,109,110,112,114,115,120,122,124,126," +
                    "127,128,129,130,131,132"
                ),
            DOCUMENTARIES to "86",
            MOVIES to "62,113",
            BOOKS to "73,111",
            OTHER to "58",
        ),
        route = SearchRoute(
            path = "/torrents.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf(
                "incldead" to "1",
                "lang" to "0",
                "freeleech" to "0",
                "sort" to "created",
                "order" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='torrents-details.php']",
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(2)",
                "td:nth-child(2)",
                offset = "-07:00",
            ),
            free = "img[src='img/freeleech_star.gif']",
        ),
    ),
    classic(
        "order66",
        "Order66",
        addresses = listOf("https://executeorder66.info"),
        language = "en-US",
        categories = mapOf(
            APPS to "18,20,47",
            GAMES to "10,62",
            AUDIO to "9,22,26,64",
            MOVIES to "1,48,49,50,51,52,53,54,55,56,57,58,59,60,61,65",
            TV to "41",
            BOOKS to "63",
        ),
        route = SearchRoute(
            path = "/torrents.php",
            query = "search",
            filter = CategoryFilter.CAT,
            fields = mapOf("cat" to "0", "sort" to "id", "order" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='torrents-details.php']",
            stats = ListingStats(
                "td:nth-child(6)",
                "span[class^='num-s']",
                "span[class^='num-l']",
                "td:nth-child(7)",
                "td:nth-child(8)",
            ),
            free = "span.badge-free",
        ),
        ratio = 0.5,
    ),
    classic(
        "sktorrent-org", "SkTorrent.org",
        addresses = listOf("https://sktorrent.org"),
        language = "en-US",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            APPS to "18,19,21,47",
            AUDIOBOOKS to "61",
            AUDIO to "27,35,60,64",
            MUSIC to "22,24,63",
            DOCUMENTARIES to "9",
            GAMES to "10,11,13,65,66",
            MOVIES to "1,2,4,42,48,49,70",
            BOOKS to "36,50,51",
            OTHER to "53",
            XXX to "54,55,56,68,69",
            TV to "6,41,59",
        ),
        route = SearchRoute(
            path = "/torrents-search.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf(
                "cat" to "0",
                "incldead" to "1",
                "freeleech" to "0",
                "inclexternal" to "0",
                "lang" to "0",
                "sort" to "id",
                "order" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='torrents-details.php']",
            stats = ListingStats("td:nth-child(5)", "td:nth-child(6)", "td:nth-child(7)"),
        ),
        login = LoginForm(page = null, submit = "/account-login.php"),
        ratio = 1.0,
    ),
)
