package io.github.kemurixd.lurk.apple

import platform.Foundation.NSURL
import kotlin.math.roundToInt
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private const val PLAYER_SCHEME = "lurkhls://"
private const val HTTPS = "https://"
private const val HTTP = "http://"

/** In the place of the host for a playlist that is served without TLS. A real host name has a dot. */
private const val PLAIN = "http/"

private const val MASTER_MARK = "#EXT-X-STREAM-INF"
private const val TARGET = "#EXT-X-TARGETDURATION:"
internal const val PIECE = "#EXTINF:"
internal const val DATE = "#EXT-X-PROGRAM-DATE-TIME:"

/** What the services add about pieces that aren't finished. */
private val announced = listOf("#EXT-X-TWITCH-PREFETCH:", "#EXT-X-PREFETCH:")
private val withPlaylistAddress = listOf("#EXT-X-MEDIA:", "#EXT-X-I-FRAME-STREAM-INF:")
private val withFileAddress =
    listOf("#EXT-X-MAP:", "#EXT-X-KEY:", "#EXT-X-SESSION-KEY:", "#EXT-X-PART:", "#EXT-X-PRELOAD-HINT:")

private val uriAttribute = Regex("(?<=[:,]URI=\")[^\"]*")
private val scheme = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")

/** The name AVPlayer gets for the playlist at [address]. It can't load it itself, so it asks the app's loader. */
internal fun playerAddress(address: String): String =
    when {
        address.startsWith(HTTPS, ignoreCase = true) -> PLAYER_SCHEME + address.drop(HTTPS.length)
        address.startsWith(HTTP, ignoreCase = true) -> PLAYER_SCHEME + PLAIN + address.drop(HTTP.length)
        else -> address
    }

/** The real address behind [playerAddress], or null for any other address. */
internal fun realAddress(address: String): String? {
    if (!address.startsWith(PLAYER_SCHEME, ignoreCase = true)) return null
    val rest = address.drop(PLAYER_SCHEME.length)
    return if (rest.startsWith(PLAIN)) HTTP + rest.drop(PLAIN.length) else HTTPS + rest
}

/**
 * The playlist [text] from [address] as AVPlayer should read it:
 *
 * - Addresses of other playlists get their [playerAddress], so those come through the app too. Everything else gets
 *   its full real address, and AVPlayer loads it straight from the service.
 * - The declared piece length becomes the real one. Both services declare 6 s for pieces of 2 s, and AVPlayer stays
 *   three declared pieces away from live. Measured on devices, that is 8 s behind live in place of 16.
 * - Pieces that are only announced are left out: played, they made the delay grow and streams stop.
 */
internal fun applePlaylist(
    text: String,
    address: String,
): String {
    val lines = text.split('\n')
    val rewrite =
        Rewrite(
            base = NSURL.URLWithString(address),
            master = lines.any { it.startsWith(MASTER_MARK) },
            longest = lines.mapNotNull(::pieceSeconds).maxOrNull(),
        )
    return lines
        .filterNot { line -> announced.any(line::startsWith) }
        .joinToString("\n") { line ->
            if (line.endsWith('\r')) rewrite.line(line.dropLast(1)) + '\r' else rewrite.line(line)
        }
}

/** [longest] is the longest piece in seconds, null without any. */
private class Rewrite(
    private val base: NSURL?,
    private val master: Boolean,
    private val longest: Double?,
) {
    fun line(line: String): String =
        when {
            line.startsWith("#") -> tag(line)
            line.isBlank() -> line
            master -> playerAddress(full(line))
            else -> full(line)
        }

    private fun tag(line: String): String =
        when {
            line.startsWith(TARGET) && longest != null -> TARGET + longest.roundToInt().coerceAtLeast(1)
            withPlaylistAddress.any(line::startsWith) -> line.replace(uriAttribute) { playerAddress(full(it.value)) }
            withFileAddress.any(line::startsWith) -> line.replace(uriAttribute) { full(it.value) }
            else -> line
        }

    /** An address that is full already stays as it is, letter for letter: it may be signed. */
    private fun full(address: String): String =
        if (scheme.containsMatchIn(address)) {
            address
        } else {
            NSURL.URLWithString(address, relativeToURL = base)?.absoluteString ?: address
        }
}

/** The usual length of the pieces in the playlist [text]; null for a master. */
internal fun typicalPiece(text: String): Duration? =
    text
        .lineSequence()
        .mapNotNull(::pieceSeconds)
        .sorted()
        .toList()
        .let { it.getOrNull(it.size / 2)?.seconds }

/**
 * When the newest finished piece of the playlist [text] ended by the stream's own dates; null without one that can be
 * read. A piece without a date follows on the one before it.
 */
internal fun newestEnd(text: String): Instant? {
    var end: Instant? = null
    var length = Duration.ZERO
    for (line in text.lineSequence()) {
        val piece = pieceSeconds(line)
        when {
            line.startsWith(DATE) -> {
                end = Instant.parseOrNull(line.removePrefix(DATE).trim())
            }

            piece != null -> {
                length = piece.seconds
            }

            // Its address closes a piece, and what is said about it may come in any order.
            line.isNotBlank() && !line.startsWith("#") -> {
                end = end?.plus(length)
                length = Duration.ZERO
            }
        }
    }
    return end
}

internal fun pieceSeconds(line: String): Double? =
    line
        .takeIf { it.startsWith(PIECE) }
        ?.removePrefix(PIECE)
        ?.substringBefore(',')
        ?.trim()
        ?.toDoubleOrNull()
        ?.takeIf { it.isFinite() && it >= 0 }
