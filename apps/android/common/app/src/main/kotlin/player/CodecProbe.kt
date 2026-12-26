package io.github.kemurixd.lurk.android.common.app.player

import android.annotation.SuppressLint
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import io.github.kemurixd.lurk.playback.CodecSupport

/**
 * Which codecs beyond H.264 the device decodes in hardware, for the grant's `supported_codecs`. A software AV1 or HEVC
 * decoder doesn't count: it can't keep up with live 1080p60 on most phones. Below API 29 the platform can't tell
 * hardware from software, so those devices get H.264 only.
 */
object CodecProbe {
    /** [sdkInt] is the device's API level; tests pass an older one. */
    @SuppressLint("NewApi") // isHardwareAccelerated is only read when sdkInt is 29 or more.
    fun detect(sdkInt: Int = Build.VERSION.SDK_INT): CodecSupport {
        if (sdkInt < Build.VERSION_CODES.Q) return CodecSupport.H264_ONLY
        val hardware =
            MediaCodecList(MediaCodecList.REGULAR_CODECS)
                .codecInfos
                .filter { !it.isEncoder && it.isHardwareAccelerated }
        return CodecSupport(
            av1 = hardware.decodes(MediaFormat.MIMETYPE_VIDEO_AV1),
            hevc = hardware.decodes(MediaFormat.MIMETYPE_VIDEO_HEVC),
        )
    }

    private fun List<MediaCodecInfo>.decodes(mime: String): Boolean =
        any { info -> info.supportedTypes.any { it.equals(mime, ignoreCase = true) } }
}
