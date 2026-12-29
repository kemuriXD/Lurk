package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.media.MediaFormat
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.ForwardingMediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import kotlin.test.assertEquals
import kotlin.test.assertSame

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class LurkRenderersFactoryTest {
    private val codec = FakeCodec()

    @Test
    fun theMediaTekDecoderNeverSeesUserData() {
        val adapter = create("OMX.MTK.VIDEO.DECODER.AVC", MimeTypes.VIDEO_H264)
        adapter.getInputBuffer(3)!!.put(SAMPLE.hexToByteArray())
        adapter.queueInputBuffer(3, 0, SAMPLE.length / 2, 40, 1)
        assertEquals("3 0 15 40 1 " + SAMPLE.replaceFirst("0106", "011e"), codec.queued)
    }

    @Test
    fun otherDecodersStayAsTheyAre() {
        assertSame<Any>(codec, create("OMX.qcom.video.decoder.avc", MimeTypes.VIDEO_H264))
        assertSame<Any>(codec, create("OMX.MTK.VIDEO.DECODER.HEVC", MimeTypes.VIDEO_H265))
        assertSame<Any>(codec, create("OMX.google.aac.decoder", MimeTypes.AUDIO_AAC))
    }

    private fun create(
        decoder: String,
        mimeType: String,
    ): MediaCodecAdapter {
        val info = MediaCodecInfo.newInstance(decoder, mimeType, mimeType, null, true, false, true, false, false)
        val format = Format.Builder().setSampleMimeType(mimeType).build()
        val configuration =
            MediaCodecAdapter.Configuration.createForVideoDecoding(
                info,
                MediaFormat(),
                format,
                null,
                null,
            )
        return hidingUserData { codec }.createAdapter(configuration)
    }

    private class FakeCodec : ForwardingMediaCodecAdapter(unused()) {
        private val input = ByteBuffer.allocate(64)
        var queued = ""

        override fun getInputBuffer(index: Int): ByteBuffer = input.apply { clear() }

        override fun queueInputBuffer(
            index: Int,
            offset: Int,
            size: Int,
            presentationTimeUs: Long,
            flags: Int,
        ) {
            queued =
                "$index $offset $size $presentationTimeUs $flags ${input.array().toHexString(offset, offset + size)}"
        }
    }

    private companion object {
        const val SAMPLE = "00000106" + "0502aabb80" + "000001658884"

        fun unused() =
            Proxy.newProxyInstance(
                MediaCodecAdapter::class.java.classLoader,
                arrayOf(MediaCodecAdapter::class.java),
            ) { _, call, _ ->
                error(call.name)
            } as MediaCodecAdapter
    }
}
