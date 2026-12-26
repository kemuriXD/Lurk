package io.github.kemurixd.lurk.feature.player

/** Where the player shows: nowhere, as the full player page, or as the mini player over other screens. */
sealed interface PlayerHostState {
    data object Hidden : PlayerHostState

    data object Expanded : PlayerHostState

    data object Mini : PlayerHostState
}
