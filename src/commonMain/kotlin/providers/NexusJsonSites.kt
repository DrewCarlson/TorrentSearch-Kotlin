package torrentsearch.providers

import torrentsearch.ProviderDefinition
import torrentsearch.models.Category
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

private val twoStepLogin = LoginForm(fields = loginFields + ("secret" to ""), twoStep = true)

private fun MutableList<ProviderDefinition>.nexus(
    name: String,
    display: String,
    addresses: List<String>,
    categories: Map<Category, List<Int>>,
    legacyHosts: Set<String> = emptySet(),
    minimumRatio: Double? = null,
    seedMinutes: Int? = null,
    login: LoginForm? = null,
    imdbArea: Int? = 4,
    doubanArea: Int? = if (imdbArea != null) 1 else null,
    layout: Layout = Layout.STANDARD,
    special: Set<Int> = emptySet(),
    htmlRatio: Double? = minimumRatio,
    htmlMinutes: Int? = seedMinutes,
    hitAndRun: HitAndRun? = null,
) {
    add(
        tracker(
            TrackerFormat.NEXUS_JSON,
            name,
            display,
            addresses,
            categories,
            TrackerOptions(minimumRatio = minimumRatio, seedMinutes = seedMinutes),
            legacyHosts = legacyHosts,
        ),
    )
    add(
        tracker(
            TrackerFormat.NEXUS_HTML,
            "$name-html",
            "$display (HTML)",
            addresses,
            categories,
            TrackerOptions(
                login = login,
                imdbArea = imdbArea,
                doubanArea = doubanArea,
                layout = layout,
                special = special,
                minimumRatio = htmlRatio,
                seedMinutes = htmlMinutes,
                hitAndRun = hitAndRun,
            ),
            legacyHosts = legacyHosts,
            serviceId = name,
        ),
    )
}

internal val pairedNexusSites = buildList {
    nexus(
        "13city",
        "13City",
        addresses = listOf("https://13city.org"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            BOOKS to listOf(409),
            AUDIOBOOKS to listOf(409),
            DOCUMENTARIES to listOf(413),
        ),
        minimumRatio = 2.0,
        seedMinutes = 1440,
    )
    nexus(
        "1ptbar",
        "1ptbar",
        addresses = listOf("https://1ptba.com"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            APPS to listOf(410),
            GAMES to listOf(411),
            BOOKS to listOf(412),
            OTHER to listOf(409),
            XXX to listOf(610, 611, 612, 613, 614, 615, 616, 617, 618, 619, 620, 621, 622, 623, 624, 625),
        ),
        special = (610..625).toSet(),
        layout = Layout.TRAILING,
    )
    nexus(
        "alingpt",
        "alingPT",
        addresses = listOf("https://pt.aling.de"),
        categories = mapOf(
            ANIME to listOf(405),
            TV to listOf(402),
            MOVIES to listOf(401),
            DOCUMENTARIES to listOf(404),
        ),
        minimumRatio = 2.0,
        seedMinutes = 2880,
    )
    nexus(
        "baozipt",
        "baoziPT",
        addresses = listOf("https://p.t-baozi.cc"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407, 410),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            OTHER to listOf(409),
        ),
        minimumRatio = 2.0,
        seedMinutes = 1440,
    )
    nexus(
        "crabpt",
        "CrabPT (蟹黄堡)",
        addresses = listOf("https://crabpt.vip"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407, 413),
            AUDIO to listOf(408),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            DOCUMENTARIES to listOf(404),
            OTHER to listOf(409, 412),
            COMICS to listOf(415),
            GAMES to listOf(414),
            AUDIOBOOKS to listOf(411),
            BOOKS to listOf(410),
        ),
        minimumRatio = 1.0,
        seedMinutes = 1440,
        login = twoStepLogin,
        special = setOf(410, 411, 412, 414, 415),
    )
    nexus(
        "cyanbug",
        "cyanbug (大青虫)",
        addresses = listOf("https://cyanbug.net"),
        categories = mapOf(
            OTHER to listOf(409),
            AUDIO to listOf(408),
            MUSIC to listOf(406),
            TV to listOf(402, 403, 407),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MOVIES to listOf(401),
        ),
        seedMinutes = 4320,
        login = twoStepLogin,
    )
    nexus(
        "daxiangjiao",
        "DaXiangJiao (大香蕉)",
        addresses = listOf("https://pt.daxiangjiao.org"),
        categories = mapOf(
            MOVIES to listOf(401, 410),
            TV to listOf(402, 403, 405, 407, 411, 412),
            DOCUMENTARIES to listOf(404),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            OTHER to listOf(409),
        ),
        seedMinutes = 1440,
        imdbArea = null,
        special = setOf(410, 411, 412),
    )
    nexus(
        "depthstudio",
        "Depth Studio",
        addresses = listOf("https://dstudio.me"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            OTHER to listOf(409),
        ),
        seedMinutes = 2880,
    )
    nexus(
        "discfan", "DiscFan",
        addresses = listOf("https://discfan.net"),
        categories = mapOf(
            MOVIES to listOf(401, 402, 403, 404, 405, 406, 410),
            TV to listOf(411, 416, 417),
            AUDIO to listOf(414),
            DOCUMENTARIES to listOf(413),
            ANIME to listOf(419),
        ),
        minimumRatio = 0.9,
        seedMinutes = 1440,
        login = standardLogin,
        htmlMinutes = null,
        doubanArea = null,
    )
    nexus(
        "freefarm",
        "Free Farm (自由农场)",
        addresses = listOf("https://pt.0ff.cc"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 404, 408),
            DOCUMENTARIES to listOf(403),
            ANIME to listOf(405),
            MUSIC to listOf(406, 407),
            OTHER to listOf(409, 410, 411, 412, 413, 414, 418, 419, 420, 421, 422, 423, 424, 425, 426, 427, 428),
            BOOKS to listOf(415),
            APPS to listOf(416),
            GAMES to listOf(417),
        ),
        special = (413..426).toSet(),
        htmlMinutes = 4320,
        hitAndRun = HitAndRun(10080),
    )
    nexus(
        "hdbao",
        "HDBao",
        addresses = listOf("https://hdbao.cc"),
        categories = mapOf(
            TV to listOf(402, 403, 405, 407),
            MOVIES to listOf(401),
            DOCUMENTARIES to listOf(404),
            AUDIO to listOf(409),
            MUSIC to listOf(406, 408),
            BOOKS to listOf(410),
            OTHER to listOf(411),
        ),
        imdbArea = null,
    )
    nexus(
        "hdvideo",
        "HDVideo",
        addresses = listOf("https://hdvideo.top"),
        categories = mapOf(
            AUDIO to listOf(406),
            MUSIC to listOf(408),
            TV to listOf(402, 403, 407),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MOVIES to listOf(401),
        ),
        seedMinutes = 1440,
        login = twoStepLogin,
        layout = Layout.SIXTH,
    )
    nexus(
        "kufei",
        "Kufei (库非)",
        addresses = listOf("https://kufei.org"),
        categories = mapOf(
            GAMES to listOf(410),
            BOOKS to listOf(411),
            AUDIO to listOf(408),
            APPS to listOf(412),
            TV to listOf(402, 403, 407, 415),
            AUDIOBOOKS to listOf(416),
            OTHER to listOf(409, 413),
            MUSIC to listOf(406, 414),
            ANIME to listOf(405),
            DOCUMENTARIES to listOf(404),
            MOVIES to listOf(401),
        ),
        minimumRatio = 1.0,
    )
    nexus(
        "lajidui",
        "lajidui",
        addresses = listOf("https://pt.lajidui.top"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407, 412),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405, 410),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            OTHER to listOf(409, 415),
            BOOKS to listOf(411),
            GAMES to listOf(413),
            APPS to listOf(414),
            AUDIOBOOKS to listOf(416),
        ),
        minimumRatio = 2.0,
        seedMinutes = 2880,
    )
    nexus(
        "lemonhd-net",
        "LemonHD.net",
        addresses = listOf("https://lemonhd.net"),
        categories = mapOf(
            MOVIES to listOf(401, 408),
            AUDIO to listOf(402),
            ANIME to listOf(403),
            MUSIC to listOf(404),
            DOCUMENTARIES to listOf(405),
            TV to listOf(406, 407),
            OTHER to listOf(409),
        ),
        minimumRatio = 1.0,
        login = standardLogin,
    )
    nexus(
        "longpt",
        "LongPT",
        addresses = listOf("https://longpt.org"),
        categories = mapOf(
            MUSIC to listOf(406, 408),
            AUDIOBOOKS to listOf(410),
            OTHER to listOf(409, 411),
            TV to listOf(402, 403, 407),
            ANIME to listOf(405),
            DOCUMENTARIES to listOf(404),
            MOVIES to listOf(401),
        ),
        login = LoginForm(fields = mapOf("secret" to ""), twoStep = true),
    )
    nexus(
        "musopia",
        "Musopia (音乐乌托邦)",
        addresses = listOf("https://www.musopia.vip"),
        categories = mapOf(
            MUSIC to listOf(406, 407, 408),
            AUDIO to listOf(409),
        ),
        minimumRatio = 1.0,
        seedMinutes = 8640,
        imdbArea = null,
    )
    nexus(
        "nicept",
        "NicePT",
        addresses = listOf("https://www.nicept.net"),
        categories = mapOf(
            XXX to listOf(401, 402, 403, 404, 500, 501, 503, 504),
        ),
        minimumRatio = 1.0,
        seedMinutes = 4320,
        imdbArea = null,
    )
    nexus(
        "oshenpt",
        "OshenPT",
        addresses = listOf("https://www.oshen.win"),
        categories = mapOf(
            MOVIES to listOf(401),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            TV to listOf(402, 403, 407),
            MUSIC to listOf(406),
            OTHER to listOf(409),
            AUDIO to listOf(408),
            GAMES to listOf(410),
        ),
        login = LoginForm(fields = loginFields, twoStep = true),
        imdbArea = 1,
    )
    nexus(
        "phoenixpt",
        "PhoenixPT (凤凰PT)",
        addresses = listOf("https://pt.521.best"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402),
            ANIME to listOf(404),
            BOOKS to listOf(403),
            COMICS to listOf(407),
            GAMES to listOf(405),
            AUDIO to listOf(406),
            XXX to listOf(408),
        ),
        minimumRatio = 2.0,
        seedMinutes = 2880,
    )
    nexus(
        "ptcafe",
        "PTCafe (咖啡)",
        addresses = listOf("https://ptcafe.club"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            OTHER to listOf(409),
        ),
        minimumRatio = 0.8,
        login = twoStepLogin,
    )
    nexus(
        "ptgtk",
        "PT GTK",
        addresses = listOf("https://pt.gtkpw.xyz"),
        legacyHosts = setOf("pt.gtk.pw"),
        categories = mapOf(
            MOVIES to listOf(401),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            TV to listOf(402, 403, 407),
            MUSIC to listOf(406),
            OTHER to listOf(409, 412),
            AUDIO to listOf(408, 411),
            BOOKS to listOf(410),
        ),
        login = twoStepLogin,
    )
    nexus(
        "ptsbao",
        "PTSBAO",
        addresses = listOf("https://ptsbao.club"),
        categories = mapOf(
            OTHER to listOf(409, 424),
            MOVIES to listOf(401, 423),
            DOCUMENTARIES to listOf(404),
            AUDIO to listOf(414),
            ANIME to listOf(405),
            TV to listOf(402, 403),
        ),
        doubanArea = null,
    )
    nexus(
        "ptskit",
        "PTSKIT",
        addresses = listOf("https://www.ptskit.org"),
        categories = mapOf(
            TV to listOf(401, 402, 403, 405, 409),
            MOVIES to listOf(404),
            MUSIC to listOf(408),
            ANIME to listOf(407),
            OTHER to listOf(406),
            XXX to listOf(410, 411, 412, 413, 414, 415, 416),
        ),
        minimumRatio = 1.0,
        seedMinutes = 1440,
        special = (410..416).toSet(),
    )
    nexus(
        "ptzone",
        "PTzone",
        addresses = listOf("https://ptzone.xyz"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407, 409),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            AUDIO to listOf(406),
            OTHER to listOf(408),
            APPS to listOf(410),
            GAMES to listOf(411),
        ),
    )
    nexus(
        "railgunpt",
        "RailgunPT",
        addresses = listOf("https://bilibili.download"),
        categories = mapOf(
            AUDIO to listOf(408),
            OTHER to listOf(409, 420),
            TV to listOf(402, 403, 407),
            MUSIC to listOf(406),
            ANIME to listOf(405),
            DOCUMENTARIES to listOf(404),
            COMICS to listOf(419),
            GAMES to listOf(412),
            BOOKS to listOf(411),
            APPS to listOf(410),
            MOVIES to listOf(401),
        ),
        minimumRatio = 1.0,
        login = twoStepLogin,
    )
    nexus(
        "soulvoice",
        "SoulVoice (聆音Club)",
        addresses = listOf("https://pt.soulvoice.club"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            OTHER to listOf(407, 409),
            AUDIO to listOf(408),
        ),
        minimumRatio = 2.0,
        seedMinutes = 4320,
        login = twoStepLogin,
        layout = Layout.TRAILING,
    )
    nexus(
        "ultrahd",
        "UltraHD",
        addresses = listOf("https://ultrahd.net"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(416),
            OTHER to listOf(417),
        ),
        htmlRatio = 2.0,
        htmlMinutes = 10080,
        hitAndRun = HitAndRun(20160, 3.0),
    )
    nexus(
        "vc-lib",
        "VC-Lib",
        addresses = listOf("https://pt.vclib.online"),
        categories = mapOf(
            OTHER to listOf(403, 405, 408),
            APPS to listOf(406, 409),
            GAMES to listOf(407),
            MUSIC to listOf(402),
            AUDIO to listOf(401, 404),
        ),
        minimumRatio = 0.8,
        seedMinutes = 1440,
        imdbArea = null,
        htmlMinutes = null,
    )
    nexus(
        "xdy",
        "XDY (修道院)",
        addresses = listOf("https://xdypt.vip"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 403, 407),
            DOCUMENTARIES to listOf(404),
            ANIME to listOf(405),
            MUSIC to listOf(406),
            AUDIO to listOf(408),
            OTHER to listOf(409),
            GAMES to listOf(410),
        ),
        seedMinutes = 1440,
    )
    nexus(
        "xloli",
        "xloli",
        addresses = listOf("https://mua.xloli.cc"),
        legacyHosts = setOf("share.ilolicon.com"),
        categories = mapOf(
            MOVIES to listOf(401),
            TV to listOf(402, 430),
            ANIME to listOf(405),
            AUDIO to listOf(408),
            MUSIC to listOf(410),
            DOCUMENTARIES to listOf(404),
            GAMES to listOf(412),
            APPS to listOf(413),
            OTHER to listOf(411),
            XXX to listOf(418, 419, 420, 422, 423, 424, 425, 426, 427, 428, 429),
        ),
        special = setOf(418, 419, 420, 422, 423, 424, 425, 426, 427, 428, 429),
    )
    nexus(
        "zmpt",
        "ZmPT (织梦)",
        addresses = listOf("https://zmpt.cc"),
        categories = mapOf(
            OTHER to listOf(409),
            DOCUMENTARIES to listOf(422),
            ANIME to listOf(417),
            MUSIC to listOf(427),
            MOVIES to listOf(401),
            TV to listOf(402, 403),
            AUDIO to listOf(423),
            AUDIOBOOKS to listOf(424),
            APPS to listOf(425),
            GAMES to listOf(426),
        ),
        htmlRatio = 0.4,
        htmlMinutes = 1440,
        hitAndRun = HitAndRun(4320, 1.0),
    )
}
