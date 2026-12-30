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

internal val tsueSites = listOf(
    tracker(
        TrackerFormat.TSUE,
        "bitturk",
        "BiTTuRK",
        addresses = listOf("https://bitturk.net"),
        legacyHosts = setOf("www.bitturk.net"),
        categories = mapOf(
            MOVIES to listOf(1, 16, 31, 38, 40, 77, 113),
            XXX to listOf(112),
            TV to listOf(48, 49, 50, 51),
            AUDIO to listOf(7, 20, 46),
            GAMES to listOf(2),
            BOOKS to listOf(44),
        ),
        options = TrackerOptions(
            minimumRatio = 1.0,
            seedMinutes = 4320,
            login = tsueLogin("form#loginbox_form"),
            queryKey = "keywords",
        ),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.TSUE,
        "bluraytracker",
        "BlurayTracker",
        addresses = listOf("https://bluraytracker.cz"),
        categories = mapOf(
            MOVIES to listOf(1, 17, 31, 33, 34, 41, 45, 48, 49, 51),
            TV to listOf(32, 35, 40, 47),
            DOCUMENTARIES to listOf(38),
            APPS to listOf(6, 18, 19),
            AUDIO to listOf(7, 43),
            AUDIOBOOKS to listOf(39),
            MUSIC to listOf(21, 53),
            GAMES to listOf(2, 3, 4, 26, 27, 28),
            BOOKS to listOf(42),
            OTHER to listOf(36),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            login = tsueLogin("form#sls_form"),
            queryKey = "keywords",
        ),
        language = "cs-CZ",
    ),
    tracker(
        TrackerFormat.TSUE,
        "btnext",
        "BTNext",
        addresses = listOf("https://tracker.btnext.com"),
        categories = mapOf(
            OTHER to listOf(44, 61, 68, 86, 90, 100),
            MOVIES to listOf(
                1, 14, 16, 31, 70, 71, 72, 74, 76, 77, 85, 88, 91, 98, 101, 102,
                103, 104, 108, 113, 114, 115,
            ),
            GAMES to listOf(2, 4, 26, 27, 28, 78, 80, 81, 82, 83, 84, 89, 95, 111),
            TV to listOf(42, 46, 47, 48, 49, 50, 52, 53, 55, 56, 87, 92, 112),
            AUDIO to listOf(7, 93),
            DOCUMENTARIES to listOf(45),
            MUSIC to listOf(20, 21, 32, 33),
            APPS to listOf(6, 18, 19, 34, 62, 63, 66, 79),
            AUDIOBOOKS to listOf(54),
            BOOKS to listOf(57, 59, 60),
            COMICS to listOf(58),
            ANIME to listOf(51, 99, 109, 110),
            XXX to listOf(41, 64, 65, 67, 69),
        ),
        options = TrackerOptions(
            login = tsueLogin("form#loginbox_form"),
            queryKey = "keywords",
            imdbArea = 1,
        ),
        language = "pt-PT",
    ),
    tracker(
        TrackerFormat.TSUE,
        "learnflakes",
        "LearnFlakes",
        addresses = listOf("https://learnflakes.net"),
        categories = mapOf(
            BOOKS to listOf(
                1, 14, 16, 17, 31, 32, 33, 34, 35, 36, 37, 38, 39, 40, 41, 42,
                43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53, 54, 55,
            ),
        ),
        options = TrackerOptions(minimumRatio = 0.5, queryKey = "keywords", pid = 10),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.TSUE,
        "magico",
        "Magico",
        addresses = listOf("https://mpellas.me"),
        legacyHosts = setOf(
            "magico.club", "magico.fun", "magico.info", "magico.one", "magico.to", "trelas.club",
            "trellas.info", "trellas.me", "trellas.net",
        ),
        categories = mapOf(
            MOVIES to listOf(1, 14, 16, 17, 38, 39, 44, 45, 55, 64, 76, 82, 84, 93, 94, 98),
            TV to listOf(52, 53, 54, 63, 70, 83, 86, 87, 92, 99),
            AUDIO to listOf(
                7, 20, 21, 32, 46, 47, 48, 49, 50, 51, 57, 58, 59, 60, 62, 73,
                74, 75, 78, 79, 80, 81, 95, 96, 97, 101, 102, 108,
            ),
            BOOKS to listOf(33, 41, 42, 43, 65, 66, 67, 71, 72, 105),
            APPS to listOf(6, 18, 19, 40),
            GAMES to listOf(2, 27),
            OTHER to listOf(88, 89, 90, 91),
        ),
        options = TrackerOptions(login = tsueLogin("form#loginbox_form"), queryKey = "keywords", post = true),
        language = "el-GR",
    ),
    tracker(
        TrackerFormat.TSUE, "musebootlegs", "MuseBootlegs",
        access = ProviderAccess.SEMI_PRIVATE,
        addresses = listOf("https://musebootlegs.com"),
        legacyHosts = setOf("www.musebootlegs.com"),
        categories = mapOf(
            MUSIC to listOf(
                3, 4, 6, 7, 8, 9, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22,
                23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38,
                39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53, 54,
                55, 56, 57, 58, 59, 60, 61, 62, 63, 65, 66, 67, 68, 69, 70, 71,
            ),
            OTHER to listOf(5, 12),
        ),
        options = TrackerOptions(
            minimumRatio = 1.0,
            login = tsueLogin("form#loginbox_form"),
            queryKey = "keywords",
        ),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.TSUE,
        "pornorip",
        "Pornorip",
        addresses = listOf("https://www.pornorip.si"),
        categories = mapOf(
            XXX to listOf(1),
        ),
        options = TrackerOptions(minimumRatio = 0.5, queryKey = "keywords", filter = false),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.TSUE,
        "tornado",
        "Tornado",
        addresses = listOf("https://www.tornado.si"),
        categories = mapOf(
            MOVIES to listOf(32, 33, 34),
            DOCUMENTARIES to listOf(35),
            ANIME to listOf(36),
            MUSIC to listOf(37, 38, 39),
            GAMES to listOf(40, 41, 43, 47),
            APPS to listOf(44),
            BOOKS to listOf(45, 46),
            TV to listOf(48, 53),
            XXX to listOf(49, 50),
            OTHER to listOf(51, 52),
        ),
        options = TrackerOptions(
            minimumRatio = 1.0,
            seedMinutes = 2880,
            login = tsueLogin("form#sls_form"),
            queryKey = "keywords",
        ),
        language = "sl-SI",
    ),
    tracker(
        TrackerFormat.TSUE,
        "torrent-turk",
        "TOrrent-tuRK",
        addresses = listOf("https://torrent-turk.de"),
        legacyHosts = setOf("torrent-turk.co", "torrent-turk.org"),
        categories = mapOf(
            MOVIES to listOf(
                149, 151, 152, 153, 154, 155, 156, 157, 159, 160, 161, 162, 163, 190, 193, 195,
                198, 199, 200, 201, 202,
            ),
            TV to listOf(164, 165, 166, 167, 168, 169, 188, 189, 191, 192, 195, 198, 199, 200, 201, 202),
            DOCUMENTARIES to listOf(185),
            AUDIO to listOf(171, 172, 173, 184),
            MUSIC to listOf(174),
            APPS to listOf(175, 176, 179),
            OTHER to listOf(177),
            BOOKS to listOf(178, 183),
            GAMES to listOf(180, 181),
        ),
        options = TrackerOptions(minimumRatio = 0.7, queryKey = "keywords"),
        language = "tr-TR",
    ),
    tracker(
        TrackerFormat.TSUE,
        "turktorrent",
        "TurkTorrent",
        addresses = listOf("https://turktorrent.us"),
        legacyHosts = setOf("turktorrent1.in"),
        categories = mapOf(
            MOVIES to listOf(
                18, 20, 24, 28, 30, 35, 36, 39, 40, 41, 57, 59, 63, 66, 69, 76,
                77, 83, 84, 85, 86, 87, 88, 89, 93, 98, 101, 102, 103, 105,
            ),
            OTHER to listOf(51, 52, 53, 56, 62),
            TV to listOf(
                31, 32, 33, 34, 35, 38, 40, 41, 54, 57, 66, 77, 83, 84, 85, 86,
                87, 88, 89, 93, 98, 101, 102, 103, 104, 105,
            ),
            BOOKS to listOf(65),
            APPS to listOf(47, 48, 49, 50, 96),
            AUDIO to listOf(42, 43, 44, 45),
            GAMES to listOf(2, 16, 46),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            seedMinutes = 4320,
            queryKey = "keywords",
            searchType = "names",
        ),
        language = "tr-TR",
    ),
)
