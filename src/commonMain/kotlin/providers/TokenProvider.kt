package torrentsearch.providers

import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.parameter
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.parameters
import io.ktor.http.takeFrom
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import torrentsearch.ProviderDefinition
import torrentsearch.internal.failed
import torrentsearch.internal.int
import torrentsearch.internal.localLink
import torrentsearch.internal.long
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.normalizeInfoHash
import torrentsearch.internal.obj
import torrentsearch.internal.parseJson
import torrentsearch.internal.text
import torrentsearch.internal.trackerTime
import torrentsearch.models.Category
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.math.ln
import kotlin.time.Duration.Companion.seconds

internal class TokenProvider(
    definition: ProviderDefinition,
    enabled: Boolean,
    config: ProviderConfig,
    options: TrackerOptions,
    categories: Map<Category, List<Int>>,
    private val client: HttpClient,
    private val api: ApiOptions,
) : TrackerProvider(definition, enabled, config, options, categories) {
    private val speed = api.format == ApiFormat.SPEED_APP
    private val origin = Url(baseUrl)
    private class AuthFailure(val error: ProviderResult.Error) : Exception()

    private suspend fun signIn(): AccessToken {
        val user = username?.takeIf { it.isNotBlank() } ?: throw AuthFailure(login())
        val secret = password?.takeIf { it.isNotEmpty() } ?: throw AuthFailure(login())
        val reply = if (speed) {
            val payload = buildJsonObject {
                put("username", user)
                put("password", secret)
            }
            httpPostJson(client, payload.toString()) { url.takeFrom("$baseUrl/api/login") }
        } else {
            val pid = passkey ?: throw AuthFailure(login())
            httpPostForm(
                client,
                parameters {
                    append("username", user)
                    append("password", secret)
                    append("pid", pid)
                },
            ) {
                url.takeFrom("$baseUrl/api/v1/jackett/auth")
                headers[HttpHeaders.Accept] = "application/json"
            }
        }
        val body = reply.bodyOrElse { throw AuthFailure(it) }
        val response = parseJson(body) as? JsonObject ?: throw AuthFailure(unexpected())
        val token = response.text("token") ?: throw AuthFailure(login())
        return AccessToken(token, (response.int("expires_in")?.coerceAtLeast(1) ?: 3600).seconds)
    }

    override fun downloadRequest(torrent: TorrentDescription): DownloadRequest? {
        if (torrent.provider != name) return null
        val url = origin.localLink(torrent.torrentUrl) ?: return null
        if (speed && url.encodedPath != Url("$baseUrl/api/torrent/" + torrent.id + "/download").encodedPath) return null
        val key = apiKey ?: currentSession.tokens.value ?: return null
        return DownloadRequest(url.toString(), mapOf(HttpHeaders.Authorization to "Bearer $key"))
    }

    override suspend fun fetch(query: TorrentQuery, text: String, area: Int, ids: List<Int>): ProviderResult {
        val limit = pageSize(query.limit)
        val request: HttpRequestBuilder.() -> Unit = {
            url.takeFrom(baseUrl + searchPath)
            headers[HttpHeaders.Accept] = "application/json"
            parameter("page", query.page)
            val imdb = normalizeImdbId(query.imdbId)
            if (speed) {
                parameter("itemsPerPage", limit)
                parameter("sort", "torrent.createdAt")
                parameter("direction", "desc")
                url.parameters.categories("categories[]", ids, CategoryEncoding.REPEATED)
                if (imdb != null) {
                    parameter("imdbId", imdb)
                } else if (text.isNotEmpty()) {
                    parameter("search", if (query.season == null) text else query.content)
                }
                query.season?.let { parameter("season", it) }
                query.episode?.let { parameter("episode", it) }
            } else {
                parameter("limit", limit)
                if (api.anime) {
                    ids.forEach { parameter("format[]", animeFormats[it]) }
                } else {
                    parameter("in", 1)
                    parameter("type", ids.singleOrNull() ?: 0)
                }
                when {
                    imdb != null -> parameter("imdb", imdb)
                    (query.tvdbId ?: 0) > 0 -> parameter("tvdb", query.tvdbId)
                    (query.tmdbId ?: 0) > 0 -> parameter("tmdb", query.tmdbId)
                    text.isNotEmpty() -> parameter("search", text)
                }
                if ((imdb != null || query.tvdbId != null) && query.season != null) {
                    parameter("search", query.episodeText())
                }
            }
        }
        val key = apiKey
        val reply = try {
            if (key == null) {
                authenticatedGet(client, ::signIn, request)
            } else {
                httpGet(client) {
                    request()
                    bearerAuth(key)
                }
            }
        } catch (failure: AuthFailure) {
            return failure.error
        }
        val body = reply.bodyOrElse { return it }
        val root = parseJson(body)
        val page = root as? JsonObject
        if (page?.failed() == true) return unexpected()
        val rows = (if (speed) root else page?.get("data")) as? JsonArray ?: return unexpected()
        return rows.releasePage(name, query.page, limit, page) {
            it.description(query.category)
        } ?: unexpected()
    }

    private fun JsonObject.description(requested: Category?): TorrentDescription? {
        val details = origin.localLink(text("url"))
        val id = long("id")?.takeIf { it > 0 }?.toString()
        val movie = obj("movie_tv")
        val size = long(if (speed) "size" else "file_size")
        val title = if (speed) text("name") else text("file_name")
        val category = obj("category")
        val categoryId = when {
            speed -> category?.int("id")

            api.anime -> animeFormats.indexOf(text("format")).takeIf { it >= 0 }

            else -> category?.keys?.firstNotNullOfOrNull { it.toIntOrNull() } ?: when (text("type")?.lowercase()) {
                "movie", "movies" -> 1
                "tv", "tv-show", "tv show", "tv shows" -> 2
                else -> null
            }
        }
        val file = if (speed) {
            "$baseUrl/api/torrent/" + (id ?: return null) + "/download"
        } else {
            origin.localLink(text("download"))?.toString() ?: return null
        }
        return TorrentDescription(
            provider = name,
            title = (if (api.anime) text("release_title") else null) ?: title ?: return null,
            id = id ?: details?.toString(),
            infoUrl = details?.toString(),
            torrentUrl = file,
            isPrivate = true,
            hash = text("info_hash")?.let(::normalizeInfoHash),
            size = size,
            fileCount = int("file_count"),
            category = categoryFor(categoryId, requested),
            providerCategory = if (api.anime) text("format") else categoryId?.toString() ?: text("type"),
            seeds = int(if (speed) "seeders" else "seed"),
            leechers = int(if (speed) "leechers" else "leech"),
            grabs = int(if (speed) "times_completed" else "completed"),
            imdbId = normalizeImdbId(text("imdb_id") ?: movie?.text("imdb")),
            themoviedbId = movie?.int("tmdb"),
            tvdbId = movie?.int("tvdb"),
            publishedAt = trackerTime(text(if (speed) "created_at" else "created_at_iso"), "Z"),
            downloadFactor = text(if (speed) "download_volume_factor" else "download_multiply")?.toDoubleOrNull(),
            uploadFactor = text(if (speed) "upload_volume_factor" else "upload_multiply")?.toDoubleOrNull(),
            minimumRatio = 1.0,
            minimumSeedMinutes = if (speed) options.seedMinutes else seedMinutes(size),
        )
    }

    private fun seedMinutes(bytes: Long?): Int {
        val gib = (bytes ?: 0L).coerceAtLeast(0) / 1073741824.0
        return if (gib > 50) (100 * ln(gib) - 219.2023).toInt() * 60 else 4320 + (gib * 120).toInt()
    }
}
