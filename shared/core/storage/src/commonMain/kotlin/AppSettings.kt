package io.github.kemurixd.lurk.core.storage

import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.HiddenPerson
import kotlinx.serialization.Serializable

/**
 * User settings. Crash reports stay off until the user opts in. Every field has a default, so JSON stored by an older
 * build still loads.
 */
@Serializable
data class AppSettings(
    val crashReportsOptIn: Boolean = false,
    val onboardingComplete: Boolean = false,
    val followingFilter: PlatformFilterSetting = PlatformFilterSetting.ALL,
    val followingSort: FollowingSortSetting = FollowingSortSetting.VIEWERS,
    val followingOfflineCollapsed: Boolean = false,
    val qualityWifi: QualitySetting = QualitySetting.AUTO,
    val qualityMobile: QualitySetting = QualitySetting.P480,
    val lowLatency: Boolean = true,
    val catchUpCap: Float = 1.05f,
    val defaultSpeed: Float = 1f,
    val bufferProfile: BufferProfileSetting = BufferProfileSetting.BALANCED,
    val browseFilter: PlatformFilterSetting = PlatformFilterSetting.ALL,
    val chat: ChatSettings = ChatSettings(),
    /** The newest notices and lines of chat that somebody sent away, by ID. */
    val dismissed: List<String> = emptyList(),
    val hiddenPeople: List<HiddenPerson> = emptyList(),
)

/** The stored platform chip. Mirrors the feature layer's `PlatformFilter`, which core can't see. */
@Serializable
enum class PlatformFilterSetting {
    ALL,
    TWITCH,
    KICK,
}

/** The stored Following sort. Mirrors the feature layer's `FollowingSort`, which core can't see. */
@Serializable
enum class FollowingSortSetting {
    VIEWERS,
    RECENT,
    NAME,
}

/** The stored quality choice. Mirrors the playback layer's quality preference, which core can't see. */
@Serializable
enum class QualitySetting {
    AUTO,
    P1080,
    P720,
    P480,
    P360,
    AUDIO_ONLY,
}

/** The stored buffer profile. Mirrors the playback layer's `BufferProfile`, which core can't see. */
@Serializable
enum class BufferProfileSetting {
    STABLE,
    BALANCED,
    LOW_LATENCY,
}
