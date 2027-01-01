package io.github.kemurixd.lurk.android.app

import android.app.Application
import co.touchlab.kermit.Logger
import co.touchlab.kermit.platformLogWriter
import com.jakewharton.processphoenix.ProcessPhoenix
import io.github.kemurixd.lurk.android.common.app.appModules
import io.github.kemurixd.lurk.android.common.app.layout.appLayout
import io.github.kemurixd.lurk.android.common.app.player.clearLeftoverMediaNotification
import io.github.kemurixd.lurk.android.common.ui.images.prepareToDecode
import io.github.kemurixd.lurk.core.common.ScrubbingLogWriter
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.core.qualifier.named

/** Starts the core, in the layout that fits this device. Open for the build that is measured. */
open class LurkApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // The short-lived process that restarts the app after a change of layout needs nothing of the core.
        if (ProcessPhoenix.isPhoenixProcess(this)) return
        Logger.setLogWriters(ScrubbingLogWriter(platformLogWriter()))
        clearLeftoverMediaNotification(this)
        val koin = startKoin { modules(appModules(this@LurkApplication, appLayout(this@LurkApplication))) }.koin
        val scope = koin.get<CoroutineScope>(named("appScope"))
        scope.launch { prepareToDecode() }
        scope.launch {
            val config = koin.get<RemoteConfigRepository>()
            config.load()
            config.refreshIfDue()
        }
    }
}
