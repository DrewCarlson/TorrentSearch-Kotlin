package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.parameters
import io.ktor.http.parseQueryString
import io.ktor.http.takeFrom
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.TorrentSearch
import torrentsearch.internal.localLink
import torrentsearch.models.Category
import torrentsearch.models.ProviderCapabilities
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ProviderSessionTest {
    private class Site(
        private val client: HttpClient,
        config: ProviderConfig = ProviderConfig(),
        interval: Duration = Duration.ZERO,
    ) : BaseTorrentProvider(config = config) {
        override val name = "test"
        override val baseUrl = "https://site.example"
        override val searchPath = "/search"
        override val categories = emptyMap<Category, String>()
        override val searchParams = emptyMap<SearchParam, String>()
        override val capabilities = ProviderCapabilities(emptySet(), emptySet(), minimumDelay = interval)
        override suspend fun search(query: TorrentQuery) = ProviderResult.Success(name, emptyList())

        suspend fun get(address: String = baseUrl) = httpGet(client) { url.takeFrom(address) }
        suspend fun login() = httpPostForm(
            client,
            parameters {
                append("username", checkNotNull(username))
                append("password", checkNotNull(password))
            },
        ) { url.takeFrom("$baseUrl/login") }
        suspend fun json() = httpPostJson(client, """{"q":"test"}""") { url.takeFrom("$baseUrl/query") }
        suspend fun authorized(refresh: suspend () -> AccessToken) =
            authenticatedGet(client, refresh) { url.takeFrom(baseUrl) }
    }

    @Test
    fun loginLocationsAreRefusedWithoutFollowing() = runTest {
        val config = ProviderConfig(baseUrl = "https://site.example", cookies = listOf("sid=expired"))
        val paths = listOf("/login", "/users/login/", "/login/index", "/auth/login", "/LOGIN.php", "/account-login.php")
        for (path in paths) {
            val location = "https://site.example$path?returnto=%2Fselection.php"
            val server = serverWith("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, location))
            val provider = BuiltInProviders.create("ds-reloaded", server.client, config)
            assertIs<ProviderResult.Error.LoginRefused>(provider.search(TorrentQuery { content = "Example" }), path)
            assertEquals(1, server.requests.size)
        }
        val server = serverWith("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/haustuer.php"))
        val provider = BuiltInProviders.create("spiritofrevolution", server.client, config)
        assertIs<ProviderResult.Error.LoginRefused>(provider.search(TorrentQuery { content = "Example" }))
        assertEquals(1, server.requests.size)
    }

    @Test
    fun movedPagesUseTheNewQueryAndCurrentCookies() = runTest {
        val server = TestServer { request ->
            if (request.url.encodedPath == "/browse.php") {
                respond(
                    "",
                    HttpStatusCode.MovedPermanently,
                    headersOf(
                        HttpHeaders.Location to listOf("/browse?search=Example#top"),
                        HttpHeaders.SetCookie to listOf("sid=updated; Path=/"),
                    ),
                )
            } else {
                respond("ok")
            }
        }
        val config = ProviderConfig(cookies = listOf("sid=valid"))
        val page = Site(server.client, config).get("https://site.example/browse.php?old=secret")
        assertEquals("ok", page.body)
        assertEquals("https://site.example/browse?search=Example", server.urls.last().toString())
        assertEquals(listOf("sid=valid", "sid=updated"), server.requests.map { it.headers[HttpHeaders.Cookie] })
    }

    @Test
    fun relativeRedirectsKeepAuthorizationAndReplaceTheQuery() = runTest {
        val server = TestServer { request ->
            val location = when (request.url.encodedPath) {
                "/", "" -> "https://site.example/dir/page?foo=1"
                "/dir/page" -> "../next?x=1"
                else -> if (request.url.parameters["x"] == "1") "?x=2" else null
            }
            if (location == null) {
                respond("ok")
            } else {
                respond("", HttpStatusCode.TemporaryRedirect, headersOf(HttpHeaders.Location, location))
            }
        }
        val site = Site(server.client)
        val page = site.authorized { AccessToken("token", 1.minutes) }
        assertEquals("ok", page.body)
        assertEquals("https://site.example/next?x=2", server.urls.last().toString())
        assertEquals(4, server.requests.size)
        assertTrue(server.requests.all { it.headers[HttpHeaders.Authorization] == "Bearer token" })
    }

    @Test
    fun redirectsStopAtTheOriginAndNeverReplayPosts() = runTest {
        val config = ProviderConfig(cookies = listOf("sid=private"))
        for (location in listOf(
            "https://other.example/login",
            "//other.example/path",
            "http://site.example/path",
            "https://site.example:8443/path",
            "https://someone@site.example/path",
            "https://www.site.example/path",
            "javascript:alert(1)",
            "/bad\\path",
        )) {
            val server = serverWith("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, location))
            assertIs<ProviderResult.Error.RequestError>(Site(server.client, config).get().error, location)
            assertEquals(1, server.requests.size)
        }
        val server = serverWith("", HttpStatusCode.SeeOther, headersOf(HttpHeaders.Location, "/next"))
        assertIs<ProviderResult.Error.RequestError>(Site(server.client, config).json().error)
        assertEquals(1, server.requests.size)
    }

    @Test
    fun redirectChainsAreBoundedAndPaced() = runTest {
        var hops = 0
        val server = TestServer {
            respond("", HttpStatusCode.PermanentRedirect, headersOf(HttpHeaders.Location, "/next/${++hops}"))
        }
        val site = Site(server.client)
        val error = assertIs<ProviderResult.Error.RequestError>(site.get().error)
        assertEquals(308, error.httpStatusCode?.value)
        assertEquals(4, server.requests.size)

        val paced = Site(server.client, ProviderConfig(timeout = 200.milliseconds), interval = 1.seconds)
        assertIs<ProviderResult.Error.NetworkError>(paced.get().error)
        assertEquals(5, server.requests.size)
    }

    @Test
    fun credentialsAreScopedAndRedacted() = runTest {
        val secrets = ProviderCredentials("pass+key", "account", "password1")
        val config = ProviderConfig(secrets, apiKey = "my-key", cookies = listOf("sid=private-cookie"))
        val server = serverWith("pass%2Bkey account password1 my-key private-cookie", HttpStatusCode.BadRequest)
        val site = Site(server.client, config)
        val error = assertIs<ProviderResult.Error.RequestError>(site.get().error)
        assertEquals("*** *** *** *** ***", error.body)
        assertFalse("pass+" in secrets.toString() + config.toString())
        assertIs<ProviderResult.Error.NetworkError>(site.get("https://other.example/").error)
        assertEquals(1, server.requests.size)
        assertEquals("sid=private-cookie", server.requests.single().headers[HttpHeaders.Cookie])
    }

    @Test
    fun formLoginAndJsonPostUseAnIsolatedSession() = runTest {
        val server = TestServer { request ->
            if (request.url.encodedPath == "/login") {
                respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=abc; Path=/"))
            } else {
                respond("ok")
            }
        }
        val site = Site(server.client)
        site.enable("someone", "a&b", emptyList())
        assertEquals("ok", site.login().body)
        assertEquals("ok", site.json().body)
        assertEquals("ok", Site(server.client).get().body)
        val login = server.requests[0]
        val json = server.requests[1]
        val other = server.requests[2]
        assertEquals(HttpMethod.Post, login.method)
        assertEquals("username=someone&password=a%26b", login.body.toByteArray().decodeToString())
        assertEquals(HttpMethod.Post, json.method)
        assertEquals("""{"q":"test"}""", json.body.toByteArray().decodeToString())
        assertEquals("sid=abc", json.headers[HttpHeaders.Cookie])
        assertNull(other.headers[HttpHeaders.Cookie])
        site.enable("other", "p", emptyList())
        site.get()
        assertNull(server.requests.last().headers[HttpHeaders.Cookie])
    }

    @Test
    fun authenticatedProvidersUseTheSuppliedClientWithoutCloningIt() = runTest {
        var installations = 0
        val client = HttpClient(MockEngine { respond("ok") }) {
            followRedirects = false
            install("count installations") { installations++ }
        }
        TorrentSearch(client, enableDefaultProviders = false).use { search ->
            for (name in listOf("13city-api", "1ptbar-api")) {
                val site = assertNotNull(search.provider(name))
                site.enable(apiKey = "test")
                assertIs<ProviderResult.Error.UnexpectedPage>(site.latest())
            }
        }
        assertEquals("ok", Site(client).get().body)
        assertEquals(1, installations)
        client.close()
    }

    @Test
    fun sharedClientSeparatesConcurrentAccountsAndDiscardsRotatedSessions() = runTest {
        val server = TestServer { request ->
            if (request.url.encodedPath == "/login") {
                val user = parseQueryString(request.body.toByteArray().decodeToString())["username"]
                respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=$user; Path=/; HttpOnly"))
            } else {
                respond(request.headers[HttpHeaders.Cookie] ?: "anonymous")
            }
        }
        List(12) { i ->
            async {
                Site(server.client).use { site ->
                    site.enable("account$i", "password", emptyList())
                    site.login()
                    assertEquals("sid=account$i", site.get().body)
                    site.enable(apiKey = "rotated")
                    assertEquals("anonymous", site.get().body)
                }
            }
        }.awaitAll()
        assertEquals("anonymous", Site(server.client).get().body)
    }

    @Test
    fun sharedCookiePluginsAndAutomaticRedirectsFailBeforeSendingCredentials() = runTest {
        for (cookies in listOf(false, true)) {
            val client = HttpClient(MockEngine { fail("No request expected") }) {
                followRedirects = !cookies
                if (cookies) install(HttpCookies)
            }
            val site = Site(client, ProviderConfig(apiKey = "secret"))
            assertIs<ProviderResult.Error.InvalidQueryError>(site.get().error)
            client.close()
        }
    }

    @Test
    fun redirectsAndChallengesDoNotReplayCredentials() = runTest {
        val redirect = serverWith("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://other.example/"))
        val config = ProviderConfig(apiKey = "key", challengeSolver = { fail("POST must not be retried") })
        assertIs<ProviderResult.Error.RequestError>(Site(redirect.client, config).get().error)
        assertEquals(1, redirect.requests.size)
        val challenge = serverWith(torrentsearch.CHALLENGE_PAGE, HttpStatusCode.Forbidden)
        assertIs<ProviderResult.Error.Blocked>(Site(challenge.client, config).json().error)
        assertEquals(1, challenge.requests.size)
    }

    @Test
    fun concurrentRejectionsShareARefresh() = runTest {
        val server = TestServer { request ->
            if (request.headers[HttpHeaders.Authorization] == "Bearer new") {
                respond("ok")
            } else {
                respond("expired", HttpStatusCode.Unauthorized)
            }
        }
        var attempts = 0
        val site = Site(server.client)
        val answers = List(8) {
            async {
                site.authorized {
                    yield()
                    AccessToken(if (++attempts == 1) "old" else "new", 5.minutes)
                }
            }
        }.awaitAll()
        assertTrue(answers.all { it.body == "ok" })
        assertEquals(2, attempts)
    }

    @Test
    fun startsAreSpacedAcrossCallers() = runTest {
        val pacer = RequestPacer(testScheduler.timeSource)
        val times = List(4) {
            async {
                pacer.await(2.seconds)
                currentTime
            }
        }.awaitAll()
        assertEquals(listOf(0L, 2000L, 4000L, 6000L), times)
    }

    @Test
    fun linksStayOnTheConfiguredOrigin() {
        val base = Url("https://site.example:8080/base")
        assertEquals("https://site.example:8080/base/file?id=4", base.localLink("./file?id=4").toString())
        for (link in listOf("//other.example", "https://site.example", "http://site.example:8080", "file:abc")) {
            assertNull(base.localLink(link))
        }
        assertEquals("Café", decodePage(byteArrayOf(67, 97, 102, -23), "ISO-8859-1"))
    }
}
