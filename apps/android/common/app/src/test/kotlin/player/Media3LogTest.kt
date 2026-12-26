package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.io.IOException
import kotlin.test.assertTrue

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class Media3LogTest {
    @After
    fun reset() = Log.setLogLevel(Log.LOG_LEVEL_ALL)

    @Test
    fun anEngineSilencesThePlayersOwnLog() {
        Log.setLogLevel(Log.LOG_LEVEL_ALL)
        Media3PlayerEngine(
            ApplicationProvider.getApplicationContext<Application>(),
            CurrentSession(),
            PlayerStatsPublisher(),
        )
        ShadowLog.clear()

        Log.e("Player", "https://edge.example.net/a.m3u8?token=t", IOException("edge.example.net"))

        assertTrue(ShadowLog.getLogs().none { it.tag == "Player" })
    }
}
