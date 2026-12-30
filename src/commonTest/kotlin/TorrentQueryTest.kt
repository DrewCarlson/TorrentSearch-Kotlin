package torrentsearch

import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentQuery
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class TorrentQueryTest {

    @Test
    fun addsEpisodeDateOrYear() {
        assertEquals("Show S01E02", TorrentQuery("Show", season = 1, episode = 2).searchText())
        assertEquals("Show S10", TorrentQuery(" Show ", season = 10, year = 2020).searchText())
        assertEquals("Show 2026 12 27", TorrentQuery("Show", airDate = "2026-12-27").searchText())
        assertEquals("Sintel 2010", TorrentQuery("Sintel", year = 2010).searchText())
        assertEquals("Sintel 2010", TorrentQuery("Sintel 2010", year = 2010).searchText())
        assertEquals("1917", TorrentQuery("1917").searchText())
        assertNull(TorrentQuery(season = 1).searchText())
    }

    @Test
    fun refusesInvalidValues() {
        assertFailsWith<IllegalArgumentException> { TorrentQuery(page = 0) }
        assertFailsWith<IllegalArgumentException> { TorrentQuery(airDate = "27.12.2026") }
        assertFailsWith<IllegalArgumentException> { TorrentQuery(episode = 1) }
        assertFailsWith<IllegalArgumentException> { TorrentQuery { episode = 1 } }
    }

    @Test
    fun buildersKeepEverything() {
        val query = TorrentQuery {
            content = "Show"
            season = 1
        }
        assertEquals(TorrentQuery("Show", season = 1), query)

        val torrent = TorrentDescription("site", "Show S01E01") {
            seeds = 5
            grabs = 7
            minimumRatio = 1.5
            hasPassword = false
        }
        assertEquals(torrent, torrent.toBuilder().build())
        assertEquals(torrent.hashCode(), torrent.toBuilder().build().hashCode())
        assertNotEquals(torrent, torrent.toBuilder().apply { grabs = 8 }.build())
    }
}
