package io.github.kemurixd.lurk.core.common

import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit

/** Time that goes on while the device sleeps. `TimeSource.Monotonic` stands still then on Android. */
object DeviceTime : AbstractLongTimeSource(DurationUnit.NANOSECONDS) {
    override fun read(): Long = deviceNanos()
}

internal expect fun deviceNanos(): Long
