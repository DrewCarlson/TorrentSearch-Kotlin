package torrentsearch.models

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import torrentsearch.TorrentProvider
import torrentsearch.TorrentProviderCache

/**
 * A container for [ProviderResult]s across multiple [TorrentProvider]s.
 * [SearchResult] eagerly executes the [query] with each [TorrentProvider]
 * in [providers].
 *
 * Provider requests begin executing immediately and run until all are
 * completed or [SearchResult.cancel] is called. Alternatively when
 * collecting results with [torrents], [providerResults], or [errors]
 * `cancelOnComplete` can be set to true which will call [cancel] after
 * the downstream flow is completed.
 */
public class SearchResult internal constructor(
    private val parentScope: CoroutineScope,
    private val providers: List<TorrentProvider>,
    private val providerCache: TorrentProviderCache?,
    private val query: TorrentQuery,
    private val permits: Semaphore,
    private val dispatcher: CoroutineDispatcher,
    private val previousPages: List<List<ProviderResult>> = emptyList(),
) {
    private class State(
        val count: Int = 0,
        /** True when no more results are added, also after [cancel]. */
        val isFinished: Boolean = false,
        val isCancelled: Boolean = false,
    )

    // A slot is written once, before its index is published to collectors.
    private val results = arrayOfNulls<ProviderResult>(providers.size)
    private val writer = Mutex()
    private val state = MutableStateFlow(State(isFinished = providers.isEmpty()))
    private val job = parentScope.launch(dispatcher) {
        supervisorScope {
            providers.forEach { provider ->
                launch {
                    val result = permits.withPermit { search(provider) }
                    writer.withLock {
                        val current = state.value
                        if (current.isFinished) return@withLock
                        results[current.count] = result
                        val count = current.count + 1
                        state.compareAndSet(current, State(count, isFinished = count == providers.size))
                    }
                }
            }
        }
    }

    init {
        // The client was closed, so nobody has to wait any longer.
        job.invokeOnCompletion { error -> if (error != null) finish() }
    }

    /** The results of [providers] as they arrive, completes with the last one or after [cancel]. */
    private val resultsFlow: Flow<ProviderResult> = flow { emitResults() }

    private suspend fun FlowCollector<ProviderResult>.emitResults() {
        var emitted = 0
        state.first { current ->
            for (index in emitted until current.count) emit(checkNotNull(results[index]))
            emitted = current.count
            current.isFinished
        }
    }

    /**
     * A flow of all [TorrentDescription]s from each [TorrentProvider]
     * selected to handle the [TorrentQuery].
     *
     * @param cancelOnComplete When true, cancel pending provider task
     * when the returned flow is completed.
     */
    public fun torrents(cancelOnComplete: Boolean = false): Flow<TorrentDescription> {
        if (providers.isEmpty() && previousPages.isEmpty()) {
            return emptyFlow()
        }
        return providerResults(cancelOnComplete)
            .filterIsInstance<ProviderResult.Success>()
            .transform { result -> result.torrents.forEach { emit(it) } }
    }

    /** Groups identical torrents across sites and pages while keeping each download source. */
    public suspend fun mergedTorrents(): List<List<TorrentDescription>> {
        val groups = TorrentGroups()
        torrents().collect(groups::add)
        return groups.results()
    }

    /**
     * A flow of raw [ProviderResult]s from each [TorrentProvider]
     * selected to handle the [TorrentQuery]
     *
     * @param cancelOnComplete When true, cancel pending provider task
     * when the returned flow is completed.
     */
    public fun providerResults(cancelOnComplete: Boolean = false): Flow<ProviderResult> {
        if (providers.isEmpty() && previousPages.isEmpty()) {
            return emptyFlow()
        }
        return resultsFlow.onStart {
            previousPages.forEach { page -> page.forEach { emit(it) } }
        }.onCompletion { if (cancelOnComplete) this@SearchResult.cancel() }
    }

    /**
     * A flow of [ProviderResult.Error]s for any failed requests made
     * to any of the selected [TorrentProvider]s.
     *
     * @param cancelOnComplete When true, cancel pending provider task
     * when the returned flow is completed.
     */
    public fun errors(cancelOnComplete: Boolean = false): Flow<ProviderResult.Error> {
        if (providers.isEmpty() && previousPages.isEmpty()) {
            return emptyFlow()
        }
        return providerResults(cancelOnComplete).filterIsInstance()
    }

    /**
     * A list of the completed [ProviderResult]s at the current moment,
     * size may be less than [providerCount].
     */
    public fun currentProviderResults(): List<ProviderResult> {
        val count = state.value.count
        return buildList(previousPages.sumOf { it.size } + count) {
            previousPages.forEach { addAll(it) }
            repeat(count) { add(checkNotNull(results[it])) }
        }
    }

    /**
     * True when all providers have produced a [ProviderResult].
     */
    public fun isCompleted(): Boolean = state.value.count == providers.size

    /**
     * True after [cancel] is called, no further requests will be completed.
     */
    public fun isCancelled(): Boolean = state.value.isCancelled

    /**
     * The number of [TorrentProvider]s that were selected to handle
     * the [TorrentQuery].
     */
    public fun providerCount(): Int = providers.size

    /**
     * The number of [ProviderResult]s that may be contained in this
     * [SearchResult].
     */
    public fun providerResultCount(): Int = providers.size + previousPages.sumOf { it.size }

    /**
     * Returns true when one or more providers has results that can be
     * retrieved with additional requests.
     */
    public suspend fun hasNextResult(): Boolean {
        state.first { it.isFinished }
        return hasNextResultSync() == true
    }

    private fun hasNextResultSync(): Boolean? {
        if (query.page == Int.MAX_VALUE) return false
        return if (isCompleted()) {
            results.asSequence()
                .filterIsInstance<ProviderResult.Success>()
                .any(ProviderResult.Success::hasMoreResults)
        } else {
            null
        }
    }

    /**
     * Returns a new [SearchResult] that contains all torrents from the
     * current instance and will produce [ProviderResult]s for any providers
     * that have additional result pages.
     *
     * @return null if [hasNextResult] is false or the [SearchResult] container is cancelled.
     */
    public suspend fun nextResult(): SearchResult? {
        val page = resultsFlow.toList()
        if (isCancelled()) return null
        val nextProviders = page.asSequence()
            .filterIsInstance<ProviderResult.Success>()
            .filter(ProviderResult.Success::hasMoreResults)
            .map(ProviderResult::providerName)
            .toSet()

        if (query.page == Int.MAX_VALUE || nextProviders.isEmpty()) {
            return null
        }

        return SearchResult(
            parentScope = parentScope,
            query = query.copy(page = query.page + 1),
            providers = providers.filter { nextProviders.contains(it.name) },
            providerCache = providerCache,
            previousPages = previousPages + listOf(page),
            permits = permits,
            dispatcher = dispatcher,
        )
    }

    /**
     * Cancel pending provider requests. Flows of this instance complete with
     * the results that arrived before.
     */
    public fun cancel() {
        finish()
        job.cancel()
    }

    private fun finish() {
        state.update { current -> State(current.count, isFinished = true, isCancelled = true) }
    }

    override fun toString(): String = "SearchResult(" +
        "isCompleted=${isCompleted()}, " +
        "isCancelled=${isCancelled()}, " +
        "hasNextResult=${hasNextResultSync() ?: "(pending)"}, " +
        "providers=${providers.joinToString { it.name }}, " +
        "query=$query, " +
        "completed=${state.value.count})"

    private suspend fun search(provider: TorrentProvider): ProviderResult {
        val cache = providerCache?.takeIf { !query.skipCache && provider.canCacheResults }
        if (cache != null) {
            val page = try {
                cache.load(provider, query.copy())
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                null
            }
            if (page != null && page.matches(provider) && provider.canCacheResults) {
                return ProviderResult.Success(
                    providerName = page.providerName,
                    torrents = page.torrents,
                    fromCache = true,
                    page = page.page,
                    pageSize = page.pageSize,
                    totalTorrents = page.totalTorrents,
                    requiresResolution = page.requiresResolution,
                    hasMoreResults = page.hasMoreResults,
                )
            }
        }

        val result = try {
            provider.search(query.copy())
        } catch (e: Throwable) {
            currentCoroutineContext().ensureActive()
            ProviderResult.Error.UnknownError(provider.name, e.message, e)
        }
        if (cache != null && result is ProviderResult.Success && !result.fromCache &&
            result.matches(provider) && provider.canCacheResults
        ) {
            try {
                cache.save(provider, query.copy(), result)
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
            }
        }
        return result
    }

    private fun ProviderResult.Success.matches(provider: TorrentProvider): Boolean =
        providerName == provider.name && page == query.page && torrents.isNotEmpty() &&
            torrents.all { it.provider == provider.name && it.protocol == provider.protocol && it.isPrivate != true }
}
