package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import torrentsearch.TestServer
import torrentsearch.models.Category
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class EztvProviderTest {

    private fun torrent(number: Int, title: String, season: Int, episode: Int): String {
        val hash = number.toString().padStart(40, 'b')
        return """{"id":$number,"hash":"$hash","filename":"a.mkv",
            "magnet_url":"magnet:?xt=urn:btih:$hash&dn=a&tr=udp:\/\/tracker.example:80",
            "title":"$title EZTV","imdb_id":"123456","season":"$season","episode":"$episode","small_screenshot":"",
            "seeds":5,"peers":2,"date_released_unix":1798331057,"size_bytes":"1781889112"}"""
    }

    private fun page(total: Int, vararg torrents: String, number: Int = 1) =
        """{"imdb_id":"123456","torrents_count":$total,"limit":100,"page":$number,"torrents":[${torrents.joinToString()}]}"""

    private val empty = """{"imdb_id":"123456","torrents_count":0,"limit":100,"page":1,"torrents":null}"""

    @Test
    fun readsAllFields() = runTest {
        val server = serverWith(page(1, torrent(7, "The Show S01E12 1080p WEB H264-GRP", 1, 12)))
        val result = EztvProvider(server.client).search(TorrentQuery(imdbId = "tt0123456")).success()
        val torrent = result.torrents.single()
        assertEquals("The Show S01E12 1080p WEB H264-GRP", torrent.title)
        assertEquals("7".padStart(40, 'b'), torrent.hash)
        assertTrue(torrent.magnetUrl.orEmpty().endsWith("&tr=udp://tracker.example:80"))
        assertEquals(1781889112L, torrent.size)
        assertEquals(5, torrent.seeds)
        assertEquals(2, torrent.leechers)
        assertEquals("tt0123456", torrent.imdbId)
        assertEquals(1, torrent.season)
        assertEquals(12, torrent.episode)
        assertEquals(Category.TV, torrent.category)
        assertEquals(Instant.fromEpochSeconds(1798331057), torrent.publishedAt)
        assertEquals("https://eztvx.to/ep/7/the-show-s01e12-1080p-web-h264-grp/", torrent.infoUrl)
        assertEquals("0123456", server.urls.single().parameters["imdb_id"])
        assertEquals("https://eztvx.to/api/get-torrents", server.urls.single().toString().substringBefore('?'))
    }

    @Test
    fun zeroIsOnlyANumberWhenTheTitleHasIt() = runTest {
        val body = page(
            3,
            torrent(1, "The Show 2026 12 26 720p", 0, 0),
            torrent(2, "The Show S00E05 Special", 0, 5),
            torrent(3, "The Show S01E00 Chapter 11 480p", 1, 0),
        )
        val torrents = EztvProvider(serverWith(body).client).latest().success().torrents
        assertEquals(listOf(null, 0, 1), torrents.map { it.season })
        assertEquals(listOf(null, 5, 0), torrents.map { it.episode })
    }

    @Test
    fun nothingFoundIsEmpty() = runTest {
        val result = EztvProvider(serverWith(empty).client).search(TorrentQuery(imdbId = "123456")).success()
        assertTrue(result.torrents.isEmpty())
        assertFalse(result.hasMoreResults)
    }

    @Test
    fun episodesAreSearchedOnAllPages() = runTest {
        val server = TestServer { request ->
            val number = request.url.parameters["page"]!!.toInt()
            respond(
                page(
                    250,
                    torrent(number * 10, "The Show S02E0$number 720p", 2, number),
                    torrent(number * 10 + 1, "The Show S01E03 480p", 1, 3),
                    number = number,
                ),
            )
        }
        val provider = EztvProvider(server.client)
        val query = TorrentQuery(imdbId = "tt0123456", season = 2, episode = 3)
        val result = provider.search(query).success()
        assertEquals(listOf("The Show S02E03 720p"), result.torrents.map { it.title })
        assertEquals(listOf("1", "2", "3"), server.urls.map { it.parameters["page"] })
        assertFalse(result.hasMoreResults)
        // The site gets a pause between the pages.
        assertTrue(currentTime in 1..provider.capabilities.minimumDelay.inWholeMilliseconds * 2)

        val season = provider.search(TorrentQuery(imdbId = "tt0123456", season = 2)).success()
        assertEquals(3, season.torrents.size)
    }

    @Test
    fun aFailedPageKeepsWhatWasFoundBefore() = runTest {
        val server = TestServer { request ->
            if (request.url.parameters["page"] == "1") {
                respond(page(250, torrent(1, "The Show S01E01", 1, 1)))
            } else {
                respond("", HttpStatusCode.TooManyRequests)
            }
        }
        val provider = EztvProvider(server.client)
        val found = provider.search(TorrentQuery(imdbId = "tt0123456", season = 1)).success()
        assertEquals(listOf("The Show S01E01"), found.torrents.map { it.title })
        assertTrue(found.hasMoreResults)

        assertIs<ProviderResult.Error.RateLimited>(provider.search(TorrentQuery(imdbId = "tt0123456", season = 2)))
    }

    @Test
    fun dailyShowsAreSearchedByDate() = runTest {
        val body = page(
            2,
            torrent(1, "The Show 2026 12 26 Guest 720p", 0, 0),
            torrent(2, "The Show 2026 12 25 Guest 720p", 0, 0),
        )
        val query = TorrentQuery(imdbId = "tt0123456", airDate = "2026-12-25")
        val result = EztvProvider(serverWith(body).client).search(query).success()
        assertEquals(listOf("The Show 2026 12 25 Guest 720p"), result.torrents.map { it.title })
    }

    @Test
    fun invalidIdsAreNotSent() = runTest {
        // The site would answer with the newest torrents of all shows.
        val server = serverWith(empty)
        listOf(null, "", "tt0", "abc").forEach { id ->
            val result = EztvProvider(server.client).search(TorrentQuery("The Show", imdbId = id))
            assertIs<ProviderResult.Error.InvalidQueryError>(result, "$id")
        }
        assertTrue(server.requests.isEmpty())
    }
}
