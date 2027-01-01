package io.github.kemurixd.lurk.apple

/**
 * The video player, written in Swift over AVPlayer. Given to [ApplePlayerEngine.attach], and called on the main thread
 * only.
 */
interface ApplePlayer {
    /**
     * Loads the stream at [address] and plays it, or keeps it paused without [play]. What was loaded before may stay
     * on screen until the new one is ready. Everything the player reports about this stream carries [id].
     *
     * [address] starts with `lurkhls://`, which AVPlayer can't load: its resource loader answers each such address with
     * [ApplePlayerEngine.playlist]. It holds a grant, so it never belongs in a log. [behindLive] is as for
     * [setBehindLive].
     */
    fun load(
        id: Int,
        address: String,
        play: Boolean,
        behindLive: Double?,
    )

    fun play()

    fun pause()

    /** A jump that doesn't get there is reported with [ApplePlayerEngine.onJumpRefused], unless a newer one runs. */
    fun seekToLive()

    /**
     * A jump to exactly [seconds] behind live, by the dates of the stream as the delay is. To live if that can't be
     * had. Otherwise as [seekToLive], which lands up to 2 s nearer or further away each time.
     */
    fun seekBehindLive(seconds: Double)

    /** How many seconds before the playlist's end to play from now on; null leaves it to AVPlayer. */
    fun setBehindLive(seconds: Double?)

    /** Stops at once and forgets the stream, also one that is still loading: no sound may begin after this. */
    fun unload()
}

/**
 * What the player is doing with the stream of a load. Always what it does at that moment, and also after every play and
 * pause that changed nothing.
 */
enum class ApplePlayerState {
    /** It wants to play and can't yet. */
    BUFFERING,
    PLAYING,

    /**
     * The viewer or the system paused it. AVPlayer is also paused before its first play and after an end or a failure;
     * those are not this.
     */
    PAUSED,
    ENDED,

    /** Something could not be loaded; trying again later can help. */
    NETWORK_FAILED,

    /** The stream can't be played as it is. */
    STREAM_FAILED,
}
