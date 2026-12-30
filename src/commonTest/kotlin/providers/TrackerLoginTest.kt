package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import torrentsearch.DownloadType
import torrentsearch.TestServer
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrackerLoginTest {
    private val credentials = ProviderConfig(ProviderCredentials("pid-1", "member", "p&a"))
    private val site = tracker(
        TrackerFormat.NEXUS_HTML,
        "test",
        "Test",
        listOf("https://test.example"),
        emptyMap(),
        TrackerOptions(login = LoginForm(), resolveDetails = true),
    )

    @Test
    fun concurrentSearchesShareFormAndForwardHiddenInputs() = runTest {
        val server = TestServer { request ->
            when (request.url.encodedPath) {
                "/login.php" -> respond(
                    """
                    <form action="takelogin.php"><input type=hidden name=csrf value="a+b"></form>
                """,
                )

                "/takelogin.php" -> respond(
                    "",
                    HttpStatusCode.Found,
                    headersOf(
                        HttpHeaders.SetCookie to listOf("sid=private; Path=/; HttpOnly"),
                        HttpHeaders.Location to listOf("/index.php"),
                    ),
                )

                else -> respond("No torrents found")
            }
        }
        val provider = site.create(server.client, credentials)
        List(2) { async { provider.latest().success() } }.awaitAll()
        val post = server.requests.single { it.method == HttpMethod.Post }
        val fields = parseQueryString(post.body.toByteArray().decodeToString())
        assertEquals("a+b", fields["csrf"])
        assertEquals("member", fields["username"])
        assertEquals("p&a", fields["password"])
        assertEquals(4, server.requests.size)
        assertTrue(server.requests.takeLast(2).all { it.headers[HttpHeaders.Cookie] == "sid=private" })
        val torrent = TorrentDescription("test", "Example") { torrentUrl = "https://test.example/download.php?id=3" }
        assertEquals("sid=private", provider.downloadRequest(torrent)?.headers?.get(HttpHeaders.Cookie))
        provider.enable("new", "other", emptyList())
        assertNull(provider.downloadRequest(torrent))
    }

    @Test
    fun externalRedirectDoesNotConfirmLoginEvenWithACookie() = runTest {
        val server = TestServer { request ->
            if (request.method == HttpMethod.Get) {
                respond("""<form action="takelogin.php"></form>""")
            } else {
                respond(
                    "",
                    HttpStatusCode.Found,
                    headersOf(
                        HttpHeaders.SetCookie to listOf("sid=guest; Path=/"),
                        HttpHeaders.Location to listOf("https://other.example/"),
                    ),
                )
            }
        }
        assertIs<ProviderResult.Error.RequestError>(site.create(server.client, credentials).latest())
        assertEquals(2, server.requests.size)
    }

    @Test
    fun refreshedSessionCookiesRespectDownloadPaths() = runTest {
        val server = TestServer { request ->
            when (request.url.encodedPath) {
                "/login.php" -> respond("""<form action="takelogin.php"></form>""")

                "/takelogin.php" -> respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=old; Path=/"))

                else -> respond(
                    "No torrents found",
                    headers = headersOf(
                        HttpHeaders.SetCookie,
                        listOf("sid=new; Path=/", "listing=only; Path=/torrents.php"),
                    ),
                )
            }
        }
        val provider = site.create(server.client, credentials)
        provider.latest().success()
        val item = TorrentDescription("test", "Example") { torrentUrl = "https://test.example/download.php?id=3" }
        assertEquals("sid=new", provider.downloadRequest(item)?.headers?.get(HttpHeaders.Cookie))
    }

    @Test
    fun interactiveLoginNeverPostsAPartialForm() = runTest {
        val server = serverWith("""<form action="takelogin.php"><input name="imagestring"></form>""")
        assertIs<ProviderResult.Error.LoginRefused>(site.create(server.client, credentials).latest())
        assertEquals(HttpMethod.Get, server.requests.single().method)
    }

    @Test
    fun expiredFormSessionSignsInOnTheNextSearch() = runTest {
        var logins = 0
        var searches = 0
        val server = TestServer { request ->
            when (request.url.encodedPath) {
                "/login.php" -> respond("""<form action="takelogin.php"></form>""")

                "/takelogin.php" -> {
                    logins++
                    respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=session$logins; Path=/"))
                }

                else -> {
                    searches++
                    if (searches == 2) {
                        respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/users/login"))
                    } else {
                        respond("No torrents found")
                    }
                }
            }
        }
        val provider = site.create(server.client, credentials)
        provider.latest().success()
        assertIs<ProviderResult.Error.LoginRefused>(provider.latest())
        assertEquals(1, logins)
        provider.latest().success()
        assertEquals(2, logins)
        assertEquals("sid=session2", server.requests.last().headers[HttpHeaders.Cookie])
    }

    private fun ResolveResult.assertLoginRefused() {
        assertIs<ProviderResult.Error.LoginRefused>(assertIs<ResolveResult.Error.ProviderError>(this).error)
    }

    @Test
    fun expiredFormSessionSignsInOnTheNextResolve() = runTest {
        for (status in listOf(HttpStatusCode.Found, HttpStatusCode.Unauthorized, HttpStatusCode.OK)) {
            var logins = 0
            val server = TestServer { request ->
                when (request.url.encodedPath) {
                    "/login.php" -> respond("""<form action="takelogin.php"></form>""")

                    "/takelogin.php" -> {
                        logins++
                        respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=session$logins; Path=/"))
                    }

                    "/torrents.php" -> respond(listing)

                    "/details.php" -> when {
                        request.headers[HttpHeaders.Cookie] == "sid=session2" -> respond(download)

                        status == HttpStatusCode.OK -> respond("""<form><input type="password"></form>""")

                        status == HttpStatusCode.Found -> respond(
                            "",
                            status,
                            headersOf(HttpHeaders.Location, "/login.php?returnto=%2Fdetails.php%3Fid%3D1"),
                        )

                        else -> respond("", status)
                    }

                    else -> error("Unexpected request")
                }
            }
            val provider = site.create(server.client, credentials)
            val items = provider.latest().success().torrents
            assertFalse(items.single().isResolved)
            provider.resolve(items).assertLoginRefused()
            assertEquals(1, logins)
            assertEquals("sid=session1", server.requests.last().headers[HttpHeaders.Cookie])
            val resolved = provider.resolve(items).torrents.single()
            assertEquals("https://test.example/download.php?id=1", resolved.torrentUrl)
            assertEquals(2, logins)
            assertEquals(2, server.urls.count { it.encodedPath == "/details.php" })
        }
    }

    private val listing = """<table class="torrents"><tr><td><a href="details.php?id=1">Example</a></td></tr></table>"""
    private val download = """<a href="download.php?id=1">Download</a>"""

    @Test
    fun lateRefusalCannotReplaceANewerSession() = runTest {
        checkLateRefusal(rotate = false)
        checkLateRefusal(rotate = true)
    }

    private suspend fun CoroutineScope.checkLateRefusal(rotate: Boolean) {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var logins = 0
        val server = TestServer { request ->
            when (request.url.encodedPath) {
                "/login.php" -> respond("""<form action="takelogin.php"></form>""")

                "/takelogin.php" -> {
                    logins++
                    respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=session$logins; Path=/"))
                }

                "/torrents.php" -> respond(listing)

                else -> when {
                    started.complete(Unit) -> {
                        finish.await()
                        respond("", HttpStatusCode.Unauthorized, headersOf(HttpHeaders.SetCookie, "sid=stale; Path=/"))
                    }

                    request.headers[HttpHeaders.Cookie] == "sid=session2" -> respond(download)

                    rotate -> respond(download, headers = headersOf(HttpHeaders.SetCookie, "sid=session2; Path=/"))

                    else -> respond("", HttpStatusCode.Unauthorized)
                }
            }
        }
        val provider = site.create(server.client, credentials)
        val items = provider.latest().success().torrents
        val late = async { provider.resolve(items) }
        started.await()
        try {
            if (!rotate) provider.resolve(items).assertLoginRefused()
            assertIs<ResolveResult.Success>(provider.resolve(items))
        } finally {
            finish.complete(Unit)
        }
        late.await().assertLoginRefused()
        assertIs<ResolveResult.Success>(provider.resolve(items))
        assertEquals(if (rotate) 1 else 2, logins)
        assertEquals("sid=session2", server.requests.last().headers[HttpHeaders.Cookie])
    }

    @Test
    fun discoveryRecognizesLoginFormsBeforeExtractingFilesOrVariants() = runTest {
        val comment = Detail(thanksPath = "/comment.php", comment = true, selector = "a")
        val variants = Detail(variants = { listOf(DownloadVariant("1", "/download.php?id=1")) })
        for (detail in listOf(comment, variants)) {
            val definition = discovery(
                "test",
                "Test",
                listOf("https://test.example"),
                wordpress(),
                WebListing("article", "a"),
                setOf(DownloadType.TORRENT_FILE),
                detail = detail,
                login = LoginForm(),
            )
            var logins = 0
            val server = TestServer { request ->
                when (request.url.encodedPath) {
                    "/login.php" -> respond("""<form action="takelogin.php"></form>""")

                    "/takelogin.php" -> {
                        logins++
                        respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=$logins; Path=/"))
                    }

                    "/comment.php" -> respond("ok")

                    else -> if (logins == 1) respond("<form><input type=password></form>") else respond(download)
                }
            }
            val config =
                ProviderConfig(credentials.credentials, allowTrackerThanks = true, trackerThanksComment = "Thanks")
            val provider = definition.create(server.client, config)
            provider.resolve(listOf(release, release)).assertLoginRefused()
            assertIs<ResolveResult.Success>(provider.resolve(listOf(release)))
            assertEquals(2, logins)
            assertEquals(if (detail === comment) 1 else 0, server.urls.count { it.encodedPath == "/comment.php" })
            assertEquals(2, server.urls.count { it.encodedPath == "/details.php" })
        }
    }

    private val release = TorrentDescription("test", "Example") {
        id = "1"
        infoUrl = "https://test.example/details.php?id=1"
    }

    @Test
    fun wrongPasswordStopsResolutionAfterOneAttempt() = runTest {
        val server = TestServer { request ->
            if (request.method == HttpMethod.Post) {
                respond("bad credentials")
            } else {
                respond("""<form action="takelogin.php"></form>""")
            }
        }
        site.create(server.client, credentials).resolve(listOf(release, release)).assertLoginRefused()
        assertEquals(listOf(HttpMethod.Get, HttpMethod.Post), server.requests.map { it.method })
    }

    @Test
    fun tokenIsRefreshedOnceOnPreconditionFailure() = runTest {
        val definition = apiTracker(
            "test",
            "Test",
            listOf("https://test.example"),
            emptyMap(),
            ApiOptions(ApiFormat.AVISTAZ, ApiAuth.BEARER),
        )
        var logins = 0
        val server = TestServer { request ->
            when {
                request.method == HttpMethod.Post -> {
                    logins++
                    respond("""{"token":"session$logins"}""")
                }

                request.headers[HttpHeaders.Authorization] == "Bearer session2" -> respond("""{"data":[]}""")

                else -> respond("", HttpStatusCode.PreconditionFailed)
            }
        }
        definition.create(server.client, credentials).latest().success()
        assertEquals(2, logins)
        assertEquals(4, server.requests.size)
        assertContains(server.requests.first().body.toByteArray().decodeToString(), "pid=pid-1")
    }

    @Test
    fun rejectedLoginDoesNotRunASearch() = runTest {
        val definition = apiTracker(
            "test",
            "Test",
            listOf("https://test.example"),
            emptyMap(),
            ApiOptions(ApiFormat.SPEED_APP, ApiAuth.BEARER),
        )
        val server = serverWith("denied", HttpStatusCode.Unauthorized)
        assertIs<ProviderResult.Error.LoginRefused>(definition.create(server.client, credentials).latest())
        val request = server.requests.single()
        assertEquals("/api/login", request.url.encodedPath)
        assertEquals("""{"username":"member","password":"p&a"}""", request.body.toByteArray().decodeToString())
    }
}
