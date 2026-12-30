package torrentsearch.web

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestPipeline
import io.ktor.http.path
import io.ktor.http.takeFrom
import kotlinx.browser.window
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.css.DisplayStyle
import org.jetbrains.compose.web.css.FlexDirection
import org.jetbrains.compose.web.css.JustifyContent
import org.jetbrains.compose.web.css.display
import org.jetbrains.compose.web.css.em
import org.jetbrains.compose.web.css.flexDirection
import org.jetbrains.compose.web.css.flexGrow
import org.jetbrains.compose.web.css.flexShrink
import org.jetbrains.compose.web.css.gap
import org.jetbrains.compose.web.css.height
import org.jetbrains.compose.web.css.justifyContent
import org.jetbrains.compose.web.css.marginBottom
import org.jetbrains.compose.web.css.marginTop
import org.jetbrains.compose.web.css.percent
import org.jetbrains.compose.web.css.width
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.renderComposable
import org.w3c.dom.url.URLSearchParams
import torrentsearch.TorrentSearch
import torrentsearch.models.Category
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchResult
import torrentsearch.models.TorrentDescription
import torrentsearch.web.components.CategorySelect
import torrentsearch.web.components.QueryStatus
import torrentsearch.web.components.SearchQueryInput
import torrentsearch.web.components.TorrentItem
import kotlin.time.Duration.Companion.milliseconds

fun main() {
    val httpClient = HttpClient {
        followRedirects = false
        install("cors-proxy") {
            requestPipeline.intercept(HttpRequestPipeline.State) {
                val originalUrl = context.url.buildString()
                context.url {
                    path("")
                    parameters.clear()
                    takeFrom("https://crossorigin.me/$originalUrl")
                }
                proceed()
            }
        }
    }
    val torrentSearch = TorrentSearch(httpClient = httpClient).apply {
        enableProvider("nyaa")
        enableProvider("libre")
    }
    val startParams = URLSearchParams(window.location.search)
    val providers = torrentSearch.enabledProviders()
    renderComposable("root") {
        val scope = rememberCoroutineScope()
        var searchQuery by remember { mutableStateOf(startParams.get("q")) }
        var searchImdbQuery by remember { mutableStateOf(startParams.get("imdb")) }
        var searchTmdbQuery by remember { mutableStateOf(startParams.get("tmdb")) }
        var searchPageQuery by remember { mutableStateOf(startParams.get("page")) }
        var searchCategory: Category? by remember {
            mutableStateOf(Category.entries.find { it.name == startParams.get("c") })
        }
        val searchResult by produceState<SearchResult?>(
            null,
            searchQuery,
            searchImdbQuery,
            searchTmdbQuery,
            searchCategory,
            searchPageQuery,
        ) {
            val queries = listOfNotNull(searchQuery, searchImdbQuery, searchTmdbQuery)
            if (queries.all(String::isBlank)) {
                value = null
                return@produceState
            }

            delay(500.milliseconds)
            val search = torrentSearch.search {
                content = searchQuery
                imdbId = searchImdbQuery
                tmdbId = searchTmdbQuery?.toIntOrNull()
                category = searchCategory
                page = searchPageQuery?.toIntOrNull()?.coerceAtLeast(1) ?: 1
            }
            value = search
            awaitDispose { search.cancel() }
        }
        val providerResults by produceState(emptyMap<String, ProviderResult>(), searchResult) {
            value = emptyMap()
            searchResult?.providerResults()?.collect { result ->
                value = value + (result.providerName to result)
            }
        }
        val torrents = remember(providerResults) {
            providerResults.values
                .filterIsInstance<ProviderResult.Success>()
                .flatMap { it.torrents }
                .sortedByDescending { it.seeds ?: -1 }
        }

        val resolvedTorrents = remember(searchResult) {
            mutableStateMapOf<TorrentDescription, TorrentDescription>()
        }
        val onResolve = remember(searchResult) {
            { torrent: TorrentDescription ->
                scope.launch {
                    val resultSet = torrentSearch.resolve(listOf(torrent))
                    val resolved = resultSet.resolved.firstOrNull()
                    if (resolved != null) {
                        resolvedTorrents[torrent] = resolved
                    }
                }
                Unit
            }
        }

        Div({
            style {
                width(100.percent)
                height(100.percent)
                display(DisplayStyle.Flex)
                flexDirection(FlexDirection.Column)
            }
        }) {
            Div({
                style {
                    width(100.percent)
                    flexShrink(0)
                    gap(1.em)
                    display(DisplayStyle.Flex)
                }
            }) {
                SearchQueryInput("Search ...", searchQuery) { newQuery ->
                    searchQuery = newQuery
                    searchImdbQuery = null
                    searchTmdbQuery = null
                    updateQueryParam("q", newQuery, "imdb", "tmdb")
                }
                SearchQueryInput("imdb id", searchImdbQuery) { newQuery ->
                    searchQuery = null
                    searchImdbQuery = newQuery
                    searchTmdbQuery = null
                    updateQueryParam("imdb", newQuery, "q", "tmdb")
                }
                SearchQueryInput("tmdb id", searchTmdbQuery) { newQuery ->
                    searchQuery = null
                    searchImdbQuery = null
                    searchTmdbQuery = newQuery
                    updateQueryParam("tmdb", newQuery, "q", "imdb")
                }
                SearchQueryInput("page", searchPageQuery) { newQuery ->
                    searchPageQuery = newQuery
                    updateQueryParam("page", newQuery)
                }
                CategorySelect(searchCategory) { selectedCategory ->
                    searchCategory = selectedCategory
                    updateQueryParam("c", selectedCategory?.name)
                }
            }

            Div({
                style {
                    width(100.percent)
                    flexShrink(0)
                    display(DisplayStyle.Flex)
                    justifyContent(JustifyContent.SpaceBetween)
                    marginTop(.5.em)
                    marginBottom(.5.em)
                }
            }) {
                QueryStatus(searchResult)
                providers.forEach { provider ->
                    val providerStatus = when (val result = providerResults[provider.name]) {
                        is ProviderResult.Success -> result.torrents.size.toString()
                        is ProviderResult.Error -> result::class.simpleName
                        null -> ""
                    }
                    Div { Text("${provider.name}: $providerStatus") }
                }
            }

            Div({
                style {
                    width(100.percent)
                    height(100.percent)
                }
            }) {
                Div({
                    style {
                        width(100.percent)
                        flexGrow(1)
                        display(DisplayStyle.Flex)
                        flexDirection(FlexDirection.Column)
                    }
                }) {
                    torrents.forEach { torrent ->
                        val actualTorrent = resolvedTorrents[torrent] ?: torrent
                        TorrentItem(actualTorrent, onResolve)
                    }
                }
            }
        }
    }
}

private fun updateQueryParam(name: String, value: String?, vararg reset: String) {
    val params = URLSearchParams(window.location.search)
    reset.forEach { params.delete(it) }
    if (value.isNullOrBlank()) {
        params.delete(name)
    } else {
        params.set(name, value)
    }
    window.history.replaceState(null, window.document.title, "?$params")
}
