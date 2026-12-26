// The file holds the rule; the enum is only its answer.
@file:Suppress("ktlint:standard:filename", "MatchingDeclarationName")

package io.github.kemurixd.lurk.feature.common

/** What one press of Back does on TV. */
enum class TvBackStep { CLOSE_LAYER, LEAVE_STREAM, FIRST_ROW, TO_RAIL, EXIT }

/**
 * The first that applies: close what is open on top, leave the stream, go up to the first row, move to the rail, and
 * from the rail only, exit. With focus on the rail, the row the page is on doesn't matter.
 */
fun tvBack(
    layerOpen: Boolean,
    watching: Boolean,
    onFirstRow: Boolean,
    onRail: Boolean,
): TvBackStep =
    when {
        layerOpen -> TvBackStep.CLOSE_LAYER
        watching -> TvBackStep.LEAVE_STREAM
        onRail -> TvBackStep.EXIT
        !onFirstRow -> TvBackStep.FIRST_ROW
        else -> TvBackStep.TO_RAIL
    }
