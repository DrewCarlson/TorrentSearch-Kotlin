package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.Url
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.models.Category
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.CredentialField
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ProviderResult
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

class TrackerSitesTest {
    private val cookieConfig = ProviderConfig(cookies = listOf("sid=secret"), userAgent = "custom-agent")

    private fun jsonSite(name: String, host: String, category: Category, id: Int, minutes: Int?) = runTest {
        val server =
            serverWith(
                """
            {"data":{"current_page":2,"last_page":3,"total":25,"per_page":10,"data":[null,
                {"id":7,"category":$id,"name":"Sintel","size":"1048576","numfiles":2,"seeders":32,
                 "leechers":4,"times_completed":10,"added":"2026-02-01 08:00:00",
                 "promotion_info":{"down_multiplier":"0.5","up_multiplier":2}}]}}
        """,
            )
        val config = ProviderConfig(ProviderCredentials(passkey = "p&k+1"), apiKey = "token")
        val site = BuiltInProviders.create("$name-api", server.client, config)
        val result = site.search(TorrentQuery(content = "A & B", category = category, page = 2, limit = 10)).success()
        val request = server.requests.single()
        assertEquals(host, request.url.host)
        assertEquals("/api/v1/torrents", request.url.encodedPath)
        assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
        assertEquals("A & B", request.url.parameters["filter[title]"])
        assertEquals("10", request.url.parameters["per_page"])
        assertEquals("2", request.url.parameters["page"])
        assertContains(request.url.parameters.getAll("filter[category][in][]").orEmpty(), id.toString())
        assertNull(request.url.parameters["passkey"])
        assertTrue(result.hasMoreResults && result.requiresResolution)
        assertEquals(25, result.totalTorrents)
        val item = result.torrents.single()
        assertEquals(category, item.category)
        assertEquals(1048576L, item.size)
        assertEquals(32, item.seeds)
        assertEquals(2, item.fileCount)
        assertEquals(minutes, item.minimumSeedMinutes)
        assertEquals(0.5, item.downloadFactor)
        assertEquals(2.0, item.uploadFactor)
        assertEquals(Instant.parse("2026-02-01T00:00:00Z"), item.publishedAt)
        assertTrue(item.isPrivate == true && !item.isResolved)
        val resolved = site.resolve(listOf(item)).torrents.single()
        val file = assertNotNull(site.downloadRequest(resolved))
        assertEquals("/download.php", Url(file.url).encodedPath)
        assertEquals("p&k+1", Url(file.url).parameters["passkey"])
        assertEquals("7", Url(file.url).parameters["id"])
        assertNull(resolved.magnetUrl)
        assertFalse(file.toString().contains("passkey"))
        assertEquals(1, server.requests.size)
    }

    private fun fixture(kind: String, id: Int, key: Int = 7): String {
        val download = when (kind) {
            "xbtt" -> "download.php/$key/example.torrent"
            "hdchina" -> "download.php?hash=xyz"
            "byrbt", "tjupt", "pthome", "opencd" -> null
            else -> "download.php?id=$key"
        }
        val category = if (kind == "xbtt") "browse.php?cat=$id" else "?cat=$id"
        val details = if (kind == "pterclub") "detailsgame.php" else "details.php"
        val links = """
            <a href="$details?id=$key&amp;hit=1" title="Example">Ex...</a>
            <a href="$category">category</a>
            <img class="pro_free2up">
        """ + (
            download?.let {
                """<a href="$it">Download</a>"""
            } ?: ""
            )
        val time = """<span title="2026-02-01 08:00:00">Yesterday</span>"""
        val row = when (kind) {
            "xbtt" ->
                """
                <table border="0"><tr class="ttable"><td>$links</td><td><font color="green">Free</font></td>
                <td></td><td>5</td><td></td><td>2026-02-01<br>08:00:00</td><td>2 GiB</td>
                <td>19</td><td>36</td><td>2</td></tr></table>
            """

            "cspt" ->
                """
                <div class="torrents"><div><div class="torrent-table-sub-info">$links
                <div class="torrent-info-text-added">$time</div><div class="torrent-info-text-size">2 GiB</div>
                <div class="torrent-info-text-seeders">36</div><div class="torrent-info-text-leechers">2</div>
                <div class="torrent-info-text-finished">19</div></div></div></div>
            """

            "hdchina" ->
                """
                <table class="torrent_list"><tr><td>$links</td><td class="t_time">$time</td>
                <td class="t_size">2 GiB</td><td class="t_torrents">36</td><td class="t_leech">2</td>
                <td class="t_completed">19</td></tr></table>
            """

            else -> {
                val extra = when (kind) {
                    "keepfriends" -> """<td><a href="edit.php?id=7">Edit</a></td>"""
                    "byrbt", "tjupt", "springsunday", "pterclub" -> "<td></td>"
                    else -> ""
                }
                val counts = if (kind == "azusa") {
                    """
                    <td><a href="?dllist=1#seeders">36</a></td><td><a href="?dllist=1#leechers">2</a></td>
                    <td><a href="viewsnatches.php?id=7">19</a></td>
                """
                } else {
                    "<td>36</td><td>2</td><td>19</td>"
                }
                """
                    <table class="torrents"><tr><td title="华语流行"></td>
                    <td><table class="torrentname"><tr><td>$links</td></tr></table></td>
                    $extra<td><a href="comment.php?id=7">0</a></td><td>$time</td><td>2 GiB</td>
                    $counts<td>Uploader</td></tr></table>
                """
            }
        }
        return """$row<a href="?page=2">Next</a>"""
    }

    private fun htmlSite(
        name: String,
        host: String,
        category: Category,
        id: Int,
        minutes: Int?,
        xbtt: Boolean = false,
    ) = runTest {
        val server = serverWith(fixture(if (xbtt) "xbtt" else name, id))
        val site = BuiltInProviders.create(name, server.client, cookieConfig)
        val result = site.search(TorrentQuery(content = "A & B", category = category, page = 2)).success()
        val request = server.requests.single()
        assertEquals(host, request.url.host)
        assertEquals(if (xbtt) "/browse.php" else "/torrents.php", request.url.encodedPath)
        assertEquals("sid=secret", request.headers[HttpHeaders.Cookie])
        val params = request.url.parameters
        assertEquals("1", params["page"])
        assertEquals("A & B", params["search"])
        when {
            xbtt -> assertEquals("1", params["filter_cat[$id]"])
            name == "ourbits" -> assertContains(params.getAll("cat[]").orEmpty(), id.toString())
            name == "opencd" -> assertEquals("1", params["source$id"])
            else -> assertEquals("1", params["cat$id"])
        }
        assertTrue(result.hasMoreResults)
        val item = result.torrents.single()
        assertEquals("Example", item.title)
        assertEquals(category, item.category)
        assertEquals(id.toString(), item.providerCategory)
        assertEquals(minutes, item.minimumSeedMinutes)
        assertEquals(2147483648L, item.size)
        assertEquals(36, item.seeds)
        assertEquals(2, item.leechers)
        assertEquals(19, item.grabs)
        assertEquals(0.0, item.downloadFactor)
        assertEquals(if (xbtt) 0.0 else 2.0, item.uploadFactor)
        assertEquals(Instant.parse(if (xbtt) "2026-02-01T08:00:00Z" else "2026-02-01T00:00:00Z"), item.publishedAt)
        assertTrue(item.isPrivate == true && item.isResolved)
        assertNull(item.magnetUrl)
        val file = assertNotNull(site.downloadRequest(item))
        assertEquals("sid=secret", file.headers[HttpHeaders.Cookie])
        assertEquals("custom-agent", file.headers[HttpHeaders.UserAgent])
        assertFalse("secret" in file.toString() || "secret" in file.url)
    }

    @Test
    fun specialCategoriesUseTheirOwnRoute() = runTest {
        val server = TestServer { request ->
            if (request.url.encodedPath == "/special.php") {
                respond(fixture("agsvpt", 413, 8))
            } else {
                respond(fixture("agsvpt", 401))
            }
        }
        val site = BuiltInProviders.create("agsvpt", server.client, cookieConfig)
        assertEquals(GAMES, site.latest(GAMES).success().torrents.single().category)
        assertEquals("/special.php", server.urls.single().encodedPath)
        assertEquals("1", server.urls.single().parameters["cat413"])
        val all = site.search(TorrentQuery(imdbId = "12345")).success()
        assertEquals(setOf("7", "8"), all.torrents.map { it.id }.toSet())
        assertEquals(3, server.urls.size)
        assertEquals("tt0012345", server.urls.last().parameters["search"])
        assertEquals("4", server.urls.last().parameters["search_area"])
    }

    @Test
    fun credentialsStayOnTheDownloadEndpoint() = runTest {
        val server = serverWith(fixture("hdhome", 401))
        val site = BuiltInProviders.create("hdhome", server.client, cookieConfig)
        val item = site.latest().success().torrents.single()
        for (link in listOf("https://outside.example/download.php?id=7", "login.php", "//outside.example")) {
            assertNull(site.downloadRequest(item.toBuilder().apply { torrentUrl = link }.build()))
        }
        assertNull(site.downloadRequest(item.toBuilder().apply { provider = "other" }.build()))
    }

    @Test
    fun credentialsAreRequiredAtPointOfUse() = runTest {
        val server = serverWith("""{"data":{"data":[{"id":7,"name":"Example"}]}}""")
        for (name in listOf("13city", "hdhome", "thevault")) {
            assertIs<ProviderResult.Error.LoginRefused>(BuiltInProviders.create(name, server.client).latest())
        }
        assertTrue(server.requests.isEmpty())
        val site = BuiltInProviders.create("13city", server.client, ProviderConfig(apiKey = "key"))
        val result = site.resolve(site.latest().success().torrents)
        assertIs<ProviderResult.Error.LoginRefused>(assertIs<ResolveResult.Error.ProviderError>(result).error)
    }

    @Test
    fun expiredSessionAndBrokenResultsAreDistinctFromEmptySearches() = runTest {
        suspend fun load(body: String) =
            BuiltInProviders.create("hdhome", serverWith(body).client, cookieConfig).latest()
        assertIs<ProviderResult.Error.LoginRefused>(load("<form><input type=password></form>"))
        assertIs<ProviderResult.Error.UnexpectedPage>(
            load(fixture("hdhome", 401).replace("download.php", "//other/download.php")),
        )
        assertTrue(load("<p>No torrents found</p>").success().torrents.isEmpty())
    }

    @Test
    fun definitionsDeclareCredentialsAndAliases() {
        val nexusJsonSites = pairedNexusSites.filter { it.capabilities.requiresApiKey }
        assertEquals(32, nexusJsonSites.size)
        assertEquals(64, pairedNexusSites.size)
        assertEquals(41, nexusHtmlSites.size)
        assertEquals(7, xbttSites.size)
        for (site in nexusJsonSites) {
            assertEquals(setOf(CredentialField.API_KEY, CredentialField.PASSKEY), site.requiredCredentials)
            assertSame(site, BuiltInProviders.find(site.id + "-api"))
        }
        for (site in nexusHtmlSites + xbttSites) {
            assertEquals(setOf(CredentialField.COOKIES), site.requiredCredentials)
        }
        assertEquals("agsvpt", BuiltInProviders.findByHost("pt.agsvpt.cn")?.id)
    }

    @Test
    fun mixedCategoryRequestsPartitionIdsAndMergeDuplicates() = runTest {
        val server = serverWith(fixture("panda", 413))
        val site = BuiltInProviders.create("panda", server.client, cookieConfig)
        assertEquals(1, site.latest(MUSIC).success().torrents.size)
        val urls = server.urls
        val regular = urls[0]
        val special = urls[1]
        assertEquals("/torrents.php", regular.encodedPath)
        assertEquals("/special.php", special.encodedPath)
        assertEquals("1", regular.parameters["cat413"])
        assertNull(regular.parameters["cat406"])
        assertEquals("1", special.parameters["cat406"])
        assertNull(special.parameters["cat413"])
    }

    @Test
    fun xbttLearningSitesOmitTopicFiltersForAll() = runTest {
        for (id in listOf("thegeeks", "theoccult", "theplace", "theshow", "thevault")) {
            val server = serverWith(fixture("xbtt", 1))
            val site = BuiltInProviders.create(id, server.client, cookieConfig)
            site.search(TorrentQuery("Example", category = Category.ALL)).success()
            val params = server.requests.single().url.parameters
            assertEquals("Example", params["search"], id)
            assertTrue(params.names().none { it.startsWith("filter_cat") }, id)
        }
    }

    @Test
    fun xbttExcludesRestrictedEntries() = runTest {
        val row = fixture("xbtt", 53)
        val server = serverWith(row.replace("green", "blue") + row.replace("Ex...", "*TCG*"))
        val site = BuiltInProviders.create("theempire", server.client, cookieConfig)
        assertTrue(site.latest().success().torrents.isEmpty())
    }

    @Test
    fun loginRedirectsAreReportedWithoutFollowing() = runTest {
        val server = serverWith("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/login.php?returnto=index"))
        val site = BuiltInProviders.create("thegeeks", server.client, cookieConfig)
        assertIs<ProviderResult.Error.LoginRefused>(site.latest())
        assertEquals(1, server.requests.size)
    }

    @Test
    fun jsonPaginationAndInvalidResponses() = runTest {
        suspend fun load(body: String) =
            BuiltInProviders.create("13city", serverWith(body).client, ProviderConfig(apiKey = "key")).latest()
        assertIs<ProviderResult.Error.LoginRefused>(load("""{"message":"Unauthenticated."}"""))
        assertIs<ProviderResult.Error.UnexpectedPage>(load("""{"data":{"data":[{"id":"invalid"}]}}"""))
        val empty = load("""{"data":{"data":[],"last_page":1}}""").success()
        assertTrue(empty.torrents.isEmpty())
        assertFalse(empty.hasMoreResults)
    }

    @Test fun site13city() = jsonSite("13city", "13city.org", MOVIES, 401, 1440)

    @Test fun site1ptbar() = jsonSite("1ptbar", "1ptba.com", MOVIES, 401, null)

    @Test fun siteAlingpt() = jsonSite("alingpt", "pt.aling.de", ANIME, 405, 2880)

    @Test fun siteBaozipt() = jsonSite("baozipt", "p.t-baozi.cc", MOVIES, 401, 1440)

    @Test fun siteCrabpt() = jsonSite("crabpt", "crabpt.vip", MOVIES, 401, 1440)

    @Test fun siteCyanbug() = jsonSite("cyanbug", "cyanbug.net", OTHER, 409, 4320)

    @Test fun siteDaxiangjiao() = jsonSite("daxiangjiao", "pt.daxiangjiao.org", MOVIES, 401, 1440)

    @Test fun siteDepthstudio() = jsonSite("depthstudio", "dstudio.me", MOVIES, 401, 2880)

    @Test fun siteDiscfan() = jsonSite("discfan", "discfan.net", MOVIES, 401, 1440)

    @Test fun siteFreefarm() = jsonSite("freefarm", "pt.0ff.cc", MOVIES, 401, null)

    @Test fun siteHdbao() = jsonSite("hdbao", "hdbao.cc", TV, 402, null)

    @Test fun siteHdvideo() = jsonSite("hdvideo", "hdvideo.top", AUDIO, 406, 1440)

    @Test fun siteKufei() = jsonSite("kufei", "kufei.org", GAMES, 410, null)

    @Test fun siteLajidui() = jsonSite("lajidui", "pt.lajidui.top", MOVIES, 401, 2880)

    @Test fun siteLemonhdnet() = jsonSite("lemonhd-net", "lemonhd.net", MOVIES, 401, null)

    @Test fun siteLongpt() = jsonSite("longpt", "longpt.org", MUSIC, 406, null)

    @Test fun siteMusopia() = jsonSite("musopia", "www.musopia.vip", MUSIC, 406, 8640)

    @Test fun siteNicept() = jsonSite("nicept", "www.nicept.net", XXX, 401, 4320)

    @Test fun siteOshenpt() = jsonSite("oshenpt", "www.oshen.win", MOVIES, 401, null)

    @Test fun sitePhoenixpt() = jsonSite("phoenixpt", "pt.521.best", MOVIES, 401, 2880)

    @Test fun sitePtcafe() = jsonSite("ptcafe", "ptcafe.club", MOVIES, 401, null)

    @Test fun sitePtgtk() = jsonSite("ptgtk", "pt.gtkpw.xyz", MOVIES, 401, null)

    @Test fun sitePtsbao() = jsonSite("ptsbao", "ptsbao.club", OTHER, 409, null)

    @Test fun sitePtskit() = jsonSite("ptskit", "www.ptskit.org", TV, 401, 1440)

    @Test fun sitePtzone() = jsonSite("ptzone", "ptzone.xyz", MOVIES, 401, null)

    @Test fun siteRailgunpt() = jsonSite("railgunpt", "bilibili.download", AUDIO, 408, null)

    @Test fun siteSoulvoice() = jsonSite("soulvoice", "pt.soulvoice.club", MOVIES, 401, 4320)

    @Test fun siteUltrahd() = jsonSite("ultrahd", "ultrahd.net", MOVIES, 401, null)

    @Test fun siteVclib() = jsonSite("vc-lib", "pt.vclib.online", OTHER, 403, 1440)

    @Test fun siteXdy() = jsonSite("xdy", "xdypt.vip", MOVIES, 401, 1440)

    @Test fun siteXloli() = jsonSite("xloli", "mua.xloli.cc", MOVIES, 401, null)

    @Test fun siteZmpt() = jsonSite("zmpt", "zmpt.cc", OTHER, 409, null)

    @Test fun siteAgsvpt() = htmlSite("agsvpt", "www.agsvpt.com", MOVIES, 401, 4320)

    @Test fun siteAudiences() = htmlSite("audiences", "audiences.me", MOVIES, 401, 2880)

    @Test fun siteAzusa() = htmlSite("azusa", "azusa.wiki", GAMES, 404, null)

    @Test fun siteByrbt() = htmlSite("byrbt", "byr.pt", MOVIES, 408, 1440)

    @Test fun siteCspt() = htmlSite("cspt", "cspt.top", TV, 402, null)

    @Test fun siteCangbaoge() = htmlSite("cangbaoge", "cangbao.ge", MOVIES, 401, 2880)

    @Test fun siteDubhe() = htmlSite("dubhe", "dubhe.site", MOVIES, 401, 1440)

    @Test fun siteGgpt() = htmlSite("ggpt", "www.gamegamept.com", GAMES, 401, 2880)

    @Test fun siteHdchina() = htmlSite("hdchina", "hdwing.org", MOVIES, 9, null)

    @Test fun siteHddolby() = htmlSite("hddolby", "www.uhddolby.com", MOVIES, 401, 2880)

    @Test fun siteHdhome() = htmlSite("hdhome", "hdhome.org", MOVIES, 411, null)

    @Test fun siteHdkylin() = htmlSite("hdkylin", "na.hdkylin.com", MOVIES, 401, 2880)

    @Test fun siteHdtime() = htmlSite("hdtime", "hdtime.org", MOVIES, 401, null)

    @Test fun siteKamept() = htmlSite("kamept", "kamept.com", XXX, 410, null)

    @Test fun siteKeepfriends() = htmlSite("keepfriends", "pt.keepfrds.com", MOVIES, 301, null)

    @Test fun siteLpbits() = htmlSite("lp-bits", "lp-bits.com", MUSIC, 404, null)

    @Test fun siteLuckpt() = htmlSite("luckpt", "pt.luckpt.de", MOVIES, 401, 1440)

    @Test fun siteMarch() = htmlSite("march", "duckboobee.org", MOVIES, 401, 2880)

    @Test fun siteMuxuege() = htmlSite("muxuege", "pt.muxuege.org", MOVIES, 401, 2880)

    @Test fun siteNanyangpt() = htmlSite("nanyangpt", "nanyangpt.com", MOVIES, 401, null)

    @Test fun siteNovahd() = htmlSite("novahd", "pt.novahd.top", ANIME, 405, 2880)

    @Test fun siteOkpt() = htmlSite("okpt", "www.okpt.net", MOVIES, 401, 4320)

    @Test fun siteOpencd() = htmlSite("opencd", "open.cd", AUDIO, 2, 2160)

    @Test fun siteOurbits() = htmlSite("ourbits", "ourbits.club", MOVIES, 401, 2880)

    @Test fun sitePanda() = htmlSite("panda", "pandapt.net", MOVIES, 401, null)

    @Test fun sitePlayletpt() = htmlSite("playletpt", "playlet.cc", TV, 408, 1440)

    @Test fun sitePtcc() = htmlSite("ptcc", "cc.mypt.cc", MOVIES, 401, 1440)

    @Test fun sitePterclub() = htmlSite("pterclub", "pterclub.net", MOVIES, 401, null)

    @Test fun sitePtfans() = htmlSite("ptfans", "ptfans.cc", MOVIES, 401, 2880)

    @Test fun sitePthome() = htmlSite("pthome", "www.pthome.net", MOVIES, 401, null)

    @Test fun sitePttey() = htmlSite("pttey", "pt.tey.cc", MOVIES, 401, null)

    @Test fun siteQingwa() = htmlSite("qingwa", "www.qingwapt.com", MOVIES, 401, null)

    @Test fun siteSiqi() = htmlSite("siqi", "si-qi.xyz", COMICS, 411, 1440)

    @Test fun siteSpringsunday() = htmlSite("springsunday", "springsunday.net", MOVIES, 501, null)

    @Test fun siteTangpt() = htmlSite("tangpt", "www.tangpt.top", MOVIES, 401, null)

    @Test fun siteTjupt() = htmlSite("tjupt", "tjupt.org", MOVIES, 401, null)

    @Test fun siteTorrentccf() = htmlSite("torrentccf", "et8.org", MOVIES, 622, null)

    @Test fun siteUbits() = htmlSite("ubits", "ubits.club", MOVIES, 401, null)

    @Test fun siteXingwan() = htmlSite("xingwan", "xingwan.cc", MOVIES, 401, null)

    @Test fun siteXingyung() = htmlSite("xingyung", "pt.xingyungept.org", OTHER, 409, 2880)

    @Test fun siteZrpt() = htmlSite("zrpt", "naturept.top", DOCUMENTARIES, 401, 1440)

    @Test fun siteTheempire() = htmlSite("theempire", "theempire.click", TV, 53, 1440, xbtt = true)

    @Test fun siteThegeeks() = htmlSite("thegeeks", "thegeeks.click", OTHER, 1, 1440, xbtt = true)

    @Test fun siteThekitchen() = htmlSite("thekitchen", "thekitchen.click", OTHER, 214, 1440, xbtt = true)

    @Test fun siteTheoccult() = htmlSite("theoccult", "theoccult.click", OTHER, 1, 1440, xbtt = true)

    @Test fun siteTheplace() = htmlSite("theplace", "theplace.click", OTHER, 39, 1440, xbtt = true)

    @Test fun siteTheshow() = htmlSite("theshow", "theshow.click", OTHER, 1, 1440, xbtt = true)

    @Test fun siteThevault() = htmlSite("thevault", "thevault.click", OTHER, 62, 1440, xbtt = true)
}
