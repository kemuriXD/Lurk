package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.core.model.Badge
import io.github.kemurixd.lurk.core.model.ChatUser
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.Paint
import io.github.kemurixd.lurk.core.model.Platform

private const val BADGE_SIZE = 18

/** Twitch's badges are asked for at four times their size. */
private const val BADGE_SCALE = 4

private const val SUBSCRIBER = "subscriber"

internal fun authorOf(
    user: ChatUser,
    platform: Platform,
    pictures: ChannelPictures,
    paint: Paint?,
    sevenTvBadge: Badge?,
): ChatAuthor {
    val badges =
        user.badges.map { badge ->
            val known = pictures.badges[badge.setId + "/" + badge.version] ?: reached(badge, platform, pictures)
            badge(badge.setId, known?.title ?: badge.title, known?.imageUrl ?: badge.imageUrl)
        }
    return ChatAuthor(
        id = user.id,
        login = user.login,
        name = user.displayName,
        color = NameColors.of(user.color, user.login),
        badges = badges + listOfNotNull(sevenTvBadge?.let { badge(it.setId, it.title, it.imageUrl) }),
        paint = paint,
        channelLogin = user.channelLogin ?: user.login,
    )
}

/** Kick says how many months someone has subscribed, and has a picture only for some of them: the last one passed. */
private fun reached(
    badge: Badge,
    platform: Platform,
    pictures: ChannelPictures,
): Badge? {
    val months = badge.version.toIntOrNull()
    if (platform != Platform.KICK || badge.setId != SUBSCRIBER || months == null) return null
    return pictures.badges.values
        .filter { it.setId == SUBSCRIBER && (it.version.toIntOrNull() ?: Int.MAX_VALUE) <= months }
        .maxByOrNull { it.version.toInt() }
}

private fun badge(
    id: String,
    title: String?,
    url: String?,
) = ChatBadge(id, title, url?.let { ChatPicture(BADGE_SIZE, BADGE_SIZE, listOf(EmoteImage(BADGE_SCALE, it))) })
