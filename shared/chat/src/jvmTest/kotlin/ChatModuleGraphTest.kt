package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.time.Clock

/** Koin checks a module by reflection, which only the JVM offers. */
@OptIn(KoinExperimentalAPI::class)
class ChatModuleGraphTest {
    @Test
    fun chatModuleIsCompleteGivenCommonBindings() {
        chatModule.verify(extraTypes = listOf(DispatcherProvider::class, Clock::class))
    }
}
