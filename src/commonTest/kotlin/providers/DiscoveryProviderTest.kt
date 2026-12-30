package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.TestServer
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DiscoveryProviderTest {
    private val addresses = listOf("https://site.example")
    private val hash = "0123456789abcdef0123456789abcdef01234567"
    private val site = discovery(
        "sample",
        "Sample",
        addresses,
        wordpress(),
        WebListing("article", "a"),
        setOf(DownloadType.MAGNET),
        detail = Detail(),
    )

    @Test
    fun readsLinksAfterMultipleChunksOfMultibyteText() = runTest {
        val prefix = "世界".repeat(6000)
        val server = serverWith("<p>$prefix</p><article><a href='/last'>最後</a></article>")
        val item = site.create(server.client).latest().success().torrents.single()
        assertEquals("最後", item.title)
        assertEquals("https://site.example/last", item.infoUrl)
    }

    @Test
    fun resolvesSelectedPostsOnceAndKeepsOriginalMagnet() = runTest {
        val magnet = "magnet:?xt=urn:btih:$hash&tr=https://site.example/announce"
        val server = TestServer {
            if (it.url.encodedPath == "/post") {
                respond("""<a href="$magnet">Get</a>""")
            } else {
                respond(
                    """
                <article><a href="https://other.example/post">Ad</a></article>
                <article><a href="/post">Sample</a></article>
                <article><a href="/post">Sample</a></article>
            """,
                )
            }
        }
        val provider = site.create(server.client)
        val item = provider.search(TorrentQuery("A & B")).success().torrents.single()
        assertFalse(item.isResolved)
        assertEquals("A & B", server.urls.single().parameters["s"])
        val results = provider.resolve(listOf(item, item)).torrents
        assertEquals(listOf(magnet, magnet), results.map { it.magnetUrl })
        assertEquals(2, server.urls.size)
        val foreign = item.toBuilder().apply { infoUrl = "https://other.example/post" }.build()
        assertIs<ResolveResult.Error>(provider.resolve(listOf(foreign)))
        assertEquals(2, server.urls.size)
    }

    @Test
    fun skipsUnsupportedPagesAndRecognizesEmptyResults() = runTest {
        val server = serverWith("<main>No results</main>")
        val provider = site.create(server.client)
        assertTrue(provider.latest().success().torrents.isEmpty())
        assertTrue(provider.latest(page = 2).success().torrents.isEmpty())
        assertEquals(1, server.urls.size)
    }

    @Test
    fun newznabBasicAuthenticationStaysOnSite() = runTest {
        val definition = znabDefinition(
            "sample",
            "Sample",
            addresses,
            Protocol.USENET,
            options = ZnabOptions(basic = true),
            access = ProviderAccess.PRIVATE,
        )
        val server =
            serverWith(
                """
            <rss><channel><item><title>Test</title><link>https://site.example/get/7</link></item></channel></rss>
        """,
            )
        val config = ProviderConfig(ProviderCredentials(username = "a", password = "b"), apiKey = "key")
        val provider = definition.create(server.client, config)
        val item = provider.latest().success().torrents.single()
        assertEquals("Basic YTpi", server.requests.single().headers[HttpHeaders.Authorization])
        assertEquals("Basic YTpi", provider.downloadRequest(item)?.headers?.get(HttpHeaders.Authorization))
        val foreign = item.toBuilder().apply { nzbUrl = "https://other.example/get" }.build()
        assertNull(provider.downloadRequest(foreign))
    }
}
