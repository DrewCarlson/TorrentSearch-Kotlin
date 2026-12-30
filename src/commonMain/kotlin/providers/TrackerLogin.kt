package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.http.Url
import io.ktor.http.parameters
import kotlinx.coroutines.sync.withLock
import ktsoup.KtSoupParser
import torrentsearch.isSessionCookie
import torrentsearch.models.ProviderResult

internal class LoginForm(
    val page: String? = "/login.php",
    val submit: String = "/takelogin.php",
    val user: String = "username",
    val password: String = "password",
    val fields: Map<String, String> = emptyMap(),
    val selector: String = "form[action*='takelogin.php']",
    val initialCookie: String? = null,
    val useAction: Boolean = false,
    val pinField: String? = null,
    val forum: String? = null,
    val twoStep: Boolean = false,
    val securityToken: Boolean = false,
)

internal val gazelleLogin = LoginForm(null, "/login.php", fields = mapOf("keeplogged" to "1"))

internal fun luminanceLogin(screen: String) = LoginForm(
    "/login",
    "/login",
    fields = mapOf("keeploggedin" to "1", "iplocked" to "0", "cinfo" to screen),
    selector = "form",
)

internal fun tsueLogin(selector: String) = LoginForm(
    "/?p=home&pid=1",
    "/ajax/login.php",
    "loginbox_membername",
    "loginbox_password",
    mapOf("action" to "login", "loginbox_remember" to "1"),
    selector,
    securityToken = true,
)

private val scriptKey = Regex("""stKey\s*:\s*["']([^"']+)["']""")

internal suspend fun TrackerProvider.ensureLogin(client: HttpClient, form: LoginForm?): ProviderResult.Error? {
    val account = currentSession
    if (account.cookies.any { it.isSessionCookie() }) return null
    val username = account.username
    val password = account.password
    fun refused() = ProviderResult.Error.LoginRefused(name, "Sign in to $name or supply session cookies")
    if (form == null || username.isNullOrBlank() || password.isNullOrEmpty()) return refused()
    if (form.forum != null && baseUrl != knownBaseUrls.first()) return refused()
    return account.loginLock.withLock {
        if (account.formCookies.isNotEmpty()) return@withLock null
        val submission = LoginSubmission(form, baseUrl)
        if (form.pinField != null) {
            submission.fields[form.pinField] = loginPin?.takeIf(String::isNotBlank) ?: return@withLock refused()
        }
        if (form.page != null) {
            val reply = if (form.forum != null) forumLogin(client, form) else loginPage(client, form.page)
            val html = reply.bodyOrElse { return@withLock it }
            if (!submission.read(html, form.page, loginPin)) return@withLock refused()
        }
        if (form.twoStep) submission.fields["two_step_code"] = loginPin.orEmpty()
        submission.fields[submission.user] = username
        submission.fields[submission.password] = password
        if (account !== currentSession) return@withLock refused()
        val data = parameters { submission.fields.forEach { append(it.key, it.value) } }
        val reply = if (form.forum != null) {
            forumLogin(client, form, data)
        } else {
            submitLogin(client, form, data, submission.target)
        }
        val error = reply.error
        val body = reply.body
        val redirected = reply.localRedirect && error is ProviderResult.Error.RequestError &&
            error.httpStatusCode?.value in 302..303
        if (error != null && !redirected) return@withLock error
        if (body != null && ("-ERROR-" in body || body.contains("bad credentials", true))) return@withLock refused()
        val cookies = account.cookiesFor(Url(baseUrl + searchPath))
        if (cookies.isEmpty()) return@withLock refused()
        account.formCookies = cookies
        null
    }
}

private class LoginSubmission(private val form: LoginForm, private val baseUrl: String) {
    val fields = form.fields.toMutableMap()
    var target = baseUrl + form.submit
        private set
    var user = form.user
        private set
    var password = form.password
        private set

    fun read(html: String, page: String, pin: String?): Boolean = KtSoupParser.parse(html).use { doc ->
        val element = doc.querySelector(form.selector) ?: return@use false
        val challenge = "img[alt=CAPTCHA], img.captcha, img[src*='captcha'], input[name=imagestring]"
        if (element.querySelector(challenge) != null) return@use false
        if ((!form.twoStep || pin.isNullOrBlank()) &&
            element.querySelector("input[name=two_step_code][required]") != null
        ) {
            return@use false
        }
        if (form.useAction) {
            val action = element.attr("action")?.trim().orEmpty()
            if (action.isNotEmpty()) target = resolveAction(page, action) ?: return@use false
            if (form.user.startsWith("input[")) {
                user = element.querySelector(form.user)?.attr("name") ?: return@use false
                password = element.querySelector(form.password)?.attr("name") ?: return@use false
            }
        }
        for (input in element.querySelectorAll("input[type=hidden][name]")) {
            val key = input.attr("name") ?: continue
            fields[key] = input.attr("value").orEmpty()
        }
        if (form.securityToken) fields["securitytoken"] = scriptKey.find(html)?.groupValues?.get(1) ?: return@use false
        true
    }

    private fun resolveAction(page: String, action: String): String? {
        val path = page.substringBefore('?')
        val location = when {
            action.startsWith("//") || '\\' in action -> return null
            action.startsWith('/') -> baseUrl + action
            action.startsWith('?') -> baseUrl + path + action
            ':' in action.substringBefore('/') -> action
            else -> baseUrl + path.substringBeforeLast('/') + "/" + action.removePrefix("./")
        }
        val url = runCatching { Url(location) }.getOrNull() ?: return null
        return url.takeIf { it.sameOrigin(Url(baseUrl)) }?.toString()
    }
}
