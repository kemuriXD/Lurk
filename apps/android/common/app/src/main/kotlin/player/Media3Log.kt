package io.github.kemurixd.lurk.android.common.app.player

import androidx.media3.common.util.Log
import androidx.media3.common.util.UnstableApi

/** Media3 writes whole addresses into the system log when a load fails, and those of playlists are signed. */
@androidx.annotation.OptIn(UnstableApi::class)
internal fun silenceMedia3() = Log.setLogLevel(Log.LOG_LEVEL_OFF)
