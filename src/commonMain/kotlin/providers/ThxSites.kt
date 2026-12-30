package torrentsearch.providers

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

internal val thxSites = listOf(
    classic(
        "dasunerwartete", "Das Unerwartete",
        addresses = listOf("https://dasunerwartete.biz"),
        language = "de-DE",
        aliases = setOf("dasunerwartete-api"),
        categories = mapOf(
            MOVIES to "28,32,114,128,129,138,140,145,148,149,150,151,152",
            ANIME to "143,144",
            TV to "57,59,60,61,62,130,131,139,147",
            MUSIC to "48,110,120",
            AUDIO to "52",
            AUDIOBOOKS to "63",
            APPS to "11,12,125,126,141",
            DOCUMENTARIES to "14,15,123,153",
            GAMES to "17,24,121",
            BOOKS to "96,136",
            COMICS to "137",
            XXX to "73,75,76,142",
            OTHER to "132",
        ),
        route = SearchRoute(
            path = "/torrents_search.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            paging = Paging.ONE,
            imdb = "imdb",
            imdbFormat = ImdbFormat.DIGITS,
            fields = mapOf("ajax" to "true"),
            pageSize = 100,
        ),
        feed = Feed.THX,
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "login_identifier",
            fields = mapOf("loggiin" to "Login"),
            selector = "form",
            useAction = true,
        ),
        minutes = 2160,
        ratio = 1.0,
        xmlApi = true,
    ),
    classic(
        "ds-reloaded", "DS-Reloaded",
        addresses = listOf("https://ds-reloaded.com"),
        language = "de-DE",
        legacyHosts = setOf("dark-shadow.me", "dark-shadow.ml", "projekt.dark-shadow.me"),
        categories = mapOf(
            MOVIES to "28,32,114,138,140,150",
            TV to "57,59,60,61,62,139,151",
            AUDIO to "52,158",
            MUSIC to "48,110,120",
            AUDIOBOOKS to "63",
            APPS to "11,12,125,141",
            DOCUMENTARIES to "14,15,123,148",
            GAMES to "17,24,126,152",
            BOOKS to "96,136",
            COMICS to "137",
            XXX to "75,142,143,149",
        ),
        route = SearchRoute(
            path = "/selection.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            paging = Paging.ONE,
            fields = mapOf("ajax" to "true"),
            pageSize = 100,
        ),
        feed = Feed.THX_ITEMS,
        minutes = 4320,
    ),
    classic(
        "explosiv-world", "Explosiv-World",
        addresses = listOf("https://explosiv-world.biz"),
        language = "de-DE",
        legacyHosts = setOf("torrent-explosiv.eu", "torrent-explosiv.hopto.org", "torrent-explosiv.me"),
        categories = mapOf(
            MOVIES to "28,32,114,128,129,138,140,143,145,152",
            TV to "57,59,60,61,62,130,131,139,147",
            ANIME to "144",
            AUDIO to "110,149,150,151",
            MUSIC to "48,52,120",
            AUDIOBOOKS to "63",
            APPS to "11,12,125,141",
            DOCUMENTARIES to "14,15,123,153",
            GAMES to "17,24,121,126",
            BOOKS to "96,136,137",
            XXX to "73,75,76,142",
            OTHER to "132",
        ),
        route = SearchRoute(
            path = "/torrents_search.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            paging = Paging.ONE,
            fields = mapOf("ajax" to "true"),
            pageSize = 100,
        ),
        feed = Feed.THX,
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "login_identifier",
            fields = mapOf("loggiin" to "Einloggen"),
            selector = "form",
            useAction = true,
        ),
        minutes = 2880,
        ratio = 1.0,
    ),
)
