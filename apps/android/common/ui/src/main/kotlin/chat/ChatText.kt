package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.ui.text.font.FontWeight
import io.github.kemurixd.lurk.android.common.ui.theme.geist

/** Text around the lines of chat, for phones and TVs. */
object ChatText {
    val line = geist(size = 16, FontWeight.Normal)
    val small = geist(size = 13, FontWeight.Normal)
    val quiet = geist(size = 14, FontWeight.Normal)
    val strong = geist(size = 14, FontWeight.SemiBold)
    val pill = geist(size = 15, FontWeight.SemiBold)
    val button = geist(size = 14, FontWeight.Medium)

    /** A name at the top of a card, and the title of a message in place of a list. */
    val large = geist(size = 21, FontWeight.SemiBold)
    val title = geist(size = 20, FontWeight.SemiBold)
}
