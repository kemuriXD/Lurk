package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import io.github.kemurixd.lurk.feature.common.key
import io.github.kemurixd.lurk.feature.common.sortedByViewers
import kotlin.time.Duration.Companion.milliseconds

/**
 * One big [picked] channel over rows of live channels. [page] says what the page as a whole shows. [rows] starts with
 * the biggest channels, followed by the biggest categories.
 */
data class SpotlightUiState(
    val picked: Stream?,
    val rows: List<SpotlightRow>,
    val page: LivePage,
)

/** A row of channels. [category] is null for the first one. [loading] is true until the row has been answered. */
data class SpotlightRow(
    val id: String,
    val category: String?,
    val streams: List<Stream>,
    val loading: Boolean,
)

sealed class SpotlightIntent {
    /** Focus is in [row], on the channel keyed [stream], or on no channel: on Watch, or on a row still loading. */
    data class Focus(
        val row: String,
        val stream: String?,
    ) : SpotlightIntent()

    /** Asks for everything again and takes the new order. */
    data object Refresh : SpotlightIntent()

    /** Asks [platform] again, and only it, for whatever it failed to answer. */
    data class Retry(
        val platform: Platform,
    ) : SpotlightIntent()
}

internal const val LIVE_ROW = "live"
internal const val ROW_SIZE = 20
internal const val CATEGORY_ROWS = 5

/** How long focus has to rest on a channel before it becomes the big one. */
internal val PICK_AFTER = 300.milliseconds

/** How long the answers of the other services are waited for once one has something to show. */
internal val WAIT_FOR_OTHERS = 1500.milliseconds

/** One category on both services, with its ID on each that lists it. */
internal data class CategoryRow(
    val id: String,
    val name: String,
    val ids: Map<Platform, String>,
)

/**
 * A requested row: each platform's latest answer, the channels [shown] in the places they were given, and the
 * platforms that [failed] the last time they were asked.
 */
internal data class RowData(
    val latest: Map<Platform, List<Stream>> = emptyMap(),
    val shown: List<Stream> = emptyList(),
    val answered: Boolean = false,
    val failed: Map<Platform, LurkError> = emptyMap(),
) {
    /**
     * The row after [answers]. With [newOrder], or when nothing is shown yet, it is ordered afresh. Otherwise nothing
     * moves or leaves: the numbers change in place, and only a platform answering for the first time adds channels,
     * at the end. A platform that is not in [answers], or is still loading there, keeps what is known of it.
     */
    fun answered(
        answers: Map<Platform, PlatformSlice<Page<Stream>>>,
        newOrder: Boolean,
    ): RowData {
        val loaded =
            answers
                .mapNotNull { (platform, slice) ->
                    (slice as? PlatformSlice.Loaded)?.let { platform to it.value.items }
                }.toMap()
        val refused =
            answers
                .mapNotNull { (platform, slice) ->
                    (slice as? PlatformSlice.Failed)?.let { platform to it.error }
                }.toMap()
        val stillFailed = failed.filterKeys { it !in answers || answers[it] == PlatformSlice.Loading }
        val row = copy(latest = latest + loaded, answered = true, failed = stillFailed + refused)
        return if (newOrder || shown.isEmpty()) row.reordered() else row.copy(shown = updated(loaded))
    }

    /** The row in the order of its latest answers. */
    fun reordered(): RowData = copy(shown = biggest(latest))

    private fun updated(loaded: Map<Platform, List<Stream>>): List<Stream> {
        val fresh = loaded.values.flatten().associateBy { it.key }
        val kept = shown.map { fresh[it.key] ?: it }
        val keys = kept.mapTo(HashSet()) { it.key }
        return kept + biggest(loaded.filterKeys { it !in latest }).filter { it.key !in keys }
    }

    private fun biggest(of: Map<Platform, List<Stream>>): List<Stream> =
        of.values
            .flatten()
            .distinctBy { it.key }
            .sortedByViewers()
            .take(ROW_SIZE)
}

/** Every category in [listed], one for each name, the most watched over both services first. */
private fun byViewers(listed: Map<Platform, List<Category>>): List<CategoryRow> =
    listed
        .flatMap { (platform, categories) -> categories.map { platform to it } }
        .groupBy { (_, category) -> category.name.trim().lowercase() }
        .map { (name, same) ->
            val biggest = same.maxBy { (_, category) -> category.viewers ?: 0 }.second
            val ids = same.groupBy({ it.first }, { it.second.id }).mapValues { it.value.first() }
            val viewers = same.sumOf { (_, category) -> category.viewers ?: 0 }
            CategoryRow("category:$name", biggest.name.trim(), ids) to viewers
        }.sortedByDescending { it.second }
        .map { it.first }

internal fun topCategories(listed: Map<Platform, List<Category>>): List<CategoryRow> =
    byViewers(listed).take(CATEGORY_ROWS)

/** [shown] with what [listed] knows about the same categories, and more of them while there is room. Nothing moves. */
internal fun addCategories(
    shown: List<CategoryRow>,
    listed: Map<Platform, List<Category>>,
): List<CategoryRow> {
    val all = byViewers(listed).associateBy { it.id }
    val kept = shown.map { row -> row.copy(ids = row.ids + all[row.id]?.ids.orEmpty()) }
    val keys = shown.mapTo(HashSet()) { it.id }
    return kept + all.values.filter { it.id !in keys }.take((CATEGORY_ROWS - kept.size).coerceAtLeast(0))
}
