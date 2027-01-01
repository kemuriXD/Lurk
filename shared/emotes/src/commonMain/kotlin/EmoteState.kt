package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.LurkError
import kotlin.time.Instant

/** How one [EmoteSource] stands. [shown] is how many of its emotes chat has meanwhile. */
sealed class EmoteState {
    abstract val shown: Int

    /** Asked for and not answered yet. */
    data class Loading(
        override val shown: Int,
    ) : EmoteState()

    /** [fromCache] ones were saved earlier, at [fetchedAt]. */
    data class Loaded(
        val count: Int,
        val fromCache: Boolean,
        val fetchedAt: Instant,
    ) : EmoteState() {
        override val shown: Int get() = count
    }

    /** [nextRetryAt] is null when no time is set for it. */
    data class Failed(
        val error: LurkError,
        override val shown: Int,
        val nextRetryAt: Instant?,
    ) : EmoteState()

    /** The source answered and has no emotes for this channel. */
    data object None : EmoteState() {
        override val shown: Int get() = 0
    }
}
