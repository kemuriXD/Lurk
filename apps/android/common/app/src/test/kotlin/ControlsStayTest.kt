package io.github.kemurixd.lurk.android.common.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Application
import android.view.accessibility.AccessibilityManager
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.android.common.app.layout.AppLayout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** Whoever swipes from button to button, or needs longer to press one, gets the time the system asks for. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28, 35], application = Application::class)
class ControlsStayTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val system = shadowOf(context.getSystemService(AccessibilityManager::class.java))

    private fun assertStay(
        phone: Int,
        tv: Int,
    ) {
        assertEquals(phone.seconds, controlsStay(context, AppLayout.PHONE))
        assertEquals(tv.seconds, controlsStay(context, AppLayout.TV))
    }

    @Test
    fun theyStayLongerOnTv() = assertStay(phone = 3, tv = 5)

    @Test
    @Config(sdk = [35])
    fun theyStayAsLongAsTheSystemAsksFor() {
        system.setInteractiveUiTimeout(10_000)
        assertStay(phone = 10, tv = 10)
    }

    @Test
    @Config(sdk = [35])
    fun theyNeverStayShorterThanUsual() {
        system.setInteractiveUiTimeout(4_000)
        assertStay(phone = 4, tv = 5)
    }

    /** Before Android 10 the system has no answer of its own. */
    @Test
    @Config(sdk = [28])
    fun onAnOldSystemTheyStayLongerForAScreenReader() {
        val reader = AccessibilityServiceInfo().apply { feedbackType = AccessibilityServiceInfo.FEEDBACK_SPOKEN }
        system.setEnabledAccessibilityServiceList(listOf(reader))
        assertStay(phone = 10, tv = 10)
    }
}
