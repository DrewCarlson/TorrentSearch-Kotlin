package torrentsearch

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import torrentsearch.models.ProviderResult
import kotlin.test.assertIs

/** Answers instead of a real site and remembers the requests. */
class TestServer(
    private val answer: suspend MockRequestHandleScope.(HttpRequestData) -> HttpResponseData,
) {
    private val lock = Mutex()
    val requests = mutableListOf<HttpRequestData>()
    val urls: List<Url> get() = requests.map { it.url }
    val client = HttpClient(MockEngine { request ->
        lock.withLock { requests += request }
        answer(request)
    }) { followRedirects = false }
}

/** Gives the same [body] for each request. */
fun serverWith(
    body: String,
    status: HttpStatusCode = HttpStatusCode.OK,
    vararg headers: Pair<String, String>,
) = TestServer { respond(body, status, headersOf(*headers.map { it.first to listOf(it.second) }.toTypedArray())) }

fun ProviderResult.success(): ProviderResult.Success = assertIs<ProviderResult.Success>(this)

const val CHALLENGE_PAGE = """<!DOCTYPE html><html lang="en-US"><head><title>Just a moment...</title>
<meta http-equiv="refresh" content="360"></head><body><noscript>Enable JavaScript and cookies to continue</noscript>
<script src="/cdn-cgi/challenge-platform/h/b/orchestrate/chl_page/v1"></script></body></html>"""

const val OTHER_PAGE = "<!DOCTYPE html><html><head><title>Domain for sale</title></head><body><p>Buy it</p></body></html>"
