package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import torrentsearch.BuiltInProviders
import torrentsearch.ChallengeSolution
import torrentsearch.ChallengeSolver
import torrentsearch.TestServer
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.XXX
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam.DOUBAN_ID
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ProviderCoverageTest {
    private val cookies = ProviderConfig(cookies = listOf("sid=active"))
    private val key = ProviderConfig(ProviderCredentials(passkey = "pass", username = "member"), apiKey = "token")

    private suspend fun request(name: String, query: TorrentQuery, config: ProviderConfig = cookies): Url {
        val definition = assertNotNull(BuiltInProviders.find(name))
        assertTrue(definition.canSearch(query, config), name)
        val server = serverWith("No torrents found")
        definition.create(server.client, config).search(query)
        server.client.close()
        return server.urls.single()
    }

    private suspend fun body(name: String, query: TorrentQuery): JsonObject {
        val definition = assertNotNull(BuiltInProviders.find(name))
        assertTrue(definition.canSearch(query, key))
        val server = serverWith("{}")
        definition.create(server.client, key).search(query)
        val post = server.requests.single()
        assertEquals(HttpMethod.Post, post.method)
        server.client.close()
        return Json.parseToJsonElement(post.body.toByteArray().decodeToString()).jsonObject
    }

    @Test
    fun pairedRoutesKeepAccountsSeparate() = runTest {
        val html = pairedNexusSites.filter { it.id.endsWith("-html") }
        assertEquals(21, html.count { it.requiredCredentials == cookieFields })
        assertEquals(11, html.count { it.requiredCredentials == accountFields })
        val server = serverWith("No results")
        val partial = ProviderConfig(ProviderCredentials(username = "member"))
        for (route in html) {
            val api = assertNotNull(BuiltInProviders.find(route.serviceId))
            assertSame(api, BuiltInProviders.find("${route.serviceId}-api"))
            assertEquals(setOf(api, route), BuiltInProviders.routesFor(route.serviceId).toSet())
            val host = Url(route.addresses.first()).host
            assertNull(BuiltInProviders.findByHost(host))
            assertSame(api, BuiltInProviders.resolveByHost(host, config = key))
            assertSame(route, BuiltInProviders.resolveByHost(host, config = cookies))
            assertNull(BuiltInProviders.resolveByHost(host, config = partial))
            assertIs<ProviderResult.Error.LoginRefused>(route.create(server.client, partial).latest())
            assertIs<ProviderResult.Error.LoginRefused>(api.create(server.client, cookies).latest())
        }
        assertTrue(server.requests.isEmpty())
        server.client.close()
    }

    @Test
    fun pairedImdbSearchUsesTheCorrectArea() = runTest {
        val withoutId = setOf("daxiangjiao", "hdbao", "musopia", "nicept", "vc-lib")
        val query = TorrentQuery(imdbId = "1234567")
        for (route in pairedNexusSites.filter { it.id.endsWith("-html") }) {
            val supported = route.serviceId !in withoutId
            assertEquals(supported, route.canSearch(query), route.id)
            val server = serverWith("No torrents found")
            val result = route.create(server.client, cookies).search(query)
            if (supported) {
                result.success()
                assertTrue(server.urls.isNotEmpty())
                for (url in server.urls) {
                    assertEquals("tt1234567", url.parameters["search"])
                    assertEquals(if (route.serviceId == "oshenpt") "1" else "4", url.parameters["search_area"])
                }
            } else {
                assertIs<ProviderResult.Error.InvalidQueryError>(result)
                assertTrue(server.requests.isEmpty())
            }
            server.client.close()
        }
    }

    @Test
    fun doubanQueriesReachEveryAdvertisedRoute() = runTest {
        val query = TorrentQuery { doubanId = 123456 }
        assertEquals(123456, query.copy().doubanId)
        assertNotEquals(query, TorrentQuery())
        val routes = BuiltInProviders.definitions.filter { DOUBAN_ID in it.searchParams }
        assertEquals(72, routes.size)
        for (route in routes) {
            assertTrue(route.canSearch(query, cookies), route.id)
            assertFalse(route.canSearch(TorrentQuery { doubanId = 0 }))
            val server = serverWith("No torrents found")
            route.create(server.client, cookies).search(query).success()
            val area = when (route.id) {
                "hdarea" -> "0"
                "audiences" -> "2"
                "pttime" -> "3"
                "ourbits", "springsunday", "pterclub" -> "5"
                else -> "1"
            }
            assertTrue(server.urls.isNotEmpty())
            for (url in server.urls) {
                assertEquals("123456", url.parameters[route.searchParams.getValue(DOUBAN_ID)], route.id)
                assertEquals(area, url.parameters["search_area"], route.id)
            }
            server.client.close()
        }
    }

    @Test
    fun hdAreaPrefersImdbOverDoubanAndTitle() = runTest {
        val fields = request("hdarea", TorrentQuery("Title", imdbId = "tt1234567", doubanId = 123)).parameters
        assertEquals("tt1234567", fields["search"])
        assertEquals("0", fields["search_area"])
    }

    @Test
    fun skTorrentUsesSemicolonTerminatedCategories() = runTest {
        val url = request("sktorrent", TorrentQuery("Title", GAMES))
        assertEquals("18;30;37;59;60;63;", url.parameters["category"])
    }

    @Test
    fun torrentDdSelectsOneSectionForAFilteredSearch() = runTest {
        val adult = request("torrentdd", TorrentQuery("Title", XXX))
        assertEquals("/browse18.php", adult.encodedPath)
        assertEquals("34,35,36,37,38", adult.parameters["cate"])
        val movie = request("torrentdd", TorrentQuery("Title", MOVIES))
        assertEquals("/browse.php", movie.encodedPath)
        assertEquals("18,19,20,21,22", movie.parameters["cate"])
    }

    @Test
    fun toTheGloryUsesCategoryNamesAndTheRightSection() = runTest {
        val games = request("totheglory", TorrentQuery("Title", GAMES)).parameters
        assertEquals("G", games["c"])
        assertContains(games["search_field"].orEmpty(), "分类:`PS4` ")
        val anime = request("totheglory", TorrentQuery(category = ANIME, imdbId = "tt1234567")).parameters
        assertEquals("M", anime["c"])
        assertEquals("分类:`高清动漫` 分类:`动漫原盘` imdb1234567", anime["search_field"])
    }

    @Test
    fun torrentingCombinesAdvancedIdsAndEmptyCategoryFields() = runTest {
        val fields = request("torrenting", TorrentQuery("Title", BOOKS, "tt1234567", 123)).parameters
        assertEquals("tt1234567 123 Title", fields["q"])
        assertEquals("adv", fields["qf"])
        assertEquals("", fields["20"])
        assertEquals("", fields["102"])
        assertEquals("123", request("torrenting", TorrentQuery(tmdbId = 123)).parameters["q"])
    }

    @Test
    fun dasUnerwarteteTmdbRequiresXmlCredentials() = runTest {
        val query = TorrentQuery(tmdbId = 123)
        assertEquals("123", request("dasunerwartete-api", query, key).parameters["tmdbid"])
        val route = assertNotNull(BuiltInProviders.find("dasunerwartete"))
        assertFalse(route.canSearch(query, cookies))
        val server = serverWith("[]")
        assertIs<ProviderResult.Error.InvalidQueryError>(route.create(server.client, cookies).search(query))
        assertTrue(server.requests.isEmpty())
        server.client.close()
    }

    @Test
    fun immortuosUsesSeparateIdFields() = runTest {
        val fields = request("immortuos", TorrentQuery(tmdbId = 123, tvdbId = 321)).parameters
        assertEquals("123", fields["tmdb"])
        assertEquals("321", fields["tvdb"])
        assertEquals("", fields["search"])
    }

    @Test
    fun beyondHdUsesMovieTmdbAndPrefersImdb() = runTest {
        val movie = body("beyondhd", TorrentQuery(tmdbId = 123))
        assertEquals("movie/123", movie["tmdb_id"]?.jsonPrimitive?.content)
        assertNull(movie["search"])
        val both = body("beyondhd", TorrentQuery(imdbId = "tt1234567", tmdbId = 123))
        assertNull(both["tmdb_id"])
        assertEquals("tt1234567", both["imdb_id"]?.jsonPrimitive?.content)
        assertFalse(assertNotNull(BuiltInProviders.find("beyondhd")).canSearch(TorrentQuery(tmdbId = 123, season = 1)))
    }

    @Test
    fun hdBitsUsesNestedIds() = runTest {
        val fields = body("hdbits", TorrentQuery(imdbId = "tt0000123", tvdbId = 321, season = 2, episode = 4))
        assertEquals(JsonPrimitive(123), fields["imdb"]?.jsonObject?.get("id"))
        val tv = assertNotNull(fields["tvdb"]).jsonObject
        assertEquals(JsonPrimitive(321), tv["id"])
        assertEquals(JsonPrimitive(2), tv["season"])
        assertEquals(JsonPrimitive("4"), tv["episode"])
        assertNull(fields["search"])
        assertEquals(
            JsonPrimitive("2026-01-01"),
            body("hdbits", TorrentQuery(tvdbId = 321, airDate = "2026-01-01"))["search"],
        )
    }

    @Test
    fun broadcastTheNetUsesTvdbFirstAndPreservesEpisodeSearch() = runTest {
        suspend fun params(query: TorrentQuery) = body("btn", query).getValue("params").jsonArray[1].jsonObject
        val episode = params(TorrentQuery(imdbId = "tt1234567", tvdbId = 321, season = 2, episode = 4))
        assertEquals(JsonPrimitive("321"), episode["tvdb"])
        assertNull(episode["imdb"])
        assertEquals(JsonPrimitive("S02E%04%"), episode["name"])
        assertEquals(JsonPrimitive("Episode"), episode["category"])
        val daily = params(TorrentQuery(imdbId = "tt1234567", airDate = "2026-01-01"))
        assertEquals(JsonPrimitive("tt1234567"), daily["imdb"])
        assertEquals(JsonPrimitive("2026.01.01%"), daily["name"])
    }

    @Test
    fun secretCinemaUsesCatalogueNumber() = runTest {
        val fields = request("secret-cinema", TorrentQuery(imdbId = "1234567")).parameters
        assertEquals("tt1234567", fields["cataloguenumber"])
        assertNull(fields["searchstr"])
    }

    @Test
    fun speedCdUsesDeepSearchForImdb() = runTest {
        val url = request("speedcd", TorrentQuery(imdbId = "1234567", season = 2, episode = 4))
        assertEquals("/browse/deep/q/tt1234567%20S02E04", url.encodedPath)
    }

    @Test
    fun specialCategoriesOnlyVisitTheSpecialSection() = runTest {
        mapOf(
            "1ptbar" to XXX,
            "ptskit" to XXX,
            "xloli" to XXX,
            "crabpt" to GAMES,
            "freefarm" to BOOKS,
        ).forEachEntry { name, category ->
            val url = request("$name-html", TorrentQuery("Title", category))
            assertEquals("/special.php", url.encodedPath, name)
        }
    }

    @Test
    fun seedingObligationsFollowTheRowMarker() = runTest {
        suspend fun check(name: String, mark: String, minutes: Int, ratio: Double?) {
            val server =
                serverWith(
                    """
                <table class=torrents><tr><td><a href="details.php?id=1">Test</a>
                <a href="download.php?id=1">File</a>$mark</td></tr></table>
            """,
                )
            val item = BuiltInProviders.create("$name-html", server.client, cookies)
                .latest(MOVIES).success().torrents.single()
            assertEquals(minutes, item.minimumSeedMinutes, name)
            assertEquals(ratio, item.minimumRatio, name)
            server.client.close()
        }
        val marker = """<img title="H&amp;R">"""
        check("freefarm", "", 4320, null)
        check("freefarm", marker, 10080, null)
        check("ultrahd", "", 10080, 2.0)
        check("ultrahd", "<img class=hitandrun>", 20160, 3.0)
        check("zmpt", "", 1440, 0.4)
        check("zmpt", marker, 4320, 1.0)
    }

    @Test
    fun requiredSecondFactorStopsAnIncompleteLogin() = runTest {
        val server = TestServer { req ->
            when (req.url.encodedPath) {
                "/login.php" -> respond("""<form action="takelogin.php"><input name="two_step_code" required></form>""")
                "/takelogin.php" -> respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=active; Path=/"))
                else -> respond("No torrents found")
            }
        }
        suspend fun login(pin: String?): ProviderResult {
            val config = ProviderConfig(ProviderCredentials(username = "member", password = "pw", pin = pin))
            return BuiltInProviders.create("crabpt-html", server.client, config).latest(MOVIES)
        }
        assertIs<ProviderResult.Error.LoginRefused>(login(null))
        assertEquals(1, server.requests.size)
        login("012345").success()
        val post = server.requests.single { it.method == HttpMethod.Post }
        assertEquals("012345", parseQueryString(post.body.toByteArray().decodeToString())["two_step_code"])
        assertTrue(server.urls.none { "012345" in it.toString() })
        server.client.close()
    }

    private fun visitor(name: String, host: String) = runTest {
        var challenges = 0
        val config = ProviderConfig(
            challengeSolver = ChallengeSolver {
                challenges++
                assertEquals("https://$host/addon.php?r=document/view&page=visitor-test", it.url)
                ChallengeSolution(listOf("sid=visitor"), "browser")
            },
        )
        val route = assertNotNull(BuiltInProviders.find(name))
        assertNotNull(route.authenticationFor(config))
        val server =
            serverWith(
                """<table><tr><td>
            <a href="show-0123456789abcdef0123456789abcdef01234567.html">Example</a></td></tr></table>""",
            )
        val site = route.create(server.client, config)
        repeat(2) { site.search(TorrentQuery("Example")).success() }
        assertEquals(1, challenges)
        assertEquals(2, server.requests.size)
        for (request in server.requests) {
            assertEquals("sid=visitor", request.headers[HttpHeaders.Cookie])
            assertEquals("browser", request.headers[HttpHeaders.UserAgent])
        }
        server.client.close()
    }

    @Test fun comicatVisitorSession() = visitor("comicat", "www.comicat.org")

    @Test fun mioBtVisitorSession() = visitor("miobt", "miobt.com")

    @Test
    fun unionFansubOnlyUsesItsOwnForumForLogin() = runTest {
        val server = TestServer { req ->
            when {
                req.method == HttpMethod.Post -> respond(
                    "ok",
                    headers = headersOf(
                        HttpHeaders.SetCookie,
                        "sid=active; Domain=unionfansub.com; Path=/; Secure",
                    ),
                )

                req.url.host == "foro.unionfansub.com" -> respond("""<form action="member.php"></form>""")

                else -> respond("No torrents found")
            }
        }
        val account = ProviderCredentials(username = "member", password = "pw")
        val custom = ProviderConfig(account, baseUrl = "https://other.example")
        assertIs<ProviderResult.Error.LoginRefused>(
            BuiltInProviders.create("unionfansub", server.client, custom).latest(),
        )
        assertTrue(server.requests.isEmpty())
        val provider = BuiltInProviders.create("unionfansub", server.client, ProviderConfig(account))
        provider.latest()
        assertEquals(
            listOf("foro.unionfansub.com", "foro.unionfansub.com", "torrent.unionfansub.com"),
            server.urls.map { it.host },
        )
        val post = server.requests.single { it.method == HttpMethod.Post }
        val fields = parseQueryString(post.body.toByteArray().decodeToString())
        assertEquals("do_login", fields["action"])
        assertEquals("member", fields["username"])
        assertEquals("sid=active", server.requests.last().headers[HttpHeaders.Cookie])
        server.client.close()
    }
}
