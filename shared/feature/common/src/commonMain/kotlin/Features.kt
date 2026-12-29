package io.github.kemurixd.lurk.feature.common

/** Controls that are drawn before the page behind them exists. */
enum class Feature { SIGN_IN, FOLLOW, CHAT, PLAYER_MENU, MINI, PIP, CATEGORIES, SEARCH, CHANNEL_PAGE, SETTINGS }

/** Which of those controls work. The others are dimmed and can't be pressed. */
object Features {
    fun ready(feature: Feature): Boolean =
        when (feature) {
            Feature.SIGN_IN,
            Feature.FOLLOW,
            Feature.CHAT,
            Feature.PLAYER_MENU,
            Feature.MINI,
            Feature.PIP,
            Feature.CATEGORIES,
            Feature.SEARCH,
            Feature.CHANNEL_PAGE,
            Feature.SETTINGS,
            -> false
        }
}
