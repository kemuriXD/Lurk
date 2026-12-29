package io.github.kemurixd.lurk.core.common

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import platform.darwin.sysctlbyname
import platform.posix.size_tVar
import platform.posix.timeval
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class DeviceTimeTest {
    /** Only a machine that has slept since it was started can tell the right clock from one that stops in sleep. */
    @Test
    fun countsEverythingSinceTheStart() {
        val sinceStart = Clock.System.now() - startOfTheSystem()

        val apart = (sinceStart - deviceNanos().nanoseconds).absoluteValue
        assertTrue(apart < 5.seconds, "$apart apart")
    }

    @OptIn(ExperimentalForeignApi::class)
    private fun startOfTheSystem(): Instant =
        memScoped {
            val start = alloc<timeval>()
            val size = alloc<size_tVar>()
            size.value = sizeOf<timeval>().toULong()
            sysctlbyname("kern.boottime", start.ptr, size.ptr, null, 0u)
            Instant.fromEpochSeconds(start.tv_sec)
        }
}
