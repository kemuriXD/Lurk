package io.github.kemurixd.lurk.android.phone.browse

import android.app.Application
import android.view.View
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import io.github.kemurixd.lurk.android.phone.PhoneFrame
import io.github.kemurixd.lurk.android.phone.channel
import io.github.kemurixd.lurk.android.phone.live
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Walks through the list like a screen reader: from one node to the one before it, scrolling where the list ends. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class ReadingAloudTest {
    @get:Rule
    val compose = createComposeRule()

    /** The order is only worked out while something reads the screen aloud. */
    private fun show() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(context.getSystemService(AccessibilityManager::class.java)).setEnabled(true)
        var isOn by mutableStateOf(false)
        compose.setContent { if (isOn) LurkTheme { PhoneFrame(live(), onIntent = {}, onOpenStream = {}) } }
        root().forceAccessibilityForTesting(true)
        isOn = true
        compose.waitForIdle()
    }

    private fun root() = compose.onRoot().fetchSemanticsNode().root as ViewRootForTest

    private fun row(index: Int) = hasContentDescription("${channel(index).displayName},", substring = true)

    private fun list() = compose.onNode(hasScrollToNodeAction()).fetchSemanticsNode()

    private fun rowId(index: Int) = compose.onNode(row(index)).fetchSemanticsNode().id

    private fun view(): View = root().view

    /** What is read before the node with this [id]. */
    private fun before(id: Int): Int? = everything(root()).firstOrNull { nextOf(it) == id }

    private fun everything(root: RootForTest): List<Int> {
        fun below(node: SemanticsNode): List<Int> = listOf(node.id) + node.children.flatMap(::below)
        return below(root.semanticsOwner.rootSemanticsNode)
    }

    private fun nextOf(id: Int): Int? {
        val provider = view().accessibilityNodeProvider
        val info = provider.createAccessibilityNodeInfo(id) ?: return null
        provider.addExtraDataToAccessibilityNodeInfo(id, info, NEXT, null)
        return info.extras.getInt(NEXT, NONE).takeIf { it != NONE }
    }

    private fun isInList(id: Int): Boolean {
        fun isBelow(node: SemanticsNode): Boolean = node.id == id || node.children.any(::isBelow)
        return isBelow(list())
    }

    private fun scrollBack() {
        view().accessibilityNodeProvider.performAction(list().id, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD, null)
        compose.waitForIdle()
    }

    @Test
    fun theRowAboveCanBeReachedGoingBack() {
        show()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(row(10))
        compose.onNode(row(12)).assertIsDisplayed()

        var at = rowId(12)
        (11 downTo 0).forEach { above ->
            var next = before(at)
            if (next == null || !isInList(next)) {
                // The end of what the list shows. Here a screen reader scrolls it, and only here.
                scrollBack()
                next = rowId(above)
            }
            assertEquals("above row ${above + 1}", rowId(above), next)
            at = rowId(above)
        }
    }

    @Test
    fun thePageNameAndTheTabsComeBeforeTheList() {
        show()
        val order = generateSequence(before(rowId(0))) { before(it) }.toList()
        val named =
            listOf(hasText("Live channels"), hasContentDescription("Account"), isHeading() and hasText("Browse"))
        val places = named.map { order.indexOf(compose.onNode(it).fetchSemanticsNode().id) }
        assertTrue("$places", places.first() >= 0)
        assertEquals("tab, account, page name, going back", places.sorted(), places)
    }

    private companion object {
        const val NEXT = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1
    }
}
