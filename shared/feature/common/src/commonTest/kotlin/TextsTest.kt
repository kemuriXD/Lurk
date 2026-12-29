package io.github.kemurixd.lurk.feature.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

private const val NOW = 1_800_000_000_000L

class TextsTest {
    private fun running(elapsed: Duration): String = formatRunningTime(NOW - elapsed.inWholeMilliseconds, NOW)

    private fun runningShort(elapsed: Duration): String = formatRunningTimeShort(NOW - elapsed.inWholeMilliseconds, NOW)

    @Test
    fun formatsThousandsAndMillions() {
        assertEquals("0", formatViewers(0))
        assertEquals("999", formatViewers(999))
        assertEquals("1K", formatViewers(1_000))
        assertEquals("12.4K", formatViewers(12_400))
        assertEquals("21.7K", formatViewers(21_650))
        assertEquals("1M", formatViewers(999_999))
        assertEquals("1.5M", formatViewers(1_500_000))
    }

    @Test
    fun viewersRoundHalfUpToOneDecimal() {
        assertEquals("1K", formatViewers(1_049))
        assertEquals("1.1K", formatViewers(1_050))
        assertEquals("10K", formatViewers(9_999))
        assertEquals("10K", formatViewers(10_000))
    }

    @Test
    fun viewersNeverReadAThousandThousands() {
        assertEquals("999.9K", formatViewers(999_949))
        assertEquals("1M", formatViewers(999_950))
        assertEquals("1M", formatViewers(1_000_000))
    }

    @Test
    fun aNegativeCountReadsZero() {
        assertEquals("0", formatViewers(-1))
        assertEquals("0 viewers", spokenViewers(-1))
    }

    @Test
    fun oneViewerIsSingular() {
        assertEquals("1 viewer", spokenViewers(1))
    }

    @Test
    fun noViewersArePlural() {
        assertEquals("0 viewers", spokenViewers(0))
        assertEquals("2 viewers", spokenViewers(2))
    }

    @Test
    fun spokenViewersGroupThousandsWithACommaInEveryLanguage() {
        assertEquals("999 viewers", spokenViewers(999))
        assertEquals("1,000 viewers", spokenViewers(1_000))
        assertEquals("8,400 viewers", spokenViewers(8_400))
        assertEquals("10,000 viewers", spokenViewers(10_000))
        assertEquals("999,999 viewers", spokenViewers(999_999))
        assertEquals("1,000,000 viewers", spokenViewers(1_000_000))
        assertEquals("1,002,050 viewers", spokenViewers(1_002_050))
    }

    @Test
    fun runningTimeIsHoursMinutesSeconds() {
        assertEquals("0:00:00", running(Duration.ZERO))
        assertEquals("0:05:03", running(5.minutes + 3.seconds))
        assertEquals("1:47:59", running(1.hours + 47.minutes + 59.seconds + 999.milliseconds))
        assertEquals("3:46:12", running(3.hours + 46.minutes + 12.seconds))
    }

    @Test
    fun shortRunningTimeIsHoursMinutes() {
        assertEquals("0:00", runningShort(59.seconds))
        assertEquals("0:05", runningShort(5.minutes + 3.seconds))
        assertEquals("3:46", runningShort(3.hours + 46.minutes + 59.seconds))
    }

    @Test
    fun hoursKeepCountingPastADay() {
        assertEquals("25:00:00", running(25.hours))
        assertEquals("25:00", runningShort(25.hours))
        assertEquals("123:04:05", running(123.hours + 4.minutes + 5.seconds))
        assertEquals("123:04", runningShort(123.hours + 4.minutes + 5.seconds))
    }

    @Test
    fun aStartInTheFutureReadsZero() {
        assertEquals("0:00:00", running((-3).seconds))
        assertEquals("0:00", runningShort((-3).seconds))
        assertEquals("0:00:00", running((-48).hours))
        assertEquals("0:00", runningShort((-48).hours))
    }
}
