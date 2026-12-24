package io.github.kemurixd.lurk.core.common

import kotlin.experimental.ExperimentalNativeApi
import kotlin.test.assertTrue

@OptIn(ExperimentalNativeApi::class)
internal actual fun assertKeepsStackTrace(
    original: Throwable,
    forwarded: Throwable?,
) {
    val frames = original.getStackTrace()
    val text = forwarded?.message.orEmpty()
    assertTrue(frames.isNotEmpty(), "the original has no frames to compare")
    frames.forEach { assertTrue(it in text, "missing frame: $it") }
}
