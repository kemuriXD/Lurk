package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [28, 35], application = Application::class)
class GifTest {
    @Test
    fun `each frame is drawn over the last`() = assertSameAsExpected("moving_keep.gif")

    @Test
    fun `a frame can be cleared away`() = assertSameAsExpected("moving_clear.gif")

    @Test
    fun `a frame can give way to what was before it`() = assertSameAsExpected("moving_back.gif")

    @Test
    fun `rows can come out of order`() = assertSameAsExpected("still.gif")

    @Test
    fun `knows how long each frame stays`() =
        assertEquals(listOf(40, 60, 40, 100, 40, 100), Gif.read(pictureFile("moving_keep.gif"))?.delays)

    @Test
    fun `is for GIF only`() {
        assertNull(Gif.read(pictureFile("moving.webp")))
        assertNull(Gif.read("GIF89a".toByteArray()))
    }
}
