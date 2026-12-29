package io.github.kemurixd.lurk.feature.common

private const val FRESH_AFTER_MILLIS = 30 * 60 * 1_000L

/**
 * Whether coming back to the app opens it from the start: after 30 minutes or more away with nothing playing. A clock
 * that was set back gives a negative time away, which keeps the old place.
 */
fun startsFresh(
    awayMillis: Long,
    playing: Boolean,
): Boolean = !playing && awayMillis >= FRESH_AFTER_MILLIS
