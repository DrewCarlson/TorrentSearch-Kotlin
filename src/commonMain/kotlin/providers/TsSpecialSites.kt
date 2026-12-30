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

private val arabsceneLogin = LoginForm(page = null, submit = "/takelogin.php")

private val trackermkLogin = LoginForm(page = null, submit = "/takelogin.php", fields = mapOf("logout" to ""))

private val sharedRoute = SearchRoute(
    path = "/browse.php",
    query = "keywords",
    filter = CategoryFilter.SINGLE,
    fields = mapOf(
        "do" to "search",
        "search_type" to "t_name",
        "category" to "0",
        "include_dead_torrents" to "true",
    ),
)

internal val tsSpecialSites = listOf(
    classic(
        "arabscene", "ArabScene",
        addresses = listOf("https://arabscene.me"),
        language = "ar-AE",
        categories = mapOf(
            OTHER to "103,105",
            TV to (
                "53,55,56,58,66,67,73,81,99,100,101,102,104,117,120,122,123,128," +
                    "133,136,138,139,140,160,172,173,174,175"
                ),
            APPS to "106",
            MOVIES to (
                "4,5,6,49,57,65,89,90,91,92,93,94,95,98,113,114,115,121," +
                    "125,137,143,144,145,146,148,149,161"
                ),
            ANIME to "54",
            AUDIO to "109,112",
            MUSIC to "110,111",
            DOCUMENTARIES to "84,85,87",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.SINGLE,
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_both",
                "category" to "0",
                "include_dead_torrents" to "true",
                "sort" to "added",
                "order" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2) > div:nth-child(3)",
            ),
            thanks = Thanks.TORRENT,
            free = "img[src$='torrent_flags/freedownload.gif']",
        ),
        login = arabsceneLogin,
        minutes = 4320,
        ratio = 1.0,
    ),
    classic(
        "arabtorrents", "ArabTorrents",
        addresses = listOf("https://arab-torrents.net"),
        language = "ar-AE",
        categories = mapOf(
            MOVIES to "36,50,119,129,134,135,167,181,190,191,204,205,207,208,209,212",
            TV to (
                "26,78,94,102,120,124,125,126,136,137,146,147,148,149,153,155,159,165," +
                    "166,168,169,171,179,180,182,185,186,187,188,189,197,200,201,211,213"
                ),
            OTHER to "34,67,92,121,122,192,193,194,195,196,198,202,203,210,214",
            ANIME to "33,51",
            MUSIC to "17,19,91",
            AUDIO to "16,127,177",
            APPS to "132",
            DOCUMENTARIES to "163",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.SINGLE,
            charset = LegacyCharset.ARABIC,
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_both",
                "category" to "0",
                "include_dead_torrents" to "true",
                "sort" to "added",
                "order" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2) > div:nth-child(3)",
            ),
            title = "td div.tooltip-target",
            thanks = Thanks.TORRENT,
            free = "img[src$='torrent_flags/freedownload.gif']",
        ),
        login = arabsceneLogin,
        minutes = 4320,
        ratio = 1.05,
    ),
    classic(
        "aussierules",
        "Aussierul.es",
        addresses = listOf("https://aussierul.es"),
        language = "en-AU",
        categories = mapOf(
            TV to "1",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.NONE,
            fields = mapOf("search_type" to "t_name", "include_dead_torrents" to "false"),
        ),
        layout = Listing(
            row = "tr",
            details = "td:nth-child(2) > div:nth-child(1) > a",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2) > div:nth-child(2)",
            ),
        ),
        login = LoginForm(page = "/login.php", submit = "/login.php", selector = "form", useAction = true),
    ),
    classic(
        "backups", "Back-ups",
        addresses = listOf("https://back-ups.me"),
        language = "en-US",
        categories = mapOf(
            APPS to (
                "3,15,27,56,62,67,68,74,77,81,82,83,85,88,89,90,109,115," +
                    "116,151"
                ),
            GAMES to (
                "8,12,30,31,41,42,43,44,57,59,60,71,73,76,87,100,107,108," +
                    "110,112,117,118,139,140,142,143,144"
                ),
            ANIME to "35",
            COMICS to "63",
            DOCUMENTARIES to "16",
            BOOKS to "5",
            AUDIOBOOKS to "138",
            TV to "9,29,34,97,145,148,149",
            MOVIES to "132,133,134,135,136,137",
            AUDIO to "7,75",
            MUSIC to "121",
            XXX to "23,120",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2) > div",
                offset = "+00:00",
            ),
            title = "div.tooltip-content > div",
            free = "img[src$='freedownload.gif']",
        ),
        login = arabsceneLogin,
        minutes = 2880,
    ),
    classic(
        "drugari", "Drugari",
        addresses = listOf("https://drugari.org", legacyHttp("drugari.org")),
        language = "hr-HR",
        categories = mapOf(
            ANIME to "3",
            APPS to "4",
            MOVIES to "1,8,10,18,21,22,23,24,34,38,39,41,48,49,56",
            TV to "12,20,27,28,37,40,42,43,54",
            DOCUMENTARIES to "7",
            GAMES to "15,44",
            BOOKS to "19,45,52,55",
            AUDIOBOOKS to "53",
            AUDIO to "14,29,31,35,46,50,51",
            MUSIC to "30,32,33",
            OTHER to "5,6,11,13,16",
            XXX to "25,47",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.SINGLE,
            imdb = "keywords",
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_name",
                "category" to "0",
                "include_dead_torrents" to "true",
            ),
            imdbFields = mapOf("search_type" to "t_genre"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-last-child(5)",
                "td:nth-last-child(3)",
                "td:nth-last-child(2)",
                "td:nth-last-child(4)",
                "td:nth-child(2)",
            ),
            title = "div.tooltip-content div",
            file = FileLink.DETAILS,
            thanks = Thanks.TORRENT,
            free = "img[src$='/freedownload.gif']",
        ),
        login = LoginForm(
            page = "/login.php?",
            submit = "/login.php?",
            fields = mapOf("logout" to ""),
            selector = "form[action='takelogin.php']",
            useAction = true,
        ),
        minutes = 4320,
        ratio = 1.1,
    ),
    classic(
        "futuretorrent",
        "FutureTorrent",
        addresses = listOf("https://futuretorrent.org"),
        language = "it-IT",
        categories = mapOf(
            APPS to "3,4,26,27,28",
            MOVIES to (
                "5,6,7,8,9,10,11,12,16,17,18,19,20,21,29,30,31,33," +
                    "34,35,52,53,56,58,59,60,61,62"
                ),
            COMICS to "32",
            DOCUMENTARIES to "22",
            BOOKS to "23,24,25",
            AUDIOBOOKS to "66",
            MUSIC to "15,54,65",
            OTHER to "51,55,63,64",
            GAMES to "36,39,40,41,42,43,44,45,46,67",
            AUDIO to "13,14",
            TV to "47,48,49,50,57",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.SINGLE,
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_name",
                "category" to "0",
                "include_dead_torrents" to "true",
                "sort" to "added",
                "order" to "desc",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2) > div:last-child",
                offset = "+00:00",
            ),
            title = "div.tooltip-content > div",
        ),
        login = arabsceneLogin,
    ),
    classic(
        "hdturk", "HDTurk",
        addresses = listOf("https://hdturk.club"),
        language = "tr-TR",
        legacyHosts = setOf("hdturk.de"),
        categories = mapOf(
            MOVIES to "231,234,235,236,237,238,239,240,241,242,243,244,245,246,247,248",
            TV to "249,250,251,252,253,254,255,256,257,258,259,260,261,269",
            GAMES to "267,268",
            APPS to "265,266",
            AUDIO to "262,263,264",
        ),
        route = SearchRoute(
            path = "/torrents",
            query = "keywords",
            filter = CategoryFilter.CATS,
            imdb = "keywords",
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_name",
                "f_sort" to "added",
                "f_order" to "desc",
            ),
            imdbFields = mapOf("search_type" to "t_genre"),
            csrf = true,
        ),
        layout = Listing(
            row = "div#torrent-list > div",
            details = "a[href*='/torrents/']",
            stats = ListingStats(
                "span[title='Boyut']",
                "title:Gönderen",
                "title:İndiren",
                "span[title='Tamamlanma (snatch)']",
                "span[title='Zaman']",
            ),
            file = FileLink.DETAILS,
            thanks = Thanks.PATH,
            free = "img[src$='/freedownload.gif']",
        ),
        minutes = 8400,
        ratio = 1.0,
    ),
    classic(
        "letseed", "LetSeed",
        addresses = listOf("https://letseed.org"),
        language = "tr-TR",
        categories = mapOf(
            TV to "3,4,5,6,17,18,22,24,25,26,27,40,41,42,47",
            BOOKS to "44,45,46",
            MOVIES to "1,2,13,14,15,16,20,21,23",
            AUDIO to "32,33,34,35",
            GAMES to "28,29,30,31",
            OTHER to "19",
            APPS to "36,37,38,39",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.SINGLE,
            post = true,
            imdb = "keywords",
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_name",
                "category" to "0",
                "include_dead_torrents" to "true",
            ),
            imdbFields = mapOf("search_type" to "t_genre"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2)",
            ),
            title = "div.tooltip-content > div",
            thanks = Thanks.TORRENT,
            free = "img[src$='/freedownload.gif']",
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            fields = mapOf("logout" to ""),
            selector = "form[action='takelogin.php']",
            useAction = true,
        ),
        minutes = 1440,
    ),
    classic(
        "tasmanit", "Tasmanit",
        addresses = listOf("https://tasmanit.es"),
        language = "en-AU",
        categories = mapOf(
            TV to (
                "7,8,9,10,11,12,13,15,16,17,18,21,23,36,47,48,49,50," +
                    "51,52,54,55,56,57,58,60,61,72,73,76,80,81"
                ),
            DOCUMENTARIES to "14,53",
            AUDIO to "82",
            MOVIES to "22,59",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "keywords",
            filter = CategoryFilter.SINGLE,
            post = true,
            fields = mapOf(
                "do" to "search",
                "search_type" to "t_name",
                "category" to "0",
                "include_dead_torrents" to "true",
            ),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2) > div:last-child",
            ),
            title = "div.tooltip-content > div",
            free = "img[src$='/freedownload.gif']",
        ),
        login = arabsceneLogin,
        ratio = 0.5,
    ),
    classic(
        "trackermk", "TrackerMK",
        addresses = listOf("https://trackermk.com"),
        language = "mk-MK",
        categories = mapOf(
            MOVIES to "49,56,62,75",
            APPS to "47,68,70,71,72",
            AUDIOBOOKS to "63",
            DOCUMENTARIES to "60",
            TV to "55,61,69",
            BOOKS to "57",
            GAMES to "53",
            MUSIC to "50,52,54,64",
            OTHER to "65,67",
            AUDIO to "73",
            ANIME to "48",
            XXX to "59,74",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-last-child(5)",
                "td:nth-last-child(3)",
                "td:nth-last-child(2)",
                "td:nth-last-child(4)",
                "td:nth-child(2)",
            ),
            free = "img[src$='/freedownload.gif']",
        ),
        login = trackermkLogin,
        minutes = 1440,
        ratio = 1.0,
    ),
    classic(
        "vault-network", "Vault network",
        addresses = listOf("https://vault-network.net"),
        language = "en-US",
        categories = mapOf(
            APPS to "3,4,5",
            AUDIO to "16,18,19,28,33,35,38",
            MUSIC to "14,15,17,31",
            AUDIOBOOKS to "23",
            BOOKS to "24,25",
            OTHER to "27,37",
            MOVIES to "6,7,8,9,10,11,12,39",
            TV to "20,22,30,40",
            GAMES to "29,42,43",
            DOCUMENTARIES to "13,21",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(5)",
                "td:nth-child(7)",
                "td:nth-child(8)",
                "td:nth-child(6)",
                "td:nth-child(2)",
            ),
            title = "div.tooltip-content > div",
            file = FileLink.DETAILS,
            thanks = Thanks.TORRENT,
            free = "img[src$='freedownload.gif']",
        ),
        login = trackermkLogin,
        minutes = 1440,
        ratio = 1.0,
    ),
    classic(
        "ztracker", "Ztracker",
        addresses = listOf("https://ztracker.cc"),
        language = "hu-HU",
        legacyHosts = setOf("ztracker.org"),
        access = ProviderAccess.SEMI_PRIVATE,
        categories = mapOf(
            MOVIES to "7,8,27,28,29,30,31,32,34,35,36,37",
            BOOKS to "3,49",
            TV to "25,26,44,46,47,48,50,51",
            GAMES to "4,45",
            OTHER to "18",
            XXX to "15,16,17,40,41",
            APPS to "1,24",
            MUSIC to "11,12",
        ),
        route = SearchRoute(
            path = "/browse_old.php",
            query = "keywords",
            filter = CategoryFilter.CHECKBOX,
            charset = LegacyCharset.CENTRAL,
            imdb = "keywords",
            fields = mapOf(
                "search_type" to "t_name",
                "ts_type" to "1",
                "sort" to "4",
                "type" to "desc",
            ),
            imdbFields = mapOf("search_type" to "t_description"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats("td:nth-child(11)", "td:nth-child(7)", "td:nth-child(8)", null, "td:nth-child(2)"),
            file = FileLink.BY_ID,
            free = "img[src='./pic/freedownload.gif']",
        ),
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            fields = mapOf("logintype" to "true"),
            selector = "form[action='takelogin.php']",
            useAction = true,
        ),
        minutes = 4320,
        ratio = 0.8,
    ),
)
