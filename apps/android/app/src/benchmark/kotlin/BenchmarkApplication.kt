package io.github.kemurixd.lurk.android.app

import io.github.kemurixd.lurk.android.common.app.ChatSource
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.OwnPictures
import org.koin.core.context.GlobalContext
import org.koin.dsl.module

/** The app, where adb can put a made-up busy chat in the place of the real one. */
class BenchmarkApplication : LurkApplication() {
    override fun onCreate() {
        super.onCreate()
        val koin = GlobalContext.getOrNull() ?: return
        OwnPictures.source = { url ->
            url.takeIf { it.startsWith(BUSY_PICTURES) }?.let {
                val name = it.removePrefix(BUSY_PICTURES).substringBefore('?')
                assets.open("busy/$name").use { file -> file.readBytes() }
            }
        }
        val real = koin.get<ChatSource>()
        koin.loadModules(listOf(module { single<ChatSource> { BusyChatSource(real) } }))
    }
}
