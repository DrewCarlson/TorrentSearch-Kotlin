package torrentsearch.models

import torrentsearch.internal.findInfoHash
import torrentsearch.internal.normalizeInfoHash

/** Collect pages in arrival order. Keep independent sources even when their hashes match. */
public class TorrentGroups {
    private data class Source(val provider: String, val protocol: Protocol, val id: String?, val hash: String?)

    private val seen = mutableSetOf<Source>()
    private val hashes = mutableMapOf<String, MutableList<TorrentDescription>>()
    private val groups = mutableListOf<MutableList<TorrentDescription>>()

    public fun add(torrent: TorrentDescription) {
        val hash = if (torrent.protocol == Protocol.TORRENT) {
            torrent.hash?.let(::normalizeInfoHash) ?: torrent.magnetUrl?.let(::findInfoHash)
        } else null
        val id = torrent.id?.takeIf { it.isNotBlank() }
        if (id != null || hash != null) {
            if (!seen.add(Source(torrent.provider, torrent.protocol, id, hash))) return
        }
        val group = if (hash == null) newGroup() else hashes.getOrPut(hash, ::newGroup)
        group.add(torrent)
    }

    private fun newGroup(): MutableList<TorrentDescription> = mutableListOf<TorrentDescription>().also(groups::add)

    public fun results(): List<List<TorrentDescription>> = groups.map { it.toList() }
}
