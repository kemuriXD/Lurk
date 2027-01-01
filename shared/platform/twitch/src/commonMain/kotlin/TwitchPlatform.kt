package io.github.kemurixd.lurk.platform.twitch

import io.github.kemurixd.lurk.auth.AccountState
import io.github.kemurixd.lurk.auth.SessionRepository
import io.github.kemurixd.lurk.chat.ChatChannel
import io.github.kemurixd.lurk.chat.Heartbeat
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.common.map
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.model.Category
import io.github.kemurixd.lurk.core.model.CategorySort
import io.github.kemurixd.lurk.core.model.Channel
import io.github.kemurixd.lurk.core.model.ChannelRef
import io.github.kemurixd.lurk.core.model.Followed
import io.github.kemurixd.lurk.core.model.Page
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.SearchResults
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.core.network.WebSocketConnector
import io.github.kemurixd.lurk.emotes.NativeEmoteSource
import io.github.kemurixd.lurk.platform.api.BadgeSource
import io.github.kemurixd.lurk.platform.api.Capabilities
import io.github.kemurixd.lurk.platform.api.ChatEndpoints
import io.github.kemurixd.lurk.platform.api.CheermoteSource
import io.github.kemurixd.lurk.platform.api.StreamingPlatform
import io.github.kemurixd.lurk.platform.twitch.account.followed
import io.github.kemurixd.lurk.platform.twitch.assets.TwitchBadgeSource
import io.github.kemurixd.lurk.platform.twitch.assets.TwitchCheermoteSource
import io.github.kemurixd.lurk.platform.twitch.assets.TwitchEmoteSource
import io.github.kemurixd.lurk.platform.twitch.chat.IRC_QUIET
import io.github.kemurixd.lurk.platform.twitch.chat.IrcCredential
import io.github.kemurixd.lurk.platform.twitch.chat.IrcSender
import io.github.kemurixd.lurk.platform.twitch.chat.IrcTransport
import io.github.kemurixd.lurk.platform.twitch.chat.RecentMessagesSource
import io.github.kemurixd.lurk.platform.twitch.discovery.categories
import io.github.kemurixd.lurk.platform.twitch.discovery.channel
import io.github.kemurixd.lurk.platform.twitch.discovery.liveInCategory
import io.github.kemurixd.lurk.platform.twitch.discovery.search
import io.github.kemurixd.lurk.platform.twitch.discovery.topLive
import io.github.kemurixd.lurk.platform.twitch.discovery.withPreviewKey
import io.github.kemurixd.lurk.platform.twitch.discovery.withPreviewKeys
import io.github.kemurixd.lurk.platform.twitch.gql.GqlClient
import io.github.kemurixd.lurk.platform.twitch.notices.EVENTS_QUIET
import io.github.kemurixd.lurk.platform.twitch.notices.TwitchNotices
import io.github.kemurixd.lurk.playback.PlaybackSource
import io.ktor.client.HttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Clock

/** Twitch behind [StreamingPlatform]. Live previews get a cache key from [clock]; see `withPreviewKey`. */
@Suppress("LongParameterList")
class TwitchPlatform(
    private val gql: GqlClient,
    private val sessions: SessionRepository,
    private val http: HttpClient,
    private val connector: WebSocketConnector,
    private val config: StateFlow<RemoteConfig>,
    private val scope: CoroutineScope,
    override val playback: PlaybackSource,
    private val clock: Clock = Clock.System,
    private val heartbeat: Heartbeat = Heartbeat(quietFor = IRC_QUIET),
    private val eventsHeartbeat: Heartbeat = Heartbeat(quietFor = EVENTS_QUIET),
) : StreamingPlatform {
    override val id: Platform = Platform.TWITCH
    override val capabilities =
        Capabilities(
            follows = true,
            followMutation = false,
            chatSend = true,
            chatHistory = true,
            cheermotes = true,
            categorySorts =
                listOf(
                    CategorySort.RECOMMENDED,
                    CategorySort.VIEWERS_HIGH,
                    CategorySort.VIEWERS_LOW,
                    CategorySort.RECENT,
                ),
            categorySortsNeedingSignIn = emptySet(),
            categorySortDefaults = listOf(CategorySort.RECOMMENDED),
        )
    override val nativeEmotes: NativeEmoteSource = TwitchEmoteSource(gql)
    override val badges: BadgeSource = TwitchBadgeSource(gql)
    override val cheermotes: CheermoteSource = TwitchCheermoteSource(gql)

    override suspend fun topLive(cursor: String?): Outcome<Page<Stream>> =
        gql.topLive(cursor).map { it.withPreviewKeys(clock.now()) }

    override suspend fun categories(cursor: String?): Outcome<Page<Category>> = gql.categories(cursor)

    override suspend fun liveInCategory(
        categoryId: String,
        cursor: String?,
        sort: CategorySort,
    ): Outcome<Page<Stream>> = gql.liveInCategory(categoryId, cursor, sort).map { it.withPreviewKeys(clock.now()) }

    override suspend fun search(query: String): Outcome<SearchResults> =
        gql.search(sessions, query).map { it.withPreviewKeys(clock.now()) }

    override suspend fun channel(ref: ChannelRef): Outcome<Channel> =
        gql.channel(sessions, ref).map { it.withPreviewKey(clock.now()) }

    override suspend fun followed(): Outcome<Followed> = gql.followed(sessions).map { it.withPreviewKeys(clock.now()) }

    /** Twitch's web API has no follow mutation we can call. */
    override suspend fun setFollow(
        channel: Channel,
        follow: Boolean,
    ): Outcome<Unit> = Outcome.Failure(LurkError.Unsupported)

    /**
     * The IRC channel is [Channel.chatId]. The sender exists only while signed in at the time of the call. A token
     * Twitch rejects on IRC is reported to the session, so the transport's next connection goes out signed out.
     */
    override suspend fun chat(channel: Channel): ChatEndpoints {
        val login = channel.chatId
        val credential: suspend () -> IrcCredential? = { ircCredential() }
        val sender =
            if (credential() == null) null else IrcSender(connector, config, login, credential, scope)
        val rejected: suspend (String) -> Unit = { sessions.reportUnauthorized(Platform.TWITCH, it) }
        return ChatEndpoints(
            channel = ChatChannel(Platform.TWITCH, channel.id, channel.ref.login),
            transport = IrcTransport(connector, config, login, credential, rejected, heartbeat = heartbeat),
            history = RecentMessagesSource(http, config, login),
            sender = sender,
            notices = TwitchNotices(gql, connector, config, channel.id, clock, eventsHeartbeat),
        )
    }

    /** The token and the account login while signed in, else null. */
    private suspend fun ircCredential(): IrcCredential? {
        val account = (sessions.state(Platform.TWITCH).value as? AccountState.SignedIn)?.account
        val token = account?.let { sessions.token(Platform.TWITCH) }
        return if (account != null && token != null) IrcCredential(token, account.login) else null
    }
}
