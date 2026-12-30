package torrentsearch.providers

import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX

internal val avistaZSites = listOf(
    apiTracker(
        "animez",
        "AnimeZ",
        addresses = listOf("https://animez.to"),
        categories = mapOf(
            ANIME to listOf(0, 1, 3, 4, 5, 6),
            MOVIES to listOf(2),
            COMICS to listOf(7),
            BOOKS to listOf(8, 9),
        ),
        api = ApiOptions(
            format = ApiFormat.AVISTAZ,
            auth = ApiAuth.BEARER,
            imdb = true,
            tmdb = true,
            anime = true,
        ),
    ),
    apiTracker(
        "avistaz",
        "AvistaZ",
        addresses = listOf("https://avistaz.to"),
        categories = mapOf(
            MOVIES to listOf(1),
            TV to listOf(2),
        ),
        api = ApiOptions(format = ApiFormat.AVISTAZ, auth = ApiAuth.BEARER, imdb = true, tmdb = true),
    ),
    apiTracker(
        "cinemaz",
        "CinemaZ",
        addresses = listOf("https://cinemaz.to"),
        categories = mapOf(
            MOVIES to listOf(1),
            TV to listOf(2),
        ),
        api = ApiOptions(format = ApiFormat.AVISTAZ, auth = ApiAuth.BEARER, imdb = true, tmdb = true),
    ),
    apiTracker(
        "exoticaz",
        "ExoticaZ",
        addresses = listOf("https://exoticaz.to"),
        categories = mapOf(
            XXX to listOf(1, 2, 3, 4, 5, 6, 7, 8),
        ),
        api = ApiOptions(format = ApiFormat.AVISTAZ, auth = ApiAuth.BEARER, imdb = true, tmdb = true),
    ),
    apiTracker(
        "privatehd",
        "PrivateHD",
        addresses = listOf("https://privatehd.to"),
        categories = mapOf(
            MOVIES to listOf(1),
            TV to listOf(2),
        ),
        api = ApiOptions(format = ApiFormat.AVISTAZ, auth = ApiAuth.BEARER, imdb = true, tmdb = true),
    ),
)
