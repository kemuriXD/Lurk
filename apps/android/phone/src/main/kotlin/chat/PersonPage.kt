package io.github.kemurixd.lurk.android.phone.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.Avatar
import io.github.kemurixd.lurk.android.common.ui.chat.BadgePicture
import io.github.kemurixd.lurk.android.common.ui.chat.ChatLine
import io.github.kemurixd.lurk.android.common.ui.chat.ChatLines
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.notYet
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.feature.chat.ChatAuthor
import io.github.kemurixd.lurk.feature.chat.ChatPerson
import io.github.kemurixd.lurk.feature.chat.ChatPersonIntent
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Between two lines of theirs. */
internal val LineGap = 14.dp

/** Who somebody is, and what they wrote since the viewer joined. */
@Composable
internal fun PersonPage(
    person: ChatPerson,
    panels: ChatPanels,
    lines: ChatLines,
    size: PanelSize,
    modifier: Modifier = Modifier,
) = LazyColumn(modifier.fillMaxWidth()) {
    item(key = "who") { Who(person, lines, Modifier.padding(vertical = if (size.isSideways) 11.dp else 14.dp)) }
    item(key = "actions") { Actions(person, panels) }
    item(key = "since") {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = if (size.isSideways) 4.dp else 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.chat_person_since),
                Modifier.weight(1f).semantics { heading() },
                color = Tokens.color.textQuiet,
                style = ChatText.quiet,
            )
            FullHistory { panels.open(ChatPage.History(person.author)) }
        }
    }
    items(person.rows, key = { it.id }) {
        ChatLine(it, lines, Modifier.padding(start = 4.dp, end = 4.dp, bottom = LineGap), panels::onTap)
    }
}

@Composable
private fun FullHistory(onClick: () -> Unit) =
    Row(
        Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val color = Tokens.color.accent
        Text(stringResource(R.string.chat_history), color = color, style = ChatText.strong)
        Icon(painterResource(CommonR.drawable.ic_chat_right), null, Modifier.size(18.dp), tint = color)
    }

@Composable
private fun Who(
    person: ChatPerson,
    lines: ChatLines,
    modifier: Modifier = Modifier,
) = Row(
    modifier.padding(horizontal = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Avatar(person.pictureUrl, person.channel, PICTURE)
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                person.author.name,
                Modifier.weight(1f, fill = false),
                color = person.author.here,
                style = ChatText.large,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            person.author.badges
                .mapNotNull { it.picture }
                .forEach { BadgePicture(it, lines) }
        }
        person.author.role?.let {
            Text(stringResource(it), color = Tokens.color.textQuiet, style = ChatText.quiet)
        }
    }
}

private val PICTURE: Dp = 60.dp

private val ChatAuthor.here: Color
    @Composable get() = Color(if (Tokens.color == Tokens.light) color.onLight else color.onDark)

/** What the badges say about somebody here, the most telling one first. */
private val ChatAuthor.role: Int?
    get() {
        val ids = badges.map { it.id }
        return ROLES.entries.firstOrNull { it.key in ids }?.value
    }

private val ROLES =
    mapOf(
        "broadcaster" to R.string.chat_person_host,
        "moderator" to R.string.chat_person_moderator,
        "vip" to R.string.chat_person_vip,
        "founder" to R.string.chat_person_subscriber,
        "subscriber" to R.string.chat_person_subscriber,
    )

/** Three buttons have to fit on a small phone. */
private val CLOSE: Dp = 6.dp

@Composable
private fun Actions(
    person: ChatPerson,
    panels: ChatPanels,
) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
    val share = Modifier.weight(1f)
    WordButton(stringResource(R.string.chat_person_mention), {
    }, share.notYet(), CommonR.drawable.ic_chat_at, beside = CLOSE)
    WordButton(
        stringResource(R.string.chat_person_channel),
        {},
        share.notYet(),
        CommonR.drawable.ic_person,
        beside = CLOSE,
    )
    if (person.hidden) {
        WordButton(
            stringResource(R.string.chat_person_show),
            { panels.onIntent(ChatPersonIntent.Show(person.channel.platform, person.author.id)) },
            share,
            CommonR.drawable.ic_chat_eyeoff,
            beside = CLOSE,
        )
    } else {
        WordButton(
            stringResource(R.string.chat_person_hide),
            { panels.hide(person.author, person.channel.platform) },
            share,
            CommonR.drawable.ic_chat_eyeoff,
            beside = CLOSE,
        )
    }
}
