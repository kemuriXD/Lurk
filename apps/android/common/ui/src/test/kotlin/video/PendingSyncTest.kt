package io.github.kemurixd.lurk.android.common.ui.video

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The Android 14 resize sync holds the window's next frame until its group is marked ready. A second resize before the
 * view has drawn must let the first group go, or the window waits on it until the platform's timeout.
 */
class PendingSyncTest {
    private val ready = mutableListOf<String>()
    private val sync = PendingSync<String> { ready += it }

    @Test
    fun aNewSyncLetsThePreviousOneGoFirst() {
        sync.replace { "first" }

        sync.replace {
            // The previous group is ready before the next one is even made.
            assertEquals(listOf("first"), ready)
            "second"
        }

        assertEquals(listOf("first"), ready)
    }

    @Test
    fun releaseMarksThePendingSyncReadyOnce() {
        sync.replace { "only" }

        sync.release()
        sync.release()

        assertEquals(listOf("only"), ready)
    }

    @Test
    fun releaseWithNothingPendingDoesNothing() {
        sync.release()

        assertEquals(emptyList<String>(), ready)
    }
}
