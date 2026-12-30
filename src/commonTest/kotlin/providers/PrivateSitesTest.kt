package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.TestServer
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.COMICS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
import torrentsearch.models.CredentialField
import torrentsearch.models.DownloadRequest
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.ResolveResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import torrentsearch.models.reference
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

class PrivateSitesTest {
    private val account = ProviderConfig(ProviderCredentials("pid-1", "member", "secret"))
    private val cookies = ProviderConfig(cookies = listOf("sid=active"))

    private fun sessionServer(body: String) = TestServer { request ->
        when {
            request.method == HttpMethod.Post && request.url.encodedPath != "/" ->
                respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=active; Path=/; HttpOnly"))

            request.url.encodedPath in listOf("/login.php", "/login") || request.url.parameters["p"] == "home" ->
                respond(
                    """
                    <form id="loginbox_form" action="takelogin.php"><input type=hidden name=csrf value=abc></form>
                    <form id="sls_form"></form><script>var params = { stKey: "1234", };</script>
                """,
                )

            request.url.encodedPath == "/details.php" -> respond(
                """
                <a href="download.php?id=8">Unrelated</a>
                <a href="download.php?id=7&amp;token=selected">Download</a>
            """,
            )

            else -> respond(body)
        }
    }

    private fun nexusRow(name: String, id: Int): String {
        val details = """<a href="details.php?id=7" title="Example">Example</a>"""
        val file = """<a href="download.php?id=7">File</a>"""
        val cat = """<a href="?cat=$id">Category</a>"""
        val date = """<span title="2026-01-01 08:00:00">Today</span>"""
        val links = when (name) {
            "chdbits", "hdarea", "u2" -> details
            "hdsky" -> """<a onmouseover="details.php?id=7">Example</a><form action="/download.php?id=7"></form>"""
            "nethd" -> """<div><a href="example-torrent-7.html" title="Example">Example</a></div>"""
            else -> details + file
        }
        val extra = if (name == "pttime" || name == "nethd" || name == "hdvideo-html") "<td></td>" else ""
        val end = if (name == "chdbits" || name == "haitang") "<td></td>" else ""
        return when (name) {
            "hdc" ->
                """
                <div class=mitem><div class=mtop><a href="t-7">Example</a></div>
                <div class=mcontent style="background:url(/$id.png)"></div><a href="download?id=7">File</a>
                <div class=mbottom><div>2 GiB</div><div></div><div></div><div></div><div></div><div></div><div></div></div>
                <a href="#seeders">15</a><a href="#leechers">3</a><a href="viewsnatches?id=7">6</a></div>
            """

            "haidan" ->
                """
                <div class=group_content>$cat<a class=video_name_str href="details.php?id=7">Example</a>$file
                <div class=group><div class=video_size>2 GiB</div><div class=seeder_col>15</div>
                <div class=leecher_col>3</div><div class=snatched_col>6</div></div></div>
            """

            "hhanclub" ->
                """
                <div class=w-full><a href="?cat[]=$id">Category</a>$links<div>
                <div class=torrent-info-text>2 GiB</div><div class=torrent-info-text>$date</div>
                <div class=torrent-info-text>15</div><div class=torrent-info-text>3</div>
                <div class=torrent-info-text>6</div></div></div>
            """

            else ->
                """
                <table class=torrents><tr><td>$cat</td><td class=name>$links</td>
                $extra<td></td><td>$date</td><td>2 GiB</td><td>15</td><td>3</td><td>6</td><td></td>$end</tr></table>
            """
        }
    }

    private fun browseRow(name: String, id: Int, tsue: Boolean): String {
        if (!tsue) {
            return """
            <table id=torrent_table><tr class="torrent rowa">
            <td><a href="/torrents.php?filter_cat[$id]=1">Category</a></td>
            <td><a href="/torrents.php?id=7">Example</a><img alt=Freeleech></td>
            <td><a href="/torrents.php?action=download&amp;id=7">File</a></td><td></td>
            <td><span title="Jan 01 2026, 00:00">Today</span></td><td>2 GiB</td>
            <td>6</td><td>15</td><td>3</td></tr></table>
        """
        }
        val content = """
            <a href="/?p=torrents&amp;pid=10&amp;action=details&amp;tid=7">Example</a>
            <a href="/?p=torrents&amp;pid=10&amp;action=download&amp;tid=7">File</a>
            <a href="/?p=torrents&amp;pid=10&amp;cid=$id">Category</a>
            <a rel=torrent_size>2 GiB</a><a rel=torrent_seeders>15</a><a rel=torrent_leechers>3</a>
            <a rel=times_completed>6</a><abbr data-time="1767225600"></abbr>
        """
        if (name !in setOf("turktorrent", "bitturk", "btnext", "torrent-turk")) {
            return """<div class="torrent-box" id=torrent_7>$content</div>"""
        }
        val table = if (name == "turktorrent") "torrents_tables_classic" else "torrents_table_classic"
        return """<table id="$table"><tr><td class=torrent_name>$content</td></tr></table>"""
    }

    private fun html(name: String, host: String, category: Category, id: Int, family: String, login: String?) =
        runTest {
            val tsue = family == "tsue"
            val nexus = family == "nexus"
            val server = sessionServer(if (nexus) nexusRow(name, id) else browseRow(name, id, tsue))
            val site = BuiltInProviders.create(name, server.client, if (login == null) cookies else account)
            val item = site.search(TorrentQuery(content = "Test & title", page = 2, category = category))
                .success().torrents.single()
            if (login != null) {
                val post = server.requests.single { it.method == HttpMethod.Post && it.url.encodedPath == login }
                val fields = parseQueryString(post.body.toByteArray().decodeToString())
                assertContains(fields.entries().flatMap { it.value }, "member")
                assertContains(fields.entries().flatMap { it.value }, "secret")
                if (tsue) assertEquals("1234", fields["securitytoken"])
            }
            if (name == "daxiangjiao-html") {
                assertEquals(listOf("/torrents.php", "/special.php"), server.urls.map { it.encodedPath })
                assertEquals("1", server.urls.last().parameters["cat410"])
                assertNull(server.urls.last().parameters["cat401"])
            }
            val request = if (name == "daxiangjiao-html") server.requests.first() else server.requests.last()
            assertEquals(host, request.url.host)
            assertEquals("sid=active", request.headers[HttpHeaders.Cookie])
            val params = if (name == "magico") {
                parseQueryString(request.body.toByteArray().decodeToString())
            } else {
                request.url.parameters
            }
            val field = when {
                name == "hdc" -> "iwannaseethis"
                tsue -> "keywords"
                nexus -> "search"
                else -> "title"
            }
            assertEquals("Test & title", params[field])
            assertEquals(if (nexus) "1" else "2", params["page"])
            when {
                name == "nethd" -> assertContains(params.getAll("cat").orEmpty(), id.toString())
                name == "hhanclub" -> assertContains(params.getAll("cat[]").orEmpty(), id.toString())
                name == "xingtan" || name == "pornorip" -> assertNull(params["cid[]"])
                tsue -> assertContains(params.getAll("cid[]").orEmpty(), id.toString())
                nexus -> assertEquals("1", params["cat$id"])
                else -> assertEquals("1", params["filter_cat[$id]"])
            }
            assertEquals("Example", item.title)
            assertEquals("7", item.id)
            assertEquals(2147483648L, item.size)
            assertEquals(15, item.seeds)
            assertEquals(3, item.leechers)
            assertEquals(6, item.grabs)
            assertEquals(category, item.category)
            if (!nexus) assertEquals(Instant.parse("2026-01-01T00:00:00Z"), item.publishedAt)
            assertEquals(true, item.isPrivate)
            assertNull(item.magnetUrl)
            val selected = if (name in setOf("chdbits", "hdarea", "u2")) {
                assertTrue(site.capabilities.requiresResolution)
                assertFalse(item.isResolved)
                assertNull(site.downloadRequest(item))
                val resolved = site.resolve(listOf(item, item)).torrents
                assertEquals(2, resolved.size)
                assertEquals(1, server.urls.count { it.encodedPath == "/details.php" })
                assertEquals("selected", Url(resolved.first().torrentUrl!!).parameters["token"])
                resolved.first()
            } else {
                item
            }
            val file = assertNotNull(site.downloadRequest(selected))
            if (name == "hdsky") {
                val ref = item.reference(TorrentQuery(content = "Test & title", page = 2, category = category))
                val fresh = BuiltInProviders.create(name, server.client, ProviderConfig(cookies = listOf("sid=new")))
                val refreshed = assertIs<DownloadRequest>(fresh.download(fresh.resolve(ref).torrents.single()))
                assertEquals(HttpMethod.Post, refreshed.method)
                assertEquals("sid=new", refreshed.headers[HttpHeaders.Cookie])
                assertEquals(file.headers[HttpHeaders.Referrer], refreshed.headers[HttpHeaders.Referrer])
                assertEquals(HttpMethod.Post, file.method)
                assertEquals("https://$host/torrents.php", file.headers[HttpHeaders.Referrer])
            } else {
                assertEquals(HttpMethod.Get, file.method)
            }
            assertEquals("sid=active", file.headers[HttpHeaders.Cookie])
            assertFalse(file.url.contains("active"))
            assertNull(
                site.downloadRequest(
                    item.toBuilder().apply {
                        torrentUrl = "https://other.example/download.php?id=7"
                    }.build(),
                ),
            )
        }

    private fun gazelle(name: String, host: String, category: Category) = runTest {
        val fields = """"torrentId":7,"seeders":15,"size":"4096","leechers":"3","time":"2026-01-01 00:00:00""""
        val row = when (name) {
            "hdforever" ->
                """{"categoryId":1,"fileName":"Example","downloadUrl":"/file/7","leechType":"-50%",$fields}"""

            "hdonly" -> """{"group":{"categoryId":1,"groupId":4,"groupName":"Example"},$fields}"""

            "hebits" -> """{"categoryID":1,"torrents":[{"release":"Example",$fields}]}"""

            "greatposterwall" -> """{"groupId":4,"torrents":[{"fileName":"Example",$fields}]}"""

            "secret-cinema" -> """{"groupId":4,"torrents":[{"releaseName":"Example",$fields}]}"""

            "alpharatio" -> """{"groupId":4,"groupName":"Example","category":"TvSD",$fields}"""

            else ->
                """
                {"groupName":"Example","artist":"Artist","groupYear":"2026","groupId":4,
                "torrents":[{"format":"FLAC","isFreeLeech":true,$fields},{"torrentId":8,"format":"MP3"}]}
            """
        }
        val server = sessionServer("""{"status":"success","response":{"pages":"3","results":[$row]}}""")
        val auth = when (name) {
            "redacted", "orpheus", "hdforever", "hdonly" -> ProviderConfig(apiKey = "credential")
            "hebits" -> cookies
            else -> account
        }
        val site = BuiltInProviders.create(name, server.client, auth)
        val page = site.search(TorrentQuery(content = "Test", category = category, page = 2)).success()
        val request = server.requests.last()
        assertEquals(host, request.url.host)
        assertEquals(if (name == "hdforever") "/api.php" else "/ajax.php", request.url.encodedPath)
        assertEquals("Test", request.url.parameters["searchstr"])
        assertTrue(page.hasMoreResults)
        val item = page.torrents.first()
        assertContains(item.title, "Example")
        assertEquals(15, item.seeds)
        assertEquals(4096L, item.size)
        assertEquals(category, item.category)
        assertEquals(true, item.isPrivate)
        val file = assertNotNull(site.downloadRequest(item))
        when (name) {
            "redacted" -> assertEquals("credential", file.headers[HttpHeaders.Authorization])

            "orpheus" -> assertEquals("token credential", file.headers[HttpHeaders.Authorization])

            "hdforever" -> {
                assertEquals("credential", request.headers[API_KEY_HEADER])
                assertEquals(0.5, item.downloadFactor)
            }

            "hdonly" -> {
                assertNull(Url(item.torrentUrl!!).parameters["apikey"])
                assertEquals("credential", Url(file.url).parameters["apikey"])
            }

            else -> assertEquals("sid=active", file.headers[HttpHeaders.Cookie])
        }
        if ("FLAC" in row) {
            assertEquals(2, page.torrents.size)
            assertEquals(0.0, item.downloadFactor)
            assertContains(page.torrents.last().title, "MP3")
        }
    }

    private fun bearer(name: String, host: String, category: Category, id: Int, speed: Boolean) = runTest {
        val server = TestServer { request ->
            if (request.method == HttpMethod.Post) {
                respond("""{"token":"access-token"}""")
            } else if (speed) {
                respond(
                    """
                [{"id":7,"name":"Example","url":"/torrent/7","category":{"id":$id},"imdb_id":"tt1234567",
                "size":1073741824,"seeders":15,"times_completed":6,"created_at":"2026-01-01T00:00:00Z"}]
            """,
                )
            } else {
                respond(
                    """
                {"data":[{"url":"/torrent/7","download":"/file/7","movie_tv":{"imdb":"tt1234567"},
                "file_name":"Example","release_title":"Anime","file_size":1073741824,"seed":15,"completed":6,
                "created_at_iso":"2026-01-01T00:00:00Z"}]}
            """,
                )
            }
        }
        val site = BuiltInProviders.create(name, server.client, account)
        val item = site.search(
            TorrentQuery(imdbId = "1234567", category = category, page = 2),
        ).success().torrents.single()
        val login = server.requests[0]
        val browse = server.requests[1]
        assertEquals(if (speed) "/api/login" else "/api/v1/jackett/auth", login.url.encodedPath)
        assertEquals(if (speed) "/api/torrent" else "/api/v1/jackett/torrents", browse.url.encodedPath)
        assertEquals(host, browse.url.host)
        assertEquals("Bearer access-token", browse.headers[HttpHeaders.Authorization])
        assertEquals("tt1234567", browse.url.parameters[if (speed) "imdbId" else "imdb"])
        assertEquals("2", browse.url.parameters["page"])
        when {
            speed -> assertContains(browse.url.parameters.getAll("categories[]").orEmpty(), id.toString())
            name == "animez" -> assertContains(browse.url.parameters.getAll("format[]").orEmpty(), "TV")
            name == "exoticaz" -> assertEquals("0", browse.url.parameters["type"])
            else -> assertEquals(id.toString(), browse.url.parameters["type"])
        }
        assertEquals(if (name == "animez") "Anime" else "Example", item.title)
        assertEquals("tt1234567", item.imdbId)
        assertEquals(category, item.category)
        assertEquals(6, item.grabs)
        assertEquals(15, item.seeds)
        assertEquals(if (speed) (if (name == "retroflix") 7200 else 2880) else 4440, item.minimumSeedMinutes)
        val file = assertNotNull(site.downloadRequest(item))
        assertEquals("Bearer access-token", file.headers[HttpHeaders.Authorization])
        if (speed) assertEquals("/api/torrent/7/download", Url(file.url).encodedPath)
    }

    @Test
    fun alternateLoginsShareRegistryEntries() = runTest {
        val aliases = mapOf(
            "crt2fa" to "cathoderaytube",
            "empornium2fa" to "empornium",
            "happyfappy2fa" to "happyfappy",
            "kufirc2fa" to "kufirc",
            "pixelcove2fa" to "pixelcove",
        )
        aliases.forEachEntry { alias, name ->
            val definition = assertNotNull(BuiltInProviders.find(alias))
            assertSame(BuiltInProviders.find(name), definition)
            assertContains(definition.alternativeCredentials, setOf(CredentialField.COOKIES))
            val server = serverWith(browseRow(name, 1, false))
            definition.create(server.client, cookies).latest().success()
            assertEquals("/torrents.php", server.urls.single().encodedPath)
        }
    }

    @Test
    fun categorySpecificEndpointsAreUsedForLatest() = runTest {
        val sites = listOf(
            CategoryCase("haitang", AUDIOBOOKS, "/live.php"),
            CategoryCase("pttime", XXX, "/adults.php"),
            CategoryCase("teamctgame", XXX, "/special.php"),
            CategoryCase("wintersakura", APPS, "/special.php"),
        )
        for (case in sites) {
            val name = case.name
            val category = case.category
            val path = case.path
            val server = serverWith("No torrents found")
            BuiltInProviders.create(name, server.client, cookies).latest(category).success()
            assertEquals(path, server.urls.single().encodedPath)
        }
    }

    @Test
    fun detailPagesCannotRedirectCookiesToAnotherHost() = runTest {
        val server = TestServer { request ->
            if (request.url.encodedPath == "/details.php") {
                respond("""<a href="https://outside.example/download.php?id=7">File</a>""")
            } else {
                respond(nexusRow("u2", 401))
            }
        }
        val site = BuiltInProviders.create("u2", server.client, cookies)
        val page = site.latest().success()
        assertTrue(page.requiresResolution)
        assertIs<ResolveResult.Error.ProviderError>(site.resolve(page.torrents))
        assertEquals(2, server.requests.size)
    }

    @Test
    fun apiCategoriesDoNotNeedSearchHints() = runTest {
        suspend fun latest(site: String, fields: String): TorrentDescription {
            val server = serverWith("""{"data":[{"file_name":"Item","download":"/file/7",$fields}]}""")
            return BuiltInProviders.create(site, server.client, ProviderConfig(apiKey = "token"))
                .latest().success().torrents.single()
        }
        assertEquals(TV, latest("avistaz", """"type":"TV-SHOW"""").category)
        assertEquals(COMICS, latest("animez", """"format":"MANGA"""").category)
        assertEquals(XXX, latest("exoticaz", """"category":{"7":"Image set"}""").category)
    }

    @Test fun site52pt() = html("52pt", "52pt.site", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteBtschool() = html("btschool", "pt.btschool.club", MOVIES, 405, "nexus", "/takelogin.php")

    @Test fun siteCarpt() = html("carpt", "carpt.net", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteCeskeforum() = html("ceskeforum", "t.ceskeforum.com", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun site13cityHtml() = html("13city-html", "13city.org", MOVIES, 401, "nexus", null)

    @Test fun site1ptbarHtml() = html("1ptbar-html", "1ptba.com", MOVIES, 401, "nexus", null)

    @Test fun siteAlingptHtml() = html("alingpt-html", "pt.aling.de", ANIME, 405, "nexus", null)

    @Test fun siteBaoziptHtml() = html("baozipt-html", "p.t-baozi.cc", MOVIES, 401, "nexus", null)

    @Test fun siteCrabptHtml() = html("crabpt-html", "crabpt.vip", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteCyanbugHtml() = html("cyanbug-html", "cyanbug.net", OTHER, 409, "nexus", "/takelogin.php")

    @Test fun siteDaxiangjiaoHtml() = html("daxiangjiao-html", "pt.daxiangjiao.org", MOVIES, 401, "nexus", null)

    @Test fun siteDepthstudioHtml() = html("depthstudio-html", "dstudio.me", MOVIES, 401, "nexus", null)

    @Test fun siteDiscfanHtml() = html("discfan-html", "discfan.net", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteFreefarmHtml() = html("freefarm-html", "pt.0ff.cc", MOVIES, 401, "nexus", null)

    @Test fun siteHdbaoHtml() = html("hdbao-html", "hdbao.cc", TV, 402, "nexus", null)

    @Test fun siteHdvideoHtml() = html("hdvideo-html", "hdvideo.top", AUDIO, 406, "nexus", "/takelogin.php")

    @Test fun siteKufeiHtml() = html("kufei-html", "kufei.org", GAMES, 410, "nexus", null)

    @Test fun siteLajiduiHtml() = html("lajidui-html", "pt.lajidui.top", MOVIES, 401, "nexus", null)

    @Test fun siteLemonhdnetHtml() = html("lemonhd-net-html", "lemonhd.net", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteLongptHtml() = html("longpt-html", "longpt.org", MUSIC, 406, "nexus", "/takelogin.php")

    @Test fun siteMusopiaHtml() = html("musopia-html", "www.musopia.vip", MUSIC, 406, "nexus", null)

    @Test fun siteNiceptHtml() = html("nicept-html", "www.nicept.net", XXX, 401, "nexus", null)

    @Test fun siteOshenptHtml() = html("oshenpt-html", "www.oshen.win", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun sitePhoenixptHtml() = html("phoenixpt-html", "pt.521.best", MOVIES, 401, "nexus", null)

    @Test fun sitePtcafeHtml() = html("ptcafe-html", "ptcafe.club", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun sitePtgtkHtml() = html("ptgtk-html", "pt.gtkpw.xyz", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun sitePtsbaoHtml() = html("ptsbao-html", "ptsbao.club", OTHER, 409, "nexus", null)

    @Test fun sitePtskitHtml() = html("ptskit-html", "www.ptskit.org", TV, 401, "nexus", null)

    @Test fun sitePtzoneHtml() = html("ptzone-html", "ptzone.xyz", MOVIES, 401, "nexus", null)

    @Test fun siteRailgunptHtml() = html("railgunpt-html", "bilibili.download", AUDIO, 408, "nexus", "/takelogin.php")

    @Test fun siteSoulvoiceHtml() = html("soulvoice-html", "pt.soulvoice.club", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteUltrahdHtml() = html("ultrahd-html", "ultrahd.net", MOVIES, 401, "nexus", null)

    @Test fun siteVclibHtml() = html("vc-lib-html", "pt.vclib.online", OTHER, 403, "nexus", null)

    @Test fun siteXdyHtml() = html("xdy-html", "xdypt.vip", MOVIES, 401, "nexus", null)

    @Test fun siteXloliHtml() = html("xloli-html", "mua.xloli.cc", MOVIES, 401, "nexus", null)

    @Test fun siteZmptHtml() = html("zmpt-html", "zmpt.cc", OTHER, 409, "nexus", null)

    @Test fun siteChdbits() = html("chdbits", "ptchdbits.co", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteHaidan() = html("haidan", "www.haidan.cc", DOCUMENTARIES, 404, "nexus", "/takelogin.php")

    @Test fun siteHdarea() = html("hdarea", "hdarea.club", MOVIES, 300, "nexus", null)

    @Test fun siteHdc() = html("hdc", "hdcity.city", MOVIES, 401, "nexus", "/signinhandler")

    @Test fun siteHdclone() = html("hdclone", "pt.hdclone.top", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteHdfans() = html("hdfans", "hdfans.org", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteHdsky() = html("hdsky", "hdsky.me", MOVIES, 401, "nexus", null)

    @Test fun siteHdu() = html("hdu", "pt.upxin.net", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteHhanclub() = html("hhanclub", "hhanclub.net", OTHER, 409, "nexus", "/takelogin.php")

    @Test fun siteHudbt() = html("hudbt", "hudbt.hust.edu.cn", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteHaitang() = html("haitang", "www.htpt.cc", AUDIO, 1, "nexus", "/takelogin.php")

    @Test fun siteKelu() = html("kelu", "our.kelu.one", XXX, 401, "nexus", "/takelogin.php")

    @Test fun siteNethd() = html("nethd", "nethd.org", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteNjtupt() = html("njtupt", "njtupt.top", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun sitePtlgs() = html("ptlgs", "ptlgs.org", OTHER, 409, "nexus", "/takelogin.php")

    @Test fun sitePttime() = html("pttime", "www.pttime.org", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun sitePtitzmx() = html("ptitzmx", "pt.itzmx.com", ANIME, 405, "nexus", "/takelogin.php")

    @Test fun sitePutao() = html("putao", "pt.sjtu.edu.cn", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteSbpt() = html("sbpt", "sbpt.link", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteSewerpt() = html("sewerpt", "sewerpt.com", MOVIES, 401, "nexus", "/takelogin.php")

    @Test fun siteTeamctgame() = html("teamctgame", "tctg.pm", COMICS, 409, "nexus", "/takelogin.php")

    @Test fun siteTlfbits() = html("tlfbits", "pt.eastgame.org", MOVIES, 438, "nexus", "/takelogin.php")

    @Test fun siteU2() = html("u2", "u2.dmhy.org", ANIME, 9, "nexus", null)

    @Test fun siteWintersakura() = html("wintersakura", "wintersakura.net", TV, 402, "nexus", "/takelogin.php")

    @Test fun siteXingtan() = html("xingtan", "xingtan.one", BOOKS, 1, "nexus", "/takelogin.php")

    @Test fun siteCathoderaytube() = html("cathoderaytube", "www.cathode-ray.tube", GAMES, 13, "luminance", "/login")

    @Test fun siteEmpornium() = html("empornium", "emparadise.rs", XXX, 1, "luminance", "/login")

    @Test fun siteFemdomcult() = html("femdomcult", "femdomcult.org", XXX, 0, "luminance", "/login")

    @Test fun siteHappyfappy() = html("happyfappy", "www.happyfappy.net", XXX, 1, "luminance", "/login")

    @Test fun siteKufirc() = html("kufirc", "kufirc.com", XXX, 5, "luminance", "/login")

    @Test fun sitePixelcove() = html("pixelcove", "www.pixelcove.me", GAMES, 10, "luminance", "/login")

    @Test fun siteBitturk() = html("bitturk", "bitturk.net", MOVIES, 1, "tsue", "/ajax/login.php")

    @Test fun siteBluraytracker() = html("bluraytracker", "bluraytracker.cz", MOVIES, 1, "tsue", "/ajax/login.php")

    @Test fun siteBtnext() = html("btnext", "tracker.btnext.com", OTHER, 44, "tsue", "/ajax/login.php")

    @Test fun siteLearnflakes() = html("learnflakes", "learnflakes.net", BOOKS, 1, "tsue", null)

    @Test fun siteMagico() = html("magico", "mpellas.me", MOVIES, 1, "tsue", "/ajax/login.php")

    @Test fun siteMusebootlegs() = html("musebootlegs", "musebootlegs.com", MUSIC, 3, "tsue", "/ajax/login.php")

    @Test fun sitePornorip() = html("pornorip", "www.pornorip.si", XXX, 1, "tsue", null)

    @Test fun siteTornado() = html("tornado", "www.tornado.si", MOVIES, 32, "tsue", "/ajax/login.php")

    @Test fun siteTorrentturk() = html("torrent-turk", "torrent-turk.de", MOVIES, 149, "tsue", null)

    @Test fun siteTurktorrent() = html("turktorrent", "turktorrent.us", MOVIES, 18, "tsue", null)

    @Test fun siteAlpharatio() = gazelle("alpharatio", "alpharatio.cc", TV)

    @Test fun siteBrokenstones() = gazelle("brokenstones", "brokenstones.is", APPS)

    @Test fun siteDesigaane() = gazelle("desigaane", "desigaane.rocks", AUDIO)

    @Test fun siteDicmusic() = gazelle("dicmusic", "dicmusic.com", AUDIO)

    @Test fun siteGreatposterwall() = gazelle("greatposterwall", "greatposterwall.com", MOVIES)

    @Test fun siteHdforever() = gazelle("hdforever", "hdf.world", MOVIES)

    @Test fun siteHdonly() = gazelle("hdonly", "hd-only.org", MOVIES)

    @Test fun siteHebits() = gazelle("hebits", "hebits.net", MOVIES)

    @Test fun siteOrpheus() = gazelle("orpheus", "orpheus.network", AUDIO)

    @Test fun siteRedacted() = gazelle("redacted", "redacted.sh", AUDIO)

    @Test fun siteSecretcinema() = gazelle("secret-cinema", "secret-cinema.pw", MOVIES)

    @Test fun siteAnimez() = bearer("animez", "animez.to", ANIME, 0, speed = false)

    @Test fun siteAvistaz() = bearer("avistaz", "avistaz.to", MOVIES, 1, speed = false)

    @Test fun siteCinemaz() = bearer("cinemaz", "cinemaz.to", MOVIES, 1, speed = false)

    @Test fun siteExoticaz() = bearer("exoticaz", "exoticaz.to", XXX, 1, speed = false)

    @Test fun sitePrivatehd() = bearer("privatehd", "privatehd.to", MOVIES, 1, speed = false)

    @Test fun siteRetroflix() = bearer("retroflix", "retroflix.club", MOVIES, 401, speed = true)

    @Test fun siteSpeedapp() = bearer("speedapp", "speedapp.io", MOVIES, 2, speed = true)
    private class CategoryCase(val name: String, val category: Category, val path: String)
}
