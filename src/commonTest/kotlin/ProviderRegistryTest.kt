package torrentsearch

import kotlinx.coroutines.test.runTest
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category.ALL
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
import torrentsearch.models.Category.VIDEO
import torrentsearch.models.Category.XXX
import torrentsearch.models.CredentialField.API_KEY
import torrentsearch.models.CredentialField.COOKIES
import torrentsearch.models.CredentialField.PASSWORD
import torrentsearch.models.CredentialField.PIN
import torrentsearch.models.CredentialField.USERNAME
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderCredentials
import torrentsearch.models.SearchParam.IMDB_ID
import torrentsearch.models.SearchParam.TVDB_ID
import torrentsearch.models.TorrentQuery
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ProviderRegistryTest {
    private val cookies = ProviderConfig(cookies = listOf("sid=member"))
    private val account = ProviderCredentials(username = "user", password = "pw")
    private val token = ProviderConfig(apiKey = "token")

    private fun site(id: String) = assertNotNull(BuiltInProviders.find(id), id)

    @Test
    fun contentDescriptionsAllowUnfilteredSearches() {
        val general = listOf(
            "btdirectory",
            "damagnet",
            "filemood",
            "magnetdownload",
            "torrentby",
            "torrentkitty",
            "torrentproject2",
        )
        val query = TorrentQuery("Example", category = ALL)
        for (id in general) {
            val definition = site(id)
            assertEquals(setOf(ALL), definition.contentCategories, id)
            assertEquals(setOf(ALL), definition.capabilities.categories, id)
            assertTrue(definition.canSearch(query), id)
        }
        for (id in listOf("mvgroupforum", "mvgroupmain")) {
            val definition = site(id)
            assertEquals(setOf(DOCUMENTARIES), definition.contentCategories, id)
            assertTrue(definition.canSearch(query, cookies), id)
            assertEquals(CategoryFiltering.NONE, definition.categoryFiltering(DOCUMENTARIES), id)
        }
        val learningSites = mapOf(
            "thegeeks" to setOf(AUDIOBOOKS, BOOKS, DOCUMENTARIES, TV, VIDEO),
            "theoccult" to setOf(AUDIO, BOOKS, VIDEO),
            "theplace" to setOf(AUDIO, BOOKS, VIDEO),
            "theshow" to setOf(APPS, AUDIO, BOOKS, MUSIC, TV, VIDEO),
            "thevault" to setOf(APPS, AUDIO, BOOKS, VIDEO),
        )
        learningSites.forEachEntry { id, content ->
            val definition = site(id)
            assertEquals(content, definition.contentCategories, id)
            assertEquals(setOf(ALL, OTHER), definition.capabilities.categories, id)
            assertTrue(definition.canSearch(query, cookies), id)
        }
    }

    @Test
    fun otherOnlyContentRequiresAnExplicitException() {
        val otherOnly = BuiltInProviders.definitions.filter { it.contentCategories == setOf(OTHER) }
        assertEquals(emptySet(), otherOnly.map { it.id }.toSet())
    }

    @Test
    fun contentHintsDoNotAddRequestFilters() {
        val specialists = mapOf(
            setOf(ANIME) to "dmhy tokyotosho bangumi-moe animelayer bakabt animetorrentsro shakaw",
            setOf(XXX) to "gay-torrents u3c3",
            setOf(APPS) to "crackingpatching mactorrentsdownload teamos",
            setOf(BOOKS, AUDIOBOOKS, COMICS) to "ebookbay",
            setOf(AUDIO, MUSIC) to "metaltracker",
            setOf(AUDIO, APPS) to "proaudiotorrents",
            setOf(ANIME, COMICS, MUSIC, XXX) to "comicat",
            setOf(ANIME, COMICS, MUSIC) to "miobt",
            setOf(MOVIES, TV) to "flood",
            setOf(MOVIES, TV, ANIME, DOCUMENTARIES, AUDIO, MUSIC, OTHER, XXX) to "bithdtv",
            setOf(MOVIES, MUSIC, BOOKS) to "karagarga",
            setOf(GAMES) to "bitgamer",
        )
        specialists.forEachEntry { expected, names ->
            for (name in names.split(' ')) {
                val definition = site(name)
                assertEquals(expected, definition.contentCategories, name)
                assertEquals(setOf(ALL), definition.capabilities.categories, name)
                assertEquals(setOf(ALL), definition.categories.keys, name)
                assertEquals(CategoryFiltering.UNSUPPORTED, definition.categoryFiltering(expected.first()), name)
            }
        }
        for (name in listOf("limetorrents", "rutor")) assertEquals(setOf(ALL), site(name).contentCategories)
        assertEquals(site("nyaa").capabilities.categories - ALL, site("nyaa").contentCategories)
    }

    @Test
    fun hostMatchingFallsBackToOneAlternateSpelling() = with(BuiltInProviders) {
        assertEquals(candidatesByHost("nyaa.si"), candidatesByHost("WWW.NYAA.SI."))
        assertSame(site("nyaa"), findByHost("www.nyaa.si"))
        assertSame(site("nyaa"), resolveByHost("www.nyaa.si", providerId = "NyaaSi"))
        assertSame(site("gingadaddy"), resolveByHost("gingadaddy.com", Protocol.USENET))
        assertNull(resolveByHost("gingadaddy.com", Protocol.TORRENT))
        assertNull(resolveByHost("www.kinozal.me"))
        assertSame(site("kinozal-magnet"), resolveByHost("www.kinozal.me", download = DownloadType.MAGNET))
        assertNull(findByHost("www.www.nyaa.si"))
        assertNull(findByHost("foo.nyaa.si"))
    }

    @Test
    fun routesHaveStableIdentityAcrossNamesAndProtocols() {
        for (definition in BuiltInProviders.definitions) {
            assertContains(BuiltInProviders.routesFor(definition.serviceId), definition)
            for (name in buildSet {
                addAll(definition.aliases)
                add(definition.displayName)
                add(definition.id)
            }) {
                assertSame(definition, site(name.uppercase()))
            }
        }
        mapOf(
            "animetosho" to setOf("animetosho", "animetosho-usenet"),
            "eztv" to setOf("eztv", "eztvl"),
            "hellashut" to setOf("hellashut", "hellashut-api"),
            "kinozal" to setOf("kinozal", "kinozal-magnet"),
            "mvgroup" to setOf("mvgroupforum", "mvgroupmain"),
            "postman" to setOf("postman", "postman-api"),
        ).forEachEntry { service, ids ->
            assertEquals(ids, BuiltInProviders.routesFor(service.uppercase()).map { it.id }.toSet())
        }
        assertNotEquals(site("52pt").serviceId, site("nanyangpt").serviceId)
        assertTrue(BuiltInProviders.routesFor("missing").isEmpty())
    }

    @Test
    fun allSharedTorrentHostsExposeBothCandidates() {
        val pairs = mapOf(
            "52pt nanyangpt" to "52pt.site",
            "eztv eztvl" to "eztv.tf eztv.wf eztv.yt eztv1.xyz eztvx.to",
            "mvgroupforum mvgroupmain" to "forums.mvgroup.org",
            "hellashut hellashut-api" to "hellashut.de hellashut.net",
            "kickasstorrents-to kickasstorrents-ws" to "katcr.to kickasstorrent.cr kickasstorrents.unblockninja.com",
            "kinozal kinozal-magnet" to
                "kinozal-guru.appspot.com kinozal-tv.appspot.com kinozal.guru kinozal.me kinozal.tv",
            "postman postman-api" to "tracker2.postman.i2p",
        )
        pairs.forEachEntry { providers, hosts ->
            for (host in hosts.split(' ')) {
                val candidates = BuiltInProviders.candidatesByHost(host.uppercase() + ".", Protocol.TORRENT)
                assertEquals(providers.split(' ').toSet(), candidates.map { it.id }.toSet(), host)
                assertEquals(2, candidates.size)
                assertNull(BuiltInProviders.findByHost(host, Protocol.TORRENT))
                for (candidate in candidates) {
                    assertSame(candidate, BuiltInProviders.resolveByHost(host, providerId = candidate.id))
                }
            }
        }
    }

    @Test
    fun resolutionRejectsTiesAndContradictions() = with(BuiltInProviders) {
        assertEquals("52pt", candidatesByHost("52pt.site").first().id)
        assertEquals("52pt", resolveByHost("52pt.site")?.id)
        assertNull(resolveByHost("forums.mvgroup.org", config = cookies))
        assertEquals("mvgroupforum", resolveByHost("forums.mvgroup.org", searchPath = "/forumtracker.php")?.id)
        assertEquals("mvgroupmain", resolveByHost("forums.mvgroup.org", searchPath = "/maintracker.php")?.id)
        assertNull(resolveByHost("forums.mvgroup.org", searchPath = "/tracker.php"))
        assertNull(resolveByHost("dasunerwartete.biz", config = cookies, searchPath = "/api.php"))
        assertNull(resolveByHost("kinozal.tv"))
        assertEquals("kinozal-magnet", resolveByHost("kinozal.tv", download = DownloadType.MAGNET)?.id)
        assertNull(resolveByHost("kinozal.tv", providerId = "kinozal", download = DownloadType.MAGNET))
        assertNull(resolveByHost("feed.animetosho.net"))
        assertEquals("animetosho-usenet", resolveByHost("feed.animetosho.org", Protocol.USENET)?.id)
        assertNull(resolveByHost("feed.animetosho.net", Protocol.USENET, providerId = "animetosho"))
        assertEquals("nyaa", resolveByHost("NYAA.SI.", providerId = "NyaaSi")?.id)
        assertNull(resolveByHost("nyaa.si", providerId = "missing"))
        assertNull(resolveByHost("nyaa.si", providerId = "eztv"))
        assertTrue(candidatesByHost("nyaa.si.example").isEmpty())
        assertTrue(candidatesByHost("https://nyaa.si/").isEmpty())
    }

    @Test
    fun credentialsCanDisambiguateSeparateRoutes() = with(BuiltInProviders) {
        val pass = ProviderCredentials(passkey = "pass")
        assertEquals("hellashut-api", resolveByHost("hellashut.net", config = ProviderConfig(pass))?.id)
        assertEquals("hellashut", resolveByHost("hellashut.net", config = cookies)?.id)
        assertNull(resolveByHost("hellashut.net", config = ProviderConfig(pass, cookies = cookies.cookies)))
        assertNull(resolveByHost("hellashut.net", config = token))
        assertNull(resolveByHost("eztvx.to"))
        assertEquals("eztv", resolveByHost("eztvx.to", config = ProviderConfig())?.id)
        assertEquals("eztvl", resolveByHost("eztvx.to", config = cookies)?.id)
        assertNull(resolveByHost("eztvx.to", config = ProviderConfig(ProviderCredentials(username = "partial"))))
        assertNull(resolveByHost("eztvx.to", config = token))
        assertEquals("postman-api", resolveByHost("tracker2.postman.i2p", config = token)?.id)
    }

    @Test
    fun credentialsAreCompleteAlternatives() {
        for (definition in BuiltInProviders.definitions) {
            assertEquals(
                listOf(definition.requiredCredentials) + definition.alternativeCredentials,
                definition.authenticationOptions.map { it.credentials },
            )
            for (option in definition.authenticationOptions) {
                assertTrue(option.credentials.containsAll(option.searchCredentials))
                assertEquals(option.credentials.isEmpty(), option.accepts(ProviderConfig()))
                assertTrue(option.searchPath.isNotEmpty() || definition.isSample, definition.id)
            }
        }
        val pin = site("ncore")
        assertNull(pin.authenticationFor(ProviderConfig(account)))
        assertEquals(setOf(COOKIES), pin.authenticationFor(cookies)?.credentials)
        val complete = ProviderCredentials(username = "user", password = "pw", pin = "123")
        assertEquals(setOf(USERNAME, PASSWORD, PIN), pin.authenticationFor(ProviderConfig(complete))?.credentials)
        assertEquals(
            setOf(COOKIES),
            pin.authenticationFor(ProviderConfig(complete, cookies = cookies.cookies))?.credentials,
        )
        assertNull(pin.authenticationFor(ProviderConfig(cookies = listOf("=bad", "sid=", "invalid"))))
        assertNull(site("hdturk").authenticationFor(cookies))
        val csrf = ProviderConfig(ProviderCredentials(csrfToken = "csrf"), cookies = cookies.cookies)
        assertNotNull(site("hdturk").authenticationFor(csrf))
        assertNull(site("avistaz").authenticationFor(ProviderConfig(account)))
        assertEquals(setOf(API_KEY), site("avistaz").authenticationFor(token)?.credentials)
        assertEquals(
            setOf(USERNAME, PASSWORD),
            site("speedapp").authenticationFor(ProviderConfig(account))?.credentials,
        )
        assertNull(site("aither").authenticationFor(ProviderConfig(apiKey = " ")))
        assertEquals(setOf(API_KEY), site("nzbindex").optionalCredentials)
        assertEquals(setOf(API_KEY), site("headphones-vip").optionalCredentials)
    }

    @Test
    fun searchOnlyAndDownloadCredentialsDiffer() {
        val nexus = site("13city-api")
        assertNull(nexus.authenticationFor(token))
        assertEquals(setOf(API_KEY), nexus.authenticationFor(token, searchOnly = true)?.searchCredentials)
        assertNotNull(nexus.authenticationFor(ProviderConfig(ProviderCredentials(passkey = "pass"), apiKey = "key")))
        assertNotNull(site("dirtybytes").authenticationFor(token, searchOnly = true))
        assertNull(site("dirtybytes").authenticationFor(token))
        assertNull(site("beyondhd").authenticationFor(token, searchOnly = true))
    }

    @Test
    fun accessReflectsTheSelectedLogin() {
        for (id in listOf("newstudio", "noname-club")) {
            assertEquals(ProviderAccess.PUBLIC, site(id).authenticationFor(ProviderConfig())?.access)
            assertEquals(ProviderAccess.SEMI_PRIVATE, site(id).authenticationFor(cookies)?.access)
        }
        for (id in listOf("musebootlegs", "nethd")) assertEquals(ProviderAccess.SEMI_PRIVATE, site(id).access)
        for (route in BuiltInProviders.routesFor("animetosho")) {
            assertEquals(ProviderAccess.PUBLIC, route.access)
            assertNotNull(route.authenticationFor(ProviderConfig()))
        }
    }

    @Test
    fun alternateApiRemainsSelectableAfterConstruction() = runTest {
        val definition = site("dasunerwartete-api")
        assertEquals("/torrents_search.php", definition.authenticationFor(cookies)?.searchPath)
        val path = definition.authenticationFor(
            ProviderConfig(account, apiKey = "xml", cookies = cookies.cookies),
        )?.searchPath
        assertEquals("/api.php", path)
        val server = serverWith("<rss><channel/></rss>")
        val provider = definition.create(server.client)
        provider.enable("xml")
        provider.latest().success()
        assertEquals(path, server.urls.single().encodedPath)
        assertEquals("xml", server.urls.single().parameters["apikey"])
    }

    @Test
    fun categoryFilteringDescribesTheSelectedCategory() {
        assertEquals(CategoryFiltering.LOCAL, site("arabscene").categoryFiltering(MOVIES))
        assertEquals(CategoryFiltering.SERVER, site("arabscene").categoryFiltering(APPS))
        assertEquals(CategoryFiltering.LOCAL, site("hdonly").categoryFiltering(TV))
        assertEquals(CategoryFiltering.LOCAL, site("torrentclaw").categoryFiltering(TV))
        assertEquals(CategoryFiltering.SERVER, site("anibt").categoryFiltering(COMICS))
        assertEquals(CategoryFiltering.SERVER, site("piratebay").categoryFiltering(MOVIES))
        assertEquals(CategoryFiltering.LOCAL, site("piratebay").categoryFiltering(MOVIES, latest = true))
        assertEquals(CategoryFiltering.NONE, site("eztv").categoryFiltering(TV))
        assertEquals(CategoryFiltering.NONE, site("exoticaz").categoryFiltering(XXX))
        assertEquals(CategoryFiltering.UNSUPPORTED, site("eztv").categoryFiltering(MOVIES))
        assertEquals(CategoryFiltering.UNSUPPORTED, site("1337x").categoryFiltering(ALL, latest = true))
    }

    @Test
    fun advertisedImdbKeysAreSentByTheProvider() = runTest {
        val config = ProviderConfig(cookies = cookies.cookies, apiKey = "key")
        for (name in listOf("flood", "norbits", "pixelhd", "nebulance", "torrentsyndikat", "gay-torrents")) {
            val server = serverWith("No results")
            val definition = site(name)
            val key = definition.searchParams.getValue(IMDB_ID)
            definition.create(server.client, config).search(TorrentQuery(imdbId = "tt1234567"))
            assertEquals("tt1234567", server.urls.single().parameters[key], name)
            server.client.close()
        }
    }

    @Test
    fun mediaModesAndQueryEligibilityMatchTheRequestBuilders() {
        val imdb = "tt1234567"
        for (id in listOf("bluetorrents", "torrentclaw")) {
            val tracker = site(id)
            assertFalse(tracker.canSearch(TorrentQuery(imdbId = imdb)))
            assertTrue(tracker.canSearch(TorrentQuery(category = TV, imdbId = imdb, season = 1)))
            assertContains(tracker.supportedIds(SearchMode.EPISODE), IMDB_ID)
        }
        val geek = site("nzbgeek")
        assertContains(geek.supportedIds(SearchMode.MOVIE), IMDB_ID)
        assertEquals(setOf(TVDB_ID), geek.supportedIds(SearchMode.SHOW))
        assertFalse(geek.canSearch(TorrentQuery(category = TV, imdbId = imdb)))
        assertFalse(geek.canSearch(TorrentQuery(category = MUSIC, imdbId = imdb)))
        assertTrue(geek.canSearch(TorrentQuery("Album", MUSIC, imdbId = imdb)))
        assertFalse(site("bluetorrents").canSearch(TorrentQuery(category = GAMES, tmdbId = 42)))
        assertTrue(geek.canSearch(TorrentQuery(category = TV, tvdbId = 123)))
        assertFalse(site("animeworld").canSearch(TorrentQuery(imdbId = imdb, season = 1)))
        assertTrue(site("animeworld").canSearch(TorrentQuery("Show", season = 1)))
        assertFalse(site("aither").canSearch(TorrentQuery(imdbId = imdb, airDate = "2026-01-01")))
        assertTrue(site("aither").canSearch(TorrentQuery(tmdbId = 42)))
        assertFalse(site("yts").canSearch(TorrentQuery("Title", season = 1)))
        assertFalse(site("yts").canSearch(TorrentQuery(imdbId = imdb, airDate = "2026-12-01")))
        assertTrue(site("yts").supportedIds(SearchMode.EPISODE).isEmpty())
        assertTrue(site("eztv").supportedIds(SearchMode.MOVIE).isEmpty())
        assertFalse(site("eztv").canSearch(TorrentQuery("Title")))
        assertFalse(site("eztv").canSearch(TorrentQuery(imdbId = "tt0000000")))
        assertTrue(site("eztv").canSearch(TorrentQuery(imdbId = imdb)))
        assertFalse(site("torrentscsv").canSearch(TorrentQuery("ab")))
        assertTrue(site("torrentscsv").canSearch(TorrentQuery("abc")))
        assertFalse(site("showrss").canSearch(TorrentQuery("Show", page = 2)))
        assertFalse(site("showrss").canSearch(TorrentQuery("Title", MOVIES)))
    }
}
