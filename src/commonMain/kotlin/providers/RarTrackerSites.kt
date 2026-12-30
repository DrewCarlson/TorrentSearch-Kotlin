package torrentsearch.providers

import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

internal val rarTrackerSites = listOf(
    classic(
        "digitalcore", "DigitalCore",
        addresses = listOf("https://digitalcore.club", "https://prxy.digitalcore.club"),
        language = "en-US",
        aliases = setOf("digitalcore-api"),
        categories = mapOf(
            MOVIES to "1,2,3,4,5,6,7,38",
            TV to "8,9,10,11,12,13,14,15",
            OTHER to "17",
            APPS to "18,20,21,27,33",
            MUSIC to "22,23,24,39,40",
            AUDIO to "29",
            GAMES to "25,26,43",
            XXX to "30,31,32,34,35,36,37,41,42",
            AUDIOBOOKS to "44",
            BOOKS to "28",
        ),
        route = SearchRoute(
            path = "/api/v1/torrents",
            query = "searchText",
            filter = CategoryFilter.ARRAY,
            paging = Paging.INDEX,
            imdb = "searchText",
            fields = mapOf(
                "dead" to "true", "extendedDead" to "true", "extendedSearch" to "false",
                "freeleech" to "false", "limit" to "100", "order" to "desc",
                "page" to "search", "section" to "all", "sort" to "d",
                "stereoscopic" to "false", "watchview" to "false",
            ),
            pageSize = 100,
        ),
        feed = Feed.RAR_KEY,
        minutes = 7200,
        ratio = 1.0,
    ),
    classic(
        "dirtybytes", "DirtyBytes",
        addresses = listOf("https://dirtybytes.net", "https://trackerprxy.dirtybytes.net"),
        language = "en-US",
        aliases = setOf("dirtybytes-api"),
        categories = mapOf(
            XXX to (
                "1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18," +
                    "19,20,21,22,23,24,25,26"
                ),
        ),
        route = SearchRoute(
            path = "/api/v1/torrents",
            query = "searchText",
            filter = CategoryFilter.ARRAY,
            paging = Paging.INDEX,
            fields = mapOf(
                "limit" to "100",
                "page" to "search",
                "section" to "all",
                "sort" to "d",
                "order" to "desc",
                "dead" to "true",
            ),
            pageSize = 100,
        ),
        feed = Feed.RAR_PASSKEY,
        minutes = 7200,
        ratio = 1.0,
    ),
    classic(
        "superbits", "Superbits",
        addresses = listOf("https://superbits.org", "https://superbits.cc"),
        language = "sv-SE",
        categories = mapOf(
            MOVIES to "1,4,5,6,7,21,24,25",
            TV to "2,8,18,26,27,28",
            BOOKS to "3,11",
            AUDIOBOOKS to "9",
            MUSIC to "10,23",
            AUDIO to "12,13",
            OTHER to "14",
            GAMES to "15,17,19,20",
            APPS to "16",
            XXX to "22",
        ),
        route = SearchRoute(
            path = "/api/v1/torrents",
            query = "searchText",
            filter = CategoryFilter.ARRAY,
            paging = Paging.INDEX,
            imdb = "searchText",
            fields = mapOf(
                "dkaudio" to "false", "dksub" to "false", "enaudio" to "false",
                "ensub" to "false", "extendedSearch" to "false", "fiaudio" to "false",
                "fisub" to "false", "freeleech" to "false", "limit" to "100",
                "noaudio" to "false", "nosub" to "false", "order" to "desc",
                "page" to "search", "section" to "all", "sort" to "d",
                "stereoscopic" to "false", "sweaudio" to "false", "swesub" to "false",
                "watchview" to "false",
            ),
            pageSize = 100,
        ),
        feed = Feed.RAR_COOKIE,
        minutes = 2880,
        ratio = 1.1,
    ),
)
