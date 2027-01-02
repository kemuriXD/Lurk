package io.github.kemurixd.lurk.android.phone.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.chat.ChatPerson
import kotlin.time.Instant

/** What the pages are about. */
@Immutable
internal class PanelSubject(
    val stream: Stream,
    val settings: ChatSettings,
    val now: () -> Instant,
    val person: @Composable () -> ChatPerson?,
)
