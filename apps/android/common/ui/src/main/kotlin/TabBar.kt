package io.github.kemurixd.lurk.android.common.ui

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.feature.common.Feature

/** The bar that floats over the bottom of a phone's lists. */
@Composable
fun TabBar(
    tabs: List<TabItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(30.dp)
    Row(
        modifier
            .background(Tokens.color.surface, shape)
            .border(1.dp, Tokens.color.text.copy(alpha = EDGE_ALPHA), shape)
            .padding(6.dp)
            .selectableGroup(),
    ) {
        tabs.forEachIndexed { index, tab ->
            Tab(tab, index == selected, { onSelect(index) }, Modifier.weight(1f))
        }
    }
}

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
            .clip(RoundedCornerShape(24.dp))
            .background(if (selected) colors.surfaceHigh else Color.Transparent)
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
