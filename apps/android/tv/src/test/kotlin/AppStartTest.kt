package io.github.kemurixd.lurk.android.tv

import android.app.Application
import android.content.Intent
import android.content.pm.FeatureInfo
import android.content.pm.PackageManager
import android.os.Looper
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.drawToBitmap
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w960dp-h540dp-land-television-xhdpi")
class AppStartTest {
    @After
    fun tearDown() = stopKoin()

    @Test
    fun startsOnAnEmptyDarkPage() {
        ActivityScenario.launch(TvActivity::class.java).use { scenario ->
            scenario.onActivity {
                shadowOf(Looper.getMainLooper()).idle()
                val page = it.window.decorView.drawToBitmap()
                assertEquals(Tokens.dark.background.toArgb(), page.getPixel(page.width / 2, page.height / 2))
            }
        }
    }

    @Test
    fun aTvShowsTheAppOnItsHomeScreen() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(app.packageName)
        val shown = app.packageManager.queryIntentActivities(home, 0).single()

        assertEquals(TvActivity::class.java.name, shown.activityInfo.name)
        assertNotEquals(0, app.applicationInfo.banner)
    }

    @Test
    fun aTvWithoutATouchscreenCanInstallIt() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val features = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_CONFIGURATIONS).reqFeatures
        val touch = features!!.single { it.name == PackageManager.FEATURE_TOUCHSCREEN }

        assertEquals(0, touch.flags and FeatureInfo.FLAG_REQUIRED)
    }
}
