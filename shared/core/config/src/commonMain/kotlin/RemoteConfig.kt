package io.github.kemurixd.lurk.core.config

import kotlinx.serialization.Serializable

/** The config schema this build understands. A fetched config with any other version is ignored. */
const val SUPPORTED_SCHEMA = 2

/** Values that change on the platforms' side faster than app releases, served from `config/remote.json`. */
@Serializable
data class RemoteConfig(
    val schemaVersion: Int,
    val twitch: TwitchConfig,
    val kick: KickConfig,
    val emotes: EmoteConfig,
    val archives: ArchiveConfig = ArchiveConfig(),
    val killSwitches: Map<String, Boolean> = emptyMap(),
)

@Serializable
data class TwitchConfig(
    val gqlClientId: String,
    val persistedQueries: Map<String, String>,
    val adCueClasses: List<String>,
    val stitchedAdClasses: List<String>,
    val recentMessagesUrl: String,
    val gqlUrl: String = "https://gql.twitch.tv/gql",
    val usherBase: String = "https://usher.ttvnw.net",
    val ircUrl: String = "wss://irc-ws.chat.twitch.tv:443",
    val eventsUrl: String = "wss://hermes.twitch.tv/v1",
    /**
     * Client IDs for the anonymous browse lists, tried in order: the Android app's, then the TV app's. Twitch's
     * integrity check rejects every paged request on [gqlClientId], and these two page without it.
     */
    val gqlDiscoveryClientIds: List<String> = DEFAULT_DISCOVERY_CLIENT_IDS,
)

private val DEFAULT_DISCOVERY_CLIENT_IDS = listOf("kd1unb4b3q4t58fwlpcbzcbnm76a8fp", "ue6666qo983tsx6so1t0vnawi233wa")

@Serializable
data class KickConfig(
    val apiBase: String,
    val webApiBase: String,
    val realtimeConnectionPath: String,
    val realtimeAuthPath: String,
    val publicChannelTemplates: List<String>,
    val pusherFallback: PusherConfig? = null,
    val realtimeChatConnectionPath: String = "realtime/channels/{channelId}/chat/connection",
    val realtimeChannelAuthPath: String = "realtime/auth/channel",
    val realtimeAcceptedProviders: List<String> = listOf("pusher", "centrifugo"),
    val searchApiBase: String = "https://search.kick.com/api/v1/",
    val siteBase: String = "https://kick.com/",
)

@Serializable
data class PusherConfig(
    val key: String,
    val cluster: String,
)

@Serializable
data class EmoteConfig(
    val bttvZeroWidth: List<String>,
    val sevenTv: SevenTvConfig = SevenTvConfig(),
)

/** 7TV can take most of a minute on a bad day. [hedgeAfterMs] is when a silent request gets a second one beside it. */
@Serializable
data class SevenTvConfig(
    val timeoutMs: Long = 60_000,
    val hedgeAfterMs: Long = 8_000,
    val incident: SevenTvIncident = SevenTvIncident(),
)

/** Set by hand while 7TV has announced trouble. [message] is shown to everybody. */
@Serializable
data class SevenTvIncident(
    val active: Boolean = false,
    val message: String? = null,
)

/** The public chat archives, one for each service. Both answer in the format of rustlog. */
@Serializable
data class ArchiveConfig(
    val twitch: String = "https://logs.ivr.fi",
    val kick: String = "https://logs.cyex.app/kick",
)
