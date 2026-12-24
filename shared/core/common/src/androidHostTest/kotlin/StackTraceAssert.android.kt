package io.github.kemurixd.lurk.core.common

import kotlin.test.assertEquals

internal actual fun assertKeepsStackTrace(
    original: Throwable,
    forwarded: Throwable?,
) = assertEquals(original.stackTrace.toList(), forwarded?.stackTrace?.toList())
