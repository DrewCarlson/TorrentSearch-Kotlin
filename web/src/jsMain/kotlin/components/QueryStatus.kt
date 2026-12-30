package torrentsearch.web.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import org.jetbrains.compose.web.css.DisplayStyle
import org.jetbrains.compose.web.css.display
import org.jetbrains.compose.web.css.em
import org.jetbrains.compose.web.css.gap
import org.jetbrains.compose.web.css.px
import org.jetbrains.compose.web.css.width
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Text
import torrentsearch.models.ProviderResult
import torrentsearch.models.SearchResult
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun QueryStatus(searchResult: SearchResult?) {
    val completedState by produceState<String?>(null, searchResult) {
        if (searchResult == null) {
            value = null
        } else {
            val total = searchResult.providerResultCount()
            var completed = 0
            var errors = 0
            value = "Loading 0 / $total"
            searchResult.providerResults().collect { result ->
                if (result is ProviderResult.Error) errors++
                completed++
                value = "Loading $completed / $total"
            }
            value = "Completed $completed ($errors errors)"
        }
    }
    val loading by produceState<String?>(null, searchResult) {
        if (searchResult?.isCompleted() == false) {
            value = "."
            while (isActive && !searchResult.isCompleted()) {
                if (value?.length == 4) {
                    value = "."
                } else {
                    value += '.'
                }
                delay(250.milliseconds)
            }
        }
        value = null
    }
    Div({
        style {
            display(DisplayStyle.Flex)
            gap(.5.em)
            width(220.px)
        }
    }) {
        Div { Text("Status:") }
        Div { Text(completedState ?: "(idle)") }
        Div { Text(loading.orEmpty()) }
    }
}
