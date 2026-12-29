package io.github.kemurixd.lurk.core.common

import android.os.SystemClock

internal actual fun deviceNanos(): Long = SystemClock.elapsedRealtimeNanos()
