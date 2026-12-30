package torrentsearch

import io.ktor.client.engine.mock.respond
import io.ktor.http.Url
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.MagnetDownload
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.ReleaseReference
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.models.latestReference
import torrentsearch.models.reference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReleaseReferenceTest {
    private fun ReleaseReference.roundTrip(): ReleaseReference = Json.decodeFromString(Json.encodeToString(this))

    @Test
    fun nexusRestoresByIdWithRotatedPasskeyAndNoSecondSearch() = runTest {
        val server = serverWith("""{"data":{"data":[{"id":7,"name":"Film","category":401}]}}""")
        fun config(key: String) = ProviderConfig(ProviderCredentials(passkey = key), apiKey = "token")
        val query = TorrentQuery { content = "Film" }
        val ref = BuiltInProviders.create("13city-api", server.client, config("old")).use { site ->
            site.search(query).success().torrents.single().reference(query).roundTrip()
        }
        val search = TorrentSearch(server.client, false, providerConfigs = mapOf(ref.providerId to config("new")))
        val file = search.resolve(ref).torrents.single()
        val download = assertIs<DownloadRequest>(search.provider(ref.providerId)?.download(file))
        assertEquals("7", Url(download.url).parameters["id"])
        assertEquals("new", Url(download.url).parameters["passkey"])
        assertEquals(1, server.requests.size)
        val missing = BuiltInProviders.create(ref.providerId, server.client)
        val error = assertIs<ResolveResult.Error.ProviderError>(missing.resolve(ref))
        assertIs<ProviderResult.Error.LoginRefused>(error.error)
        search.close()
    }

    @Test
    fun newznabRefreshesTheOriginalPageWithoutStoringLinks() = runTest {
        val server = TestServer { request ->
            val token = request.url.parameters["apikey"]
            respond(
                """<rss><channel><item><title>Film</title>
                <enclosure type="application/x-nzb" url="https://files.example/$token" length="456"/>
                <newznab:attr name="category" value="2000"/></item></channel></rss>""",
            )
        }
        fun site(key: String) = BuiltInProviders.create("abnzb", server.client, ProviderConfig(apiKey = key))
        val query = TorrentQuery {
            content = "Film"
            category = Category.MOVIES
            page = 3
            limit = 5
        }
        val item = site("old-secret").search(query).success().torrents.single()
        val ref = item.reference(query)
        query.page = 1
        query.content = "Changed"
        val saved = Json.encodeToString(ref)
        assertFalse("old-secret" in saved || "https:" in saved)
        val fresh = site("fresh-secret")
        val result = fresh.resolve(ref.roundTrip()).torrents.single()
        assertEquals("https://files.example/fresh-secret", assertIs<DownloadRequest>(fresh.download(result)).url)
        assertEquals("Film", server.urls.last().parameters["q"])
        assertEquals("10", server.urls.last().parameters["offset"])
        val latest = fresh.resolve(item.latestReference(Category.MOVIES, 2).roundTrip())
        assertIs<ResolveResult.Success>(latest)
        assertNull(server.urls.last().parameters["q"])
        assertEquals(fresh.resultsPerPage.toString(), server.urls.last().parameters["offset"])
    }

    @Test
    fun missingAmbiguousAndWrongProviderNeverSelectTheFirstResult() = runTest {
        val row =
            """<item><title>Film</title><enclosure type="application/x-nzb" url="https://files.example/file"/></item>"""
        val server = serverWith("<rss><channel>$row$row</channel></rss>")
        val site = BuiltInProviders.create("abnzb", server.client, ProviderConfig(apiKey = "key"))
        val query = TorrentQuery { content = "Film" }
        val item = TorrentDescription("abnzb", "Film") {
            protocol = Protocol.USENET
            id = "https://example.test/secret"
            infoUrl = id
            nzbUrl = id
        }
        assertFalse("secret" in Json.encodeToString(item.reference(query)))
        val other = item.toBuilder().apply { provider = "other" }.build()
        assertIs<ResolveResult.Error.ProviderError>(site.resolve(other.reference(query)))
        assertTrue(server.requests.isEmpty())
        for (title in listOf("Film", "Absent")) {
            val ref = item.toBuilder().apply { this.title = title }.build().reference(query)
            assertIs<ResolveResult.Error.Unavailable>(site.resolve(ref))
        }
    }

    @Test
    fun publicMagnetsAndPrivateFilesKeepTheirDownloadPolicy() {
        val site = BuiltInProviders.create("nyaa", serverWith("").client)
        val item = TorrentDescription(site.name, "Film") {
            torrentUrl = "https://nyaa.si/download/42.torrent"
            magnetUrl = "magnet:?xt=urn:btih:" + "a".repeat(40)
        }
        val magnet = assertIs<MagnetDownload>(site.download(item))
        assertEquals(item.magnetUrl, magnet.url)
        assertFalse("magnet:" in magnet.toString())
        val privateItem = item.toBuilder().apply { isPrivate = true }.build()
        assertEquals(item.torrentUrl, assertIs<DownloadRequest>(site.download(privateItem)).url)
        assertNull(site.download(item.toBuilder().apply { provider = "other" }.build()))
    }
}
