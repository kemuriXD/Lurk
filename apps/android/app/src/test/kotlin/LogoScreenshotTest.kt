package io.github.kemurixd.lurk.android.app

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withClip
import androidx.test.core.app.ApplicationProvider
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The logo where the system shows it: the launcher and a TV's home screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class LogoScreenshotTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val icon = app.applicationInfo.loadIcon(app.packageManager) as AdaptiveIconDrawable

    @OptIn(ExperimentalRoborazziApi::class)
    private fun Bitmap.compareWith(name: String) =
        captureRoboImage(
            "src/test/snapshots/$name.png",
            roborazziOptions =
                RoborazziOptions(
                    compareOptions =
                        RoborazziOptions.CompareOptions(
                            imageComparator = SimpleImageComparator(maxDistance = 0.01f),
                            resultValidator = ThresholdValidator(0.001f),
                        ),
                ),
        )

    /** Draws the layers the way a launcher with round icons does: the middle 72 of their 108 can be seen. */
    private fun round(vararg layers: Drawable): Bitmap {
        val picture = createBitmap(SEEN, SEEN)
        val circle = Path().apply { addCircle(SEEN / 2f, SEEN / 2f, SEEN / 2f, Path.Direction.CW) }
        Canvas(picture).withClip(circle) {
            layers.forEach {
                it.setBounds(-EDGE, -EDGE, SEEN + EDGE, SEEN + EDGE)
                it.draw(this)
            }
        }
        return picture
    }

    @Test
    fun theIconInARoundLauncher() = round(icon.background, icon.foreground).compareWith("icon_round")

    @Test
    fun theIconInTheColoursOfTheWallpaper() {
        val background = icon.background.mutate().apply { setTint(Color.parseColor("#D3E4F5")) }
        val logo = icon.monochrome!!.mutate().apply { setTint(Color.parseColor("#1C3A57")) }
        round(background, logo).compareWith("icon_themed")
    }

    @Test
    fun theBannerOnATvsHomeScreen() {
        val picture = createBitmap(BANNER_WIDTH, BANNER_HEIGHT)
        app.applicationInfo.loadBanner(app.packageManager)!!.apply {
            setBounds(0, 0, picture.width, picture.height)
            draw(Canvas(picture))
        }
        picture.compareWith("tv_banner")
    }

    private companion object {
        const val SEEN = 432
        const val EDGE = SEEN / 4
        const val BANNER_WIDTH = 640
        const val BANNER_HEIGHT = 360
    }
}
