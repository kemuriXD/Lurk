package io.github.kemurixd.lurk.core.model

/**
 * What can be turned on and off to stand out in chat, in the order of the settings. [platform] is null for what both
 * services have.
 */
enum class ChatHighlight(
    val platform: Platform?,
    val defaultOn: Boolean,
) {
    YOUR_NAME(null, true),
    SUBS_AND_GIFTS(null, true),
    PINNED_MESSAGES(null, true),
    POLLS_AND_PREDICTIONS(null, true),

    BITS(Platform.TWITCH, true),
    ANNOUNCEMENTS(Platform.TWITCH, true),
    RAIDS(Platform.TWITCH, true),
    HYPE_TRAINS(Platform.TWITCH, true),
    SHARED_CHAT(Platform.TWITCH, true),
    CHARITY_DONATIONS(Platform.TWITCH, true),
    WATCH_STREAKS(Platform.TWITCH, false),
    HIGHLIGHTED_MESSAGES(Platform.TWITCH, false),
    FIRST_MESSAGES(Platform.TWITCH, false),
    POWER_UPS(Platform.TWITCH, false),
    MOD_ANNIVERSARIES(Platform.TWITCH, false),

    KICKS(Platform.KICK, true),
    HOSTS(Platform.KICK, true),
    CHAT_MOVING(Platform.KICK, true),
    REWARDS(Platform.KICK, false),
    ;

    companion object {
        /** What a stream on [platform] can have: the shared ones, then its own. Null gives all. */
        fun of(platform: Platform?): List<ChatHighlight> =
            entries.filter { it.platform == null || platform == null || it.platform == platform }
    }
}
