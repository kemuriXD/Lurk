package io.github.kemurixd.lurk.android.phone.watch

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens

/** The measures that differ between the places chat can have on a phone. */
@Immutable
internal data class ChatRoom(
    val start: Dp,
    val end: Dp,
    /** Under the last line. */
    val bottom: Dp,
    val noticeTop: Dp,
    /** How strongly highlighted lines are coloured. */
    val cardStrength: Float,
    /** Null where nothing is written. */
    val composer: ComposerShape?,
) {
    companion object {
        /** Under the picture of an upright phone. */
        val Under: ChatRoom =
            ChatRoom(
                start = SpaceTokens.Phone.margin,
                end = SpaceTokens.Phone.margin,
                bottom = 16.dp,
                noticeTop = 8.dp,
                cardStrength = 0.15f,
                ComposerShape(height = 52.dp, inside = 20.dp, gap = 12.dp, top = 12.dp, leastBelow = 24.dp),
            )

        private val Low = ComposerShape(height = 46.dp, inside = 18.dp, gap = 8.dp, top = 6.dp, leastBelow = 4.dp)

        /** [edge] is what the camera takes at the right. */
        fun beside(edge: Dp) = ChatRoom(14.dp, maxOf(26.dp, edge), 12.dp, 12.dp, cardStrength = 0.15f, Low)

        /** Nothing is written over a picture that somebody watches. */
        fun over(
            edge: Dp,
            hasControls: Boolean,
        ) = ChatRoom(
            14.dp,
            maxOf(if (hasControls) 26.dp else 14.dp, edge),
            if (hasControls) 12.dp else 18.dp,
            12.dp,
            cardStrength = 0.22f,
            Low.takeIf { hasControls },
        )
    }
}

@Immutable
internal data class ComposerShape(
    val height: Dp,
    /** Beside the words in it. */
    val inside: Dp,
    val gap: Dp,
    val top: Dp,
    private val leastBelow: Dp,
) {
    /** More where the system's own buttons need it. */
    val below: WindowInsets
        @Composable get() = WindowInsets.navigationBars.union(WindowInsets(bottom = leastBelow))
}
