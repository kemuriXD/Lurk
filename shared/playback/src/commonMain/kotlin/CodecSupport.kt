package io.github.kemurixd.lurk.playback

/**
 * Video codecs beyond H.264 that the device can decode in hardware. H.264 is always implied. Twitch uses it to pick
 * renditions; Kick ignores it.
 */
data class CodecSupport(
    val av1: Boolean = false,
    val hevc: Boolean = false,
) {
    companion object {
        val H264_ONLY = CodecSupport()
    }
}
