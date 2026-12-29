package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.isRetryable
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.feature.common.PlatformSlice

/** The items of one fetched page, tagged with the load [id] that asked for it. */
internal data class Batch<T>(
    val id: Int,
    val items: List<T>,
)

/**
 * Everything one platform has loaded for a paged list. [pages] keeps each fetched page apart, tagged with the batch
 * it belongs to, so a list that merges several platforms can sort a batch without touching the batches above it.
 * The cursor sits here, not in the slice (`PlatformSlice.Loaded` carries no cursor), and a load-more failure sits in
 * [moreError] while [slice] stays loaded. [retrying] is true while a retry of a failed first page or a failed next page
 * runs: the failure stays on screen (no skeleton, no spinner row) until the answer lands. [refreshing] is true while a
 * [PagedFeed.reload] runs: everything on screen stays, failures included, until the first page lands.
 */
internal data class PagedState<T>(
    val pages: List<Batch<T>> = emptyList(),
    val slice: PlatformSlice<Unit> = PlatformSlice.Loading,
    val cursor: String? = null,
    val loadingMore: Boolean = false,
    val moreError: LurkError? = null,
    val retrying: Boolean = false,
    val refreshing: Boolean = false,
    /** A newer first page, held back so that nothing on screen moves. */
    val latest: Page<T>? = null,
    /** By key, the items as they were when their places were set. Lists sort by these while [latest] is held back. */
    val placedAs: Map<String, T> = emptyMap(),
) {
    val canLoadMore: Boolean get() = slice is PlatformSlice.Loaded && cursor != null

    /** Whether a plain load-more may ask for the next page: there is one, and no failed page waits for its Retry. */
    val canPageOn: Boolean get() = canLoadMore && moreError == null
}

internal fun <T> PagedState<T>.revalidated(
    result: PlatformSlice<Page<T>>,
    batch: Int,
    keepPlaces: Boolean,
    keyOf: (T) -> String,
): PagedState<T> =
    when {
        result !is PlatformSlice.Loaded || pages.isEmpty() -> {
            settled(result, first = true, batch = batch, keyOf = keyOf)
        }

        keepPlaces -> {
            inPlace(result.value, keyOf)
        }

        else -> {
            freshTop(result.value, batch, keyOf)
        }
    }

private fun <T> PagedState<T>.inPlace(
    page: Page<T>,
    keyOf: (T) -> String,
): PagedState<T> {
    val fresh = page.items.associateBy(keyOf)
    val shown = pages.flatMap { it.items }.associateBy(keyOf)
    return copy(
        pages = pages.map { batch -> batch.copy(items = batch.items.map { fresh[keyOf(it)] ?: it }) },
        slice = PlatformSlice.Loaded(Unit),
        latest = page,
        placedAs = shown + placedAs,
    )
}

/**
 * [page], a new first page, in place of the first page shown, with the later pages kept below it minus the items it
 * already has. It goes to [batch], the top one of a merged list: a service that came back late may have been put below
 * the others until now. The cursor stays the later pages' own.
 *
 * An item that slid from the first page to the server's second is in neither, so it is missing until the next
 * reload of the whole list.
 */
internal fun <T> PagedState<T>.freshTop(
    page: Page<T>,
    batch: Int,
    keyOf: (T) -> String,
): PagedState<T> {
    val seen = HashSet<String>()
    val top = Batch(batch, page.items.filter { seen.add(keyOf(it)) })
    val later = pages.drop(1).map { kept -> kept.copy(items = kept.items.filter { seen.add(keyOf(it)) }) }
    // A next page that can't be asked for again took the cursor with it.
    val stopped = moreError != null && cursor == null
    // With nothing below the first page, the next one follows the new first page.
    val onlyTop = later.isEmpty() && !loadingMore && (moreError == null || stopped)
    return copy(
        pages = listOf(top) + later,
        slice = PlatformSlice.Loaded(Unit),
        cursor = if (onlyTop) page.nextCursor else cursor,
        moreError = if (onlyTop) null else moreError,
        latest = null,
        placedAs = emptyMap(),
    )
}

/** The first page in its own order and in [batch], the top one, now that places may move. */
internal fun <T> PagedState<T>.retaken(
    batch: Int,
    keyOf: (T) -> String,
): PagedState<T> =
    when {
        latest != null -> freshTop(latest, batch, keyOf)
        pages.isEmpty() -> this
        else -> copy(pages = listOf(pages.first().copy(id = batch)) + pages.drop(1))
    }

internal fun <T> PagedState<T>.settled(
    result: PlatformSlice<Page<T>>,
    first: Boolean,
    batch: Int,
    keyOf: (T) -> String,
): PagedState<T> =
    when (result) {
        is PlatformSlice.Loaded -> {
            // A first page replaces every page, so only a later page is checked against what is shown.
            val kept = if (first) emptyList() else pages
            val seen = kept.flatMap { it.items }.mapTo(HashSet(), keyOf)
            val fresh = result.value.items.filter { seen.add(keyOf(it)) }
            copy(
                latest = if (first) null else latest,
                placedAs = if (first) emptyMap() else placedAs,
                pages = kept + Batch(batch, fresh),
                slice = PlatformSlice.Loaded(Unit),
                cursor = result.value.nextCursor,
                moreError = null,
            )
        }

        is PlatformSlice.Failed -> {
            when {
                // A failed reload keeps the pages already shown under the failure.
                first -> copy(slice = result)

                // Asking for the same page again would fail the same way, so end the list here.
                !result.error.isRetryable -> copy(moreError = result.error, cursor = null)

                else -> copy(moreError = result.error)
            }
        }

        PlatformSlice.NotSignedIn -> {
            if (first) {
                copy(slice = PlatformSlice.NotSignedIn)
            } else {
                copy(moreError = LurkError.NotSignedIn, cursor = null)
            }
        }

        PlatformSlice.Loading -> {
            this@settled
        }
    }
