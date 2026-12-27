package io.github.kemurixd.lurk.android.common.ui.video

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.os.Build
import android.view.SurfaceControl
import android.view.SurfaceView
import android.window.SurfaceSyncGroup
import androidx.compose.ui.unit.IntSize

/**
 * The view the video is drawn in, with its buffer fixed at the video's own size once that is known. A buffer that
 * follows the view is resized along with it, and the system can then go on scaling to a size the view had only for a
 * moment. With a fixed one, a turn or a move only changes how the buffer is stretched over the view.
 */
internal class VideoSurfaceView(
    context: Context,
) : SurfaceView(context) {
    /** Null while the buffer follows the view. */
    var bufferSize: IntSize? = null
        private set

    @SuppressLint("NewApi") // Holds a group on Android 14 only, see needsResizeSync.
    private val resizeSync = PendingSync<SurfaceSyncGroup> { it.markSyncReady() }

    /** Fixes the buffer at the video's [size], or lets it follow the view while that is null. */
    fun showVideo(size: IntSize?) {
        if (size == bufferSize) return
        bufferSize = size
        if (size == null) holder.setSizeFromLayout() else holder.setFixedSize(size.width, size.height)
    }

    /** Takes the size it is offered. By itself a SurfaceView would be no bigger than its fixed buffer. */
    override fun onMeasure(
        widthMeasureSpec: Int,
        heightMeasureSpec: Int,
    ) = setMeasuredDimension(getDefaultSize(0, widthMeasureSpec), getDefaultSize(0, heightMeasureSpec))

    /**
     * Android 14 can show a resized surface stretched or cut off for good (Google's b/334901521). As Media3's own view
     * does, this makes the window's next frame wait until this view has drawn at its new size.
     */
    override fun onSizeChanged(
        w: Int,
        h: Int,
        oldw: Int,
        oldh: Int,
    ) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (needsResizeSync(Build.VERSION.SDK_INT, Build.FINGERPRINT)) post(::syncResize)
    }

    @SuppressLint("NewApi") // Posted on Android 14 only, see needsResizeSync.
    private fun syncResize() {
        val root = rootSurfaceControl ?: return
        resizeSync.replace { SurfaceSyncGroup("lurk-video-resize").apply { add(root) {} } }
        invalidate()
        root.applyTransactionOnDraw(SurfaceControl.Transaction())
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        resizeSync.release()
    }

    override fun onDetachedFromWindow() {
        resizeSync.release()
        super.onDetachedFromWindow()
    }
}

/** Whether a new size has to wait for the drawing: on Android 14, though not in tests, which draw no surface. */
internal fun needsResizeSync(
    sdkInt: Int,
    fingerprint: String,
): Boolean = sdkInt == Build.VERSION_CODES.UPSIDE_DOWN_CAKE && !fingerprint.equals("robolectric", ignoreCase = true)
