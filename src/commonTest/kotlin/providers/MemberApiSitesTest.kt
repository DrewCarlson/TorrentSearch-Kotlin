package torrentsearch.providers

import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MemberApiSitesTest {
    private val stats = """"size":4096,"seeders":7,"leechers":2"""
    private fun checkApi(
        name: String,
        path: String,
        query: String,
        download: String,
        header: String? = null,
        body: String,
    ) = runTest {
        val server = serverWith(body)
        val config =
            ProviderConfig(ProviderCredentials(passkey = "pass"), apiKey = "token", cookies = listOf("sid=user"))
        val provider = BuiltInProviders.create(name, server.client, config)
        val item = provider.search(TorrentQuery("Example")).success().torrents.single()
        val url = server.urls.single()
        assertTrue(url.encodedPath.startsWith(path))
        if (name == "torrentleech") {
            assertContains(url.encodedPath, "/query/Example/")
        } else {
            assertEquals("Example", url.parameters[query])
        }
        if (header != null) assertContains(server.requests.single().headers[header].orEmpty(), "token")
        if (name in setOf("czteam-api", "hellashut-api")) assertEquals("pass", url.parameters["passkey"])
        assertEquals("Example", item.title)
        assertEquals(4096L, item.size)
        assertEquals(7, item.seeds)
        assertEquals(2, item.leechers)
        assertEquals(true, item.isPrivate)
        assertNull(item.magnetUrl)
        val file = assertNotNull(provider.downloadRequest(item))
        assertTrue(file.url.endsWith(download), file.url)
        if (name == "polishtracker-api") assertEquals("token", file.headers["API-Key"])
    }

    @Test fun siteAbnormalApi() = checkApi(
        "abnormal-api",
        "/api/Release/Search",
        "name",
        "/download/7",
        "Authorization",
        body = """[{"name":"Example",$stats,"id":7,"downloadUrl":"/download/7","freeleech":true}]""",
    )

    @Test fun siteAlabalaApi() = checkApi(
        "alabala-api",
        "/api.php",
        "q",
        "/download/7",
        "Authorization",
        body = """
            {"data":[{"name":"Example",$stats,"details_url":"/details/7",
            "download_url":"/download/7","freeleech":true}]}
        """,
    )

    @Test fun siteAmigosshare() = checkApi(
        "amigosshare",
        "/api/v1/torrents",
        "q",
        "/download/7",
        "Authorization",
        body = """{"data":[{"title":"Example",$stats,"details_url":"/details/7","download_url":"/download/7"}]}""",
    )

    @Test fun siteBitbazis() = checkApi(
        "bitbazis",
        "/browse.php",
        "q",
        "download.php?torrent=7",
        body =
        """{"torrents":[{"name":"Example",$stats,"id":7}]}""",
    )

    @Test fun siteCzteamApi() = checkApi(
        "czteam-api",
        "/api.php",
        "query",
        "/download/7",
        body = """[{"name":"Example",$stats,"url":"/details/7","download_link":"/download/7","freeleech":true}]""",
    )

    @Test fun siteFlood() = checkApi(
        "flood",
        "/api/torrents",
        "name",
        "/download/7",
        "Authorization",
        body = """{"items":[{"name":"Example",$stats,"main_url":"/details/7","download_url":"/download/7"}]}""",
    )

    @Test fun siteHellashutApi() = checkApi(
        "hellashut-api",
        "/api.php",
        "search",
        "/download/7",
        body =
        """{"torrents":[{"name":"Example",$stats,"details":"/details/7","dl":"/download/7","freeleech":true}]}""",
    )

    @Test fun siteHqmusic() = checkApi(
        "hqmusic",
        "/api/v1/torrents",
        "q",
        "download.php?id=7",
        body = """{"items":[{"name":"Example","seeders":7,"leechers":2,"id":7,"size_bytes":4096}]}""",
    )

    @Test fun siteMilkie() = checkApi(
        "milkie",
        "/api/v1/torrents",
        "query",
        "7/torrent?key=token",
        "x-milkie-auth",
        body = """{"torrents":[{"releaseName":"Example",$stats,"id":7}]}""",
    )

    @Test fun sitePolishtrackerApi() = checkApi(
        "polishtracker-api",
        "/api/v3/torrents",
        "search",
        "7/download",
        "API-Key",
        body =
        """{"torrents":[{"name":"Example",$stats,"id":7}]}""",
    )

    @Test fun siteRousiPro() = checkApi(
        "rousi-pro",
        "/api/v1/torrents",
        "query",
        "7/download",
        body = """{"items":[{"name":"Example","seeders":7,"leechers":2,"id":7,"size_bytes":4096}]}""",
    )

    @Test fun siteSwarmazonApi() = checkApi(
        "swarmazon-api",
        "/api/search.php",
        "filter",
        "/download/7",
        body =
        """{"data":[{"name":"Example",$stats,"torrent":"/details/7","download":"/download/7","freeleech":true}]}""",
    )

    @Test fun siteTorrentleech() = checkApi(
        "torrentleech",
        "/torrents/browse/list",
        "query",
        "7/release.torrent",
        body = """{"torrentList":[{"name":"Example",$stats,"fid":7,"filename":"release.torrent"}]}""",
    )

    @Test fun siteTrackerzero() = checkApi(
        "trackerzero",
        "/api/torrents",
        "q",
        "7/download-rss?passkey=pass",
        "Authorization",
        body = """{"items":[{"name":"Example",$stats,"id":7}]}""",
    )

    @Test fun siteUltrabitsApi() = checkApi(
        "ultrabits-api",
        "/v1/jackett/search",
        "q",
        "/download/7",
        body = """{"data":[{"name":"Example",$stats,"detailsUrl":"/details/7","downloadUrl":"/download/7"}]}""",
    )

    @Test fun siteV3x() = checkApi(
        "v3x",
        "/indexer/search",
        "q",
        "/download/7",
        body = """{"results":[{"title":"Example",$stats,"details":"/details/7","download":"/download/7"}]}""",
    )

    @Test fun sitePostmanApi() = checkApi(
        "postman-api",
        "/api/torrents",
        "name",
        "/download/7",
        "X-Postman-Token",
        body =
        """{"torrents":[{"name":"Example",$stats,"download_link":"/download/7"}]}""",
    )
}
