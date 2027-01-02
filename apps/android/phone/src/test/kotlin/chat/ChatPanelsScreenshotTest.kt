package io.github.kemurixd.lurk.android.phone.chat

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.OwnPictures
import io.github.kemurixd.lurk.android.phone.Pictured
import io.github.kemurixd.lurk.android.phone.capturePicture
import io.github.kemurixd.lurk.android.phone.watch.Given
import io.github.kemurixd.lurk.android.phone.watch.Hidden
import io.github.kemurixd.lurk.android.phone.watch.MadeUpVideo
import io.github.kemurixd.lurk.android.phone.watch.NOW
import io.github.kemurixd.lurk.android.phone.watch.Said
import io.github.kemurixd.lurk.android.phone.watch.WatchScreen
import io.github.kemurixd.lurk.android.phone.watch.Wren
import io.github.kemurixd.lurk.android.phone.watch.line
import io.github.kemurixd.lurk.android.phone.watch.waitForChat
import io.github.kemurixd.lurk.android.phone.watch.watching
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.SidewaysChat
import io.github.kemurixd.lurk.feature.chat.ChatBadge
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatDay
import io.github.kemurixd.lurk.feature.chat.ChatHistory
import io.github.kemurixd.lurk.feature.chat.ChatHistoryState
import io.github.kemurixd.lurk.feature.chat.ChatPerson
import io.github.kemurixd.lurk.feature.chat.ChatPicture
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import io.github.kemurixd.lurk.feature.chat.ChatRow
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import io.github.kemurixd.lurk.feature.player.WatchView
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.util.TimeZone
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

private const val UPRIGHT = "w412dp-h915dp-xhdpi"
private const val SIDEWAYS = "w915dp-h412dp-land-xhdpi"
private const val SMALL = "w360dp-h800dp-xhdpi"
private const val SMALL_SIDEWAYS = "w800dp-h360dp-land-xhdpi"
private const val TIGHT = "w360dp-h640dp-xhdpi"

/** Where the emote of the last line is, in its middle. */
private const val EMOTE = 160f
private const val SIDE = 6f

private fun picture(name: String) = ChatPicture(36, 32, listOf(EmoteImage(1, "https://pictures.invalid/$name.png")))

private val Known = Wren.copy(badges = listOf(ChatBadge("vip", "VIP", ChatPicture(18, 18, picture("badge").images))))
private val Smile = Hidden.copy(name = "sipSmile", picture = picture("smile"), flagged = false)
private val Hers =
    listOf(
        "let him cook",
        "that save",
        "left side is wide open all night",
        "who let him take the last one",
        "same keeper as last week",
        "good evening everybody",
    ).mapIndexed { at, text -> line(100 - at * 7, Known, text) }

/** What opens over chat as it was signed off, with made-up people. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = UPRIGHT)
class ChatPanelsScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val shown = MutableStateFlow(ChatUiState(connection = ChatConnection.CONNECTED))
    private val settings = MutableStateFlow(ChatSettings())
    private val person = MutableStateFlow<ChatPerson?>(null)
    private val zone = TimeZone.getDefault()

    @Before
    fun drawOurOwn() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        val drawn = Bitmap.createBitmap(36, 32, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF2D06B.toInt() }
        Canvas(drawn).drawRoundRect(0f, 0f, 36f, 32f, 12f, 12f, paint)
        val bytes = ByteArrayOutputStream().also { drawn.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        OwnPictures.source = { bytes }
    }

    @After
    fun drawNoMore() {
        OwnPictures.source = null
        TimeZone.setDefault(zone)
    }

    private fun shoot(
        name: String,
        rows: List<ChatRow> = Said + line(60, Known, ChatPiece.Text("that save "), Smile),
        light: Boolean = false,
        fontScale: Float = 1f,
        on: Platform = Platform.TWITCH,
        open: () -> Unit,
    ) {
        val resolver = ApplicationProvider.getApplicationContext<Application>().contentResolver
        Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        // The sheet is a window of its own, which has it from the system.
        RuntimeEnvironment.setFontScale(fontScale)
        shown.value = shown.value.copy(rows = rows)
        val stream = watching(WatchView.PLAYING)
        val state = stream.copy(stream = stream.stream!!.copy(channel = ChannelRef(on, "softserve")))
        compose.setContent {
            Pictured(light, LocalDensity.current.fontScale) {
                WatchScreen(
                    state,
                    onIntent = {},
                    onTurn = {},
                    hasPicture = true,
                    now = { NOW },
                    videoModifier = if (LocalConfiguration.current.screenWidthDp > 600) MadeUpVideo else Modifier,
                    insets = WindowInsets(top = 50.dp),
                    chat = ShownChat(shown, settings, onIntent = {}, person),
                )
            }
        }
        compose.waitForChat()
        open()
        compose.waitForChat()
        capturePicture(name)
    }

    private fun find(view: View): RecyclerView? =
        when (view) {
            is RecyclerView -> view
            is ViewGroup -> (0 until view.childCount).firstNotNullOfOrNull { find(view.getChildAt(it)) }
            else -> null
        }

    private fun hold() {
        compose.runOnUiThread {
            val list = find(compose.activity.window.decorView)!!
            list.getChildAt(list.childCount - 1).performAccessibilityAction(
                AccessibilityNodeInfo.ACTION_LONG_CLICK,
                null,
            )
        }
        compose.waitForChat()
    }

    private fun press(text: String) {
        compose.onNode(hasClickAction() and (hasText(text) or hasContentDescription(text))).performClick()
        compose.waitForChat()
    }

    private fun openWren() {
        val channel = ChannelRef(Platform.TWITCH, "wren")
        person.value = ChatPerson(Known, channel, "https://pictures.invalid/4.png", Hers)
        hold()
        press("About wren")
    }

    private fun openHistory(change: (ChatHistory) -> ChatHistory = { it }) {
        openWren()
        press("Full history")
        val before = Hers.map { it.copy(id = "old ${it.id}", sentAt = it.sentAt?.minus(5.days)) }
        val history =
            ChatHistory(
                ChatHistoryState.READY,
                "https://archive.invalid",
                listOf(ChatDay(NOW - 60.minutes, Hers), ChatDay(NOW - 5.days, before)),
            )
        person.value = person.value!!.copy(history = change(history))
    }

    /** Lines still being laid out after a test find no app any more, and the next test is blamed for it. */
    @After
    fun noLineIsLeftToLayOut() = compose.waitForChat()

    @Test
    fun a47Message() = shoot("A47_message") { hold() }

    @Test
    fun a47WithTextTwiceAsLarge() = shoot("A47_message_large_text", fontScale = 2f) { hold() }

    @Test
    fun a48Person() = shoot("A48_person") { openWren() }

    @Test
    fun a50Emote() = shoot("A50_emote") { openTheEmote() }

    @Test
    fun a51Settings() = shoot("A51_settings") { press("Chat settings") }

    @Test
    fun a52Highlights() =
        shoot("A52_highlights") {
            press("Chat settings")
            press("Highlights")
        }

    @Test
    fun a55PersonInTheLightTheme() = shoot("A55_person_light", light = true) { openWren() }

    @Test
    fun a51InTheLightTheme() = shoot("A51_settings_light", light = true) { press("Chat settings") }

    @Test
    fun a56Notice() = shoot("A56_notice", Said + Given[1]) { hold() }

    @Test
    fun a57Dismissed() =
        shoot("A57_dismissed", Said + Given[1]) {
            hold()
            press("Dismiss")
        }

    @Test
    fun a62HighlightsOnKick() =
        shoot("A62_highlights_kick", on = Platform.KICK) {
            press("Chat settings")
            press("Highlights")
        }

    @Test
    fun a63History() = shoot("A63_history") { openHistory() }

    @Test
    fun a64HistoryLoading() =
        shoot("A64_history_loading") {
            openHistory { it.copy(state = ChatHistoryState.LOADING, days = emptyList()) }
        }

    @Test
    fun a65NothingKept() =
        shoot("A65_history_nothing") {
            openHistory { it.copy(state = ChatHistoryState.NOTHING_KEPT, days = emptyList()) }
        }

    @Test
    fun a66HistoryFailed() =
        shoot("A66_history_failed") {
            openHistory { it.copy(state = ChatHistoryState.CANT_LOAD, days = emptyList()) }
        }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as25Message() = shoot("AS25_message") { hold() }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as26Person() = shoot("AS26_person") { openWren() }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as27Emote() = shoot("AS27_emote") { openTheEmote() }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as28Settings() = shoot("AS28_settings") { press("Chat settings") }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as29Highlights() =
        shoot("AS29_highlights") {
            press("Chat settings")
            press("Highlights")
        }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as34SettingsOver() {
        settings.value = ChatSettings(sideways = SidewaysChat.OVER)
        shoot("AS34_settings_over") { press("Chat settings") }
    }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as36Notice() = shoot("AS36_notice", Said + Given[1]) { hold() }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as37Dismissed() =
        shoot("AS37_dismissed", Said + Given[1]) {
            hold()
            press("Dismiss")
        }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as38History() = shoot("AS38_history") { openHistory() }

    @Test
    @Config(qualifiers = SIDEWAYS)
    fun as38HistoryFailed() =
        shoot("AS38_history_failed") {
            openHistory { it.copy(state = ChatHistoryState.CANT_LOAD, days = emptyList()) }
        }

    @Test
    @Config(qualifiers = SMALL)
    fun z25PersonOnASmallPhone() = shoot("Z25_person") { openWren() }

    @Test
    @Config(qualifiers = TIGHT)
    fun z27SettingsOnASmallPhone() = shoot("Z27_settings") { press("Chat settings") }

    @Test
    @Config(qualifiers = SMALL_SIDEWAYS)
    fun z34SettingsSidewaysOnASmallPhone() = shoot("Z34_settings") { press("Chat settings") }

    private fun openTheEmote() {
        compose.runOnUiThread {
            val list = find(compose.activity.window.decorView)!!
            val line = list.getChildAt(list.childCount - 1)
            val density = line.resources.displayMetrics.density
            val at = SystemClock.uptimeMillis()
            listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP).forEach {
                val x = (if (line.width > 360 * density) EMOTE else EMOTE - SIDE) * density
                line.dispatchTouchEvent(MotionEvent.obtain(at, at + 10, it, x, line.height / 2f, 0))
            }
        }
    }
}
