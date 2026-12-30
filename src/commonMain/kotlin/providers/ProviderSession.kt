package torrentsearch.providers

import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.matches
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.parseClientCookiesHeader
import io.ktor.http.renderCookieHeader
import io.ktor.http.setCookie
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import torrentsearch.internal.forEachEntry
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class ProviderSession(
    val username: String?,
    val password: String?,
    val cookies: List<String>,
    val userAgent: String,
    val apiKey: String?,
) {
    val loginLock = Mutex()
    val challengeLock = Mutex()

    @Volatile var formCookies: List<Cookie> = emptyList()

    @Volatile private var received: List<Cookie> = emptyList()
    val tokens = TokenSession()
    private val jar = AcceptAllCookiesStorage()

    suspend fun cookiesFor(url: Url): List<Cookie> = jar.get(url)

    fun downloadCookies(url: Url): String {
        if (cookies.isNotEmpty()) return cookies.joinToString("; ")
        return formCookies.filter { it.matches(url) }.joinToString("; ", transform = ::renderCookieHeader)
    }

    suspend fun prepare(request: HttpRequestBuilder) {
        val url = request.url.build()
        for (header in request.headers.getAll(HttpHeaders.Cookie).orEmpty()) {
            parseClientCookiesHeader(header).forEachEntry { name, value ->
                jar.addCookie(url, Cookie(name, value, CookieEncoding.RAW, path = "/"))
            }
        }
        val header = cookiesFor(url).joinToString("; ", transform = ::renderCookieHeader)
        if (header.isNotEmpty()) request.headers[HttpHeaders.Cookie] = header
    }

    suspend fun receive(response: HttpResponse) {
        if (response.headers[HttpHeaders.SetCookie] == null) return
        val url = response.request.url
        for (cookie in response.setCookie()) jar.addCookie(url, cookie)
        received = jar.get(url)
        if (formCookies.isNotEmpty()) formCookies = received
    }

    fun close() = jar.close()

    fun redact(text: String, apiKey: String?, passkey: String?, token: String?): String {
        var result = text
        fun hide(secret: String?) {
            if (!secret.isNullOrEmpty()) {
                result = result.replace(secret, "***").replace(secret.encodeURLParameter(), "***")
            }
        }
        hide(apiKey)
        hide(passkey)
        hide(password)
        hide(username)
        hide(token)
        for (cookie in cookies) hide(cookie.substringAfter('='))
        for (cookie in formCookies) hide(cookie.value)
        for (cookie in received) hide(cookie.value)
        return result
    }
}

internal fun Url.sameOrigin(other: Url): Boolean =
    protocol == other.protocol && host.equals(other.host, true) && port == other.port && user == null &&
        password == null

internal class RequestPacer(private val clock: TimeSource = TimeSource.Monotonic) {
    private val mutex = Mutex()
    private var lastStart: TimeMark? = null

    suspend fun await(interval: Duration) {
        if (interval <= Duration.ZERO) return
        mutex.withLock {
            lastStart?.let { delay(interval - it.elapsedNow()) }
            lastStart = clock.markNow()
        }
    }
}

internal class AccessToken(val value: String, lifetime: Duration) {
    private val expires = TimeSource.Monotonic.markNow() + lifetime
    val expired: Boolean get() = expires.hasPassedNow()

    init {
        require(value.isNotBlank() && lifetime.isPositive())
    }
}

internal class TokenSession {
    private val mutex = Mutex()
    private val current = MutableStateFlow<AccessToken?>(null)
    val value: String? get() = current.value?.value

    suspend fun get(rejected: AccessToken? = null, refresh: suspend () -> AccessToken): AccessToken = mutex.withLock {
        val token = current.value
        if (token != null && token !== rejected && !token.expired) {
            token
        } else {
            refresh().also { current.value = it }
        }
    }
}

internal fun decodePage(bytes: ByteArray, charset: String?): String =
    LegacyCharset.find(charset)?.decode(bytes) ?: bytes.decodeToString()
