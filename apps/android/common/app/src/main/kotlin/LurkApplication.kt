package io.github.kemurixd.lurk.android.common.app

import android.app.Application
import co.touchlab.kermit.Logger
import co.touchlab.kermit.platformLogWriter
import io.github.kemurixd.lurk.android.common.app.player.clearLeftoverMediaNotification
import io.github.kemurixd.lurk.core.common.ScrubbingLogWriter
import io.github.kemurixd.lurk.core.config.RemoteConfigRepository
import io.github.kemurixd.lurk.feature.browse.RefreshStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.core.qualifier.named

/** Starts the core for an app. [refresh] is the one thing the phone and the TV start it with differently. */
abstract class LurkApplication(
    private val refresh: RefreshStyle,
) : Application() {
    override fun onCreate() {
        super.onCreate()
        Logger.setLogWriters(ScrubbingLogWriter(platformLogWriter()))
        clearLeftoverMediaNotification(this)
        val koin = startKoin { modules(appModules(this@LurkApplication, refresh)) }.koin
        koin.get<CoroutineScope>(named("appScope")).launch {
            val config = koin.get<RemoteConfigRepository>()
            config.load()
            config.refreshIfDue()
        }
    }
}
