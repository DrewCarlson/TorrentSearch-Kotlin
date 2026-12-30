package torrentsearch.providers

import torrentsearch.models.Category.*

internal val speedAppSites = listOf(
    apiTracker(
        "retroflix", "RetroFlix",
        addresses = listOf("https://retroflix.club"),
        legacyHosts = setOf("retroflix.net"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 407),
            MUSIC to listOf(406),
            BOOKS to listOf(409),
            AUDIO to listOf(408),
        ),
        api = ApiOptions(format = ApiFormat.SPEED_APP, auth = ApiAuth.BEARER, imdb = true, delayMillis = 2100),
        options = TrackerOptions(seedMinutes = 7200),
    ),
    apiTracker(
        "speedapp", "SpeedApp.io",
        addresses = listOf("https://speedapp.io"),
        categories = mapOf(
            MOVIES to listOf(2, 7, 8, 10, 17, 24, 29, 35, 38, 57, 59, 61),
            TV to listOf(22, 41, 43, 44, 45, 46, 58, 60, 62, 66),
            GAMES to listOf(11, 52),
            APPS to listOf(1, 14, 19, 37),
            ANIME to listOf(3),
            BOOKS to listOf(6),
            AUDIO to listOf(5),
            MUSIC to listOf(64),
            OTHER to listOf(18, 65, 67),
            DOCUMENTARIES to listOf(9, 63),
            XXX to listOf(15, 47, 48, 49, 50, 51),
        ),
        api = ApiOptions(format = ApiFormat.SPEED_APP, auth = ApiAuth.BEARER, imdb = true),
        options = TrackerOptions(seedMinutes = 2880),
        language = "ro-RO",
    ),
)
