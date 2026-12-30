package torrentsearch.providers

import io.ktor.http.encodeURLParameter
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import torrentsearch.internal.forEachEntry
import torrentsearch.internal.httpPrefix
import torrentsearch.internal.int
import torrentsearch.internal.long
import torrentsearch.internal.obj
import torrentsearch.internal.objects
import torrentsearch.internal.releases
import torrentsearch.internal.text
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.PASSKEY
import torrentsearch.models.CredentialField.USERNAME
import torrentsearch.models.TorrentDescription

private inline fun JsonElement?.forEachRow(read: (String?, JsonObject) -> Unit) {
    when (this) {
        is JsonArray -> for (row in this) if (row is JsonObject) read(null, row)

        is JsonObject -> forEachEntry { key, value ->
            if (value is JsonObject) read(key, value)
        }

        else -> Unit
    }
}

private fun JsonElement?.entryCount(): Int = when (this) {
    is JsonArray -> size
    is JsonObject -> size
    else -> -1
}

private fun Lookup.beyondHdSearch() = buildJsonObject {
    put("action", "search")
    put("rsskey", passkey)
    numericCategories("categories", category)
    put("page", page)
    when {
        imdb -> put("imdb_id", text)
        tmdbId != null -> put("tmdb_id", "movie/$tmdbId")
        !latest -> put("search", text)
    }
}

private fun Lookup.broadcastQuery() = buildJsonObject {
    val tvdb = query.tvdbId?.takeIf { it > 0 }
    when {
        tvdb != null -> put("tvdb", tvdb.toString())
        imdb -> put("imdb", text)
        !latest -> put("search", text.replace(' ', '%'))
    }
    if (tvdb != null || imdb) {
        val season = query.season
        val episode = query.episode
        val date = query.airDate
        when {
            date != null -> {
                put("category", "Episode")
                put("name", date.replace('-', '.') + "%")
            }

            season != null && episode != null -> {
                val prefix = "S" + season.toString().padStart(2, '0') + "E"
                val number = episode.toString().padStart(2, '0')
                put("category", "Episode")
                put("name", if (episode in 1..99) "$prefix%$number%" else "$prefix$number%")
            }

            season != null -> {
                put("category", "Season")
                put("name", "Season $season%")
            }
        }
    }
}

private fun grouped(
    groups: String,
    torrents: String,
    parse: DiscoveryProvider.(Lookup, JsonObject, JsonObject, String, String) -> TorrentDescription?,
) = jsonResults { root, request ->
    if (root !is JsonObject) return@jsonResults null
    if (root.text("Error") != null) return@jsonResults null
    request.total = root.int("TotalResults")
    val rows = root[groups]
    request.sourceCount = rows.entryCount()
    if (rows == null && request.total == 0) return@jsonResults emptyList()
    val releases = mutableListOf<TorrentDescription>()
    var emptyGroups = 0
    rows.forEachRow { key, group ->
        val groupId = key ?: group.text("GroupId") ?: group.text("ID").orEmpty()
        val entries = group[torrents]
        if (entries.entryCount() == 0) emptyGroups++
        entries.forEachRow torrent@{ torrentKey, row ->
            val id = torrentKey ?: row.text("ID") ?: row.text("Id") ?: return@torrent
            if ((id.toLongOrNull() ?: 0) <= 0) return@torrent
            parse(request, group, row, groupId, id)?.let(releases::add)
        }
    }
    releases.takeIf { it.isNotEmpty() || emptyGroups == rows.entryCount() }
}

private fun TorrentDescription.Builder.stats(row: JsonObject, key: String) {
    id = key
    size = row.long("Size") ?: row.long("size")
    seeds = row.int("Seeders") ?: row.int("seeders")
    leechers = row.int("Leechers") ?: row.int("leechers")
    publishedAt = listingTime(row.text("Time") ?: row.text("time") ?: row.text("UploadTime"), "Z")
}

private val torrentDayCategories = mapOf(
    MOVIES to "25,96,11,5,103,3,21,22,13,44,48,1",
    TV to "24,104,32,31,33,46,82,14,26,7,34,2",
    GAMES to "10,4,18,8,9",
    AUDIO to "17,27,23,41,16,45",
    ANIME to "29",
    AUDIOBOOKS to "42",
    BOOKS to "20,102",
    DOCUMENTARIES to "30,95",
    OTHER to "47",
    APPS to "43,28,12",
    XXX to "19,6,15",
)
private val allTorrentDayCategories = torrentDayCategories.values.joinToString(",")

private val accountKey = MemberAuth(setOf(USERNAME, API_KEY))
private val keyAndPass = MemberAuth(setOf(API_KEY, PASSKEY))

internal val customApiSites = listOf(
    member(
        "animebytes",
        "AnimeBytes",
        listOf("https://animebytes.tv"),
        Endpoint("/scrape.php", "searchstr", category = "type") {
            append("username", it.user)
            append("torrent_pass", it.passkey)
            append("type", it.category.ifEmpty { "anime" })
            append("sort", "grouptime")
            append("way", "desc")
            append("limit", if (it.latest) "20" else "50")
            append("searchstr", it.text)
        },
        grouped("Groups", "Torrents") { _, group, row, _, id ->
            val title = row.objects("FileList")?.singleOrNull()?.text("FileName")
                ?: group.text("FullName") ?: group.text("GroupName")
            release(title, "/torrent/$id/group", row.text("Link")) {
                stats(row, id)
                fileCount = row.int("FileCount")
                downloadFactor = row.text("RawDownMultiplier")?.toDoubleOrNull()
                uploadFactor = row.text("RawUpMultiplier")?.toDoubleOrNull()
            }
        },
        categories = mapOf(ANIME to "anime", MUSIC to "music"),
        auth = MemberAuth(setOf(USERNAME, PASSKEY)),
        pageSize = 50,
    ),
    member(
        "beyondhd",
        "BeyondHD",
        listOf("https://beyond-hd.me"),
        Endpoint(
            "/api/torrents/", "search", category = "categories", page = "page", fixedPageSize = true,
            imdbKey = "imdb_id", tmdb = "tmdb_id", movieOnlyTmdb = true,
            route = { "/api/torrents/" + key.encodeURLPathPart() },
            json = { beyondHdSearch() },
        ),
        JsonListing("results", info = "url", date = "created_at"),
        auth = keyAndPass,
        categories = mapOf(MOVIES to "1", TV to "2"),
    ),
    member(
        "broadcasthenet", "BroadcasTheNet", listOf("https://api.broadcasthe.net"),
        Endpoint("/", "search", page = "offset", imdbKey = "imdb", tvdb = "tvdb", json = {
            buildJsonObject {
                put("jsonrpc", "2.0")
                put("id", 1)
                put("method", "getTorrents")
                putJsonArray("params") {
                    add(key)
                    add(broadcastQuery())
                    add(limit)
                    add(offset)
                }
            }
        }),
        jsonResults { root, request ->
            val result = (root as? JsonObject)?.obj("result")
            val entries = result?.get("torrents")
            request.sourceCount = entries.entryCount()
            val releases = mutableListOf<TorrentDescription>()
            entries.forEachRow { key, row ->
                val id = row.text("TorrentID") ?: key ?: return@forEachRow
                val group = row.text("GroupID").orEmpty()
                release(
                    row.text("ReleaseName"),
                    "https://broadcasthe.net/torrents.php?id=$group&torrentid=$id",
                    row.text("DownloadURL")?.replaceFirst(httpPrefix, "https://"),
                    hash = row.text("InfoHash"),
                ) { stats(row, id) }?.let(releases::add)
            }
            releases.takeIf { it.isNotEmpty() || entries.entryCount() == 0 }
        },
        auth = MemberAuth(setOf(API_KEY), website = "https://broadcasthe.net"),
        categories = mapOf(TV to ""), legacyHosts = setOf("broadcasthe.net"), aliases = setOf("btn"),
    ),
    member(
        "filelist",
        "FileList.io",
        listOf("https://filelist.io"),
        Endpoint("/api.php", "query", category = "category", imdb = true) {
            categories("category", it.category)
            append("action", if (it.latest) "latest-torrents" else "search-torrents")
            if (!it.latest) {
                append("type", if (it.imdb) "imdb" else "name")
                append("query", it.text)
            }
        },
        JsonListing("", date = "upload_date", free = "freeleech") { _, id ->
            "/details.php?id=$id" to ("/download.php?id=$id&passkey=" + passkey.encodeURLParameter())
        },
        auth = MemberAuth(setOf(USERNAME, PASSKEY), basic = true),
        categories = mapOf(
            ANIME to "24",
            AUDIO to "11,5,12",
            BOOKS to "29,16",
            OTHER to "30,18",
            TV to "15,31,28,27,21,23,13",
            MOVIES to "25,6,26,20,2,3,4,19,1,28",
            GAMES to "10,9",
            APPS to "17,22,8",
            XXX to "7",
        ),
    ),
    member(
        "gazellegames",
        "GazelleGames",
        listOf("https://gazellegames.net"),
        Endpoint("/api.php", "searchstr") {
            append("request", "search")
            append("search_type", "torrents")
            append("empty_groups", "filled")
            append("order_by", "time")
            append("order_way", "desc")
            append("searchstr", it.text)
        },
        grouped("response", "torrents") { request, _, row, group, id ->
            val file = "/torrents.php?action=download&id=$id&authkey=torrentsearch&torrent_pass=" +
                request.passkey.encodeURLParameter()
            release(
                row.text("releaseTitle") ?: row.text("ReleaseTitle"),
                "/torrents.php?id=$group&torrentid=$id",
                file,
            ) {
                stats(row, id)
            }
        },
        categories = mapOf(GAMES to ""),
        auth = MemberAuth(setOf(API_KEY, PASSKEY), "X-API-Key"),
    ),
    member(
        "hdbits",
        "HDBits",
        listOf("https://hdbits.org"),
        Endpoint("/api/torrents", "search", "category", "page", imdbKey = "imdb", tvdb = "tvdb", json = {
            buildJsonObject {
                put("username", user)
                put("passkey", key)
                put("page", page - 1)
                numericCategories("category", category)
                put("limit", limit)
                val tvdb = query.tvdbId?.takeIf { it > 0 }
                if (imdb) putJsonObject("imdb") { put("id", ImdbFormat.DIGITS.encode(text).toLong()) }
                if (tvdb != null) {
                    putJsonObject("tvdb") {
                        put("id", tvdb)
                        query.season?.let { put("season", it) }
                        query.episode?.let { put("episode", it.toString()) }
                    }
                    query.airDate?.let { put("search", it) }
                } else if (!imdb && !latest) {
                    put("search", text)
                }
            }
        }),
        JsonListing("data", date = "utadded") { _, id ->
            "/details.php?id=$id" to ("/download.php?id=$id&passkey=" + key.encodeURLParameter())
        },
        auth = accountKey,
        categories = mapOf(
            MOVIES to "1",
            TV to "2,5",
            DOCUMENTARIES to "3",
            AUDIO to "4,6",
            XXX to "7",
            OTHER to "8",
        ),
    ),
    member(
        "m-team---tp", "M-Team - TP", listOf("https://api.m-team.cc"),
        Endpoint(
            "/api/torrent/search",
            "keyword",
            category = "categories",
            page = "pageNumber",
            imdbKey = "imdb",
            json = {
                buildJsonObject {
                    put("mode", if (query.category == XXX) "adult" else "normal")
                    putJsonArray("categories") {
                        if (category.isNotEmpty()) category.split(',').forEach { add(it) }
                    }
                    put("pageNumber", page)
                    put("pageSize", limit)
                    if (!latest) put(if (imdb) "imdb" else "keyword", text)
                }
            },
        ),
        jsonResults { root, request ->
            if (root !is JsonObject) return@jsonResults null
            val message = root.text("message")
            if (message != null && !message.equals("SUCCESS", true)) return@jsonResults null
            val data = root.obj("data") ?: return@jsonResults null
            request.total = data.int("total")
            request.releases(data, "data") { row ->
                val key = row.long("id")?.takeIf { it > 0 }?.toString() ?: return@releases null
                val status = row.obj("status")
                release(row.text("name"), "https://kp.m-team.cc/detail/$key") {
                    id = key
                    size = row.long("size")
                    seeds = status?.int("seeders")
                    leechers = status?.int("leechers")
                    grabs = status?.int("timesCompleted")
                    publishedAt = listingTime(row.text("createdDate"), "+08:00")
                }
            }
        },
        auth = MemberAuth(setOf(API_KEY), "x-api-key", website = "https://kp.m-team.cc"),
        detail = Detail(tokenPath = "/api/torrent/genDlToken"),
        aliases = setOf("mteam", "m-team-tp"), legacyHosts = setOf("kp.m-team.cc", "tp.m-team.cc", "pt.m-team.cc"),
        language = "zh-TW",
        categories = mapOf(
            MOVIES to "401,419,420,421,439,451",
            TV to "403,402,438,435,407",
            DOCUMENTARIES to "404",
            AUDIO to "434,406",
            GAMES to "423,448",
            ANIME to "405,453",
            BOOKS to "427",
            APPS to "422",
            AUDIOBOOKS to "442",
            OTHER to "409",
            XXX to "410,424,437,431,429,430,426,432,436,440,425,433,411,412,413",
        ),
    ),
    member(
        "myanonamouse",
        "MyAnonamouse",
        listOf("https://www.myanonamouse.net"),
        Endpoint("/tor/js/loadSearchJSONbasic.php", "tor[text]", category = "tor[cat]", page = "tor[startNumber]") {
            if (it.category.isNotEmpty()) {
                it.category.split(',').forEachIndexed { index, id ->
                    append("tor[cat][$index]", id)
                }
            }
            append("tor[text]", it.text)
            append("tor[searchType]", "all")
            append("tor[searchIn]", "torrents")
            append("tor[sortType]", "default")
            for (field in listOf("title", "author", "narrator")) append("tor[srchIn][$field]", "true")
            append("tor[startNumber]", it.offset.toString())
            append("perpage", it.limit.toString())
        },
        JsonListing("data", title = "title") { _, id -> "/t/$id" to "/tor/download.php?tid=$id" },
        categories = mapOf(
            AUDIOBOOKS to
                "13,15,16,39,49,50,83,51,97,40,41,106,42,52,98,54,55,43,99,84,44,56,45,57,85,87,119,88,58,59,46,47,53,89,100,108,48,111,19,20,24,126,22,113,114,17,26,27,30,31,127,130,128,132",
            BOOKS to
                "14,60,71,72,90,73,101,62,63,107,64,74,102,76,77,65,103,115,91,66,78,67,79,80,92,118,94,120,95,81,82,68,69,75,96,104,109,70,112",
            COMICS to "61",
        ),
    ),
    member(
        "nebulance",
        "Nebulance",
        listOf("https://nebulance.io"),
        Endpoint("/api.php", "release", page = "page", key = "api_key", imdbKey = "imdb") {
            append("action", "search")
            append("age", ">0")
            if (!it.latest) append(if (it.imdb) "imdb" else "release", it.text)
            append("per_page", it.limit.toString())
            append("page", it.page.toString())
        },
        jsonResults { root, request ->
            request.releases(root, "items") { row ->
                val id = row.text("torrentId") ?: row.text("torrent_id") ?: row.text("id")
                release(
                    row.text("rls_name") ?: row.text("group_name"),
                    id?.let {
                        "/torrents.php?id=$it"
                    },
                    row.text("download"),
                ) {
                    this.id = id
                    seeds = row.int("seed")
                    leechers = row.int("leech")
                    grabs = row.int("snatch")
                    size = row.long("size")
                    publishedAt = listingTime(row.text("rls_utc"), "Z")
                }
            }
        },
        auth = apiAccount,
        categories = mapOf(TV to ""),
    ),
    member(
        "passthepopcorn", "PassThePopcorn", listOf("https://passthepopcorn.me"),
        Endpoint("/torrents.php", "searchstr", page = "page", fixedPageSize = true, imdb = true) {
            append("action", "advanced")
            append("json", "noredirect")
            append("grouping", "0")
            append("order_by", "time")
            append("order_way", "desc")
            append("searchstr", it.text)
            append("page", it.page.toString())
        },
        grouped("Movies", "Torrents") { _, group, row, groupId, id ->
            release(
                row.text("ReleaseName") ?: group.text("Title"),
                "/torrents.php?id=$groupId&torrentid=$id",
                "/torrents.php?action=download&id=$id",
            ) { stats(row, id) }
        },
        categories = mapOf(MOVIES to ""), aliases = setOf("ptp"), pageSize = 50,
        auth = MemberAuth(setOf(API_KEY, USERNAME), "ApiKey", userHeader = "ApiUser", downloadHeader = true),
    ),
    member(
        "scenehd",
        "SceneHD",
        listOf("https://scenehd.org"),
        Endpoint("/browse.php", "search", category = "cat", imdb = true) {
            categories("cat", it.category)
            append("api", "")
            append("passkey", it.passkey)
            append("search", it.text)
        },
        JsonListing("", free = "is_freeleech") { _, id ->
            "/details.php?id=$id" to ("/download.php?id=$id&passkey=" + passkey.encodeURLParameter())
        },
        auth = passkeyAccount,
        categories = mapOf(
            MOVIES to "2,1,4,8,22,16",
            TV to "6,5,7",
            XXX to "10",
            AUDIO to "13",
            OTHER to "9",
        ),
    ),
    member(
        "torrentday",
        "TorrentDay",
        listOf("https://tday.love"),
        Endpoint("/t.json", "q", category = "categories", imdb = true, route = {
            "/t.json?" + category.ifEmpty { allTorrentDayCategories }.replace(',', ';') + ";q=" +
                text.encodeURLParameter()
        }) {},
        jsonResults { root, _ ->
            if (root !is JsonArray) return@jsonResults null
            root.releases { row ->
                val key = row.long("t")?.toString() ?: return@releases null
                release(row.text("name"), "/details.php?id=$key", "/download.php/$key/$key.torrent") {
                    stats(row, key)
                    publishedAt = listingTime(row.text("ctime"), "Z")
                    downloadFactor = row.text("download-multiplier")?.toDoubleOrNull()
                }
            }
        },
        categories = torrentDayCategories,
    ),
    member(
        "torrentsyndikat",
        "TorrentSyndikat",
        listOf("https://torrent-syndikat.org"),
        Endpoint("/api_9djWe8Tb2NE3p6opyqnh/v1/browse.php", "searchstring", key = "apikey", imdbKey = "imdbId") {
            append("limit", "50")
            append("ponly", "false")
            if (!it.latest) append(if (it.imdb) "imdbId" else "searchstring", it.text)
        },
        JsonListing("rows") { _, id ->
            "/details.php?id=$id" to ("/download.php?id=$id&apikey=" + key.encodeURLParameter())
        },
        auth = apiAccount,
        language = "de-DE",
        pageSize = 50,
    ),
)
