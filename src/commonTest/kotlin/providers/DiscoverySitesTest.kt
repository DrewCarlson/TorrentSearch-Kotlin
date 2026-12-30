package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.models.Category
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class DiscoverySitesTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"
    private val magnet = "magnet:?xt=urn:btih:$hash"
    private val date = Instant.parse("2026-12-27T10:15:00Z")
    private val query = TorrentQuery("Example")

    @Test
    fun showRssFiltersFeedLocally() = runTest {
        val server =
            serverWith(
                """
            <rss><channel>
              <item><raw_title>Another Show</raw_title><link>$magnet</link></item>
              <item><raw_title>Example S01E02</raw_title><link>$magnet</link>
              <pubDate>Sun, 27 Dec 2026 10:15:00 +0000</pubDate></item>
            </channel></rss>
        """,
            )
        val provider = BuiltInProviders.create("showrss-yml", server.client)
        val item = provider.search(TorrentQuery("Example", season = 1, episode = 2)).success().torrents.single()
        assertEquals("https://showrss.info/other/all.rss", server.urls.single().toString())
        assertEquals("Example S01E02", item.title)
        assertEquals(date, item.publishedAt)
        assertEquals(magnet, item.magnetUrl)
    }

    @Test
    fun bangumi() = runTest {
        val server =
            serverWith(
                """
            {"torrents":[{"title":"Example","infoHash":"$hash","size":400,"seeders":4,"leechers":2}]}
        """,
            )
        val provider = BuiltInProviders.create("bangumi-moe", server.client)
        val item = provider.search(query).success().torrents.single()
        val request = server.requests.single()
        assertEquals(HttpMethod.Post, request.method)
        assertEquals("/api/v2/torrent/search", request.url.encodedPath)
        assertEquals("""{"query":"Example"}""", request.body.toByteArray().decodeToString())
        assertEquals(hash, item.hash)
        assertEquals(4, item.seeds)
        assertEquals(2, item.leechers)
        provider.latest().success()
        assertEquals(HttpMethod.Get, server.requests.last().method)
        assertEquals("/api/torrent/latest", server.urls.last().encodedPath)
    }

    @Test
    fun byrutor() = runTest {
        val server = TestServer {
            if (it.url.encodedPath == "/game.html") {
                respond("<a class='itemdown_games' href='/7.torrent'></a>")
            } else {
                respond("""{"items":[{"title":"Example","url":"/game.html","year":"2025"}]}""")
            }
        }
        val provider = BuiltInProviders.create("byrutor", server.client)
        val result = provider.search(query).success()
        assertEquals("suggest", server.urls.single().parameters["action"])
        assertTrue(result.requiresResolution)
        val item = provider.resolve(result.torrents).torrents.single()
        assertEquals(2025, item.year)
        assertEquals("https://byrutgame.org/7.torrent", item.torrentUrl)
    }

    @Test
    fun archive() = runTest {
        val server =
            serverWith(
                """
            {"response":{"numFound":12,"docs":[{"title":"Example","identifier":"sample","item_size":"2048",
            "mediatype":"movies","btih":"$hash","publicdate":"2026-12-27T10:15:00Z"}]}}
        """,
            )
        val provider = BuiltInProviders.create("internetarchive", server.client)
        val item = provider.search(TorrentQuery("Example", Category.MOVIES, page = 2)).success().torrents.single()
        val params = server.urls.single().parameters
        assertEquals("2", params["page"])
        assertEquals("""Example AND format:("Archive BitTorrent") AND mediatype:(movies)""", params["q"])
        assertEquals("https://archive.org/download/sample/sample_archive.torrent", item.torrentUrl)
        assertEquals(hash, item.hash)
        assertEquals(2048L, item.size)
        assertEquals(date, item.publishedAt)
    }

    @Test
    fun knaben() = runTest {
        val server =
            serverWith(
                """
            {"hits":[{"title":"Example","details":"https://source.example/7","hash":"$hash","bytes":100,
            "seeders":10,"peers":3,"magnetUrl":"$magnet"}]}
        """,
            )
        val provider = BuiltInProviders.create("knaben", server.client)
        val item = provider.search(
            TorrentQuery("Example", Category.TV, page = 3, limit = 10),
        ).success().torrents.single()
        val request = server.requests.single()
        assertEquals("https://api.knaben.org/v1", request.url.toString())
        assertEquals(HttpMethod.Post, request.method)
        val json = request.body.toByteArray().decodeToString()
        assertContains(json, """"categories":[2000000,""")
        assertContains(json, """"from":20""")
        assertContains(json, """"query":"Example"""")
        assertEquals(3, item.leechers)
        assertEquals(magnet, item.magnetUrl)
        assertEquals("https://source.example/7", item.infoUrl)
    }

    @Test
    fun subsPlease() = runTest {
        val server =
            serverWith(
                """
            {"ep":{"show":"Example","episode":"03","page":"example","release_date":"2026-12-27 10:15:00",
            "downloads":[{"res":"720","magnet":"$magnet"},{"res":"1080","magnet":"$magnet"}]}}
        """,
            )
        val provider = BuiltInProviders.create("subsplease", server.client)
        val item = provider.search(TorrentQuery("Example 1080p")).success().torrents.single()
        assertEquals("Example", server.urls.single().parameters["s"])
        assertEquals("[SubsPlease] Example - 03 (1080p)", item.title)
        assertEquals(3, item.episode)
        assertEquals(magnet, item.magnetUrl)
        assertEquals(date, item.publishedAt)
    }

    @Test
    fun torrentsCsv() = runTest {
        val server =
            serverWith(
                """
            {"torrents":[{"name":"Example","size_bytes":500,"infohash":"$hash","created_unix":1700000000,"seeders":2}]}
        """,
            )
        val provider = BuiltInProviders.create("torrentscsv", server.client)
        assertFalse(provider.capabilities.hasLatest)
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.search(TorrentQuery("ab")))
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.latest())
        val item = provider.search(query).success().torrents.single()
        assertEquals("/service/search", server.urls.single().encodedPath)
        assertEquals(500L, item.size)
        assertEquals(Instant.fromEpochSeconds(1700000000), item.publishedAt)
        assertEquals(hash, item.hash)
        assertTrue(item.isResolved)
    }

    @Test
    fun zamunda() = runTest {
        val server = serverWith("""[{"title":"Example","size":"2 GB","link":"$magnet","category":"Music"}]""")
        val provider = BuiltInProviders.create("zamundalife", server.client)
        val item = provider.search(query).success().torrents.single()
        assertEquals("/api/torrents", server.urls.single().encodedPath)
        assertEquals("50", server.urls.single().parameters["limit"])
        assertEquals(2147483648L, item.size)
        assertEquals(magnet, item.magnetUrl)
    }

    @Test
    fun nzbIndex() = runTest {
        val server =
            serverWith(
                """
            {"data":{"content":[{"id":7,"name":"post \"Example.rar\"","size":1024,"posted":1700000000,"fileCount":4}]}}
        """,
            )
        val provider = BuiltInProviders.create("nzbindex", server.client, ProviderConfig(apiKey = "sample"))
        val item = provider.search(TorrentQuery("Example", page = 2)).success().torrents.single()
        assertEquals("sample", server.urls.single().parameters["key"])
        assertEquals("1", server.urls.single().parameters["p"])
        assertEquals("Example", item.title)
        assertEquals(4, item.fileCount)
        assertEquals(Protocol.USENET, item.protocol)
        assertEquals("https://nzbindex.com/api/download/7.nzb", item.nzbUrl)
    }

    @Test
    fun headphonesVip() = runTest {
        val server =
            serverWith(
                """
            <rss><channel><item><title>Example</title>
            <enclosure url="https://indexer.codeshy.com/get/7" length="1024"/></item></channel></rss>
        """,
            )
        val config = ProviderConfig(ProviderCredentials(username = "a", password = "b"), apiKey = "client")
        val provider = BuiltInProviders.create("headphones-vip", server.client, config)
        val item = provider.search(TorrentQuery("Example", Category.MUSIC)).success().torrents.single()
        val params = server.urls.single().parameters
        assertEquals("3010,3040", params["cat"])
        assertEquals("client", params["apikey"])
        assertEquals("Basic YTpi", server.requests.single().headers[HttpHeaders.Authorization])
        assertEquals("https://indexer.codeshy.com/get/7", item.nzbUrl)
        assertEquals(1024L, item.size)
    }
}
