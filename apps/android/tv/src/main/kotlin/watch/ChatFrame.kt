package io.github.kemurixd.lurk.android.tv.watch

import io.github.kemurixd.lurk.android.common.ui.chat.factor
import io.github.kemurixd.lurk.core.model.ChatPlace
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSpot
import io.github.kemurixd.lurk.core.model.ChatWidth

private const val PAGE_WIDTH = 960f
private const val PAGE_HEIGHT = 540f
private const val MARGIN = 24f

/** Where the box at a side ends, which is where it is drawn with ten messages in the middle of the height. */
private const val SIDE_BOTTOM = 508f

/** One message of one line at the usual text size, with the space after it. */
private const val MESSAGE = 42f

/** What the box needs besides its messages. */
private const val AROUND_MESSAGES = 56f

private const val WIDE_PICTURE = 16f / 9f
private const val HALF = 2f

/** Where the controls and the channel are when nothing is in their way. */
internal const val PAGE_START = 48f
private const val CONTROLS_TOP = 450f
private const val CHANNEL_BOTTOM = 92f

/** A place on the page of a TV, which is 960 by 540 on all of them. */
internal data class ChatFrame(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
}

/** How many messages of one line the box has room for. Large text may leave room for fewer than were chosen. */
internal val ChatSettings.messagesShown: Int get() = messages.coerceAtMost(mostMessages)

internal val ChatSettings.mostMessages: Int
    get() {
        val room = PAGE_HEIGHT - HALF * MARGIN - AROUND_MESSAGES
        return (room / (MESSAGE * textSize.factor)).toInt().coerceIn(MESSAGES)
    }

private val MESSAGES = ChatSettings.FEWEST_MESSAGES..ChatSettings.MOST_MESSAGES

/** Where chat is. */
internal fun ChatSettings.frame(): ChatFrame {
    if (docked) {
        val width = DOCKED.getValue(dockedWidth)
        return ChatFrame(PAGE_WIDTH - width, 0f, width, PAGE_HEIGHT)
    }
    val width = if (place == ChatPlace.BOTTOM) ALONG_BOTTOM.getValue(width) else FLOATING.getValue(width)
    val height = AROUND_MESSAGES + messagesShown * MESSAGE * textSize.factor
    val right = PAGE_WIDTH - MARGIN - width
    val lowest = PAGE_HEIGHT - MARGIN - height
    val atSide = (SIDE_BOTTOM - height).coerceAtLeast(MARGIN)
    val (x, y) =
        when (place) {
            ChatPlace.RIGHT -> right to atSide
            ChatPlace.LEFT -> MARGIN to atSide
            ChatPlace.TOP_RIGHT -> right to MARGIN
            ChatPlace.BOTTOM_RIGHT -> right to lowest
            ChatPlace.TOP_LEFT -> MARGIN to MARGIN
            ChatPlace.BOTTOM_LEFT, ChatPlace.BOTTOM -> MARGIN to lowest
            ChatPlace.FREE -> MARGIN + spot.x * (right - MARGIN) to MARGIN + spot.y * (lowest - MARGIN)
        }
    return ChatFrame(x, y, width, height)
}

private val FLOATING = mapOf(ChatWidth.NARROW to 238f, ChatWidth.MEDIUM to 298f, ChatWidth.WIDE to 400f)
private val ALONG_BOTTOM = mapOf(ChatWidth.NARROW to 440f, ChatWidth.MEDIUM to 560f, ChatWidth.WIDE to 720f)
private val DOCKED = mapOf(ChatWidth.NARROW to 264f, ChatWidth.MEDIUM to 324f, ChatWidth.WIDE to 420f)

/** Where the picture is while chat is beside it, or null while it has the whole page. */
internal fun ChatSettings.picture(): ChatFrame? {
    if (!docked || dockedOver) return null
    val width = frame().x
    val height = width / WIDE_PICTURE
    return ChatFrame(0f, (PAGE_HEIGHT - height) / HALF, width, height)
}

/** The spot where a box that is put there by hand is where this one is now. */
internal fun ChatSettings.spotNow(): ChatSpot = copy(place = ChatPlace.FREE).spotAt(frame().x, frame().y)

/** The spot that is so much further right and down, as far as the margins allow. */
internal fun ChatSettings.spotBeside(
    right: Float,
    down: Float,
): ChatSpot = spotAt(frame().x + right, frame().y + down)

private fun ChatSettings.spotAt(
    x: Float,
    y: Float,
): ChatSpot {
    val frame = copy(docked = false).frame()
    val wide = PAGE_WIDTH - HALF * MARGIN - frame.width
    val high = PAGE_HEIGHT - HALF * MARGIN - frame.height
    return ChatSpot(((x - MARGIN) / wide).coerceIn(0f, 1f), ((y - MARGIN) / high).coerceIn(0f, 1f))
}

/** Whether chat takes more of the left half, so that what belongs beside it goes to the right. */
internal val ChatSettings.isOnLeft: Boolean get() = frame().run { x + right < PAGE_WIDTH }

/** How the page makes room for chat and for the controls at once. Everything is as drawn unless they would meet. */
internal data class Around(
    /** Where the buttons start. */
    val controls: Float = PAGE_START,
    /** Where the channel starts. */
    val channel: Float = PAGE_START,
    /** How far chat goes up while the controls are there. */
    val chatUp: Float = 0f,
    /** There is no room for both. */
    val hidesChat: Boolean = false,
)

/** With [controls] as wide as the row of buttons gets. */
internal fun ChatSettings.around(controls: Float): Around {
    val chat = frame()
    if (docked || chat.x >= PAGE_START + controls) return Around()
    val beside = chat.right + MARGIN
    val isOverChannel = chat.y < CHANNEL_BOTTOM && chat.x < PAGE_WIDTH / HALF
    val channel = if (isOverChannel) beside else PAGE_START
    val up = chat.bottom - CONTROLS_TOP
    return when {
        up <= 0 -> Around(channel = channel)
        beside + controls <= PAGE_WIDTH - MARGIN -> Around(beside, channel)
        chat.y - up >= MARGIN -> Around(channel = channel, chatUp = up)
        else -> Around(hidesChat = true)
    }
}
