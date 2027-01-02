package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import io.github.kemurixd.lurk.android.common.ui.chat.pictures.isMotionAllowed
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.ChatSize

/** How lines of chat look. Another one means that all of them are laid out again. */
data class ChatStyle(
    val density: Float,
    /** From the system, for text only. */
    val fontScale: Float = 1f,
    val textSize: ChatSize = ChatSize.NORMAL,
    val emoteSize: ChatSize = ChatSize.NORMAL,
    val showTimes: Boolean = false,
    val blurSensitive: Boolean = true,
    val blurUnlisted: Boolean = false,
    val isLight: Boolean = false,
    /** Between two lines, in dp at the usual text size. */
    val gap: Int,
    /** How strong the colour behind a highlight is, from 0 to 1. */
    val cardStrength: Float,
    /** False when the system is set to do without animations. */
    val moves: Boolean = true,
    /** False on a TV, where nothing in a line can be pressed: no links, and hidden emotes stay hidden. */
    val canBeTapped: Boolean = false,
    /** False where all lines are one person's. Badges go with the name. */
    val showNames: Boolean = true,
) {
    /** What one dp of the drawings comes to in pixels, for everything that grows with the text. */
    val scale: Float get() = density * fontScale * textSize.factor

    val emoteScale: Float get() = scale * emoteSize.factor
}

/** [ChatStyle] for this screen, with what the viewer chose in [settings]. */
@Composable
fun chatStyle(
    settings: ChatSettings,
    gap: Int,
    cardStrength: Float,
    isLight: Boolean = false,
    canBeTapped: Boolean = false,
): ChatStyle {
    val density = LocalDensity.current
    return ChatStyle(
        density = density.density,
        fontScale = density.fontScale,
        textSize = settings.textSize,
        emoteSize = settings.emoteSize,
        showTimes = settings.showTimes,
        blurSensitive = settings.blurSensitive,
        blurUnlisted = settings.blurUnlisted,
        isLight = isLight,
        gap = gap,
        cardStrength = cardStrength,
        moves = isMotionAllowed(LocalContext.current),
        canBeTapped = canBeTapped,
    )
}

/** Large is the one that is drawn. The others are the same way off. */
private val ChatSize.factor: Float
    get() =
        when (this) {
            ChatSize.SMALLEST -> 0.75f
            ChatSize.SMALL -> 0.875f
            ChatSize.NORMAL -> 1f
            ChatSize.LARGE -> 1.3125f
            ChatSize.LARGEST -> 1.625f
        }
