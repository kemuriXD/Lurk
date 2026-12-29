package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Looper
import android.os.Process
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** The app's own controller against the real service. */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ControllerLinkTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private lateinit var service: ServiceController<PlaybackService>

    @Before
    fun setUp() {
        startKoin {
            modules(
                module {
                    single { CurrentSession() }
                    single { PlayerStatsPublisher() }
                },
            )
        }
        service = Robolectric.buildService(PlaybackService::class.java).create()
        val name = ComponentName(app, PlaybackService::class.java)
        val bind = Intent(MediaSessionService.SERVICE_INTERFACE).setComponent(name)
        shadowOf(app).setComponentNameAndServiceForBindServiceForIntent(bind, name, service.get().onBind(bind))
    }

    @After
    fun tearDown() {
        scope.cancel()
        service.destroy()
        stopKoin()
    }

    @Test
    fun oneControllerPerPlayer() {
        val link = MediaControllerLink(app)

        repeat(10) { open ->
            val connecting = scope.launch { link.connect() }
            // Every other open is replaced by the next one, some before the connection is there and some just as it is.
            if (open % 2 == 0) {
                if (open % 4 == 0) idle()
                connecting.cancel()
            }
            idle()
        }

        assertEquals(1, ownControllers().size)
    }

    @Test
    fun aCallerCancelledAsTheConnectionArrivesDoesNotLoseIt() {
        val link = MediaControllerLink(app)
        lateinit var first: Job
        // Resumed with the connection, and cancelled before it runs on.
        first = scope.launch(Dispatchers.Main) { link.connect() }
        while (ownControllers().isEmpty()) shadowOf(Looper.getMainLooper()).runOneTask()
        first.cancel()
        idle()

        scope.launch { link.connect() }
        idle()

        assertEquals(1, ownControllers().size)
    }

    private fun ownControllers(): List<MediaSession.ControllerInfo> {
        val info =
            MediaSession.ControllerInfo.createTestOnlyControllerInfo(
                app.packageName,
                0,
                Process.myUid(),
                0,
                0,
                true,
                android.os.Bundle.EMPTY,
                false,
            )
        val session = assertNotNull(service.get().onGetSession(info))
        return session.connectedControllers.filter {
            it.uid == Process.myUid() && !session.isMediaNotificationController(it)
        }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
