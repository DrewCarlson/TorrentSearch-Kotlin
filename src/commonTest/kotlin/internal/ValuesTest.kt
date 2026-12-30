package torrentsearch.internal

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlin.time.measureTime

class ValuesTest {

    @Test
    fun readsSizes() {
        assertEquals(1503238553L, parseSize("1.4 GB"))
        assertEquals(1503238553L, parseSize("1.4 GB34"))
        assertEquals(1_073_112_678L, parseSize("1,023.4 MiB"))
        assertEquals(734003200L, parseSize("700MB"))
        assertEquals(512L, parseSize("512 Bytes".replace("Bytes", "B")))
        assertNull(parseSize("N/A"))
        assertNull(parseSize(""))
        assertEquals(1503238553L, parseSize("Size 7: 1.4 GB"))
    }

    @Test
    fun longNumbersAreReadQuickly() {
        val time = measureTime { assertNull(parseSize("1".repeat(100_000))) }
        assertTrue(time < 5.seconds, "took $time")
    }

    @Test
    fun hashesAreAlwaysLowerCaseHex() {
        val hash = "dd8255ecdc7ca55fb0bbf81323d87062db1f6d1c"
        assertEquals(hash, findInfoHash("magnet:?xt=urn:btih:${hash.uppercase()}&dn=Big+Buck+Bunny"))
        assertEquals(hash, findInfoHash("magnet:?dn=Big+Buck+Bunny&xt=urn:btih:$hash"))
        assertEquals(hash, normalizeInfoHash("3WBFL3G4PSSV7MF37AJSHWDQMLNR63I4"))
        assertNull(normalizeInfoHash("0".repeat(40)))
        assertNull(normalizeInfoHash("dd8255"))
        assertNull(findInfoHash("https://example.org/?xt=urn:btih:$hash"))
    }

    @Test
    fun unknownImdbIdsAreNull() {
        assertEquals("tt0080339", normalizeImdbId("80339"))
        assertEquals("tt0080339", normalizeImdbId("tt0080339"))
        assertEquals("tt21340594", normalizeImdbId("tt21340594"))
        listOf(null, "", "tt", "0", "tt0", "tt0000000", "abc").forEach { assertNull(normalizeImdbId(it), "$it") }
    }

    @Test
    fun readsMailDates() {
        assertEquals(Instant.parse("2026-12-27T09:15:00Z"), parseMailDate("Sun, 27 Dec 2026 10:15:00 +0100"))
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), parseMailDate("Fri, 2 Jan 2026 03:04:05 GMT"))
        assertNull(parseMailDate("yesterday"))
        assertNull(parseMailDate("Fri, 31 Feb 2026 03:04:05 GMT"))
    }

    @Test
    fun cleansBaseUrls() {
        assertEquals("https://eztvx.to", cleanBaseUrl(" https://eztvx.to/api/ ", "/api/get-torrents", "/api"))
        assertEquals("http://localhost:8080/eztv", cleanBaseUrl("http://localhost:8080/eztv/"))
        assertFailsWith<IllegalArgumentException> { cleanBaseUrl("eztvx.to") }
        assertFailsWith<IllegalArgumentException> { cleanBaseUrl("https://") }
    }
}
