package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class WebSitesTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"
    private val magnet = "magnet:?xt=urn:btih:$hash"
    private val action = "<a href='$magnet'>Get</a>"
    private val entry = "<a href='/post/7'>Example</a>"
    private val article = "<article><h2 class='entry-title'>$entry</h2></article>"
    private val torrent = "<a href='/torrent/7'>Example</a>"
    private val file = "<a href='/download/7'>Get</a>"
    private val config = ProviderConfig(cookies = listOf("sid=user"))

    private fun table(cells: String, attributes: String = "", row: String = "") =
        "<table $attributes><tbody><tr $row>$cells</tr></tbody></table>"

    private fun checkSite(
        name: String,
        route: String,
        html: String,
        detail: String? = null,
        download: String? = null,
        secondPath: String? = null,
    ) = runTest {
        var calls = 0
        val server = TestServer { respond(if (calls++ == 0) html else checkNotNull(detail)) }
        val provider = BuiltInProviders.create(name, server.client, config)
        val result = provider.search(TorrentQuery("Example", category = Category.ALL)).success()
        val url = server.urls.single()
        assertContains(url.toString(), route)
        assertEquals(detail != null, result.requiresResolution)
        val item = result.torrents.single()
        assertEquals("Example", item.title)
        assertEquals(detail == null, item.isResolved)
        val ready = if (detail != null) {
            val resolved = provider.resolve(listOf(item)).torrents.single()
            assertEquals(2, server.urls.size)
            if (secondPath != null) assertContains(server.urls.last().toString(), secondPath)
            resolved
        } else {
            item
        }
        if (download == null) {
            assertEquals(hash, ready.hash)
            assertTrue(ready.magnetUrl.orEmpty().startsWith(magnet, ignoreCase = true))
        } else {
            val request = assertNotNull(provider.downloadRequest(ready))
            assertTrue(request.url.endsWith(download), request.url)
            if (provider.name == "crnaberza") assertEquals("sid=user", request.headers[HttpHeaders.Cookie])
        }
    }

    @Test
    fun cyrillicSitesEncodeQueriesAndDecodePageBytes() = runTest {
        val pages = mapOf(
            "bigfangroup" to table("<td><a href='details.php?id=7'>Я</a></td>"),
            "megapeer" to table("<td><a href='/torrent/7'>Я</a>$file</td>", row = "class='table_fon'"),
            "pctorrent" to "<div class='dshort'><div class='d3-title'><a href='/7'>Я</a></div></div>",
        )
        pages.forEachEntry { name, page ->
            val bytes = page.substringBefore("Я").encodeToByteArray() + byteArrayOf(0xdf.toByte()) +
                page.substringAfter("Я").encodeToByteArray()
            val server = TestServer { respond(bytes) }
            val provider = BuiltInProviders.create(name, server.client)
            val item = provider.search(TorrentQuery("Я")).success().torrents.single()
            assertEquals("Я", item.title)
            assertContains(server.urls.single().encodedQuery, "=%DF")
        }
    }

    @Test
    fun aniDexParsesStatsAndFiltersCategories() = runTest {
        val server =
            serverWith(
                "<div id='content'>" + table(
                    """
            <td></td><td></td><td><a href='/7'><span title='Example'>Ex</span></a>$action</td>
            <td></td><td></td><td></td><td>2 GiB</td><td title='2026-12-27 10:15:00 UTC'></td>
            <td>27</td><td>3</td><td>1,120</td>
        """,
                ) + "</div>",
            )
        val provider = BuiltInProviders.create("anidex", server.client)
        val item = provider.search(TorrentQuery("Example", Category.ANIME)).success().torrents.single()
        assertEquals("1,2,3,4,5", server.urls.single().parameters["id"])
        assertEquals(2147483648L, item.size)
        assertEquals(27, item.seeds)
        assertEquals(3, item.leechers)
        assertEquals(1120, item.grabs)
        assertEquals("2026-12-27T10:15:00Z", item.publishedAt.toString())
    }

    @Test fun crackingPatching() = checkSite(
        "crackingpatching",
        "s=Example",
        "<article class='post-entry'><h2>$entry</h2></article>",
        action,
    )

    @Test fun crnaBerza() = checkSite(
        "crnaberza2fa",
        "search=Example",
        table("<td><a href='/td/7' title='Example'>Ex</a>$file</td>", "class='min-w-full'"),
        download = "/download/7",
    )

    @Test fun ebookBay() = checkSite(
        "ebookbay",
        "s=Example",
        """<div id="content"><div class="poststuff"><div class="postname">$entry</div></div>
           <div class="entry"><a class="detail" href="/book/1"></a><a class="download"></a></div></div>""",
        table("<td>Info Hash:</td><td>$hash</td>"),
    )

    @Test fun macTorrents() = checkSite(
        "mactorrentsdownload",
        "s=Example",
        "<article id='post-7' class='type-post'><a href='/post/7' title='Example'>Short</a></article>",
        "<a class='download-btn' href='/7.torrent'>Get</a>",
        "/7.torrent",
    )

    @Test fun pluginTorrent() = checkSite("plugintorrent", "s=Example", article, action)

    @Test fun vstorrent() = checkSite("vstorrent", "orderby=date", article, action)

    @Test fun pornRips() = checkSite("pornrips", "s=Example", article, "<a href='/torrents/7'></a>", "/torrents/7")

    @Test fun vstTorrents() = checkSite(
        "vsttorrents",
        "s=Example",
        article,
        "<a class='wp-block-button__link' href='/get?file=%2F7.torrent'></a>",
        "/7.torrent",
    )

    @Test fun catTorrent() = checkSite(
        "catorrent",
        "story=Example",
        "<div class='short_game_search'><div class='short_game_title'><a href='/7.html'>Example</a></div></div>",
        "<a href='/index.php?do=download&amp;id=7'></a>",
        "/index.php?do=download&id=7",
    )

    @Test fun pcTorrent() = checkSite(
        "pctorrent",
        "story=Example",
        "<div class='dshort'><div class='d3-title'>$entry</div></div>",
        "<a href='/engine/download.php?id=7'></a>",
        "/engine/download.php?id=7",
    )

    @Test fun proPorno() = checkSite(
        "proporno",
        "story=Example",
        "<div class='goods-777'><div class='news_text'>$entry</div></div>",
        action,
    )

    @Test fun selezen() = checkSite(
        "selezen",
        "story=Example",
        "<div class='card'><a href='/post'><h4>Example</h4></a></div>",
        action,
    )

    @Test fun sosulki() = checkSite(
        "sosulki",
        "story=Example",
        table("<td class='titlelast'>$entry</td>", row = "class='fr_viewn_in'"),
        action,
    )

    @Test fun bigFanGroup() = checkSite(
        "bigfangroup",
        "search=Example",
        table("<td><a href='details.php?id=7'>Example</a></td>"),
        download = "/download.php?id=7",
    )

    @Test fun megaPeer() = checkSite(
        "megapeer",
        "search=Example",
        table("<td>$torrent$file</td>", row = "class='table_fon'"),
        download = "/download/7",
    )

    @Test fun zeroMagnet() = checkSite("0magnet", "q=Example", table("<td>$entry</td>"), action)

    @Test fun bt52() = checkSite(
        "52bt",
        "/search-Example-0-2-1.html",
        "<article class='resource-card'><a href='/hash/$hash'>Example</a></article>",
    )

    @Test fun acgRip() = checkSite(
        "acgrip",
        "term=Example",
        table("<td class='title'><span class='title'>$entry</span></td><td class='action'>$file</td>"),
        download = "/download/7",
    )

    @Test fun aniSource() = checkSite(
        "anisource",
        "search=Example",
        "<div class='item1'><a href='/showprofile/$hash'>Example</a></div>",
    )

    @Test fun blueRoms() = checkSite(
        "blueroms",
        "q=Example",
        """<div class="row"><div class="col-xs-12"><h4 class="card-title">$entry</h4>
           <div class="card-footer"><a href="/game/7"></a></div></div></div>""",
        action,
        secondPath = "/game/7",
    )

    @Test fun etree() = checkSite(
        "btetree",
        "searchzzzz=Example",
        table(
            "<td><a class='details_link' href='/7'>Example</a><a href='download.php?id=7'></a></td>",
            "bgcolor='#CCCCCC'",
        ),
        download = "/download.php?id=7",
    )

    @Test fun btDirectory() = checkSite(
        "btdirectory",
        "name=Example",
        "<article class='item'><h4><a href='/en/hash/$hash'>Example</a></h4></article>",
    )

    @Test fun daMagnet() = checkSite("damagnet", "q=Example", table("<td>$entry</td>", "class='table-striped'"), action)

    @Test fun dmhy() = checkSite(
        "dmhy",
        "keyword=Example",
        table("<td><a href='/topics/view/7'>Example</a>$action</td>"),
    )

    @Test fun eHentai() = checkSite(
        "ehentai",
        "search=Example",
        table("<td><a href='/g/7'>Gallery</a><a href='/gallerytorrents.php?gid=7'>Example</a></td>", "class='itg'"),
        "<a href='/get/7'></a>",
        "/get/7",
        "/gallerytorrents.php?gid=7",
    )

    @Test fun extraTorrent() = checkSite(
        "extratorrent-st",
        "search=Example",
        table("<td>$torrent$action</td>", row = "class='tlr'"),
    )

    @Test fun fileMood() = checkSite("filemood", "q=Example", table("<td><a href='/view/$hash'>Example</a></td>"))

    private val overlay = "<div class='image-wrapper'><a class='overlay' href='/sample-7.html'>Example</a></div>"
    private val button = "<a class='download-button' href='/7.torrent'></a>"

    @Test fun freeJavTorrent() = checkSite(
        "freejavtorrent",
        "search=Example",
        overlay,
        button,
        "/7.torrent",
        "/dl.php?t=7",
    )

    @Test fun pornXLab() = checkSite("pornxlab", "search=Example", overlay, button, "/7.torrent", "/dl.php?t=7")

    @Test fun kickassTo() = checkSite(
        "kickasstorrents-to",
        "q=Example",
        table("<td><a class='cellMainLink' href='/7'>Example</a>$action</td>", "class='data'"),
    )

    @Test fun kickassWs() = checkSite(
        "kickasstorrents-ws",
        "/usearch/Example/",
        table(
            "<td><div><a data-download href='/go?url=%2F7.torrent'></a></div><a class='cellMainLink' href='/7'>Example</a></td>",
            "class='data'",
            "id='7'",
        ),
        download = "/7.torrent",
    )

    @Test fun limeTorrents() = checkSite(
        "limetorrents",
        "/search/all/Example/date/1/",
        table("<td><div class='tt-name'>$entry</div></td>", "class='table2'", "bgcolor='white'"),
        action,
    )

    @Test fun linuxTracker() = checkSite(
        "linuxtracker",
        "q=Example",
        table("<td><a class='torrent-name' href='/torrents/$hash/'>Example</a></td>", "class='torrent-table'"),
    )

    @Test fun magnetCat() = checkSite(
        "magnetcat",
        "/search-Example-0-2-1.html",
        "<article class='zsky-result-row'><a href='/hash/$hash'>Example</a></article>",
    )

    @Test fun magnetDownload() = checkSite(
        "magnetdownload",
        "/search/Example/",
        table("<td class='x-item'><a href='/info/7'>Example</a></td>"),
        """[{"hash":"$hash"}]""",
        secondPath = "/api/json_info?hashes=7",
    )

    @Test fun mikan() = checkSite(
        "mikan",
        "searchstr=Example",
        table(
            "<td><a href='/Home/Episode/7'>Example</a><a data-clipboard-text='$magnet'></a></td>",
            "class='table-striped'",
        ),
    )

    @Test fun mixtapeTorrent() = checkSite(
        "mixtapetorrent",
        "/search/node/Example",
        "<dl class='search-results'><dt>$entry</dt><dd>Music</dd></dl>",
        table("<td>$file</td>", "id='attachments'", "class='odd'"),
        "/download/7",
    )

    @Test fun myPornClub() = checkSite(
        "mypornclub",
        "/s/Example",
        "<div class='torrents_list'><div class='torrent_element'><a href='/t/7'>Example</a></div></div>",
        action,
    )

    @Test fun nipponsei() = checkSite(
        "nipponsei",
        "search=Example",
        table("<td><a href='/7.torrent'>Example</a></td>", row = "class='odd'"),
        download = "/7.torrent",
    )

    @Test fun oneJav() = checkSite(
        "onejav",
        "/search/Example",
        "<div class='mb-3'>$torrent$file</div>",
        download = "/download/7",
    )

    @Test fun postman() = checkSite(
        "postman",
        "search=Example",
        table("<td class='torrentname'>$entry$action</td>", "id='torrentView'"),
    )

    @Test fun rinTor() = checkSite(
        "rintornet",
        "story=Example",
        "<div class='entry'><div class='entry__title'><h3>$entry</h3></div></div>",
        action,
    )

    @Test fun ruTor() = checkSite("rutor", "/search/0/0/100/0/Example/", table("<td></td><td>$torrent$action</td>"))

    @Test fun sexyPics() =
        checkSite("sexypics", "/E/Example/age/desc/", table("<td class='n'>$entry</td><td class='m'>$action</td>"))

    @Test fun shanaProject() = checkSite(
        "shanaproject",
        "title=Example",
        """<div class="release_block"><div class="release_original_text">Example</div>
           <a href="/series/7"></a><a class="release_download" href="/download/7"></a></div>""",
        download = "/download/7",
    )

    @Test fun skidrowRepack() = checkSite(
        "skidrowrepack",
        "story=Example",
        "<div class='mov'><a class='mov-t' href='/7'>Example</a></div>",
        "<a class='dwn-load' href='/7.torrent'></a>",
        "/7.torrent",
    )

    @Test fun sukebei() = checkSite(
        "sukebeinyaasi",
        "q=Example",
        table("<td></td><td>$entry</td><td>$action</td>", row = "class='default'"),
    )

    @Test fun tokyoTosho() = checkSite(
        "tokyotosho",
        "terms=Example",
        """<table class="listing"><tr class="category_0"><td class="desc-top">
           <a type="application/x-bittorrent" href="/7.torrent">Example</a>$action</td></tr>
           <tr><td class="desc-bot">Size: 1 GB</td></tr></table>""",
    )

    @Test fun torrentBy() = checkSite(
        "torrentby",
        "search=Example",
        table("<td></td><td></td><td>$entry$action</td>", row = "class='ttable_col1'"),
    )

    @Test fun torrent9() = checkSite(
        "torrent9",
        "/search_torrent/Example.html",
        table("<td>$entry</td>", "class='table-striped'"),
        "<script>var m = '$magnet';</script>",
    )

    @Test fun torrentByte() = checkSite(
        "torrentbyte",
        "q=Example",
        table("<td><a href='?view=7'>Example</a>$action</td>"),
    )

    @Test fun torrentDownload() = checkSite(
        "torrentdownload",
        "/searchd?q=Example",
        table("<td><div class='tt-name'>$entry</div></td>", "class='table2'"),
        action,
    )

    @Test fun torrentDownloads() = checkSite(
        "torrentdownloads",
        "search=Example",
        "<div class='inner_container'><div><p>$torrent</p></div></div>",
        action,
    )

    @Test fun torrentKitty() = checkSite(
        "torrentkitty",
        "/search/Example/",
        table("<td class='name'>Example</td><td class='action'>$entry$action</td>", "id='archiveResult'"),
    )

    @Test fun torrentProject() = checkSite(
        "torrentproject2",
        "t=Example",
        "<div id='similarfiles'><div><span>$torrent</span></div></div>",
        "<div id='download'><div></div><div><div><a href='https://example.org/?url=%2F7.torrent'></a></div></div></div>",
        "/7.torrent",
    )

    @Test fun torrentsome() = checkSite(
        "torrentsome",
        "keywords=Example",
        "<div class='topic-item'><a href='/v/7'>Example</a></div>",
        action,
    )

    @Test fun torrentTip() = checkSite(
        "torrenttip",
        "q=Example",
        "<ul class='page-list'><li><a href='/7.html' title='Example'>Ex</a></li></ul>",
        "<div class='p-2'><i class='fa-magnet'></i>$hash</div>",
    )

    @Test fun u3c3() = checkSite(
        "u3c3",
        "search=Example",
        table("<td><a href='/view?id=7'>Example</a>$action</td>", "class='torrent-list'"),
    )

    @Test fun uIndex() = checkSite(
        "uindex",
        "search=Example",
        table("<td><a href='/details.php?id=7'>Example</a>$action</td>", "class='uk-table'"),
    )

    @Test fun vstHouse() = checkSite(
        "vsthouse",
        "q=Example",
        table("<td><div class='eTitle'>$entry</div></td>", "class='eBlock'"),
        "<a title='Home' href='/'></a><a title='Скачать: Example' href='/7.torrent'></a>",
        "/7.torrent",
    )

    @Test fun worldTorrent() = checkSite(
        "world-torrent",
        "/recherche/Example",
        table("<td><a href='/detail/7'>Example</a></td>", "class='table'"),
        action,
    )

    @Test fun xxxClub() = checkSite(
        "xxxclub",
        "/torrents/search/all/Example",
        "<div class='browsetableinside'><ul><li></li><li><a href='/torrents/details/7'>Example</a></li></ul></div>",
        "<a href='/torrents/download/7'></a>",
        "/torrents/download/7",
    )

    @Test fun xxxTor() = checkSite("xxxtor", "search=Example", table("<td>$torrent$action</td>", row = "class='gai'"))

    @Test fun aniDex() = checkSite(
        "anidex",
        "q=Example",
        "<div id='content'>" +
            table("<td></td><td></td><td><a href='/7'><span title='Example'>Ex</span></a>$action</td>") +
            "</div>",
    )
}
