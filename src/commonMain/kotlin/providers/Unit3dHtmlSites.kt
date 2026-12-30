package torrentsearch.providers

import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

private val sharedLogin = LoginForm(
    page = "/login",
    submit = "/login",
    fields = mapOf("remember" to "true"),
    selector = "form[action$='/login']",
    useAction = true,
)

private val sharedLayout = Listing(
    row = "tr",
    details = "a.view-torrent",
    stats = ListingStats(
        "td:nth-last-child(4)",
        "td:nth-last-child(3)",
        "td:nth-last-child(2)",
        "td:nth-last-child(1)",
        "time",
    ),
    free = "i[class*='fa-id-badge text-orange']",
)

internal val unit3dHtmlSites = listOf(
    classic(
        "immortuos", "Immortuos",
        addresses = listOf("https://immortuos.life"),
        language = "de-DE",
        legacyHosts = setOf("www.immortuos.life"),
        categories = mapOf(
            MOVIES to "1,9",
            TV to "2",
            AUDIO to "3",
            APPS to "4",
            XXX to "5",
            DOCUMENTARIES to "6",
            GAMES to "7",
            OTHER to "8",
        ),
        route = SearchRoute(
            path = "/filterTorrents",
            query = "search",
            filter = CategoryFilter.ARRAY,
            imdb = "imdb", imdbFormat = ImdbFormat.DIGITS,
            tmdb = "tmdb",
            tvdb = "tvdb",
            fields = mapOf(
                "sorting" to "created_at",
                "direction" to "desc",
                "qty" to "100",
                "view" to "list",
            ),
            ajax = true,
        ),
        layout = sharedLayout,
        login = sharedLogin,
        minutes = 2880,
    ),
    classic(
        "zappateers", "Zappateers",
        addresses = listOf("https://zappateers.com"),
        language = "en-US",
        categories = mapOf(
            AUDIO to "1,6,7,8,10,12,14,16",
            MUSIC to "2,9,13",
            OTHER to "11,15",
        ),
        route = SearchRoute(
            path = "/torrents/filter",
            query = "search",
            filter = CategoryFilter.ARRAY,
            fields = mapOf(
                "sorting" to "created_at",
                "direction" to "desc",
                "qty" to "50",
                "view" to "list",
            ),
            ajax = true,
        ),
        layout = sharedLayout,
        login = sharedLogin,
        minutes = 2880,
    ),
)
