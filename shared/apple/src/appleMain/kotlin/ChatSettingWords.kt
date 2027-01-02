package io.github.kemurixd.lurk.apple

import io.github.kemurixd.lurk.core.model.ChatHighlight
import io.github.kemurixd.lurk.core.model.ChatSettings

// What the viewer has chosen for chat, as words. ChatWords.kt says why.

/** The name of its text size, such as "NORMAL". */
fun textSizeOf(settings: ChatSettings): String = settings.textSize.name

/** The name of its emote size, such as "NORMAL". */
fun emoteSizeOf(settings: ChatSettings): String = settings.emoteSize.name

/** The name of where chat is on a phone held sideways, such as "BESIDE". */
fun sidewaysOf(settings: ChatSettings): String = settings.sideways.name

/** The name of where the box is on a TV, such as "TOP_RIGHT". */
fun placeOf(settings: ChatSettings): String = settings.place.name

/** The name of how wide the box is, such as "MEDIUM". */
fun widthOf(settings: ChatSettings): String = settings.width.name

/** The same for chat that is docked. */
fun dockedWidthOf(settings: ChatSettings): String = settings.dockedWidth.name

/** The names of the highlights that are on. */
fun highlightsOf(settings: ChatSettings): List<String> = ChatHighlight.entries.filter(settings::isOn).map { it.name }
