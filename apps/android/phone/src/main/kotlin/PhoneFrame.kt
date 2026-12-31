package io.github.kemurixd.lurk.android.phone

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.zIndex
import io.github.kemurixd.lurk.android.common.ui.EDGE_ALPHA
import io.github.kemurixd.lurk.android.common.ui.Fading
import io.github.kemurixd.lurk.android.common.ui.Press
import io.github.kemurixd.lurk.android.common.ui.TabBar
import io.github.kemurixd.lurk.android.common.ui.TabItem
import io.github.kemurixd.lurk.android.common.ui.label
import io.github.kemurixd.lurk.android.common.ui.pressed
import io.github.kemurixd.lurk.android.common.ui.theme.SpaceTokens
import io.github.kemurixd.lurk.android.common.ui.theme.TextTokens
import io.github.kemurixd.lurk.android.common.ui.theme.Tokens
import io.github.kemurixd.lurk.android.phone.browse.FilterSheet
import io.github.kemurixd.lurk.android.phone.browse.LiveScreen
import io.github.kemurixd.lurk.android.phone.following.FollowingScreen
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.browse.LivePage
import io.github.kemurixd.lurk.feature.browse.TopLiveIntent
import io.github.kemurixd.lurk.feature.browse.TopLiveUiState
import io.github.kemurixd.lurk.feature.common.Feature
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.android.common.ui.R as CommonR

/** Room left at the end of a list, so that its last row scrolls clear of the bar and the filter button. */
private val ROOM_FOR_BOTTOM = 154.dp

/**
 * The phone's pages with the floating tab bar over them. [onOpenStream] is called once for a channel that is pressed.
 * [insets] are the parts of the screen the system draws on.
 */
@Composable
fun PhoneFrame(
    live: TopLiveUiState,
    onIntent: (TopLiveIntent) -> Unit,
    onOpenStream: (Stream) -> Unit,
    modifier: Modifier = Modifier,
    places: PhonePlaces = rememberPhonePlaces(),
    insets: WindowInsets = WindowInsets.safeDrawing,
) {
    val system = insets.asPaddingValues()
    // The bar keeps the distance of the drawings, and more where the system's own buttons need it.
    val below = max(28.dp, system.calculateBottomPadding() + 4.dp)
    val room = PaddingValues(top = system.calculateTopPadding(), bottom = ROOM_FOR_BOTTOM + below)
    val select = { filter: PlatformFilter ->
        onIntent(TopLiveIntent.SelectFilter(filter))
        if (filter != live.filter) places.liveList.requestScrollToItem(0)
    }
    BackHandler(places.place == Place.FOLLOWING) { places.place = Place.BROWSE }
    Box(modifier.fillMaxSize().background(Tokens.color.background)) {
        Page(Place.BROWSE, places) {
            // A tap meant for the page that is coming doesn't open a stream of the one that goes.
            val open = { stream: Stream -> if (places.place == Place.BROWSE) onOpenStream(stream) }
            LiveScreen(live, onIntent, select, open, places.liveList, room)
        }
        Page(Place.FOLLOWING, places) { FollowingScreen(room, onBrowse = { places.place = Place.BROWSE }) }
        Bottom(
            places = places,
            // Without a connection there is nothing to filter.
            filter = live.filter.takeIf { places.place == Place.BROWSE && live.page.canBeFiltered() },
            modifier = Modifier.align(Alignment.BottomCenter).zIndex(2f),
            below = below,
        )
        if (places.filterSheet) {
            FilterSheet(
                selected = live.filter,
                onSelect = {
                    select(it)
                    places.filterSheet = false
                },
                onDismiss = { places.filterSheet = false },
            )
        }
    }
}

private const val CROSS_MILLIS = 150

/** One of the pages. It gives way to the next one by fading, both at the same time. */
@Composable
private fun Page(
    place: Place,
    places: PhonePlaces,
    content: @Composable () -> Unit,
) {
    val isHere = places.place == place
    Fading(isHere, CROSS_MILLIS, CROSS_MILLIS, Modifier.zIndex(if (isHere) 1f else 0f), content)
}

private fun LivePage.canBeFiltered(): Boolean =
    this != LivePage.Offline && this != LivePage.NotResponding(platform = null)

@Composable
private fun Bottom(
    places: PhonePlaces,
    filter: PlatformFilter?,
    below: Dp,
    modifier: Modifier = Modifier,
) {
    val colors = Tokens.color
    // Black under the dark theme, the page's own colour under the light one.
    val shade = if (colors == Tokens.light) colors.background else Color.Black
    Column(
        modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(shade.copy(alpha = 0f), shade.copy(alpha = SHADE))))
            .padding(start = SpaceTokens.Phone.margin, end = SpaceTokens.Phone.margin, top = 10.dp, bottom = below),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.End,
    ) {
        if (filter != null) FilterButton(filter, onClick = { places.filterSheet = true })
        TabBar(
            tabs =
                listOf(
                    TabItem(stringResource(CommonR.string.tab_following), CommonR.drawable.ic_heart),
                    TabItem(stringResource(CommonR.string.tab_browse), CommonR.drawable.ic_grid),
                    TabItem(stringResource(CommonR.string.tab_search), CommonR.drawable.ic_search, Feature.SEARCH),
                ),
            selected = places.place.ordinal,
            onSelect = { places.place = Place.entries[it] },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val SHADE = 0.85f

@Composable
private fun FilterButton(
    filter: PlatformFilter,
    onClick: () -> Unit,
) {
    val colors = Tokens.color
    val name = filter.name()
    val said = stringResource(R.string.filter_label, name)
    val presses = remember { MutableInteractionSource() }
    Row(
        Modifier
            .pressed(presses, Press.BUTTON)
            .heightIn(min = SpaceTokens.Phone.touch)
            .clip(CircleShape)
            .background(colors.surface)
            .border(1.dp, colors.text.copy(alpha = EDGE_ALPHA), CircleShape)
            .clickable(presses, LocalIndication.current, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = said }
            .padding(start = 17.dp, end = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(CommonR.drawable.ic_filter), contentDescription = null, Modifier.size(20.dp), colors.text)
        Text(name, color = colors.text, style = TextTokens.Phone.filter)
    }
}

/** The short name, as it stands on the button. */
@Composable
private fun PlatformFilter.name(): String =
    when (this) {
        PlatformFilter.ALL -> stringResource(CommonR.string.filter_all)
        PlatformFilter.TWITCH -> Platform.TWITCH.label
        PlatformFilter.KICK -> Platform.KICK.label
    }
