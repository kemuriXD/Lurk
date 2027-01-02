package io.github.kemurixd.lurk.android.common.ui.chat

import android.app.Application
import android.graphics.Canvas
import android.os.Build
import android.os.Looper
import android.view.View
import android.view.ViewParent
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.view.isVisible
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ChatPictures
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureClock
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.PictureLimits
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.ScreenTicks
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.SheetLimits
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.pictureFile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * What a step of the moving pictures costs. Before Android 10 the layers of Compose are views, and to record one again
 * asks for a second picture of the screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class, qualifiers = "w800dp-h600dp-mdpi")
class MovingRowsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private class Ticks : ScreenTicks {
        var time = 0L
        var due: (() -> Unit)? = null

        override fun now() = time

        override fun after(
            millis: Long,
            tick: () -> Unit,
        ) {
            due = tick
        }

        override fun cancel() {
            due = null
        }
    }

    private val style = ChatStyle(density = 1f, gap = 0, cardStrength = 0.2f)
    private val ticks = Ticks()
    private lateinit var list: ChatListView
    private lateinit var page: Page

    /** Counts how often the page around chat is asked to be drawn again. */
    private class Page(
        activity: ComponentActivity,
    ) : FrameLayout(activity) {
        var asked = 0

        override fun onDescendantInvalidated(
            child: View,
            target: View,
        ) {
            asked++
            super.onDescendantInvalidated(child, target)
        }
    }

    /** Android 9 keeps Compose from what its layers are made of later. Here it has to be told. */
    private fun layersAreViews(areThey: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return
        Class
            .forName("androidx.compose.ui.graphics.layer.GraphicsLayerV23")
            .getDeclaredField("testFailCreateRenderNode")
            .apply { isAccessible = true }
            .setBoolean(null, areThey)
    }

    @Before
    fun asOnAndroid9() = layersAreViews(true)

    @After
    fun asBefore() = layersAreViews(false)

    private fun draw() =
        compose.runOnUiThread {
            View::class.java
                .getDeclaredMethod("updateDisplayListIfDirty")
                .apply { isAccessible = true }
                .invoke(page)
        }

    private fun show(lines: Int = 3) {
        val pictures =
            ChatPictures(
                files = { pictureFile("moving.webp") },
                limits = PictureLimits(1_000_000, SheetLimits(500_000, leastMillis = 20, onHardware = false)),
                decoding = Dispatchers.Unconfined,
                scope = CoroutineScope(Dispatchers.Unconfined),
            )
        compose.runOnUiThread {
            page = Page(compose.activity)
            page.addView(
                ComposeView(compose.activity).apply {
                    setContent {
                        AndroidView(
                            factory = {
                                ChatListView(it, pictures, PictureClock(ticks, 40), Dispatchers.Unconfined)
                                    .also { made -> list = made.apply { showsWholeLinesOnly = true } }
                            },
                            Modifier.fillMaxSize(),
                            update = { it.show((1..lines).map { id -> message(id, emote()) }, style) },
                        )
                    }
                },
            )
            compose.activity.setContentView(page)
        }
        repeat(3) {
            compose.waitForIdle()
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            draw()
        }
        page.asked = 0
    }

    private fun step() {
        ticks.time += 200
        compose.runOnUiThread { checkNotNull(ticks.due).invoke() }
    }

    private val isWindowAsked: Boolean
        get() {
            val window: ViewParent = page.rootView.parent
            return window.javaClass
                .getDeclaredField("mTraversalScheduled")
                .apply { isAccessible = true }
                .getBoolean(window)
        }

    private fun steps() {
        repeat(5) {
            step()
            assertTrue(isWindowAsked)
            draw()
            val seen = (0 until list.childCount).map { list.getChildAt(it) as RowView }.filter { it.isVisible }
            assertTrue(seen.all { it.isRecorded })
            assertTrue(seen.none { it.isDirty })
        }
    }

    @Test
    @Config(sdk = [28])
    fun `a step of the pictures asks the window alone`() {
        show()
        steps()
        assertEquals(0, page.asked)
    }

    @Test
    @Config(sdk = [28])
    fun `a line that is left out at the top doesn't change that`() {
        show(lines = 200)
        assertTrue((0 until list.childCount).any { list.getChildAt(it).visibility == View.INVISIBLE })
        page.asked = 0
        steps()
        assertEquals(0, page.asked)
    }

    @Test
    @Config(sdk = [28])
    fun `where layers are views, telling those around it costs a second picture`() {
        show()
        list.standIn = null
        steps()
        assertEquals(10, page.asked)
    }

    @Test
    @Config(sdk = [28])
    fun `where layers aren't views, it costs one`() {
        layersAreViews(false)
        show()
        list.standIn = null
        steps()
        assertEquals(5, page.asked)
    }

    @Test
    @Config(sdk = [35])
    fun `later systems are left as they are`() {
        show()
        assertNull(list.standIn)
        steps()
        assertEquals(5, page.asked)
    }

    @Test
    @Config(sdk = [28])
    fun `a line that can't be drawn by itself is drawn the usual way`() {
        val unlike =
            listOf(
                Canvas(createBitmap(800, 600)),
                object : Canvas() {
                    override fun isHardwareAccelerated() = true

                    @Deprecated("Android 9 asks it")
                    override fun quickReject(
                        left: Float,
                        top: Float,
                        right: Float,
                        bottom: Float,
                        type: EdgeType,
                    ) = true
                },
            )
        show()
        unlike.forEach { canvas ->
            list.standIn = canvas
            page.asked = 0
            steps()
            assertTrue(page.asked >= 5)
        }
    }
}
