package io.github.kemurixd.lurk.android.phone.watch

import android.app.Application
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.phone.Pictured
import io.github.kemurixd.lurk.android.phone.capturePicture
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.HighlightType
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatEmotes
import io.github.kemurixd.lurk.feature.chat.ChatNotice
import io.github.kemurixd.lurk.feature.chat.ChatPollChoice
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatRowKind
import io.github.kemurixd.lurk.feature.chat.ChatRules
import io.github.kemurixd.lurk.feature.chat.ChatSevenTvTrouble
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.seconds

private const val PIN =
    "Giveaway closes at half time. Type !giveaway in chat to join, one entry each. " +
        "The winner is picked live after the shootout."

/** Chat under the picture as it was signed off, with made-up people. Emotes have no network to come from. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class PhoneChatScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var shown by mutableStateOf(ChatUiState())

    private val long = Said + Said.map { it.copy(id = "again ${it.id}") }

    private fun shoot(
        name: String,
        state: ChatUiState,
        light: Boolean = false,
        fontScale: Float = 1f,
        before: () -> Unit = {},
    ) {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        shown = state
        compose.mainClock.autoAdvance = false
        compose.setContent {
            Pictured(light, fontScale) {
                WatchScreen(
                    watching(WatchView.PLAYING),
                    onIntent = {},
                    onTurn = {},
                    hasPicture = true,
                    now = { NOW },
                    insets = WindowInsets(top = 50.dp),
                    chat = { PhoneChat(shown, ChatSettings(), onIntent = {}, now = { NOW }) },
                )
            }
        }
        settle()
        before()
        settle()
        capturePicture(name)
    }

    /** Once for what was changed, and once for what the list says about it. */
    private fun settle() =
        repeat(2) {
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(300)
            compose.waitForChat()
        }

    private fun chat(
        rows: List<ChatRow> = long,
        connection: ChatConnection = ChatConnection.CONNECTED,
        vararg notices: ChatNotice,
    ) = ChatUiState(rows = rows, connection = connection, notices = notices.toList())

    private fun find(view: View): RecyclerView? =
        when (view) {
            is RecyclerView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }

    @Test
    fun a30Moving() = shoot("A30_chat", chat())

    @Test
    fun a30InTheLightTheme() = shoot("A30_chat_light", chat(Answers), light = true)

    @Test
    fun a30WithTextTwiceAsLarge() = shoot("A30_chat_large_text", chat(), fontScale = 2f)

    @Test
    fun a32YourName() = shoot("A32_your_name", chat(Said.take(5) + Answers[4] + Said[5]))

    @Test
    fun a34Replies() = shoot("A34_replies", chat(Said.take(4) + Answers[1] + Said[6]))

    @Test
    fun a35DeletedAndTimedOut() =
        shoot(
            "A35_deleted",
            chat(
                Said.take(3) + Answers[2] + Said[4] +
                    ChatRow(
                        "t",
                        ChatRowKind.LINE,
                        null,
                        null,
                        emptyList(),
                        heading = "dashh was timed out for 10 minutes",
                    ),
            ),
        )

    @Test
    fun a36SubsGiftsAndRaids() = shoot("A36_subs_and_raids", chat(Said.take(2) + Given + Said[5]))

    @Test
    fun a37OnKick() = shoot("A37_kick", chat(Said.take(2) + OnKick + Said[5]))

    @Test
    fun a59MoreOfTwitch() =
        shoot(
            "A59_more_twitch",
            chat(MoreOfTwitch, notices = arrayOf(ChatNotice.HypeTrain("t", 3, 64, NOW + 130.seconds))),
        )

    @Test
    fun a39PinOpened() =
        shoot(
            "A39_pin_opened",
            chat(
                notices =
                    arrayOf(
                        ChatNotice.Pin("pin", line(99, Maple, PIN), by = "softserve", paid = false, endsAt = null),
                    ),
            ),
        ) { compose.onNodeWithContentDescription("Show all of it").performClick() }

    @Test
    fun a46AHiddenEmote() = shoot("A46_hidden_emote", chat(Said.take(4) + line(50, Dashh, Hidden) + Said[5]))

    @Test
    fun a33Highlights() =
        shoot(
            "A33_highlights",
            chat(
                Answers +
                    line(20, Pinto, "hello from Leeds, love the stream")
                        .copy(highlight = HighlightType.FIRST_MESSAGE, heading = "First message") +
                    notice(21, HighlightType.TWITCH_SUB, "oddly_june gifted 5 subs") +
                    notice(22, HighlightType.TWITCH_RAID, "maple_ is raiding with 240 viewers"),
            ),
        )

    @Test
    fun a38PinAndPoll() =
        shoot(
            "A38_pin_and_poll",
            chat(
                notices =
                    arrayOf(
                        ChatNotice.Pin("pin", line(99, Maple, PIN), by = "softserve", paid = false, endsAt = null),
                        ChatNotice.Poll(
                            "poll",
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
    fun a41Rules() =
        shoot("A41_rules", chat().copy(rules = ChatRules(slowSeconds = 5, followersOnlyMinutes = 0, emotesOnly = true)))

    @Test
    fun a42Joining() = shoot("A42_joining", chat(emptyList(), ChatConnection.JOINING))

    @Test
    fun a43ConnectionLost() = shoot("A43_reconnecting", chat(connection = ChatConnection.RECONNECTING))

    @Test
    fun a44Nobody() = shoot("A44_quiet", chat(emptyList()))

    @Test
    fun a45SevenTvIsDown() =
        shoot("A45_7tv", chat().copy(emotes = ChatEmotes(sevenTvTrouble = ChatSevenTvTrouble(false, null))))

    @Test
    fun a31ScrolledUp() {
        shoot("A31_scrolled_up", chat()) {
            compose.runOnUiThread { find(compose.activity.window.decorView)!!.scrollBy(0, -200) }
            shown = chat(long + Said.take(12).map { it.copy(id = "new ${it.id}") })
        }
    }
}
