package torrentsearch.providers

import io.ktor.http.Url
import kotlinx.coroutines.test.runTest
import torrentsearch.models.Category
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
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

class NzbGeekProviderTest {

    private val config = ProviderConfig(apiKey = "test-key")

    private val item = """
        <item><title>Example.Show.S01E02.1080p.WEB.H264-GRP</title>
        <guid isPermaLink="true">https://nzbgeek.info/geekseek.php?guid=0123456789abcdef</guid>
        <link>https://api.nzbgeek.info/api?t=get&amp;id=0123456789abcdef&amp;apikey=test-key</link>
        <comments>https://nzbgeek.info/geekseek.php?guid=0123456789abcdef#comments</comments>
        <pubDate>Sun, 27 Dec 2026 10:15:00 +0000</pubDate><category>TV > HD</category>
        <description>Example.Show</description>
        <enclosure url="https://api.nzbgeek.info/api?t=get&amp;id=0123456789abcdef&amp;apikey=test-key" length="1600000000" type="application/x-nzb"/>
        <newznab:attr name="category" value="5000"/><newznab:attr name="category" value="5040"/>
        <newznab:attr name="size" value="1500000000"/><newznab:attr name="guid" value="0123456789abcdef"/>
        <newznab:attr name="files" value="42"/><newznab:attr name="poster" value="someone &lt;a@example.org&gt;"/>
        <newznab:attr name="season" value="S01"/><newznab:attr name="episode" value="E02"/>
        <newznab:attr name="tvdbid" value="12345"/><newznab:attr name="imdb" value="0080339"/>
        <newznab:attr name="grabs" value="77"/><newznab:attr name="password" value="0"/>
        <newznab:attr name="usenetdate" value="Sat, 26 Dec 2026 23:00:00 +0000"/></item>"""

    private fun feed(vararg items: String, total: Int? = items.size) = """<?xml version="1.0" encoding="utf-8"?>
        <rss version="2.0" xmlns:newznab="urn:newznab:test"><channel><title>api</title>
        ${total?.let {
        """<newznab:response offset="0" total="$it"/>"""
    }.orEmpty()}${items.joinToString("")}</channel></rss>"""

    @Test
    fun readsAllFields() = runTest {
        val provider = nzbGeek.create(serverWith(feed(item)).client, config = config)
        val result = provider.search(TorrentQuery("example")).success().torrents.single()
        assertEquals(Protocol.USENET, provider.protocol)
        assertEquals(Protocol.USENET, result.protocol)
        assertEquals("Example.Show.S01E02.1080p.WEB.H264-GRP", result.title)
        assertEquals("https://api.nzbgeek.info/api?t=get&id=0123456789abcdef&apikey=test-key", result.nzbUrl)
        assertNull(result.magnetUrl)
        assertNull(result.hash)
        assertNull(result.seeds)
        assertNull(result.leechers)
        assertTrue(result.isResolved)
        assertEquals("0123456789abcdef", result.id)
        assertEquals(1500000000L, result.size)
        assertEquals(Instant.parse("2026-12-26T23:00:00Z"), result.publishedAt)
        assertEquals(77, result.grabs)
        assertEquals(42, result.fileCount)
        assertEquals("someone <a@example.org>", result.uploader)
        assertEquals(Category.TV, result.category)
        assertEquals("5040", result.providerCategory)
        assertEquals("tt0080339", result.imdbId)
        assertEquals(12345, result.tvdbId)
        assertEquals(1, result.season)
        assertEquals(2, result.episode)
        assertEquals(false, result.hasPassword)
        assertEquals("https://nzbgeek.info/geekseek.php?guid=0123456789abcdef", result.infoUrl)
        assertFalse("test-key" in result.toString())
    }

    @Test
    fun missingValuesAreNull() = runTest {
        val small = "<item><title>A</title><link>https://api.nzbgeek.info/api?t=get&amp;id=1</link></item>"
        val result = nzbGeek.create(serverWith(feed(small)).client, config = config)
            .search(TorrentQuery("a")).success().torrents.single()
        assertEquals("https://api.nzbgeek.info/api?t=get&id=1", result.nzbUrl)
        listOf(
            result.size,
            result.publishedAt,
            result.grabs,
            result.category,
            result.season,
            result.hasPassword,
            result.id,
        )
            .forEach(::assertNull)
    }

    private suspend fun requestFor(query: TorrentQuery): Url {
        val server = serverWith(feed())
        nzbGeek.create(server.client, config = config).search(query).success()
        return server.urls.single()
    }

    @Test
    fun textIsEncodedOnce() = runTest {
        val url = requestFor(TorrentQuery("Tom & Jerry"))
        assertEquals("Tom & Jerry", url.parameters["q"])
        assertEquals("search", url.parameters["t"])
        assertNull(url.parameters["cat"])
        assertEquals("test-key", url.parameters["apikey"])
        assertEquals("https://api.nzbgeek.info/api", url.toString().substringBefore('?'))
    }

    @Test
    fun episodesAreSearchedByIdOrText() = runTest {
        val byId = requestFor(
            TorrentQuery("Show", tvdbId = 5, season = 0, episode = 2, category = Category.TV),
        ).parameters
        assertEquals(
            listOf("tvsearch", "5", "00", "2", null),
            listOf("t", "tvdbid", "season", "ep", "q").map {
                byId[it]
            },
        )
        assertContains(byId["cat"].orEmpty().split(','), "5045")
        val byText = requestFor(TorrentQuery("Show", season = 1)).parameters
        assertEquals(listOf("tvsearch", "Show", "1", null), listOf("t", "q", "season", "ep").map { byText[it] })
        val byDate = requestFor(TorrentQuery("Show", airDate = "2026-12-27")).parameters
        assertEquals(listOf("tvsearch", "2026", "12/27"), listOf("t", "season", "ep").map { byDate[it] })
    }

    @Test
    fun moviesAreSearchedByIdOrText() = runTest {
        val byId = requestFor(TorrentQuery("Sintel", imdbId = "tt1727587", category = Category.MOVIES)).parameters
        assertEquals(listOf("movie", "1727587", null), listOf("t", "imdbid", "q").map { byId[it] })
        val byText = requestFor(TorrentQuery("Sintel", year = 2010, category = Category.MOVIES)).parameters
        assertEquals(listOf("movie", "Sintel 2010"), listOf("t", "q").map { byText[it] })
    }

    @Test
    fun limitAndPageAreSent() = runTest {
        val url = requestFor(TorrentQuery("a", limit = 25, page = 3))
        assertEquals("25", url.parameters["limit"])
        assertEquals("50", url.parameters["offset"])

        val provider = nzbGeek.create(serverWith(feed(item, total = 101)).client, config = config)
        assertTrue(provider.latest(Category.MOVIES, page = 1).success().hasMoreResults)
        assertFalse(provider.latest(Category.MOVIES, page = 2).success().hasMoreResults)
    }

    @Test
    fun latestHasNoText() = runTest {
        val server = serverWith(feed(item))
        nzbGeek.create(server.client, config = config).latest(Category.ANIME).success()
        val parameters = server.urls.single().parameters
        assertNull(parameters["q"])
        assertEquals("5070", parameters["cat"])
    }

    @Test
    fun errorsWithStatus200AreFound() = runTest {
        suspend fun errorOf(code: Int, text: String): ProviderResult {
            val server = serverWith("""<?xml version="1.0"?><error code="$code" description="$text"/>""")
            return nzbGeek.create(server.client, config = config).search(TorrentQuery("a"))
        }
        assertIs<ProviderResult.Error.LoginRefused>(errorOf(100, "Incorrect user credentials"))
        assertIs<ProviderResult.Error.LoginRefused>(errorOf(102, "Empty API Key"))
        assertIs<ProviderResult.Error.RateLimited>(errorOf(500, "Request limit reached"))
        assertIs<ProviderResult.Error.RateLimited>(errorOf(100, "Daily request limit reached"))
        assertIs<ProviderResult.Error.InvalidQueryError>(errorOf(201, "Incorrect parameter"))
        val other = assertIs<ProviderResult.Error.RequestError>(errorOf(900, "Problem with test-key"))
        assertEquals("nzbgeek answered: Problem with ***", other.message)
    }

    @Test
    fun keyIsRequired() = runTest {
        val server = serverWith(feed(item))
        val provider = nzbGeek.create(server.client)
        assertIs<ProviderResult.Error.LoginRefused>(provider.search(TorrentQuery("a")))
        assertTrue(server.requests.isEmpty())
        provider.enable("later-key")
        assertEquals(1, provider.search(TorrentQuery("a")).success().torrents.size)
        assertEquals("later-key", server.urls.single().parameters["apikey"])
    }

    @Test
    fun nothingToSearchForIsRefused() = runTest {
        val provider = nzbGeek.create(serverWith(feed()).client, config = config)
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.search(TorrentQuery()))
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.search(TorrentQuery(season = 1)))
        // The site only knows the imdb.com ids of movies.
        val show = TorrentQuery(imdbId = "tt0080339", category = Category.TV)
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.search(show))
        assertTrue(provider.search(TorrentQuery("zzz")).success().torrents.isEmpty())
    }
}
