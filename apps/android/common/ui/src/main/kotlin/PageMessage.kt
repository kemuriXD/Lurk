package io.github.kemurixd.lurk.android.common.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import kotlin.math.roundToInt

/** A message that takes the whole page, in the middle of the space it is given, with one thing to do about it. */
@Composable
fun PageMessage(
    @DrawableRes icon: Int?,
    title: String,
    text: String?,
    button: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PageMessage(title, text, modifier, icon) { PageButton(button, onClick) }
}

/** The same message with any [buttons] under it. */
@Composable
fun PageMessage(
    title: String,
    text: String?,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    buttons: @Composable ColumnScope.() -> Unit,
) {
    val gap = SpaceTokens.Phone.messageGap
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = SpaceTokens.Phone.margin),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (icon != null) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.testTag(PageMessageTags.ICON).size(44.dp),
                    tint = Tokens.color.textQuiet,
                )
                Spacer(Modifier.size(gap))
            }
            Text(
                title,
                Modifier
                    .widthIn(max = 310.dp)
                    .testTag(PageMessageTags.TITLE)
                    .capTrim(TextTokens.Phone.message.fontSize)
                    .semantics { heading() },
                color = Tokens.color.text,
                style = TextTokens.Phone.message,
                textAlign = TextAlign.Center,
            )
            if (text != null) {
                Spacer(Modifier.size(gap))
                Text(
                    text,
                    Modifier
                        // A little wider than drawn, so that the lines break where the drawings break them.
                        .widthIn(max = 310.dp)
                        .testTag(PageMessageTags.TEXT)
                        .capTrim(TextTokens.Phone.body.fontSize),
                    color = Tokens.color.textQuiet,
                    style = TextTokens.Phone.body,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.size(gap))
            Column(
                Modifier.testTag(PageMessageTags.BUTTON),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                content = buttons,
            )
        }
    }
}

/** A pill to press under a message. It is the strongest thing on the page unless given other colours. */
@Composable
fun PageButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    iconTint: Color = Tokens.color.onText,
    container: Color = Tokens.color.text,
    content: Color = Tokens.color.onText,
) {
    Row(
        modifier
            .heightIn(min = 56.dp)
            .clip(CircleShape)
            .background(container)
            .clickable(role = Role.Button, onClick = onClick)
            // The room above and below shows only when large text takes two lines.
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(20.dp), tint = iconTint)
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = content, style = TextTokens.Phone.button, textAlign = TextAlign.Center)
    }
}

/** How high Geist's capitals are, as a share of the text size. */
private const val CAP_HEIGHT = 0.71f

/**
 * Makes a text's box reach from the top of its capitals to the line its last letters stand on, so that the space
 * around it is measured from the letters, as it is drawn.
 */
private fun Modifier.capTrim(size: TextUnit): Modifier =
    layout { measurable, constraints ->
        val text = measurable.measure(constraints)
        val above = text[FirstBaseline] - (size.toPx() * CAP_HEIGHT).roundToInt()
        layout(text.width, text[LastBaseline] - above) { text.place(0, -above) }
    }
