package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SETTLE_MILLIS = 600L

/** The TV's frames as they were signed off, drawn with made-up channels, and the states between them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = TV)
class TvScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val model = TvModel(noList(LivePage.Loading), {}, now = { 0 })

    private fun shoot(
        name: String,
        state: TopLiveUiState = live(),
        then: TvModel.() -> Unit = {},
    ) {
        // A still clock, so that the dots are caught at the same moment every time.
        compose.mainClock.autoAdvance = false
        model.openingEnded()
        model.show(state)
        model.then()
        compose.setContent { Pictured { TvFrame(model, now = NOW::toEpochMilliseconds) } }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        capturePicture(name)
    }

    private fun opening(
        name: String,
        atMillis: Long,
    ) {
        compose.mainClock.autoAdvance = false
        model.show(live())
        compose.setContent { Pictured { TvRoot(model, follow = {}, now = NOW::toEpochMilliseconds) {} } }
        compose.mainClock.advanceTimeBy(atMillis)
        capturePicture(name)
    }

    private fun TvModel.move(vararg ways: TvMove) = ways.forEach(::move)

    @Test
    fun t1TheOpeningStarts() = opening("T1_opening", atMillis = 32)

    @Test
    fun t2TheFaceLooksOut() = opening("T2_opening_face", atMillis = 500)

    @Test
    fun t3Live() = shoot("T3_live")

    @Test
    fun t4ScrolledByOneRow() = shoot("T4_scrolled") { move(TvMove.DOWN) }

    @Test
    fun t5TheMenuIsOpen() = shoot("T5_menu") { move(TvMove.LEFT) }

    @Test
    fun t5TheMenuOnAnotherPlace() = shoot("T5_menu_other_place") { move(TvMove.LEFT, TvMove.UP) }

    @Test
    fun t6Loading() = shoot("T6_loading", noList(LivePage.Loading))

    @Test
    fun t7OneServiceDown() = shoot("T7_one_down", live(page = LivePage.Channels(notResponding = Platform.KICK)))

    @Test
    fun t7TheNextPageFailed() =
        shoot("T7_next_page_failed", live().copy(loadMoreErrors = mapOf(Platform.TWITCH to LurkError.Timeout))) {
            repeat(9) { move(TvMove.DOWN) }
        }

    @Test
    fun t8Offline() = shoot("T8_offline", noList(LivePage.Offline))

    @Test
    fun t8BothServicesDown() = shoot("T8_both_down", noList(LivePage.NotResponding(null)))

    @Test
    fun t9NothingLiveOnKick() =
        shoot("T9_quiet", noList(LivePage.Quiet(Platform.KICK, Platform.TWITCH), PlatformFilter.KICK))

    @Test
    fun t10FollowingSignedOut() =
        shoot("T10_following") {
            move(TvMove.LEFT, TvMove.UP)
            press()
        }

    @Test
    fun aFilterHasTheFocus() = shoot("filter_focused") { move(TvMove.UP, TvMove.RIGHT, TvMove.RIGHT) }

    @Test
    fun theChosenFilterHasTheFocus() = shoot("filter_chosen_focused") { move(TvMove.UP, TvMove.RIGHT) }

    @Test
    fun unusualChannels() {
        val long = "a very long name that could never fit on one card"
        val arabic = "قناة الألعاب المسائية"
        val names = listOf(long, arabic, "🎮 VoltaicVee 🏆✨", "ゲーム実況チャンネル")
        val streams = List(20, ::channel).toMutableList()
        names.forEachIndexed { index, name ->
            streams[index] =
                streams[index].copy(displayName = name, category = Category(Platform.KICK, "x", name, null))
        }
        streams[4] = streams[4].copy(thumbnailUrl = null)
        streams[5] = streams[5].copy(category = null)
        streams[6] = streams[6].copy(avatarUrl = null, startedAt = null)
        streams[7] = streams[7].copy(viewers = 0, thumbnailUrl = null, avatarUrl = null, category = null)
        shoot("unusual_channels", live(streams = streams)) { move(TvMove.RIGHT) }
    }
}
