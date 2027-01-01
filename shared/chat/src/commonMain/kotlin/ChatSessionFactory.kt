package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.common.DeviceTime
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.network.AlwaysOnline
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.emotes.EmoteSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** Builds one [ChatSession] per open channel, sharing the stateless collaborators. */
class ChatSessionFactory(
    private val tokenizer: Tokenizer,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    private val network: NetworkStatus = AlwaysOnline,
    private val time: TimeSource = DeviceTime,
) {
    @Suppress("LongParameterList")
    fun create(
        channel: ChatChannel,
        transport: ChatTransport,
        history: ChatHistorySource?,
        emotes: StateFlow<EmoteSnapshot>,
        preferences: StateFlow<ChatPreferences>,
        selfLogin: String?,
        wanted: StateFlow<Boolean> = MutableStateFlow(true),
        picture: Flow<PictureReport>? = null,
        notices: NoticeSource? = null,
    ): ChatSession =
        ChatSession(
            channel = channel,
            transport = transport,
            history = history,
            emotes = emotes,
            preferences = preferences,
            selfLogin = selfLogin,
            tokenizer = tokenizer,
            dispatchers = dispatchers,
            clock = clock,
            wanted = wanted,
            network = network,
            picture = picture,
            time = time,
            notices = notices,
            // Kick's messages say only their second. When they came tells the rest, so they can't lie about first.
            batchInterval = if (picture == null) 1.seconds else 250.milliseconds,
        )
}
