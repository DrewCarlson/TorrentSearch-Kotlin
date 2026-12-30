package torrentsearch.providers

import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.headersOf
import io.ktor.http.parseQueryString
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.ProviderAccess
import torrentsearch.TestServer
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.Category.ALL
import torrentsearch.models.Category.ANIME
import torrentsearch.models.Category.APPS
import torrentsearch.models.Category.AUDIO
import torrentsearch.models.Category.AUDIOBOOKS
import torrentsearch.models.Category.BOOKS
import torrentsearch.models.Category.DOCUMENTARIES
import torrentsearch.models.Category.GAMES
import torrentsearch.models.Category.MOVIES
import torrentsearch.models.Category.MUSIC
import torrentsearch.models.Category.OTHER
import torrentsearch.models.Category.TV
import torrentsearch.models.Category.XXX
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
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Instant

class ClassicSitesTest {
    private val cookie = ProviderConfig(
        ProviderCredentials(csrfToken = "csrf"),
        cookies = listOf("sid=member"),
        allowTrackerThanks = true,
    )

    private fun feed(name: String, host: String, path: String, category: Category, id: Int) = runTest {
        val thx = path.endsWith(".php")
        val row = """
            {"id":7,"name":"Example","size":2147483648,"seeders":18,"leechers":2,"times_completed":10,
             "category":$id,"category_id":$id,"frileech":1,"free_button":"Only Upload",
             "download_link":"download.php?id=7","added":"01.02.2026 12:34"}
        """
        val body = when {
            name == "ds-reloaded" -> """{"items":[$row]}"""
            thx -> """{"data":[$row],"total":250}"""
            else -> "[$row]"
        }
        val server = serverWith(body)
        val api = name == "digitalcore" || name == "dirtybytes"
        val config = if (api) ProviderConfig(ProviderCredentials(passkey = "pass+key"), apiKey = "token") else cookie
        val provider = BuiltInProviders.create(name, server.client, config)
        val page = provider.search(TorrentQuery(content = "Film & TV", page = 2, category = category)).success()
        val request = server.requests.single()
        val params = request.url.parameters
        assertEquals(host, request.url.host)
        assertEquals(path, request.url.encodedPath)
        assertEquals("Film & TV", params[if (thx) "search" else "searchText"])
        if (thx) {
            assertEquals("1", params["c$id"])
            assertEquals("2", params["page"])
        } else {
            assertContains(params.getAll("categories[]").orEmpty(), id.toString())
            assertEquals("100", params["index"])
        }
        val item = page.torrents.single()
        assertEquals(18, item.seeds)
        assertEquals(2, item.leechers)
        assertEquals(2147483648L, item.size)
        assertEquals(0.0, item.downloadFactor)
        assertEquals(category, item.category)
        val ready = if (name == "dirtybytes") {
            assertEquals("Bearer token", request.headers[HttpHeaders.Authorization])
            assertTrue(page.requiresResolution)
            assertNull(provider.downloadRequest(item))
            provider.resolve(listOf(item)).torrents.single()
        } else {
            item
        }
        val download = assertNotNull(provider.downloadRequest(ready))
        when (name) {
            "digitalcore" -> assertEquals("token", download.headers["X-API-KEY"])
            "dirtybytes" -> assertEquals("pass+key", Url(download.url).segments.last())
            else -> assertEquals("sid=member", download.headers[HttpHeaders.Cookie])
        }
        assertNull(ready.magnetUrl)
    }

    @Test
    fun optionalAccountsMarkSignedInReleasesPrivate() = runTest {
        for (name in listOf("newstudio", "noname-club")) {
            val server = serverWith(forum(name))
            val site = BuiltInProviders.create(name, server.client, cookie)
            val item = site.search(TorrentQuery("Example")).success().torrents.single()
            assertEquals(true, item.isPrivate)
            assertEquals("sid=member", site.downloadRequest(item)?.headers?.get(HttpHeaders.Cookie))
        }
    }

    private fun forum(name: String): String {
        val topic = when (name) {
            "toloka", "uatorrent", "uztracker" -> "t7"
            "tormac" -> "/topic?t=7"
            else -> "./viewtopic.php?t=7"
        }
        val style = when (name) {
            "file-tracker", "mazepa", "rainbowtracker", "tapochek", "uatorrent" -> "genmed"
            "tormac" -> "hl-tags"
            else -> "tLink"
        }
        val download = when (name) {
            "mazepa", "audionews", "rintor" -> "./dl.php?id=7"
            "uatorrent", "uztracker" -> "/dl/7"
            "rutracker", "toloka" -> "dl.php?t=7"
            "tormac" -> "/dl?t=7"
            else -> "./download.php?id=7"
        }
        val title = """<a class="$style" href="$topic">Example</a>"""
        val file = """<a class=tr-dl href="$download">2 GiB</a>"""
        if (name == "uatorrent") {
            return """
            <div id=tor_7>$title$file<span class=size-col>2 GiB</span><span class=pill-seed>18</span></div>
        """
        }
        return """
            <table id=tor-tbl><tbody id=tor_7><tr id=tor_7 class="hl-tr prow1">
            <td></td><td></td><td class=t-title-col>$title</td><td></td><td></td>
            <td class=tor-size data-ts_text=2147483648>$file<u>2147483648</u></td>
            <td class=seedmed title=Seeders><b>18</b></td><td class=leechmed><b>2</b></td>
            <td>10</td><td data-ts_text=1767225600><b>18</b></td><td>2</td>
            <td><u>1767225600</u></td></tr></tbody></table>
        """
    }

    private fun phpbb(name: String): String {
        val item = """<a class=topictitle href="./viewtopic.php?f=2&amp;t=7">Example</a>"""
        val file = if (name == "pier720") "" else """<a href="./download/file.php?id=7">2 GiB</a>"""
        val stats = """<span class="my_tt seed">18</span><span class=leech>2</span>"""
        return when (name) {
            "pier720", "korsar", "riperam" ->
                """<ul><li class=row><dl><dt>$item$file</dt>
                <dd class=posts>$stats</dd></dl></li></ul>"""

            else -> """<table class=tablebg><tr><td>$item$file$stats</td></tr></table>"""
        }
    }

    private fun listing(name: String, family: String, categoryId: String): String {
        if (family == "Forum" || family == "TorrentPier") return forum(name)
        if (family == "PhpBB") return phpbb(name)
        val hash = "1234567890abcdef1234567890abcdef12345678"
        val details = when {
            name == "matrix" -> """<a onclick="toggleRow(7)">Example</a>"""

            name == "p2pbg" -> """<a onclick="show('$hash')">Example</a>"""

            name == "cgpeers" -> """<div><a href="/torrent/7">Example</a></div>"""

            name == "hdturk" -> """<a href="/torrents/7">Example</a>"""

            name == "puntotorrent" -> """<a href="download.php?id=7">Example</a>"""

            family == "ThreeXt" -> """<a class=selection_a href="details.php?id=7">Example</a>"""

            family == "Unit3dHtml" -> """<a class=view-torrent href="/torrents/7">Example</a>"""

            family == "GazelleHtml" -> """<a href="torrents.php?id=9&amp;torrentid=7">Example</a>"""

            family == "TorrentTrader" -> """<a href="torrents-details.php?id=7" title="Example">Example</a>"""

            family == "Xbtit" && name != "gigatorrents" ->
                """<a href="index.php?page=torrent-details&amp;id=7" onmouseover="show()">Example</a>"""

            else -> """<a class=torrentlink href="details.php?id=7" title="Example">Example</a>"""
        }
        val file = when {
            name in deferred -> ""
            name in derived -> ""
            name == "ptfiles" -> """<a href="dl.php/7/example.torrent">File</a>"""
            name == "cgpeers" -> """<a href="/torrent/download/7">File</a>"""
            family == "GazelleHtml" -> """<a href="torrents.php?action=download&amp;id=7">File</a>"""
            family == "Unit3dHtml" -> """<a href="/torrents/download/7">File</a>"""
            family == "ThreeXt" -> """<a href="download_ssl.php?torrent=7">File</a>"""
            family == "U232" -> """<a href="download.php?torrent=7">File</a>"""
            else -> """<a href="download.php?id=7">File</a>"""
        }
        if (name == "hdturk") {
            return """<div id=torrent-list><div>$details<span title=Boyut>2 GiB</span>
            <span title="Gönderen">18</span></div></div>"""
        }
        if (family == "ThreeXt" && name != "goldengate") {
            return """<div class=selection_wrap>$details$file
            <div class=selection_unter_ad>2 GiB</div><div class=selection_unter_aa>18</div></div>"""
        }
        val categoryUrl = when {
            name == "arabtorrents" -> "/torrent-category-$categoryId/"
            family == "TsSpecial" -> "/browse.php?category=$categoryId"
            family == "Xbtit" -> "index.php?page=torrents&amp;category=$categoryId"
            else -> "browse.php?cat=$categoryId"
        }
        val categoryLink = """<a href="$categoryUrl"></a>"""
        val title = if (name == "aussierules") "<div>$details</div>" else details + categoryLink
        val columns = when {
            family == "NetVision" ->
                """<td class="content_wrap tablea"><table><tr><td>$title$file</td></tr>
                <tr><td><b>2 GiB</b></td><td><b>18</b></td><td><b>2</b></td></tr></table></td>"""

            name == "goldengate" -> "<td></td><td></td><td></td><td>$title$file</td>"

            family == "Unit3dHtml" -> "<td>$title$file</td><td>2 GiB</td><td>18</td><td>2</td><td>10</td>"

            else ->
                """<td></td><td>$title</td><td>$file</td><td></td><td>2 GiB</td>
                <td>2 GiB</td><td>18</td><td>18</td><td>2</td><td>10</td>"""
        }
        return """<table class="tableinborder" id="torrent_table"><tr class="torrent">$columns</tr></table>"""
    }

    private val deferred = setOf(
        "pier720", "arabscene", "arabtorrents", "drugari", "hdturk", "letseed", "vault-network",
        "arabafenice", "girotorrent", "oldgreektracker", "cyclingarchiveclub", "thecrazyones",
    )
    private val derived = setOf(
        "matrix", "ztracker", "3dtorrents", "gigatorrents", "p2pbg", "extremebits", "kinorun", "libranet", "mdan",
    )

    @Test
    fun multiIdCategoriesSelectOnlyMatchingRows() = runTest {
        val groups = mapOf(
            "TsSpecial" to listOf(
                "arabscene", "arabtorrents", "backups", "drugari", "futuretorrent",
                "letseed", "tasmanit", "trackermk", "vault-network",
            ),
            "Xbtit" to listOf("arabp2p", "fenyarnyek-tracker"),
            "ThreeXt" to listOf("goldengate"),
            "TorrentTrader" to listOf("order66"),
            "U232" to listOf("mdan", "peeratiko"),
        )
        var checked = 0
        groups.forEachEntry { family, names ->
            for (name in names) {
                val site = assertNotNull(BuiltInProviders.find(name))
                site.categories.forEachEntry category@{ category, ids ->
                    if (category == ALL || (family != "U232" && ',' !in ids)) return@category
                    val match = listing(name, family, ids.substringAfterLast(','))
                    val other = listing(name, family, "99999").replace("id=7", "id=8")
                    val server = serverWith(other + match)
                    val result = site.create(server.client, cookie).latest(category).success()
                    assertEquals(listOf(category), result.torrents.map { it.category }, "$name $category")
                    assertEquals("7", result.torrents.single().id)
                    assertEquals(1, server.requests.size)
                    if (family != "U232") checked++
                    server.client.close()
                }
            }
        }
        assertEquals(85, checked)
    }

    private fun checkSite(
        name: String,
        family: String,
        host: String,
        path: String,
        key: String,
        category: Category,
        post: Boolean = false,
    ) = runTest {
        val definition = assertNotNull(BuiltInProviders.find(name))
        val categoryId = definition.categories.getValue(category).substringBefore(',')
        val server = TestServer { request ->
            val url = request.url
            when {
                url.encodedPath == path && url.parameters["page"] !in setOf("downloadcheck", "torrent-details") ->
                    respond(listing(name, family, categoryId))

                request.method == HttpMethod.Post -> respond("ok")

                name == "pier720" -> respond("""<a href="/download/torrent?id=71">File</a>""")

                name == "hdturk" -> respond("""<a href="/torrents/7/download">File</a>""")

                name == "arabtorrents" -> respond("""<a href="download-torrent-7-example.html">File</a>""")

                name == "oldgreektracker" -> respond("""<a href="index.php?page=downloadcheck&amp;id=7">File</a>""")

                name == "thecrazyones" -> respond("""<a href="download_ssl.php?torrent=7">File</a>""")

                else -> respond("""<a href="download.php?id=7">File</a>""")
            }
        }
        val public = definition.access == ProviderAccess.PUBLIC
        val site = definition.create(server.client, if (public) ProviderConfig() else cookie)
        val page = site.search(TorrentQuery(content = "Film & TV", category = category)).success()
        val request = server.requests.single()
        assertEquals(host, request.url.host)
        assertEquals(path, request.url.encodedPath)
        assertEquals(if (post) HttpMethod.Post else HttpMethod.Get, request.method)
        val params = if (post) parseQueryString(request.body.toByteArray().decodeToString()) else request.url.parameters
        assertEquals("Film & TV", params[key])
        if (!public) {
            assertEquals(URLProtocol.HTTPS, request.url.protocol)
            assertContains(request.headers[HttpHeaders.Cookie].orEmpty(), "sid=member")
        }
        assertEquals(name in deferred, page.requiresResolution)
        val item = page.torrents.single()
        assertContains(item.title, "Example")
        assertEquals(category, item.category)
        assertEquals(!public, item.isPrivate)
        if (name in setOf(
                "booktracker", "rutracker", "rgfootball", "4thd", "arabscene", "coastalcrew", "pier720",
                "immortuos", "zappateers", "hdturk", "newretro",
            )
        ) {
            assertEquals(18, item.seeds)
        }
        if (name == "rutracker") assertEquals(Instant.parse("2026-01-01T00:00:00Z"), item.publishedAt)
        val ready = if (name in deferred) {
            assertNull(site.downloadRequest(item))
            val result = site.resolve(listOf(item, item))
            assertEquals(2, result.torrents.size, result.toString())
            assertEquals(
                if (definition.requiresTrackerThanks) 1 else 0,
                server.requests.drop(1).count {
                    it.method == HttpMethod.Post
                },
            )
            result.torrents.first()
        } else {
            item
        }
        val download = assertNotNull(site.downloadRequest(ready))
        assertEquals(host, Url(download.url).host)
        if (!public) assertEquals("sid=member", download.headers[HttpHeaders.Cookie])
        assertNull(
            site.downloadRequest(
                ready.toBuilder().apply {
                    torrentUrl = "https://other.example/download.php?id=7"
                }.build(),
            ),
        )
    }

    @Test
    fun xmlApiAndFormShareOneTracker() = runTest {
        val server =
            serverWith(
                """
            <rss><channel><item><guid>7</guid><title>Example</title><category>28</category>
            <link>download.php?id=7&amp;key=sample</link><size>42</size><seeders>9</seeders></item></channel></rss>
        """,
            )
        val provider = BuiltInProviders.create("dasunerwartete-api", server.client, ProviderConfig(apiKey = "key"))
        val item = provider.search(TorrentQuery(content = "Film", category = MOVIES)).success().torrents.single()
        assertEquals("dasunerwartete", item.provider)
        val request = server.urls.single()
        assertEquals("/api.php", request.encodedPath)
        assertEquals("Film", request.parameters["q"])
        assertEquals("key", request.parameters["apikey"])
        assertEquals(9, item.seeds)
        assertEquals("sample", Url(provider.downloadRequest(item)!!.url).parameters["key"])
    }

    @Test
    fun alternateSessionsShareProviderDefinitions() = runTest {
        val aliases = mapOf(
            "hdspacecookie" to "hdspace",
            "xwtorrents2fa" to "xwtorrents",
            "xwtclassics2fa" to "xwtclassics",
            "newstudiol" to "newstudio",
            "noname-clubl" to "noname-club",
        )
        aliases.forEachEntry { alias, name ->
            val server = TestServer { request ->
                if (request.url.encodedPath.endsWith("login.php") || request.url.parameters["page"] == "login") {
                    respond("ok", headers = headersOf(HttpHeaders.SetCookie, "sid=member; Path=/"))
                } else {
                    respond("No torrents found")
                }
            }
            val definition = assertNotNull(BuiltInProviders.find(alias))
            assertSame(definition, BuiltInProviders.find(name))
            val config = if (name == "noname-club") {
                cookie
            } else {
                ProviderConfig(ProviderCredentials(username = "member", password = "secret"))
            }
            definition.create(server.client, config).latest().success()
            assertEquals(if (name == "noname-club") 1 else 2, server.requests.size)
            assertEquals("sid=member", server.requests.last().headers[HttpHeaders.Cookie])
        }
    }

    @Test
    fun csrfIsRequiredBeforeSearchAndThanks() = runTest {
        val server = serverWith("No torrents found")
        val site = BuiltInProviders.create("hdturk", server.client, ProviderConfig(cookies = cookie.cookies))
        assertIs<ProviderResult.Error.LoginRefused>(site.latest())
        assertTrue(server.requests.isEmpty())
        BuiltInProviders.create("hdturk", server.client, cookie).latest().success()
        assertEquals("csrf", server.requests.single().headers["X-CSRF-Token"])
    }

    @Test
    fun missingPasskeyDoesNotExposeAnIncompleteDownload() = runTest {
        val server = serverWith("""[{"id":7,"name":"Example"}]""")
        val site = BuiltInProviders.create("dirtybytes", server.client, ProviderConfig(apiKey = "token"))
        val page = site.latest().success()
        assertNull(site.downloadRequest(page.torrents.single()))
        assertIs<ResolveResult.Error.ProviderError>(site.resolve(page.torrents))
    }

    @Test fun siteDasunerwartete() = feed("dasunerwartete", "dasunerwartete.biz", "/torrents_search.php", MOVIES, 28)

    @Test fun siteDsReloaded() = feed("ds-reloaded", "ds-reloaded.com", "/selection.php", MOVIES, 32)

    @Test fun siteExplosivWorld() = feed("explosiv-world", "explosiv-world.biz", "/torrents_search.php", MOVIES, 28)

    @Test fun siteDigitalcore() = feed("digitalcore", "digitalcore.club", "/api/v1/torrents", MOVIES, 2)

    @Test fun siteDirtybytes() = feed("dirtybytes", "dirtybytes.net", "/api/v1/torrents", XXX, 1)

    @Test fun siteSuperbits() = feed("superbits", "superbits.org", "/api/v1/torrents", MOVIES, 1)

    @Test fun siteBooktracker() = checkSite(
        "booktracker",
        "TorrentPier",
        "booktracker.org",
        "/tracker.php",
        "nm",
        BOOKS,
    )

    @Test fun siteFileTracker() =
        checkSite("file-tracker", "TorrentPier", "file-tracker.net", "/tracker.php", "nm", MOVIES, post = true)

    @Test fun siteMazepa() = checkSite("mazepa", "TorrentPier", "mazepa.to", "/tracker.php", "nm", MOVIES, post = true)

    @Test fun siteRainbowtracker() =
        checkSite("rainbowtracker", "TorrentPier", "gaytracker.ru", "/forum/tracker.php", "nm", MOVIES)

    @Test fun siteRgfootball() = checkSite("rgfootball", "TorrentPier", "rgfootball.net", "/tracker.php", "nm", TV)

    @Test fun siteRustorka() = checkSite("rustorka", "TorrentPier", "rustorka.com", "/forum/tracker.php", "nm", GAMES)

    @Test fun siteTapochek() = checkSite("tapochek", "TorrentPier", "tapochek.net", "/tracker.php", "nm", GAMES)

    @Test fun siteTormac() = checkSite("tormac", "TorrentPier", "tormac.org", "/tracker", "nm", APPS)

    @Test fun siteUatorrent() = checkSite("uatorrent", "TorrentPier", "uator.to", "/tracker", "nm", MOVIES)

    @Test fun siteUztracker() = checkSite("uztracker", "TorrentPier", "uztracker.me", "/tracker", "nm", OTHER)

    @Test fun siteAudionews() = checkSite(
        "audionews",
        "Forum",
        "audionews.org",
        "/tracker.php",
        "nm",
        APPS,
        post = true,
    )

    @Test fun siteMarinetracker() =
        checkSite("marinetracker", "Forum", "seatracker.org", "/tracker.php", "nm", BOOKS, post = true)

    @Test fun siteNewTeam() = checkSite("new-team", "Forum", "new-team.org", "/tracker.php", "nm", MOVIES)

    @Test fun siteNewstudio() = checkSite("newstudio", "Forum", "newstudio.tv", "/tracker.php", "nm", TV)

    @Test fun siteNonameClub() =
        checkSite("noname-club", "Forum", "nnmclub.to", "/forum/tracker.php", "nm", OTHER, post = true)

    @Test fun sitePornolab() = checkSite("pornolab", "Forum", "pornolab.net", "/forum/tracker.php", "nm", XXX)

    @Test fun siteRintor() = checkSite("rintor", "Forum", "rintor.org", "/tracker.php", "nm", XXX, post = true)

    @Test fun siteRutracker() = checkSite("rutracker", "Forum", "rutracker.org", "/forum/tracker.php", "nm", MOVIES)

    @Test fun siteToloka() = checkSite("toloka", "Forum", "toloka.to", "/tracker.php", "nm", MOVIES)

    @Test fun sitePier720() = checkSite("pier720", "PhpBB", "720pier.ru", "/search.php", "keywords", TV)

    @Test fun siteAnimebybelka() = checkSite("animebybelka", "PhpBB", "anibelka.com", "/search.php", "keywords", ANIME)

    @Test fun siteKorsar() = checkSite("korsar", "PhpBB", "filbi1976.org", "/search.php", "keywords", MOVIES)

    @Test fun siteOpensharing() = checkSite("opensharing", "PhpBB", "opensharing.org", "/search.php", "keywords", XXX)

    @Test fun siteRiperam() = checkSite("riperam", "PhpBB", "riperam.org", "/search.php", "keywords", MOVIES)

    @Test fun siteTorrentPirat() =
        checkSite("torrent-pirat", "PhpBB", "www.torrent-pirat.com", "/search.php", "keywords", XXX)

    @Test fun siteArabscene() = checkSite("arabscene", "TsSpecial", "arabscene.me", "/browse.php", "keywords", OTHER)

    @Test fun siteArabtorrents() =
        checkSite("arabtorrents", "TsSpecial", "arab-torrents.net", "/browse.php", "keywords", MOVIES)

    @Test fun siteAussierules() = checkSite("aussierules", "TsSpecial", "aussierul.es", "/browse.php", "keywords", TV)

    @Test fun siteBackups() = checkSite("backups", "TsSpecial", "back-ups.me", "/browse.php", "keywords", APPS)

    @Test fun siteDrugari() = checkSite("drugari", "TsSpecial", "drugari.org", "/browse.php", "keywords", ANIME)

    @Test fun siteFuturetorrent() =
        checkSite("futuretorrent", "TsSpecial", "futuretorrent.org", "/browse.php", "keywords", APPS)

    @Test fun siteHdturk() = checkSite("hdturk", "TsSpecial", "hdturk.club", "/torrents", "keywords", MOVIES)

    @Test fun siteLetseed() = checkSite(
        "letseed",
        "TsSpecial",
        "letseed.org",
        "/browse.php",
        "keywords",
        TV,
        post = true,
    )

    @Test fun siteTasmanit() = checkSite(
        "tasmanit",
        "TsSpecial",
        "tasmanit.es",
        "/browse.php",
        "keywords",
        TV,
        post = true,
    )

    @Test fun siteTrackermk() = checkSite("trackermk", "TsSpecial", "trackermk.com", "/browse.php", "keywords", MOVIES)

    @Test fun siteVaultNetwork() =
        checkSite("vault-network", "TsSpecial", "vault-network.net", "/browse.php", "keywords", APPS)

    @Test fun siteZtracker() = checkSite("ztracker", "TsSpecial", "ztracker.cc", "/browse_old.php", "keywords", MOVIES)

    @Test fun site3Dtorrents() = checkSite("3dtorrents", "Xbtit", "www.3dtorrents.org", "/index.php", "search", MOVIES)

    @Test fun siteArabafenice() = checkSite(
        "arabafenice",
        "Xbtit",
        "www.arabafenice.me",
        "/index.php",
        "search",
        MOVIES,
    )

    @Test fun siteArabp2P() = checkSite("arabp2p", "Xbtit", "www.arabp2p.net", "/index.php", "search", TV)

    @Test fun siteFenyarnyekTracker() =
        checkSite("fenyarnyek-tracker", "Xbtit", "tracker.fenyarnyek.com", "/index.php", "search", MOVIES)

    @Test fun siteGigatorrents() = checkSite(
        "gigatorrents",
        "Xbtit",
        "gigatorrents.ws",
        "/torrentek.php",
        "search",
        MOVIES,
    )

    @Test fun siteGirotorrent() = checkSite("girotorrent", "Xbtit", "girotorrent.org", "/index.php", "search", BOOKS)

    @Test fun siteHdClub() = checkSite("hd-club", "Xbtit", "hd-czech.eu", "/index.php", "search", TV)

    @Test fun siteHdspace() = checkSite("hdspace", "Xbtit", "hd-space.org", "/index.php", "search", MOVIES)

    @Test fun siteIlcorsaroblu() = checkSite(
        "ilcorsaroblu",
        "Xbtit",
        "ilcorsaroblu.org",
        "/index.php",
        "search",
        MOVIES,
    )

    @Test fun siteMousebits() = checkSite("mousebits", "Xbtit", "mousebits.com", "/index.php", "search", TV)

    @Test fun siteOldgreektracker() = checkSite(
        "oldgreektracker",
        "Xbtit",
        "greekseeders.site",
        "/index.php",
        "search",
        APPS,
    )

    @Test fun siteP2Pbg() = checkSite("p2pbg", "Xbtit", "www.p2pbg.com", "/torrents", "search", DOCUMENTARIES)

    @Test fun sitePuntotorrent() = checkSite(
        "puntotorrent",
        "Xbtit",
        "xbt.puntotorrent.com",
        "/index.php",
        "search",
        ANIME,
    )

    @Test fun siteRacing4Us() = checkSite("racing4us", "Xbtit", "racing4us.site", "/index.php", "search", TV)

    @Test fun siteSportscult() = checkSite("sportscult", "Xbtit", "sportscult.org", "/index.php", "search", TV)

    @Test fun siteBluebirdhd() = checkSite("bluebirdhd", "TbDev", "bluebird-hd.org", "/browse.php", "search", MOVIES)

    @Test fun siteCarpathians() = checkSite("carpathians", "TbDev", "mycarpathians.net", "/browse.php", "search", BOOKS)

    @Test fun siteCyclingarchiveclub() =
        checkSite("cyclingarchiveclub", "TbDev", "cyclingarchive.club", "/browse.php", "search", TV)

    @Test fun siteDocspedia() = checkSite("docspedia", "TbDev", "www.docspedia.world", "/browse.php", "search", APPS)

    @Test fun siteExtremebits() = checkSite("extremebits", "TbDev", "extremebits.net", "/browse.php", "search", MOVIES)

    @Test fun siteFunfile() = checkSite("funfile", "TbDev", "www.funfile.org", "/browse.php", "search", OTHER)

    @Test fun siteKinorun() = checkSite("kinorun", "TbDev", "kinorun.top", "/browse.php", "search", XXX)

    @Test fun siteLibranet() = checkSite("libranet", "TbDev", "libranet.org", "/browse.php", "search", MOVIES)

    @Test fun siteMatrix() = checkSite("matrix", "TbDev", "matrixworld.info", "/browse.php", "search", MOVIES)

    @Test fun sitePtfiles() = checkSite("ptfiles", "TbDev", "ptfiles.net", "/browse.php", "search", MOVIES)

    @Test fun siteAbtorrents() = checkSite("abtorrents", "U232", "usefultrash.net", "/browse.php", "search", AUDIOBOOKS)

    @Test fun siteMdan() = checkSite("mdan", "U232", "bt.mdan.org", "/browse.php", "search", ANIME)

    @Test fun siteMetalguru() = checkSite("metalguru", "U232", "metalguru.me", "/browse.php", "search", MUSIC)

    @Test fun sitePeeratiko() = checkSite("peeratiko", "U232", "peeratiko.org", "/browse.php", "search", APPS)

    @Test fun siteR3Vwtf() = checkSite("r3vwtf", "U232", "r3vuk.wtf", "/browse.php", "search", APPS)

    @Test fun siteHouseofdevil() = checkSite("houseofdevil", "NetVision", "h-o-d.org", "/browse.php", "search", TV)

    @Test fun siteThenewfun() = checkSite("thenewfun", "NetVision", "the-new-fun.com", "/browse.php", "search", OTHER)

    @Test fun siteNewretro() = checkSite("newretro", "NetVision", "new-retro.eu", "/browse.php", "search", OTHER)

    @Test fun siteThewordmusic() = checkSite(
        "thewordmusic",
        "NetVision",
        "thewordmusic.org",
        "/browse.php",
        "search",
        MOVIES,
    )

    @Test fun siteTorrenttrader() =
        checkSite("torrenttrader", "NetVision", "the-torrent-trader.com", "/browse.php", "search", OTHER)

    @Test fun siteUnbreakable() =
        checkSite("unbreakable", "NetVision", "unbreakable5.eu", "/browse.php", "search", DOCUMENTARIES)

    @Test fun siteXtremebytes() = checkSite("xtremebytes", "Xwt", "xtremebytes.net", "/browse.php", "search", ANIME)

    @Test fun siteXwtclassics() = checkSite("xwtclassics", "Xwt", "xwt-classics.net", "/browse.php", "search", TV)

    @Test fun siteXwtorrents() = checkSite(
        "xwtorrents",
        "Xwt",
        "xtremewrestlingtorrents.net",
        "/browse.php",
        "search",
        TV,
    )

    @Test fun siteCoastalcrew() =
        checkSite("coastalcrew", "ThreeXt", "coastal-crew.bounceme.net", "/selection.php", "search", MOVIES)

    @Test fun siteGoldengate() = checkSite("goldengate", "ThreeXt", "leo-test.store", "/cart.php", "search", MOVIES)

    @Test fun siteThecrazyones() =
        checkSite("thecrazyones", "ThreeXt", "thecrazyones.hopto.org", "/selection.php", "search", ANIME)

    @Test fun siteThefallingangels() = checkSite(
        "thefallingangels",
        "ThreeXt",
        "tfa.tf",
        "/selection.php",
        "search",
        APPS,
    )

    @Test fun siteAidoruonline() =
        checkSite("aidoruonline", "TorrentTrader", "aidoru-online.me", "/get_ttable.php", "searchstr", MOVIES)

    @Test fun siteKrazyzone() =
        checkSite("krazyzone", "TorrentTrader", "krazyzone.net", "/torrents-search.php", "search", AUDIO)

    @Test fun siteMmaTorrents() =
        checkSite("mma-torrents", "TorrentTrader", "mma-torrents.com", "/torrents.php", "search", AUDIO)

    @Test fun siteOrder66() = checkSite(
        "order66",
        "TorrentTrader",
        "executeorder66.info",
        "/torrents.php",
        "search",
        APPS,
    )

    @Test fun siteSktorrentOrg() =
        checkSite("sktorrent-org", "TorrentTrader", "sktorrent.org", "/torrents-search.php", "search", APPS)

    @Test fun site4Thd() = checkSite("4thd", "GazelleHtml", "4thd.xyz", "/torrents.php", "title", MOVIES)

    @Test fun siteBjshare() = checkSite("bjshare", "GazelleHtml", "bj-share.info", "/torrents.php", "searchstr", MOVIES)

    @Test fun siteBorgzelle() = checkSite("borgzelle", "GazelleHtml", "borgzelle.borg", "/browse.php", "search", TV)

    @Test fun siteBrasiltracker() =
        checkSite("brasiltracker", "GazelleHtml", "brasiltracker.org", "/torrents.php", "searchstr", AUDIOBOOKS)

    @Test fun siteCgpeers() = checkSite("cgpeers", "GazelleHtml", "cgpeers.to", "/torrent/browse", "title", OTHER)

    @Test fun siteDreamingtree() =
        checkSite("dreamingtree", "GazelleHtml", "dreamingtree.org", "/torrents.php", "searchstr", AUDIO)

    @Test fun siteIndietorrents() =
        checkSite("indietorrents", "GazelleHtml", "www.indietorrents.com", "/torrents.php", "searchstr", AUDIO)

    @Test fun siteJpopsuki() = checkSite("jpopsuki", "GazelleHtml", "jpopsuki.eu", "/ajax.php", "searchstr", AUDIO)

    @Test fun siteMadsrevolution() =
        checkSite("madsrevolution", "GazelleHtml", "madsrevolution.net", "/torrents.php", "searchstr", MOVIES)

    @Test fun sitePhoenixproject() =
        checkSite("phoenixproject", "GazelleHtml", "phoenixproject.app", "/torrents.php", "searchstr", APPS)

    @Test fun siteImmortuos() = checkSite(
        "immortuos",
        "Unit3dHtml",
        "immortuos.life",
        "/filterTorrents",
        "search",
        MOVIES,
    )

    @Test fun siteZappateers() = checkSite(
        "zappateers",
        "Unit3dHtml",
        "zappateers.com",
        "/torrents/filter",
        "search",
        AUDIO,
    )
}
