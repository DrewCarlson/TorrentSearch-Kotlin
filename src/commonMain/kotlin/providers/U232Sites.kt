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
    path = "/browse.php",
    query = "search",
    filter = CategoryFilter.NONE,
    fields = mapOf("searchin" to "title", "incldead" to "1", "sort" to "4", "type" to "desc"),
)

private val sharedLayout = Listing(
    row = "tr",
    details = "a[href*='details.php?']",
    stats = ListingStats(
        "td:nth-last-child(5)",
        "td:nth-last-child(3)",
        "td:nth-last-child(2)",
        "td:nth-last-child(4)",
    ),
)

internal val u232Sites = listOf(
    classic(
        "abtorrents", "ABtorrents",
        addresses = listOf("https://usefultrash.net"),
        language = "en-US",
        legacyHosts = setOf("abtorrents.me", "abtorrents.xyz"),
        categories = mapOf(
            AUDIOBOOKS to (
                "10,20,30,40,50,70,80,90,100,130,140,150,160,170,175,180,190,200," +
                    "205,207,210,215,220,230,240,250,260,265,270,280,285,290,300,310"
                ),
            BOOKS to (
                "400,410,420,430,435,450,460,470,480,490,500,510,520,530,540,560,565,570," +
                    "580,590,600,610,620,630,640,645,650,660,665,670,690,700,710,720"
                ),
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf("searchin" to "title", "incldead" to "1", "only_free" to "0"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-last-child(4) div[title^='Size']",
                "a[title$='Seeders']",
                "a[title$='Leechers']",
                "a[href^='snatches.php?id=']",
            ),
            free = "tr.freeleech_color",
        ),
        minutes = 20160,
    ),
    classic(
        "mdan", "MDAN",
        addresses = listOf("https://bt.mdan.org"),
        language = "pt-BR",
        categories = mapOf(
            ANIME to "1,2,5",
            MOVIES to "3,6",
            COMICS to "7",
            AUDIO to "4",
        ),
        route = sharedRoute,
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats(
                "td:nth-child(6)",
                "a[href$='seeders']",
                "a[href$='leechers']",
                "td:nth-child(4)",
            ),
            file = FileLink.BY_TORRENT,
            free = "img[src='./pic/free.gif']",
        ),
        login = LoginForm(page = null, submit = "/takelogin.php"),
        ratio = 0.4,
    ),
    classic(
        "metalguru", "MetalGuru",
        addresses = listOf("https://metalguru.me"),
        language = "en-US",
        categories = mapOf(
            MUSIC to "31,47,51",
            ANIME to "58",
            APPS to "1,39",
            BOOKS to "2,46",
            MOVIES to "10,57,59",
            AUDIO to "29,32,50,52,53,62",
            GAMES to "61",
            OTHER to "45",
            TV to "54,60,63",
            XXX to "56",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            imdb = "search",
            fields = mapOf(
                "searchin" to "title",
                "incldead" to "1",
                "only_free" to "0",
                "sort" to "4",
                "type" to "desc",
            ),
            imdbFields = mapOf("searchin" to "descr"),
        ),
        layout = Listing(
            row = "tr",
            details = "a[href*='details.php?']",
            stats = ListingStats("td:nth-child(8)", null, null, "td:nth-child(9)"),
            free = "a.infofree",
        ),
        login = LoginForm(
            page = null,
            submit = "/takelogin.php",
            fields = mapOf("use_ssl" to "1", "submitme" to "X"),
        ),
        ratio = 1.0,
    ),
    classic(
        "peeratiko", "Peeratiko",
        addresses = listOf("https://peeratiko.org"),
        language = "el-GR",
        categories = mapOf(
            APPS to "2,3,4,54,57,58",
            BOOKS to "39,47",
            COMICS to "56",
            GAMES to "5,6,7,8",
            MOVIES to (
                "1,9,10,13,14,15,16,17,18,19,21,22,60,62,64,67,69,71," +
                    "72"
                ),
            AUDIO to "23,24,26,27,29",
            MUSIC to "25,28,36",
            OTHER to "40,59,61",
            TV to "12,30,31,32,33,34,35,53,63,65,66,68,70,73",
            DOCUMENTARIES to "11",
        ),
        route = sharedRoute,
        layout = sharedLayout,
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            fields = mapOf("use_ssl" to "1", "keeplogged" to "1"),
            selector = "form[action='takelogin.php']",
            useAction = true,
        ),
        minutes = 10080,
        ratio = 1.0,
    ),
    classic(
        "r3vwtf", "R3V WTF!",
        addresses = listOf("https://r3vuk.wtf"),
        language = "en-US",
        categories = mapOf(
            APPS to "1",
            OTHER to "39",
            MOVIES to "10,17,20,26,36,44,46",
            MUSIC to "22,34,40",
            AUDIO to "14,37,38,42,53",
            BOOKS to "24",
            GAMES to "51",
            TV to "15,16,23,49",
            XXX to "50",
        ),
        route = SearchRoute(
            path = "/browse.php",
            query = "search",
            filter = CategoryFilter.CHECKBOX,
            fields = mapOf(
                "searchin" to "title",
                "incldead" to "1",
                "only_free" to "0",
                "sort" to "4",
                "type" to "2",
            ),
        ),
        layout = sharedLayout,
        login = LoginForm(
            page = "/login.php",
            submit = "/login.php",
            fields = mapOf("submitme" to "X"),
            selector = "form[action='takelogin.php']",
            useAction = true,
        ),
        minutes = 1440,
        ratio = 1.0,
    ),
)
