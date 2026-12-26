package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.storage.BufferProfileSetting
import io.github.kemurixd.lurk.core.storage.QualitySetting
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.QualityPreference

/** The stored quality default as the playback layer's preference. */
fun QualitySetting.toQualityPreference(): QualityPreference =
    when (this) {
        QualitySetting.AUTO -> QualityPreference.Auto
        QualitySetting.P1080 -> QualityPreference.MaxHeight(height = 1080)
        QualitySetting.P720 -> QualityPreference.MaxHeight(height = 720)
        QualitySetting.P480 -> QualityPreference.MaxHeight(height = 480)
        QualitySetting.P360 -> QualityPreference.MaxHeight(height = 360)
        QualitySetting.AUDIO_ONLY -> QualityPreference.AudioOnly
    }

/** The stored buffer profile as the playback layer's. */
fun BufferProfileSetting.toBufferProfile(): BufferProfile =
    when (this) {
        BufferProfileSetting.STABLE -> BufferProfile.STABLE
        BufferProfileSetting.BALANCED -> BufferProfile.BALANCED
        BufferProfileSetting.LOW_LATENCY -> BufferProfile.LOW_LATENCY
    }
