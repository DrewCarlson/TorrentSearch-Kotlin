package torrentsearch.providers

import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import torrentsearch.DownloadType.MAGNET
import torrentsearch.DownloadType.NZB
import torrentsearch.DownloadType.TORRENT_FILE
import torrentsearch.ProviderAccess
import torrentsearch.internal.int
import torrentsearch.internal.long
import torrentsearch.internal.obj
import torrentsearch.internal.objects
import torrentsearch.internal.parseSize
import torrentsearch.internal.releases
import torrentsearch.internal.text
import torrentsearch.models.Category.ALL
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.Protocol

private val resolution = Regex("""\d{3,4}p""", RegexOption.IGNORE_CASE)
private val quotedFile = Regex(""""([^"/:]+?)(?:\.(?:rar|nfo|mkv|par2|001|nzb|url|zip|r\d\d))?"""")

internal val discoverySites = listOf(
    discovery(
        "showrss",
        "showRSS",
        listOf("https://showrss.info"),
        Endpoint("/other/all.rss", "title") {},
        rssResults("raw_title"),
        setOf(MAGNET),
        categories = mapOf(TV to ""),
        aliases = setOf("showrss-yml"),
    ),
    discovery(
        "bangumi-moe",
        "Bangumi Moe",
        listOf("https://bangumi.moe"),
        Endpoint(
            "/api/v2/torrent/search",
            "query",
            route = { if (latest) "/api/torrent/latest" else "/api/v2/torrent/search" },
            json = { if (latest) null else buildJsonObject { put("query", text) } },
        ) {},
        jsonResults { root, request ->
            request.releases(root, "torrents") { row ->
                release(row.text("title"), hash = row.text("infoHash")) {
                    id = row.text("_id")
                    providerCategory = row.text("category_tag_id")
                    size = row.long("size") ?: row.text("size")?.let(::parseSize)
                    seeds = row.int("seeders")
                    leechers = row.int("leechers")
                    publishedAt = listingTime(row.text("publish_time"), "Z")
                }
            }
        },
        setOf(MAGNET),
        contentCategories = setOf(ANIME),
    ),
    discovery(
        "byrutor", "Byrutor", listOf("https://byrutgame.org"),
        Endpoint("/engine/ajax/controller.php", "q") {
            append("mod", "game_search")
            append("action", "suggest")
            append("q", it.text.ifEmpty { "game" })
        },
        jsonResults { root, request ->
            request.releases(root, "items") { row ->
                release(row.text("title"), row.text("url")) { year = row.int("year") }
            }
        },
        setOf(TORRENT_FILE),
        categories = mapOf(GAMES to ""),
        language = "ru-RU",
        legacyHosts = setOf("byrutor.org", "byrutdb.org", "byrut.org", "thebyrut.org", "byruthub.org"),
        detail = Detail("a.itemdown_games"),
    ),
    discovery(
        "internetarchive",
        "Internet Archive",
        listOf("https://archive.org"),
        Endpoint("/advancedsearch.php", "q", category = "mediatype", page = "page") {
            append(
                "q",
                buildString {
                    if (!it.latest) append(it.text).append(" AND ")
                    append("""format:("Archive BitTorrent")""")
                    if (it.category.isNotEmpty()) {
                        append(
                            " AND mediatype:(",
                        ).append(it.category.replace(",", " OR ")).append(")")
                    }
                },
            )
            append("fl[]", "identifier,title,mediatype,item_size,downloads,btih,publicdate")
            append("sort", "-publicdate")
            append("rows", it.limit.toString())
            append("page", it.page.toString())
            append("output", "json")
        },
        jsonResults { root, request ->
            val response = (root as? JsonObject)?.obj("response") ?: return@jsonResults null
            request.total = response.int("numFound")
            request.releases(response, "docs") { row ->
                val key = row.text("identifier") ?: return@releases null
                val path = key.encodeURLPathPart()
                release(
                    row.text("title") ?: key,
                    "/details/$path",
                    "/download/$path/${path}_archive.torrent",
                    hash = row.text("btih"),
                ) {
                    id = key
                    size = row.long("item_size")
                    grabs = row.int("downloads")
                    providerCategory = row.text("mediatype")
                    publishedAt = listingTime(row.text("publicdate"), "Z")
                }
            }
        },
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(
            AUDIO to "audio,etree",
            MOVIES to "movies",
            TV to "movies",
            OTHER to
                "image,web,collection,account,data,other",
            BOOKS to "texts",
            APPS to "software",
        ),
    ),
    discovery(
        "knaben",
        "Knaben",
        listOf("https://api.knaben.org"),
        Endpoint("/v1", "query", category = "categories", page = "from", json = {
            buildJsonObject {
                put("order_by", "date")
                put("order_direction", "desc")
                put("from", offset)
                put("size", limit)
                put("hide_unsafe", true)
                if (!latest) {
                    put("search_type", "100%")
                    put("search_field", "title")
                    put("query", text)
                }
                numericCategories("categories", category)
            }
        }),
        jsonResults { root, request ->
            request.releases(root, "hits") { row ->
                release(
                    row.text("title"),
                    row.text("details"),
                    row.text("link"),
                    row.text("magnetUrl"),
                    row.text("hash"),
                ) {
                    size = row.long("bytes")
                    seeds = row.int("seeders")
                    leechers = row.int("peers")
                    publishedAt = listingTime(row.text("date"), "Z")
                }
            }
        },
        setOf(MAGNET, TORRENT_FILE),
        categories = mapOf(
            AUDIO to "1000000,1001000,1002000,1003000,1004000,1005000,1006000,6005000,6007000",
            TV to
                "2000000,2001000,2002000,2003000,2004000,2005000,2006000,2007000,2008000",
            MOVIES to
                "3000000,3001000,3002000,3003000,3004000,3005000,3006000,3007000,3008000",
            APPS to
                "4000000,4002000,4003000,4004000,8000000,8001000,8002000,8003000",
            GAMES to
                "4001000,7000000,7001000,7002000,7003000,7004000,7005000,7006000,7007000,7008000,7009000,7010000,7011000,7012000,7013000,7014000,7015000",
            XXX to "5000000,5001000,5002000,5003000,5004000,5005000",
            ANIME to
                "6000000,6001000,6002000,6003000,6004000,6008000",
            BOOKS to
                "6006000,9000000,9001000,9002000,9003000,9004000,9005000",
            OTHER to "10000000,10001000",
        ),
        legacyHosts = setOf("knaben.org", "knaben.eu"),
    ),
    discovery(
        "subsplease",
        "SubsPlease",
        listOf(
            "https://subsplease.org",
            "https://subsplease.mrunblock.bond",
            "https://subsplease.nocensor.click",
        ),
        Endpoint("/api/", "s") {
            append("tz", "UTC")
            append("f", if (it.latest) "latest" else "search")
            if (!it.latest) append("s", resolution.replace(it.text.removePrefix("[SubsPlease]"), "").trim())
        },
        jsonResults { root, request ->
            if (root is JsonArray && root.isEmpty()) return@jsonResults emptyList()
            if (root !is JsonObject || root.values.none { it is JsonObject && "downloads" in it }) {
                return@jsonResults null
            }
            val requested = resolution.find(request.text)?.value
            buildList {
                for (item in root.values) {
                    val row = item as? JsonObject ?: continue
                    val show = row.text("show") ?: continue
                    val episode = row.text("episode") ?: continue
                    val info = row.text("page")?.let { "/shows/$it/" }
                    for (file in row.objects("downloads").orEmpty()) {
                        val quality = file.text("res")?.removeSuffix("p") ?: continue
                        if (requested != null && !requested.equals(quality + "p", true)) continue
                        val title = "[SubsPlease] $show - $episode (${quality}p)"
                        release(title, info, magnet = file.text("magnet")) {
                            publishedAt = listingTime(row.text("release_date"), "Z")
                            this.episode = episode.toIntOrNull()
                        }?.let(::add)
                    }
                }
            }
        },
        setOf(MAGNET),
        categories = mapOf(ANIME to ""),
        legacyHosts = setOf("subsplease.nocensor.space"),
    ),
    discovery(
        "torrentscsv",
        "TorrentsCSV",
        listOf("https://torrents-csv.com"),
        Endpoint("/service/search", "q", minimumLength = 3) {
            append("size", it.limit.toString())
            append("q", it.text)
        },
        jsonResults { root, request ->
            request.releases(root, "torrents") { row ->
                release(row.text("name"), hash = row.text("infohash")) {
                    seeds = row.int("seeders")
                    leechers = row.int("leechers")
                    grabs = row.int("completed")
                    size = row.long("size_bytes")
                    publishedAt = listingTime(row.text("created_unix"), "Z")
                }
            }
        },
        setOf(MAGNET),
        legacyHosts = setOf("torrents-csv.ml"),
        latest = false,
    ),
    discovery(
        "zamundalife", "Zamunda LIFE", listOf("https://zamunda.life"),
        Endpoint("/api/torrents", "q") {
            append("q", it.text)
            append("limit", it.limit.toString())
        },
        jsonResults { root, _ ->
            if (root !is JsonArray) return@jsonResults null
            root.releases { row ->
                release(row.text("title"), magnet = row.text("link")) {
                    size = row.long("size") ?: row.text("size")?.let(::parseSize)
                    providerCategory = row.text("category")
                }
            }
        },
        setOf(MAGNET),
        language = "bg-BG",
        legacyHosts = setOf("zamunda.rip"),
        pageSize = 50,
    ),
    discovery(
        "nzbindex",
        "NZBIndex",
        listOf("https://nzbindex.com"),
        Endpoint("/api/search", "q", page = "p", key = "key") {
            append("max", it.limit.toString())
            if (!it.latest) append("q", it.text)
            if (it.page > 1) append("p", (it.page - 1).toString())
        },
        jsonResults { root, request ->
            request.releases((root as? JsonObject)?.obj("data"), "content") { row ->
                val key = row.text("id")?.encodeURLPathPart() ?: return@releases null
                val subject = row.text("name") ?: return@releases null
                val title = quotedFile.find(subject)?.groupValues?.get(1) ?: subject
                release(title, "/collection/$key", "/api/download/$key.nzb") {
                    id = key
                    size = row.long("size")
                    fileCount = row.int("fileCount")
                    publishedAt = listingTime(row.text("posted"), "Z")
                }
            }
        },
        setOf(NZB),
    ),
    znabDefinition(
        "headphones-vip", "Headphones VIP", listOf("https://indexer.codeshy.com"), Protocol.USENET,
        access = ProviderAccess.PRIVATE, requiresApiKey = false, aliases = setOf("headphonesvip"),
        languages = setOf("en-US"),
        categories = mapOf(ALL to "", AUDIO to "3000", MUSIC to "3010,3040"),
        options = ZnabOptions(basic = true, movieImdb = false, tvdb = false, episodes = false, searchOnly = true),
    ),
)
