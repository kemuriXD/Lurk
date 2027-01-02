package io.github.kemurixd.lurk.android.common.ui.chat.pictures

import android.app.ActivityManager
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import io.github.kemurixd.lurk.android.common.ui.images.firstDecode
import io.github.kemurixd.lurk.android.common.ui.isSlowDevice
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext

private const val MB = 1024 * 1024
private const val AT_ONCE = 6

// Must fit beside the video. An emote takes about 30 KB a frame on a phone, 12 KB on a TV.
private const val SLOW_MEMORY = 24 * MB
private const val SMALL_MEMORY = 48 * MB
private const val USUAL_MEMORY = 80 * MB
private const val SLOW_EACH = 3 * MB / 2
private const val USUAL_EACH = 4 * MB

/** Up to this many megabytes for the whole app count as small. */
private const val SMALL_APP = 192

/** 25 and 50 pictures a second. */
private const val SLOW_MILLIS = 40
private const val USUAL_MILLIS = 20

/** Until a picture that didn't come is asked for again. */
private const val AGAIN_AFTER_MILLIS = 60_000L

/** One picture as it is drawn: another size or look is another one. Sizes are in pixels of the screen. */
internal data class PictureKey(
    val url: String,
    val width: Int,
    val height: Int,
    val look: Look,
)

/** Is told about a picture it has waited for. */
internal fun interface PictureViewer {
    fun onPicture(
        key: PictureKey,
        sheet: Sheet,
    )
}

/** What the pictures may take on this device. */
internal class PictureLimits(
    val inMemory: Int,
    val each: SheetLimits,
    val decodedAtOnce: Int = 2,
) {
    companion object {
        /** A device that is slow usually has little memory too, and the video needs most of it. */
        fun of(context: Context): PictureLimits =
            if (isSlowDevice(context)) {
                PictureLimits(SLOW_MEMORY, SheetLimits(SLOW_EACH, SLOW_MILLIS, onHardware = true), decodedAtOnce = 1)
            } else {
                val activities = context.getSystemService(ActivityManager::class.java)
                val inMemory = if (activities.memoryClass <= SMALL_APP) SMALL_MEMORY else USUAL_MEMORY
                PictureLimits(inMemory, SheetLimits(USUAL_EACH, USUAL_MILLIS, onHardware = true))
            }
    }
}

/**
 * The pictures in chat, emotes and badges alike: loaded, decoded at the size they are drawn, and shared by all lines
 * that show them. For the main thread only, which never waits for any of it.
 */
internal class ChatPictures(
    private val files: suspend (String) -> ByteArray?,
    private val limits: PictureLimits,
    private val decoding: CoroutineDispatcher,
    private val scope: CoroutineScope,
    private val now: () -> Long = SystemClock::elapsedRealtime,
) : ComponentCallbacks2 {
    private class Loading(
        val job: Job,
    ) {
        val viewers = ArrayList<PictureViewer>()
    }

    private val atHand =
        object : LruCache<PictureKey, Sheet>(limits.inMemory) {
            override fun sizeOf(
                key: PictureKey,
                value: Sheet,
            ): Int = value.bytes
        }
    private val loading = HashMap<PictureKey, Loading>()
    private val failed = HashMap<PictureKey, Long>()
    private val turns = Semaphore(AT_ONCE)

    /** What the pictures at hand take in memory. */
    val bytes: Int get() = atHand.size()

    /** Whether it is still on its way. Not any more once it has come, or can't. */
    fun isComing(key: PictureKey): Boolean = key in loading

    /** Returns the picture if it is at hand. If not, [viewer] is told once it is, unless it has left by then. */
    fun watch(
        key: PictureKey,
        viewer: PictureViewer,
    ): Sheet? {
        val sheet = atHand[key]
        val failedAt = failed[key]
        if (sheet == null && (failedAt == null || now() - failedAt >= AGAIN_AFTER_MILLIS)) {
            val waiting = loading.getOrPut(key) { Loading(scope.launch(start = CoroutineStart.LAZY) { load(key) }) }
            waiting.viewers += viewer
            waiting.job.start()
        }
        return sheet
    }

    /** [viewer] doesn't show the picture any more. One that nobody waits for isn't loaded. */
    fun leave(
        key: PictureKey,
        viewer: PictureViewer,
    ) {
        val waiting = loading[key] ?: return
        waiting.viewers -= viewer
        if (waiting.viewers.isEmpty()) {
            loading -= key
            waiting.job.cancel()
        }
    }

    private suspend fun load(key: PictureKey) {
        val sheet = turns.withPermit { fileOf(key.url)?.let { decode(key, it) } }
        // Whoever left it while it was decoded has taken it off the list.
        coroutineContext.ensureActive()
        val viewers = loading.remove(key)?.viewers.orEmpty()
        if (sheet == null) {
            failed[key] = now()
        } else {
            failed -= key
            atHand.put(key, sheet)
            viewers.forEach { it.onPicture(key, sheet) }
        }
    }

    private suspend fun fileOf(url: String): ByteArray? =
        try {
            files(url)
        } catch (_: IOException) {
            null
        }

    private suspend fun decode(
        key: PictureKey,
        file: ByteArray,
    ): Sheet? =
        withContext(decoding) {
            // Whatever is wrong with a file from the internet, chat goes on without it.
            runCatching { framesOf(file)?.let { sheetOf(it, key.width, key.height, key.look, limits.each) } }
                .onFailure { Log.w("ChatPictures", "A picture could not be decoded: ${it::class.simpleName}") }
                .getOrNull()
        }

    override fun onTrimMemory(level: Int) {
        @Suppress("DEPRECATION") // Nothing else tells Android up to 13 apart from a little short of memory.
        val isBadlyShort =
            level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
                level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        if (isBadlyShort) atHand.evictAll() else atHand.trimToSize(limits.inMemory / 2)
    }

    @Deprecated("The system calls it on old versions")
    override fun onLowMemory() = atHand.evictAll()

    override fun onConfigurationChanged(newConfig: Configuration) = Unit

    companion object {
        @Volatile private var ofApp: ChatPictures? = null

        /** One for the whole app, so that two places with chat share what they show. */
        fun of(context: Context): ChatPictures =
            ofApp ?: synchronized(this) { ofApp ?: create(context.applicationContext).also { ofApp = it } }

        private fun create(context: Context): ChatPictures {
            val limits = PictureLimits.of(context)
            val files = PictureFiles(File(context.cacheDir, "chat_pictures"), MOST_ON_DISK)
            return ChatPictures(
                { url ->
                    firstDecode.await()
                    OwnPictures.source?.invoke(url) ?: files.load(url)
                },
                limits,
                // Behind everything else, so that drawing and the video come first.
                Executors.newFixedThreadPool(limits.decodedAtOnce, ::quietThread).asCoroutineDispatcher(),
                CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            ).also(context::registerComponentCallbacks)
        }

        private fun quietThread(work: Runnable): Thread =
            Thread(
                {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
                    work.run()
                },
                "chat-pictures",
            )
    }
}
