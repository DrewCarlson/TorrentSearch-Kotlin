package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.cookies
import io.ktor.http.*
import kotlinx.coroutines.sync.withLock
import torrentsearch.internal.parseHtml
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
    "/login", "/login", fields = mapOf("keeploggedin" to "1", "iplocked" to "0", "cinfo" to screen),
    selector = "form",
)

internal fun tsueLogin(selector: String) = LoginForm(
    "/?p=home&pid=1", "/ajax/login.php", "loginbox_membername", "loginbox_password",
    mapOf("action" to "login", "loginbox_remember" to "1"), selector, securityToken = true,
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
        val fields = form.fields.toMutableMap()
        var target = baseUrl + form.submit
        var userField = form.user
        var passwordField = form.password
        if (form.pinField != null) {
            fields[form.pinField] = loginPin?.takeIf { it.isNotBlank() } ?: return@withLock refused()
        }
        if (form.page != null) {
            val (html, error) = if (form.forum != null) forumLogin(client, form) else loginPage(client, form.page)
            if (html == null) return@withLock error
            val found = parseHtml(html).use { doc ->
                val element = doc.querySelector(form.selector) ?: return@use false
                if (form.useAction) {
                    val action = element.attr("action")?.trim().orEmpty()
                    if (action.isNotEmpty()) {
                        val location = when {
                            action.startsWith("//") || '\\' in action -> return@use false
                            action.startsWith('/') -> baseUrl + action
                            action.startsWith('?') -> baseUrl + form.page.substringBefore('?') + action
                            ':' in action.substringBefore('/') -> action
                            else -> baseUrl + form.page.substringBefore('?').substringBeforeLast('/') + "/" + action.removePrefix("./")
                        }
                        val url = runCatching { Url(location) }.getOrNull() ?: return@use false
                        if (!url.sameOrigin(Url(baseUrl))) return@use false
                        target = url.toString()
                    }
                    if (userField.startsWith("input[")) {
                        userField = element.querySelector(form.user)?.attr("name") ?: return@use false
                        passwordField = element.querySelector(form.password)?.attr("name") ?: return@use false
                    }
                }
                val challenge = element.querySelector(
                    "img[alt=CAPTCHA], img.captcha, img[src*='captcha'], input[name=imagestring]",
                )
                if (challenge != null) return@use false
                if (element.querySelector("input[name=two_step_code][required]") != null &&
                    (!form.twoStep || loginPin.isNullOrBlank())) return@use false
                for (input in element.querySelectorAll("input[type=hidden][name]")) {
                    val key = input.attr("name") ?: continue
                    fields[key] = input.attr("value").orEmpty()
                }
                true
            }
            if (!found) return@withLock refused()
            if (form.securityToken) {
                fields["securitytoken"] = scriptKey.find(html)?.groupValues?.get(1) ?: return@withLock refused()
            }
        }
        if (form.twoStep) fields["two_step_code"] = loginPin.orEmpty()
        fields[userField] = username
        fields[passwordField] = password
        if (account !== currentSession) return@withLock refused()
        val data = parameters { fields.forEach { (key, value) -> append(key, value) } }
        val (body, error) = if (form.forum != null) forumLogin(client, form, data)
            else submitLogin(client, form, data, target)
        val redirected = error is ProviderResult.Error.RequestError && error.httpStatusCode?.value in listOf(302, 303)
        if (error != null && !redirected) return@withLock error
        if (body != null && ("-ERROR-" in body || body.contains("bad credentials", true))) return@withLock refused()
        val cookies = account.scopedClient(client).cookies(Url(baseUrl + searchPath))
        if (cookies.isEmpty()) return@withLock refused()
        account.formCookies = cookies.map { it.name + "=" + it.value }
        null
    }
}
