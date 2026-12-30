package torrentsearch.providers

import io.ktor.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import torrentsearch.*
import torrentsearch.models.*
import kotlin.test.*

class MemberSearchTest {
    @Test
    fun scopedApiCredentialsAndMalformedRows() = runTest {
        val definition = discovery(
            "test", "Test", listOf("https://site.example"), memberSearch(category = "cat[]"),
            JsonListing("items"), setOf(DownloadType.TORRENT_FILE),
            categories = mapOf(Category.MOVIES to "1,2"), access = ProviderAccess.PRIVATE,
            auth = bearerAccount,
        )
        val server = serverWith("""
            {"items":[{},{"name":"Ad","download_url":"https://elsewhere.example/1"},
            {"name":"Example","download_url":"/file/7","size":500,"seeders":10}]}
        """)
        assertIs<ProviderResult.Error.LoginRefused>(definition.create(server.client).latest())
        assertTrue(server.urls.isEmpty())
        val provider = definition.create(server.client, ProviderConfig(apiKey = "sample"))
        val item = provider.search(TorrentQuery("Example", Category.MOVIES)).success().torrents.single()
        assertEquals("Bearer sample", server.requests.single().headers[HttpHeaders.Authorization])
        assertEquals(listOf("1", "2"), server.urls.single().parameters.getAll("cat[]"))
        assertEquals("https://site.example/file/7", item.torrentUrl)
        assertEquals(true, item.isPrivate)
        assertNull(provider.downloadRequest(item)?.headers?.get(HttpHeaders.Authorization))
        assertNull(provider.downloadRequest(item.toBuilder().apply { torrentUrl = "https://foreign.example/7" }.build()))
    }

    @Test
    fun legacyCharacterTables() {
        for ((charset, symbol, code) in listOf(
            Triple(LegacyCharset.HEBREW, "א", "E0"),
            Triple(LegacyCharset.THAI, "ก", "A1"),
            Triple(LegacyCharset.WINDOWS_CENTRAL, "Š", "8A"),
            Triple(LegacyCharset.LATIN, "é", "E9"),
        )) {
            assertEquals("%$code", charset.encode(symbol))
            assertEquals(symbol, decodePage(byteArrayOf(code.toInt(16).toByte()), charset.label))
        }
    }
}
