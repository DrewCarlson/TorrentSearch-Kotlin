package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal class ProviderSession(
    val username: String?,
    val password: String?,
    val cookies: List<String>,
    val userAgent: String,
) {
    val loginLock = Mutex()
    @Volatile var formCookies: List<String> = emptyList()
    val tokens = TokenSession()
    private val client = MutableStateFlow<HttpClient?>(null)

    fun scopedClient(parent: HttpClient): HttpClient {
        client.value?.let { return it }
        val scoped = parent.config {
            followRedirects = false
            installOrReplace(HttpCookies) { }
        }
        if (client.compareAndSet(null, scoped)) {
            val handle = parent.coroutineContext.job.invokeOnCompletion { scoped.close() }
            scoped.coroutineContext.job.invokeOnCompletion { handle.dispose() }
            return scoped
        }
        scoped.close()
        return checkNotNull(client.value)
    }

    fun close() {
        client.value?.close()
    }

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
        for (cookie in cookies + formCookies) hide(cookie.substringAfter('='))
        return result
    }
}

internal fun Url.sameOrigin(other: Url): Boolean =
    protocol == other.protocol && host.equals(other.host, true) && port == other.port && user == null && password == null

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

    suspend fun get(rejected: AccessToken? = null, refresh: suspend () -> AccessToken): AccessToken =
        mutex.withLock {
            val token = current.value
            if (token != null && token !== rejected && !token.expired) token
            else refresh().also { current.value = it }
        }
}

internal fun decodePage(bytes: ByteArray, charset: String?): String = when (charset?.lowercase()) {
    "iso-8859-1", "latin1" -> buildString(bytes.size) {
        for (byte in bytes) append((byte.toInt() and 255).toChar())
    }
    else -> LegacyCharset.find(charset)?.decode(bytes) ?: bytes.decodeToString()
}
