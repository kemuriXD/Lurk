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
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.tv.NOW
import io.github.kemurixd.lurk.android.tv.Pictured
import io.github.kemurixd.lurk.android.tv.TV
import io.github.kemurixd.lurk.android.tv.capturePicture
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.core.model.PredictionState
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatEmotes
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatOutcome
import io.github.kemurixd.lurk.feature.chat.ChatPollChoice
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatSevenTvTrouble
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.TimeZone
import kotlin.time.Duration.Companion.seconds

private val Video = Brush.linearGradient(listOf(Color(0xFF9DB8A0), Color(0xFF3F6B4E), Color(0xFFC9B27C)))

/** Chat over the picture as it was signed off, with made-up people. Pictures of emotes have no network to come from. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvChatScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @Before
    fun sameClockEverywhere() = TimeZone.setDefault(TimeZone.getTimeZone("UTC"))

    private fun shoot(
        name: String,
        state: ChatUiState,
        settings: ChatSettings = ChatSettings(),
    ) {
        compose.setContent {
            LurkTheme {
                Box(Modifier.fillMaxSize().background(Video)) { TvChatBox(state, settings, now = { NOW }) }
            }
        }
        compose.waitForChat()
        capturePicture(name)
    }

    private fun chat(
        rows: List<ChatRow> = Said,
        connection: ChatConnection = ChatConnection.CONNECTED,
        vararg notices: ChatNotice,
    ) = ChatUiState(rows = rows, connection = connection, notices = notices.toList())

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun w8ChatWithTheControls() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured {
                Box(Modifier.fillMaxSize().background(Video)) {
                    TvWatch(
                        watching(),
                        onIntent = {},
                        onLeave = {},
                        hasPicture = true,
                        now = { NOW },
                        hasChat = true,
                        chat = { TvChatBox(chat(), ChatSettings(), now = { NOW }) },
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        compose.onRoot().performKeyInput { pressKey(Key.DirectionRight) }
        compose.mainClock.advanceTimeBy(600)
        compose.waitForChat()
        capturePicture("W8_chat")
    }

    @Test
    fun w9Joining() = shoot("W9_joining", chat(emptyList(), ChatConnection.JOINING))

    @Test
    fun w10Reconnecting() = shoot("W10_reconnecting", chat(connection = ChatConnection.RECONNECTING))

    @Test
    fun w20Highlights() =
        shoot(
            "W20_highlights",
            chat(
                listOf(
                    line(1, Dashh, "goal goal goal"),
                    line(2, Pinto, "hello from Leeds, love the stream")
                        .copy(highlight = HighlightType.FIRST_MESSAGE, heading = "First message"),
                    line(3, Bram, "shoot low, he never dives low")
                        .copy(highlight = HighlightType.CHANNEL_POINTS_HIGHLIGHT, heading = "Highlighted message"),
                    line(4, Tofu, "still in it"),
                ),
            ),
        )

    @Test
    fun w21HighlightsWithoutAMessage() =
        shoot(
            "W21_gifts_and_raids",
            chat(
                listOf(
                    line(1, Maple, "top corner"),
                    notice(2, HighlightType.TWITCH_SUB, "oddly_june gifted 5 subs"),
                    line(3, Tofu, "for the next save")
                        .copy(highlight = HighlightType.TWITCH_CHEER, heading = "tofu cheered 500 bits"),
                    notice(4, HighlightType.TWITCH_RAID, "maple_ is raiding with 240 viewers"),
                    line(5, Wren, "let him cook"),
                ),
            ),
        )

    @Test
    fun w22RepliesMentionsAndDeletedOnes() = shoot("W22_replies", chat(Answers))

    @Test
    fun w25Poll() =
        shoot(
            "W25_poll",
            chat(
                notices =
                    arrayOf(
                        ChatNotice.Poll(
                            "p",
                            "Where does the next one go?",
                            listOf(
                                ChatPollChoice("1", "Left", 58, 58),
                                ChatPollChoice("2", "Right", 31, 31),
                                ChatPollChoice("3", "Down the middle", 11, 11),
                            ),
                            isOver = false,
                            endsAt = NOW + 72.seconds,
                        ),
                    ),
            ),
        )

    @Test
    fun w51Prediction() =
        shoot(
            "W51_prediction",
            chat(
                notices =
                    arrayOf(
                        ChatNotice.Prediction(
                            "p",
                            "Do they win the shootout?",
                            listOf(ChatOutcome("1", "Yes", 620, 31, 62), ChatOutcome("2", "No", 380, 12, 38)),
                            PredictionState.OPEN,
                            endsAt = NOW + 48.seconds,
                        ),
                    ),
            ),
        )

    @Test
    fun w23PinAndHypeTrain() =
        shoot(
            "W23_pin_and_hype_train",
            chat(
                notices =
                    arrayOf(
                        ChatNotice.Pin(
                            "p",
                            line(
                                99,
                                Maple,
                                "Giveaway closes at half time. Type !giveaway in chat to join, one entry each.",
                            ),
                            by = "softserve",
                            paid = false,
                            endsAt = null,
                        ),
                        ChatNotice.HypeTrain("t", level = 3, percent = 40, endsAt = null),
                    ),
            ),
        )

    @Test
    fun w24YourName() = shoot("W24_your_name", chat(Said.take(5) + Answers[4] + Said[5]))

    @Test
    fun w28OnKick() = shoot("W28_kick", chat(Said.take(1) + OnKick + Said[5]))

    @Test
    fun w52MoreOfTwitch() = shoot("W52_more_twitch", chat(MoreOfTwitch))

    @Test
    fun w53WhatKickHasAbove() =
        shoot(
            "W53_kicks_pin",
            chat(
                notices =
                    arrayOf(
                        ChatNotice.Pin(
                            "k",
                            line(99, Pinto, "Best game of the night!").copy(heading = "pinto sent 500 Kicks"),
                            by = "pinto",
                            paid = true,
                            endsAt = NOW + 50.seconds,
                        ),
                    ),
            ),
        )

    @Test
    fun w32Nobody() = shoot("W32_quiet", chat(emptyList()))

    @Test
    fun w33SevenTvIsDown() =
        shoot("W33_7tv", chat().copy(emotes = ChatEmotes(sevenTvTrouble = ChatSevenTvTrouble(false, null))))

    @Test
    fun w34LargeTextWithTimes() = shoot("W34_large", chat(), ChatSettings(textSize = ChatSize.LARGE, showTimes = true))
}
