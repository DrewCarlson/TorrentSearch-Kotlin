package torrentsearch.providers

import kotlinx.coroutines.test.runTest
import torrentsearch.models.Category
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class YtsProviderTest {

    private fun page(count: Int = 1) = """{"status":"ok","status_message":"Query was successful","data":{
        "movie_count":$count,"limit":50,"page_number":1,"movies":[{"id":62245,
        "url":"https:\/\/yts.example\/movies\/sintel-2010","imdb_code":"tt1727587","title":"Sintel",
        "title_long":"Sintel (2010)","year":2010,"torrents":[
        {"url":"https:\/\/yts.example\/torrent\/download\/A1","hash":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA1",
         "quality":"720p","type":"bluray","is_repack":"0","video_codec":"x264","bit_depth":"8","audio_channels":"2.0",
         "seeds":40,"peers":12,"size":"136.52 MB","size_bytes":143151596,"date_uploaded_unix":1718441309},
        {"url":"https:\/\/yts.example\/torrent\/download\/A2","hash":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA2",
         "quality":"2160p","type":"web","is_repack":"1","video_codec":"x265","bit_depth":"10","audio_channels":"5.1",
         "size":"1.5 GB"}]}]},"@meta":{"api_version":2}}"""

    private val empty = """{"status":"ok","status_message":"Query was successful",
        "data":{"movie_count":0,"limit":20,"page_number":1},"@meta":{"api_version":2}}"""

    @Test
    fun readsAllFields() = runTest {
        val result = YtsProvider(serverWith(page()).client).search(TorrentQuery("sintel")).success()
        val first = result.torrents[0]
        val second = result.torrents[1]
        assertEquals("Sintel (2010) 720p BluRay x264 2.0-YTS", first.title)
        assertEquals("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa1", first.hash)
        assertEquals(143151596L, first.size)
        assertEquals(40, first.seeds)
        assertEquals(12, first.leechers)
        assertEquals("tt1727587", first.imdbId)
        assertEquals(2010, first.year)
        assertEquals(Category.MOVIES, first.category)
        assertEquals(Instant.fromEpochSeconds(1718441309), first.publishedAt)
        assertEquals("https://yts.example/movies/sintel-2010", first.infoUrl)
        assertEquals("https://yts.example/torrent/download/A1", first.torrentUrl)
        assertEquals("Sintel (2010) REPACK 2160p WEB x265 10bit 5.1-YTS", second.title)
        assertEquals(1610612736L, second.size)
        assertNull(second.seeds)
        assertNull(second.publishedAt)
        assertFalse(result.hasMoreResults)
    }

    @Test
    fun nothingFoundIsEmpty() = runTest {
        val result = YtsProvider(serverWith(empty).client).search(TorrentQuery("a")).success()
        assertTrue(result.torrents.isEmpty())
        assertFalse(result.hasMoreResults)
    }

    @Test
    fun idsAreSearchedAndChecked() = runTest {
        val server = serverWith(page())
        val provider = YtsProvider(server.client)
        assertEquals(2, provider.search(TorrentQuery("Sintel", imdbId = "tt1727587")).success().torrents.size)
        assertEquals(0, provider.search(TorrentQuery(imdbId = "tt0000001")).success().torrents.size)
        assertEquals(listOf("tt1727587", "tt0000001"), server.urls.map { it.parameters["query_term"] })
    }

    @Test
    fun yearIsChecked() = runTest {
        val provider = YtsProvider(serverWith(page()).client)
        assertEquals(2, provider.search(TorrentQuery("Sintel", year = 2010)).success().torrents.size)
        assertEquals(0, provider.search(TorrentQuery("Sintel", year = 2011)).success().torrents.size)
    }

    @Test
    fun latestHasPages() = runTest {
        val server = serverWith(page(count = 101))
        val provider = YtsProvider(server.client)
        assertTrue(provider.latest(Category.MOVIES, page = 2).success().hasMoreResults)
        assertFalse(provider.latest(Category.MOVIES, page = 3).success().hasMoreResults)
        val parameters = server.urls.first().parameters
        assertNull(parameters["query_term"])
        assertEquals("date_added", parameters["sort_by"])
        assertEquals("50", parameters["limit"])
        assertEquals("2", parameters["page"])
        assertEquals(
            "https://movies-api.accel.li/api/v2/list_movies.json",
            server.urls.first().toString().substringBefore('?'),
        )
    }

    @Test
    fun errorsOfTheSiteAreReported() = runTest {
        val body = """{"status":"error","status_message":"Query failed","data":null}"""
        val error = YtsProvider(serverWith(body).client).search(TorrentQuery("a"))
        assertContains(assertIs<ProviderResult.Error.UnexpectedPage>(error).message.orEmpty(), "Query failed")
    }

    @Test
    fun showsAreRefused() = runTest {
        val result = YtsProvider(serverWith(page()).client).search(TorrentQuery("a", season = 1))
        assertIs<ProviderResult.Error.InvalidQueryError>(result)
    }
}
