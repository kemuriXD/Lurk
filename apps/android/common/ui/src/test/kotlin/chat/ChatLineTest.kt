package io.github.kemurixd.lurk.android.common.ui.chat

import android.app.Application
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.feature.chat.ChatPiece
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "w800dp-h600dp-mdpi")
class ChatLineTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val style = ChatStyle(density = 1f, gap = 0, cardStrength = 0.2f, canBeTapped = true, showNames = false)
    private val long = message(1, ChatPiece.Text("he saw that one coming a mile off, and still went the wrong way"))
    private var width by mutableStateOf(600.dp)
    private var row by mutableStateOf(long)

    private fun lines(view: View = compose.activity.window.decorView): List<RowView> =
        when (view) {
            is RowView -> listOf(view)
            is ViewGroup -> (0 until view.childCount).flatMap { lines(view.getChildAt(it)) }
            else -> emptyList()
        }

    private fun show() {
        compose.setContent {
            val lines = rememberChatLines(style)
            Column(Modifier.width(width)) { ChatLine(row, lines) }
        }
        compose.waitForIdle()
    }

    @Test
    fun `it is as high as its words need at the width there is`() {
        show()
        assertEquals(21, lines().single().height)
        width = 200.dp
        compose.waitForIdle()
        assertTrue(lines().single().height > 40)
        row = message(2, ChatPiece.Text("nope"))
        compose.waitForIdle()
        assertEquals(21, lines().single().height)
    }

    @Test
    fun `a hidden emote in it can be seen after a tap`() {
        row = message(1, emote().copy(flagged = true))
        show()
        val wide = lines().single()
        compose.runOnUiThread { wide.performClick() }
        compose.waitForIdle()
        assertEquals(false, lines().single().isHiding)
    }
}
