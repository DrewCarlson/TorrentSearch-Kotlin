package torrentsearch

import torrentsearch.models.Protocol
import torrentsearch.models.TorrentDescription
import torrentsearch.models.TorrentGroups
import kotlin.test.Test
import kotlin.test.assertEquals

class TorrentGroupsTest {
    private val hash = "0123456789abcdef0123456789abcdef01234567"

    @Test
    fun keepsDistinctSourcesAndDoesNotChangeEarlierSnapshots() {
        val first = TorrentDescription(provider = "first", title = "Example", id = "1", hash = hash)
        val second =
            TorrentDescription(
                provider = "second",
                title = "Other title",
                id = "1",
                magnetUrl = "magnet:?xt=urn:btih:${hash.uppercase()}",
            )
        val groups = TorrentGroups()
        groups.add(first)
        val before = groups.results()
        groups.add(first)
        groups.add(second)
        assertEquals(listOf(listOf(first)), before)
        assertEquals(listOf(listOf(first, second)), groups.results())
    }

    @Test
    fun distinctEncodesCanShareAListingId() {
        val groups = TorrentGroups()
        val first = TorrentDescription(provider = "site", title = "Example", id = "1", hash = hash)
        groups.add(first)
        groups.add(first.toBuilder().apply { hash = "f".repeat(40) }.build())
        assertEquals(2, groups.results().size)
    }

    @Test
    fun neverMergesByTitleOrAcrossProtocols() {
        val groups = TorrentGroups()
        groups.add(TorrentDescription(provider = "a", title = "Same", id = "1", hash = hash))
        groups.add(TorrentDescription(provider = "a", title = "Same", id = "1", protocol = Protocol.USENET))
        groups.add(TorrentDescription(provider = "b", title = "Same", id = "1", protocol = Protocol.USENET))
        repeat(2) { groups.add(TorrentDescription(provider = "a", title = "Same", hash = "invalid")) }
        assertEquals(5, groups.results().size)
    }
}
