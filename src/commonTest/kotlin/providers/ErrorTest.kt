package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.CHALLENGE_PAGE
import torrentsearch.ChallengeRequest
import torrentsearch.ChallengeSolution
import torrentsearch.ChallengeSolver
import torrentsearch.OTHER_PAGE
import torrentsearch.TestServer
import torrentsearch.models.BlockReason
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What all providers have in common when a site doesn't answer as it should. */
class ErrorTest {

    private val query = TorrentQuery(content = "Sintel", imdbId = "tt1727587", category = Category.ALL)
    private fun settings(url: String? = null) = ProviderConfig(
        ProviderCredentials(passkey = "test-passkey", username = "user", password = "secret", csrfToken = "csrf"),
        url,
        "test-key",
        cookies = listOf("sid=test-cookie"),
    )
    private val config = settings()
    private val names = BuiltInProviders.names - "libre"

    private suspend fun searchAll(server: TestServer, check: (String, ProviderResult) -> Unit) {
        names.forEach { name ->
            val provider = BuiltInProviders.create(name, server.client, config)
            check("$name search", provider.search(query))
            provider.capabilities.latestCategories.firstOrNull()?.let { check("$name latest", provider.latest(it)) }
        }
    }

    @Test
    fun challengesAreNeverEmptyResults() = runTest {
        val servers = listOf(
            serverWith(CHALLENGE_PAGE, HttpStatusCode.Forbidden),
            serverWith(CHALLENGE_PAGE, HttpStatusCode.OK),
            serverWith("", HttpStatusCode.Forbidden, headersOf("cf-mitigated", "challenge")),
        )
        servers.forEach { server ->
            searchAll(server) { name, result ->
                val error = assertIs<ProviderResult.Error.Blocked>(result, name)
                assertEquals(BlockReason.CHALLENGE, error.reason, name)
            }
        }
    }

    @Test
    fun foreignPagesAreNeverEmptyResults() = runTest {
        listOf(OTHER_PAGE, "", "{}", "[{\"a\":1}]", "<html><body><table></table></body></html>").forEach { page ->
            searchAll(serverWith(page)) { name, result ->
                assertIs<ProviderResult.Error.UnexpectedPage>(result, "$name with $page")
            }
        }
    }

    @Test
    fun statusesHaveTheirOwnErrors() = runTest {
        searchAll(serverWith("no", HttpStatusCode.Forbidden)) { name, result ->
            assertEquals(BlockReason.FORBIDDEN, assertIs<ProviderResult.Error.Blocked>(result, name).reason)
        }
        searchAll(serverWith("no", HttpStatusCode(451, "Unavailable"))) { name, result ->
            assertEquals(BlockReason.LEGAL, assertIs<ProviderResult.Error.Blocked>(result, name).reason)
        }
        searchAll(serverWith("no", HttpStatusCode.Unauthorized)) { name, result ->
            assertIs<ProviderResult.Error.LoginRefused>(result, name)
        }
        searchAll(serverWith("down", HttpStatusCode.ServiceUnavailable, headersOf(HttpHeaders.RetryAfter, "60"))) {
                name,
                result,
            ->
            val error = assertIs<ProviderResult.Error.RequestError>(result, name)
            assertEquals(HttpStatusCode.ServiceUnavailable, error.httpStatusCode)
            assertEquals("down", error.body)
            assertEquals(1.minutes, error.retryAfter)
        }
    }

    @Test
    fun limitsHaveTheTimeToWait() = runTest {
        searchAll(serverWith("", HttpStatusCode.TooManyRequests, headersOf(HttpHeaders.RetryAfter, "120"))) {
                name,
                result,
            ->
            assertEquals(2.minutes, assertIs<ProviderResult.Error.RateLimited>(result, name).retryAfter)
        }
        searchAll(serverWith("", HttpStatusCode.TooManyRequests)) { name, result ->
            assertNull(assertIs<ProviderResult.Error.RateLimited>(result, name).retryAfter)
        }
        val past = serverWith(
            "",
            HttpStatusCode.TooManyRequests,
            headersOf(HttpHeaders.RetryAfter, "Fri, 02 Jan 2026 03:04:05 GMT"),
        )
        searchAll(past) { name, result ->
            assertEquals(0.seconds, assertIs<ProviderResult.Error.RateLimited>(result, name).retryAfter)
        }
    }

    @Test
    fun connectionProblemsAreReturned() = runTest {
        searchAll(TestServer { throw IllegalStateException("Connection reset by peer") }) { name, result ->
            val error = assertIs<ProviderResult.Error.NetworkError>(result, name)
            assertContains(error.message.orEmpty(), "Connection reset by peer")
        }
    }

    @Test
    fun closedConnectionsAreNotTakenForCancellation() = runTest {
        val server = TestServer { throw CancellationException("Channel was closed") }
        assertIs<ProviderResult.Error.NetworkError>(NyaaProvider(server.client).search(query))
    }

    @Test
    fun slowSitesEndWithAnError() = runTest {
        val server = TestServer { awaitCancellation() }
        val provider = NyaaProvider(server.client, config = ProviderConfig(timeout = 50.milliseconds))
        assertIs<ProviderResult.Error.NetworkError>(provider.search(query))
    }

    @Test
    fun cancellationIsPassedOn() = runTest {
        val isStarted = CompletableDeferred<Unit>()
        val server = TestServer {
            isStarted.complete(Unit)
            awaitCancellation()
        }
        var result: ProviderResult? = null
        val job = launch { result = NyaaProvider(server.client).search(query) }
        isStarted.await()
        job.cancelAndJoin()
        assertNull(result)
    }

    @Test
    fun clientsThatThrowForStatusesWork() = runTest {
        val client = HttpClient(MockEngine { respond(CHALLENGE_PAGE, HttpStatusCode.Forbidden) }) {
            expectSuccess = true
            followRedirects = false
        }
        assertIs<ProviderResult.Error.Blocked>(YtsProvider(client).search(query))
    }

    @Test
    fun keysAreNotInMessages() = runTest {
        val server = TestServer { request -> throw IllegalStateException("Timeout of ${request.url}") }
        val error = assertIs<ProviderResult.Error.NetworkError>(
            nzbGeek.create(server.client, config = config).search(query),
        )
        assertEquals("test-key", server.urls.single().parameters["apikey"])
        assertFalse("test-key" in error.toString())
        assertFalse("test-key" in config.toString())
    }

    @Test
    fun solvedChallengesRepeatTheRequest() = runTest {
        val server = TestServer { request ->
            val isSolved = request.headers[HttpHeaders.Cookie] == "a=1; clearance=abc" &&
                request.headers[HttpHeaders.UserAgent] == "Solver"
            if (isSolved) respond(NYAA_EMPTY_PAGE) else respond(CHALLENGE_PAGE, HttpStatusCode.Forbidden)
        }
        val asked = mutableListOf<ChallengeRequest>()
        val provider = NyaaProvider(
            server.client,
            config = ProviderConfig(
                cookies = listOf("a=1"),
                userAgent = "Mine",
                challengeSolver = { request ->
                    asked += request
                    ChallengeSolution(listOf("clearance=abc"), "Solver")
                },
            ),
        )
        assertTrue(provider.search(query).success().torrents.isEmpty())
        assertTrue(provider.search(query).success().torrents.isEmpty())
        assertEquals("Mine", asked.single().userAgent)
        assertEquals(server.urls.first().toString(), asked.single().url)
        assertEquals(3, server.requests.size)
    }

    @Test
    fun unsolvedChallengesStayAnError() = runTest {
        listOf(
            ChallengeSolver { null },
            ChallengeSolver { throw IllegalStateException() },
            ChallengeSolver { ChallengeSolution(emptyList()) },
        ).forEach { solver ->
            val server = TestServer { respond(CHALLENGE_PAGE, HttpStatusCode.Forbidden, headersOf()) }
            val provider = X1337Provider(server.client, config = ProviderConfig(challengeSolver = solver))
            assertIs<ProviderResult.Error.Blocked>(provider.search(query))
            assertTrue(server.requests.size <= 2)
        }
    }

    @Test
    fun addressesCanBeChanged() = runTest {
        names.forEach { name ->
            val server = serverWith(OTHER_PAGE)
            val provider = BuiltInProviders.create(name, server.client, settings("http://localhost:81/$name/"))
            provider.search(query)
            assertEquals("http://localhost:81/$name", provider.baseUrl)
            assertTrue(server.urls.single().toString().startsWith("http://localhost:81/$name/"), "${server.urls}")
        }
        assertFailsWith<IllegalArgumentException> {
            BuiltInProviders.create("nyaa", serverWith("").client, ProviderConfig("nyaa.si"))
        }
    }

    @Test
    fun unknownCategoriesAreRefused() = runTest {
        val server = serverWith(OTHER_PAGE)
        mapOf("yts" to Category.GAMES, "eztv" to Category.MOVIES, "nyaa" to Category.XXX, "1337x" to Category.BOOKS)
            .forEach { entry ->
                val category = entry.value
                val provider = BuiltInProviders.create(entry.key, server.client)
                assertIs<ProviderResult.Error.InvalidQueryError>(
                    provider.search(
                        query.copy().also {
                            it.category =
                                category
                        },
                    ),
                )
                assertIs<ProviderResult.Error.InvalidQueryError>(provider.latest(category))
            }
        assertTrue(server.requests.isEmpty())
    }
}
