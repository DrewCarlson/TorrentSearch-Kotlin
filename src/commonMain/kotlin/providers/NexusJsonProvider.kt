package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.http.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import torrentsearch.ProviderDefinition
import torrentsearch.internal.*
import torrentsearch.models.*

internal class NexusJsonProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    private val client: HttpClient,
) : TrackerProvider(definition, enabled, config, options, categories) {
    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        val key = apiKey ?: return login()
        val limit = pageSize(query.limit)
        val (body, error) = httpGet(client) {
            url.takeFrom(baseUrl + searchPath)
            headers[HttpHeaders.Accept] = "application/json"
            bearerAuth(key)
            parameter("filter[title]", text)
            for (id in ids) parameter("filter[category][in][]", id)
            parameter("sorts", "-id")
            parameter("per_page", limit)
            parameter("page", query.page)
        }
        if (body == null) return error!!
        val root = parseJson(body) as? JsonObject
            ?: return if ("login.php?returnto" in body || body.trim() == "Unauthenticated") login() else unexpected()
        if (root.int("code") == 401 || root.text("message")?.contains("unauthenticated", true) == true) return login()
        val page = root.obj("data") ?: return unexpected()
        val rows = page["data"] as? JsonArray ?: return unexpected()
        val results = rows.mapNotNull { (it as? JsonObject)?.description(query.category) }
        if (rows.isNotEmpty() && results.isEmpty()) return unexpected()
        val more = page.int("last_page")?.let { query.page < it }
            ?: if ("next_page_url" in page) page.text("next_page_url") != null else rows.size >= limit
        return ProviderResult.Success(
            name, results, page = query.page, pageSize = page.int("per_page") ?: limit,
            totalTorrents = page.int("total") ?: results.size, requiresResolution = true,
            hasMoreResults = rows.isNotEmpty() && more,
        )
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

    override suspend fun resolve(torrents: List<TorrentDescription>): ResolveResult = resolveDownloads(torrents) { item ->
        val key = passkey ?: return@resolveDownloads null to login()
        val id = item.id?.toLongOrNull()?.takeIf { it > 0 } ?: return@resolveDownloads null to unexpected()
        val url = URLBuilder("$baseUrl/download.php").apply {
            parameters.append("id", id.toString())
            parameters.append("passkey", key)
        }
        item.toBuilder().apply { torrentUrl = url.buildString() }.build() to null
    }
}
