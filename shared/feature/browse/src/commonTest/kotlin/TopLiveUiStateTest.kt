package io.github.kemurixd.lurk.feature.browse

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.feature.common.PlatformFilter
import io.github.kemurixd.lurk.feature.common.PlatformSlice
import kotlin.test.Test
import kotlin.test.assertEquals

class TopLiveUiStateTest {
    @Test
    fun platformsPutsEverythingAboutAPlatformInOneEntry() {
        val state =
            state(
                slices =
                    mapOf(
                        Platform.TWITCH to PlatformSlice.Loaded(Unit),
                        Platform.KICK to PlatformSlice.Failed(LurkError.Timeout),
                    ),
                loadMoreErrors = mapOf(Platform.TWITCH to LurkError.Offline),
                retrying = setOf(Platform.KICK),
            )

        assertEquals(
            listOf(
                TopLivePlatform(Platform.TWITCH, PlatformSlice.Loaded(Unit), LurkError.Offline, retrying = false),
                TopLivePlatform(Platform.KICK, PlatformSlice.Failed(LurkError.Timeout), null, retrying = true),
            ),
            state.platforms,
        )
    }

    @Test
    fun platformsLeavesOutAPlatformTheFilterHides() {
        val state = state(slices = mapOf(Platform.KICK to PlatformSlice.Loading))

        assertEquals(listOf(Platform.KICK), state.platforms.map { it.platform })
    }

    private fun state(
        slices: Map<Platform, PlatformSlice<Unit>>,
        loadMoreErrors: Map<Platform, LurkError> = emptyMap(),
        retrying: Set<Platform> = emptySet(),
    ) = TopLiveUiState(
        filter = PlatformFilter.ALL,
        streams = emptyList(),
        slices = slices,
        canLoadMore = false,
        loadingMore = false,
        loadMoreErrors = loadMoreErrors,
        retrying = retrying,
        page = LivePage.Loading,
    )
}
