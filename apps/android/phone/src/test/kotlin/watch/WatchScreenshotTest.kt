package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.phone.Pictured
import io.github.kemurixd.lurk.android.phone.capturePicture
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.SidewaysChat
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.min

private const val PHONE = "w412dp-h915dp-xhdpi"
private const val SMALL = "w360dp-h800dp-xhdpi"
private const val SIDEWAYS = "w915dp-h412dp-land-xhdpi"

/** Stands in for the video: a field under a crowd, light and dark enough to judge the shades on. */
internal val MadeUpVideo =
    Modifier.drawBehind {
        drawRect(Color.Black)
        val wide = min(size.width, size.height * 16 / 9)
        val left = (size.width - wide) / 2
        drawRect(Color(0xFF3B3F63), Offset(left, 0f), Size(wide, size.height * 0.45f))
        drawRect(Color(0xFF5B9A48), Offset(left, size.height * 0.45f), Size(wide, size.height * 0.55f))
        drawRect(Color(0xFFE6E9ED), Offset(left + wide * 0.3f, size.height * 0.2f), Size(wide * 0.4f, 8f))
    }

/** The watching frames as they were signed off, with a made-up channel and without the chat. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = PHONE)
class WatchScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    /** Hidden, which leaves only its button. */
    private val chat =
        ShownChat(
            MutableStateFlow(ChatUiState()),
            MutableStateFlow(ChatSettings(sideways = SidewaysChat.HIDDEN)),
            onIntent = {},
        )

    private fun shoot(
        name: String,
        state: WatchUiState,
        light: Boolean = false,
        fontScale: Float = 1f,
    ) {
        // With animations off the dot's ring has the size it is drawn at.
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        // A still clock, so that the spinner is caught at the same moment every time.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured(light, fontScale) {
                WatchScreen(
                    state,
                    onIntent = {},
                    onTurn = {},
                    // Only a stream on its way has shown nothing yet.
                    hasPicture = state.view != WatchView.STARTING,
                    videoModifier = MadeUpVideo,
                    now = { NOW },
                    insets = WindowInsets(top = 50.dp),
                    chat =
                        chat.takeIf {
                            LocalConfiguration.current.screenWidthDp >
                                LocalConfiguration.current.screenHeightDp
                        },
                )
            }
        }
        compose.mainClock.advanceTimeBy(300)
        capturePicture(name)
    }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun a359Controls() = shoot("A359_watching", watching(WatchView.PLAYING))

    @Test
    fun a13NoControls() = shoot("A13_watching_clean", watching(WatchView.PLAYING, controls = false))

    @Test
    fun a360Paused() = shoot("A360_paused", watching(WatchView.PAUSED))

    @Test
    fun itHasFallenBehind() = shoot("watch_behind", watching(WatchView.PLAYING, behind = true))

    @Test
    fun a15Starting() = shoot("A15_starting", watching(WatchView.STARTING))

    @Test
    fun a16Reconnecting() = shoot("A16_reconnecting", watching(WatchView.RECONNECTING))

    @Test
    fun a17WontPlay() = shoot("A17_wont_play", watching(WatchView.WONT_PLAY))

    @Test
    fun a18Ended() = shoot("A18_ended", watching(WatchView.ENDED))

    @Test
    @Config(qualifiers = SMALL)
    fun z2OnASmallPhone() = shoot("Z2_watching_360", watching(WatchView.PLAYING))

    @Test
    @Config(qualifiers = SMALL)
    fun a17WithTextTwiceAsLarge() = shoot("A17_wont_play_large_text", watching(WatchView.WONT_PLAY), fontScale = 2f)

    @Test
    fun a360InTheLightTheme() = shoot("A360_paused_light", watching(WatchView.PAUSED), light = true)

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as1Controls() = shoot("AS1_sideways", watching(WatchView.PLAYING))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as2NoControls() = shoot("AS2_sideways_clean", watching(WatchView.PLAYING, controls = false))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as5Starting() = shoot("AS5_sideways_starting", watching(WatchView.STARTING))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as6Reconnecting() = shoot("AS6_sideways_reconnecting", watching(WatchView.RECONNECTING))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as7Ended() = shoot("AS7_sideways_ended", watching(WatchView.ENDED))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as8Paused() = shoot("AS8_sideways_paused", watching(WatchView.PAUSED))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun itHasFallenBehindSideways() = shoot("watch_sideways_behind", watching(WatchView.PLAYING, behind = true))

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as9WontPlay() = shoot("AS9_sideways_wont_play", watching(WatchView.WONT_PLAY))
}
