package io.github.kemurixd.lurk.feature.common

// Written by hand rather than with the platform's formatters, so that every app and device language reads the same.

private const val THOUSAND = 1_000L
private const val MILLION = 1_000_000L
private const val TENTHS = 10L

// From here up, thousands would round to "1000K".
private const val ROUNDS_TO_MILLION = 999_950L

private const val DIGITS_PER_GROUP = 3
private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val SECONDS_PER_HOUR = 3_600L

/** A short viewer count: "999", "8.4K", "1.5M". One decimal, rounded half up. A negative count reads "0". */
fun formatViewers(count: Long): String {
    val viewers = count.coerceAtLeast(0)
    return when {
        viewers < THOUSAND -> viewers.toString()
        viewers < ROUNDS_TO_MILLION -> compact(viewers, THOUSAND, "K")
        else -> compact(viewers, MILLION, "M")
    }
}

/** The full viewer count for a screen reader: "1 viewer", "8,400 viewers". A negative count reads as none. */
fun spokenViewers(count: Long): String {
    val viewers = count.coerceAtLeast(0)
    if (viewers == 1L) return "1 viewer"
    val grouped =
        viewers
            .toString()
            .reversed()
            .chunked(DIGITS_PER_GROUP)
            .joinToString(",")
            .reversed()
    return "$grouped viewers"
}

/**
 * How long a stream has run, as hours, minutes and seconds: "3:46:12". Hours keep counting past a day. A start time
 * ahead of the device's clock reads "0:00:00".
 */
fun formatRunningTime(
    startedAtMillis: Long,
    nowMillis: Long,
): String {
    val seconds = secondsBetween(startedAtMillis, nowMillis)
    return "${formatRunningTimeShort(startedAtMillis, nowMillis)}:${(seconds % SECONDS_PER_MINUTE).twoDigits()}"
}

/** [formatRunningTime] without the seconds: "3:46". */
fun formatRunningTimeShort(
    startedAtMillis: Long,
    nowMillis: Long,
): String {
    val seconds = secondsBetween(startedAtMillis, nowMillis)
    val minutes = seconds % SECONDS_PER_HOUR / SECONDS_PER_MINUTE
    return "${seconds / SECONDS_PER_HOUR}:${minutes.twoDigits()}"
}

private fun secondsBetween(
    startedAtMillis: Long,
    nowMillis: Long,
): Long = (nowMillis - startedAtMillis).coerceAtLeast(0) / MILLIS_PER_SECOND

private fun Long.twoDigits(): String = toString().padStart(2, '0')

private fun compact(
    count: Long,
    unit: Long,
    suffix: String,
): String {
    val tenths = (count * TENTHS + unit / 2) / unit
    val whole = tenths / TENTHS
    val fraction = tenths % TENTHS
    return if (fraction == 0L) "$whole$suffix" else "$whole.$fraction$suffix"
}
