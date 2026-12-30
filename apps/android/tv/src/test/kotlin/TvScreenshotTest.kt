package io.github.kemurixd.lurk.android.tv

import android.app.Application
import androidx.compose.ui.test.junit4.v2.createComposeRule
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightUiState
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

    private val model = TvModel(noList(LivePage.Loading), {}, noSpotlight(), now = { 0 })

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

    private fun TvModel.move(vararg ways: TvMove) = ways.forEach(::move)

    /** The moments of the opening over the page it opens into, each named after its place in the movement. */
    @Test
    fun t1TheOpening() {
        aUsualDevice()
        compose.mainClock.autoAdvance = false
        model.show(live())
        compose.setContent { Pictured { TvRoot(model, follow = {}, now = NOW::toEpochMilliseconds) {} } }
        compose.captureOpening("T1_opening")
    }

    @Test
    fun t172Live() = shoot("T172_live")

    @Test
    fun t173ScrolledByOneRow() = shoot("T173_scrolled") { move(TvMove.DOWN) }

    @Test
    fun t174TheLastRow() =
        shoot("T174_last_row", live(streams = List(20, ::channel), canLoadMore = false)) {
            repeat(6) { move(TvMove.DOWN) }
            move(TvMove.RIGHT)
        }

    @Test
    fun t5TheMenuIsOpen() = shoot("T5_menu") { move(TvMove.LEFT) }

    @Test
    fun t5TheMenuOnAnotherPlace() = shoot("T5_menu_other_place") { move(TvMove.LEFT, TvMove.UP) }

    @Test
    fun t175Loading() = shoot("T175_loading", noList(LivePage.Loading))

    @Test
    fun t176OneServiceDown() = shoot("T176_one_down", live(page = LivePage.Channels(notResponding = Platform.KICK)))

    @Test
    fun tryAgainHasTheFocus() =
        shoot("try_again_focused", live(page = LivePage.Channels(notResponding = Platform.KICK))) { move(TvMove.UP) }

    @Test
    fun t176TheNextPageFailed() =
        shoot("T176_next_page_failed", live().copy(loadMoreErrors = mapOf(Platform.TWITCH to LurkError.Timeout))) {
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

    private fun shootSpotlight(
        name: String,
        state: SpotlightUiState = spotlight(),
        then: TvModel.() -> Unit = {},
    ) = shoot(name) {
        focus(TvSpot.Menu(TvPlace.SPOTLIGHT))
        press()
        showSpotlight(state)
        then()
    }

    @Test
    fun s13SpotlightOpensOnWatch() = shootSpotlight("S13_watch")

    @Test
    fun s17AlongTheRow() =
        shootSpotlight("S17_along_the_row", spotlight(picked = channel(2))) {
            move(TvMove.DOWN, TvMove.RIGHT, TvMove.RIGHT)
        }

    @Test
    fun s19OneRowDown() =
        shootSpotlight("S19_one_row_down", spotlight(picked = channel(20))) { move(TvMove.DOWN, TvMove.DOWN) }

    @Test
    fun s20Loading() = shootSpotlight("S20_loading", noSpotlight(LivePage.Loading))

    @Test
    fun s16OneServiceDown() = shootSpotlight("S16_one_down", spotlight(page = LivePage.Channels(Platform.KICK)))

    @Test
    fun s7Offline() = shootSpotlight("S7_offline", noSpotlight(LivePage.Offline))

    @Test
    fun spotlightFarAlongARow() =
        shootSpotlight("spotlight_far_along", spotlight(picked = channel(7))) {
            move(TvMove.DOWN)
            repeat(7) { move(TvMove.RIGHT) }
        }

    @Test
    fun spotlightUnderTheMenu() = shootSpotlight("spotlight_menu") { move(TvMove.LEFT) }

    @Test
    fun aRowOfSpotlightIsOnItsWay() =
        shootSpotlight(
            "spotlight_row_loading",
            spotlight(listOf(SpotlightRows[0], row("Just Chatting", emptyList()))),
        ) {
            move(TvMove.DOWN, TvMove.DOWN)
        }

    private fun bigChannel(
        name: String,
        stream: Stream,
    ) = shootSpotlight(name, spotlight(listOf(row(null, listOf(stream, channel(1))), SpotlightRows[1])))

    @Test
    fun aBigChannelWithLongNames() =
        bigChannel(
            "spotlight_long_names",
            channel(0).copy(
                displayName = "Extraordinarily_Long_Name",
                title = "A title that says all there is to say about this stream and then a little more",
                viewers = 1_500_000,
                category =
                    Category(
                        Platform.TWITCH,
                        "x",
                        "A category that goes on for as long as anyone can bear",
                        null,
                    ),
            ),
        )

    @Test
    fun aBigChannelInOtherScripts() =
        bigChannel(
            "spotlight_other_scripts",
            channel(0).copy(
                displayName = "قناة الألعاب 🎮",
                title = "ゲーム実況 🔥🔥🔥 gyjpq",
                category = Category(Platform.TWITCH, "x", "雑談", null),
            ),
        )

    @Test
    fun aBigChannelWithNothingButItsName() =
        bigChannel(
            "spotlight_bare",
            channel(0).copy(title = "", category = null, thumbnailUrl = null, avatarUrl = null, startedAt = null),
        )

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
