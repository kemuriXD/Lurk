package io.github.kemurixd.lurk.android.phone

import android.os.Looper
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class AppStartTest {
    @After
    fun tearDown() = stopKoin()

    @Test
    fun startsOnAnEmptyDarkPage() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity {
                shadowOf(Looper.getMainLooper()).idle()
                val page = it.window.decorView.drawToBitmap()
                assertEquals(Tokens.dark.background.toArgb(), page.getPixel(page.width / 2, page.height / 2))
            }
        }
    }
}
