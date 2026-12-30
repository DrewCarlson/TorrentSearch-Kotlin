package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.TorrentQuery
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomSitesTest {
    private val config = ProviderConfig(
        ProviderCredentials(username = "user", passkey = "pass", password = "secret"),
        cookies = listOf("sid=user"),
        apiKey = "token",
    )
    private val info = "<a href='details.php?id=7' title='Example'>Example</a>"
    private val file = "<a href='download.php?id=7'>Get</a>"
    private val pair = "<table><tr><td>$info$file</td></tr></table>"

    private fun checkSearch(
        name: String,
        query: String,
        body: String,
        download: String,
        detail: String? = null,
        post: Boolean = false,
    ) = runTest {
        var calls = 0
        val server = TestServer { respond(if (calls++ == 0) body else checkNotNull(detail)) }
        val provider = BuiltInProviders.create(name, server.client, config)
        val result = provider.search(TorrentQuery("Example")).success()
        val item = result.torrents.single()
        val request = server.requests.first()
        assertEquals(if (post) HttpMethod.Post else HttpMethod.Get, request.method)
        val sent = if (post) request.body.toByteArray().decodeToString() else request.url.toString()
        assertContains(sent, query)
        assertEquals("Example", item.title)
        assertEquals(true, item.isPrivate)
        if (name == "shazbat") {
            assertEquals("7", server.urls.last().parameters["id"])
            assertEquals("torrents", server.urls.last().parameters["show_mode"])
        } else {
            assertEquals(1, calls)
        }
        val ready = if (result.requiresResolution) {
            assertFalse(item.isResolved)
            provider.resolve(listOf(item)).torrents.single()
        } else {
            item
        }
        assertEquals(if (detail == null) 1 else 2, calls)
        val file = assertNotNull(provider.downloadRequest(ready))
        assertContains(file.url, download)
        val other = ready.toBuilder().apply { torrentUrl = "https://other.example/file" }.build()
        assertNull(provider.downloadRequest(other))
        when (name) {
            "filelist" -> assertEquals("Basic dXNlcjpwYXNz", request.headers[HttpHeaders.Authorization])

            "passthepopcorn" -> {
                assertEquals("user", request.headers[API_USER_HEADER])
                assertEquals("token", request.headers[API_TOKEN_HEADER])
                assertEquals("user", file.headers[API_USER_HEADER])
                assertEquals("token", file.headers[API_TOKEN_HEADER])
            }

            "mteam" -> {
                val token = server.requests.last()
                assertEquals(HttpMethod.Post, token.method)
                assertEquals("/api/torrent/genDlToken", token.url.encodedPath)
                assertEquals("7", token.url.parameters["id"])
                assertEquals("token", token.headers[API_KEY_HEADER])
                assertTrue(file.headers.isEmpty())
            }

            "broadcasthenet" -> assertContains(sent, "getTorrents")

            "beyondhd" -> assertEquals("/api/torrents/token", request.url.encodedPath)

            "gazellegames" -> assertEquals("token", request.headers[API_KEY_HEADER])

            "animebytes" -> assertEquals("pass", request.url.parameters["torrent_pass"])
        }
    }

    @Test fun animeBytes() = checkSearch(
        "animebytes",
        "searchstr=Example",
        """{"Groups":[{"ID":1,"GroupName":"Example","Torrents":[{"ID":7,"Link":"/dl/7","Size":1024}]}]}""",
        "/dl/7",
    )

    @Test fun beyondHd() = checkSearch(
        "beyondhd",
        """"search":"Example"""",
        """{"results":[{"name":"Example","download_url":"/get/7","url":"/view/7"}]}""",
        "/get/7",
        post = true,
    )

    @Test fun broadcastTheNet() = checkSearch(
        "broadcasthenet",
        """"search":"Example"""",
        """{"result":{"torrents":{"7":{"GroupID":1,"ReleaseName":"Example","DownloadURL":"https://broadcasthe.net/get/7"}}}}""",
        "https://broadcasthe.net/get/7",
        post = true,
    )

    @Test fun fileList() = checkSearch(
        "filelist",
        "query=Example",
        """[{"id":7,"name":"Example"}]""",
        "download.php?id=7&passkey=pass",
    )

    @Test fun gazelleGames() = checkSearch(
        "gazellegames",
        "searchstr=Example",
        """{"response":{"1":{"torrents":{"7":{"releaseTitle":"Example"}}}}}""",
        "torrent_pass=pass",
    )

    @Test fun hdBits() = checkSearch(
        "hdbits",
        """"search":"Example"""",
        """{"data":[{"id":7,"name":"Example"}]}""",
        "download.php?id=7&passkey=token",
        post = true,
    )

    @Test fun mTeam() = checkSearch(
        "mteam",
        """"keyword":"Example"""",
        """{"data":{"data":[{"id":"7","name":"Example","status":{"seeders":"5"}}]}}""",
        "https://kp.m-team.cc/dl/7",
        """{"data":"https://kp.m-team.cc/dl/7"}""",
        post = true,
    )

    @Test fun myAnonamouse() = checkSearch(
        "myanonamouse",
        "Example",
        """{"data":[{"id":7,"title":"Example","size":"1 GB"}]}""",
        "tor/download.php?tid=7",
    )

    @Test fun nebulance() = checkSearch(
        "nebulance",
        "release=Example",
        """{"items":[{"rls_name":"Example","download":"/download/7"}]}""",
        "/download/7",
    )

    @Test fun passThePopcorn() = checkSearch(
        "passthepopcorn",
        "searchstr=Example",
        """{"Movies":[{"GroupId":"42","Torrents":[{"Id":7,"ReleaseName":"Example","Size":"2048"}]}]}""",
        "torrents.php?action=download&id=7",
    )

    @Test fun sceneHd() = checkSearch(
        "scenehd",
        "search=Example",
        """[{"id":7,"name":"Example"}]""",
        "download.php?id=7&passkey=pass",
    )

    @Test fun torrentDay() = checkSearch(
        "torrentday",
        "q=Example",
        """[{"t":7,"name":"Example","size":100}]""",
        "/download.php/7/7.torrent",
    )

    @Test fun torrentSyndikat() = checkSearch(
        "torrentsyndikat",
        "searchstring=Example",
        """{"rows":[{"id":7,"name":"Example"}]}""",
        "id=7&apikey=token",
    )

    @Test fun aniDub() = checkSearch(
        "anidub",
        "story=Example",
        "<div class='searchitem'><h3>$info</h3></div>",
        "/engine/download.php?id=7",
        "<div id='tabs'><div class='torrent_c'><div id='torrent_7_info'></div></div></div>",
        post = true,
    )

    @Test fun bakaBt() = checkSearch(
        "bakabt",
        "q=Example",
        "<table><tr class='torrent'><td><a class='title' href='/7'>Example</a></td><td class='peers'>$file</td></tr></table>",
        "download.php?id=7",
    )

    @Test fun bitHdtv() = checkSearch(
        "bithdtv",
        "search=Example",
        "<table><tr><td>$file</td><td></td><td>$info</td></tr></table>",
        "download.php?id=7",
    )

    @Test fun immortalSeed() = checkSearch("immortalseed", "keywords=Example", pair, "download.php?id=7")

    @Test fun ipTorrents() = checkSearch(
        "iptorrents",
        "Example",
        "<table><tr><td><a class='hv' href='/7'>Example</a><a href='/download.php/7'></a></td></tr></table>",
        "/download.php/7",
    )

    @Test fun libble() = checkSearch(
        "libble",
        "searchstr=Example",
        """<table id="torrent_table"><tr><td></td><td></td><td></td><td><strong>Example</strong></td></tr>
           <tr><td><a href="torrents.php?id=7"></a><a href="torrents.php?action=download&amp;id=7"></a></td></tr></table>""",
        "action=download&id=7",
    )

    @Test fun norBits() = checkSearch("norbits", "search=Example", pair, "download.php?id=7")

    @Test fun pixelHd() = checkSearch(
        "pixelhd",
        "groupname=Example",
        """<table><tr class="group_torrent"><td><a href="torrents.php?id=7">Example</a>
           <a href="torrents.php?action=download&amp;id=7"></a></td></tr></table>""",
        "action=download&id=7",
    )

    @Test fun preToMe() = checkSearch("pretome", "search=Example", pair, "download.php?id=7")

    @Test fun revolutionTt() = checkSearch(
        "revolutiontt",
        "search=Example",
        "<table><tr><td class='br_right'>$info</td><td></td><td></td><td>$file</td></tr></table>",
        "download.php?id=7",
    )

    @Test fun shazbat() = checkSearch(
        "shazbat",
        "search=Example",
        "<div class='show' data-id='7'></div>",
        "load_torrent?id=7",
        """<table><tr class="eprow"><td></td><td></td><td>Example</td><td></td>
            <td><a href="load_torrent?id=7"></a><a href="torrent_info?id=7"></a></td></tr></table>""",
    )

    @Test fun speedCd() = checkSearch(
        "speedcd",
        "/browse/q/Example",
        "<table><tr><td><a href='/t/7'>Example</a><a href='/download/7'></a></td></tr></table>",
        "/download/7",
    )

    @Test fun torrentBytes() = checkSearch(
        "torrent-bytes",
        "search=Example",
        "<table><tr><td></td><td>$file$info</td></tr></table>",
        "download.php?id=7",
    )

    @Test fun uniOtaku() = checkSearch(
        "uniotaku",
        "Example",
        """{"data":[["<a href='torrents-details.php?id=7'>Example</a>","","1 GB",7,2]]}""",
        "download.php?id=7",
        file,
    )

    @Test fun xSpeeds() = checkSearch("xspeeds", "keywords=Example", pair, "download.php?id=7")
}

private const val API_USER_HEADER = "ApiUser"
private const val API_TOKEN_HEADER = "ApiKey"
internal const val API_KEY_HEADER = "X-API-Key"
