package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.ReleaseReference
import torrentsearch.models.ResolveResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.models.reference
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProviderCorrectnessTest {
    private val config = ProviderConfig(
        ProviderCredentials(username = "user", passkey = "pass"),
        cookies = listOf("sid=user"),
        apiKey = "token",
    )

    @Test
    fun broadSearchFiltersKnownCategoriesWithoutRelabelingUnknownRows() = runTest {
        val body = """<table>
            <tr><td><a href="browse.php?category=53">TV</a><a href="details.php?id=1">Series</a></td></tr>
            <tr><td><a href="details.php?id=2">Unknown</a></td></tr>
            <tr><td><a href="browse.php?category=4">Movie</a><a href="details.php?id=3">Film</a></td></tr>
            </table>"""
        val server = serverWith(body)
        val site = BuiltInProviders.create("arabscene", server.client, config)
        assertEquals(listOf("Film"), site.search(TorrentQuery("Film", MOVIES)).success().torrents.map { it.title })
        assertTrue(site.latest(AUDIO).success().torrents.isEmpty())
        assertEquals(listOf(TV, null, MOVIES), site.latest().success().torrents.map { it.category })
        assertEquals(3, server.requests.size)
    }

    @Test
    fun gazelleFiltersFlatRowsByGroupCategory() = runTest {
        val server =
            serverWith(
                """{"status":"success","response":{"results":[
            {"torrentId":1,"group":{"categoryId":2,"groupId":4,"groupName":"Series"}},
            {"torrentId":2,"group":{"categoryId":101,"groupId":5,"groupName":"Film"}}
        ]}}""",
            )
        val site = BuiltInProviders.create("hdonly", server.client, config)
        assertEquals("2", site.latest(MOVIES).success().torrents.single().id)
    }

    @Test
    fun unfilteredTorznabPagesKeepTheirOriginalPaging() = runTest {
        for (name in listOf("torrentclaw", "nekobt")) {
            val server =
                serverWith(
                    """<rss><channel><item><title>Film</title><category>2000</category>
                <link>https://files.example/download</link></item></channel></rss>""",
                )
            val site = BuiltInProviders.create(name, server.client, config)
            val page = site.search(TorrentQuery("Example", ANIME, limit = 1)).success()
            assertTrue(page.torrents.isEmpty())
            assertTrue(page.hasMoreResults)
            assertEquals("Film", site.latest(MOVIES).success().torrents.single().title)
        }
    }

    @Test
    fun numericImdbFieldsOnlyStripThePrefixInIdMode() = runTest {
        mapOf("arabafenice" to "search", "hdspace" to "search", "hdc" to "iwannaseethis").forEachEntry { name, field ->
            val server = serverWith("No results")
            val site = BuiltInProviders.create(name, server.client, config)
            site.search(TorrentQuery(imdbId = "tt0123456"))
            site.search(TorrentQuery("tt0123456"))
            assertEquals(listOf("0123456", "tt0123456"), server.urls.map { it.parameters[field] }, name)
        }
    }

    @Test
    fun abnormalAdvertisesItsRepeatedCategoryKey() = runTest {
        val server = serverWith("[]")
        val definition = assertNotNull(BuiltInProviders.find("abnormal-api"))
        definition.create(server.client, config).latest(TV).success()
        val key = assertNotNull(definition.searchParams[SearchParam.CATEGORY])
        assertEquals(listOf("1", "9"), server.urls.single().parameters.getAll(key))
    }

    @Test
    fun mTeamUsesAdultModeOnlyForExplicitAdultQueries() = runTest {
        val server = serverWith("""{"data":{"data":[]}}""")
        val site = BuiltInProviders.create("mteam", server.client, config)
        site.latest().success()
        site.search(TorrentQuery("Film", MOVIES)).success()
        site.search(TorrentQuery("Film", XXX)).success()
        val bodies = server.requests.map { it.body.toByteArray().decodeToString() }
        assertContains(bodies[0], """"mode":"normal"""")
        assertContains(bodies[1], """"mode":"normal"""")
        assertContains(bodies[2], """"mode":"adult"""")
        assertContains(bodies[2], """"410"""")
    }

    @Test
    fun genericFeedDoesNotSelectShowRss() {
        assertNull(BuiltInProviders.find("torrent-rss-feed"))
        assertEquals("showrss", BuiltInProviders.find("showrss-yml")?.id)
    }

    @Test
    fun pageSizeIsSentWhenTheTrackerSupportsIt() = runTest {
        for (name in listOf("hqmusic", "trackerzero")) {
            val server = serverWith("""{"items":[]}""")
            val site = BuiltInProviders.create(name, server.client, config)
            site.search(TorrentQuery("Film", limit = 4, page = 2)).success()
            assertEquals("4", server.urls.single().parameters["limit"])
            assertEquals("2", server.urls.single().parameters["page"])
        }
    }

    @Test
    fun errorEnvelopesAreNotEmptySearches() = runTest {
        mapOf(
            "mteam" to """{"message":"ERROR","data":{"data":[]}}""",
            "ptp" to """{"Error":"Failed","Movies":[]}""",
            "gazellegames" to """{"status":"failure","response":{}}""",
        ).forEachEntry { name, body ->
            val site = BuiltInProviders.create(name, serverWith(body).client, config)
            assertIs<ProviderResult.Error.UnexpectedPage>(site.latest())
        }
        val empty = serverWith("""{"TotalResults":"0"}""")
        assertTrue(BuiltInProviders.create("ptp", empty.client, config).latest().success().torrents.isEmpty())
    }

    @Test
    fun malformedRowsAreDifferentFromEmptyPages() = runTest {
        val cases = listOf(
            ResponseCase("mteam", """{"data":{"data":[%]}}""", """{"id":7,"name":"Valid"}"""),
            ResponseCase(
                "passthepopcorn",
                """{"Movies":[{"GroupId":"9","Torrents":[%]}]}""",
                """{"Id":7,"ReleaseName":"Valid"}""",
            ),
        )
        for (case in cases) {
            val name = case.name
            val template = case.template
            val valid = case.valid
            for (rows in listOf("", "null", "{}", """{"id":"bad","name":"Invalid"}""", "null,$valid")) {
                val server = serverWith(template.replace("%", rows))
                val result = BuiltInProviders.create(name, server.client, config).latest()
                when {
                    rows.isEmpty() -> assertTrue(result.success().torrents.isEmpty())
                    rows.endsWith(valid) -> assertEquals("Valid", result.success().torrents.single().title)
                    else -> assertIs<ProviderResult.Error.UnexpectedPage>(result, "$name $rows")
                }
            }
        }
    }

    @Test
    fun groupedReleasesAreReachableWithSmallLimits() = runTest {
        val server =
            serverWith(
                """{"TotalResults":"2","Movies":[{"GroupId":"9","Torrents":[
            {"Id":7,"ReleaseName":"First"},{"Id":8,"ReleaseName":"Second"}]}]}""",
            )
        val site = BuiltInProviders.create("ptp", server.client, config)
        val pages = (1..2).map { site.search(TorrentQuery("Film", limit = 1, page = it)).success() }
        assertEquals(listOf("First", "Second"), pages.map { it.torrents.single().title })
        assertEquals(listOf(true, false), pages.map { it.hasMoreResults })
        assertEquals("1", server.urls.single().parameters["page"])
    }

    @Test
    fun unevenLimitsKeepEveryReleaseAcrossServerPages() = runTest {
        val server = TestServer { request ->
            val ids = if (request.url.parameters["page"] == "1") 1..50 else 51..53
            val rows = ids.joinToString(",") { """{"Id":$it,"ReleaseName":"Release $it"}""" }
            respond("""{"TotalResults":"53","Movies":[{"GroupId":"9","Torrents":[$rows]}]}""")
        }
        val site = BuiltInProviders.create("ptp", server.client, config)
        val pages = (1..3).map { site.search(TorrentQuery("Film", limit = 30, page = it)).success() }
        assertEquals((1..53).map(Int::toString), pages.flatMap { it.torrents }.map { it.id })
        assertEquals(listOf(true, true, false), pages.map { it.hasMoreResults })
        assertEquals(listOf("1", "2"), server.urls.map { it.parameters["page"] })
    }

    @Test
    fun fixedPageContinuationIsScopedToQueryAndCredentials() = runTest {
        val server =
            serverWith(
                """{"Movies":[{"GroupId":"9","Torrents":[
            {"Id":7,"ReleaseName":"First"},{"Id":8,"ReleaseName":"Second"}]}]}""",
            )
        val site = BuiltInProviders.create("ptp", server.client, config)
        site.search(TorrentQuery("Film", limit = 1)).success()
        site.search(TorrentQuery("Other", limit = 1, page = 2)).success()
        site.enable("new-token")
        site.search(TorrentQuery("Other", limit = 1, page = 2)).success()
        site.search(TorrentQuery("Other", limit = 1, page = 2, skipCache = true)).success()
        assertEquals(4, server.requests.size)
    }

    @Test
    fun refreshingAnEmptyPageClearsPreviousContinuation() = runTest {
        var calls = 0
        val server = TestServer {
            respond(
                if (calls++ == 0) {
                    """{"Movies":[{"GroupId":"9","Torrents":[
                {"Id":7,"ReleaseName":"First"},{"Id":8,"ReleaseName":"Second"}]}]}"""
                } else {
                    """{"Movies":[]}"""
                },
            )
        }
        val site = BuiltInProviders.create("ptp", server.client, config)
        assertTrue(site.search(TorrentQuery("Film", limit = 1)).success().hasMoreResults)
        assertTrue(site.search(TorrentQuery("Film", limit = 1)).success().torrents.isEmpty())
        assertTrue(site.search(TorrentQuery("Film", limit = 1, page = 2)).success().torrents.isEmpty())
    }

    @Test
    fun malformedGroupsDoNotHideBehindEmptyOnes() = runTest {
        val server = serverWith("""{"Movies":[{"Torrents":[]},{"Torrents":[null]}]}""")
        val site = BuiltInProviders.create("ptp", server.client, config)
        assertIs<ProviderResult.Error.UnexpectedPage>(site.latest())
    }

    @Test
    fun aniDubExpandsDistinctVariantsFromOneDetailRequest() = runTest {
        val server = TestServer { request ->
            if (request.url.encodedPath == "/story/7") {
                respond(
                    """
                <div id="tabs">
                <ul><li><a href="#bd1080"> Дубляж 1080p </a></li></ul>
                <div class="torrent_c" id="tv720"><div id="torrent_bad"></div><div id="torrent_7_info"></div></div>
                <div class="torrent_c" id="bd1080"><div id="torrent_8_info"></div><div id="torrent_7_info"></div></div>
                </div>""",
                )
            } else {
                respond("""<div class="searchitem"><h3><a href="/story/7">Film</a></h3></div>""")
            }
        }
        val site = BuiltInProviders.create("anidub", server.client, config)
        val items = site.search(TorrentQuery("Film")).success().torrents
        assertEquals(1, server.requests.size)
        val variants = site.resolve(items + items).torrents
        assertEquals(listOf("7", "8", "7", "8"), variants.map { it.id })
        val titles = listOf("Film [HDTV 720p]", "Film [Дубляж 1080p]")
        assertEquals(titles + titles, variants.map { it.title })
        assertEquals("Film", items.single().title)
        for (item in variants) {
            assertEquals(
                "https://tr.anidub.com/engine/download.php?id=${item.id}",
                site.downloadRequest(item)?.url,
            )
        }
        assertEquals(2, server.requests.size)
        val pinned = items.single().reference(TorrentQuery("Film")).selectVariant(variants[1])
        val restored = Json.decodeFromString<ReleaseReference>(Json.encodeToString(pinned))
        val fresh = BuiltInProviders.create("anidub", server.client, config)
        val selected = fresh.resolve(restored).torrents.single()
        assertEquals("8", selected.id)
        assertEquals(titles[1], selected.title)
    }

    @Test
    fun aniDubUsesTabIdsWhenLabelsAreMissing() = runTest {
        val server = serverWith(
            """
            <div id="tabs">
            <div class="torrent_c" id="BD1080"><div id="torrent_1_info"></div></div>
            <div class="torrent_c" id="hwp"><div id="torrent_2_info"></div></div>
            <div class="torrent_c" id="web"><div id="torrent_3_info"></div></div>
            <div class="torrent_c"><div id="torrent_4_info"></div></div>
            </div>
            """,
        )
        val site = BuiltInProviders.create("anidub", server.client, config)
        val item = TorrentDescription("anidub", "Film") { infoUrl = "https://tr.anidub.com/story/7" }
        val files = site.resolve(listOf(item)).torrents
        assertEquals(listOf("Film [BDRip 1080p]", "Film [SDTV]", "Film [WEB]", "Film"), files.map { it.title })
    }

    @Test
    fun blueRomsButtonOnlyAcceptsEncodedMagnets() = runTest {
        val magnet = "magnet:?xt=urn:btih:" + "a".repeat(40)
        for (value in listOf(magnet, "https://foreign.example/file", "bad")) {
            val encoded = if (value == "bad") "%%%" else Base64.encode(value.encodeToByteArray())
            val server = serverWith("""<button id="magnet-button" data-link="$encoded"></button>""")
            val site = BuiltInProviders.create("blueroms", server.client)
            val result = site.resolve(
                listOf(
                    TorrentDescription("blueroms", "Game") {
                        infoUrl = "https://www.blueroms.ws/game/7"
                    },
                ),
            )
            if (value == magnet) {
                assertEquals(magnet, result.torrents.single().magnetUrl)
            } else {
                assertIs<ResolveResult.Error>(result)
            }
        }
    }
    private class ResponseCase(val name: String, val template: String, val valid: String)
}
