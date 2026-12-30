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

private val sharedRoute = SearchRoute(
    path = "/selection.php",
    query = "search",
    filter = CategoryFilter.CHECKBOX,
    fields = mapOf("blah" to "0", "orderby" to "added", "sort" to "desc"),
)

private val sharedLayout = Listing(
    row = "div.selection_wrap",
    details = "a.selection_a",
    stats = ListingStats(
        "div.selection_unter_ad",
        "div.selection_unter_aa",
        "div.selection_unter_aaa",
        "div.selection_unter_ae",
    ),
)

internal val threeXtSites = listOf(
    classic(
        "coastalcrew", "Coastal-Music-Crew",
        addresses = listOf("https://coastal-crew.bounceme.net"),
        language = "de-DE",
        categories = mapOf(
            MOVIES to "26,28,32,98,103,114,115,122,124,127,138,140,141,142",
            ANIME to "133",
            TV to "56,57,59,60,61,62,99,102,117,123,126,131,132",
            DOCUMENTARIES to "13,14,15,92,94,105,135,136",
            OTHER to "69,71,104,134",
            AUDIOBOOKS to "63,107",
            BOOKS to "96,106",
            APPS to "9,10,11,12,139",
            GAMES to "16,17,18,19,20,21,22,23,24,143,144",
            AUDIO to "48,49,52,53,54,120,125,128,137,145",
            MUSIC to "55,109,110,121",
            XXX to "73,74,75,76,113",
        ),
        route = sharedRoute,
        layout = sharedLayout,
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            selector = "form[action='/login.php']",
            useAction = true,
            initialCookie = "JAVA=OK",
        ),
        minutes = 4320,
    ),
    classic(
        "goldengate", "Golden Gate (GG)",
        addresses = listOf("https://leo-test.store"),
        language = "de-DE",
        legacyHosts = setOf("the-brothers.bounceme.net"),
        categories = mapOf(
            MOVIES to "26,28,32,114,124,157,196,204,208,217,222,226,239,244,245,250,258,259",
            TV to "51,56,57,59,60,203,215,223,257",
            ANIME to "183,184,186,189,212,213,214",
            DOCUMENTARIES to "221,235,256",
            COMICS to "228",
            AUDIO to "48,49,52,54,125,126,148,253",
            MUSIC to "55",
            GAMES to "17,20,22,24,120,218",
            APPS to "9,10,11,12",
            BOOKS to "69,71,96,229",
            AUDIOBOOKS to "63",
            XXX to "73,75,76,113",
        ),
        route = SearchRoute(
            path = "/cart.php",
            query = "search",
            filter = CategoryFilter.CAT,
            fields = mapOf("cat" to "0"),
        ),
        layout = Listing(
            row = "tr",
            details = "td:nth-child(4) > a",
            stats = ListingStats(
                "td:nth-child(12)",
                "td:nth-child(13) > span:nth-child(1)",
                "td:nth-child(13) > span:nth-child(2)",
                "td:nth-child(13) > span:nth-child(4)",
            ),
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            selector = "form[action='logintracker.php']",
            useAction = true,
            initialCookie = "JAVA=OK",
        ),
        minutes = 2880,
    ),
    classic(
        "thecrazyones", "The Crazy Ones",
        addresses = listOf("https://thecrazyones.hopto.org"),
        language = "de-DE",
        categories = mapOf(
            ANIME to "123",
            MOVIES to "26,28,32,98,103,114,115,118,122,124",
            TV to "57,59,60,61,99,102,139,152",
            DOCUMENTARIES to "14,15,105,121",
            APPS to "9,10,11,12",
            GAMES to "16,17,20,22,24,120",
            AUDIO to "48,49,52,54,125,126",
            MUSIC to "55",
            AUDIOBOOKS to "63,107",
            BOOKS to "69,71,96,106",
            OTHER to "104",
            XXX to "73,75,76,113",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "div.selection_wrap",
            details = "a.selection_a",
            stats = ListingStats(
                "div.selection_unter_ad",
                "div.selection_unter_aa",
                "div.selection_unter_aaa",
                "div.selection_unter_ae",
            ),
            file = FileLink.DETAILS,
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            selector = "form[action='/login.php']",
            useAction = true,
            initialCookie = "JAVA=OK",
            pinField = "pin",
        ),
        minutes = 2880,
    ),
    classic(
        "thefallingangels", "The Falling Angels",
        addresses = listOf("https://tfa.tf"),
        language = "de-DE",
        categories = mapOf(
            APPS to "105,107,132",
            GAMES to "116,124,134,138,139,155",
            MOVIES to "100,101,103,104,125,133,140,141,142,143,144,157,158,159,160,172,173",
            DOCUMENTARIES to "108,113,154,171",
            TV to "106,135,136,149,150,151,152,153,161,162,167",
            MUSIC to "145,147,148",
            AUDIO to "109,137,146",
            AUDIOBOOKS to "112",
            BOOKS to "115,117,130,156",
            COMICS to "114",
            ANIME to "129,168,169,170",
            OTHER to "118,119,123",
            XXX to "110,120,121,122,131,164,165,166",
        ),
        route = sharedRoute,
        layout = sharedLayout,
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            selector = "form[method='post']",
            useAction = true,
            initialCookie = "JAVA=OK",
            pinField = "pin",
        ),
        minutes = 2880,
        ratio = 1.0,
    ),
)
