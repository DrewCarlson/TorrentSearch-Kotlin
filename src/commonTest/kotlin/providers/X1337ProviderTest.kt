package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import torrentsearch.CHALLENGE_PAGE
import torrentsearch.OTHER_PAGE
import torrentsearch.TestServer
import torrentsearch.models.Category
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class X1337ProviderTest {

    private fun row(id: Int, slug: String, title: String, size: String = "1.4 GB", date: String = "Oct. 19th '21") = """
        <tr><td class="coll-1 name"><a href="/sub/41/0/" class="icon"><i class="flaticon-hd"></i></a>
        <a href="/torrent/$id/$slug/">$title</a><span class="comments"><i class="flaticon-message"></i>2</span></td>
        <td class="coll-2 seeds">120</td><td class="coll-3 leeches">14</td><td class="coll-date">$date</td>
        <td class="coll-4 size mob-uploader">$size<span class="seeds">120</span></td>
        <td class="coll-5 uploader"><a href="/user/someone/">someone</a></td></tr>"""

    private fun page(vararg rows: String, last: Int? = 7) = """
        <!DOCTYPE html><html><head><title>Torrent Search</title></head><body>
        <div class="box-info-detail inner-table"><div class="table-list-wrap">
        <table class="table-list table table-responsive table-striped"><thead><tr><th class="coll-1 name">name</th></tr></thead>
        <tbody>${rows.joinToString("")}</tbody></table></div>
        <div class="pagination"><ul><li class="active"><a href="/search/a/1/">1</a></li>
        ${last?.let {
        """<li class="last"><a href="/search/a/$it/">Last</a></li>"""
    }.orEmpty()}</ul></div></div></body></html>"""

    private val empty = """<!DOCTYPE html><html><head><title>Torrent Search</title></head><body>
        <div class="box-info-detail"><p>No results were returned. Please refine your search.</p></div></body></html>"""

    private val hash = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c"

    private fun details(name: String) = """<!DOCTYPE html><html><body><div class="torrent-detail-page">
        <ul class="dropdown-menu"><li><a href="magnet:?xt=urn:btih:${hash.uppercase()}&amp;dn=$name&amp;tr=udp">Magnet</a></li></ul>
        <ul class="list"><li><strong>Category</strong> <span>TV</span></li><li><strong>Type</strong> <span>HD</span></li>
        <li><strong>Total size</strong> <span>1.4 GB</span></li>
        <li><strong>Uploaded By</strong> <span><a href="/user/someone/">someone</a></span></li></ul>
        <ul class="list"><li><strong>Downloads</strong> <span>4321</span></li></ul>
        <div class="infohash-box"><p><strong>Infohash :</strong> <span>${hash.uppercase()}</span></p></div></div></body></html>"""

    @Test
    fun readsAllFields() = runTest {
        val server = serverWith(page(row(5, "Example-Show-S01E02-1080p", "Example Show S01E02 1080p")))
        val result = X1337Provider(server.client).search(TorrentQuery("example", category = Category.TV)).success()
        val torrent = result.torrents.single()
        assertEquals("5", torrent.id)
        assertEquals("Example Show S01E02 1080p", torrent.title)
        assertEquals(1503238553L, torrent.size)
        assertEquals(120, torrent.seeds)
        assertEquals(14, torrent.leechers)
        assertEquals(Category.TV, torrent.category)
        assertEquals("41", torrent.providerCategory)
        assertEquals(Instant.parse("2021-10-19T00:00:00Z"), torrent.publishedAt)
        assertEquals("https://1337x.to/torrent/5/Example-Show-S01E02-1080p/", torrent.infoUrl)
        assertFalse(torrent.isResolved)
        assertTrue(result.requiresResolution)
        assertTrue(result.hasMoreResults)
    }

    @Test
    fun oneUnreadableSizeDoesNotLoseThePage() = runTest {
        val body =
            page(
                row(5, "A-B", "A B", size = "?", date = "soon"),
                row(6, "C-D", "C D", size = "1,023.4 MB"),
                last = null,
            )
        val result = X1337Provider(serverWith(body).client).search(TorrentQuery("a")).success()
        assertEquals(listOf(null, 1_073_112_678L), result.torrents.map { it.size })
        assertNull(result.torrents[0].publishedAt)
        assertNull(result.torrents[0].category)
        assertFalse(result.hasMoreResults)
    }

    @Test
    fun nothingFoundIsEmpty() = runTest {
        assertTrue(X1337Provider(serverWith(empty).client).search(TorrentQuery("zzz")).success().torrents.isEmpty())
    }

    @Test
    fun pathsHaveTextCategoryAndPage() = runTest {
        val server = serverWith(empty)
        val provider = X1337Provider(server.client)
        provider.search(TorrentQuery("AC/DC live"))
        provider.search(TorrentQuery("Show", category = Category.TV, season = 1, episode = 2, page = 2))
        provider.latest(Category.MOVIES, page = 3)
        assertEquals(
            listOf("/search/AC%20DC%20live/1/", "/category-search/Show%20S01E02/TV/2/", "/cat/Movies/3/"),
            server.urls.map { it.encodedPath },
        )
        assertIs<ProviderResult.Error.InvalidQueryError>(provider.latest(Category.ALL))
    }

    @Test
    fun cutTitlesAreCompletedFromTheLink() {
        assertEquals(
            "Example.Show.S01E02.The.One.With.1080p.WEB.H264-GRP",
            completeTitle("Example.Show.S01E02.The.One.Wi...", "Example-Show-S01E02-The-One-With-1080p-WEB-H264-GRP"),
        )
        assertEquals(
            "Example Movie (2024) 1080p BluRay-GRP",
            completeTitle("Example Movie (2024) ...", "Example-Movie-2024-1080p-BluRay-GRP"),
        )
        assertEquals("Complete Title", completeTitle("Complete Title", "Complete-Title-Else"))
        assertEquals("Another Na...", completeTitle("Another Na...", "Something-Else-Entirely"))
    }

    @Test
    fun readsDatesOfAnyAge() {
        val now = Instant.parse("2026-01-02T08:00:00Z")
        assertEquals(Instant.parse("2021-10-19T00:00:00Z"), parse1337xDate("Oct. 19th '21", now))
        assertEquals(Instant.parse("2026-01-01T22:00:00Z"), parse1337xDate("10pm Jan. 1st", now))
        assertEquals(Instant.parse("2025-12-26T00:00:00Z"), parse1337xDate("12am Dec. 26th", now))
        assertEquals(Instant.parse("2026-01-02T07:05:00Z"), parse1337xDate("7:05am", now))
        assertEquals(Instant.parse("2026-01-01T21:05:00Z"), parse1337xDate("9:05pm", now))
        assertNull(parse1337xDate("Feb. 31st '21", now))
        assertNull(parse1337xDate("", now))
    }

    private val unresolved = TorrentDescription(
        provider = "1337x",
        title = "Example Show S01E02 WEB DL-GRP",
        infoUrl = "https://1337x.st/torrent/5/Example-Show/",
    )

    @Test
    fun resolveLoadsTheMagnetLink() = runTest {
        val server = serverWith(details("Example.Show.S01E02.WEB-DL-GRP"))
        val provider = X1337Provider(server.client)
        val result = assertIs<ResolveResult.Success>(provider.resolve(listOf(unresolved, unresolved)))
        val torrent = result.torrents.first()
        assertTrue(torrent.isResolved)
        assertEquals(hash, torrent.hash)
        assertEquals("Example.Show.S01E02.WEB-DL-GRP", torrent.title)
        assertEquals(Category.TV, torrent.category)
        assertEquals(1503238553L, torrent.size)
        assertEquals(4321, torrent.grabs)
        assertEquals("someone", torrent.uploader)
        // The address of the provider counts, not the one of an older search.
        assertEquals("https://1337x.to/torrent/5/Example-Show/", server.urls.first().toString())
        assertEquals(0L, currentTime)
        assertEquals(listOf(torrent, torrent), result.torrents)
        // Nothing is left to do for these.
        assertEquals(result, provider.resolve(result.torrents))
        assertEquals(1, server.requests.size)
    }

    @Test
    fun resolveReportsProblems() = runTest {
        val blocked = TestServer { respond(CHALLENGE_PAGE, HttpStatusCode.Forbidden) }
        val error = X1337Provider(blocked.client).resolve(listOf(unresolved, unresolved))
        assertIs<ProviderResult.Error.Blocked>(assertIs<ResolveResult.Error.ProviderError>(error).error)
        assertEquals(1, blocked.requests.size)

        val server = TestServer { request ->
            if ("/6/" in request.url.encodedPath) respond("", HttpStatusCode.NotFound) else respond(details("Other"))
        }
        val deleted = unresolved.toBuilder().apply { infoUrl = "https://1337x.to/torrent/6/Example-Show/" }.build()
        val partly = assertIs<ResolveResult.Error.ProviderError>(
            X1337Provider(server.client).resolve(
                listOf(
                    deleted,
                    unresolved,
                    unresolved.toBuilder().apply {
                        infoUrl =
                            null
                    }.build(),
                ),
            ),
        )
        assertEquals(listOf(unresolved.title), partly.torrents.map { it.title })

        val changed = X1337Provider(serverWith(OTHER_PAGE).client).resolve(listOf(unresolved))
        assertIs<ProviderResult.Error.UnexpectedPage>(assertIs<ResolveResult.Error.ProviderError>(changed).error)
    }
}
