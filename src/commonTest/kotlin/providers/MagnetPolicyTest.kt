package torrentsearch.providers

import io.ktor.http.decodeURLQueryComponent
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.ProviderAccess
import torrentsearch.models.Protocol
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentGroups
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MagnetPolicyTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"
    private val file = "https://tracker.example/download/passkey"
    private val supplied = "magnet:?xt=urn:btih:$hash&tr=https%3A%2F%2Ftracker.example%2Fpasskey"
    private val addresses = listOf("https://tracker.example")
    private val config = ProviderConfig(apiKey = "key")

    @Test
    fun publicProvidersOptIn() {
        val public = BuiltInProviders.definitions.filter { it.access == ProviderAccess.PUBLIC }
        assertEquals(
            setOf(
                "piratebay", "yts", "eztv", "1337x", "nyaa", "libre",
                "crackingpatching", "ebookbay", "mactorrentsdownload", "plugintorrent", "pornrips", "vstorrent",
                "vsttorrents", "catorrent", "pctorrent", "sosulki", "bigfangroup", "megapeer", "0magnet", "52bt",
                "acgrip", "anisource", "blueroms", "btetree", "btdirectory", "damagnet", "dmhy", "ehentai",
                "extratorrent-st", "filemood", "freejavtorrent", "kickasstorrents-to", "kickasstorrents-ws",
                "limetorrents", "linuxtracker", "magnetcat", "magnetdownload", "mikan", "mixtapetorrent",
                "mypornclub", "nipponsei", "onejav", "pornxlab", "postman", "rintornet", "rutor", "sexypics",
                "shanaproject", "skidrowrepack", "sukebeinyaasi", "tokyotosho", "torrentby", "torrent9",
                "torrentbyte", "torrentdownload", "torrentdownloads", "torrentkitty", "torrentproject2",
                "torrentsome", "torrenttip", "u3c3", "uindex", "vsthouse", "world-torrent", "xxxclub", "xxxtor",
                "anidex", "bangumi-moe", "byrutor", "internetarchive", "knaben", "subsplease", "torrentscsv",
                "zamundalife", "nzbindex", "showrss",
                "newstudio", "noname-club", "opensharing", "torrent-pirat",
                "anibt", "animetosho", "animetosho-usenet", "nekobt", "pandacd", "pornotorrent",
            ),
            public.map { it.id }.toSet(),
        )
        assertEquals(ProviderAccess.UNKNOWN, znab("feed", "Feed", addresses, Protocol.TORRENT).access)
        assertEquals(ProviderAccess.UNKNOWN, unit3d("tracker", "Tracker", addresses, emptyMap()).access)
    }

    private suspend fun feed(access: ProviderAccess, extra: String = ""): TorrentDescription {
        val server =
            serverWith(
                """
            <rss><channel><item><title>A &amp; B</title><link>https://feed.example/file</link>
              <torznab:attr name="infohash" value="$hash"/>$extra
            </item></channel></rss>
        """,
            )
        val site = znab("feed", "Feed", addresses, Protocol.TORRENT, access = access)
        return site.create(server.client, config).latest().success().torrents.single()
    }

    private suspend fun json(access: ProviderAccess, extra: String = ""): TorrentDescription {
        val server =
            serverWith(
                """
            {"data":[{"id":"1","attributes":{"name":"A & B","info_hash":"$hash","download_link":"$file"$extra}}]}
        """,
            )
        val site = unit3d("tracker", "Tracker", addresses, emptyMap(), access = access)
        return site.create(server.client, config).latest().success().torrents.single()
    }

    @Test
    fun generatedMagnetsArePublicOnly() = runTest {
        for (access in ProviderAccess.entries) {
            for (item in listOf(feed(access), json(access))) {
                if (access != ProviderAccess.PUBLIC) {
                    assertNull(item.magnetUrl)
                    assertEquals(assertNotNull(item.torrentUrl), item.preferredDownloadUrl(access))
                    continue
                }
                val parts = assertNotNull(item.magnetUrl).split("&tr=")
                assertEquals("magnet:?xt=urn:btih:$hash&dn=A%20%26%20B", parts.first())
                val trackers = parts.drop(1).map { it.decodeURLQueryComponent() }
                assertEquals(7, trackers.size)
                assertEquals(7, trackers.distinct().size)
                assertContains(trackers, "udp://open.tracker.cl:1337/announce")
                assertTrue(trackers.all { it.startsWith("udp://") && it.endsWith("/announce") })
            }
        }
    }

    @Test
    fun onlyPublicTorrentsCanUseAHashAlone() = runTest {
        val server =
            serverWith(
                """
            <rss><channel><item><title>Example</title>
              <torznab:attr name="infohash" value="$hash"/>
              <torznab:attr name="private" value="0"/>
            </item></channel></rss>
        """,
            )
        for (access in ProviderAccess.entries) {
            val site = znab("feed", "Feed", addresses, Protocol.TORRENT, access = access)
            val result = site.create(server.client, config).latest()
            if (access == ProviderAccess.PUBLIC) {
                assertNotNull(result.success().torrents.single().magnetUrl)
            } else {
                assertIs<ProviderResult.Error.UnexpectedPage>(result)
            }
        }
        val usenet = znab("news", "News", addresses, Protocol.USENET, access = ProviderAccess.PUBLIC)
        assertIs<ProviderResult.Error.UnexpectedPage>(usenet.create(server.client, config).latest())
    }

    @Test
    fun privateReleaseOverridesPublicSite() = runTest {
        val xml = feed(ProviderAccess.PUBLIC, """<torznab:attr name="private" value="1"/>""")
        val data = json(ProviderAccess.PUBLIC, ""","is_private":true""")
        assertNull(xml.magnetUrl)
        assertNull(data.magnetUrl)
        val both = json(ProviderAccess.PUBLIC, ""","private":1,"magnet_link":"$supplied"""")
        assertEquals(supplied, both.magnetUrl)
        assertEquals(true, both.isPrivate)
        assertEquals(file, both.toBuilder().build().preferredDownloadUrl(ProviderAccess.PUBLIC))
    }

    @Test
    fun originalLinksStayIntact() = runTest {
        val escaped = supplied.replace("&", "&amp;")
        for (access in ProviderAccess.entries) {
            val xml = feed(access, """<torznab:attr name="magneturl" value="$escaped"/>""")
            val data = json(access, ""","magnet_link":"$supplied"""")
            for (item in listOf(xml, data)) {
                assertEquals(supplied, item.magnetUrl)
                assertEquals(item.torrentUrl, item.preferredDownloadUrl())
                val preferred = if (access == ProviderAccess.PUBLIC) supplied else item.torrentUrl
                assertEquals(preferred, item.preferredDownloadUrl(access))
                val magnetOnly = item.toBuilder().apply { torrentUrl = null }.build()
                assertEquals(supplied, magnetOnly.preferredDownloadUrl(access))
            }
        }
    }

    @Test
    fun groupingDoesNotExchangeTrackersOrCredentials() = runTest {
        val groups = TorrentGroups()
        groups.add(feed(ProviderAccess.PUBLIC))
        groups.add(json(ProviderAccess.PRIVATE, ""","magnet_link":"$supplied""""))
        val sources = groups.results().single()
        assertEquals(2, sources.size)
        assertFalse("passkey" in assertNotNull(sources.first().magnetUrl))
        assertEquals("https://feed.example/file", sources.first().torrentUrl)
        assertEquals(supplied, sources.last().magnetUrl)
        assertEquals(file, sources.last().preferredDownloadUrl())
    }
}
