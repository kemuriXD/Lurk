package io.github.kemurixd.lurk.android.tv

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
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import org.junit.Assert.assertEquals

/** The TV's screens with a made-up list, worked only by the keys of a remote. */
internal class TvScreen(
    private val compose: ComposeContentTestRule,
) {
    val asked = mutableListOf<TopLiveIntent>()
    val model = TvModel(noList(LivePage.Loading), asked::add, now = { 0 })

    fun open(state: TopLiveUiState = live()) {
        model.openingEnded()
        model.show(state)
        compose.setContent { LurkTheme { TvFrame(model, now = NOW::toEpochMilliseconds) } }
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
    fun top(index: Int): Float =
        with(compose.density) {
            compose
                .onNodeWithTag(card(index).tag, useUnmergedTree = true)
                .fetchSemanticsNode()
                .positionInRoot
                .y
                .toDp() / 1.dp
        }

    fun drawnCards(): Int =
        (0 until model.live.streams.size).count {
            compose.onAllNodesWithTag(card(it).tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
}
