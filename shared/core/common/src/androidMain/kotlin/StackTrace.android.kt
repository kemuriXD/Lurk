package io.github.kemurixd.lurk.core.common

internal actual fun withStackTraceOf(
    original: Throwable,
    message: String,
    cause: Throwable?,
): Throwable = RuntimeException(message, cause).also { it.stackTrace = original.stackTrace }
