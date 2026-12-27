package io.github.kemurixd.lurk.android.phone.browse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.unit.dp
import io.github.kemurixd.lurk.android.common.ui.PlatformBadge
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.R
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

private const val HANDLE_ALPHA = 0.5f
private val BELOW_CHOICES = 36.dp

/** How far the second of two badges lies over the first. */
private val BADGE_OVERLAP = (-6).dp

/** The sheet that chooses which services the list shows. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FilterSheet(
    selected: PlatformFilter,
    onSelect: (PlatformFilter) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = Tokens.color.surface,
        scrimColor = Tokens.color.dim,
        dragHandle = { Handle() },
        // The room drawn under the last choice, and more where the system's own buttons need it.
        contentWindowInsets = { WindowInsets.navigationBars.union(WindowInsets(bottom = BELOW_CHOICES)) },
    ) {
        Column(
            Modifier
                .padding(horizontal = SpaceTokens.Phone.margin)
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                stringResource(R.string.filter_title),
                Modifier.padding(top = 16.dp, bottom = 10.dp).semantics { heading() },
                color = Tokens.color.text,
                style = TextTokens.Phone.sheet,
            )
            val both = stringResource(CommonR.string.filter_both)
            Choice(both, selected == PlatformFilter.ALL, { onSelect(PlatformFilter.ALL) }) {
                Row(horizontalArrangement = Arrangement.spacedBy(BADGE_OVERLAP)) {
                    Platform.entries.forEach { PlatformBadge(it, size = 20.dp) }
                }
            }
            Platform.entries.forEach { platform ->
                val filter = platform.filter
                Choice(platform.label, selected == filter, { onSelect(filter) }) {
                    PlatformBadge(platform, size = 24.dp)
                }
            }
        }
    }
}

@Composable
private fun Handle() {
    Box(
        Modifier
            .padding(top = 12.dp)
            .size(36.dp, 4.dp)
            .background(Tokens.color.textQuiet.copy(alpha = HANDLE_ALPHA), RoundedCornerShape(2.dp)),
    )
}

@Composable
private fun Choice(
    label: String,
    chosen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: @Composable () -> Unit,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(if (chosen) Tokens.color.surfaceHigh else Color.Transparent)
            .selectable(chosen, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        badge()
        Text(
            label,
            Modifier.weight(1f),
            color = Tokens.color.text,
            style = if (chosen) TextTokens.Phone.name else TextTokens.Phone.tab,
        )
        if (chosen) {
            Icon(
                painterResource(CommonR.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = Tokens.color.accent,
            )
        }
    }
}
