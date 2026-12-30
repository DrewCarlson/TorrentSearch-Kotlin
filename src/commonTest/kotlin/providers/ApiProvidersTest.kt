package torrentsearch.providers

import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.models.Category
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

class ApiProvidersTest {
    private val config = ProviderConfig(apiKey = "private-key")
    private val addresses = listOf("https://tracker.example")
    private val hash = "0123456789abcdef0123456789abcdef01234567"
    private val torrentSite = znab("test", "Test", addresses, Protocol.TORRENT, path = "/search/api")
    private val categories = mapOf(Category.TV to listOf(2, 4), Category.MOVIES to listOf(1))
    private val jsonSite = unit3d("test", "Test", addresses, categories)

    @Test
    fun catalogMatchesProvidersWithoutRequests() {
        val server = serverWith("")
        val sites = BuiltInProviders.definitions
        assertEquals(sites.size, sites.map { it.id }.distinct().size)
        assertEquals(
            setOf("piratebay", "yts", "eztv", "1337x"),
            sites.filter {
                it.enabledByDefault
            }.map { it.id }.toSet(),
        )
        assertEquals("nyaa", BuiltInProviders.find("NyaaSi")?.id)
        assertEquals("piratebay", BuiltInProviders.find("ThePirateBay")?.id)
        assertEquals("libre", sites.single { it.isSample }.id)
        assertSame(BuiltInProviders.find("The Pirate Bay"), BuiltInProviders.findByHost("APIBAY.ORG."))
        assertEquals("nzbgeek", BuiltInProviders.findByHost("nzbgeek.info")?.id)
        assertNull(BuiltInProviders.findByHost("tracker.nyaa.si"))
        val geek = assertNotNull(BuiltInProviders.find("nzbgeek"))
        assertEquals(ProviderAccess.PRIVATE, geek.access)
        assertEquals(setOf(DownloadType.NZB), geek.downloads)
        assertEquals(ProviderAccess.UNKNOWN, jsonSite.access)
        assertNull(BuiltInProviders.find("test"))
        for (site in sites) {
            val provider = site.create(server.client)
            assertSame(site, BuiltInProviders.find(site.id))
            assertSame(site.capabilities, provider.capabilities)
            assertEquals(site.name, provider.name)
            assertEquals(site.addresses, provider.knownBaseUrls)
            assertEquals(site.protocol, provider.protocol)
            assertEquals(site.categories.keys, site.capabilities.categories)
        }
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun sharedHostsRequireAProtocol() {
        for (host in listOf("feed.animetosho.net", "feed.animetosho.org")) {
            assertNull(BuiltInProviders.findByHost(host))
            assertEquals("animetosho", BuiltInProviders.findByHost(host, Protocol.TORRENT)?.id)
            assertEquals("animetosho-usenet", BuiltInProviders.findByHost(host, Protocol.USENET)?.id)
        }
        assertNull(BuiltInProviders.findByHost("aither.cc", Protocol.USENET))
        assertEquals("aither", BuiltInProviders.find("aither-api")?.id)
    }

    @Test
    fun torznabUnderstandsBothNamespacesAndPreservesRules() = runTest {
        val server =
            serverWith(
                """
            <rss><channel><newznab:response total="13"/>
              <item><title>Example S01E02</title><guid>123</guid>
                <enclosure type="application/x-bittorrent" url="https://tracker.example/key/secret/file" length="12345"/>
                <torznab:attr name="infohash" value="${hash.uppercase()}"/>
                <torznab:attr name="seeders" value="5"/><torznab:attr name="peers" value="8"/>
                <torznab:attr name="minimumratio" value="1.5"/><torznab:attr name="minimumseedtime" value="121"/>
                <torznab:attr name="downloadvolumefactor" value="0"/><torznab:attr name="uploadvolumefactor" value="2"/>
                <newznab:attr name="category" value="5040"/>
              </item>
              <item><title>Second</title><link>magnet:?xt=urn:btih:$hash</link></item>
            </channel></rss>
        """,
            )
        val result = torrentSite.create(server.client, config).search(
            TorrentQuery(imdbId = "tt0080339", category = Category.TV, season = 1, episode = 2, limit = 5, page = 2),
        ).success()
        val url = server.urls.single()
        assertEquals("/search/api", url.encodedPath)
        assertEquals("tvsearch", url.parameters["t"])
        assertEquals("0080339", url.parameters["imdbid"])
        assertEquals("5", url.parameters["offset"])
        assertTrue(result.hasMoreResults)
        val first = result.torrents.first()
        assertEquals(hash, first.hash)
        assertEquals(Category.TV, first.category)
        assertEquals(3, first.leechers)
        assertEquals(1.5, first.minimumRatio)
        assertEquals(3, first.minimumSeedMinutes)
        assertEquals(0.0, first.downloadFactor)
        assertEquals(2.0, first.uploadFactor)
        assertEquals(first, first.toBuilder().build())
        assertFalse("secret" in first.toString())
        assertNull(first.nzbUrl)
        assertEquals(hash, result.torrents.last().hash)
        assertNotNull(result.torrents.last().magnetUrl)
    }

    @Test
    fun unit3dUsesTrackerCategoriesAndBearerToken() = runTest {
        val server =
            serverWith(
                """
            {"data":[{"id":"75","attributes":{
                "name":"Example","category_id":4,"size":"5000000000","files":[{},{}],
                "seeders":"5","leechers":2,"times_completed":"12","freeleech":"50%","double_upload":true,
                "created_at":"2026-12-27T10:00:00Z","imdb_id":80339,"tvdb_id":9,
                "download_link":"https://tracker.example/download/75/secret",
                "magnet_link":"magnet:?xt=urn:btih:$hash&tr=secret"}}],
             "meta":{"per_page":5,"total":10,"last_page":2}}
        """,
            )
        val result = jsonSite.create(server.client, config)
            .search(
                TorrentQuery(tvdbId = 9, category = Category.TV, season = 0, episode = 2, page = 2, limit = 5),
            ).success()
        val request = server.requests.single()
        assertEquals("Bearer private-key", request.headers[HttpHeaders.Authorization])
        assertFalse("private-key" in request.url.toString())
        assertEquals("/api/torrents/filter", request.url.encodedPath)
        val params = request.url.parameters
        assertEquals(listOf("2", "4"), params.getAll("categories[]"))
        assertEquals("9", params["tvdbId"])
        assertEquals("0", params["seasonNumber"])
        assertEquals("2", params["episodeNumber"])
        assertEquals("5", params["perPage"])
        assertFalse(result.hasMoreResults)
        val item = result.torrents.single()
        assertEquals("75", item.id)
        assertEquals(5000000000L, item.size)
        assertEquals(2, item.fileCount)
        assertEquals(5, item.seeds)
        assertEquals(hash, item.hash)
        assertEquals("tt0080339", item.imdbId)
        assertEquals(Category.TV, item.category)
        assertEquals(Instant.parse("2026-12-27T10:00:00Z"), item.publishedAt)
        assertEquals(0.5, item.downloadFactor)
        assertEquals(2.0, item.uploadFactor)
        assertFalse("secret" in item.toString())
    }

    @Test
    fun publicFeedKeepsBothLinksAndUsesConfiguredLimits() = runTest {
        val site = znab("public", "Public", addresses, Protocol.TORRENT, requiresApiKey = false, pageSize = 1)
        val server =
            serverWith(
                """
            <rss><channel><torznab:response total="2"/><item>
              <title>Example</title><link>magnet:?xt=urn:btih:$hash</link>
              <enclosure type="application/x-bittorrent" url="https://tracker.example/file"/>
            </item></channel></rss>
        """,
            )
        val result = site.create(server.client).latest(page = 2).success()
        assertFalse(result.hasMoreResults)
        assertEquals(hash, result.torrents.single().hash)
        assertEquals("https://tracker.example/file", result.torrents.single().torrentUrl)
        val params = server.urls.single().parameters
        assertNull(params["apikey"])
        assertEquals("1", params["offset"])
        assertEquals("1", params["limit"])
    }

    @Test
    fun unit3dSupportsTokenAndYearFilters() = runTest {
        val site = unit3d("test", "Test", addresses, categories, useBearerToken = false)
        val server = serverWith("""{"data":[]}""")
        site.create(server.client, config).search(TorrentQuery(content = "Title", year = 2021)).success()
        val request = server.requests.single()
        assertNull(request.headers[HttpHeaders.Authorization])
        val params = request.url.parameters
        assertEquals("private-key", params["api_token"])
        assertEquals("2021", params["startYear"])
        assertEquals("2021", params["endYear"])
    }

    @Test
    fun missingKeysAndInvalidQueriesMakeNoRequests() = runTest {
        val server = serverWith("")
        for (site in listOf(torrentSite, jsonSite)) {
            val provider = site.create(server.client)
            assertIs<ProviderResult.Error.LoginRefused>(provider.latest())
            assertIs<ProviderResult.Error.InvalidQueryError>(provider.search(TorrentQuery()))
            assertIs<ProviderResult.Error.InvalidQueryError>(provider.latest(page = 0))
        }
        assertIs<ProviderResult.Error.InvalidQueryError>(jsonSite.create(server.client, config).latest(Category.APPS))
        assertTrue(server.requests.isEmpty())
    }

    @Test
    fun distinguishesEmptyAndInvalidResponses() = runTest {
        val empty = serverWith("""{"data":[],"links":{"next":null}}""")
        assertTrue(jsonSite.create(empty.client, config).latest().success().torrents.isEmpty())
        assertEquals("desc", empty.urls.single().parameters["sortDirection"])
        for (text in listOf("{}", """{"data":null}""", """{"data":[{}]}""", "<html>")) {
            assertIs<ProviderResult.Error.UnexpectedPage>(jsonSite.create(serverWith(text).client, config).latest())
        }
        val error = serverWith("""<error code="100" description="bad private-key"/>""")
        val refused = assertIs<ProviderResult.Error.LoginRefused>(torrentSite.create(error.client, config).latest())
        assertFalse("private-key" in refused.message.orEmpty())
    }
}
