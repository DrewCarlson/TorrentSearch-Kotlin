package torrentsearch.providers

import io.ktor.http.parameters
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.internal.PageWindow
import torrentsearch.internal.hasNextPage
import torrentsearch.internal.normalizeImdbId
import torrentsearch.internal.pageOffset
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProviderPipelineTest {
    private val config = ProviderConfig(apiKey = "token")
    private val row = """{"id":7,"name":"Example"}"""
    private val unitRow = """{"id":7,"attributes":{"name":"Example","download_link":"https://example.org/7"}}"""

    private suspend fun search(name: String, body: String, limit: Int = 2): ProviderResult {
        val server = serverWith(body)
        return try {
            BuiltInProviders.create(name, server.client, config).search(TorrentQuery("Example", limit = limit))
        } finally {
            server.client.close()
        }
    }

    @Test
    fun emptyAndCorruptArraysHaveDifferentOutcomes() = runTest {
        val cases = listOf(
            ResponseCase(
                "internetarchive",
                """{"response":{"docs":[%]}}""",
                """{"identifier":"7","title":"Example"}""",
            ),
            ResponseCase("nzbindex", """{"data":{"content":[%]}}""", row),
            ResponseCase("aither", """{"data":[%]}""", unitRow),
            ResponseCase("13city", """{"data":{"data":[%]}}""", row),
            ResponseCase("speedapp", """[%]""", row),
        )
        for (case in cases) {
            val name = case.name
            val template = case.template
            val valid = case.valid
            suspend fun load(rows: String) = search(name, template.replace("%", rows))
            assertTrue(load("").success().torrents.isEmpty(), name)
            assertIs<ProviderResult.Error.UnexpectedPage>(load("null,42"), name)
            assertIs<ProviderResult.Error.UnexpectedPage>(load("{}"), name)
            val mixed = load("null,$valid").success()
            assertEquals("Example", mixed.torrents.single().title, name)
            assertTrue(mixed.hasMoreResults, name)
        }
    }

    @Test
    fun failureEnvelopesCannotMasqueradeAsEmptySearches() = runTest {
        for (field in listOf(""""status":"failed"""", """"error":{"message":"denied"}""", """"success":false""")) {
            assertIs<ProviderResult.Error.UnexpectedPage>(search("aither", """{$field,"data":[]}"""))
            assertIs<ProviderResult.Error.UnexpectedPage>(search("nzbindex", """{$field,"data":{"content":[]}}"""))
        }
        assertTrue(search("13city", """{"error":false,"data":{"data":[]}}""").success().torrents.isEmpty())
        assertIs<ProviderResult.Error.LoginRefused>(search("13city", """{"code":401,"data":{"data":[]}}"""))
    }

    @Test
    fun explicitPageMetadataWinsOverRowCounts() = runTest {
        suspend fun load(metadata: String, next: String, rows: String = unitRow) =
            search("aither", """{"data":[$rows],"meta":{$metadata},"links":{"next":$next}}""").success()
        assertTrue(load(""""last_page":2""", "null").hasMoreResults)
        assertFalse(load(""""last_page":1""", """"/next"""").hasMoreResults)
        assertFalse(load(""""last_page":2""", """"/next"""", "").hasMoreResults)
        assertFalse(load(""""total":100""", "null").hasMoreResults)
        assertTrue(load("", """"/next"""").hasMoreResults)
        val nexus = search("13city", """{"data":{"data":[$row],"total":3,"per_page":1}}""").success()
        assertEquals(1, nexus.pageSize)
        assertEquals(3, nexus.totalTorrents)
        assertTrue(nexus.hasMoreResults)
        assertTrue(nexus.requiresResolution)
        assertFalse(search("13city", """{"data":{"data":[$row],"next_page_url":null}}""", 1).success().hasMoreResults)
    }

    @Test
    fun archiveUsesReportedTotalForTheFinalFullPage() = runTest {
        val body = """{"response":{"numFound":1,"docs":[{"identifier":"7","title":"Example"}]}}"""
        val result = search("internetarchive", body, 1).success()
        assertFalse(result.hasMoreResults)
        assertEquals(1, result.totalTorrents)
    }

    @Test
    fun expandedEpisodePageCannotWrapIntoANegativeRequest() = runTest {
        val server = serverWith("{}")
        val provider = BuiltInProviders.create("eztv", server.client)
        val query = TorrentQuery(imdbId = "tt0123456", season = 1, page = Int.MAX_VALUE)
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.search(query))
        assertTrue(server.requests.isEmpty())
        server.client.close()
    }

    @Test
    fun pageBoundariesUseLongArithmeticAndStopOnEmptyRows() {
        assertEquals(214748364600L, pageOffset(Int.MAX_VALUE, 100))
        assertFalse(hasNextPage(Int.MAX_VALUE - 1, 100, 100, Int.MAX_VALUE))
        assertFalse(hasNextPage(Int.MAX_VALUE, 1, 1))
        assertFalse(hasNextPage(1, 10, 0, lastPage = 5))
        assertTrue(hasNextPage(2, 10, 10, total = 21))
        assertFalse(hasNextPage(2, 10, 10, total = 20))
        val item = TorrentDescription("mock", "Test") {}
        val page = ProviderResult.Success("mock", listOf(item), page = Int.MAX_VALUE, pageSize = 2, totalTorrents = 5)
        assertFalse(page.hasMoreResults)
    }

    @Test
    fun fixedServerPagesExposeEveryReleaseExactlyOnce() {
        val items = (1..50).map { TorrentDescription("mock", "Test $it") {} }
        val source = ProviderResult.Success("mock", items, requiresResolution = true)
        for (limit in 1..50) {
            val slices = generateSequence(1) { it + 1 }.map { PageWindow(it, limit, items.size) }
                .takeWhile { it.serverPage == 1 }.map { it.slice(source) }.toList()
            assertEquals(items, slices.flatMap { it.torrents })
            assertTrue(slices.all { it.torrents.size <= limit && it.requiresResolution })
            assertTrue(slices.dropLast(1).all { it.hasMoreResults })
            assertFalse(slices.last().hasMoreResults)
        }
    }

    @Test
    fun categoryEncodingsPreserveOrderAndDefaults() {
        val fields = parameters {
            append("type", "0")
            append("ids[]", "0")
            categories("type", listOf(1, 2), CategoryEncoding.SINGLE)
            categories("ids[]", "4,2")
            categories("cat#", "3,7")
            categories("filter", listOf(8, 9), CategoryEncoding.BRACKETS)
            categories("xbt", listOf(8, 9), CategoryEncoding.SEMICOLON)
            categories("csv", listOf(5, 2), CategoryEncoding.CSV)
            categories("", "20,102", CategoryEncoding.EMPTY_VALUE)
            categories("unused", "", CategoryEncoding.REPEATED)
        }
        assertEquals("0", fields["type"])
        assertEquals(listOf("4", "2"), fields.getAll("ids[]"))
        assertEquals("1", fields["cat7"])
        assertEquals("1", fields["filter[8]"])
        assertEquals("8;9;", fields["xbt"])
        assertEquals("5,2", fields["csv"])
        assertEquals("", fields["102"])
        assertNull(fields["unused"])
    }

    @Test
    fun imdbFormattingIsIndependentOfTheFieldName() {
        val id = assertNotNull(normalizeImdbId("12345"))
        assertEquals("tt0012345", ImdbFormat.FULL.encode(id))
        assertEquals("0012345", ImdbFormat.DIGITS.encode(id))
        val full = SearchRoute("/", "q", CategoryFilter.NONE, imdb = "imdb")
        val digits = SearchRoute("/", "q", CategoryFilter.NONE, imdb = "q", imdbFormat = ImdbFormat.DIGITS)
        val query = TorrentQuery(imdbId = id)
        assertEquals(id, full.parameters(id, emptyList(), query, true)["imdb"])
        assertEquals("0012345", digits.parameters(id, emptyList(), query, true)["q"])
        assertEquals(id, digits.parameters(id, emptyList(), TorrentQuery(id), false)["q"])
    }
    private class ResponseCase(val name: String, val template: String, val valid: String)
}
