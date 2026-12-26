package io.github.kemurixd.lurk.android.common.app.player

/**
 * Pieces of a playlist URL that must never reach another app, a log or an error: Twitch's usher and
 * video-weaver hosts, the test fixtures' edge host, Kick's IVS playback host, the playlist extension, and the signed
 * query's token and signature.
 */
internal val PLAYLIST_MARKERS = listOf("usher", "weaver", "edge.", "live-video.net", "m3u8", "token=", "sig=")

/** The first [PLAYLIST_MARKERS] entry found in [text], or null when there is none. */
internal fun playlistMarkerIn(text: String): String? = PLAYLIST_MARKERS.firstOrNull { it in text }
