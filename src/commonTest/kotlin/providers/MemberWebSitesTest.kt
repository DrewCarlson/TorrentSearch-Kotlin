package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class MemberWebSitesTest {
    private val config = ProviderConfig(
        ProviderCredentials(),
        cookies = listOf("sid=user"),
        allowTrackerThanks = true,
    )

    private fun table(cells: String, row: String = "", table: String = "") =
        "<table $table><tbody><tr $row>$cells</tr></tbody></table>"

    private fun checkSite(
        name: String,
        path: String,
        query: String,
        html: String,
        detail: String? = null,
        hashOnly: Boolean = false,
        post: Boolean = false,
        expectedCategory: Category? = null,
    ) = runTest {
        val server = TestServer { request ->
            when {
                name == "torrentdd" && request.url.encodedPath == "/browse18.php" -> respond(html)
                request.url.encodedPath == path || query == "path" -> respond(html)
                request.url.parameters["action"] == "say_thanks" -> respond("ok")
                else -> respond(checkNotNull(detail))
            }
        }
        val provider = BuiltInProviders.create(name, server.client, config)
        val result = provider.search(TorrentQuery("Example", category = Category.ALL)).success()
        when (name) {
            "torrentdd" -> assertEquals(listOf("/browse.php", "/browse18.php"), server.urls.map { it.encodedPath })
            "totheglory2fa" -> assertEquals(listOf("M", "G"), server.urls.map { it.parameters["c"] })
            else -> assertEquals(1, server.requests.size)
        }
        val request = server.requests.first()
        assertEquals(if (post) HttpMethod.Post else HttpMethod.Get, request.method)
        val fields = if (post) parseQueryString(request.body.toByteArray().decodeToString()) else request.url.parameters
        if (query == "path") {
            assertContains(request.url.encodedPath, "Example")
        } else {
            assertEquals("Example", fields[query])
        }
        assertContains(request.headers[HttpHeaders.Cookie].orEmpty(), "sid=user")
        val item = result.torrents.single()
        assertEquals("Example", item.title)
        if (expectedCategory != null) assertEquals(expectedCategory, item.category)
        assertEquals(detail == null, item.isResolved)
        val ready = if (detail == null) item else provider.resolve(listOf(item)).torrents.single()
        if (hashOnly) {
            assertEquals("magnet:?xt=urn:btih:0123456789abcdef0123456789abcdef01234567", ready.magnetUrl)
        } else {
            val file = assertNotNull(provider.downloadRequest(ready))
            assertContains(file.url, "7")
            assertEquals("sid=user", file.headers[HttpHeaders.Cookie])
        }
    }

    @Test fun thanksRequireOptIn() = runTest {
        val server = serverWith(table("<td><a href='details.php?id=7'>Example</a></td>"))
        val provider = BuiltInProviders.create("siambit", server.client, ProviderConfig(cookies = listOf("sid=user")))
        val results = provider.latest().success()
        assertIs<ResolveResult.Error>(provider.resolve(results.torrents))
        assertEquals(1, server.urls.size)
    }

    @Test fun site0daykiev() = checkSite(
        "0daykiev",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteAftershock() = checkSite(
        "aftershock",
        "/browse.php",
        "search",
        table(
            """<td><a href='/details.php?id=7' title='Example'>Example</a><a class='index' href='download.php?id=7&amp;name=Example'>DL</a></td>""",
        ),
    )

    @Test fun siteAngelOfLiberty() = checkSite(
        "angel-of-liberty",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?torrent=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteAnimetorrentsro() = checkSite(
        "animetorrentsro",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBeload() = checkSite(
        "beload",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?torrent=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBestcore() = checkSite(
        "bestcore",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBigcore() = checkSite(
        "bigcore",
        "/browse.php",
        "search",
        table(
            """<td><a id='torrentName' href='details.php?id=7'>Example</a><a href='download.php?torrent=7' title='Get'>Get</a></td>""",
            "id=torrent_row_7",
        ),
    )

    @Test fun siteBitded() = checkSite(
        "bitded",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBitgamer() = checkSite(
        "bitgamer",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBithumen() = checkSite(
        "bithumen",
        "/browse.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteBoxingtorrents() = checkSite(
        "boxingtorrents",
        "/browse.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<a href='download.php?id=7'></a>""",
    )

    @Test fun siteCinemageddon() = checkSite(
        "cinemageddon",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteCinemamovies() = checkSite(
        "cinemamovies",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteDeildu() = checkSite(
        "deildu",
        "/browse.php",
        "search",
        table(
            """<td><a class='br-title' href='details.php?id=7' title='Example'>Example</a><a class='br-download' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteExitorrentOrg() = checkSite(
        "exitorrent-org",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a onclick="return downloadTorrent('7', 'title', '');"></a></td>""",
        ),
    )

    @Test fun siteExkinoray() = checkSite(
        "exkinoray",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteFinelite() = checkSite(
        "finelite",
        "/browse.php",
        "search",
        table("""<td><a href='/details/7' title='Example'>Example</a><a href='/lataa/7' title='Get'>Get</a></td>"""),
    )

    @Test fun siteFuzer() = checkSite(
        "fuzer",
        "/browse.php",
        "query",
        """<div class='box_torrent'><a href='/showthread.php?t=7' title='Example'>Example</a><a href='/attachment.php?attachmentid=7' title='Get'>Get</a></div>""",
    )

    @Test fun siteHdgalaktik() = checkSite(
        "hdgalaktik",
        "/browse.php",
        "search",
        """<article class='rls-item'><a class='rls-t' href='details.php?id=7' title='Example'>Example</a></article>""",
    )

    @Test fun siteHdroute() = checkSite(
        "hdroute",
        "/browse.php",
        "s",
        """<dl><div class='torrent_title'><a href='details.php?id=7' title='Example'>Example</a></div></dl>""",
    )

    @Test fun siteHerobit() = checkSite(
        "herobit",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteInsanetracker() = checkSite(
        "insanetracker",
        "/browse.php",
        "search",
        table(
            """<td class='torrentmain'><a class='torrentname' href='details.php?id=7' title='Example'>Example</a></td><td><a href='/download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteKaragarga() = checkSite(
        "karagarga",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='/down.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteKinozal() = checkSite(
        "kinozal",
        "/browse.php",
        "s",
        table("""<td class='nam'><a href='/details.php?id=7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteLinkomanija() = checkSite(
        "linkomanija",
        "/browse.php",
        "search",
        table(
            """<td><a href='details?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteLosslessclub() = checkSite(
        "losslessclub",
        "/browse.php",
        "search",
        table(
            """<td><a class='browselink' href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteMnv() = checkSite(
        "mnv",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteMyspleen() = checkSite(
        "myspleen",
        "/browse.php",
        "search",
        table(
            """<td class='tor-name'><a href='details.php?id=7' title='Example'>Example</a></td><td class='tor-down'><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun sitePeersfm() = checkSite(
        "peersfm",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteProaudiotorrents() = checkSite(
        "proaudiotorrents",
        "/browse.php",
        "search",
        table(
            """<td></td><td><a href='details.php?id=7' title='Example'>Example</a></td><td><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun sitePunkshorror() = checkSite(
        "punkshorror",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?torrent=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun sitePwtorrents2fa() = checkSite(
        "pwtorrents2fa",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteRedstartorrent() = checkSite(
        "redstartorrent",
        "/browse.php",
        "search",
        table(
            """<td><a href='/details.php?id=7' title='Example'>Example</a><a href='/download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteRomanianmetaltorrents() = checkSite(
        "romanianmetaltorrents",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download2.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteScenerush() = checkSite(
        "scenerush",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTorrentdd() = checkSite(
        "torrentdd",
        "/browse.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<button class="border-success" onclick="go('download.php?id=7')"></button>""",
    )

    @Test fun siteTorrentHeaven() = runTest {
        val server = TestServer {
            when (it.url.encodedPath) {
                "/browse.php" -> respond(
                    table("<td><a href='details.php?id=7'>Example</a></td>", table = "class=mainouter"),
                )

                "/comment.php" -> respond("ok")

                else -> respond("<a href='download.php?id=7'></a>")
            }
        }
        val site = assertNotNull(BuiltInProviders.find("torrent-heaven"))
        assertTrue(site.requiresThanksComment)
        val missing = site.create(server.client, config)
        val item = missing.search(TorrentQuery("Example")).success().torrents.single()
        assertIs<ResolveResult.Error>(missing.resolve(listOf(item)))
        assertEquals(1, server.urls.size)
        val approved =
            ProviderConfig(cookies = config.cookies, allowTrackerThanks = true, trackerThanksComment = "Thank you")
        val provider = site.create(server.client, approved)
        val result = provider.resolve(listOf(item, item))
        assertEquals(2, result.torrents.size)
        val post = server.requests.single { it.method == HttpMethod.Post }
        assertEquals("/comment.php", post.url.encodedPath)
        val fields = parseQueryString(post.body.toByteArray().decodeToString())
        assertEquals("7", fields["tid"])
        assertEquals("Thank you", fields["text"])
    }

    @Test fun kinozalMagnet() = runTest {
        val hash = "0123456789abcdef0123456789abcdef01234567"
        val server = TestServer {
            if (it.url.encodedPath == "/browse.php") {
                respond(table("<td class='nam'><a href='/details.php?id=7'>Example</a></td>"))
            } else {
                respond("<ul><li>Hash $hash</li></ul>")
            }
        }
        val provider = BuiltInProviders.create("kinozal-magnet", server.client, config)
        val item = provider.search(TorrentQuery("Example")).success().torrents.single()
        val ready = provider.resolve(listOf(item)).torrents.single()
        assertEquals("/get_srv_details.php", server.urls.last().encodedPath)
        assertEquals("magnet:?xt=urn:btih:$hash", ready.magnetUrl)
    }

    @Test fun siteTotheglory2fa() = checkSite(
        "totheglory2fa",
        "/browse.php",
        "search_field",
        table(
            """<td><div class='name_left'><a href='details.php?id=7' title='Example'><b>Example</b></a></div><a class='dl_a' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTrackerformers() = checkSite(
        "trackerformers",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?torrent=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTraht() = checkSite(
        "traht",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTrancetraffic() = checkSite(
        "trancetraffic",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTribalmixes() = checkSite(
        "tribalmixes",
        "/browse.php",
        "search",
        """<div class='row'><a href='/details.php?id=7' title='Example'>Example</a><a href='/download.php?id=7' title='Get'>Get</a></div>""",
    )

    @Test fun siteUnionfansub() = checkSite(
        "unionfansub",
        "/browse.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteUnlimitz() = checkSite(
        "unlimitz",
        "/browse.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<a href='d.php?keyalert1=7&amp;keyalert2=file'></a>""",
    )

    @Test fun siteWhiteangel() = checkSite(
        "whiteangel",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?torrent=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteAcrossthetasman() = checkSite(
        "acrossthetasman",
        "/torrents.php",
        "query",
        table(
            """<td></td><td></td><td></td><td><span>Example</span><a href='attachment.php?attachmentid=7' title='Example'>Example</a></td>""",
        ),
    )

    @Test fun siteAnimelayer() = checkSite(
        "animelayer",
        "/torrents/anime/",
        "q",
        """<li class='torrent-item'><img alt='Example'><a href='/torrent/7' title='Example'>Example</a></li>""",
    )

    @Test fun siteAsiandvdclub() = checkSite(
        "asiandvdclub",
        "/torrents/",
        "searchbox",
        table("""<td><span id='title'>Example</span><a href='/torrent/7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteBestTorrents() = checkSite(
        "best-torrents",
        "/szukaj.php",
        "search",
        """<div id='torrents_browse-standard-all'><div id='torrents_browse-standard-torrent-name'><a href='details.php?id=7' title='Example'>Example</a></div><div id='torrents_browse-standard-download'><a href='download.php?id=7' title='Get'>Get</a></div></div>""",
    )

    @Test fun siteBibliotik() = checkSite(
        "bibliotik",
        "/torrents/",
        "search",
        table(
            """<td><div class='title'><a href='details.php?id=7' title='Example'>Example</a></div><a href='download.php?id=7' title='Download'>Get</a></td>""",
        ),
    )

    @Test fun siteBittorrentfiles() = checkSite(
        "Bittorrentfiles",
        "/browse.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='/download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBootytape() = checkSite(
        "bootytape",
        "/torrents.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBtarg() = checkSite(
        "btarg",
        "/tracker/browse.php",
        "keywords",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteBwtorrents() = checkSite(
        "bwtorrents",
        "/index.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'><b>Example</b></a><a href='download.php/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteComicat() = checkSite(
        "comicat",
        "/search.php",
        "keyword",
        table("""<td><a href='show-0123456789abcdef0123456789abcdef01234567.html' title='Example'>Example</a></td>"""),
        hashOnly = true,
    )

    @Test fun siteDevilTorrents() = checkSite(
        "devil-torrents",
        "/szukaj.php",
        "search",
        """<div class='search-torrent-card'><a href='/torrent/7' title='Example'>Example</a><a href='download/7' title='Get'>Get</a></div>""",
    )

    @Test fun siteDiablotorrent() = checkSite(
        "diablotorrent",
        "/browse",
        "search",
        """<div class='torrent_row'><a class='box_name_a' href='details.php?id=7' title='Example'><span>Example</span></a><div class='box_download'><a href='download.php?id=7' title='Get'>Get</a></div></div>""",
    )

    @Test fun siteDimeadozen() = checkSite(
        "dimeadozen",
        "/torrents-browse.php",
        "search",
        table("""<td><a href='torrents-details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<a href='download.php/7'></a>""",
    )

    @Test fun siteDxp() = checkSite(
        "dxp",
        "/torrents.php",
        "search",
        """<div class='torrent-item'><h3 class='full-title'>Example</h3><a href='content.php?id=7' title='Example'>Example</a></div>""",
        detail = """<a href='download.php?id=7'></a>""",
    )

    @Test fun siteElectroTorrent() = checkSite(
        "electro-torrent",
        "/szukaj.php",
        "search",
        table(
            """<td><div id="t7"><a href='/torrent/7' title='Example'>Example</a><a href='/download/7' title='Get'>Get</a></div></td>""",
        ),
    )

    @Test fun siteEstone() = checkSite(
        "estone",
        "/letoltes.php",
        "kereses_nev",
        """<div id='torrent_7'><a href='details.php?id=7' title='Example'>Example</a></div>""",
    )

    @Test fun siteExTorrenty() = checkSite(
        "ex-torrenty",
        "/szukaj.php",
        "search",
        table("""<td><a href='torrent/7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteEztvl() = checkSite(
        "eztvl",
        "/search/",
        "path",
        table(
            """<td></td><td><a href='details.php?id=7' title='Example'>Example</a></td><td><a class='magnet' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteFanoin() = checkSite(
        "fanoin",
        "/browse_old.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteFappaizuri2fa() = checkSite(
        "fappaizuri2fa",
        "/torrents-search.php",
        "search",
        table("""<td><a href='torrents-details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<a href='download.php?id=7'></a>""",
    )

    @Test fun siteGayTorrents() = checkSite(
        "gay-torrents",
        "/GT_torrents/GT_ajax_search.php",
        "filename",
        """<torrent><a href='torrentdetails.php?torrentid=7' title='Example'>Example</a></torrent>""",
    )

    @Test fun siteGaytorrentru() = checkSite(
        "gaytorrentru",
        "/search.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteHdtorrents() = checkSite(
        "hdtorrents",
        "/torrents.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteHelltorrents() = checkSite(
        "helltorrents",
        "/torrents.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
            table = "class=header",
        ),
    )

    @Test fun siteHuntorrent() = checkSite(
        "huntorrent",
        "/browse/",
        "search",
        table(
            """<td><a class='torrent-title-link' href='details.php?id=7' title='Example'>Example</a><a class='torrent-download-action' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteInfire() = checkSite(
        "infire",
        "/torrents.php",
        "search",
        """<div class='tp-it'><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></div>""",
    )

    @Test fun siteLastfiles() = checkSite(
        "lastfiles",
        "/torrents",
        "keyword",
        """<div class='g-0'><a href='/torrents/7' title='Example'>Example</a><a href='/download/7' title='Get'>Get</a></div>""",
    )

    @Test fun siteLeech24() = checkSite(
        "leech24",
        "/torrents-search.php",
        "search",
        table(
            """<td><a href='torrents-details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteLesaloon() = checkSite(
        "lesaloon",
        "/index.php",
        "search",
        table(
            """<td><a href='index.php?page=torrent-details&id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteMajomparade() = checkSite(
        "majomparade",
        "/torrents/",
        "search_text",
        """<article class='torrent-card'><a data-dl='/download/7' class='torrent-title' href='details.php?id=7' title='Example'>Example</a></article>""",
    )

    @Test fun siteMesevilag() = checkSite(
        "mesevilag",
        "/letoltes.php",
        "search",
        table(
            """<td><a title='Example' href='javascript:view(7)'>Example</a><span id='span_bookmark_7'></span></td>""",
        ),
    )

    @Test fun siteMetaltracker() = checkSite(
        "metaltracker",
        "/torrents/search.html",
        "SearchTorrentsForm[nameTorrent]",
        """<div class='smallalbum'><div class='thumb'><a href='details.php?id=7' title='Example'><h3>Example</h3></a></div><div class='center'><a href='/torrents/download/id/7' title='Get'>Get</a></div></div>""",
        post = true,
    )

    @Test fun siteMiobt() = checkSite(
        "miobt",
        "/search.php",
        "keyword",
        table("""<td><a href='show-0123456789abcdef0123456789abcdef01234567.html' title='Example'>Example</a></td>"""),
        hashOnly = true,
    )

    @Test fun siteMojblink() = checkSite(
        "mojblink",
        "/brskanje",
        "search",
        """<div class='bgPreview'><a href='/podrobnosti/7' title='Example'>Example</a><a href='/download/7' title='Get'>Get</a></div>""",
    )

    @Test fun siteMvgroupforum() = checkSite(
        "mvgroupforum",
        "/forumtracker.php",
        "filter",
        table(
            """<td class='singleindent'><a href='/index.php?showtopic=7' title='Example'>Example</a></td><td><a class='torrentlink' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
        expectedCategory = Category.DOCUMENTARIES,
    )

    @Test fun siteMvgroupmain() = checkSite(
        "mvgroupmain",
        "/maintracker.php",
        "filter",
        table(
            """<td class='singleindent'><a href='/index.php?showtopic=7' title='Example'>Example</a></td><td><a class='torrentlink' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
        expectedCategory = Category.DOCUMENTARIES,
    )

    @Test fun siteNcore() = checkSite(
        "ncore",
        "/torrents.php",
        "mire",
        """<div class='box_torrent'><div class='torrent_txt'><a href='torrents.php?action=details&amp;id=7'>Example</a></div></div>""",
        detail = """<a href='torrents.php?action=download&amp;id=7'></a>""",
    )

    @Test fun siteNewheaven() = checkSite(
        "newheaven",
        "/index.php",
        "searchstring",
        table(
            """<td><a href='index.php?strWebValue=torrent&strWebAction=details&id=7' title='Example'>Example</a></td>""",
        ),
    )

    @Test fun sitePartyTracker() = checkSite(
        "party-tracker",
        "/letoltes.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun sitePussytorrents() = checkSite(
        "pussytorrents",
        "/torrents/browse",
        "query",
        table("""<td><a href='/torrent/7' title='Example'>Example</a><a href='/download/7' title='Get'>Get</a></td>"""),
    )

    @Test fun siteRedangel() = checkSite(
        "redangel",
        "/torrents.php",
        "search",
        table(
            """<td><a class='ra-torrent-title' href='details.php?id=7' title='Example'>Example</a><a class='ra-list-download' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteSeedfile() = checkSite(
        "seedfile",
        "/browse",
        "search",
        """<div class='tt-row'><a href='/torrent/7' title='Example'>Example</a><a href='/download/7' title='Get'>Get</a></div>""",
    )

    @Test fun siteShakaw() = checkSite(
        "shakaw",
        "/torrents.php",
        "palavra_chave",
        table(
            """<td><a class='link_torrent' href='details.php?id=7' title='Example'>Example</a><a class='link_download' href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteSiambit() = checkSite(
        "siambit",
        "/viewno18sbx.php",
        "search",
        table("""<td><a href='details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<a href='downloadnew.php?id=7'></a>""",
    )

    @Test fun siteSktorrent() = checkSite(
        "sktorrent",
        "/torrent/torrents.php",
        "search",
        table(
            """<td><a href='details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteSnowpt() = checkSite(
        "snowpt",
        "/forum.php",
        "search",
        table(
            """<td><a href='/forum.php?mod=viewthread&tid=7' title='Example'>Example</a><a href='javascript:bookmark(7)'></a></td>""",
        ),
    )

    @Test fun siteSpeedmasterhd() = checkSite(
        "speedmasterhd",
        "/selection.php",
        "search",
        """<div class='selection_wrap'><a href='details.php?id=7' title='Example'>Example</a><a href='download_ssl.php?torrent=7' title='Get'>Get</a></div>""",
    )

    @Test fun siteSpiritofrevolution() = checkSite(
        "spiritofrevolution",
        "/selection.php",
        "search",
        """<div class='selection_wrap'><a href='details.php?id=7' title='Example'>Example</a><a href='download_ssl.php?torrent=7' title='Get'>Get</a></div>""",
    )

    @Test fun siteTeamhd() = checkSite(
        "teamhd",
        "/browse",
        "search",
        table(
            """<td><a href='/details/id7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTeamos() = checkSite(
        "teamos",
        "/torrents/",
        "filename",
        table(
            """<td><a href='/threads/7' title='Example'>Example</a></td><td class='download'><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteThemixingbowl() = checkSite(
        "themixingbowl",
        "/torrent/advancedsearch/",
        "search",
        table(
            """<td class='name'><a href='details.php?id=7' title='Example'>Example</a></td><td><a href='/torrent/download/7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTorrentlt() = checkSite(
        "torrentlt",
        "/lt/torrents",
        "search",
        table(
            """<td><div class='torrent-name'><a href='details.php?id=7' title='Example'>Example</a></div><a href='download?id=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteTorrentbd() = checkSite(
        "torrentbd",
        "/ajgettorrents.php",
        "query",
        table(
            """<td><a href='torrents-details.php?id=7' title='Example'>Example</a><a href='download.php?id=7' title='Get'>Get</a></td>""",
        ),
        post = true,
    )

    @Test fun siteTorrenting() = checkSite(
        "torrenting",
        "/t",
        "q",
        table("""<td><a href='/t/7' title='Example'>Example</a><a href='/download.php/7' title='Get'>Get</a></td>"""),
    )

    @Test fun siteTorrentmasters() = checkSite(
        "torrentmasters",
        "/browse/",
        "search",
        table("""<td><a href='/details/7' title='Example'>Example</a></td>"""),
    )

    @Test fun siteTrezzorcookie() = checkSite(
        "trezzorcookie",
        "/torrents.php",
        "search",
        table(
            """<td><a href='details.php?slug=7' title='Example'>Example</a><a href='download.php?slug=7' title='Get'>Get</a></td>""",
        ),
    )

    @Test fun siteWihd() = checkSite(
        "wihd",
        "/torrent/ajaxfiltertorrent/",
        "path",
        """<div class='torrent-item'><a class='torrentlink' href='details.php?id=7' title='Example'>Example</a><div class='download-item'><a href='download.php?id=7' title='Get'>Get</a></div></div>""",
    )

    @Test fun siteHellashut() = checkSite(
        "hellashut",
        "/browse.php",
        "search",
        table("""<td><a href='torrents-details.php?id=7' title='Example'>Example</a></td>"""),
        detail = """<a href='download.php?id=7'></a>""",
    )
}
