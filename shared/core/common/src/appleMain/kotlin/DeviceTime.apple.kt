package io.github.kemurixd.lurk.core.common

import kotlinx.cinterop.ExperimentalForeignApi
import platform.posix.CLOCK_MONOTONIC_RAW
import platform.posix.clock_gettime_nsec_np

// The clock behind Swift's ContinuousClock. CLOCK_UPTIME_RAW is the one that stops during sleep.
@OptIn(ExperimentalForeignApi::class)
internal actual fun deviceNanos(): Long = clock_gettime_nsec_np(CLOCK_MONOTONIC_RAW.toUInt()).toLong()
