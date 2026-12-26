package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.playback.ProxySettings
import kotlinx.coroutines.flow.StateFlow

/** The user's proxy choice. [NowPlaying] reads it once per resolve. */
fun interface ProxySettingsSource {
    fun settings(): StateFlow<ProxySettings>
}
