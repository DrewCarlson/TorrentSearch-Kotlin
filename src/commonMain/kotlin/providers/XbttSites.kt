package torrentsearch.providers

import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.VIDEO

internal val xbttSites = listOf(
    tracker(
        TrackerFormat.XBTT,
        "theempire",
        "The Empire",
        addresses = listOf("https://theempire.click"),
        categories = mapOf(
            TV to listOf(
                53, 54, 55, 56, 57, 58, 59, 60, 61, 62, 63, 64, 65, 66, 67, 68,
                69, 70, 71, 72, 73, 74, 75, 76, 77, 78, 79, 80, 81, 82, 83, 84,
                85, 200,
            ),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.XBTT,
        "thegeeks",
        "The Geeks",
        addresses = listOf("https://thegeeks.click"),
        contentCategories = setOf(AUDIOBOOKS, BOOKS, DOCUMENTARIES, TV, VIDEO),
        categories = mapOf(
            OTHER to listOf(
                1, 2, 3, 4, 9, 10, 11, 12, 14, 15, 16, 18, 20, 21, 22, 23,
                24, 25, 26, 27, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39,
                40, 41, 42, 43, 44, 45, 46, 47, 48, 49, 52, 53, 54, 55, 56, 58,
                59, 60, 61, 67, 68, 69, 71, 72, 73, 75, 76, 77, 78, 80, 82, 83,
                84, 85, 201, 202, 203, 204, 206, 207, 208, 209, 210, 211, 212, 213, 214, 215,
                216, 217,
            ),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.XBTT,
        "thekitchen",
        "The Kitchen",
        addresses = listOf("https://thekitchen.click"),
        categories = mapOf(
            OTHER to listOf(
                214, 215, 216, 217, 218, 219, 220, 221, 222, 223, 224, 225, 226, 227, 228, 229,
                230, 231, 232, 233, 234, 235, 236, 238, 239, 240, 241, 243, 244, 246, 247, 248,
                249, 250, 251, 253, 254, 255, 256, 257, 259,
            ),
            TV to listOf(237, 242, 245, 252),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.XBTT,
        "theoccult",
        "The Occult",
        addresses = listOf("https://theoccult.click"),
        contentCategories = setOf(AUDIO, BOOKS, VIDEO),
        categories = mapOf(
            OTHER to listOf(
                1, 4, 6, 7, 9, 10, 11, 12, 13, 14, 15, 17, 18, 19, 20, 21,
                25, 26, 28, 29, 30, 31, 32, 33, 34, 35, 49, 51, 52, 53, 54, 55,
                56, 57, 58, 61, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73, 74,
                75, 76, 77,
            ),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.XBTT,
        "theplace",
        "The Place",
        addresses = listOf("https://theplace.click"),
        contentCategories = setOf(AUDIO, BOOKS, VIDEO),
        categories = mapOf(
            OTHER to listOf(39, 40, 41, 42, 43, 44, 45, 47, 57, 58, 59, 64, 200, 201),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.XBTT,
        "theshow",
        "The Show",
        addresses = listOf("https://theshow.click"),
        contentCategories = setOf(APPS, AUDIO, BOOKS, MUSIC, TV, VIDEO),
        categories = mapOf(
            OTHER to listOf(
                1, 4, 6, 7, 9, 10, 11, 13, 17, 21, 25, 26, 29, 30, 32, 49,
                51, 52, 53, 54, 56, 63, 64, 65, 66, 67, 68, 69, 70, 71, 72, 73,
                75, 76, 77, 78, 79, 80, 81, 82, 83, 84, 85, 87, 88, 89, 90, 91,
                92, 93, 94, 200,
            ),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
    tracker(
        TrackerFormat.XBTT,
        "thevault",
        "The Vault",
        addresses = listOf("https://thevault.click"),
        contentCategories = setOf(APPS, AUDIO, BOOKS, VIDEO),
        categories = mapOf(
            OTHER to listOf(
                62, 63, 65, 67, 68, 70, 71, 72, 73, 75, 76, 80, 81, 82, 83, 84,
                85, 90, 91, 92, 93, 94, 95, 96, 97, 98, 99, 100, 101, 102, 103, 104,
                105, 106, 107, 108, 109, 110, 111, 112, 113, 114, 115, 116, 117, 118, 200, 202,
            ),
        ),
        options = TrackerOptions(minimumRatio = 1.0, seedMinutes = 1440),
        language = "en-US",
    ),
)
