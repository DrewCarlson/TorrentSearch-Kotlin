package torrentsearch.providers

import io.ktor.http.HttpHeaders
import io.ktor.http.ParametersBuilder
import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import torrentsearch.DownloadType.MAGNET
import torrentsearch.DownloadType.TORRENT_FILE
import torrentsearch.ProviderAccess
import torrentsearch.internal.int
import torrentsearch.internal.text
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
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.PASSKEY

private fun ParametersBuilder.appendMediaIds(lookup: Lookup) {
    lookup.tmdbId?.let { value -> append("tmdbid", value.toString()) }
    lookup.query.season?.let { value -> append("season", value.toString()) }
    lookup.query.episode?.let { value -> append("ep", value.toString()) }
}

internal val hellasHutCategories = mapOf(
    ANIME to "85,28,47,48,50,51",
    APPS to "77,20,19,68,21,18,57",
    BOOKS to "52,80",
    AUDIOBOOKS to "86",
    DOCUMENTARIES to "9,53,54",
    MOVIES to "55,1,2,42,78,58,84,4,69,3,67,73,72",
    GAMES to "17,11,10,13",
    OTHER to "56",
    AUDIO to "71,59",
    MUSIC to "23,22,25",
    TV to "35,34,79,5,6,7,60,41,61,82,83,62,63,64,65,66",
)

internal val memberApiSites = listOf(
    member(
        "abnormal-api", "Abnormal (API)", listOf("https://api.abn.lol"),
        Endpoint("/api/Release/Search", "name", category = "categoryId") {
            categories("categoryId", it.category, CategoryEncoding.REPEATED)
            append("name", it.text)
            append("resultByPage", "100")
            append("sort", "Created")
            append("sortDirection", "DESC")
        },
        JsonListing(
            "",
            file = "downloadUrl",
            date = "created",
            grabs = "completed",
            hash = "infoHash",
            category = "categoryId",
            free = "freeleech",
        ) { row, id ->
            "https://abn.lol/Torrent/Details?ReleaseId=$id" to row.text("downloadUrl")
        },
        setOf(TORRENT_FILE),
        language = "fr-FR",
        auth = MemberAuth(setOf(API_KEY), HttpHeaders.Authorization, bearer = true, website = "https://abn.lol"),
        categories = mapOf(
            TV to "1,9",
            MOVIES to "2",
            DOCUMENTARIES to "3",
            ANIME to "4",
            GAMES to "5",
            APPS to "6",
            BOOKS to "7",
        ),
        aliases = setOf("abnormal"),
        legacyHosts = setOf("abnormal.ws", "abn.lol"),
        ratio = 1.0,
        seedMinutes = 5760,
    ),
    member(
        "alabala-api", "AlaBala (API)", listOf("https://alabala.net"),
        Endpoint("/api.php", "q", category = "cat") {
            append("action", "torrents")
            append("q", it.text)
            categories("cat", it.category)
            append("sort", "added")
            append("dir", "desc")
            append("per_page", "100")
        },
        JsonListing(
            "data",
            category = "category.id",
            free = "freeleech",
        ),
        setOf(TORRENT_FILE),
        language = "bg-BG",
        auth = bearerAccount,
        categories = mapOf(
            ANIME to "9",
            APPS to "26",
            DOCUMENTARIES to "27",
            BOOKS to "28",
            GAMES to "2,12",
            MOVIES to "24,25,14,10,11,15,16",
            MUSIC to "23,4",
            TV to "17,18,19,20,21,22",
            XXX to "6",
        ),
        aliases = setOf("alabala"),
        seedMinutes = 4320,
    ),
    member(
        "amigosshare", "Amigos Share Club", listOf("https://amigos-share.club"),
        Endpoint("/api/v1/torrents", "q", category = "categories[]", imdbKey = "imdb", tmdb = "tmdb") {
            categories("categories[]", it.category)
            append("q", if (it.imdb) "" else it.text)
            if (it.imdb) append("imdb", it.text)
            it.tmdbId?.let { value -> append("tmdb", value.toString()) }
        },
        JsonListing(
            "data",
            title = "title",
            date = "published_at",
            grabs = "grabs",
            category = "indexer_category",
            factor = "download_volume_factor",
        ),
        setOf(TORRENT_FILE),
        language = "pt-BR",
        auth = bearerAccount,
        categories = mapOf(
            MOVIES to "4",
            OTHER to "68,47,69,8,67,1",
            BOOKS to "58,54,62,5",
            GAMES to "34,7,81,82,39,33,64,50,83,41,72,73,74,75,45,32,65,76,77,46,78,79,80,84,85,86,87",
            APPS to "24,36,25,49,6,27,26,28,71",
            COMICS to "20,57",
            TV to "3",
            AUDIOBOOKS to "56",
            XXX to "2,photos,straight,gay,lesbian,trans,hentai",
            ANIME to "anime",
        ),
        legacyHosts = setOf("amigos-share.club", "cliente.amigos-share.club"),
    ),
    member(
        "bitbazis", "Bit-Bázis", listOf("https://bitbazis.net"),
        Endpoint("/browse.php", "q", category = "c#") {
            categories("c#", it.category)
            append("q", it.text)
            append("incl", "0")
            append("sort", "4")
            append("type", "desc")
            append("ajax", "1")
        },
        JsonListing(
            "torrents",
        ) { _, id ->
            "/details.php?id=$id" to "/download.php?torrent=$id"
        },
        setOf(TORRENT_FILE),
        language = "hu-HU",
        categories = mapOf(
            XXX to "66,33,89",
            MOVIES to "15,83,94,64,92",
            TV to "22",
            MUSIC to "25,26,84,71,24",
            BOOKS to "27",
            APPS to "81",
            GAMES to "31",
            ANIME to "69,91",
            OTHER to "14",
        ),
        seedMinutes = 960,
    ),
    member(
        "czteam-api", "CZTeam (API)", listOf("https://czteam.me"),
        Endpoint("/api.php", "query", category = "category", imdb = true) {
            append("action", "search-torrents")
            append("passkey", it.passkey)
            append("type", if (it.imdb) "imdb" else "name")
            append("query", it.text)
            it.query.season?.let { value -> append("season", value.toString()) }
            it.query.episode?.let { value -> append("episode", value.toString()) }
            categories("category", it.category)
            append("limit", "100")
            append("tip", "1")
        },
        JsonListing(
            "",
            info = "url",
            file = "download_link",
            date = "upload_date",
            category = "category_id",
            free = "freeleech",
        ),
        setOf(TORRENT_FILE),
        language = "ro-RO",
        auth = passkeyAccount,
        categories = mapOf(
            XXX to "1",
            APPS to "4,9,22,31",
            TV to "5,7,32,34",
            AUDIO to "6",
            GAMES to "12,21",
            MOVIES to "19,20,28,29,33,36,37,38",
            ANIME to "23",
            OTHER to "24",
            BOOKS to "25",
            MUSIC to "30,35",
        ),
        aliases = setOf("czteam"),
        seedMinutes = 4320,
    ),
    member(
        "flood",
        "Flood",
        listOf("https://flood.st"),
        Endpoint("/api/torrents", "name", imdbKey = "imdb_id", tmdb = "tmdb_id") {
            append("name", if (it.imdb) "" else it.text)
            it.query.season?.let { value -> append("show_season_number", value.toString()) }
            it.query.episode?.let { value -> append("show_episode_number", value.toString()) }
            it.tmdbId?.let { value -> append("tmdb_id", value.toString()) }
            if (it.imdb) append("imdb_id", it.text)
            append("order_by", "id")
            append("order_dir", "desc")
            append("limit", "100")
        },
        JsonListing(
            "items",
            info = "main_url",
            date = "created_at",
            category = "media_type",
            factor = "download_accounting_factor",
        ),
        setOf(TORRENT_FILE),
        auth = bearerAccount,
        seedMinutes = 7200,
        contentCategories = setOf(MOVIES, TV),
    ),
    member(
        "hellashut-api", "HellasHut (API)", listOf("https://hellashut.net"),
        Endpoint("/api.php", "search", category = "c[]") {
            append("passkey", it.passkey)
            categories("c[]", it.category)
            append("search", it.text)
            append("incldead", "1")
        },
        JsonListing(
            "torrents",
            info = "details",
            file = "dl",
            free = "freeleech",
        ),
        setOf(TORRENT_FILE),
        language = "el-GR",
        auth = passkeyAccount,
        categories = hellasHutCategories,
        legacyHosts = setOf("hellashut.de"),
        ratio = 1.0,
        seedMinutes = 14400,
        serviceId = "hellashut",
    ),
    member(
        "hqmusic", "HQMusic", listOf("https://tracker.hqmusic.info"),
        Endpoint("/api/v1/torrents", "q", page = "page") {
            append("q", it.text)
            append("page", it.page.toString())
            append("limit", it.limit.toString())
            append("include_pinned", "0")
            append("mode", "keyword")
            append("sort", "added")
            append("dir", "desc")
        },
        JsonListing(
            "items",
            size = "size_bytes",
            date = "added_at",
            discount = {
                when (it.int("sp_state")) {
                    2, 4 -> 0.0
                    5, 6 -> 0.5
                    7 -> 0.3
                    else -> 1.0
                }
            },
        ) { _, id ->
            "/torrents/$id" to "/download.php?id=$id"
        },
        setOf(TORRENT_FILE),
        language = "vi-VN",
        categories = mapOf(AUDIO to ""),
        ratio = 0.4,
        seedMinutes = 3600,
        pageSize = 50,
    ),
    member(
        "milkie", "Milkie", listOf("https://milkie.cc"),
        Endpoint("/api/v1/torrents", "query", category = "categories") {
            append("ps", "100")
            append("query", it.text)
            categories("categories", it.category)
        },
        JsonListing(
            "torrents",
            title = "releaseName",
            date = "createdAt",
            grabs = "downloaded",
            discount = { 0.0 },
        ) { _, id ->
            "/browse/$id" to ("/api/v1/torrents/$id/torrent?key=" + key.encodeURLParameter())
        },
        setOf(TORRENT_FILE),
        auth = MemberAuth(setOf(API_KEY), "x-milkie-auth"),
        categories = mapOf(
            MOVIES to "1",
            TV to "2",
            AUDIO to "3",
            GAMES to "4",
            BOOKS to "5",
            APPS to "6",
            XXX to "7",
        ),
        ratio = 1.0,
        seedMinutes = 2880,
    ),
    member(
        "polishtracker-api", "PolishTracker (API)", listOf("https://api.pte.nu"),
        Endpoint("/api/v3/torrents", "search", category = "cat[]", imdbKey = "imdb_id") {
            append("search", if (it.imdb) "" else it.text)
            append("page_size", "100")
            if (it.imdb) append("imdb_id", ImdbFormat.DIGITS.encode(it.text))
            categories("cat[]", it.category)
        },
        JsonListing(
            "torrents",
            grabs = "completed",
        ) { _, id ->
            "https://pte.nu/torrents/$id" to "/api/v3/torrents/$id/download"
        },
        setOf(TORRENT_FILE),
        language = "pl-PL",
        auth = MemberAuth(setOf(API_KEY), "API-Key", downloadHeader = true, website = "https://pte.nu"),
        categories = mapOf(
            APPS to "1,3",
            MUSIC to "2",
            GAMES to "4,10",
            BOOKS to "5",
            MOVIES to "6,7,9",
            AUDIO to "8",
            TV to "11,12,14",
            XXX to "13",
            AUDIOBOOKS to "15",
        ),
        aliases = setOf("polishtracker"),
        legacyHosts = setOf("polishtracker.net", "pte.nu"),
        ratio = 1.0,
        seedMinutes = 4320,
    ),
    member(
        "rousi-pro", "Rousi.pro", listOf("https://rousi.pro"),
        Endpoint("/api/v1/torrents", "query") {
            append("query", it.text)
            append("sort", "published_DESC")
            append("limit", "50")
        },
        JsonListing(
            "items",
            size = "size_bytes",
            date = "uploaded_at",
            grabs = "completed",
            category = "category.id",
            discount = { if (it.text("promotion")?.contains("free") == true) 0.0 else 1.0 },
        ) { _, id ->
            "/torrents/$id" to "/api/v1/torrents/$id/download"
        },
        setOf(TORRENT_FILE),
        language = "zh-CN",
        ratio = 1.0,
        seedMinutes = 1440,
        pageSize = 50,
    ),
    member(
        "swarmazon-api", "Swarmazon (API)", listOf("https://swarmazon.club"),
        Endpoint("/api/search.php", "filter", imdbKey = "media_ref") {
            append("api_key", it.key)
            append("filter", if (it.imdb) "" else it.text)
            if (it.imdb) append("media_ref", it.text)
            append("limit", "100")
        },
        JsonListing(
            "data",
            info = "torrent",
            file = "download",
            date = "upload_timestamp",
            grabs = "completed",
            hash = "hash",
            category = "categoryid",
            free = "freeleech",
        ),
        setOf(TORRENT_FILE),
        auth = apiAccount,
        aliases = setOf("swarmazon"),
        ratio = 1.1,
    ),
    member(
        "torrentleech", "TorrentLeech",
        listOf(
            "https://www.torrentleech.org",
            "https://www.torrentleech.cc",
            "https://www.torrentleech.me",
            "https://www.tleechreload.org",
            "https://www.tlgetin.cc",
            "https://rss.torrentleech.cc",
        ),
        Endpoint("/torrents/browse/list", "query", category = "categories", imdb = true, route = {
            buildString {
                append("/torrents/browse/list")
                if (category.isNotEmpty()) append("/categories/$category")
                if (imdb) append("/imdbID/$segment") else append("/exact/1/query/$segment")
                if (latest) append("/newfilter/2")
                append("/orderby/added/order/desc")
            }
        }) {},
        JsonListing(
            "torrentList",
            date = "addedTimestamp",
            grabs = "completed",
            category = "categoryID",
            factor = "download_multiplier",
        ) { row, id ->
            "/torrent/$id" to row.text("filename")?.let { "/download/$id/" + it.encodeURLPathPart() }
        },
        setOf(TORRENT_FILE),
        login = LoginForm(
            "/user/account/login/",
            "/user/account/login/",
            selector = "form[name=login-form]",
            useAction = true,
        ),
        categories = mapOf(
            MOVIES to "8,9,11,37,43,14,12,13,47,15,29,36",
            TV to "26,32,27,35,44",
            GAMES to "17,18,19,40,20,21,39,49,22,28,30,48,50",
            APPS to "42,23,24,25,33",
            OTHER to "38",
            ANIME to "34",
            BOOKS to "45",
            COMICS to "46",
            AUDIO to "31",
            MUSIC to "16",
        ),
        legacyHosts = setOf("v4.torrentleech.org"),
        ratio = 1.0,
        seedMinutes = 14400,
    ),
    member(
        "trackerzero", "TrackerZero", listOf("https://trackerzero.it"),
        Endpoint("/api/torrents", "q", page = "page") {
            append("limit", it.limit.toString())
            append("page", it.page.toString())
            append("q", it.text)
            append("sort_by", "created_at")
            append("sort_dir", "desc")
        },
        JsonListing(
            "items",
            date = "created_at",
            grabs = "completed",
            category = "category.id",
        ) { _, id ->
            "/torrent/$id" to ("/api/torrents/$id/download-rss?passkey=" + passkey.encodeURLParameter())
        },
        setOf(TORRENT_FILE),
        language = "it-IT",
        auth = MemberAuth(setOf(API_KEY, PASSKEY), HttpHeaders.Authorization, bearer = true),
        ratio = 1.0,
        seedMinutes = 1440,
    ),
    member(
        "ultrabits-api", "Ultrabits (API)", listOf("https://ultrabits.org"),
        Endpoint("/v1/jackett/search", "q", category = "cat", imdbKey = "imdbid", tmdb = "tmdbid") {
            append("q", if (it.imdb) "" else it.text)
            append("apikey", it.key)
            categories("cat", it.category)
            if (it.imdb) append("imdbid", ImdbFormat.DIGITS.encode(it.text))
            appendMediaIds(it)
            append("sort", "added")
            append("order", "desc")
            append("limit", "100")
        },
        JsonListing(
            "data",
            info = "detailsUrl",
            file = "downloadUrl",
            date = "addedAt",
            grabs = "grabs",
            hash = "infoHash",
            category = "categorySlug",
            factor = "downloadvolumefactor",
        ),
        setOf(TORRENT_FILE),
        language = "sv-SE",
        auth = apiAccount,
        categories = mapOf(
            MOVIES to "Movie-x264,Movie-x265,Movie-UHD,Movie-Remux,Movie-BD,Movie-DVD,Movie-WEB,Movie-Subpack",
            TV to "TV-x264,TV-x265,TV-UHD,TV-WEB,TV-DVD,TV-Nordic,TV-Remux,TV-BD,TV-Subpack",
            MUSIC to "FLAC,MP3,MusicVid,MusicDisc",
            AUDIO to "Podcast",
            GAMES to "Game-PC,Game-PS,Game-Xbox,Game-NSW",
            APPS to "0DAY,App-ISO,App-Mobile",
            BOOKS to "eBook,Magazine",
            AUDIOBOOKS to "AudioBook",
            COMICS to "Comic",
        ),
        aliases = setOf("ultrabits"),
    ),
    member(
        "v3x", "V3X", listOf("https://api.v3x.club"),
        Endpoint("/indexer/search", "q", category = "cat", tmdb = "tmdbid") {
            append("apikey", it.key)
            append("q", it.text)
            categories("cat", it.category)
            appendMediaIds(it)
            append("freeleech", "0")
            append("limit", "100")
        },
        JsonListing(
            "results",
            title = "title",
            info = "details",
            file = "download",
            date = "pubdate",
            grabs = "grabs",
            hash = "infohash",
            factor = "downloadvolumefactor",
        ),
        setOf(TORRENT_FILE),
        language = "fr-FR",
        auth = MemberAuth(setOf(API_KEY), website = "https://v3x.club"),
        categories = mapOf(
            GAMES to "1000,4050",
            MOVIES to "2000",
            AUDIO to "3000,3050",
            MUSIC to "3010,3020,3040",
            AUDIOBOOKS to "3030",
            APPS to "4000,4030,4070",
            TV to "5000",
            ANIME to "5070",
            DOCUMENTARIES to "5080",
            BOOKS to "7000,7010,7020,7040,7050",
            COMICS to "7030",
            OTHER to "8000",
        ),
        legacyHosts = setOf("v3x.club", "v3x.tw"),
        seedMinutes = 2880,
    ),
    member(
        "postman-api", "Postman (API)", listOf(legacyHttp("tracker2.postman.i2p")),
        Endpoint("/api/torrents", "name") {
            append("name", it.text)
            append("sort_id", "1")
            append("filter_id", "-1")
            append("catfilter_id", "-1")
            append("entries", "100")
        },
        JsonListing(
            "torrents",
            file = "download_link",
            category = "category_id",
            magnet = "magnet_link",
            discount = { 0.0 },
        ),
        setOf(MAGNET, TORRENT_FILE),
        access = ProviderAccess.SEMI_PRIVATE,
        auth = MemberAuth(setOf(API_KEY), "X-Postman-Token", downloadHeader = true),
        serviceId = "postman",
    ),
)
