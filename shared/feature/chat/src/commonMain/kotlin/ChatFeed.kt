package io.github.kemurixd.lurk.feature.chat

import io.github.kemurixd.lurk.auth.AccountState
import io.github.kemurixd.lurk.auth.SessionRepository
import io.github.kemurixd.lurk.chat.ChatChannel
import io.github.kemurixd.lurk.chat.ChatItem
import io.github.kemurixd.lurk.chat.ChatSession
import io.github.kemurixd.lurk.chat.ChatSessionFactory
import io.github.kemurixd.lurk.chat.ChatSnapshot
import io.github.kemurixd.lurk.chat.ConnectionState
import io.github.kemurixd.lurk.chat.PictureReport
import io.github.kemurixd.lurk.chat.RoomRules
import io.github.kemurixd.lurk.chat.StandingNotices
import io.github.kemurixd.lurk.chat.Tokenizer
import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.common.LurkException
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.Backoff
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.emotes.EmoteChannel
import io.github.kemurixd.lurk.emotes.EmoteLoader
import io.github.kemurixd.lurk.emotes.EmoteRegistry
import io.github.kemurixd.lurk.emotes.seventv.CosmeticsRegistry
import io.github.kemurixd.lurk.emotes.seventv.SevenTvEventClient
import io.github.kemurixd.lurk.platform.api.ChatEndpoints
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** What chat follows of the player: whose stream is open, and whether its picture is at live. */
internal data class Watched(
    val channel: ChannelRef? = null,
    val atLive: Boolean = false,
)

/**
 * The chat of the open stream, one for the whole app. It begins with the stream and ends with it: the stream that
 * opens next waits until everything of the last one has stopped, so the two never mix.
 *
 * Nothing at all happens until somebody collects [state]. When nobody does any more, or the app has left, the
 * connection and everything around it are closed. What had arrived stays, and the gap is filled on return.
 *
 * Everything runs on [DispatcherProvider.default]. An error stays in here: it never reaches the player.
 */
@Suppress("LongParameterList")
internal class ChatFeed(
    private val watched: Flow<Watched>,
    private val pictureOf: (ChannelRef) -> Flow<PictureReport>?,
    private val platforms: List<StreamingPlatform>,
    private val accounts: SessionRepository,
    private val sessions: ChatSessionFactory,
    private val emotes: EmoteServices,
    private val choices: ChatChoices,
    network: NetworkStatus,
    private val dispatchers: DispatcherProvider,
    private val clock: Clock,
    private val scope: CoroutineScope,
) {
    private val shown = MutableStateFlow(ChatUiState())
    val state: StateFlow<ChatUiState> = shown.asStateFlow()

    /** What others may use of the chat that is open. */
    val open = MutableStateFlow<OpenChat?>(null)

    /** Whose messages [personRows] has. */
    val person = MutableStateFlow<ChatAuthor?>(null)
    val personRows = MutableStateFlow<List<ChatRow>>(emptyList())

    private val away = MutableStateFlow(false)

    /** Somebody looks at the chat and the app is there. */
    private val wanted = MutableStateFlow(false)
    private val retrying = Retrying(wanted, network)

    /** Loads the emotes of the open channel. */
    private val loader = MutableStateFlow<EmoteLoader?>(null)

    init {
        scope.launch(dispatchers.default) { noticeWhoLooks() }
        scope.launch(dispatchers.default) {
            watched.map { it.channel }.distinctUntilChanged().collectLatest { channel ->
                loader.value = null
                open.value = null
                shown.value = if (channel == null) ChatUiState() else ChatUiState(channel, connection = JOINING)
                if (channel != null) {
                    retrying.untilItWorks("Chat", lookUpBackoff(), ::sayCantConnect) { follow(channel) }
                }
            }
        }
    }

    /** The app is not on screen any more, or the device goes to sleep. */
    fun appLeft() {
        away.value = true
        wanted.value = false
    }

    fun appReturned() {
        away.value = false
    }

    /** Does nothing while no chat is open. */
    fun reloadEmotes() {
        loader.value?.reload()
    }

    private fun sayCantConnect() = shown.update { it.copy(connection = ChatConnection.CANT_CONNECT) }

    private suspend fun noticeWhoLooks() {
        combine(shown.subscriptionCount.map { it > 0 }, away) { looked, away -> looked to away }
            .distinctUntilChanged()
            .collectLatest { (looked, away) ->
                // A screen that is drawn again is gone for a moment only.
                if (!looked && !away) delay(LOOK_AWAY)
                wanted.value = looked && !away
            }
    }

    /** The chat of [channel] until this is cancelled. Throws when the channel can't be looked up. */
    private suspend fun follow(channel: ChannelRef) {
        val platform = platforms.first { it.id == channel.platform }
        val endpoints = lookUp(platform, channel)
        val login = (accounts.state(channel.platform).value as? AccountState.SignedIn)?.account?.login
        val registry = EmoteRegistry()
        val cosmetics = CosmeticsRegistry()
        val pictures = MutableStateFlow(ChannelPictures())
        val emoteLoader = emotes.loader(registry, platform.nativeEmotes)
        loader.value = emoteLoader
        open.value =
            OpenChat(channel, endpoints.channel.personId) { messages ->
                val builder = RowBuilder(login)
                messages.mapNotNull { message ->
                    val known = registry.snapshot.value
                    val item = ChatItem(message, Tokenizer().tokenize(message, known), null, false, known.generation)
                    builder.row(item, pictures.value, cosmetics.state.value)
                }
            }
        coroutineScope {
            val session =
                sessions.create(
                    channel = endpoints.channel,
                    transport = endpoints.transport,
                    history = endpoints.history,
                    emotes = registry.snapshot,
                    // Waits until they have been read, so that nothing shows that is turned off.
                    preferences = choices.preferences.stateIn(this),
                    selfLogin = login,
                    wanted = wanted,
                    picture = pictureOf(channel),
                    notices = endpoints.notices,
                )
            launch { session.run() }
            launch { loadEmotes(platform, endpoints, emoteLoader, emotes.updates(registry, cosmetics)) }
            launch { loadPictures(platform, endpoints, pictures) }
            val emoteStates =
                combine(emoteLoader.states, emotes.sevenTv.trouble) { states, trouble ->
                    states.toChatEmotes(platform.id, trouble)
                }
            show(channel, session, RowBuilder(login), pictures, cosmetics, emoteStates)
        }
    }

    private suspend fun lookUp(
        platform: StreamingPlatform,
        channel: ChannelRef,
    ): ChatEndpoints =
        when (val found = platform.channel(channel)) {
            is Outcome.Success -> platform.chat(found.value)
            is Outcome.Failure -> throw LurkException(found.error)
        }

    private suspend fun show(
        channel: ChannelRef,
        session: ChatSession,
        builder: RowBuilder,
        pictures: Flow<ChannelPictures>,
        cosmetics: CosmeticsRegistry,
        emotes: Flow<ChatEmotes>,
    ) {
        val atLive = watched.map { it.atLive }.distinctUntilChanged()
        val notices = EndingNotices(clock).of(session.state.map { it.notices })
        val beside =
            combine(atLive, emotes, notices, choices.filter(channel.platform), person, ::Beside)
        combine(session.state, pictures, cosmetics.state, beside) { chat, known, sevenTv, more ->
            ChatUiState(
                channel = channel,
                rows = builder.rows(chat.items, known, sevenTv, more.filter),
                connection = chat.connectionShown(),
                rules = chat.room.toRules(),
                atLive = more.atLive,
                emotes = more.emotes,
                notices = more.notices.toShow(more.filter) { builder.row(it, known, sevenTv) },
            ) to more.person?.let(builder::rowsOf).orEmpty()
        }.collect { (state, theirs) ->
            shown.value = state
            personRows.value = theirs
        }
    }

    private suspend fun whileWanted(block: suspend CoroutineScope.() -> Unit): Nothing =
        wanted.collectLatest { if (it) coroutineScope(block) }

    private suspend fun loadEmotes(
        platform: StreamingPlatform,
        endpoints: ChatEndpoints,
        loader: EmoteLoader,
        updates: SevenTvEventClient,
    ) {
        val userId = endpoints.channel.personId
        val channel = EmoteChannel(platform.id, endpoints.channel.channelId, userId)
        whileWanted {
            if (userId != null) {
                launch { updates.run(platform.id, userId, loader.sevenTvSetId, loader::refreshSevenTv) }
            }
            loader.load(channel, EmoteProvider.entries.toSet(), retryScope = this)
        }
    }

    /** Messages show without these, so they may take their time. */
    private suspend fun loadPictures(
        platform: StreamingPlatform,
        endpoints: ChatEndpoints,
        into: MutableStateFlow<ChannelPictures>,
    ) = coroutineScope {
        val id = endpoints.channel.channelId
        launch {
            retrying.untilItWorks("Loading badges", pictureBackoff()) {
                val badges = platform.badges.load(id)
                into.update { ChannelPictures(badges, it.cheermotes) }
            }
        }
        if (platform.id != Platform.TWITCH) return@coroutineScope
        launch {
            retrying.untilItWorks("Loading cheermotes", pictureBackoff()) {
                val cheermotes = platform.cheermotes.load(id)
                into.update { ChannelPictures(it.badges, cheermotes) }
            }
        }
    }

    private companion object {
        val JOINING = ChatConnection.JOINING
        val LOOK_AWAY = 5.seconds

        fun lookUpBackoff() = Backoff(base = 1.seconds, max = 30.seconds)

        fun pictureBackoff() = Backoff(base = 2.seconds, max = 5.minutes)
    }
}

/**
 * The chat of [ref]. [userId] is the number of the person whose channel it is, when it is known. [rowsOf] draws
 * messages from elsewhere like those of this chat.
 */
internal class OpenChat(
    val ref: ChannelRef,
    val userId: String?,
    val rowsOf: (List<ChatMessage>) -> List<ChatRow>,
)

/** Only Twitch counts channels and people alike. */
private val ChatChannel.personId: String? get() = if (platform == Platform.TWITCH) channelId else userId

/** What chat shows besides its messages, and what decides about it. */
private class Beside(
    val atLive: Boolean,
    val emotes: ChatEmotes,
    val notices: StandingNotices,
    val filter: ChatFilter,
    val person: ChatAuthor?,
)

private fun ChatSnapshot.connectionShown(): ChatConnection =
    when (connection) {
        ConnectionState.CONNECTING -> ChatConnection.JOINING
        ConnectionState.CONNECTED -> ChatConnection.CONNECTED
        ConnectionState.RECONNECTING -> ChatConnection.RECONNECTING
    }

private fun RoomRules.toRules() = ChatRules(slowSeconds, followersOnlyMinutes, emotesOnly, subscribersOnly)
