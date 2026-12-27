package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.TextUnit
import kotlin.math.roundToInt

/** How high Geist's capitals are, as a share of the text size. */
private const val CAP_HEIGHT = 0.71f

/**
 * Makes a text's box reach from the top of its capitals to the line its last letters stand on, so that the space
 * around it is measured from the letters, as it is drawn. [size] is the text's size.
 */
fun Modifier.capTrim(size: TextUnit): Modifier =
    layout { measurable, constraints ->
        val text = measurable.measure(constraints)
        val above = text[FirstBaseline] - (size.toPx() * CAP_HEIGHT).roundToInt()
        layout(text.width, text[LastBaseline] - above) { text.place(0, -above) }
    }
