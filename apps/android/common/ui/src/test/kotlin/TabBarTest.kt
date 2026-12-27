package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.feature.common.Feature
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class TabBarTest {
    @get:Rule
    val compose = createComposeRule()

    private val chosen = mutableListOf<Int>()

    private fun show() {
        compose.setContent {
            LurkTheme {
                TabBar(
                    tabs =
                        listOf(
                            TabItem("Following", R.drawable.ic_heart),
                            TabItem("Browse", R.drawable.ic_grid),
                            TabItem("Search", R.drawable.ic_search, Feature.SEARCH),
                        ),
                    selected = 1,
                    onSelect = { chosen += it },
                    modifier = Modifier.width(372.dp).testTag("bar"),
                )
            }
        }
    }

    @Test
    fun itSaysWhereYouAre() {
        show()

        compose.onNodeWithText("Browse").assertIsSelected()
        compose.onNodeWithText("Following").assertIsNotSelected()
        compose.onNodeWithTag("bar").assertHeightIsEqualTo(68.dp)
        compose.onNodeWithText("Following").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun aPressOnAnotherTabChoosesIt() {
        show()

        compose.onNodeWithText("Following").performClick()

        assertEquals(listOf(0), chosen)
    }

    @Test
    fun aTabWhosePageComesLaterCannotBeChosen() {
        show()

        compose.onNodeWithText("Search").performClick()

        compose.onNodeWithText("Search").assertIsNotEnabled()
        assertEquals(emptyList<Int>(), chosen)
    }
}
