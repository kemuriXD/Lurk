package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.common.DeviceTime
import org.koin.core.module.Module
import org.koin.dsl.module
import kotlin.time.Clock

/**
 * Binds the [Tokenizer] and the [ChatSessionFactory]. Needs a `DispatcherProvider` and a
 * `NetworkStatus`. A `TimeSource` is only bound in tests, where the device's own clock may not exist.
 */
val chatModule: Module =
    module {
        single { Tokenizer() }
        single { ChatSessionFactory(get(), get(), Clock.System, get(), getOrNull() ?: DeviceTime) }
    }
