package torrentsearch.providers

import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.internal.failed
import torrentsearch.internal.int
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.obj
import torrentsearch.internal.parseJson
import torrentsearch.internal.parseSize
import torrentsearch.internal.releases
import torrentsearch.internal.text
import torrentsearch.models.Category
import torrentsearch.models.CredentialField
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.PASSKEY
import torrentsearch.models.TorrentDescription

internal class MemberAuth(
    val required: Set<CredentialField> = cookieFields,
    val header: String? = null,
    val userHeader: String? = null,
    val basic: Boolean = false,
    val bearer: Boolean = false,
    val downloadHeader: Boolean = false,
    val downloadReferer: String? = null,
    val hashOnly: Boolean = false,
    val visitorPage: String? = null,
    val website: String? = null,
) {
    fun value(key: String): String = if (bearer) "Bearer $key" else key
}

internal val apiAccount = MemberAuth(setOf(API_KEY))
internal val bearerAccount = MemberAuth(setOf(API_KEY), HttpHeaders.Authorization, bearer = true)
internal val passkeyAccount = MemberAuth(setOf(PASSKEY))
internal val cookieAccount = MemberAuth()
internal val visitorAccount = MemberAuth(hashOnly = true, visitorPage = "/addon.php?r=document/view&page=visitor-test")
internal val passwordLogin = LoginForm(null)

internal fun memberSearch(
    path: String = "/browse.php",
    query: String = "search",
    category: String? = null,
    fields: Map<String, String> = emptyMap(),
    charset: LegacyCharset? = null,
    referer: String? = null,
    post: Boolean = false,
    imdb: Boolean = false,
    imdbFields: Map<String, String> = emptyMap(),
    imdbKey: String? = null,
    imdbFormat: ImdbFormat = ImdbFormat.FULL,
    page: String? = null,
    zeroBased: Boolean = false,
    cookie: String? = null,
) = Endpoint(
    path, query, category, page, fixedPageSize = page != null, charset = charset, referer = referer,
    post = post, imdbKey = if (imdb) imdbKey ?: query else null, cookie = cookie,
) { request ->
    if (request.imdb) {
        append(imdbKey ?: query, imdbFormat.encode(request.text))
    } else {
        append(query, request.text)
    }
    if (category != null) categories(category, request.category)
    fields.forEach { (key, value) -> append(key, value) }
    if (request.imdb) {
        imdbFields.forEach { (key, value) ->
            if (value.isEmpty()) remove(key) else set(key, value)
        }
    }
    if (page != null) append(page, (if (zeroBased) request.page - 1 else request.page).toString())
}

internal class JsonListing(
    private val rows: String,
    private val title: String = "name",
    private val info: String = "details_url",
    private val file: String = "download_url",
    private val size: String = "size",
    private val date: String = "added",
    private val seeds: String = "seeders",
    private val leechers: String = "leechers",
    private val grabs: String = "times_completed",
    private val hash: String = "info_hash",
    private val category: String = "category",
    private val free: String? = null,
    private val factor: String? = null,
    private val discount: ((JsonObject) -> Double?)? = null,
    private val magnet: String? = null,
    private val links: (Lookup.(JsonObject, String) -> Pair<String?, String?>)? = null,
) : Results {
    override fun DiscoveryProvider.parse(body: String, request: Lookup): List<TorrentDescription>? {
        val root = parseJson(body) ?: return null
        if (root is JsonObject && root.failed()) return null
        val array = if (rows.isEmpty()) root as? JsonArray else (root as? JsonObject)?.get(rows) as? JsonArray
        if (array == null) return null
        request.sourceCount = array.size
        return array.releases { row ->
            val id = row.text("id") ?: row.text("fid")
            val urls = links?.invoke(request, row, id?.encodeURLPathPart().orEmpty())
            val details = urls?.first ?: row.text(info)
            val download = urls?.second ?: row.text(file)
            if (links != null && id == null) return@releases null
            release(row.text(title), details, download, magnet?.let(row::text), row.text(hash)) {
                this.id = id
                this.size = row.long(this@JsonListing.size) ?: row.text(this@JsonListing.size)?.let(::parseSize)
                this.seeds = row.int(this@JsonListing.seeds)
                this.leechers = row.int(this@JsonListing.leechers)
                this.grabs = row.int(this@JsonListing.grabs)
                publishedAt = listingTime(row.text(date), "Z")
                fileCount = row.int("files")
                imdbId = normalizeImdbId(row.text("imdb_id") ?: row.text("imdb") ?: row.text("imdbID"))
                providerCategory = row.text(this@JsonListing.category) ?: row.obj(this@JsonListing.category)?.text("id")
                downloadFactor = discount?.invoke(row) ?: factor?.let { row.text(it)?.toDoubleOrNull() }
                    ?: free?.let {
                        row.text(it)?.let { value -> value == "1" || value.equals("true", true) }
                    }?.let { if (it) 0.0 else 1.0 }
            }
        }
    }
}

internal fun member(
    name: String,
    display: String,
    addresses: List<String>,
    endpoint: Endpoint,
    results: Results,
    downloads: Set<DownloadType> = setOf(DownloadType.TORRENT_FILE),
    categories: Map<Category, String> = emptyMap(),
    language: String = "en-US",
    access: ProviderAccess = ProviderAccess.PRIVATE,
    aliases: Set<String> = emptySet(),
    legacyHosts: Set<String> = emptySet(),
    detail: Detail? = null,
    login: LoginForm? = null,
    pageSize: Int = 100,
    auth: MemberAuth = cookieAccount,
    ratio: Double? = null,
    seedMinutes: Int? = null,
    serviceId: String = name.lowercase(),
    contentCategories: Set<Category> = categories.keys,
) = discovery(
    name, display, addresses, endpoint, results, downloads, categories, language, access, aliases,
    legacyHosts, detail, login, pageSize, auth = auth, ratio = ratio, seedMinutes = seedMinutes,
    serviceId = serviceId,
    contentCategories = contentCategories,
)
