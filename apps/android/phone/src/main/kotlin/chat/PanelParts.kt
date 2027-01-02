package io.github.kemurixd.lurk.android.phone.chat

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.chat.ChatText
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private val RowShape = RoundedCornerShape(18.dp)

/** One thing that can be done: an icon, what it is, and at the [end] what it leads to or how it stands. */
@Composable
internal fun Option(
    @DrawableRes icon: Int,
    text: String,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    end: @Composable RowScope.() -> Unit = {},
) = OptionRow(icon, text, height, modifier.clip(RowShape).clickable(role = Role.Button, onClick = onClick), end)

@Composable
internal fun SwitchOption(
    @DrawableRes icon: Int,
    text: String,
    height: Dp,
    isOn: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) = OptionRow(
    icon,
    text,
    height,
    modifier.clip(RowShape).toggleable(isOn, role = Role.Switch, onValueChange = onChange),
) { Switch(isOn) }

@Composable
private fun OptionRow(
    @DrawableRes icon: Int,
    text: String,
    height: Dp,
    modifier: Modifier = Modifier,
    end: @Composable RowScope.() -> Unit = {},
) = Row(
    modifier.fillMaxWidth().heightIn(min = height).padding(horizontal = 16.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp), tint = Tokens.color.text)
    Text(text, Modifier.weight(1f), color = Tokens.color.text, style = TextTokens.Phone.tab)
    end()
}

/** Leads further in. */
@Composable
internal fun Onwards() =
    Icon(painterResource(CommonR.drawable.ic_chat_right), null, Modifier.size(20.dp), tint = Tokens.color.textQuiet)

private val SwitchOff = Color(0xFF3A3E46)
private val SwitchOffLight = Color(0xFFC6CBD2)

@Composable
private fun Switch(isOn: Boolean) {
    val off = if (Tokens.color == Tokens.light) SwitchOffLight else SwitchOff
    Box(Modifier.size(48.dp, 28.dp).background(if (isOn) Tokens.color.accent else off, CircleShape)) {
        Box(Modifier.offset(if (isOn) 23.dp else 3.dp, 3.dp).size(22.dp).background(Color.White, CircleShape))
    }
}

/** One of [steps] values, which [says] tells in words. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SliderOption(
    @DrawableRes icon: Int,
    text: String,
    height: Dp,
    value: Int,
    steps: IntRange,
    says: String,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier.fillMaxWidth().heightIn(min = height).padding(horizontal = 16.dp), Arrangement.Center) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(22.dp), tint = Tokens.color.text)
        Text(text, Modifier.weight(1f), color = Tokens.color.text, style = TextTokens.Phone.tab)
        Text(says, color = Tokens.color.textQuiet, style = TextTokens.Phone.body)
    }
    Slider(
        value = value.toFloat(),
        onValueChange = { if (it.toInt() != value) onChange(it.toInt()) },
        valueRange = steps.first.toFloat()..steps.last.toFloat(),
        steps = steps.last - steps.first - 1,
        modifier =
            Modifier.fillMaxWidth().semantics {
                contentDescription = text
                stateDescription = says
            },
        thumb = { Spacer(Modifier.size(22.dp).shadow(2.dp, CircleShape).background(Color.White, CircleShape)) },
        track = { Track((value - steps.first).toFloat() / (steps.last - steps.first)) },
    )
}

@Composable
private fun Track(filled: Float) {
    val full = Tokens.color.accent
    val empty = if (Tokens.color == Tokens.light) SwitchOffLight else SwitchOff
    Spacer(
        Modifier.fillMaxWidth().height(4.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(empty, cornerRadius = round)
            drawRoundRect(full, size = Size(size.width * filled, size.height), cornerRadius = round)
        },
    )
}

@Composable
internal fun Section(
    text: String,
    height: Dp,
    modifier: Modifier = Modifier,
) = Box(modifier.heightIn(min = height).padding(start = 16.dp), contentAlignment = Alignment.BottomStart) {
    Text(
        text,
        Modifier.padding(bottom = 4.dp).semantics { heading() },
        color = Tokens.color.textQuiet,
        style = ChatText.quiet,
    )
}

@Composable
internal fun RoundButton(
    @DrawableRes icon: Int,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Box(
    modifier
        .size(48.dp)
        .clip(CircleShape)
        .background(Tokens.color.surfaceHigh)
        .clickable(role = Role.Button, onClickLabel = null, onClick = onClick)
        .semantics { contentDescription = name },
    contentAlignment = Alignment.Center,
) { Icon(painterResource(icon), contentDescription = null, Modifier.size(24.dp), tint = Tokens.color.text) }

/** A button with an icon and a word. */
@Composable
internal fun WordButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    fill: Color = Tokens.color.surfaceHigh,
    color: Color = Tokens.color.text,
    beside: Dp = 16.dp,
) = Row(
    modifier
        .heightIn(min = 46.dp)
        .clip(CircleShape)
        .background(fill)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = beside),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
) {
    if (icon != null) {
        Icon(painterResource(icon), contentDescription = null, Modifier.size(18.dp), tint = color)
        Spacer(Modifier.width(6.dp))
    }
    Text(text, color = color, style = TextTokens.Phone.button, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
