package io.github.kemurixd.lurk.android.tv

import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.SpotlightIntent
import io.github.kemurixd.lurk.feature.browse.SpotlightUiState
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import org.junit.Assert.assertEquals

/** The TV's screens with a made-up list, worked only by the keys of a remote. */
internal class TvScreen(
    private val compose: ComposeContentTestRule,
) {
    val asked = mutableListOf<TopLiveIntent>()
    val askedOfSpotlight = mutableListOf<SpotlightIntent>()
    val model =
        TvModel(noList(LivePage.Loading), asked::add, noSpotlight(askedOfSpotlight::add), now = { 0 })

    fun open(
        state: TopLiveUiState = live(),
        look: @Composable (@Composable () -> Unit) -> Unit = { LurkTheme(content = it) },
    ) {
        model.openingEnded()
        model.show(state)
        compose.setContent {
            look { TvFrame(model, now = NOW::toEpochMilliseconds, keyTime = compose.mainClock::currentTime) }
        }
    }

    /** Spotlight with the focus where it opens. */
    fun openSpotlight(
        state: SpotlightUiState = spotlight(),
        look: @Composable (@Composable () -> Unit) -> Unit = { LurkTheme(content = it) },
    ) {
        model.showSpotlight(state)
        model.focus(TvSpot.Menu(TvPlace.SPOTLIGHT))
        model.press()
        open(look = look)
        askedOfSpotlight.clear()
    }

    fun showSpotlight(state: SpotlightUiState) {
        compose.runOnIdle { model.showSpotlight(state) }
    }

    fun show(state: TopLiveUiState) {
        compose.runOnIdle { model.show(state) }
    }

    fun press(
        key: Key,
        times: Int = 1,
    ) = compose.onRoot().performKeyInput { repeat(times) { pressKey(key) } }

    /** What the system reports as focused, for a screen reader and everyone else. */
    fun focused(): String =
        compose
            .onNode(isFocused(), useUnmergedTree = true)
            .fetchSemanticsNode()
            .config
            .getOrNull(SemanticsProperties.TestTag)
            .orEmpty()

    fun assertFocused(spot: TvSpot) = assertEquals(spot.tag, focused())

    /** Where the top of a card's picture is on the screen. */
    fun top(index: Int): Float = top(card(index))

    fun top(spot: TvSpot): Float = with(compose.density) { place(spot).y.toDp() / 1.dp }

    fun left(spot: TvSpot): Float = with(compose.density) { place(spot).x.toDp() / 1.dp }

    fun width(spot: TvSpot): Float =
        compose
            .onNodeWithTag(spot.tag, useUnmergedTree = true)
            .fetchSemanticsNode()
            .boundsInRoot.width

    private fun place(spot: TvSpot): Offset =
        compose.onNodeWithTag(spot.tag, useUnmergedTree = true).fetchSemanticsNode().positionInRoot

    fun drawnCards(): Int = (0 until model.live.streams.size).count { built(card(it)) != null }

    /** Which node of the screen stands for this, or null without one. One that is built anew gets another number. */
    fun built(spot: TvSpot): Int? =
        compose
            .onAllNodesWithTag(spot.tag, useUnmergedTree = true)
            .fetchSemanticsNodes()
            .firstOrNull()
            ?.id
}
