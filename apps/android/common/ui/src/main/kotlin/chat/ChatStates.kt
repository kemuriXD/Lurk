package io.github.kemurixd.lurk.android.common.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.R
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.theme.geist

private val PillText = geist(size = 15, FontWeight.Medium)
private val QuietTitle = geist(size = 19, FontWeight.SemiBold)
private val QuietText = geist(size = 14, FontWeight.Normal)

/** The connection is lost, and being made again. What was written before stays on screen. */
@Composable
fun ReconnectingPill(
    modifier: Modifier = Modifier,
    above: Dp = 8.dp,
) {
    val color = Tokens.dark.onText
    Row(
        modifier
            .semantics { liveRegion = LiveRegionMode.Polite }
            .background(Tokens.dark.accent, CircleShape)
            .padding(start = 14.dp, end = 18.dp, top = above, bottom = above),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_chat_sync), contentDescription = null, Modifier.size(18.dp), tint = color)
        Text(stringResource(R.string.chat_reconnecting), color = color, style = PillText, maxLines = 1)
    }
}

/** Nobody has written anything yet. */
@Composable
fun QuietChat(
    icon: Painter,
    textColor: Color,
    modifier: Modifier = Modifier,
    iconColor: Color = Tokens.color.text,
    width: Dp = 230.dp,
) = Column(
    modifier.widthIn(max = width),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    Icon(icon, contentDescription = null, Modifier.size(34.dp), tint = iconColor)
    Text(stringResource(R.string.chat_quiet_title), color = Tokens.color.text, style = QuietTitle)
    Text(
        stringResource(R.string.chat_quiet_text),
        color = textColor,
        style = QuietText,
        textAlign = TextAlign.Center,
    )
}
