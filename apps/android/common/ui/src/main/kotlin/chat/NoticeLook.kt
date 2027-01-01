package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal val TrainColor = Color(0xFFA970FF)
private const val TRAIN_STRENGTH = 0.22f

/** How what stands above the chat is filled, and how far apart the things in its first line are. */
class NoticeLook private constructor(
    val fill: Color,
    val trainFill: Color,
    val headGap: Dp,
) {
    companion object {
        /** In a box over the picture, which is seen through it. */
        fun onBox(fill: Color) = NoticeLook(fill, TrainColor.copy(alpha = TRAIN_STRENGTH), 8.dp)

        /** Over the lines of chat, which mustn't be seen through it. */
        fun overLines(fill: Color) =
            NoticeLook(fill, TrainColor.copy(alpha = TRAIN_STRENGTH).compositeOver(fill), 12.dp)
    }
}
