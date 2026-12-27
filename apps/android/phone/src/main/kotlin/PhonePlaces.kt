package io.github.kemurixd.lurk.android.phone

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

internal enum class Place { FOLLOWING, BROWSE }

/**
 * Where the viewer is on the phone: the chosen tab, an open sheet and how far the live list is scrolled. It lives
 * above the pages, so that leaving a page and coming back finds it as it was.
 */
@Stable
class PhonePlaces internal constructor(
    place: MutableState<Place>,
    filterSheet: MutableState<Boolean>,
    internal val liveList: LazyListState,
) {
    internal var place by place
    internal var filterSheet by filterSheet

    /** Back to the start, as if the app had just been opened. */
    internal fun startOver() {
        place = Place.BROWSE
        filterSheet = false
        liveList.requestScrollToItem(0)
    }
}

@Composable
fun rememberPhonePlaces(): PhonePlaces {
    val place = rememberSaveable { mutableStateOf(Place.BROWSE) }
    val filterSheet = rememberSaveable { mutableStateOf(false) }
    val liveList = rememberLazyListState()
    return remember(place, filterSheet, liveList) { PhonePlaces(place, filterSheet, liveList) }
}
