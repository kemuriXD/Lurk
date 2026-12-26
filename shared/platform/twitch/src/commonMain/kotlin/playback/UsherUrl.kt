package io.github.kemurixd.lurk.platform.twitch.playback

import io.github.kemurixd.lurk.playback.CodecSupport
import io.ktor.http.URLBuilder
import io.ktor.http.appendPathSegments
import kotlin.random.Random

/** Exclusive bound of the `p` cache buster the web player adds. */
private const val CACHE_BUSTER_BOUND = 10_000_000

/**
 * The master playlist URL for [login] on usher, signed with [token] and asking for the web player's renditions in
 * the codecs [codecs] allows.
 */
internal fun usherUrl(
    usherBase: String,
    login: String,
    token: PlaybackToken,
    random: Random,
    codecs: CodecSupport,
): String =
    URLBuilder(usherBase)
        .apply {
            appendPathSegments("api", "channel", "hls", "$login.m3u8")
            parameters.append("sig", token.signature)
            parameters.append("token", token.value)
            parameters.append("allow_source", "true")
            parameters.append("allow_audio_only", "true")
            parameters.append("fast_bread", "true")
            parameters.append("playlist_include_framerate", "true")
            parameters.append("player_backend", "mediaplayer")
            parameters.append("supported_codecs", supportedCodecs(codecs))
            parameters.append("p", random.nextInt(CACHE_BUSTER_BOUND).toString())
        }.buildString()

/** Usher's `supported_codecs` list, best codec first. H.264 is always there. */
private fun supportedCodecs(codecs: CodecSupport): String =
    listOfNotNull("av01".takeIf { codecs.av1 }, "hevc".takeIf { codecs.hevc }, "h264").joinToString(",")
