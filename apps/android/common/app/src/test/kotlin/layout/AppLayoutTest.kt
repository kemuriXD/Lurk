package io.github.kemurixd.lurk.android.common.app.layout

import android.app.Application
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class AppLayoutTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val choice = LayoutChoice(context)

    private fun reportTelevision() {
        shadowOf(context.getSystemService(UiModeManager::class.java))
            .setCurrentModeType(Configuration.UI_MODE_TYPE_TELEVISION)
    }

    private fun report(feature: String) = shadowOf(context.packageManager).setSystemFeature(feature, true)

    @Test
    fun aDeviceThatReportsNothingOfATvGetsThePhoneLayout() {
        assertEquals(AppLayout.PHONE, appLayout(context))
    }

    @Test
    fun televisionModeGetsTheTvLayout() {
        reportTelevision()

        assertEquals(AppLayout.TV, appLayout(context))
    }

    @Test
    fun theLeanbackFeatureGetsTheTvLayout() {
        report(PackageManager.FEATURE_LEANBACK)

        assertEquals(AppLayout.TV, appLayout(context))
    }

    @Test
    fun theFireTvFeatureGetsTheTvLayout() {
        report("amazon.hardware.fire_tv")

        assertEquals(AppLayout.TV, appLayout(context))
    }

    @Test
    fun aSavedTvChoiceWinsOnABoxThatReportsAsATablet() {
        assertTrue(choice.save(AppLayout.TV))

        assertEquals(AppLayout.TV, appLayout(context))
    }

    @Test
    fun aSavedPhoneChoiceWinsOnATv() {
        reportTelevision()
        report(PackageManager.FEATURE_LEANBACK)

        assertTrue(choice.save(AppLayout.PHONE))

        assertEquals(AppLayout.PHONE, appLayout(context))
    }

    @Test
    fun aClearedChoiceLeavesItToTheDevice() {
        report(PackageManager.FEATURE_LEANBACK)
        choice.save(AppLayout.PHONE)

        assertTrue(choice.save(null))

        assertNull(choice.saved)
        assertEquals(AppLayout.TV, appLayout(context))
    }

    @Test
    fun aChoiceIsOnDiskOnceItIsSaved() {
        choice.save(AppLayout.TV)

        // The app is ended right after a change, so a write that is still waiting would be lost.
        val files = File(context.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
        assertTrue(files.any { "TV" in it.readText() }, "nothing on disk: ${files.map { it.name }}")
    }

    @Test
    fun aChoiceThisVersionDoesNotKnowCountsAsNone() {
        context
            .getSharedPreferences("layout", Context.MODE_PRIVATE)
            .edit()
            .putString("choice", "WATCH")
            .commit()

        assertNull(choice.saved)
        assertEquals(AppLayout.PHONE, appLayout(context))
    }

    @Test
    fun listsRefreshTheWayTheLayoutNeeds() {
        assertEquals(RefreshStyle.NEW_ORDER, AppLayout.PHONE.refresh)
        assertEquals(RefreshStyle.SAME_PLACES, AppLayout.TV.refresh)
    }
}
