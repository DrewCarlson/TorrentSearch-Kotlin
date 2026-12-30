package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.ProviderDefinition
import torrentsearch.internal.failed
import torrentsearch.internal.int
import torrentsearch.internal.long
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.obj
import torrentsearch.internal.parseJson
import torrentsearch.internal.text
import torrentsearch.internal.trackerTime
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.ReleaseReference
import torrentsearch.models.ReleaseRestorer
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery

internal class NexusJsonProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    private val client: HttpClient,
) : TrackerProvider(definition, enabled, config, options, categories),
    ReleaseRestorer {
    override fun restore(reference: ReleaseReference): TorrentDescription? {
        val id = reference.id?.toLongOrNull()?.takeIf { it > 0 } ?: return null
        return TorrentDescription(name, reference.title) {
            this.id = id.toString()
            isPrivate = true
        }
    }

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        val key = apiKey ?: return login()
        val limit = pageSize(query.limit)
        val body = httpGet(client) {
            url.takeFrom(baseUrl + searchPath)
            headers[HttpHeaders.Accept] = "application/json"
            bearerAuth(key)
            parameter("filter[title]", text)
            url.parameters.categories("filter[category][in][]", ids, CategoryEncoding.REPEATED)
            parameter("sorts", "-id")
            parameter("per_page", limit)
            parameter("page", query.page)
        }.bodyOrElse { return it }
        val root = parseJson(body) as? JsonObject
            ?: return if ("login.php?returnto" in body || body.trim() == "Unauthenticated") login() else unexpected()
        if (root.int("code") == 401 || root.text("message")?.contains("unauthenticated", true) == true) return login()
        if (root.failed()) return unexpected()
        val page = root.obj("data") ?: return unexpected()
        val rows = page["data"] as? JsonArray ?: return unexpected()
        return rows.releasePage(name, query.page, limit, page, requiresResolution = true) {
            it.description(query.category)
        } ?: unexpected()
    }

    private fun JsonObject.description(requested: Category?): TorrentDescription? {
        val id = long("id")?.takeIf { it > 0 } ?: return null
        val promotion = obj("promotion_info")
        return TorrentDescription(
            provider = name,
            title = text("name") ?: return null,
            id = id.toString(),
            isPrivate = true,
            infoUrl = "$baseUrl/details.php?id=$id&hit=1",
            category = categoryFor(int("category"), requested),
            providerCategory = text("category"),
            size = long("size"),
            seeds = int("seeders"),
            leechers = int("leechers"),
            grabs = int("times_completed"),
            fileCount = int("numfiles"),
            hash = text("hash")?.let(::normalizeInfoHash),
            publishedAt = trackerTime(text("added"), "+08:00"),
            minimumRatio = options.minimumRatio,
            minimumSeedMinutes = options.seedMinutes,
            downloadFactor = promotion?.text("down_multiplier")?.toDoubleOrNull(),
            uploadFactor = promotion?.text("up_multiplier")?.toDoubleOrNull(),
        )
    }

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult =
        resolveDownloads(torrents) { item ->
            val key = passkey ?: return@resolveDownloads null to login()
            val id = item.id?.toLongOrNull()?.takeIf { it > 0 } ?: return@resolveDownloads null to unexpected()
            val url = URLBuilder("$baseUrl/download.php").apply {
                parameters.append("id", id.toString())
                parameters.append("passkey", key)
            }
            item.toBuilder().apply { torrentUrl = url.buildString() }.build() to null
        }
}
