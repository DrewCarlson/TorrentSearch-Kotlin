package torrentsearch.web.components

import androidx.compose.runtime.Composable
import org.jetbrains.compose.web.css.*
import org.jetbrains.compose.web.dom.A
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Text
import torrentsearch.BuiltInProviders
import torrentsearch.ProviderAccess
import torrentsearch.models.TorrentDescription
import torrentsearch.web.toHumanReadableSize

@Composable
fun TorrentItem(
    torrent: TorrentDescription,
    onResolve: (TorrentDescription) -> Unit,
) {
    Div({
        style {
            width(100.percent)
            display(DisplayStyle.Flex)
            gap(1.5.em)
            marginTop(.5.em)
            marginBottom(.5.em)
            justifyContent(JustifyContent.SpaceBetween)
        }
    }) {
        Div({ style { width(100.px) } }) {
            Text(torrent.provider)
        }
        Div({
            title("Info hash: ${torrent.hash ?: "(unresolved)"}")
            style { property("margin-right", "auto") }
        }) {
            Text(torrent.title)
        }
        Div {
            Text(torrent.size?.toHumanReadableSize() ?: "(no size)")
        }
        Div({
            style { width(100.px) }
        }) { Text("Seeds (${torrent.seeds ?: "?"})") }
        Div({
            style { width(100.px) }
        }) { Text("Peers (${torrent.leechers ?: "?"})") }
        Div {
            val access = BuiltInProviders.find(torrent.provider)?.access ?: ProviderAccess.UNKNOWN
            val download = torrent.preferredDownloadUrl(access)
            if (download != null) {
                A(download) {
                    Text("Download")
                }
            } else {
                A(href = "#", attrs = {
                    onClick { onResolve(torrent) }
                }) {
                    Text("Resolve")
                }
            }
        }
        Div {
            if (torrent.infoUrl.isNullOrBlank()) {
                Text("(no url)")
            } else {
                A(torrent.infoUrl) {
                    Text("View")
                }
            }
        }
    }
}
