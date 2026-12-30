package torrentsearch.providers

import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.BuiltInProviders
import torrentsearch.DownloadType
import torrentsearch.ProviderAccess
import torrentsearch.internal.forEachEntry
import torrentsearch.models.Category
import torrentsearch.models.ProviderConfig
import torrentsearch.models.ProviderResult
import torrentsearch.models.TorrentQuery
import torrentsearch.serverWith
import torrentsearch.success
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MemberSearchTest {
    @Test
    fun imdbSearchOverridesTitleMode() = runTest {
        val server = serverWith("No results")
        val config = ProviderConfig(cookies = listOf("sid=user"))
        val site = BuiltInProviders.create("karagarga", server.client, config)
        site.search(TorrentQuery(imdbId = "tt1234567")).success()
        val fields = server.urls.single().parameters
        assertEquals(listOf("imdb"), fields.getAll("search_type"))
        assertEquals("tt1234567", fields["search"])
    }

    @Test
    fun tmdbSearchWithoutTitle() = runTest {
        val server = serverWith("""{"items":[]}""")
        val site = BuiltInProviders.create("flood", server.client, ProviderConfig(apiKey = "key"))
        site.search(TorrentQuery(tmdbId = 123)).success()
        assertEquals(listOf("123"), server.urls.single().parameters.getAll("tmdb_id"))
    }

    @Test
    fun torrentDayCategorySelection() = runTest {
        val server = serverWith("[]")
        val config = ProviderConfig(cookies = listOf("sid=user"))
        val site = BuiltInProviders.create("torrentday", server.client, config)
        site.search(TorrentQuery("Example", Category.GAMES)).success()
        assertEquals("10;4;18;8;9;q=Example", server.urls.single().encodedQuery)
    }

    @Test
    fun alternateLoginsShareDefinitions() {
        mapOf(
            "pwtorrents" to "pwtorrents2fa",
            "totheglory" to "totheglory2fa",
            "fappaizuri" to "fappaizuri2fa",
            "trezzor" to "trezzorcookie",
        ).forEachEntry { alias, name ->
            assertSame(assertNotNull(BuiltInProviders.find(name)), BuiltInProviders.find(alias))
        }
    }

    @Test
    fun scopedApiCredentialsAndMalformedRows() = runTest {
        val definition = discovery(
            "test", "Test", listOf("https://site.example"), memberSearch(category = "cat[]"),
            JsonListing("items"), setOf(DownloadType.TORRENT_FILE),
            categories = mapOf(Category.MOVIES to "1,2"), access = ProviderAccess.PRIVATE,
            auth = bearerAccount,
        )
        val server =
            serverWith(
                """
            {"items":[{},{"name":"Ad","download_url":"https://elsewhere.example/1"},
            {"name":"Example","download_url":"/file/7","size":500,"seeders":10}]}
        """,
            )
        assertIs<ProviderResult.Error.LoginRefused>(definition.create(server.client).latest())
        assertTrue(server.urls.isEmpty())
        val provider = definition.create(server.client, ProviderConfig(apiKey = "sample"))
        val item = provider.search(TorrentQuery("Example", Category.MOVIES)).success().torrents.single()
        assertEquals("Bearer sample", server.requests.single().headers[HttpHeaders.Authorization])
        assertEquals(listOf("1", "2"), server.urls.single().parameters.getAll("cat[]"))
        assertEquals("https://site.example/file/7", item.torrentUrl)
        assertEquals(true, item.isPrivate)
        assertNull(provider.downloadRequest(item)?.headers?.get(HttpHeaders.Authorization))
        assertNull(
            provider.downloadRequest(
                item.toBuilder().apply {
                    torrentUrl = "https://foreign.example/7"
                }.build(),
            ),
        )
    }

    @Test
    fun legacyCharacterTables() {
        fun verify(charset: LegacyCharset, symbol: String, code: String) {
            assertEquals("%$code", charset.encode(symbol))
            assertEquals(symbol, decodePage(byteArrayOf(code.toInt(16).toByte()), charset.label))
        }
        verify(LegacyCharset.CYRILLIC, "Я", "DF")
        verify(LegacyCharset.ARABIC, "ب", "C8")
        verify(LegacyCharset.CENTRAL, "Ą", "A1")
        verify(LegacyCharset.WESTERN, "€", "80")
        verify(LegacyCharset.HEBREW, "א", "E0")
        verify(LegacyCharset.THAI, "ก", "A1")
        verify(LegacyCharset.WINDOWS_CENTRAL, "Š", "8A")
        verify(LegacyCharset.LATIN, "é", "E9")
    }
}
