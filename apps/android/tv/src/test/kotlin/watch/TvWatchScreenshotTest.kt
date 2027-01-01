package io.github.kemurixd.lurk.android.tv.watch

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.Pictured
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.capturePicture
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** In place of a video: light and dark parts, so that the shades over it can be seen. */
private val Video = Brush.linearGradient(listOf(Color(0xFF9DB8A0), Color(0xFF3F6B4E), Color(0xFFC9B27C)))

/** The frames of watching as they were signed off, drawn with made-up channels, and the states between them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvWatchScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private fun shoot(
        name: String,
        state: WatchUiState,
        keys: List<Key> = emptyList(),
    ) {
        // A still clock, so that the dots and the spinner are caught at the same moment every time.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured {
                Box(Modifier.fillMaxSize().background(Video)) {
                    TvWatch(state, onIntent = {}, onLeave = {}, hasPicture = true, now = { NOW })
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        keys.forEach { key ->
            compose.onRoot().performKeyInput { pressKey(key) }
            compose.mainClock.advanceTimeBy(600)
        }
        capturePicture(name)
    }

    @Test
    fun w83Playing() = shoot("W83_playing", watching())

    @Test
    fun w2TheControlsAreHidden() = shoot("W2_hidden", watching(controls = false))

    @Test
    fun w84Paused() = shoot("W84_paused", watching(WatchView.PAUSED))

    @Test
    fun w4Starting() = shoot("W4_starting", watching(WatchView.STARTING))

    @Test
    fun w5Reconnecting() = shoot("W5_reconnecting", watching(WatchView.RECONNECTING))

    @Test
    fun w6WontPlay() = shoot("W6_wont_play", watching(WatchView.WONT_PLAY))

    @Test
    fun w7Ended() = shoot("W7_ended", watching(WatchView.ENDED))

    @Test
    fun w16Switching() = shoot("W16_switching", watching(switching = true))

    @Test
    fun theSwitchButtonHasTheFocus() =
        shoot("watch_switch_focused", watching(), listOf(Key.DirectionRight, Key.DirectionRight))

    @Test
    fun backToLiveHasTheFocus() =
        shoot("watch_back_to_live_focused", watching(behind = true), listOf(Key.DirectionRight))

    @Test
    fun aTileUnderAStreamThatWontPlay() =
        shoot("watch_wont_play_tile", watching(WatchView.WONT_PLAY), listOf(Key.DirectionDown, Key.DirectionRight))

    @Test
    fun itWaitsForMore() = shoot("watch_buffering", watching(controls = false).copy(buffering = true))

    @Test
    fun theOthersAreStillComing() = shoot("watch_switching_loading", watching(switching = true, others = emptyList()))

    @Test
    fun endedWithNoOneElse() = shoot("watch_ended_alone", watching(WatchView.ENDED, others = emptyList()))

    @Test
    fun longNames() {
        val long = "Extraordinarily_Long_Name_That_Goes_On_And_On"
        val others = Others.toMutableList()
        others[0] = others[0].copy(displayName = long, category = Category(Platform.KICK, "x", long, null))
        others[1] = others[1].copy(displayName = "ゲーム実況チャンネル", category = null, avatarUrl = null)
        val title = "A title that says all there is to say about this stream and then a little more 🔥"
        val stream = watched(Platform.KICK).copy(displayName = long, title = title, viewers = 1_500_000)
        shoot("watch_long_names", watching(stream = stream, switching = true, others = others))
    }

    @Test
    fun aChannelWithNothingButItsName() =
        shoot(
            "watch_bare",
            watching(stream = watched().copy(title = "", startedAt = null, avatarUrl = null, thumbnailUrl = null)),
        )
}
