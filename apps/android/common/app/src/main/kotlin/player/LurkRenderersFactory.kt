package io.github.kemurixd.lurk.android.common.app.player

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.mediacodec.ForwardingMediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter

/** Media3's own renderers, with [hidingUserData] around their decoders. */
@UnstableApi
internal class LurkRenderersFactory(
    context: Context,
) : DefaultRenderersFactory(context) {
    override fun getCodecAdapterFactory(): MediaCodecAdapter.Factory = hidingUserData(super.getCodecAdapterFactory())
}

/** MediaTek's H.264 decoder. The hang was seen on a Fire TV with an MT8695. */
private const val MEDIATEK_AVC = "OMX.MTK.VIDEO.DECODER.AVC"

/**
 * Some streams carry an encoder's notes with each keyframe. With those MediaTek's decoder can start a filter of its own
 * in the middle of a progressive stream and hang, and then nothing on the device plays video until it is restarted. So
 * this decoder doesn't get to see them. All others are handed out as they are.
 */
@UnstableApi
internal fun hidingUserData(codecs: MediaCodecAdapter.Factory) =
    MediaCodecAdapter.Factory { configuration ->
        val codec = codecs.createAdapter(configuration)
        if (configuration.codecInfo.name == MEDIATEK_AVC) WithoutUserData(codec) else codec
    }

@UnstableApi
private class WithoutUserData(
    codec: MediaCodecAdapter,
) : ForwardingMediaCodecAdapter(codec) {
    override fun queueInputBuffer(
        index: Int,
        offset: Int,
        size: Int,
        presentationTimeUs: Long,
        flags: Int,
    ) {
        getInputBuffer(index)?.hideUserData(offset, offset + size)
        super.queueInputBuffer(index, offset, size, presentationTimeUs, flags)
    }
}
