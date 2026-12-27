package io.github.kemurixd.lurk.android.common.ui

import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.common.spokenViewers

/** What a screen reader says for a whole channel in a list. */
internal val Stream.spoken: String
    get() =
        listOfNotNull(displayName, channel.platform.label, category?.name, spokenViewers(viewers), title)
            .filter { it.isNotBlank() }
            .joinToString()
