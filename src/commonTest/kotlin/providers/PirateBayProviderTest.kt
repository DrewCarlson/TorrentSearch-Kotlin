package torrentsearch.providers

import kotlinx.coroutines.test.runTest
import torrentsearch.models.Category
import torrentsearch.models.Protocol
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class PirateBayProviderTest {

    private val page = """
        [{"id":"101","name":"Example Show S01E02 1080p WEB h264-GRP","info_hash":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA1",
          "leechers":"3","seeders":"12","size":"1500000000","num_files":"2","username":"someone","added":"1798000000",
          "status":"vip","category":"208","imdb":"tt0080339"},
         {"id":"102","name":"Tom & Jerry","info_hash":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA2",
          "leechers":"-1","seeders":"-1","size":"-1","num_files":"0","username":"","added":"0",
          "status":"member","category":"207","imdb":""}]
    """.trimIndent()

    private val empty = """[{"id":"0","name":"No results returned","info_hash":"0000000000000000000000000000000000000000",
        "leechers":"0","seeders":"0","num_files":"0","size":"0","username":"","added":"0","status":"member",
        "category":"0","imdb":"","total_found":"1"}]"""

    // The list of the latest ones has numbers where the search has strings.
    private val latest = """
        [{"id":1,"info_hash":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA1","category":212,"name":"A Show","status":"vip",
          "num_files":2,"size":545651791,"seeders":0,"leechers":0,"username":"a","added":1798328933,"anon":0,"imdb":null},
         {"id":2,"info_hash":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA2","category":303,"name":"Ubuntu","status":"member",
          "num_files":1,"size":5,"seeders":7,"leechers":1,"username":"b","added":1798328000,"anon":0,"imdb":null}]
    """.trimIndent()

    @Test
    fun readsAllFields() = runTest {
        val result = PirateBayProvider(serverWith(page).client).search(TorrentQuery("example show")).success()
        val first = result.torrents[0]
        assertEquals("101", first.id)
        assertEquals("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa1", first.hash)
        assertEquals(1500000000L, first.size)
        assertEquals(12, first.seeds)
        assertEquals(3, first.leechers)
        assertEquals(2, first.fileCount)
        assertEquals("tt0080339", first.imdbId)
        assertEquals("someone", first.uploader)
        assertEquals(true, first.isTrusted)
        assertEquals(Instant.fromEpochSeconds(1798000000), first.publishedAt)
        assertEquals(Category.TV, first.category)
        assertEquals("208", first.providerCategory)
        assertEquals("https://thepiratebay.org/description.php?id=101", first.infoUrl)
        assertEquals(Protocol.TORRENT, first.protocol)
        assertTrue(first.isResolved)
        assertFalse(result.hasMoreResults)
    }

    @Test
    fun unknownValuesAreNull() = runTest {
        val second = PirateBayProvider(serverWith(page).client).search(TorrentQuery("x")).success().torrents[1]
        assertNull(second.size)
        assertNull(second.seeds)
        assertNull(second.leechers)
        assertNull(second.fileCount)
        assertNull(second.imdbId)
        assertNull(second.uploader)
        assertNull(second.publishedAt)
        assertEquals(false, second.isTrusted)
        assertContains(second.magnetUrl.orEmpty(), "&dn=Tom%20%26%20Jerry&tr=")
    }

    @Test
    fun digitsAreSearched() = runTest {
        val server = serverWith(empty)
        val provider = PirateBayProvider(server.client)
        provider.search(TorrentQuery("Example Show", season = 1, episode = 2))
        provider.search(TorrentQuery("1917"))
        provider.search(TorrentQuery(imdbId = "tt0080339"))
        assertEquals(listOf("Example Show S01E02", "1917", "tt0080339"), server.urls.map { it.parameters["q"] })
        assertEquals("https://apibay.org/q.php", server.urls.first().toString().substringBefore('?'))
    }

    @Test
    fun hdAndUhdAreSearched() = runTest {
        val server = serverWith(empty)
        val provider = PirateBayProvider(server.client)
        provider.search(TorrentQuery("a", category = Category.MOVIES))
        provider.search(TorrentQuery("a", category = Category.TV))
        val movies = server.urls[0].parameters["cat"].orEmpty().split(',')
        val shows = server.urls[1].parameters["cat"].orEmpty().split(',')
        assertTrue(movies.containsAll(listOf("201", "207", "211")))
        assertTrue(shows.containsAll(listOf("205", "208", "212")))
    }

    @Test
    fun nothingFoundIsEmpty() = runTest {
        val result = PirateBayProvider(serverWith(empty).client).search(TorrentQuery("a")).success()
        assertTrue(result.torrents.isEmpty())
    }

    @Test
    fun thereIsOnlyOnePage() = runTest {
        val server = serverWith(page)
        val provider = PirateBayProvider(server.client)
        assertTrue(provider.search(TorrentQuery("a", page = 2)).success().torrents.isEmpty())
        assertTrue(provider.latest(page = 2).success().torrents.isEmpty())
        assertTrue(server.requests.isEmpty())
        assertEquals(1, provider.search(TorrentQuery("a", limit = 1)).success().torrents.size)
    }

    @Test
    fun latestIsFilteredByCategory() = runTest {
        val server = serverWith(latest)
        val provider = PirateBayProvider(server.client)
        assertEquals(listOf("A Show", "Ubuntu"), provider.latest().success().torrents.map { it.title })
        assertEquals(listOf("A Show"), provider.latest(Category.TV).success().torrents.map { it.title })
        assertEquals(listOf("A Show"), provider.latest(Category.VIDEO).success().torrents.map { it.title })
        assertEquals(listOf("Ubuntu"), provider.latest(Category.APPS).success().torrents.map { it.title })
        assertTrue(provider.latest(Category.MOVIES).success().torrents.isEmpty())
        assertEquals("https://apibay.org/precompiled/data_top100_recent.json", server.urls.first().toString())
    }
}
