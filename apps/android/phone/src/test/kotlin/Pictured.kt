package io.github.kemurixd.lurk.android.phone

import android.app.ActivityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.Density
import coil3.ColorImage
import coil3.annotation.ExperimentalCoilApi
import coil3.compose.AsyncImagePreviewHandler
import coil3.compose.LocalAsyncImagePreviewHandler
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.ThresholdValidator
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.kemurixd.lurk.android.common.ui.theme.LurkTheme
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Stand-ins for previews, so that the pictures show no one. */
private val Pictures =
    listOf(0xFF2E4A62, 0xFF5B3A5E, 0xFF35584A, 0xFF6B4A34, 0xFF3F4270, 0xFF5E3440)

private val options =
    RoborazziOptions(
        compareOptions =
            RoborazziOptions.CompareOptions(
                imageComparator = SimpleImageComparator(maxDistance = 0.01f),
                resultValidator = ThresholdValidator(0.001f),
            ),
    )

/** Compares the screen with its committed picture. A pixel may be off by a hair, and one in a thousand may differ. */
@OptIn(ExperimentalRoborazziApi::class)
internal fun capturePicture(name: String) =
    captureScreenRoboImage("src/test/snapshots/$name.png", roborazziOptions = options)

/** The app's look with plain colours in place of every picture from a service. */
@OptIn(ExperimentalCoilApi::class)
@Composable
internal fun Pictured(
    light: Boolean = false,
    fontScale: Float = 1f,
    content: @Composable () -> Unit,
) {
    val previews =
        AsyncImagePreviewHandler { request ->
            val index =
                request.data
                    .toString()
                    .substringAfterLast('/')
                    .substringBefore('.')
                    .toInt()
            ColorImage(Color(Pictures[index % Pictures.size]).toArgb(), width = 320, height = 180)
        }
    CompositionLocalProvider(
        LocalInspectionMode provides true,
        LocalAsyncImagePreviewHandler provides previews,
        LocalDensity provides Density(LocalDensity.current.density, fontScale),
    ) {
        LurkTheme(light, content)
    }
}

/** Robolectric reports no memory at all, and the opening would stand still as on a slow device. */
internal fun aUsualDevice() {
    val activities = RuntimeEnvironment.getApplication().getSystemService(ActivityManager::class.java)
    shadowOf(activities).setMemoryInfo(ActivityManager.MemoryInfo().apply { totalMem = 4L * 1024 * 1024 * 1024 })
}

/** Every one of these is a whole number of the test clock's frames. */
private val MOMENTS = listOf(112, 304, 496, 656, 864, 960, 1_152, 1_296)

/** The opening waits for two frames, so that it starts once the screen is there. */
private const val FRAMES_BEFORE = 3

/** Compares the opening with its pictures, from its first moment on. */
internal fun ComposeTestRule.captureOpening(name: String) {
    repeat(FRAMES_BEFORE) { mainClock.advanceTimeByFrame() }
    var now = 0
    MOMENTS.forEach { moment ->
        mainClock.advanceTimeBy((moment - now).toLong())
        now = moment
        capturePicture("${name}_%04d".format(moment))
    }
}
