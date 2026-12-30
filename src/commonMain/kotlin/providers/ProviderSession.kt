package torrentsearch.providers

import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.matches
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.request
import io.ktor.http.Cookie
import io.ktor.http.CookieEncoding
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.http.parseClientCookiesHeader
import io.ktor.http.renderCookieHeader
import io.ktor.http.setCookie
import io.ktor.http.takeFrom
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import torrentsearch.internal.forEachEntry
import torrentsearch.internal.takeIfWebAddress
import torrentsearch.models.ProviderResult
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
    val thanks by lazy { TrackerThanks() }

    @Volatile var formCookies: List<Cookie> = emptyList()
        private set

    @Volatile private var received: List<Cookie> = emptyList()
    val tokens = TokenSession()
    private val cookieLock = Mutex()

    @Volatile private var jar = AcceptAllCookiesStorage()

    suspend fun confirmLogin(url: Url): Boolean = cookieLock.withLock {
        formCookies = jar.get(url)
        formCookies.isNotEmpty()
    }

    suspend fun invalidateLogin(sent: List<Cookie>) {
        if (sent.isEmpty()) return
        cookieLock.withLock {
            if (sent !== formCookies) return
            formCookies = emptyList()
            jar.close()
            jar = AcceptAllCookiesStorage()
        }
    }

    fun downloadCookies(url: Url): String {
        if (cookies.isNotEmpty()) return cookies.joinToString("; ")
        return formCookies.filter { it.matches(url) }.joinToString("; ", transform = ::renderCookieHeader)
    }

    suspend fun prepare(request: HttpRequestBuilder): List<Cookie> = cookieLock.withLock {
        val url = request.url.build()
        for (header in request.headers.getAll(HttpHeaders.Cookie).orEmpty()) {
            parseClientCookiesHeader(header).forEachEntry { name, value ->
                jar.addCookie(url, Cookie(name, value, CookieEncoding.RAW, path = "/"))
            }
        }
        val header = jar.get(url).joinToString("; ", transform = ::renderCookieHeader)
        if (header.isNotEmpty()) request.headers[HttpHeaders.Cookie] = header
        formCookies
    }

    suspend fun receive(response: HttpResponse, sent: List<Cookie>) {
        if (response.headers[HttpHeaders.SetCookie] == null) return
        cookieLock.withLock {
            // A delayed response must not overwrite a newer session.
            if (sent !== formCookies) return
            val url = response.request.url
            for (cookie in response.setCookie()) jar.addCookie(url, cookie)
            received = jar.get(url)
            if (sent.isNotEmpty() && sent != received) formCookies = received
        }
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

// A details page can refuse a session after the tracker has already accepted the comment.
internal class TrackerThanks {
    private val lock = Mutex()
    private val accepted = linkedSetOf<String>()

    suspend fun sendOnce(id: String, send: suspend () -> ProviderResult.Error?): ProviderResult.Error? = lock.withLock {
        if (id in accepted) return@withLock null
        send()?.let { return@withLock it }
        if (accepted.size == 128) accepted.remove(accepted.first())
        accepted.add(id)
        null
    }
}

internal fun Url.sameOrigin(other: Url): Boolean =
    protocol == other.protocol && host.equals(other.host, true) && port == other.port && user == null &&
        password == null

internal fun HttpResponse.redirectTarget(): Url? {
    when (status.value) {
        301, 302, 303, 307, 308 -> Unit
        else -> return null
    }
    val location = headers[HttpHeaders.Location]?.substringBefore('#')?.trim() ?: return null
    if (location.isEmpty() || '\\' in location || location.any { it < ' ' }) return null
    val current = request.url
    val target = runCatching {
        when {
            location.startsWith("//") -> Url(current.protocol.name + ":" + location)

            location.takeIfWebAddress() != null -> Url(location)

            ':' in location.substringBefore('?').substringBefore('/') -> return null

            else -> URLBuilder(current).apply {
                parameters.clear()
                trailingQuery = false
                fragment = ""
                takeFrom(location)
            }.build()
        }
    }.getOrNull() ?: return null
    if (!target.sameOrigin(current)) return null
    return target.normalizePath()
}

private fun Url.normalizePath(): Url {
    if ("/." !in encodedPath) return this
    val parts = encodedPath.split('/')
    val path = mutableListOf("")
    for (segment in parts.drop(1)) {
        when (segment) {
            "." -> Unit
            ".." -> if (path.size > 1) path.removeAt(path.lastIndex)
            else -> path.add(segment)
        }
    }
    if (parts.last() == "." || parts.last() == "..") path.add("")
    return URLBuilder(this).apply { encodedPathSegments = path }.build()
}

private val loginActions = listOf("page", "mode", "action", "act")

internal fun Url.isLoginPage(configuredPath: String?): Boolean {
    val path = encodedPath.trimEnd('/').lowercase()
    when (path.substringAfterLast('/')) {
        "login", "login.php", "login.html", "account-login.php", "signin", "signin.php" -> return true
    }
    if (path.endsWith("/login/index")) return true
    if (loginActions.any { parameters[it].equals("login", ignoreCase = true) }) return true
    val configured = configuredPath?.trimEnd('/') ?: return false
    return configured.isNotEmpty() && configured != "/index.php" && path.equals(configured, true)
}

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
