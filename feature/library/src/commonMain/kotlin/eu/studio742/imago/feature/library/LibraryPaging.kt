package eu.studio742.imago.feature.library

import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.filter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest

/** Updating an album's title or count must not discard its photos during a refresh. */
internal fun Flow<AlbumUiModel?>.distinctAlbumContents(): Flow<AlbumUiModel?> = distinctUntilChanged { before, after ->
    before?.id == after?.id && before?.isPerson == after?.isPerson &&
        before?.placeAssetIds == after?.placeAssetIds && before?.isArchive == after?.isArchive
}

/**
 * Drops an item whose key already came earlier in the same generation.
 *
 * The grid keys its tiles by asset id, and a repeated key crashes the lazy layout while scrolling.
 * A server's search pages can overlap, and a row can move between two page reads before Room's
 * invalidation lands, so the guarantee is made here rather than trusted to every source. Each
 * [PagingData] is one generation and gets its own set.
 */
internal fun <Item : Any> PagingData<Item>.withoutRepeats(key: (Item) -> Any): PagingData<Item> {
    val seen = HashSet<Any>()
    // Paging applies a generation's transforms one page event at a time.
    return filter { item -> seen.add(key(item)) }
}

/**
 * Each query owns its presenter and cache. Reusing one presenter across queries leaves the old
 * photos in place if the new query's first load fails. Refreshing the same query keeps its cache.
 * The child scope also releases an old query's cache when the selection changes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun <Query, Item : Any> Flow<Query>.pagingForEachQuery(
    scope: CoroutineScope,
    pages: (Query) -> Flow<PagingData<Item>>,
): StateFlow<Flow<PagingData<Item>>> = transformLatest { query ->
    coroutineScope {
        emit(pages(query).cachedIn(this))
        awaitCancellation()
    }
}.stateIn(
    scope,
    SharingStarted.Lazily,
    flowOf(
        PagingData.empty(
            sourceLoadStates = LoadStates(
                refresh = LoadState.Loading,
                prepend = LoadState.NotLoading(endOfPaginationReached = true),
                append = LoadState.NotLoading(endOfPaginationReached = true),
            ),
        ),
    ),
)
