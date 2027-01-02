package io.github.kemurixd.lurk.android.tv.watch

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.Pictured
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.capturePicture
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.ChatSpot
import io.github.kemurixd.lurk.core.model.ChatWidth
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone

private val Video = Brush.linearGradient(listOf(Color(0xFF9DB8A0), Color(0xFF3F6B4E), Color(0xFFC9B27C)))
private val Docked = ChatSettings(docked = true)

/** Chat in each of its places on the page of a stream, and its settings, as they were signed off. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvChatPlacesScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun sameClockEverywhere() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    private fun shoot(
        name: String,
        settings: ChatSettings,
        page: ChatPage? = null,
        controls: Boolean = false,
        view: WatchView = WatchView.PLAYING,
        platform: Platform = Platform.TWITCH,
        notices: List<ChatNotice> = emptyList(),
        key: Key? = null,
    ) {
        val remote = ChatRemote(mutableStateOf(settings))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured {
                TvWatch(
                    watching(view, controls = controls, stream = watched(platform)),
                    onIntent = {},
                    onLeave = {},
                    hasPicture = true,
                    now = { NOW },
                    // What the hole for the video clears shows this in its place.
                    videoModifier = Modifier.background(Video),
                    hasChat = true,
                    chatRemote = remote,
                ) {
                    remote.notices = notices.fitting(settings).map(ChatNotice::id)
                    TvChatBox(ChatUiState(rows = Said, notices = notices), settings, { NOW }, remote = it)
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        page?.let { compose.runOnIdle { remote.open(it) } }
        key?.let {
            compose.onRoot().performKeyInput { pressKey(it) }
            compose.mainClock.advanceTimeBy(300)
        }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForChat()
        compose.mainClock.advanceTimeBy(600)
        capturePicture(name)
    }

    private fun at(
        place: ChatPlace,
        messages: Int,
    ) = ChatSettings(place = place, messages = messages)

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun w36Left() = shoot("W36_left", at(ChatPlace.LEFT, 10))

    @Test
    fun w36LeftWithTheControls() = shoot("W36_left_controls", at(ChatPlace.LEFT, 10), controls = true)

    @Test
    fun w37BottomRight() = shoot("W37_bottom_right", at(ChatPlace.BOTTOM_RIGHT, 5))

    @Test
    fun w38TopRight() = shoot("W38_top_right", at(ChatPlace.TOP_RIGHT, 5))

    @Test
    fun w39AlongTheBottom() = shoot("W39_bottom", at(ChatPlace.BOTTOM, 3))

    @Test
    fun w39AlongTheBottomWithTheControls() = shoot("W39_bottom_controls", at(ChatPlace.BOTTOM, 3), controls = true)

    @Test
    fun w42Settings() = shoot("W42_settings", ChatSettings(), ChatPage.SETTINGS)

    @Test
    fun w43Position() = shoot("W43_position", ChatSettings(), ChatPage.POSITION)

    @Test
    fun w44PlacedByHand() =
        shoot("W44_by_hand", at(ChatPlace.FREE, 6).copy(spot = ChatSpot(0.875f, 0.42f)), ChatPage.MOVE)

    @Test
    fun w45Fewest() = shoot("W45_fewest", at(ChatPlace.RIGHT, 3))

    @Test
    fun w47Size() = shoot("W47_size", at(ChatPlace.BOTTOM_RIGHT, 7), ChatPage.RESIZE)

    @Test
    fun w47SizeOnTheLeft() = shoot("W47_size_left", at(ChatPlace.TOP_LEFT, 5), ChatPage.RESIZE)

    @Test
    fun w48LargeText() = shoot("W48_large_text", ChatSettings(textSize = ChatSize.LARGE))

    @Test
    fun w49Wide() = shoot("W49_wide", ChatSettings(width = ChatWidth.WIDE))

    @Test
    fun w50Dismiss() =
        shoot(
            "W50_dismiss",
            ChatSettings(),
            controls = true,
            notices = listOf(pinned("p")),
            key = Key.DirectionUp,
        )

    @Test
    fun w50DismissInALowBox() =
        shoot(
            "W50_dismiss_low",
            at(ChatPlace.BOTTOM_RIGHT, 3),
            controls = true,
            notices = listOf(pinned("p"), pinned("q")),
            key = Key.DirectionUp,
        )

    @Test
    fun w54Highlights() = shoot("W54_highlights", ChatSettings(), ChatPage.HIGHLIGHTS)

    @Test
    fun w55HighlightsOnKick() =
        shoot("W55_highlights_kick", ChatSettings(), ChatPage.HIGHLIGHTS, platform = Platform.KICK)

    @Test
    fun w88Docked() = shoot("W88_docked", Docked)

    @Test
    fun w89DockedWithTheControls() = shoot("W89_docked_controls", Docked, controls = true)

    /** Not drawn. What there is to say stands in the middle of the picture. */
    @Test
    fun dockedWhileReconnecting() = shoot("docked_reconnecting", Docked, view = WatchView.RECONNECTING)

    @Test
    fun w90DockedSettings() = shoot("W90_docked_settings", Docked, ChatPage.SETTINGS)

    @Test
    fun w91DockedPosition() = shoot("W91_docked_position", Docked, ChatPage.POSITION)

    @Test
    fun w93DockedOverTheVideo() = shoot("W93_docked_over", Docked.copy(dockedOver = true))

    @Test
    fun w94DockedOverSettings() =
        shoot("W94_docked_over_settings", Docked.copy(dockedOver = true), ChatPage.SETTINGS, key = Key.DirectionDown)

    @Test
    fun w95DockedWidth() = shoot("W95_docked_width", Docked, ChatPage.RESIZE)

    @Test
    fun w96DockedWidest() = shoot("W96_docked_widest", Docked.copy(dockedWidth = ChatWidth.WIDE), ChatPage.RESIZE)

    @Test
    fun w97DockedNarrowest() =
        shoot("W97_docked_narrowest", Docked.copy(dockedWidth = ChatWidth.NARROW), ChatPage.RESIZE)

    @Test
    fun theBackgroundHasSteps() = shoot("chat_background", ChatSettings(), ChatPage.BACKGROUND)

    @Test
    fun theTextSizeHasFour() = shoot("chat_text_size", ChatSettings(), ChatPage.TEXT_SIZE)
}
