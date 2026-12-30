package torrentsearch.providers

import kotlinx.coroutines.test.runTest
import torrentsearch.models.Category
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

internal const val NYAA_EMPTY_PAGE = """<!DOCTYPE html><html><head><title>zzz :: Nyaa</title></head><body>
<div class="container"><h3>No results found</h3></div></body></html>"""

class NyaaProviderTest {

    private fun row(id: Int, kind: String, category: String, comments: String, size: String, links: String) = """
        <tr class="$kind">
          <td><a href="/?c=$category" title="Anime"><img src="/static/$category.png" class="category-icon"></a></td>
          <td colspan="2">$comments<a href="/view/$id" title="[Group] Big Buck Bunny &amp; Friends - 0$id [1080p]">[Group] Big Buck…</a></td>
          <td class="text-center">$links</td>
          <td class="text-center">$size</td>
          <td class="text-center" data-timestamp="1798000000">2026-12-23 04:26</td>
          <td class="text-center">1,204</td><td class="text-center">17</td><td class="text-center">9876</td>
        </tr>"""

    private fun page(vararg rows: String, info: String = "Displaying results 1-75 out of 1,000 results.") = """
        <!DOCTYPE html><html><head><title>bunny :: Nyaa</title></head><body>
        <div class="table-responsive"><table class="table table-bordered table-hover table-striped torrent-list">
        <thead><tr><th>Category</th><th>Name</th></tr></thead><tbody>${rows.joinToString("")}</tbody></table></div>
        <div class="center"><ul class="pagination"><li class="active"><a href="#">1</a></li></ul>
        <div class="pagination-page-info">$info<br>Please refine your search.</div></div></body></html>"""

    private val hash = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c"
    private val file = """<a href="/download/1.torrent"><i class="fa fa-download"></i></a>"""
    private val magnet =
        """<a href="magnet:?xt=urn:btih:$hash&amp;dn=Bunny&amp;tr=udp"><i class="fa fa-magnet"></i></a>"""
    private val comments = """<a href="/view/1#comments" class="comments" title="3 comments"><i></i>3</a>"""

    @Test
    fun readsAllFields() = runTest {
        val server = serverWith(page(row(1, "success", "1_2", comments, "1,023.4 MiB", file + magnet)))
        val result = NyaaProvider(server.client).search(TorrentQuery("bunny")).success()
        val torrent = result.torrents.single()
        assertEquals("1", torrent.id)
        assertEquals("[Group] Big Buck Bunny & Friends - 01 [1080p]", torrent.title)
        assertEquals(hash, torrent.hash)
        assertEquals("magnet:?xt=urn:btih:$hash&dn=Bunny&tr=udp", torrent.magnetUrl)
        assertEquals("https://nyaa.si/download/1.torrent", torrent.torrentUrl)
        assertEquals("https://nyaa.si/view/1", torrent.infoUrl)
        assertEquals(1_073_112_678L, torrent.size)
        assertEquals(1204, torrent.seeds)
        assertEquals(17, torrent.leechers)
        assertEquals(9876, torrent.grabs)
        assertEquals(Instant.fromEpochSeconds(1798000000), torrent.publishedAt)
        assertEquals(Category.ANIME, torrent.category)
        assertEquals("1_2", torrent.providerCategory)
        assertEquals(true, torrent.isTrusted)
        assertEquals(1000, result.totalTorrents)
        assertTrue(result.hasMoreResults)
    }

    @Test
    fun oneUnreadableValueDoesNotLoseThePage() = runTest {
        val server = serverWith(
            page(
                row(1, "default", "1_2", "", "unknown", file + magnet),
                row(2, "danger", "9_9", "", "2 GiB", file),
                "<tr><td colspan=\"8\">An ad</td></tr>",
            ),
        )
        val torrents = NyaaProvider(server.client).search(TorrentQuery("bunny")).success().torrents
        assertEquals(2, torrents.size)
        assertNull(torrents[0].size)
        assertEquals(false, torrents[0].isTrusted)
        assertNull(torrents[1].category)
        assertNull(torrents[1].magnetUrl)
        assertNull(torrents[1].hash)
        assertTrue(torrents[1].isResolved)
    }

    @Test
    fun theLastPageHasNoMoreResults() = runTest {
        val body =
            page(row(1, "default", "1_2", "", "1 GiB", magnet), info = "Displaying results 76-76 out of 76 results.")
        val provider = NyaaProvider(serverWith(body).client)
        assertTrue(provider.search(TorrentQuery("bunny", page = 1)).success().hasMoreResults)
        assertFalse(provider.search(TorrentQuery("bunny", page = 2)).success().hasMoreResults)
    }

    @Test
    fun nothingFoundIsEmpty() = runTest {
        val result = NyaaProvider(serverWith(NYAA_EMPTY_PAGE).client).search(TorrentQuery("zzz")).success()
        assertTrue(result.torrents.isEmpty())
        assertFalse(result.hasMoreResults)
    }

    @Test
    fun sendsTextCategoryAndPage() = runTest {
        val server = serverWith(NYAA_EMPTY_PAGE)
        val provider = NyaaProvider(server.client)
        provider.search(TorrentQuery("Show", category = Category.ANIME, season = 1, episode = 2, page = 3))
        provider.latest(Category.BOOKS, page = 2)
        val urls = server.urls
        val search = urls[0]
        val latest = urls[1]
        assertEquals("Show S01E02", search.parameters["q"])
        assertEquals("1_0", search.parameters["c"])
        assertEquals("3", search.parameters["p"])
        assertNull(latest.parameters["q"])
        assertEquals("3_0", latest.parameters["c"])
        assertEquals("2", latest.parameters["p"])
    }
}
