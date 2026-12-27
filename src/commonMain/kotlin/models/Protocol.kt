package torrentsearch.models

/** How the content of a result is downloaded. */
public enum class Protocol {
    /** With a magnet link or a .torrent file. */
    TORRENT,

    /** With an .nzb file. */
    USENET,
}
