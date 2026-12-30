package torrentsearch.providers

import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.models.Category
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.Protocol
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

class ZnabSitesTest {
    private fun checkSite(
        id: String,
        endpoint: String,
        category: Category,
        categoryId: Int,
        key: KeyLocation = KeyLocation.QUERY,
        requiresKey: Boolean = true,
        filter: Boolean = true,
        usenet: Boolean = false,
    ) = runTest {
        val namespace = if (usenet) "newznab" else "torznab"
        val mime = if (usenet) "application/x-nzb" else "application/x-bittorrent"
        val server =
            serverWith(
                """
            <rss><channel><$namespace:response total="15"/><item>
            <title>Example</title><enclosure type="$mime" url="https://files.example/download" length="456"/>
            <$namespace:attr name="category" value="$categoryId"/>
            <$namespace:attr name="seeders" value="12"/>
            </item></channel></rss>
        """,
            )
        val site = assertNotNull(BuiltInProviders.find(id))
        assertEquals(requiresKey, site.capabilities.requiresApiKey)
        if (requiresKey) assertIs<ProviderResult.Error.LoginRefused>(site.create(server.client).latest())
        val config = if (requiresKey) ProviderConfig(apiKey = "secret") else ProviderConfig()
        val provider = site.create(server.client, config)
        val page = provider.search(
            TorrentQuery(content = "Example", category = category, limit = 5, page = 2),
        ).success()
        val request = server.requests.single()
        val params = request.url.parameters
        assertEquals(endpoint, request.url.toString().substringBefore('?'))
        assertEquals("Example", params["q"])
        assertEquals("5", params["offset"])
        assertEquals(if (key == KeyLocation.QUERY && requiresKey) "secret" else null, params["apikey"])
        assertEquals(if (key == KeyLocation.HEADER) "secret" else null, request.headers[API_KEY_HEADER])
        assertEquals(
            if (key == KeyLocation.BEARER) {
                "Bearer secret"
            } else {
                null
            },
            request.headers[HttpHeaders.Authorization],
        )
        if (filter) {
            assertContains(params["cat"].orEmpty().split(','), categoryId.toString())
        } else {
            assertNull(params["cat"])
        }
        assertTrue(page.hasMoreResults)
        val item = page.torrents.single()
        assertEquals(id, item.provider)
        assertEquals(category, item.category)
        assertEquals(456L, item.size)
        assertEquals(if (usenet) Protocol.USENET else Protocol.TORRENT, item.protocol)
        assertEquals("https://files.example/download", if (usenet) item.nzbUrl else item.torrentUrl)
        server.client.close()
    }

    @Test
    fun siteSearchModesSelectSupportedIdsAndFallbackText() = runTest {
        val server = serverWith("<rss><channel/></rss>")
        val config = ProviderConfig(apiKey = "secret")
        val query = TorrentQuery(content = "Example", category = MOVIES, imdbId = "tt1727587", tmdbId = 42)
        BuiltInProviders.create("c411", server.client, config).search(query).success()
        BuiltInProviders.create("bluetorrents", server.client, config).search(query).success()
        BuiltInProviders.create("astratorrent", server.client, config)
            .search(TorrentQuery(content = "Example", season = 2, episode = 3)).success()
        val first = server.urls[0].parameters
        val second = server.urls[1].parameters
        val third = server.urls[2].parameters
        assertEquals("tt1727587", first["imdbid"])
        assertEquals("42", second["tmdbid"])
        assertNull(second["imdbid"])
        assertEquals("Example S02E03", third["q"])
        assertNull(third["season"])
    }

    @Test
    fun aniBTSelectsTheRequestedFeed() = runTest {
        val hash = "a".repeat(40)
        val server =
            serverWith(
                """
            <rss><channel><item><title>Example</title><type>manga</type><fileSize>456</fileSize>
            <link>https://anibt.net/view/1</link>
            <enclosure type="application/x-bittorrent" url="magnet:?xt=urn:btih:$hash"/>
            </item></channel></rss>
        """,
            )
        val provider = BuiltInProviders.create("anibt", server.client)
        val page = provider.search(TorrentQuery(content = "Example", category = COMICS)).success()
        assertEquals("https://anibt.net/rss/other/manga.xml?q=Example", server.urls.single().toString())
        val item = page.torrents.single()
        assertEquals(COMICS, item.category)
        assertEquals(456L, item.size)
        assertEquals(hash, item.hash)
        assertNull(item.torrentUrl)
        assertEquals("https://anibt.net/view/1", item.infoUrl)
        assertFalse(page.hasMoreResults)
        assertTrue(provider.latest(page = 2).success().torrents.isEmpty())
        assertEquals(1, server.requests.size)
    }

    @Test
    fun anthelionJsonUsesHeaderAndAvoidsSpendingTokens() = runTest {
        val server =
            serverWith(
                """
            {"response":{"total":1},"item":[{"releaseName":"Example","link":"https://files.example/1?a=b&amp;c=d",
              "guid":"https://anthelion.me/details/1","category":"2000,2040","seeders":"14","imdb":"1234567"}]}
        """,
            )
        val provider = BuiltInProviders.create("anthelion-api", server.client, ProviderConfig(apiKey = "secret"))
        val item = provider.search(TorrentQuery(imdbId = "tt1234567")).success().torrents.single()
        val request = server.requests.single()
        assertEquals("secret", request.headers[API_KEY_HEADER])
        assertFalse("secret" in request.url.toString())
        assertEquals("1234567", request.url.parameters["imdb"])
        assertEquals("json", request.url.parameters["o"])
        assertEquals("none", request.url.parameters["usetoken"])
        assertEquals("https://files.example/1?a=b&c=d", item.torrentUrl)
        assertEquals(MOVIES, item.category)
        assertEquals(14, item.seeds)
        assertEquals(4320, item.minimumSeedMinutes)
        assertEquals(1.0, item.minimumRatio)
    }

    @Test fun testAnimetosho() = checkSite(
        "animetosho",
        "https://feed.animetosho.net/api/torznab",
        ANIME,
        5070,
        key = KeyLocation.NONE,
        requiresKey = false,
    )

    @Test fun animeToshoMovies() = checkSite(
        "animetosho",
        "https://feed.animetosho.net/api/torznab",
        MOVIES,
        2020,
        key = KeyLocation.NONE,
        requiresKey = false,
    )

    @Test fun testAnthelion() = checkSite(
        "anthelion",
        "https://anthelion.me/api.php",
        MOVIES,
        2000,
        key = KeyLocation.HEADER,
        filter = false,
    )

    @Test fun testAstratorrent() = checkSite(
        "astratorrent",
        "https://astratorrent.la/api/torznab.php",
        MOVIES,
        2000,
    )

    @Test fun testBinarybay() = checkSite(
        "binarybay",
        "https://binarybay.cc/torznab/api",
        MOVIES,
        2000,
        key = KeyLocation.HEADER,
    )

    @Test fun testBitagent() = checkSite(
        "bitagent",
        "https://bit-agent.org/torznab/api",
        MOVIES,
        2000,
        key = KeyLocation.HEADER,
    )

    @Test fun testBluetorrents() = checkSite(
        "bluetorrents",
        "https://bluetorrents.com/api/external",
        MOVIES,
        2000,
    )

    @Test fun testC411() = checkSite(
        "c411",
        "https://c411.org/api/torznab",
        GAMES,
        1000,
    )

    @Test fun testCrazyspirits() = checkSite(
        "crazyspirits",
        "https://crazyspirits.com/feed.php",
        MOVIES,
        2000,
    )

    @Test fun testDraupnirr() = checkSite(
        "draupnirr",
        "https://draupnirr.xyz/torznab/api",
        GAMES,
        1000,
        key = KeyLocation.HEADER,
    )

    @Test fun testFileiplay() = checkSite(
        "fileiplay",
        "https://fileiplay.org/torznab/api",
        MOVIES,
        2000,
    )

    @Test fun testNekobt() = checkSite(
        "nekobt",
        "https://nekobt.to/api/torznab/api",
        ANIME,
        5070,
        requiresKey = false,
        filter = false,
    )

    @Test fun testNostradamus() = checkSite(
        "nostradamus",
        "https://nostradamus.foo/api",
        MOVIES,
        2000,
    )

    @Test fun testPandacd() = checkSite(
        "pandacd",
        "https://pandacd.io/api/torznab",
        AUDIO,
        3000,
        key = KeyLocation.NONE,
        requiresKey = false,
    )

    @Test fun testPornotorrent() = checkSite(
        "pornotorrent",
        "https://pornotorrent.com.br/torznab/",
        XXX,
        6000,
        key = KeyLocation.NONE,
        requiresKey = false,
        filter = false,
    )

    @Test fun testRacingforme() = checkSite(
        "racingforme",
        "https://api.racingfor.me/public/torznab",
        TV,
        5000,
    )

    @Test fun testRetrotoon() = checkSite(
        "retrotoon",
        "https://www.retrotoon.world/torznab.php",
        MOVIES,
        2000,
    )

    @Test fun testScenetime() = checkSite(
        "scenetime",
        "https://www.scenetime.com/rss.php",
        GAMES,
        1000,
    )

    @Test fun testShadowbit() = checkSite(
        "shadowbit",
        "https://shadowbit.cc/api/torznab",
        GAMES,
        1000,
    )

    @Test fun testStellarwinds() = checkSite(
        "stellarwinds",
        "https://stellarwinds.me/torznab.php",
        GAMES,
        1000,
    )

    @Test fun testTmghub() = checkSite(
        "tmghub",
        "https://tmghub.org/tmgu/torznab.php",
        MOVIES,
        2000,
    )

    @Test fun testTorrentclaw() = checkSite(
        "torrentclaw",
        "https://torrentclaw.com/api/v1/torznab",
        MOVIES,
        2000,
        key = KeyLocation.BEARER,
        filter = false,
    )

    @Test fun testTr4ker() = checkSite(
        "tr4ker",
        "https://tr4ker.net/api/torznab/all",
        GAMES,
        1000,
        key = KeyLocation.HEADER,
    )

    @Test fun testWorldOfTomorrow() = checkSite(
        "world-of-tomorrow",
        "https://w-o-t.pro/api/torznab.php",
        MOVIES,
        2000,
    )

    @Test fun testYemapt() = checkSite(
        "yemapt",
        "https://www.yemapt.org/openApi/torznab/api",
        MOVIES,
        2000,
    )

    @Test fun testYggreborn() = checkSite(
        "yggreborn",
        "https://api.yggreborn.org/api",
        GAMES,
        1000,
    )

    @Test fun testZxxclub() = checkSite(
        "zxxclub",
        "https://zxxclub.com/api/torznab",
        MOVIES,
        2000,
    )

    @Test fun testTorrentnetwork() = checkSite(
        "torrentnetwork",
        "https://tntracker.org/api/torznab/api",
        MOVIES,
        2000,
    )

    @Test fun testAbnzb() = checkSite(
        "abnzb",
        "https://abnzb.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testAlthub() = checkSite(
        "althub",
        "https://api.althub.co.za/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testAnimetoshoUsenet() = checkSite(
        "animetosho-usenet",
        "https://feed.animetosho.net/api/newznab",
        MOVIES,
        2020,
        key = KeyLocation.NONE,
        requiresKey = false,
        usenet = true,
    )

    @Test fun testDognzb() = checkSite(
        "dognzb",
        "https://api.dognzb.cr/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testDrunkenslug() = checkSite(
        "drunkenslug",
        "https://drunkenslug.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testGingadaddy() = checkSite(
        "gingadaddy",
        "https://www.gingadaddy.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testMiatrix() = checkSite(
        "miatrix",
        "https://www.miatrix.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNewz69() = checkSite(
        "newz69",
        "https://newz69.keagaming.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNinjacentral() = checkSite(
        "ninjacentral",
        "https://ninjacentral.co.za/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzblife() = checkSite(
        "nzblife",
        "https://api.nzb.life/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbcat() = checkSite(
        "nzbcat",
        "https://nzb.cat/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbfinder() = checkSite(
        "nzbfinder",
        "https://nzbfinder.ws/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbgeek() = checkSite(
        "nzbgeek",
        "https://api.nzbgeek.info/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbnoob() = checkSite(
        "nzbnoob",
        "https://www.nzbnoob.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbndx() = checkSite(
        "nzbndx",
        "https://www.nzbndx.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbplanet() = checkSite(
        "nzbplanet",
        "https://api.nzbplanet.net/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testNzbstars() = checkSite(
        "nzbstars",
        "https://nzbstars.com/api",
        MOVIES,
        2000,
        usenet = true,
    )

    @Test fun testTabularasa() = checkSite(
        "tabularasa",
        "https://www.tabula-rasa.pw/api/v1/api",
        MOVIES,
        2000,
        usenet = true,
    )
}
