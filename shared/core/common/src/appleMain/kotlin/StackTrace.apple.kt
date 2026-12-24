package io.github.kemurixd.lurk.core.common

import kotlin.experimental.ExperimentalNativeApi

// Native exceptions cannot take over another one's trace, so the original frames are appended to the message.
@OptIn(ExperimentalNativeApi::class)
internal actual fun withStackTraceOf(
    original: Throwable,
    message: String,
    cause: Throwable?,
): Throwable {
    val frames = original.getStackTrace().joinToString("\n") { "    at $it" }
    return RuntimeException("$message\n$frames", cause)
}
