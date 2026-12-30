package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.feature.common.Feature

/** The bar that floats over the bottom of a phone's lists. A capsule slides to the chosen tab. */
@Composable
fun TabBar(
    tabs: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(30.dp)
    val capsule = Tokens.color.surfaceHigh
    val place = remember { Animatable(selected.toFloat()) }
    LaunchedEffect(selected) { place.animateTo(selected.toFloat(), tween(SLIDE_MILLIS)) }
    Row(
        modifier
            .background(Tokens.color.surface, shape)
            .border(1.dp, Tokens.color.text.copy(alpha = EDGE_ALPHA), shape)
            .padding(6.dp)
            .drawBehind {
                val width = size.width / tabs.size
                drawRoundRect(
                    capsule,
                    topLeft = Offset(width * place.value, 0f),
                    size = Size(width, size.height),
                    cornerRadius = CornerRadius(CAPSULE_CORNER.toPx()),
                )
            }.selectableGroup(),
    ) {
        tabs.forEachIndexed { index, tab ->
            Tab(tab, index == selected, { onSelect(index) }, Modifier.weight(1f))
        }
    }
}

/** How long the mark of a tab takes to the one that has been chosen. */
const val SLIDE_MILLIS = 250

private val CAPSULE_CORNER = 24.dp

/** How strongly the thin edge around the floating parts shows. */
const val EDGE_ALPHA = 0.08f

@Composable
private fun Tab(
    tab: TabItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = Tokens.color
    val label: Color = if (selected) colors.text else colors.textQuiet
    Column(
        modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(CAPSULE_CORNER))
            .then(tab.later?.let { Modifier.later(it) } ?: Modifier)
            .selectable(selected, enabled = tab.later == null, role = Role.Tab, onClick = onClick)
            .padding(top = 8.dp, bottom = 7.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(tab.icon),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
            tint = if (selected) colors.accent else colors.textQuiet,
        )
        Text(
            tab.label,
            color = label,
            style = if (selected) TextTokens.Phone.barChosen else TextTokens.Phone.bar,
            maxLines = 1,
        )
    }
}
