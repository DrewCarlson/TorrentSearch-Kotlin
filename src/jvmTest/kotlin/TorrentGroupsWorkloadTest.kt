package torrentsearch

import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentGroups
import kotlin.test.Test
import kotlin.test.assertEquals

class TorrentGroupsWorkloadTest {
    @Test
    fun repeatedPagesRetainOneCopyOfEachSource() {
        val items = List(10_000) { index ->
            TorrentDescription("site${index % 2}", "Release") {
                hash = (index / 2 + 1).toString(16).padStart(40, '0')
            }
        }
        val groups = TorrentGroups()
        repeat(3) { items.forEach(groups::add) }
        val results = groups.results()
        assertEquals(5_000, results.size)
        assertEquals(items, results.flatten())
    }
}
