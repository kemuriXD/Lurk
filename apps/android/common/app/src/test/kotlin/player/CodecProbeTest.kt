package io.github.kemurixd.lurk.android.common.app.player

import android.app.Application
import android.media.MediaCodecInfo
import android.media.MediaFormat
import io.github.kemurixd.lurk.playback.CodecSupport
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.MediaCodecInfoBuilder
import org.robolectric.shadows.ShadowMediaCodecList
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CodecProbeTest {
    @After
    fun reset() = ShadowMediaCodecList.reset()

    private fun addCodec(
        name: String,
        mime: String,
        hardware: Boolean,
        encoder: Boolean = false,
    ) {
        val capabilities =
            MediaCodecInfoBuilder.CodecCapabilitiesBuilder
                .newBuilder()
                .setMediaFormat(MediaFormat().apply { setString(MediaFormat.KEY_MIME, mime) })
                .setIsEncoder(encoder)
                .setProfileLevels(arrayOf(MediaCodecInfo.CodecProfileLevel()))
                .setColorFormats(intArrayOf(MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible))
                .build()
        ShadowMediaCodecList.addCodec(
            MediaCodecInfoBuilder
                .newBuilder()
                .setName(name)
                .setIsEncoder(encoder)
                .setIsHardwareAccelerated(hardware)
                .setIsSoftwareOnly(!hardware)
                .setCapabilities(capabilities)
                .build(),
        )
    }

    @Test
    fun softwareOnlyHevcIsNotSupported() {
        addCodec("c2.android.hevc.decoder", MediaFormat.MIMETYPE_VIDEO_HEVC, hardware = false)

        assertEquals(CodecSupport.H264_ONLY, CodecProbe.detect())
    }

    @Test
    fun hardwareAv1Supported() {
        addCodec("c2.vendor.av1.decoder", MediaFormat.MIMETYPE_VIDEO_AV1, hardware = true)

        assertEquals(CodecSupport(av1 = true, hevc = false), CodecProbe.detect())
    }

    @Test
    fun hardwareHevcSupported() {
        addCodec("c2.vendor.hevc.decoder", MediaFormat.MIMETYPE_VIDEO_HEVC, hardware = true)

        assertEquals(CodecSupport(av1 = false, hevc = true), CodecProbe.detect())
    }

    @Test
    fun hardwareEncoderIsNotADecoder() {
        addCodec("c2.vendor.hevc.encoder", MediaFormat.MIMETYPE_VIDEO_HEVC, hardware = true, encoder = true)

        assertEquals(CodecSupport.H264_ONLY, CodecProbe.detect())
    }

    @Test
    fun belowApi29IsH264Only() {
        // isHardwareAccelerated arrived in API 29, so older devices never claim AV1 or HEVC.
        addCodec("c2.vendor.av1.decoder", MediaFormat.MIMETYPE_VIDEO_AV1, hardware = true)

        assertEquals(CodecSupport.H264_ONLY, CodecProbe.detect(sdkInt = 28))
    }
}
