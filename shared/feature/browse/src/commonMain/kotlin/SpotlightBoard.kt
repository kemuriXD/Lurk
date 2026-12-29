package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import io.github.kemurixd.lurk.feature.common.key

/**
 * Everything Spotlight holds. [rows] are the requested ones by ID, [categories] each platform's list and
 * [categoryRows] the categories on screen.
 */
internal data class SpotlightBoard(
    val rows: Map<String, RowData> = emptyMap(),
    val categories: Map<Platform, List<Category>> = emptyMap(),
    val categoryRows: List<CategoryRow> = emptyList(),
    /** The platforms whose half of the first row failed the last time it was asked for. */
    val failed: Map<Platform, LurkError> = emptyMap(),
    /** The platforms whose half of the first row is still on its way while the other is shown. */
    val waiting: Set<Platform> = emptySet(),
    val picked: String? = null,
    val focused: String = LIVE_ROW,
) {
    /** The rows on screen, by ID. One that was answered with nobody live is left out. */
    val visible: List<String>
        get() =
            (listOf(LIVE_ROW) + categoryRows.map { it.id })
                .filterNot { id -> rows[id].let { it != null && it.answered && it.shown.isEmpty() } }

    /** The rows that should be requested and are not: everything down to the one below the focused one. */
    val wanted: List<String>
        get() {
            val at = visible.indexOf(focused).coerceAtLeast(0)
            return visible.take(at + 2).filter { it !in rows }
        }

    /** The board after [answers] for the first row. A platform still loading keeps the failure it had. */
    fun liveAnswered(
        answers: Map<Platform, PlatformSlice<Page<Stream>>>,
        newOrder: Boolean,
    ): SpotlightBoard {
        val row = (rows[LIVE_ROW] ?: RowData()).answered(answers, newOrder)
        val loading = answers.filterValues { it == PlatformSlice.Loading }.keys
        return copy(
            rows = rows + (LIVE_ROW to row),
            waiting = loading,
            failed =
                failed.filterKeys { it in loading } +
                    answers
                        .mapNotNull { (platform, slice) ->
                            (slice as? PlatformSlice.Failed)?.let { platform to it.error }
                        }.toMap(),
            picked = picked ?: row.shown.firstOrNull()?.key,
        )
    }

    /** The board with [rows] and categories in the order of their latest answers. */
    fun reordered(): SpotlightBoard =
        copy(rows = rows.mapValues { it.value.reordered() }).withCategories(topCategories(categories))

    fun categoriesAnswered(
        answers: Map<Platform, PlatformSlice<Page<Category>>>,
        newOrder: Boolean,
    ): SpotlightBoard {
        val known =
            categories +
                answers
                    .mapNotNull { (platform, slice) ->
                        (slice as? PlatformSlice.Loaded)?.let { platform to it.value.items }
                    }.toMap()
        val onScreen =
            if (newOrder || categoryRows.isEmpty()) topCategories(known) else addCategories(categoryRows, known)
        return copy(categories = known).withCategories(onScreen)
    }

    private fun withCategories(onScreen: List<CategoryRow>): SpotlightBoard {
        val ids = onScreen.mapTo(HashSet()) { it.id }
        return copy(categoryRows = onScreen, rows = rows.filterKeys { it == LIVE_ROW || it in ids })
    }

    fun uiState(
        platforms: Set<Platform>,
        online: Boolean,
    ): SpotlightUiState {
        val names = categoryRows.associate { it.id to it.name }
        val shown =
            visible.map { id ->
                val data = rows[id]
                SpotlightRow(id, names[id], data?.shown.orEmpty(), loading = data?.answered != true)
            }
        val live = rows[LIVE_ROW]
        val slices =
            platforms.associateWith { platform ->
                when {
                    live?.answered != true -> PlatformSlice.Loading
                    platform in failed -> PlatformSlice.Failed(failed.getValue(platform))
                    platform in waiting -> PlatformSlice.Loading
                    else -> PlatformSlice.Loaded(Unit)
                }
            }
        val streams = shown.flatMap { it.streams }
        return SpotlightUiState(
            picked = streams.firstOrNull { it.key == picked } ?: streams.firstOrNull(),
            rows = shown,
            page = livePage(PlatformFilter.ALL, online, slices, hasRows = streams.isNotEmpty()),
        )
    }
}
