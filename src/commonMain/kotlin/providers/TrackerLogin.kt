package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.cookies
import io.ktor.http.*
import kotlinx.coroutines.sync.withLock
import ktsoup.KtSoupParser
import torrentsearch.models.ProviderResult

internal class LoginForm(
    val page: String? = "/login.php",
    val submit: String = "/takelogin.php",
    val user: String = "username",
    val password: String = "password",
    val fields: Map<String, String> = emptyMap(),
    val selector: String = "form[action*='takelogin.php']",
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
    if (account.cookies.any { it.substringAfter('=', "").isNotBlank() }) return null
    val username = account.username
    val password = account.password
    fun refused() = ProviderResult.Error.LoginRefused(name, "Sign in to $name or supply session cookies")
    if (form == null || username.isNullOrBlank() || password.isNullOrEmpty()) return refused()
    return account.loginLock.withLock {
        if (account.formCookies.isNotEmpty()) return@withLock null
        val fields = form.fields.toMutableMap()
        if (form.page != null) {
            val (html, error) = loginPage(client, form.page)
            if (html == null) return@withLock error
            val found = KtSoupParser.parse(html).use { doc ->
                val element = doc.querySelector(form.selector) ?: return@use false
                val challenge = element.querySelector(
                    "img[alt=CAPTCHA], input[name=imagestring], input[name=two_step_code][required]",
                )
                if (challenge != null) return@use false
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
        fields[form.user] = username
        fields[form.password] = password
        if (account !== currentSession) return@withLock refused()
        val (body, error) = submitLogin(client, form, parameters {
            fields.forEach { (key, value) -> append(key, value) }
        })
        val redirected = error is ProviderResult.Error.RequestError && error.httpStatusCode?.value in listOf(302, 303)
        if (error != null && !redirected) return@withLock error
        if (body != null && ("-ERROR-" in body || body.contains("bad credentials", true))) return@withLock refused()
        val cookies = account.scopedClient(client).cookies(Url("$baseUrl/"))
        if (cookies.isEmpty()) return@withLock refused()
        account.formCookies = cookies.map { it.name + "=" + it.value }
        null
    }
}
