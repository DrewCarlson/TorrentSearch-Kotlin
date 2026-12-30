package torrentsearch.providers

import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.models.Category
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class Unit3dSitesTest {
    @Test
    fun legacyApiUsesCategoryNamesAndTextEpisodes() = runTest {
        val server =
            serverWith(
                """
            {"data":[{"id":1,"attributes":{"name":"Example","category":"TV","featured":true,
            "freeleech":false,"double_upload":false,"download_link":"https://files.example/download"}}]}
        """,
            )
        val site = BuiltInProviders.create("hawke-uno", server.client, ProviderConfig(apiKey = "key"))
        val item = site.search(TorrentQuery(content = "Example", season = 2, episode = 3)).success().torrents.single()
        val params = server.urls.single().parameters
        assertEquals("Example S02E03", params["name"])
        assertNull(params["seasonNumber"])
        assertEquals(TV, item.category)
        assertEquals(2.0, item.uploadFactor)
        assertEquals(0.0, item.downloadFactor)
    }

    @Test
    fun sharedCategoryIdsPreserveTheRequestedCategory() = runTest {
        val server =
            serverWith(
                """
            {"data":[{"id":1,"attributes":{"name":"Example","category_id":6,
            "download_link":"https://files.example/download"}}]}
        """,
            )
        val site = BuiltInProviders.create("seedpool", server.client, ProviderConfig(apiKey = "key"))
        for (category in listOf(MOVIES, ANIME)) {
            assertEquals(category, site.latest(category).success().torrents.single().category)
        }
        assertNull(site.latest().success().torrents.single().category)
    }

    private fun checkSite(
        id: String,
        endpoint: String,
        category: Category,
        categoryId: Int,
        seedMinutes: Int?,
        filter: Boolean = true,
    ) = runTest {
        val server =
            serverWith(
                """
            {"data":[{"id":44,"attributes":{"name":"Example","category_id":$categoryId,
              "download_link":"https://files.example/passkey","release_year":2020,"freeleech":true,
              "seeders":14,"size":10000000000}}],"meta":{"last_page":3}}
        """,
            )
        val site = assertNotNull(BuiltInProviders.find(id))
        val provider = site.create(server.client, ProviderConfig(apiKey = "secret"))
        assertIs<ProviderResult.Error.LoginRefused>(site.create(server.client).latest())
        val page = provider.search(TorrentQuery(content = "Example", category = category, page = 2)).success()
        val request = server.requests.single()
        val params = request.url.parameters
        assertEquals(endpoint, request.url.toString().substringBefore('?'))
        assertEquals("Bearer secret", request.headers[HttpHeaders.Authorization])
        assertFalse("secret" in request.url.toString())
        assertEquals("Example", params["name"])
        assertEquals("100", params["perPage"])
        assertEquals("2", params["page"])
        if (filter) {
            assertContains(params.getAll("categories[]").orEmpty(), categoryId.toString())
        } else {
            assertNull(params["categories[]"])
        }
        assertTrue(page.hasMoreResults)
        val item = page.torrents.single()
        assertEquals(id, item.provider)
        assertEquals(category, item.category)
        assertEquals(2020, item.year)
        assertEquals(seedMinutes, item.minimumSeedMinutes)
        assertEquals(0.0, item.downloadFactor)
        assertEquals("https://files.example/passkey", item.torrentUrl)
        assertNull(item.magnetUrl)
        server.client.close()
    }

    @Test fun test0dayfiles() = checkSite(
        "0dayfiles",
        "https://0dayfiles.net/api/torrents/filter",
        MOVIES,
        9,
        10080,
    )

    @Test fun test3dvault() = checkSite(
        "3dvault",
        "https://3dvault.org/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testAither() = checkSite(
        "aither",
        "https://aither.cc/api/torrents/filter",
        MOVIES,
        1,
        7200,
    )

    @Test fun testAnimecove() = checkSite(
        "animecove",
        "https://animecove.moe/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testAnimeworld() = checkSite(
        "animeworld",
        "https://animeworld.cx/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testArabicsource() = checkSite(
        "arabicsource",
        "https://arabicsource.net/api/torrents/filter",
        MOVIES,
        1,
        null,
    )

    @Test fun testAsiancinema() = checkSite(
        "asiancinema",
        "https://eiga.moi/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testBitporn() = checkSite(
        "bitporn",
        "https://bitporn.eu/api/torrents/filter",
        XXX,
        54,
        4320,
    )

    @Test fun testBlutopia() = checkSite(
        "blutopia",
        "https://blutopia.cc/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testCapybarabr() = checkSite(
        "capybarabr",
        "https://capybarabr.com/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testCinematik() = checkSite(
        "cinematik",
        "https://cinematik.net/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testClearjav() = checkSite(
        "clearjav",
        "https://clearjav.com/api/torrents/filter",
        XXX,
        1,
        10080,
        filter = false,
    )

    @Test fun testConcertos() = checkSite(
        "concertos",
        "https://concertos.live/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testDanishbits() = checkSite(
        "danishbits",
        "https://danishbits.me/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testDarkpeers() = checkSite(
        "darkpeers",
        "https://darkpeers.org/api/torrents/filter",
        MOVIES,
        1,
        8640,
    )

    @Test fun testDatascene() = checkSite(
        "datascene",
        "https://datascene.xyz/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testDeepWater() = checkSite(
        "deep-water",
        "https://deep-water.info/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testDesitorrents() = checkSite(
        "desitorrents",
        "https://torrent.desi/api/v1/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testDreadvault() = checkSite(
        "dreadvault",
        "https://dreadvault.org/api/torrents/filter",
        MOVIES,
        1,
        7200,
    )

    @Test fun testEmuwarez() = checkSite(
        "emuwarez",
        "https://emu-warez.com/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testF1carreras() = checkSite(
        "f1carreras",
        "https://f1carreras.xyz/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testFunzone() = checkSite(
        "funzone",
        "https://myfunzone.org/api/torrents/filter",
        MOVIES,
        3,
        4320,
    )

    @Test fun testG3minitr4ck3r() = checkSite(
        "g3minitr4ck3r",
        "https://gemini-tracker.org/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testGenerationfree() = checkSite(
        "generationfree",
        "https://generation-free.org/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testHawkeUno() = checkSite(
        "hawke-uno",
        "https://hawke.uno/api/torrents/filter",
        MOVIES,
        1,
        7200,
    )

    @Test fun testHdUnit3d() = checkSite(
        "hd-unit3d",
        "https://hd-united.vn/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testHdolimpo() = checkSite(
        "hdolimpo",
        "https://hd-olimpo.club/api/torrents/filter",
        MOVIES,
        1,
        5760,
    )

    @Test fun testHdtorrentsit() = checkSite(
        "hdtorrentsit",
        "https://hdtorrents.eu/api/torrents/filter",
        MOVIES,
        1,
        null,
    )

    @Test fun testHdzero() = checkSite(
        "hdzero",
        "https://hdzero.org/api/torrents/filter",
        MOVIES,
        1,
        7200,
    )

    @Test fun testHellenicHd() = checkSite(
        "hellenic-hd",
        "https://hellenic-hd.cc/api/torrents/filter",
        MOVIES,
        1,
        20160,
    )

    @Test fun testHhd() = checkSite(
        "hhd",
        "https://homiehelpdesk.net/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testInfinityhd() = checkSite(
        "infinityhd",
        "https://infinityhd.net/api/torrents/filter",
        MOVIES,
        1,
        7200,
    )

    @Test fun testItatorrents() = checkSite(
        "itatorrents",
        "https://itatorrents.xyz/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testJmeReunit3d() = checkSite(
        "jme-reunit3d",
        "https://jme-reunit3d.de/api/torrents/filter",
        MOVIES,
        1,
        5760,
    )

    @Test fun testJptv4us() = checkSite(
        "jptv4us",
        "https://jptv4.us/api/torrents/filter",
        ANIME,
        1,
        10080,
    )

    @Test fun testLastdigitalunderground() = checkSite(
        "lastdigitalunderground",
        "https://theldu.to/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testLatTeam() = checkSite(
        "lat-team",
        "https://lat-team.com/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testLocadora() = checkSite(
        "locadora",
        "https://locadora.cc/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testLst() = checkSite(
        "lst",
        "https://lst.gg/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testLuminarr() = checkSite(
        "luminarr",
        "https://luminarr.me/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testMalayabits() = checkSite(
        "malayabits",
        "https://malayabits.cc/api/torrents/filter",
        MOVIES,
        1,
        1440,
    )

    @Test fun testMidnightscene() = checkSite(
        "midnightscene",
        "https://midnightscene.cc/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testMilnueve() = checkSite(
        "milnueve",
        "https://tracker.milnueve.cc/api/torrents/filter",
        MOVIES,
        1,
        20160,
    )

    @Test fun testMonikadesign() = checkSite(
        "monikadesign",
        "https://monikadesign.uk/api/torrents/filter",
        ANIME,
        8,
        null,
    )

    @Test fun testNightbloom() = checkSite(
        "nightbloom",
        "https://nightbloom.cx/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testNirvana() = checkSite(
        "nirvana",
        "https://nirvana.li/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testNobs() = checkSite(
        "nobs",
        "https://nobs.rawsmoke.net/api/torrents/filter",
        MOVIES,
        1,
        5760,
    )

    @Test fun testNordicbytes() = checkSite(
        "nordicbytes",
        "https://nordicbytes.org/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testNordicquality() = checkSite(
        "nordicquality",
        "https://nordicq.org/api/torrents/filter",
        AUDIOBOOKS,
        8,
        4320,
    )

    @Test fun testOldtoonsworld() = checkSite(
        "oldtoonsworld",
        "https://oldtoons.world/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testOnlyencodes() = checkSite(
        "onlyencodes",
        "https://onlyencodes.cc/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testParabellumhd() = checkSite(
        "parabellumhd",
        "https://parabellumhd.cx/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testPeergarden() = checkSite(
        "peergarden",
        "https://peergarden.org/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testPodzemlje() = checkSite(
        "podzemlje",
        "https://podzemlje.net/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testPolishtorrent() = checkSite(
        "polishtorrent",
        "https://polishtorrent.top/api/torrents/filter",
        APPS,
        6,
        14400,
    )

    @Test fun testPortugas() = checkSite(
        "portugas",
        "https://portugas.org/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testRacing4everyone() = checkSite(
        "racing4everyone",
        "https://racing4everyone.eu/api/torrents/filter",
        TV,
        72,
        10080,
    )

    @Test fun testRastastugan() = checkSite(
        "rastastugan",
        "https://rastastugan.org/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testReelflix() = checkSite(
        "reelflix",
        "https://reelflix.cc/api/torrents/filter",
        MOVIES,
        1,
        null,
    )

    @Test fun testRetromoviesclub() = checkSite(
        "retromoviesclub",
        "https://retro-movies.club/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testRockethd() = checkSite(
        "rockethd",
        "https://rocket-hd.cc/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testSagmire() = checkSite(
        "sagmire",
        "https://sagmire.org/api/torrents/filter",
        XXX,
        10,
        2880,
    )

    @Test fun testSamaritano() = checkSite(
        "samaritano",
        "https://samaritano.cc/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testSapibr() = checkSite(
        "sapibr",
        "https://sapibr.com/api/torrents/filter",
        BOOKS,
        1,
        7200,
    )

    @Test fun testSeedcore() = checkSite(
        "seedcore",
        "https://seedcore.net/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testSeedpool() = checkSite(
        "seedpool",
        "https://seedpool.org/api/torrents/filter",
        TV,
        2,
        14400,
    )

    @Test fun testSextorrent() = checkSite(
        "sextorrent",
        "https://sextorrent.myds.me/api/torrents/filter",
        XXX,
        4,
        10080,
    )

    @Test fun testShadow() = checkSite(
        "shadow",
        "https://shadow.vip3ra.org/api/torrents/filter",
        MOVIES,
        2,
        4320,
    )

    @Test fun testShareisland() = checkSite(
        "shareisland",
        "https://shareisland.org/api/torrents/filter",
        MOVIES,
        1,
        8640,
    )

    @Test fun testSkipthecommercials() = checkSite(
        "skipthecommercials",
        "https://skipthecommercials.xyz/api/torrents/filter",
        MOVIES,
        1,
        5760,
    )

    @Test fun testSportscora() = checkSite(
        "sportscora",
        "https://sportscora.com/api/torrents/filter",
        MOVIES,
        1,
        1440,
    )

    @Test fun testSportshd() = checkSite(
        "sportshd",
        "https://www.sportshd.online/api/torrents/filter",
        TV,
        11,
        4320,
    )

    @Test fun testTeamflix() = checkSite(
        "teamflix",
        "https://tracker.teamflix.cc/api/torrents/filter",
        MOVIES,
        7,
        6000,
    )

    @Test fun testTheleachzone() = checkSite(
        "theleachzone",
        "https://tlzdigital.com/api/torrents/filter",
        TV,
        2,
        5760,
    )

    @Test fun testTheoldschool() = checkSite(
        "theoldschool",
        "https://theoldschool.cc/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testThorhub() = checkSite(
        "thorhub",
        "https://thorhub.eu/api/torrents/filter",
        GAMES,
        4,
        10080,
    )

    @Test fun testTorrenteros() = checkSite(
        "torrenteros",
        "https://torrenteros.org/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testTorrenthr() = checkSite(
        "torrenthr",
        "https://www.torrenthr.org/api/torrents/filter",
        ANIME,
        31,
        4320,
    )

    @Test fun testTurkseed() = checkSite(
        "turkseed",
        "https://turkseed.com/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testUploadcx() = checkSite(
        "uploadcx",
        "https://upload.cx/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )

    @Test fun testUpscalevault() = checkSite(
        "upscalevault",
        "https://upscalevault.com/api/torrents/filter",
        MOVIES,
        1,
        20160,
    )

    @Test fun testUtopia() = checkSite(
        "utopia",
        "https://utp.to/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testVietmediaf() = checkSite(
        "vietmediaf",
        "https://tracker.vietmediaf.store/api/torrents/filter",
        MOVIES,
        1,
        10080,
    )

    @Test fun testYuscene() = checkSite(
        "yuscene",
        "https://yu-scene.net/api/torrents/filter",
        MOVIES,
        1,
        7200,
    )

    @Test fun testZenith() = checkSite(
        "zenith",
        "https://znth.cx/api/torrents/filter",
        MOVIES,
        1,
        4320,
    )

    @Test fun testZootoons() = checkSite(
        "zootoons",
        "https://zootoons.org/api/torrents/filter",
        MOVIES,
        1,
        2880,
    )
}
