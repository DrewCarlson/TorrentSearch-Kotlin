package torrentsearch

import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.test.runTest
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.COOKIES
import torrentsearch.models.CredentialField.CSRF_TOKEN
import torrentsearch.models.CredentialField.PASSKEY
import torrentsearch.models.CredentialField.PASSWORD
import torrentsearch.models.CredentialField.PIN
import torrentsearch.models.CredentialField.USERNAME
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam.DOUBAN_ID
import torrentsearch.models.SearchParam.IMDB_ID
import torrentsearch.models.SearchParam.QUERY
import torrentsearch.models.SearchParam.TMDB_ID
import torrentsearch.models.SearchParam.TVDB_ID
import torrentsearch.models.TorrentQuery
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration.Companion.seconds

class CatalogReconciliationTest {
    private val rows = checkNotNull(javaClass.getResourceAsStream("/prowlarr.tsv"))
        .bufferedReader().useLines { lines -> lines.drop(1).map { it.split('\t') }.toList() }
    private val sites = BuiltInProviders.definitions.filterNot { it.isSample }

    @Test
    fun pinnedInventoryResolvesToDistinctRoutes() {
        assertEquals(663, rows.size)
        assertEquals(rows.size, rows.map { it.take(3) }.distinct().size)
        val variants = mutableMapOf<String, MutableSet<String>>()
        val expected = mutableSetOf<String>()
        for (row in rows) {
            val source = row[0]
            val protocol = row[1]
            val key = row[2]
            val route = row[3]
            val variant = row[4]
            if (route == "-") {
                assertTrue(variant == "connector" || variant == "local")
                assertNull(BuiltInProviders.find(key), key)
                continue
            }
            val lookup = when {
                source == "preset" -> key.substringAfter(':')
                route.endsWith("-html") -> "$key-html"
                else -> key
            }
            val site = assertNotNull(BuiltInProviders.find(lookup), key)
            assertEquals(route, site.id, key)
            assertEquals(protocol, site.protocol.name, key)
            expected += route
            val options = site.authenticationOptions
            when (variant) {
                "cookie" -> assertTrue(options.any { COOKIES in it.credentials }, key)

                "post", "form" -> assertTrue(
                    options.any {
                        USERNAME in it.credentials && PASSWORD in it.credentials
                    },
                    key,
                )

                "public" -> assertTrue(options.any { it.credentials.isEmpty() }, key)

                "xml" -> assertTrue(options.any { API_KEY in it.credentials && it.searchPath == "/api.php" }, key)

                "json" -> {
                    assertEquals(setOf(API_KEY, PASSKEY), site.requiredCredentials, key)
                    assertEquals("/api/v1/torrents", site.searchPath, key)
                }

                "-" -> Unit

                else -> fail("Unknown variant $variant for $key")
            }
            if (variant != "-") assertTrue(variants.getOrPut(route) { mutableSetOf() }.add(variant), key)
        }
        assertEquals(638, expected.size)
        assertEquals(expected, sites.map { it.id }.toSet())
    }

    @Test
    fun v11InventoryMatchesCheckoutWhenProvided() {
        val keys = rows.filter { it.first() == "v11" }.map { it[2] }.toSet()
        assertEquals(586, keys.size)
        val path = System.getenv("PROWLARR_V11") ?: return
        val files = checkNotNull(File(path).listFiles()) { "Cannot read $path" }
        val ids = files.filter { it.extension == "yml" }.map { file ->
            file.useLines { lines ->
                lines.firstOrNull { it.startsWith("id:") }?.substringAfter(':')?.trim()?.lowercase()
                    ?: error("Missing id in ${file.name}")
            }
        }
        compareKeys(keys, ids)
    }

    @Test
    fun nativeProvidersAndPresetsMatchCheckoutWhenProvided() {
        val native = rows.filter { it.first() == "native" }.map { it[2] }
        val presets = rows.filter { it.first() == "preset" }.map { it[2] }
        assertEquals(55, native.size)
        assertEquals(22, presets.size)
        val path = System.getenv("PROWLARR_DEFINITIONS") ?: return
        val keys = native.associateBy { it.replace("-", "") } + mapOf(
            "headphones" to "headphones-vip",
            "torrentrssindexer" to "torrent-rss-feed",
        )
        val generic = setOf("Generic Torznab", "Generic Newznab", "Torrent RSS Feed", "TorrentPotato")
        val preset = Regex("""yield\s+return\s+GetDefinition\(\s*"([^"]+)"""")
        val current = mutableListOf<String>()
        for (file in File(path).walkTopDown().filter { it.extension == "cs" }) {
            val text = file.readText()
            if ("override string Name =>" !in text || "[Obsolete" in text || file.name == "Cardigann.cs") continue
            val name = file.nameWithoutExtension.lowercase()
            val key = keys[name] ?: name
            current += key
            for (match in preset.findAll(text)) {
                val title = match.groupValues[1]
                if (title !in generic) current += "$key:$title"
            }
        }
        compareKeys(native + presets, current)
    }

    private fun compareKeys(expected: Collection<String>, actual: List<String>) {
        val keys = actual.toSet()
        assertEquals(actual.size, keys.size, "Duplicate provider keys")
        val added = keys - expected.toSet()
        val removed = expected - keys
        assertTrue(added.isEmpty() && removed.isEmpty(), "Added $added, removed $removed")
    }

    @Test
    fun advertisedSearchesReachTheWire() = runTest(timeout = 120.seconds) {
        val problems = mutableListOf<String>()
        for (site in sites) {
            val probe = CatalogProbe(site, problems)
            try {
                probe.verify()
            } finally {
                probe.close()
            }
        }
        assertTrue(problems.isEmpty(), problems.distinct().joinToString("\n"))
    }
}

private class CatalogProbe(private val site: ProviderDefinition, private val problems: MutableList<String>) {
    private val server = serverWith(OTHER_PAGE)
    private val config = credentials()
    private val provider = site.create(server.client, config)
    private val caps = site.capabilities

    fun close() = server.client.close()

    private fun credentials(): ProviderConfig {
        val options = site.authenticationOptions
        val fields = (
            options.firstOrNull { API_KEY in it.credentials }
                ?: options.firstOrNull { COOKIES in it.credentials } ?: options.first()
            ).credentials
        return ProviderConfig(
            ProviderCredentials(
                passkey = "passkey".takeIf { PASSKEY in fields },
                username = "member".takeIf { USERNAME in fields },
                password = "password".takeIf { PASSWORD in fields },
                pin = "1234".takeIf { PIN in fields },
                csrfToken = "csrf".takeIf { CSRF_TOKEN in fields },
            ),
            apiKey = "token".takeIf { API_KEY in fields },
            cookies = if (COOKIES in fields) listOf("sid=mock") else emptyList(),
        )
    }

    private suspend fun send(query: TorrentQuery, latest: Boolean = false): String {
        server.requests.clear()
        val result = if (latest) provider.latest(checkNotNull(query.category), query.page) else provider.search(query)
        if (result is ProviderResult.Success) problems += "${site.id} accepted unrelated HTML"
        if (!latest && site.canSearch(query, config) != server.requests.isNotEmpty()) {
            problems += "${site.id} eligibility $query"
        }
        return buildString {
            for (request in server.requests) {
                append(request.method.value).append(' ').append(request.url)
                if (request.body is OutgoingContent.ByteArrayContent) {
                    append(' ').append(request.body.toByteArray().decodeToString())
                }
                appendLine()
            }
        }
    }

    suspend fun verify() {
        assertNotNull(site.authenticationFor(config), site.id)
        val title = "AuroraExample"
        val query = if (QUERY in caps.searchParams) TorrentQuery(title) else TorrentQuery(imdbId = "tt1234567")
        val first = send(query)
        if (first.isEmpty()) problems += "${site.id} missing search"
        if (QUERY in caps.searchParams && site.id != "showrss" && !first.contains(title, ignoreCase = true)) {
            problems += "${site.id} missing title"
        }
        if (caps.hasSearchPages) checkNextRequest(query, first)
        for (category in caps.categories - Category.ALL) {
            val wire = send(query.copy().apply { this.category = category })
            val defaultFeed = category == Category.ANIME && (site.id == "anibt" || site.id == "animebytes")
            if (!defaultFeed && site.categoryFiltering(category) == CategoryFiltering.SERVER && wire == first) {
                problems += "${site.id} unchanged category $category"
            }
        }
        if (caps.hasLatest) {
            val latest = TorrentQuery(category = caps.latestCategories.first())
            val wire = send(latest, true)
            if (wire.isEmpty()) problems += "${site.id} missing latest"
            if (caps.hasLatestPages) checkNextRequest(latest, wire, latest = true)
        }
        verifyIds()
    }

    private suspend fun checkNextRequest(query: TorrentQuery, first: String, latest: Boolean = false) {
        val second = send(query.copy(page = 2), latest)
        if (second.isEmpty() ||
            second == first
        ) {
            problems += "${site.id} missing or unchanged second page (latest=$latest)"
        }
    }

    private suspend fun verifyIds() {
        ids.forEachEntry { field, value ->
            if (field !in caps.searchParams) return@forEachEntry
            var exercised = false
            for (category in caps.categories) {
                val byId = TorrentQuery(category = category)
                when (field) {
                    IMDB_ID -> byId.imdbId = "tt$value"
                    TMDB_ID -> byId.tmdbId = value
                    TVDB_ID -> byId.tvdbId = value
                    DOUBAN_ID -> byId.doubanId = value
                    else -> error("Unexpected ID $field")
                }
                val queries = if (category in video) {
                    listOf(
                        byId,
                        byId.copy().apply { season = 1 },
                        byId.copy().apply { airDate = "2026-01-01" },
                    )
                } else {
                    listOf(byId)
                }
                for (sample in queries) {
                    val wire = send(sample)
                    if (wire.isEmpty()) continue
                    exercised = true
                    if (value.toString() !in wire) problems += "${site.id} missing $field $category"
                }
            }
            if (!exercised) problems += "${site.id} unused $field"
        }
    }

    private companion object {
        val ids = mapOf(IMDB_ID to 1234567, TMDB_ID to 987654, TVDB_ID to 876543, DOUBAN_ID to 612345)
        val video = setOf(Category.ALL, Category.MOVIES, Category.TV)
    }
}
