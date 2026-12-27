package io.github.kemurixd.lurk.android.common.ui.video

import android.app.Application
import android.os.Looper
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The surface keeps a fixed buffer of the video's own size and leaves the scaling to the view's bounds. A buffer that
 * follows the view can keep a size it had only for a moment, and then draws the video in a corner.
 */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VideoSurfaceTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var width by mutableStateOf(320.dp)
    private var stream by mutableStateOf("one")
    private var shown by mutableStateOf<Player?>(null)
    private var hasPicture: Boolean? = null

    private fun show(player: Player?) {
        shown = player
        compose.setContent {
            Box(Modifier.size(width, width * 9 / 16)) {
                VideoSurface(shown, stream, onPicture = {
                    hasPicture =
                        it
                })
            }
        }
        idle()
    }

    private fun idle() {
        shadowOf(Looper.getMainLooper()).idle()
        compose.waitForIdle()
    }

    private fun change(block: () -> Unit) {
        compose.runOnIdle(block)
        idle()
    }

    private fun surface(): VideoSurfaceView =
        checkNotNull(
            compose.activity.window.decorView
                .find(),
        ) { "no video surface in the window" }

    private fun View.find(): VideoSurfaceView? =
        when (this) {
            is VideoSurfaceView -> this
            is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).find() }
            else -> null
        }

    /** What `setFixedSize` of a surface's holder records on a device but not here: a SurfaceView measures by it. */
    private fun SurfaceView.recordFixedSize(
        width: Int,
        height: Int,
    ) = listOf("mRequestedWidth" to width, "mRequestedHeight" to height).forEach { (name, value) ->
        SurfaceView::class.java
            .getDeclaredField(name)
            .apply { isAccessible = true }
            .setInt(this, value)
    }

    private fun assertSize(
        width: Dp,
        height: Dp,
        view: View = surface(),
    ) = with(compose.density) {
        assertEquals(width.toPx(), view.width.toFloat(), 1f)
        assertEquals(height.toPx(), view.height.toFloat(), 1f)
    }

    private fun assertPicture(shown: Boolean) = assertEquals(shown, hasPicture)

    @Test
    fun theBufferIsTheVideosSizeAndFollowsItsChanges() {
        val player = OnePicturePlayer(VideoSize(1280, 720))
        show(player)
        assertEquals(IntSize(1280, 720), surface().bufferSize)

        change { player.size = VideoSize(1920, 1080) }

        assertEquals(IntSize(1920, 1080), surface().bufferSize)
    }

    @Test
    fun theVideoFillsItsAreaAfterTheAreaChangesSize() {
        show(OnePicturePlayer(VideoSize(1920, 1080)))
        val before = surface()

        change { width = 240.dp }

        assertSame(before, surface())
        assertSize(240.dp, 135.dp)
    }

    @Test
    fun aVideoSmallerThanItsAreaIsScaledUpToFillIt() {
        show(OnePicturePlayer(VideoSize(160, 90)))
        val view = surface()
        view.recordFixedSize(160, 90)

        change { view.requestLayout() }

        assertSize(320.dp, 180.dp)
    }

    @Test
    fun aVideoOfAnotherShapeKeepsItsShape() {
        show(OnePicturePlayer(VideoSize(120, 90)))

        assertSize(240.dp, 180.dp)
    }

    @Test
    fun aRoundingDifferenceLeavesNoLineAtTheEdge() {
        assertEquals(IntSize(1278, 720), videoFitSize(IntSize(1278, 720), IntSize(1920, 1080)))
        assertEquals(IntSize(405, 720), videoFitSize(IntSize(1280, 720), IntSize(1080, 1920)))
    }

    @Test
    fun aFixedBufferDoesNotSetTheViewsOwnSize() {
        val view = VideoSurfaceView(compose.activity)
        view.recordFixedSize(852, 480)

        view.measure(atMost(1080), atMost(608))

        assertEquals(1080 to 608, view.measuredWidth to view.measuredHeight)
    }

    private fun atMost(px: Int) = View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.AT_MOST)

    @Test
    fun thePlayerDrawsIntoTheSurfaceAndANewOneTakesOver() {
        val first = OnePicturePlayer()
        val second = OnePicturePlayer()
        show(first)
        assertSame(surface(), first.output)

        change { shown = second }

        assertEquals(null, first.output)
        assertSame(surface(), second.output)
    }

    @Test
    fun itSaysWhenTheFirstPictureIsThere() {
        val player = OnePicturePlayer()
        show(player)
        assertPicture(false)

        change { player.draw() }

        assertPicture(true)
    }

    @Test
    fun aReloadOfTheSameStreamKeepsTheLastPicture() {
        val player = OnePicturePlayer()
        show(player)
        change { player.draw() }

        change { player.hasTracks = false }

        assertPicture(true)
    }

    @Test
    fun anotherStreamStartsWithoutAPictureAgain() {
        val player = OnePicturePlayer()
        show(player)
        change { player.draw() }

        change {
            stream = "two"
            player.hasTracks = false
        }
        assertPicture(false)
        change { player.draw() }

        assertPicture(true)
    }

    @Test
    fun theResizeSyncIsForAndroid14Only() {
        assertTrue(needsResizeSync(34, "vendor/device:14/user"))
        assertFalse(needsResizeSync(33, "vendor/device:13/user"))
        assertFalse(needsResizeSync(35, "vendor/device:15/user"))
        assertFalse(needsResizeSync(34, "robolectric"))
    }

    /** A player with one live video, whose size and pictures the test decides. */
    private class OnePicturePlayer(
        initial: VideoSize = VideoSize(1920, 1080),
    ) : SimpleBasePlayer(Looper.getMainLooper()) {
        var output: Any? = null
            private set
        private var drawn = false

        var size: VideoSize = initial
            set(value) {
                field = value
                invalidateState()
            }

        var hasTracks = true
            set(value) {
                field = value
                invalidateState()
            }

        fun draw() {
            hasTracks = true
            drawn = true
            invalidateState()
            drawn = false
        }

        private val video =
            Tracks(
                listOf(
                    Tracks.Group(
                        TrackGroup(Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).build()),
                        false,
                        intArrayOf(C.FORMAT_HANDLED),
                        booleanArrayOf(true),
                    ),
                ),
            )

        override fun getState(): State =
            State
                .Builder()
                .setAvailableCommands(
                    Player.Commands
                        .Builder()
                        .addAll(Player.COMMAND_SET_VIDEO_SURFACE, Player.COMMAND_GET_TRACKS)
                        .build(),
                ).setPlaylist(
                    listOf(
                        MediaItemData
                            .Builder("live")
                            .setMediaItem(MediaItem.EMPTY)
                            .setTracks(if (hasTracks) video else Tracks.EMPTY)
                            .build(),
                    ),
                ).setPlaybackState(Player.STATE_READY)
                .setVideoSize(size)
                .setNewlyRenderedFirstFrame(drawn)
                .build()

        override fun handleSetVideoOutput(videoOutput: Any): ListenableFuture<*> {
            output = videoOutput
            return Futures.immediateVoidFuture()
        }

        override fun handleClearVideoOutput(videoOutput: Any?): ListenableFuture<*> {
            if (videoOutput == null || videoOutput == output) output = null
            return Futures.immediateVoidFuture()
        }
    }
}
