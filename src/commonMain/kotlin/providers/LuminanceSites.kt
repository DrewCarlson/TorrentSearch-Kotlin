package torrentsearch.providers

import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

internal val luminanceSites = listOf(
    tracker(
        TrackerFormat.LUMINANCE,
        "cathoderaytube",
        "Cathode-Ray.Tube",
        addresses = listOf("https://www.cathode-ray.tube"),
        aliases = setOf("crt2fa"),
        categories = mapOf(
            GAMES to listOf(13),
            OTHER to listOf(3, 4),
            MOVIES to listOf(1),
            TV to listOf(2),
        ),
        options = TrackerOptions(
            minimumRatio = 1.0,
            login = luminanceLogin("2550|1350|1.25|24|-60"),
            queryKey = "title",
            imdbArea = 1,
        ),
        language = "en-GB",
    ),
    tracker(
        TrackerFormat.LUMINANCE, "empornium", "Empornium",
        addresses = listOf("https://emparadise.rs", "https://www.empornium.sx"),
        legacyHosts = setOf("empornium.sx", "www.empornium.is", "www.empornium.me"),
        aliases = setOf("empornium2fa"),
        categories = mapOf(
            XXX to listOf(
                1, 2, 3, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17,
                18, 19, 20, 21, 22, 23, 24, 25, 26, 27, 29, 30, 34, 35, 36, 37,
                39, 40, 41, 43, 44, 45, 46, 47, 49, 50, 51, 52, 53, 55, 56,
            ),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            login = luminanceLogin("2550|1350|24|-60"),
            queryKey = "title",
        ),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.LUMINANCE,
        "femdomcult",
        "Femdomcult",
        addresses = listOf("https://femdomcult.org"),
        categories = mapOf(
            XXX to listOf(0, 58, 59, 60, 61, 62, 63, 64, 65, 66, 68, 69, 70, 71, 72, 73, 74, 75, 76, 77, 78),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            login = luminanceLogin("2550|1350|24|-60"),
            queryKey = "title",
        ),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.LUMINANCE, "happyfappy", "HappyFappy",
        addresses = listOf("https://www.happyfappy.net"),
        legacyHosts = setOf("www.happyfappy.org"),
        aliases = setOf("happyfappy2fa"),
        categories = mapOf(
            XXX to listOf(1, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            seedMinutes = 4320,
            login = luminanceLogin("2550|1350|24|-60"),
            queryKey = "title",
        ),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.LUMINANCE,
        "kufirc",
        "Kufirc",
        addresses = listOf("https://kufirc.com"),
        aliases = setOf("kufirc2fa"),
        categories = mapOf(
            XXX to listOf(
                5, 6, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21,
                22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37,
                38, 39, 40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 50, 51, 52, 53,
                54, 55, 57,
            ),
            BOOKS to listOf(56),
            GAMES to listOf(7),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            login = luminanceLogin("1920|1080|24|-60"),
            queryKey = "title",
        ),
        language = "hu-HU",
    ),
    tracker(
        TrackerFormat.LUMINANCE,
        "pixelcove",
        "PixelCove",
        addresses = listOf("https://www.pixelcove.me"),
        aliases = setOf("pixelcove2fa"),
        categories = mapOf(
            GAMES to listOf(10, 12, 14, 15, 43, 44, 46, 57, 61, 62, 63, 64, 67, 68, 69, 70, 76, 83),
            APPS to listOf(11, 47, 49, 56, 65, 66, 71),
            OTHER to listOf(48, 54, 59, 72, 75, 77, 78),
            BOOKS to listOf(17, 53, 60),
            MUSIC to listOf(58, 81),
            AUDIO to listOf(52),
        ),
        options = TrackerOptions(
            minimumRatio = 0.5,
            login = luminanceLogin("2550|1350|24|-60"),
            queryKey = "title",
        ),
        language = "en-US",
    ),
)
