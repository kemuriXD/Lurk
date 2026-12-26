package io.github.kemurixd.lurk.feature.browse

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * Binds the Browse and Spotlight view models. Needs the app's `List<StreamingPlatform>`, `DispatcherProvider`,
 * `NetworkStatus`, `SettingsStore` and [RefreshStyle].
 * Under [LIVE_NOW] it binds the biggest live channels as a flow, for the player's list of other channels.
 * [CategoryStreamsViewModel] takes its platform and category ID as `parametersOf(platform, id)`.
 */
val browseModule: Module =
    module {
        single(LIVE_NOW) { liveNow(get(), get()) }
        viewModel { TopLiveViewModel(get(), get(), get(), get(), get()) }
        viewModel { SpotlightViewModel(get(), get(), get()) }
        viewModel { CategoriesViewModel(get(), get()) }
        viewModel { params -> CategoryStreamsViewModel(params.get(), params.get(), get(), get(), get()) }
    }
