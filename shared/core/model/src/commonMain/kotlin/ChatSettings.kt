package io.github.kemurixd.lurk.core.model

import kotlinx.serialization.Serializable

/**
 * How the viewer wants chat to look. One type for every device: each app shows the settings that fit it and leaves the
 * others alone. Every field has a default, so what an older build saved still loads.
 */
@Serializable
data class ChatSettings(
    val textSize: ChatSize = ChatSize.NORMAL,
    val emoteSize: ChatSize = ChatSize.NORMAL,
    val showTimes: Boolean = false,
    /** Emotes that 7TV marks as sexual or edgy. */
    val blurSensitive: Boolean = true,
    /** Emotes that aren't in 7TV's public list. */
    val blurUnlisted: Boolean = false,
    /** How solid the layer behind chat is over the video, in percent. TVs never go below [LEAST_TV_BACKGROUND]. */
    val background: Int = 70,
    /** Only Apple TV has it. */
    val frosted: Boolean = true,
    /** Where the box is on a TV while it isn't [docked]. */
    val place: ChatPlace = ChatPlace.RIGHT,
    /** Where [ChatPlace.FREE] puts it. */
    val spot: ChatSpot = ChatSpot(),
    /** On a TV: beside the picture, which gets smaller. */
    val docked: Boolean = false,
    /** Chat that is [docked] lies over the edge of the picture instead, which keeps its size. */
    val dockedOver: Boolean = false,
    /** How high the box is on a TV. Large text may leave room for fewer. */
    val messages: Int = 10,
    val width: ChatWidth = ChatWidth.MEDIUM,
    val dockedWidth: ChatWidth = ChatWidth.MEDIUM,
    /** On a phone held sideways. */
    val sideways: SidewaysChat = SidewaysChat.BESIDE,
    /** The width that was dragged on a phone, in its own units. Null while nobody has: the app's own then. */
    val sidewaysWidth: Int? = null,
    /** Only what was chosen, by name, so that a type this build doesn't know does no harm. */
    private val highlights: Map<String, Boolean> = emptyMap(),
) {
    fun isOn(highlight: ChatHighlight): Boolean = highlights[highlight.name] ?: highlight.defaultOn

    fun withHighlight(
        highlight: ChatHighlight,
        on: Boolean,
    ): ChatSettings = copy(highlights = highlights + (highlight.name to on))

    companion object {
        const val LEAST_TV_BACKGROUND = 40
        const val FEWEST_MESSAGES = 3
        const val MOST_MESSAGES = 11
    }
}

/** Steps of a slider with the usual size in the middle. */
@Serializable
enum class ChatSize { SMALLEST, SMALL, NORMAL, LARGE, LARGEST }

@Serializable
enum class ChatWidth { NARROW, MEDIUM, WIDE }

@Serializable
enum class ChatPlace {
    RIGHT,
    LEFT,
    TOP_RIGHT,
    BOTTOM_RIGHT,
    TOP_LEFT,
    BOTTOM_LEFT,

    /** Wide, along the bottom. */
    BOTTOM,

    /** Where the viewer put it. */
    FREE,
}

/**
 * A place on the screen, from 0 to 1 of the room the box can move in: 0 is the left or top edge, 1 the right or bottom
 * one. So it fits every screen and every size of the box.
 */
@Serializable
data class ChatSpot(
    val x: Float = 1f,
    val y: Float = 0f,
)

@Serializable
enum class SidewaysChat { BESIDE, OVER, HIDDEN }
