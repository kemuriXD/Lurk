package io.github.kemurixd.lurk.android.phone.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.android.phone.watch.casting
import kotlinx.coroutines.delay

private const val STAYS = 5_000L
private val Shape = RoundedCornerShape(16.dp)

/** Says for a moment what was put away, and brings it back. Of one colour in both themes, as on TV. */
@Composable
internal fun NoteBar(
    panels: ChatPanels,
    modifier: Modifier = Modifier,
) {
    val note = panels.note ?: return
    val people = LocalAccessibilityManager.current
    LaunchedEffect(note) {
        delay(people?.calculateRecommendedTimeoutMillis(STAYS, containsControls = true) ?: STAYS)
        panels.note = null
    }
    Row(
        modifier
            .heightIn(min = 52.dp)
            .casting(Shape)
            .background(Tokens.dark.accent, Shape)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = 18.dp, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = Tokens.dark.background
        Icon(painterResource(note.icon), contentDescription = null, Modifier.size(22.dp), tint = color)
        Text(
            note.name?.let { stringResource(note.text, it) } ?: stringResource(note.text),
            Modifier.weight(1f),
            color = color,
            style = TextTokens.Phone.filter,
        )
        Text(
            stringResource(R.string.chat_undo),
            Modifier
                .clip(CircleShape)
                .clickable(role = Role.Button) {
                    panels.onIntent(note.undo)
                    panels.note = null
                }.padding(horizontal = 14.dp, vertical = 14.dp),
            color = color,
            style = ChatText.pill,
        )
    }
}
