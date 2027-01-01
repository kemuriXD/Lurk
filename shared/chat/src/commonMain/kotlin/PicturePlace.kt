package io.github.kemurixd.lurk.chat

import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * How far chat may go by the picture, in the stream's own dates. That is where the picture is, except around a pause by
 * the viewer: chat runs on as if the picture still moved, until that is back. It comes back to live, which is where
 * chat is by then. If it is further behind, chat goes at half its pace until the two are in step.
 */
internal class PicturePlace {
    /**
     * [date] is where it is, and [said] what the player has said of it last. Chat is [lead] ahead of it, and [runsOn]
     * from a pause until the picture is back.
     */
    private class Place(
        val date: Instant?,
        val said: Instant?,
        val motion: Motion,
        val at: Duration,
        val runsOn: Boolean = false,
        val lead: Duration = Duration.ZERO,
    ) {
        val moves: Boolean get() = runsOn || motion == Motion.MOVING

        fun reached(now: Duration): Instant? = date?.plus(wentOn(now) + leadAt(now))

        fun wentOn(now: Duration): Duration =
            when {
                runsOn -> now - at
                motion == Motion.MOVING -> (now - at).coerceIn(Duration.ZERO, LONGEST_GUESS)
                else -> Duration.ZERO
            }

        fun leadAt(now: Duration): Duration =
            if (runsOn) lead else (lead - wentOn(now) / 2).coerceAtLeast(Duration.ZERO)
    }

    private var place: Place? = null

    /** For how long chat has gone by it, up to when [place] was set. */
    private var moved = Duration.ZERO

    /** Since when the date on screen is further back than it can be. */
    private var fellBack: Duration? = null

    val standsStill: Boolean get() = place?.moves == false

    /** Null while there is no date. */
    fun reached(now: Duration): Instant? = place?.reached(now)

    fun movedBy(now: Duration): Duration = moved + (place?.takeIf { it.moves }?.let { now - it.at } ?: Duration.ZERO)

    fun onGone(now: Duration) {
        moved = movedBy(now)
        place = null
        fellBack = null
    }

    fun onShown(
        said: Instant?,
        motion: Motion,
        now: Duration,
    ) {
        moved = movedBy(now)
        val last = place
        // Around a change of motion the player repeats the last date it knew, which says nothing new.
        val isNew = said != last?.said
        val isBack = motion == Motion.MOVING && (isNew || said == null)
        val reached = last?.reached(now)
        place =
            when {
                motion == Motion.PAUSED || (last?.runsOn == true && !isBack) -> {
                    Place(reached ?: said, said, motion, now, runsOn = true)
                }

                last == null || reached == null || said == null -> {
                    Place(said, said, motion, now)
                }

                isNew -> {
                    arrivedAt(said, motion, now, last, reached)
                }

                else -> {
                    Place(last.date?.plus(last.wentOn(now)), said, motion, now, lead = last.leadAt(now))
                }
            }
        if (motion != Motion.MOVING) fellBack = null
    }

    private fun arrivedAt(
        said: Instant,
        motion: Motion,
        now: Duration,
        last: Place,
        reached: Instant,
    ): Place {
        val lead = last.leadAt(now)
        val goesOn = reached - lead
        // A live picture can't go back. After a long pause a player's date can be wrong for half a minute, though.
        val fallsBack = motion == Motion.MOVING && said < goesOn - FAR_BACK
        val since = if (fallsBack) fellBack ?: now else null
        fellBack = since?.takeIf { now - it < LONGEST_DOUBT }
        if (fellBack != null) return Place(goesOn, said, motion, now, last.runsOn, lead)
        val ahead = (reached - said).coerceAtLeast(Duration.ZERO)
        return Place(said, said, motion, now, lead = if (last.runsOn) ahead else minOf(lead, ahead))
    }

    private companion object {
        val FAR_BACK = 10.seconds
        val LONGEST_DOUBT = 40.seconds

        /** The player says once a second where it is. */
        val LONGEST_GUESS = 1500.milliseconds
    }
}
