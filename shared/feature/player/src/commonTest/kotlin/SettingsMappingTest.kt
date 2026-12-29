package io.github.kemurixd.lurk.feature.player

import io.github.kemurixd.lurk.core.storage.BufferProfileSetting
import io.github.kemurixd.lurk.core.storage.QualitySetting
import io.github.kemurixd.lurk.playback.BufferProfile
import io.github.kemurixd.lurk.playback.QualityPreference
import kotlin.test.Test
import kotlin.test.assertEquals

class SettingsMappingTest {
    @Test
    fun everyQualitySettingMapsToItsOwnPreference() {
        assertEquals(
            mapOf(
                QualitySetting.AUTO to QualityPreference.Auto,
                QualitySetting.P1080 to QualityPreference.MaxHeight(1080),
                QualitySetting.P720 to QualityPreference.MaxHeight(720),
                QualitySetting.P480 to QualityPreference.MaxHeight(480),
                QualitySetting.P360 to QualityPreference.MaxHeight(360),
                QualitySetting.AUDIO_ONLY to QualityPreference.AudioOnly,
            ),
            QualitySetting.entries.associateWith { it.toQualityPreference() },
        )
    }

    @Test
    fun everyBufferProfileSettingMapsToItsOwnProfile() {
        assertEquals(
            mapOf(
                BufferProfileSetting.STABLE to BufferProfile.STABLE,
                BufferProfileSetting.BALANCED to BufferProfile.BALANCED,
                BufferProfileSetting.LOW_LATENCY to BufferProfile.LOW_LATENCY,
            ),
            BufferProfileSetting.entries.associateWith { it.toBufferProfile() },
        )
        assertEquals(
            BufferProfile.entries.size,
            BufferProfileSetting.entries
                .map { it.toBufferProfile() }
                .toSet()
                .size,
        )
    }
}
