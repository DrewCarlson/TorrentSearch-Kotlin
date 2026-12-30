package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import torrentsearch.TestServer
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs

class ClassicProviderTest {
    private val cookie = ProviderConfig(cookies = listOf("sid=member"))
    private val row = """<table><tr><td><a href="details.php?id=7">Title</a></td>
        <td><a href="download.php?id=7">File</a></td></tr></table>"""

    private fun site(
        route: SearchRoute = SearchRoute("/browse.php", "q", CategoryFilter.NONE),
        form: LoginForm? = null,
        thanks: Thanks? = null,
    ) = classic(
        "test",
        "Test",
        listOf("https://test.example"),
        "en-US",
        mapOf(Category.TV to "2,7"),
        route,
        Listing("tr", "a[href^='details']", ListingStats(null, null, null), thanks = thanks),
        login = form,
    )

    @Test
    fun legacyPagesAndRequestsUseTheSameCharacterTable() = runTest {
        val bytes = row.substringBefore("Title").encodeToByteArray() + byteArrayOf(0xdf.toByte()) +
            row.substringAfter("Title").encodeToByteArray()
        for (post in listOf(false, true)) {
            val server = TestServer { respond(bytes) }
            val route = SearchRoute(
                "/tracker.php",
                "nm",
                CategoryFilter.FORUM,
                Paging.START,
                charset = LegacyCharset.CYRILLIC,
                post = post,
            )
            val result = site(route).create(server.client, cookie)
                .search(TorrentQuery(content = "Я&", category = Category.TV, page = 2)).success()
            assertEquals("Я", result.torrents.single().title)
            val request = server.requests.single()
            val data = if (post) request.body.toByteArray().decodeToString() else request.url.encodedQuery
            assertContains(data, "nm=%DF%26")
            assertContains(data, "start=50")
            assertEquals(listOf("2", "7"), parseQueryString(data).getAll("f[]"))
        }
    }

    @Test
    fun formTargetsAndFieldNamesComeFromTheSameOrigin() = runTest {
        val server = TestServer { request ->
            when (request.url.encodedPath) {
                "/login.php" -> respond(
                    """
                    <form action="./signin"><input name="uid" placeholder="Username">
                    <input name="pwd" placeholder="Password"><input type=hidden name=csrf value=test></form>
                """,
                )

                "/signin" -> respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=member; Path=/"))

                else -> respond(row)
            }
        }
        val account = ProviderConfig(ProviderCredentials(username = "me", password = "pw", pin = "1234"))
        val form = LoginForm(
            user = "input[placeholder=Username]",
            password = "input[placeholder=Password]",
            selector = "form",
            useAction = true,
            pinField = "secure_pin",
        )
        site(form = form).create(server.client, account).latest().success()
        val post = server.requests.single { it.method == HttpMethod.Post }
        val fields = parseQueryString(post.body.toByteArray().decodeToString())
        assertEquals("me", fields["uid"])
        assertEquals("pw", fields["pwd"])
        assertEquals("1234", fields["secure_pin"])
        assertEquals("test", fields["csrf"])
        val unsafe = serverWith("""<form action="https://outside.example/login"></form>""")
        assertIs<ProviderResult.Error.LoginRefused>(site(form = form).create(unsafe.client, account).latest())
        assertEquals(1, unsafe.requests.size)
    }

    @Test
    fun thanksRequireConsentAndOnlyRunForSelectedFiles() = runTest {
        val server = serverWith(row)
        val definition = site(thanks = Thanks.TORRENT)
        val provider = definition.create(server.client, cookie)
        val item = provider.latest().success().torrents.single()
        assertFalse(item.isResolved)
        assertIs<ResolveResult.Error.ProviderError>(provider.resolve(listOf(item)))
        assertEquals(1, server.requests.size)
        val config = ProviderConfig(ProviderCredentials(), cookies = cookie.cookies, allowTrackerThanks = true)
        val result = definition.create(server.client, config).resolve(listOf(item, item))
        assertEquals(2, result.torrents.size)
        assertEquals("/takethanks.php", server.requests.single { it.method == HttpMethod.Post }.url.encodedPath)
        assertEquals("/details.php", server.urls.last().encodedPath)
    }

    @Test
    fun expiredListingSessionDoesNotRepeatThanks() = runTest {
        var logins = 0
        val server = TestServer { request ->
            when (request.url.encodedPath) {
                "/login.php" -> respond("""<form action="takelogin.php"></form>""")

                "/takelogin.php" -> {
                    logins++
                    respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=$logins; Path=/"))
                }

                "/browse.php" -> respond(row)

                "/takethanks.php" -> respond("ok")

                else -> if (request.headers[HttpHeaders.Cookie] == "sid=2") {
                    respond(row)
                } else {
                    respond("<form><input type=password></form>")
                }
            }
        }
        val definition = site(form = LoginForm(), thanks = Thanks.TORRENT)
        val config = ProviderConfig(ProviderCredentials(username = "me", password = "pw"), allowTrackerThanks = true)
        val provider = definition.create(server.client, config)
        val item = provider.latest().success().torrents.single()
        val failure = assertIs<ResolveResult.Error.ProviderError>(provider.resolve(listOf(item, item)))
        assertIs<ProviderResult.Error.LoginRefused>(failure.error)
        assertIs<ResolveResult.Success>(provider.resolve(listOf(item)))
        assertEquals(1, server.urls.count { it.encodedPath == "/takethanks.php" })
        assertEquals(2, logins)
    }

    @Test
    fun malformedAndForeignLinksAreNotDownloadable() = runTest {
        val server = serverWith(row.replace("download.php", "https://other.example/download.php"))
        assertIs<ProviderResult.Error.UnexpectedPage>(site().create(server.client, cookie).latest())
    }
}
