package torrentsearch

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import torrentsearch.models.Category
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchParam
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.providers.BaseTorrentProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

class TorrentSearchTests {

    private class FakeProvider(
        override val name: String,
        private val pageCount: Int = 1,
        private val answer: suspend (TorrentQuery) -> Unit = {},
    ) : BaseTorrentProvider() {
        override val access = ProviderAccess.PUBLIC
        override val baseUrl = "https://fake.example"
        override val searchPath = ""
        override val searchParams = mapOf(SearchParam.QUERY to "q")
        override val categories = mapOf(Category.MOVIES to "")

        override suspend fun search(query: TorrentQuery): ProviderResult {
            answer(query)
            val torrent = TorrentDescription(provider = name, title = "$name ${query.page}", magnetUrl = "magnet:?xt=a")
            return ProviderResult.Success(name, listOf(torrent), page = query.page, totalTorrents = pageCount)
        }
    }

    private class FakeCache : TorrentProviderCache {
        val saved = mutableMapOf<String, ProviderResult.Success>()
        override suspend fun save(provider: TorrentProvider, query: TorrentQuery, result: ProviderResult.Success) {
            saved[provider.name] = result
        }

        override suspend fun load(provider: TorrentProvider, query: TorrentQuery) = saved[provider.name]
    }

    private val server = serverWith(OTHER_PAGE)

    private fun searchWith(vararg providers: TorrentProvider, cache: TorrentProviderCache? = null) = TorrentSearch(
        server.client,
        enableDefaultProviders = false,
        providers = providers.toList(),
        providerCache = cache,
    )

    @Test
    fun searchesSharePermitsAndReplayEveryResult() = runTest {
        val gate = CompletableDeferred<Unit>()
        var started = 0
        val providers = List(40) { index ->
            FakeProvider("site$index") {
                started++
                gate.await()
            }
        }
        val search = TorrentSearch(server.client, false, providers, dispatcher = StandardTestDispatcher(testScheduler))
        val first = search.search { content = "a" }
        val second = search.search { content = "b" }
        testScheduler.runCurrent()
        assertEquals(8, started)
        first.cancel()
        testScheduler.runCurrent()
        assertEquals(16, started)
        gate.complete(Unit)
        val results = second.providerResults().toList()
        assertEquals(providers.map { it.name }.toSet(), results.map { it.providerName }.toSet())
        assertEquals(40, results.size)
        assertEquals(results, second.currentProviderResults())
        assertEquals(results, second.providerResults().toList())
        assertEquals(40, second.mergedTorrents().size)
        assertTrue(first.isCancelled())
        search.dispose()
    }

    @Test
    fun aliasesSelectTheConfiguredProvider() {
        val search = TorrentSearch(
            server.client,
            enableDefaultProviders = false,
            providerConfigs = mapOf("nyaasi" to ProviderConfig(baseUrl = "https://mirror.example")),
        )
        search.enableProvider("NyaaSi")
        assertEquals("https://mirror.example", search.enabledProviders().single().baseUrl)
        search.disableProvider("nyaa")
        assertTrue(search.enabledProviders().isEmpty())
        search.dispose()
    }

    @Test
    fun testSearch() = runTest {
        val torrentSearch = searchWith()
        torrentSearch.enableProvider("libre")
        val result = torrentSearch.search {
            content = "Big Buck Bunny"
            category = Category.MOVIES
        }
        val torrent = result.torrents().toList().single()

        assertEquals("Big Buck Bunny", torrent.title)
        assertEquals("dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c", torrent.hash)
        assertEquals("libre", torrent.provider)
        val magnet = checkNotNull(torrent.magnetUrl)
        assertTrue("&dn=Big+Buck+Bunny&tr=" in magnet)
        assertTrue("&ws=" in magnet && "&xs=" in magnet)
        assertTrue(magnet.endsWith("big-buck-bunny.torrent"))
        assertNull(torrent.size)
        assertTrue(result.isCompleted())
        assertFalse(result.isCancelled())
    }

    @Test
    fun defaultProvidersReportTheirErrors() = runTest {
        val result = TorrentSearch(server.client).search { content = "Big Buck Bunny" }
        assertEquals(4, result.providerCount())
        assertEquals(4, result.errors().toList().size)
    }

    @Test
    fun nextResultLoadsTheNextPage() = runTest {
        val torrentSearch = searchWith(FakeProvider("two", pageCount = 2), FakeProvider("one"))
        val first = torrentSearch.search { content = "a" }
        val second = assertNotNull(first.nextResult())
        assertEquals(1, second.providerCount())
        assertEquals(setOf("two 1", "one 1", "two 2"), second.torrents().toList().map { it.title }.toSet())
        assertNull(second.nextResult())
        assertTrue(second.isCompleted())
    }

    @Test
    fun closeCancelsSearchAndOnlyClosesOwnedProviders() = runTest {
        val started = CompletableDeferred<Unit>()
        val custom = FakeProvider("custom") {
            started.complete(Unit)
            awaitCancellation()
        }
        val search = searchWith(custom)
        val builtin = assertNotNull(search.provider("nyaa"))
        assertSame(builtin, search.provider("nyaasi"))
        val result = search.search { content = "a" }
        started.await()
        search.close()
        search.close()
        assertTrue(result.providerResults().toList().isEmpty())
        assertTrue(result.isCancelled())
        assertTrue(custom.isEnabled)
        assertFalse(builtin.isEnabled)
        assertFailsWith<IllegalStateException> { search.provider("nyaa") }
        BuiltInProviders.create("nyaa", server.client).search(TorrentQuery("Film"))
        assertEquals(1, server.requests.size)
    }

    @Test
    fun cacheDoesNotCrossAccounts() = runTest {
        val cache = FakeCache()
        val site = FakeProvider("fake")
        val search = searchWith(site, cache = cache)
        search.search { content = "a" }.torrents().toList()
        site.enable(apiKey = "new-key")
        val result = search.search { content = "a" }.providerResults().toList().single()
        assertFalse(result.success().fromCache)
        cache.saved.clear()
        search.search { content = "b" }.torrents().toList()
        assertTrue(cache.saved.isEmpty())
        search.close()
    }

    @Test
    fun cancelStopsRequestsAndFlows() = runTest {
        val isStarted = CompletableDeferred<Unit>()
        val isStopped = CompletableDeferred<Unit>()
        val slow = FakeProvider("slow") {
            isStarted.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                isStopped.complete(Unit)
            }
        }
        val result = searchWith(slow).search { content = "a" }
        isStarted.await()
        assertFalse(result.isCancelled())
        assertFalse(result.isCompleted())
        result.cancel()
        isStopped.await()
        assertTrue(result.isCancelled())
        assertTrue(result.torrents().toList().isEmpty())
        assertNull(result.nextResult())
    }

    @Test
    fun oneBrokenProviderDoesNotStopTheOthers() = runTest {
        val broken = FakeProvider("broken") { throw IllegalStateException("Oops") }
        val result = searchWith(broken, FakeProvider("fine")).search { content = "a" }
        assertEquals("Oops", assertIs<ProviderResult.Error.UnknownError>(result.errors().toList().single()).message)
        assertEquals("fine 1", result.torrents().toList().single().title)
    }

    @Test
    fun brokenCacheCannotChangeOrSuppressTheQuery() = runTest {
        val cache = object : TorrentProviderCache {
            override suspend fun load(provider: TorrentProvider, query: TorrentQuery): ProviderResult.Success? {
                query.content = "modified"
                error("Offline")
            }

            override suspend fun save(provider: TorrentProvider, query: TorrentQuery, result: ProviderResult.Success) {
                error("Offline")
            }
        }
        val site = FakeProvider("fake") { assertEquals("original", it.content) }
        searchWith(site, cache = cache).use { search ->
            val result = search.search { content = "original" }.providerResults().toList().single()
            assertFalse(result.success().fromCache)
        }
    }

    @Test
    fun cacheCanBeSkipped() = runTest {
        val cache = FakeCache()
        val torrentSearch = searchWith(FakeProvider("fake"), cache = cache)
        torrentSearch.search {
            content = "a"
            skipCache = true
        }.torrents().toList()
        assertTrue(cache.saved.isEmpty())
        torrentSearch.search { content = "a" }.torrents().toList()
        assertEquals(1, cache.saved.size)
        val page = torrentSearch.search { content = "a" }
        val cached = page.providerResults().toList().single()
        assertFalse(page.hasNextResult())
        assertNull(page.nextResult())
        assertTrue(cached.success().fromCache)
        assertFalse(cached.success().requiresResolution)
    }

    @Test
    fun ownProvidersReplaceBuiltInOnes() {
        val own = FakeProvider("nyaa")
        val providers = searchWith(own).providers()
        assertSame(own, providers.single { it.name == "nyaa" })
        assertEquals(BuiltInProviders.names.toSet(), providers.map { it.name }.toSet())
    }

    @Test
    fun configsAreUsedByName() = runTest {
        val torrentSearch = TorrentSearch(
            server.client,
            enableDefaultProviders = false,
            userAgent = "Mine",
            providerConfigs = mapOf("piratebay" to ProviderConfig("http://localhost:1")),
        )
        torrentSearch.enableProvider("PirateBay")
        torrentSearch.search { content = "a" }.providerResults().toList()
        assertEquals("localhost", server.urls.single().host)
        assertEquals("Mine", server.requests.single().headers["User-Agent"])
    }

    @Test
    fun resolvedResultsStayInTheResult() = runTest {
        val torrentSearch = searchWith()
        torrentSearch.enableProvider("libre")
        val torrents = torrentSearch.search { content = "Sintel" }.torrents().toList()
        assertEquals(torrents, torrentSearch.resolve(torrents).resolved)
    }

    @Test
    fun invalidPagesAreRefused() {
        assertFailsWith<IllegalArgumentException> {
            searchWith().search {
                content = "a"
                page = 0
            }
        }
    }

    @Test
    fun descriptionsCanBeStored() {
        val torrent = TorrentDescription(
            provider = "nzbgeek",
            title = "A",
            protocol = Protocol.USENET,
            publishedAt = Instant.fromEpochSeconds(1798000000),
        )
        val json = Json.encodeToString(TorrentDescription.serializer(), torrent)
        assertEquals(torrent, Json.decodeFromString(TorrentDescription.serializer(), json))
    }
}
