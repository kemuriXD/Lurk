package io.github.kemurixd.lurk.android.common.ui

import android.app.Application
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.feature.common.Feature
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LaterTest {
    @get:Rule
    val compose = createComposeRule()

    private var pressed = 0

    @Test
    fun aControlWhosePageComesLaterCannotBePressedAndSaysSo() {
        compose.setContent {
            Box(Modifier.later(Feature.SEARCH)) {
                Box(Modifier.testTag("search").size(48.dp).clickable(enabled = false) { pressed++ })
            }
        }

        compose.onNodeWithTag("search").performClick()

        assertEquals(0, pressed)
        compose.onNodeWithTag("search").assertIsNotEnabled()
    }

    @Test
    fun aPressNeverReachesWhatIsInside() {
        compose.setContent {
            Box(Modifier.later(Feature.SEARCH)) {
                Box(Modifier.testTag("inner").size(48.dp).clickable { pressed++ })
            }
        }

        compose.onNodeWithTag("inner").performClick()

        assertEquals(0, pressed)
    }

    @Test
    fun itIsReadOutAsNotAvailableYet() {
        compose.setContent { Box(Modifier.testTag("later").size(48.dp).later(Feature.SEARCH)) }

        compose.onNodeWithTag("later").assert(
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "not available yet"),
        )
    }
}
