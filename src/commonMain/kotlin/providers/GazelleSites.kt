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

internal val gazelleSites = listOf(
    apiTracker(
        "alpharatio",
        "AlphaRatio",
        addresses = listOf("https://alpharatio.cc"),
        categories = mapOf(
            TV to listOf(1, 2, 3, 4, 5, 6, 7),
            MOVIES to listOf(8, 9, 10, 11, 12, 13, 15),
            XXX to listOf(14, 26),
            ANIME to listOf(16, 17),
            GAMES to listOf(18, 19, 20, 21),
            APPS to listOf(22, 23, 24, 25),
            BOOKS to listOf(27),
            AUDIOBOOKS to listOf(28),
            AUDIO to listOf(29),
            OTHER to listOf(30),
        ),
        api = ApiOptions(
            delayMillis = 3000,
            categoryNames = mapOf(
                "TvSD" to 1, "TvHD" to 2, "TvUHD" to 3,
                "TvDVDRip" to 4, "TvPackSD" to 5, "TvPackHD" to 6,
                "TvPackUHD" to 7, "MovieSD" to 8, "MovieHD" to 9,
                "MovieUHD" to 10, "MoviePackSD" to 11, "MoviePackHD" to 12,
                "MoviePackUHD" to 13, "MovieXXX" to 14, "Bluray" to 15,
                "AnimeSD" to 16, "AnimeHD" to 17, "GamesPC" to 18,
                "GamesxBox" to 19, "GamesPS" to 20, "GamesNin" to 21,
                "AppsWindows" to 22, "AppsMAC" to 23, "AppsLinux" to 24,
                "AppsMobile" to 25, "0dayXXX" to 26, "eBook" to 27,
                "AudioBook" to 28, "Music" to 29, "Misc" to 30,
            ),
        ),
        options = TrackerOptions(login = gazelleLogin),
    ),
    apiTracker(
        "brokenstones",
        "BrokenStones",
        addresses = listOf("https://brokenstones.is"),
        categories = mapOf(
            APPS to listOf(1, 2, 3, 4),
            OTHER to listOf(5, 7, 8),
            AUDIO to listOf(6),
        ),
        api = ApiOptions(
            categoryNames = mapOf(
                "MacOS Apps" to 1,
                "MacOS Games" to 2,
                "iOS Apps" to 3,
                "iOS Games" to 4,
                "Graphics" to 5,
                "Audio" to 6,
                "Tutorials" to 7,
                "Other" to 8,
            ),
        ),
        options = TrackerOptions(login = gazelleLogin),
    ),
    apiTracker(
        "desigaane",
        "DesiGaane",
        addresses = listOf("https://desigaane.rocks"),
        categories = mapOf(
            AUDIO to listOf(1),
        ),
        api = ApiOptions(
            categoryNames = mapOf(
                "Music" to 1,
            ),
        ),
        options = TrackerOptions(login = gazelleLogin),
    ),
    apiTracker(
        "dicmusic",
        "DICMusic",
        addresses = listOf("https://dicmusic.com"),
        legacyHosts = setOf("dicmusic.club"),
        categories = mapOf(
            AUDIO to listOf(1),
            APPS to listOf(2),
        ),
        api = ApiOptions(
            categoryNames = mapOf(
                "Music" to 1,
                "Applications" to 2,
            ),
        ),
        options = TrackerOptions(login = gazelleLogin),
        language = "zh-CN",
    ),
    apiTracker(
        "greatposterwall",
        "GreatPosterWall",
        addresses = listOf("https://greatposterwall.com"),
        categories = mapOf(
            MOVIES to listOf(1),
        ),
        api = ApiOptions(
            imdb = true,
            categoryNames = mapOf(
                "Movies 电影" to 1,
            ),
        ),
        options = TrackerOptions(login = gazelleLogin, minimumRatio = 1.0, seedMinutes = 2880),
        language = "zh-CN",
    ),
    apiTracker(
        "hdforever",
        "HD-Forever",
        addresses = listOf("https://hdf.world"),
        aliases = setOf("hdforever-api", "hd-forever"),
        categories = mapOf(
            MOVIES to listOf(1, 2, 3, 4, 7),
            TV to listOf(5),
            ANIME to listOf(6),
        ),
        api = ApiOptions(auth = ApiAuth.HEADER, imdb = true, tmdb = true, flat = true),
        options = TrackerOptions(seedMinutes = 4320, path = "/api.php"),
        language = "fr-FR",
    ),
    apiTracker(
        "hdonly",
        "HD-Only",
        addresses = listOf("https://hd-only.org"),
        aliases = setOf("hdonly-api", "hd-only"),
        categories = mapOf(
            MOVIES to listOf(1, 101, 103, 107, 113, 114, 115),
            TV to listOf(2, 105),
            ANIME to listOf(106),
            MUSIC to listOf(109),
            DOCUMENTARIES to listOf(111),
            OTHER to listOf(121),
        ),
        api = ApiOptions(auth = ApiAuth.QUERY, tmdb = true, flat = true),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 4320, filter = false),
        language = "fr-FR",
    ),
    apiTracker(
        "hebits",
        "Hebits",
        addresses = listOf("https://hebits.net"),
        categories = mapOf(
            MOVIES to listOf(1, 8),
            TV to listOf(2, 3),
            APPS to listOf(4),
            GAMES to listOf(5),
            AUDIO to listOf(6),
            BOOKS to listOf(7),
            XXX to listOf(9),
            OTHER to listOf(10),
        ),
        api = ApiOptions(imdb = true, flat = true, offset = "+02:00"),
        options = TrackerOptions(
            minimumRatio = 1.0,
            seedMinutes = 10080,
            extra = mapOf("imdbgt" to "0", "imdblt" to "10"),
        ),
        language = "he-IL",
    ),
    apiTracker(
        "orpheus",
        "Orpheus",
        addresses = listOf("https://orpheus.network"),
        categories = mapOf(
            AUDIO to listOf(1),
            APPS to listOf(2),
            BOOKS to listOf(3),
            AUDIOBOOKS to listOf(4),
            OTHER to listOf(5, 6),
            COMICS to listOf(7),
        ),
        api = ApiOptions(
            delayMillis = 3000,
            auth = ApiAuth.TOKEN,
            categoryNames = mapOf(
                "Music" to 1,
                "Applications" to 2,
                "E-Books" to 3,
                "Audiobooks" to 4,
                "E-Learning Videos" to 5,
                "Comedy" to 6,
                "Comics" to 7,
            ),
        ),
    ),
    apiTracker(
        "redacted",
        "Redacted",
        addresses = listOf("https://redacted.sh"),
        legacyHosts = setOf("redacted.ch"),
        categories = mapOf(
            AUDIO to listOf(1),
            APPS to listOf(2),
            BOOKS to listOf(3),
            AUDIOBOOKS to listOf(4),
            OTHER to listOf(5, 6),
            COMICS to listOf(7),
        ),
        api = ApiOptions(
            delayMillis = 3000,
            auth = ApiAuth.RAW,
            categoryNames = mapOf(
                "Music" to 1,
                "Applications" to 2,
                "E-Books" to 3,
                "Audiobooks" to 4,
                "E-Learning Videos" to 5,
                "Comedy" to 6,
                "Comics" to 7,
            ),
        ),
    ),
    apiTracker(
        "secret-cinema",
        "Secret Cinema",
        addresses = listOf("https://secret-cinema.pw"),
        aliases = setOf("secretcinema"),
        categories = mapOf(
            MOVIES to listOf(1),
            AUDIO to listOf(2),
        ),
        api = ApiOptions(
            imdb = true,
            catalogueNumber = true,
            categoryNames = mapOf(
                "Movies" to 1,
                "Music" to 2,
            ),
        ),
        options = TrackerOptions(login = gazelleLogin),
    ),
)
