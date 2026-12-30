package torrentsearch.providers

import torrentsearch.ProviderAccess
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

private val sharedLogin = LoginForm(page = null, submit = "/takelogin.php")

internal val tbDevSites = listOf(
    classic(
        "bluebirdhd",
        "BlueBird",
        addresses = listOf("https://bluebird-hd.org"),
        language = "ru-RU",
        categories = mapOf(
            MOVIES to "1",
            ANIME to "2",
            DOCUMENTARIES to "3",
            AUDIO to "4",
            TV to "5,6",
            XXX to "7",
            OTHER to "8",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            charset = LegacyCharset.CYRILLIC,
            imdb = "dsearch",
            fields = mapOf("incldead" to "1", "stype" to "and", "sort" to "4", "type" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(7)",
                "td:nth-child(5)",
                "td:nth-child(6)",
                "td:nth-child(7) > nobr > a, td:nth-child(7) > nobr > b",
                "div#frame > div#cleft",
                offset = "+03:00",
            ),
            free = "img[src='pic/diamond.png']",
        ),
    ),
    classic(
        "carpathians", "Carpathians",
        addresses = listOf("https://mycarpathians.net"),
        language = "hu-HU",
        categories = mapOf(
            BOOKS to "186",
            MOVIES to "10,20,30,60,70,181,183,190,192,194,199,200",
            GAMES to "130,150",
            MUSIC to "50,90,100,182",
            APPS to "170,180",
            TV to "40,80",
            XXX to "110",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            imdb = "search",
            fields = mapOf(
                "incldead" to "0",
                "onlyname" to "1",
                "onlyname2" to "true",
                "sort" to "5",
                "type" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(6)",
                "td:nth-child(8)",
                "td:nth-child(9)",
                "td:nth-child(7)",
                "font.line",
            ),
        ),
        login = sharedLogin,
        minutes = 2880,
        ratio = 1.0,
    ),
    classic(
        "cyclingarchiveclub",
        "CyclingArchiveClub",
        addresses = listOf("https://cyclingarchive.club"),
        language = "en-US",
        categories = mapOf(
            TV to "22,23,24,25,26,27,28",
            DOCUMENTARIES to "21",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf(
                "_by" to "0",
                "format" to "0",
                "incldead" to "0",
                "language" to "0",
                "sort" to "added",
                "d" to "DESC",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats("td:nth-child(9)", "td:nth-child(10)", "td:nth-child(11)", "td:nth-child(9) > b"),
            file = FileLink.DETAILS,
        ),
        login = sharedLogin,
    ),
    classic(
        "docspedia", "DocsPedia",
        addresses = listOf("https://www.docspedia.world"),
        language = "en-US",
        categories = mapOf(
            APPS to "77",
            BOOKS to (
                "57,58,64,66,70,72,76,80,81,82,83,84,85,86,87,88,89,90," +
                    "91,92,93,94,95"
                ),
            AUDIO to "65,74",
            COMICS to "68",
            DOCUMENTARIES to "59,60",
            TV to "56,79",
            OTHER to "61,69,71",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf("incldead" to "0", "sort" to "4", "type" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats("td.tt-size", "a.val-seed", "a.val-leech", "a.val-grab"),
            free = "span.tag-free",
        ),
        minutes = 2880,
        ratio = 1.0,
    ),
    classic(
        "extremebits", "ExtremeBits",
        addresses = listOf("https://extremebits.net"),
        language = "en-US",
        categories = mapOf(
            MOVIES to (
                "1,2,3,4,5,6,7,8,9,10,11,12,14,15,16,17,18,20," +
                    "22,24,25,26,28,29"
                ),
            OTHER to "13,19",
            AUDIO to "21",
            TV to "23",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf("incl" to "1", "searchin" to "0", "sort" to "4", "type" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(10)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(10) a",
                "td:nth-child(2)",
                offset = "+00:00",
            ),
            file = FileLink.BY_ID,
            free = "img[src='img/freedownload.png']",
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            user = "input[placeholder=\"Username\"]",
            password = "input[placeholder=\"Password\"]",
            selector = "form[action='takelogin.php']",
            useAction = true,
        ),
        ratio = 0.6,
    ),
    classic(
        "funfile", "FunFile",
        addresses = listOf("https://www.funfile.org"),
        language = "en-US",
        categories = mapOf(
            OTHER to "40,45,49",
            ANIME to "44",
            APPS to "22,31",
            AUDIOBOOKS to "43",
            BOOKS to "27",
            GAMES to "4",
            MOVIES to "19",
            AUDIO to "6",
            TV to "7",
            XXX to "46,48",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            imdb = "search",
            fields = mapOf("cat" to "0", "incldead" to "1", "showspam" to "1", "s_title" to "1"),
            imdbFields = mapOf("s_title" to "", "s_desc" to "1"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td.row3:nth-child(8)",
                "td.row3:nth-child(10)",
                "td.row3:nth-child(11)",
                "td.row3:nth-child(9)",
                "td.row3:nth-child(6)",
            ),
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            fields = mapOf("returnto" to "", "login" to "Login"),
            selector = "form[name='login']",
            useAction = true,
        ),
        minutes = 2880,
        ratio = 1.0,
    ),
    classic(
        "kinorun", "Kinorun",
        addresses = listOf("https://kinorun.top", legacyHttp("kinorun.top")),
        language = "ru-RU",
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            XXX to (
                "5,9,14,24,30,32,34,37,38,39,42,43,44,45,46,47,51,52," +
                    "54,55,56,58,59,60,61,63,66,67,68,69,70,71,72,73,74,75," +
                    "76,77,79"
                ),
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            charset = LegacyCharset.CYRILLIC,
            fields = mapOf("incldead" to "1", "sort" to "4", "type" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(7)",
                "td:nth-child(6)",
                "td:nth-child(2) i",
                offset = "+03:00",
            ),
            title = "a[href^='./torrent-']",
            file = FileLink.BY_ID,
            free = "img[src='pic/freedownload.gif']",
        ),
        login = LoginForm(page = null, submit = "/takelogin1.php"),
    ),
    classic(
        "libranet",
        "LibraNet",
        addresses = listOf("https://libranet.org"),
        language = "hu-HU",
        categories = mapOf(
            MOVIES to "50,51",
            AUDIOBOOKS to "3,4",
            BOOKS to "1,2,48,49",
            MUSIC to "56,57",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.PREFIX,
            charset = LegacyCharset.CENTRAL,
            fields = mapOf("incldead" to "1"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-last-child(6)",
                "td:nth-last-child(4)",
                "td:nth-last-child(3)",
                "td:nth-last-child(5)",
                "td:nth-last-child(7)",
                offset = "+01:00",
            ),
            file = FileLink.BY_ID,
            free = "img[src$='/pic/freeleech.gif']",
        ),
        login = sharedLogin,
    ),
    classic(
        "matrix", "Matrix",
        addresses = listOf("https://matrixworld.info"),
        language = "hu-HU",
        categories = mapOf(
            MOVIES to "5,20,23,24,26,27,31,32,34,35,38,48,60,62",
            BOOKS to "40,45",
            GAMES to "4,39",
            OTHER to "47",
            MUSIC to "6,25,29,30",
            APPS to "1,33",
            TV to "7,28,36,49",
            XXX to "9,44",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            imdb = "search",
            fields = mapOf("incldead" to "1", "sort" to "ctime", "type" to "desc"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[onclick]",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(4)",
                offset = "+01:00",
            ),
            file = FileLink.BY_ID,
        ),
        minutes = 2880,
        ratio = 1.0,
    ),
    classic(
        "ptfiles", "PTFiles",
        addresses = listOf("https://ptfiles.net"),
        language = "en-US",
        categories = mapOf(
            MOVIES to "5,8,15,19,20,44,60",
            ANIME to "23",
            APPS to "1,11,24",
            BOOKS to "12,55,69",
            TV to "7,33,39,42",
            OTHER to "22",
            AUDIO to "6",
            GAMES to "4,29",
            XXX to "9",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            charset = LegacyCharset.WESTERN,
            imdb = "search",
            fields = mapOf("incldead" to "0", "title" to "0", "sort" to "4", "type" to "desc"),
            imdbFields = mapOf("title" to "1"),
        ),
        layout = Listing(
            row = "tr",
            details = "a.torrentlink",
            stats = ListingStats(
                "td:nth-last-child(3)",
                "td:nth-last-child(2) > span > b:nth-child(1)",
                "td:nth-last-child(2) > span > b:nth-child(2)",
                "td:nth-last-child(3) > span",
                "td:nth-child(2) > span > span > small",
            ),
        ),
        login = LoginForm(
            page = "/loginproc/",
            submit = "/loginproc/",
            fields = mapOf("force_ssl" to "true", "ssl" to ""),
            selector = "form#login",
            useAction = true,
        ),
        minutes = 2880,
        ratio = 1.0,
    ),
)
