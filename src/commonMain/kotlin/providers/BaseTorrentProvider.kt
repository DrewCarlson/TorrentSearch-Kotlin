package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRedirect
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.plugins.pluginOrNull
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.Parameters
import io.ktor.http.Url
import io.ktor.http.contentType
import io.ktor.http.encodeURLQueryComponent
import io.ktor.http.takeFrom
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import ktsoup.KtSoupParser
import torrentsearch.ChallengeRequest
import torrentsearch.ProviderAccess
import torrentsearch.TorrentProvider
import torrentsearch.USER_AGENT
import torrentsearch.internal.findInfoHash
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.parseMailDate
import torrentsearch.internal.parseSize
import torrentsearch.isSessionCookie
import torrentsearch.models.BlockReason
import torrentsearch.models.Category
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import kotlin.concurrent.Volatile
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

// Reviewed against ngosang/trackerslist's trackers_best.txt.
private val publicTrackerQuery = listOf(
    "udp://tracker.opentrackr.org:1337/announce",
    "udp://open.stealth.si:80/announce",
    "udp://tracker.torrent.eu.org:451/announce",
    "udp://open.demonii.com:1337/announce",
    "udp://open.tracker.cl:1337/announce",
    "udp://exodus.desync.com:6969/announce",
    "udp://explodie.org:6969/announce",
).joinToString("&tr=", prefix = "&tr=") { it.encodeURLQueryComponent(encodeFull = true) }

/** Larger than any page of the known sites. */
private const val MAX_PAGE_SIZE = 10 * 1024 * 1024
private const val MAX_REDIRECTS = 3
private const val MAX_ERROR_BODY_LENGTH = 1000

/**
 * The base class for creating new [TorrentProvider]s.
 *
 * @param enabledByDefault If the provider requires authentication credentials, set
 * to false and the user will be required to call [enable] with authentication details.
 * @param config The address, key and other settings of this provider.
 */
public abstract class BaseTorrentProvider(
    enabledByDefault: Boolean = true,
    protected val config: ProviderConfig = ProviderConfig(),
) : TorrentProvider {

    internal open val loginPagePath: String? get() = null
    internal open val pageCharset: LegacyCharset? get() = null
    private val pacer = RequestPacer()
    private val origin by lazy { Url(baseUrl) }

    private val account = MutableStateFlow<ProviderSession?>(
        ProviderSession(
            config.credentials.username,
            config.credentials.password,
            config.cookies.toList(),
            config.userAgent ?: USER_AGENT,
            config.apiKey?.trim()?.ifEmpty { null },
        ),
    )
    private val session get() = checkNotNull(account.value) { "Provider is closed" }

    private fun replaceSession(previous: ProviderSession, next: ProviderSession): Boolean {
        if (!account.compareAndSet(previous, next)) return false
        previous.close()
        return true
    }

    final override fun close() {
        account.getAndUpdate { null }?.close()
    }

    final override val canCacheResults: Boolean
        get() = access == ProviderAccess.PUBLIC && passkey == null && config.challengeSolver == null &&
            config.credentials.csrfToken == null && config.credentials.pin == null &&
            account.value?.run {
                apiKey == null && username == null && password == null && cookies.isEmpty() &&
                    formCookies.isEmpty() && tokens.value == null
            } == true

    protected val username: String? get() = session.username
    protected val password: String? get() = session.password
    protected val passkey: String? = config.credentials.passkey?.trim()?.ifEmpty { null }
    internal val currentSession: ProviderSession get() = session
    internal val userAgent: String get() = session.userAgent
    protected val hasCookies: Boolean get() = session.cookies.any { it.isSessionCookie() }

    /** The key of the user's account. */
    protected val apiKey: String? get() = account.value?.apiKey

    @Volatile
    private var enabled = enabledByDefault
    final override val isEnabled: Boolean get() = enabled && account.value != null

    override fun enable(username: String?, password: String?, cookies: List<String>) {
        val previous = session
        if (username != null || password != null || cookies.isNotEmpty()) {
            val next = ProviderSession(username, password, cookies.toList(), previous.userAgent, previous.apiKey)
            check(replaceSession(previous, next))
        }
        enabled = true
    }

    override fun enable(apiKey: String?) {
        val previous = session
        val key = apiKey?.trim()
        if (!key.isNullOrEmpty() && key != previous.apiKey) {
            val next = ProviderSession(previous.username, previous.password, emptyList(), previous.userAgent, key)
            check(replaceSession(previous, next))
        }
        enabled = true
    }

    override fun disable() {
        enabled = false
    }

    protected fun buildPublicMagnet(infoHash: String, name: String, isPrivate: Boolean? = null): String? {
        if (isPrivate == true || access != ProviderAccess.PUBLIC || protocol != Protocol.TORRENT) return null
        val hash = normalizeInfoHash(infoHash) ?: return null
        return "magnet:?xt=urn:btih:$hash&dn=${name.encodeURLQueryComponent(encodeFull = true)}$publicTrackerQuery"
    }

    @Deprecated(
        "Use buildPublicMagnet and handle a missing link",
        ReplaceWith("buildPublicMagnet(infoHash, name).orEmpty()"),
    )
    protected fun formatMagnet(infoHash: String, name: String): String = buildPublicMagnet(infoHash, name).orEmpty()

    /**
     * The hash as 40 lower case hexadecimal digits, or null when [magnetUrl] has none.
     */
    protected fun infoHashFromMagnetUrl(magnetUrl: String): String? = findInfoHash(magnetUrl)

    @Deprecated("Use infoHashFromMagnetUrl", ReplaceWith("infoHashFromMagnetUrl(magnetUrl)"))
    protected fun hashFromMagnetUrl(magnetUrl: String): String = findInfoHash(magnetUrl).orEmpty()

    protected fun requireQueryContent(query: TorrentQuery): ProviderResult.Error.InvalidQueryError? =
        if (query.content.isNullOrBlank()) missingQuery() else null

    internal fun missingQuery(): ProviderResult.Error.InvalidQueryError =
        ProviderResult.Error.InvalidQueryError(name, "$name requires a query string")

    protected fun requireImdbId(query: TorrentQuery): ProviderResult.Error.InvalidQueryError? =
        if (query.imdbId.isNullOrBlank()) {
            ProviderResult.Error.InvalidQueryError(name, "$name requires an imdbId")
        } else {
            null
        }

    /** Refuses categories that would otherwise return results of all others. */
    protected fun requireCategory(category: Category?): ProviderResult.Error.InvalidQueryError? =
        if (category == null || category == Category.ALL || category in categories) {
            null
        } else {
            ProviderResult.Error.InvalidQueryError(name, "$name has no category $category")
        }

    /** Reads sizes like "1.4 GB" or "1,023.4 MiB", null when it can't be read. */
    protected fun parseFileSizeToBytes(fileSize: String): Long? = parseSize(fileSize)

    protected suspend fun httpGet(httpClient: HttpClient, block: HttpRequestBuilder.() -> Unit): ProviderPage {
        val page = request(httpClient, HttpMethod.Get, block)
        val error = page.error
        if (error !is ProviderResult.Error.Blocked || error.reason != BlockReason.CHALLENGE) return page
        val public = access == ProviderAccess.PUBLIC && apiKey == null && passkey == null &&
            session.tokens.value == null && username == null
        val address = if (public) page.address ?: baseUrl else baseUrl
        return if (solveChallenge(address)) request(httpClient, HttpMethod.Get, block) else page
    }

    internal suspend fun solveChallenge(address: String, requireCookies: Boolean = false): Boolean {
        val solver = config.challengeSolver ?: return false
        val account = session
        return account.challengeLock.withLock {
            if (account !== session) return@withLock requireCookies && hasCookies
            val solution = try {
                solver.solve(ChallengeRequest(name, address, account.userAgent))
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                null
            } ?: return@withLock false
            if (account !== session ||
                (requireCookies && solution.cookies.none { it.isSessionCookie() })
            ) {
                return@withLock false
            }
            val next = ProviderSession(
                account.username,
                account.password,
                account.cookies + solution.cookies,
                solution.userAgent ?: account.userAgent,
                account.apiKey,
            )
            replaceSession(account, next)
        }
    }

    protected suspend fun httpPostForm(
        httpClient: HttpClient,
        fields: Parameters,
        block: HttpRequestBuilder.() -> Unit,
    ): ProviderPage = request(httpClient, HttpMethod.Post, {
        block()
        val charset = pageCharset
        if (charset == null) {
            setBody(FormDataContent(fields))
        } else {
            contentType(ContentType.Application.FormUrlEncoded)
            setBody(charset.form(fields).encodeToByteArray())
        }
    })

    protected suspend fun httpPostJson(
        httpClient: HttpClient,
        json: String,
        block: HttpRequestBuilder.() -> Unit,
    ): ProviderPage = request(httpClient, HttpMethod.Post, {
        block()
        contentType(ContentType.Application.Json)
        setBody(json)
    })

    internal suspend fun authenticatedGet(
        httpClient: HttpClient,
        refresh: suspend () -> AccessToken,
        block: HttpRequestBuilder.() -> Unit,
    ): ProviderPage {
        val tokens = session.tokens
        suspend fun fetch(token: AccessToken) = httpGet(httpClient) {
            block()
            bearerAuth(token.value)
        }
        val token = tokens.get(refresh = refresh)
        val result = fetch(token)
        val rejected = result.error is ProviderResult.Error.LoginRefused ||
            (result.error as? ProviderResult.Error.RequestError)?.httpStatusCode == HttpStatusCode.PreconditionFailed
        return if (rejected) fetch(tokens.get(token, refresh)) else result
    }

    internal suspend fun forumLogin(client: HttpClient, form: LoginForm, fields: Parameters? = null): ProviderPage {
        val forum = checkNotNull(form.forum)
        val method = if (fields == null) HttpMethod.Get else HttpMethod.Post
        return request(client, method, {
            url.takeFrom(forum + if (fields == null) checkNotNull(form.page) else form.submit)
            if (fields != null) {
                headers[HttpHeaders.Referrer] = forum + form.page
                setBody(FormDataContent(fields))
            }
        }, Url(forum))
    }

    private suspend fun request(
        httpClient: HttpClient,
        verb: HttpMethod,
        block: HttpRequestBuilder.() -> Unit,
        loginOrigin: Url? = null,
    ): ProviderPage {
        val session = session
        pacer.await(capabilities.minimumDelay)
        check(session === this.session) { "Session changed while waiting" }
        val scoped = loginOrigin != null || verb == HttpMethod.Post || access != ProviderAccess.PUBLIC ||
            apiKey != null || passkey != null || session.cookies.isNotEmpty() || session.username != null ||
            session.tokens.value != null
        if (httpClient.pluginOrNull(HttpCookies) != null || httpClient.pluginOrNull(HttpRedirect) != null) {
            val error = ProviderResult.Error.InvalidQueryError(
                name,
                "Use a client without HttpCookies and set followRedirects = false",
            )
            return ProviderPage(error)
        }
        return try {
            // Always the real time, also when the caller runs with a virtual one.
            withContext(Dispatchers.Default) {
                withTimeoutOrNull(config.timeout) {
                    val request = HttpRequestBuilder().apply {
                        expectSuccess = false
                        headers[HttpHeaders.UserAgent] = session.userAgent
                        if (loginOrigin == null && session.cookies.isNotEmpty()) {
                            headers[HttpHeaders.Cookie] = session.cookies.joinToString("; ")
                        }
                        block()
                        method = verb
                        if (scoped) {
                            require(url.build().sameOrigin(loginOrigin ?: origin)) {
                                "Request outside provider origin"
                            }
                        }
                    }
                    execute(httpClient, request, session, scoped)
                }
            } ?: ProviderPage(ProviderResult.Error.NetworkError(name, "$name didn't answer within ${config.timeout}"))
        } catch (e: Throwable) {
            // Clients also use CancellationException for closed connections and timeouts.
            currentCoroutineContext().ensureActive()
            if (session !== account.value) {
                return ProviderPage(ProviderResult.Error.LoginRefused(name, "Session changed"))
            }
            // The message of the exception often has the whole address with the key.
            val message = "Couldn't connect to $name: ${hideSecrets(e.message ?: e.toString())}"
            ProviderPage(ProviderResult.Error.NetworkError(name, message, e.takeUnless { scoped }))
        }
    }

    private suspend fun execute(
        client: HttpClient,
        request: HttpRequestBuilder,
        session: ProviderSession,
        scoped: Boolean,
    ): ProviderPage {
        var redirects = 0
        while (true) {
            if (redirects > 0) {
                pacer.await(capabilities.minimumDelay)
                if (scoped) request.headers.remove(HttpHeaders.Cookie)
            }
            val sent = if (scoped) session.prepare(request) else emptyList()
            check(session === account.value) { "Session changed before sending" }
            val page = client.prepareRequest(request).execute { response ->
                val target = response.redirectTarget()
                val result = when {
                    target == null -> readPage(response, signedIn = sent.isNotEmpty())

                    target.isLoginPage(loginPagePath) ->
                        ProviderPage(ProviderResult.Error.LoginRefused(name, "$name requires a new login"))

                    request.method != HttpMethod.Get -> readPage(response, localRedirect = true)

                    redirects == MAX_REDIRECTS || target == response.request.url -> readPage(response)

                    else -> {
                        request.url.takeFrom(target)
                        null
                    }
                }
                if (result?.error is ProviderResult.Error.LoginRefused) {
                    session.invalidateLogin(sent)
                } else if (scoped) {
                    session.receive(response, sent)
                }
                result
            }
            if (page != null) return page
            redirects++
        }
    }

    private fun String.hasLoginForm(): Boolean {
        if (!contains("password", true) && !contains("takelogin", true)) return false
        return KtSoupParser.parse(this).use {
            it.querySelector("input[type=password], form[action*=takelogin]") != null
        }
    }

    private suspend fun readPage(
        response: HttpResponse,
        localRedirect: Boolean = false,
        signedIn: Boolean = false,
    ): ProviderPage {
        val body = readBody(response)
            ?: return ProviderPage(ProviderResult.Error.UnexpectedPage(name, "The answer of $name is too large"))
        val error = findError(response.status, response.headers, body)
        if (error != null) return ProviderPage(error, response.request.url.toString(), localRedirect)
        if (signedIn && body.hasLoginForm()) {
            return ProviderPage(ProviderResult.Error.LoginRefused(name, "$name requires a new login"))
        }
        return ProviderPage(body)
    }

    private suspend fun readBody(response: HttpResponse): String? {
        val source = response.bodyAsChannel().readBuffer(MAX_PAGE_SIZE + 1L)
        val bytes = source.readByteArray()
        if (bytes.size > MAX_PAGE_SIZE) return null
        val type = response.headers[HttpHeaders.ContentType]
        val charset = type?.let { ContentType.parse(it).parameter("charset") }
        return decodePage(bytes, charset ?: pageCharset?.label)
    }

    private fun findError(status: HttpStatusCode, headers: Headers, body: String): ProviderResult.Error? {
        val retryAfter = findRetryAfter(headers)
        return when {
            isChallenge(status, headers, body) -> ProviderResult.Error.Blocked(
                name,
                BlockReason.CHALLENGE,
                status,
                "$name checks the browser before it answers",
                retryAfter,
            )

            status == HttpStatusCode.OK -> null

            status == HttpStatusCode.TooManyRequests ->
                ProviderResult.Error.RateLimited(name, "$name got too many requests", retryAfter)

            status == HttpStatusCode.Unauthorized ->
                ProviderResult.Error.LoginRefused(name, "$name refused the login")

            status == HttpStatusCode.Forbidden -> ProviderResult.Error.Blocked(
                name,
                BlockReason.FORBIDDEN,
                status,
                "$name refused the request",
                retryAfter,
            )

            status.value == 451 -> ProviderResult.Error.Blocked(
                name,
                BlockReason.LEGAL,
                status,
                "$name isn't available for legal reasons",
                retryAfter,
            )

            else -> ProviderResult.Error.RequestError(
                providerName = name,
                httpStatusCode = status,
                body = hideSecrets(body).take(MAX_ERROR_BODY_LENGTH),
                message = "$name answered with status ${status.value}",
                retryAfter = retryAfter,
            )
        }
    }

    private fun findRetryAfter(headers: Headers): Duration? {
        val value = headers[HttpHeaders.RetryAfter]?.trim() ?: return null
        val duration = value.toLongOrNull()?.seconds ?: parseMailDate(value)?.let { it - Clock.System.now() }
        return duration?.coerceAtLeast(Duration.ZERO)
    }

    /** Hides the key of the account in messages. */
    protected fun hideSecrets(text: String): String {
        var message = session.redact(text, apiKey, passkey, session.tokens.value)
        config.trackerThanksComment?.takeIf { it.isNotBlank() }?.let {
            message = message.replace(it, "***").replace(it.encodeURLQueryComponent(), "***")
        }
        config.credentials.csrfToken?.takeIf { it.isNotBlank() }?.let { message = message.replace(it, "***") }
        config.credentials.pin?.takeIf { it.isNotBlank() }?.let { message = message.replace(it, "***") }
        pageCharset?.let { charset ->
            for (secret in listOfNotNull(username, password)) {
                if (secret.isNotEmpty()) message = message.replace(charset.encode(secret), "***")
            }
        }
        return message
    }
}

private const val CF_MITIGATED = "cf-mitigated"
private val CHALLENGE_TITLE = Regex(
    """<title>\s*(just a moment|attention required|ddos-guard|checking your browser)""",
    RegexOption.IGNORE_CASE,
)
private val CHALLENGE_PARTS =
    listOf("challenges.cloudflare.com", "/cdn-cgi/challenge-platform", "ddos-guard", "cf-chl-")

private fun isChallenge(status: HttpStatusCode, headers: Headers, body: String): Boolean {
    if (headers[CF_MITIGATED].equals("challenge", ignoreCase = true)) return true
    if (CHALLENGE_TITLE.containsMatchIn(body)) return true
    // Normal pages of protected sites contain these as well.
    return (status == HttpStatusCode.Forbidden || status == HttpStatusCode.ServiceUnavailable) &&
        CHALLENGE_PARTS.any { it in body }
}
