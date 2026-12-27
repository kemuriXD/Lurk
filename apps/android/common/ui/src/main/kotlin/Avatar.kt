package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import io.github.kemurixd.lurk.android.common.ui.images.Preview
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens

private const val ICON_SHARE = 0.55f

/** A channel's own picture, in a circle. Without one there is a figure in its place. */
@Composable
fun Avatar(
    url: String?,
    channel: Any,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.size(size).clip(CircleShape).background(Tokens.color.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        if (url.isNullOrBlank()) {
            Icon(
                painterResource(R.drawable.ic_person),
                contentDescription = null,
                modifier = Modifier.size(size * ICON_SHARE),
                tint = Tokens.color.textQuiet,
            )
        } else {
            Preview(url, channel, Modifier.size(size))
        }
    }
}
