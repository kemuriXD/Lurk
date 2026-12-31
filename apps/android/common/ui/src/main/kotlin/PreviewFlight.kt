package io.github.kemurixd.lurk.android.common.ui

import androidx.compose.animation.core.Easing
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.util.lerp
import kotlinx.coroutines.currentCoroutineContext
import kotlin.math.abs

private const val FLIGHT_MILLIS = 320
private const val FADE_MILLIS = 150
private const val NANOS_PER_MILLI = 1_000_000f

/** From where on the page of the stream comes in around the picture. */
private const val PAGE_FROM = 0.6f

/** From here on the page is as good as whole. It is drawn as that a little before it is, and then shows the video. */
private const val WHOLE_FROM = 0.99f

/** On the way back the preview has taken the video's place after this share of the way. */
private const val COVERED_AFTER = 0.3f

/** A list that has just come back may need this many frames until its cards have their places. */
private const val FRAMES_TO_FIND = 3

/** And a slow device, which builds it in pieces, this many until the card has to be where it was expected. */
private const val FRAMES_TO_EXPECT = 12

/** How far the clock goes on in one frame at most. */
private const val LONGEST_STEP = 34f

/** How far on it is at once when it doesn't have to look for its card first. */
private const val HEAD_START = 34f

/** By how many pixels a card may move without being somewhere else. */
private const val SAME_PLACE = 1f

/** Names for tests to find parts of a flight by. */
object FlightTags {
    const val PREVIEW = "flying preview"
}

/**
 * The preview that grows out of its card into the player, and shrinks back into it when the stream is left.
 *
 * It goes by the clock, so a press on the way turns it round from where it is. Without a card to start from or to end
 * in, and with less motion, the player fades where it is. [FlightLayer] draws it and keeps it going.
 *
 * A slow device builds its list in pieces while the picture is on its way back, and takes it away in so many [pieces]
 * once a stream has opened. The whole way takes [millis].
 */
@Suppress("TooManyFunctions") // One for each thing that can happen on the way.
@Stable
class PreviewFlight(
    private val pieces: Int = 0,
    private val millis: Int = FLIGHT_MILLIS,
) {
    /** Whether a stream is open, or on its way to be. */
    var isOpen by mutableStateOf(false)
        private set

    var isFlying by mutableStateOf(false)
        private set

    /** On the way back to the lists. */
    val isReturning: Boolean get() = isFlying && !isOpen

    /** Between card and player. The page then has nothing in the place of the video. To be read in layers only. */
    val isBetween: Boolean get() = isFlying && progress < WHOLE_FROM

    /** Whose preview it is, and its address. */
    var channel by mutableStateOf<Any?>(null)
        private set
    var picture by mutableStateOf<String?>(null)
        private set

    /** Goes up with every stream that is opened anew. */
    var openings by mutableIntStateOf(0)
        private set

    /** How many pieces of the list have been taken away since a stream has opened. */
    var cleared by mutableIntStateOf(0)
        private set

    /** Whether there is a list, seen or not. */
    internal val hasList: Boolean get() = !isOpen || isFlying || cleared < pieces

    /** Goes up each time it sets off or turns round. */
    internal var starts by mutableIntStateOf(0)
        private set

    private var card by mutableStateOf<Rect?>(null)
    private var findCard: () -> Rect? = { null }
    private var expected: Rect? = null

    /** From the card, at 0, to the player, at 1. */
    private var way by mutableFloatStateOf(0f)

    /** How much of it all is there. */
    internal var presence by mutableFloatStateOf(1f)
        private set

    /** How much of the preview lies on the video. */
    internal var cover by mutableFloatStateOf(1f)
        private set

    /** 0 for the lists, 1 for the player. To be read in layers only, like everything that changes on the way. */
    val progress: Float get() = way * presence

    /** How much there is of the page around the picture. It comes when the picture has nearly arrived. */
    internal val page: Float get() = ((way - PAGE_FROM) / (1 - PAGE_FROM)).coerceAtLeast(0f) * presence

    /** How far the corners have straightened. */
    internal val straight: Float get() = way

    /** Where the preview is on its way to or from [video]. */
    internal fun place(video: Rect): Rect = card?.takeIf { way < 1f }?.let { lerp(it, video, way) } ?: video

    /** Grows out of the card at [from]. While a stream is open this does nothing. */
    fun open(
        from: Rect?,
        picture: String?,
        channel: Any? = null,
    ) {
        if (isOpen) return
        val turnsRound = isFlying && channel != null && channel == this.channel
        isOpen = true
        openings++
        cover = 1f
        if (!turnsRound) {
            this.picture = picture
            this.channel = channel
            card = from
            way = if (from == null) 1f else 0f
            presence = if (from == null) 0f else 1f
        }
        setOff()
    }

    /**
     * Shrinks from wherever it is into the card that [to] finds. If there is none, or it goes, the player fades.
     *
     * With the place where the card is [expected] it sets off at once and looks for the card on the way.
     */
    fun close(
        expected: Rect? = null,
        to: () -> Rect?,
    ) {
        if (!isOpen) return
        isOpen = false
        // On the way here the preview lay on the video already.
        if (!isFlying) cover = 0f
        findCard = to
        if (expected != null && way == 1f && presence == 1f) {
            this.expected = expected
            // Already seen in the frame that takes the page away.
            card = expected
            way = 1f - eased(HEAD_START, millis.toFloat())
        }
        setOff()
    }

    /** Another channel is on: what goes back is its preview. */
    fun shows(
        picture: String?,
        channel: Any?,
    ) {
        if (!isOpen || channel == this.channel) return
        this.picture = picture
        this.channel = channel
    }

    /** The stream was open already, or is closed at once. Nothing is shown of the way. */
    fun land(open: Boolean) {
        isOpen = open
        cleared = if (open) pieces else 0
        starts++
        end()
    }

    private fun setOff() {
        isFlying = true
        cleared = 0
        starts++
    }

    private fun end() {
        isFlying = false
        way = if (isOpen) 1f else 0f
        // On the way back the rest stays as it was: the preview may still be drawn once more.
        if (isOpen) presence = 1f
        cover = 1f
        findCard = { null }
        expected = null
    }

    /** Runs until it has arrived. It only sets off once [isReady], when the place of the player is known. */
    internal suspend fun fly(
        hasVideo: Boolean,
        isReady: () -> Boolean,
    ) {
        if (!isFlying) return
        val pace = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        if (isOpen) {
            flyToPlayer(pace, isReady)
        } else {
            if (!hasVideo) cover = 1f
            flyToCard(pace)
        }
        end()
    }

    private suspend fun flyToPlayer(
        pace: Float,
        isReady: () -> Boolean,
    ) {
        if (pace == 0f && card != null && way == 0f) {
            card = null
            way = 1f
            presence = 0f
        }
        // What has set off already doesn't stop for it.
        while (progress == 0f && !isReady()) withFrameNanos {}
        travel(pace, toWay = 1f, toPresence = 1f)
    }

    private suspend fun flyToCard(pace: Float) {
        if (pace == 0f && expected != null) {
            expected = null
            way = 1f
        }
        val hasSetOff = expected != null
        val found = if (pace == 0f) null else expected ?: findCardSoon()
        card = found ?: card
        if (found == null || !travel(pace, toWay = 0f, toPresence = presence, hasSetOff)) {
            travel(pace, toWay = way, toPresence = 0f)
        }
    }

    /** Takes the list away once it can't be seen any more, one piece in each frame. */
    internal suspend fun clear() {
        // The one right after landing has enough to do.
        if (cleared < pieces) withFrameNanos {}
        while (isOpen && !isFlying && cleared < pieces) withFrameNanos { cleared++ }
    }

    private suspend fun findCardSoon(): Rect? {
        repeat(FRAMES_TO_FIND) {
            findCard()?.let { return it }
            withFrameNanos {}
        }
        return findCard()
    }

    /**
     * Goes on to [toWay] and [toPresence]. The clock starts with the next frame, since the one before it has built the
     * pages and may have taken long. For the same reason no frame moves it by more than [LONGEST_STEP]: where one takes
     * longer the picture is late, but doesn't leap. Returns false when the card it is going to is not there any more.
     */
    private suspend fun travel(
        pace: Float,
        toWay: Float,
        toPresence: Float,
        hasSetOff: Boolean = false,
    ): Boolean {
        val fromWay = if (hasSetOff) 1f else way
        val fromPresence = presence
        val fromCover = cover
        val wayMillis = millis * pace * abs(toWay - fromWay)
        // A fade is no movement, so it takes its time with less motion as well.
        val fadeMillis = FADE_MILLIS * abs(toPresence - fromPresence)
        var last = withFrameNanos { it }
        var gone = if (hasSetOff) HEAD_START * pace else 0f
        var faded = 0f
        var frames = 0
        do {
            val isThere =
                withFrameNanos { now ->
                    val step = (now - last) / NANOS_PER_MILLI
                    gone += step.coerceAtMost(LONGEST_STEP)
                    faded += step
                    last = now
                    way = lerp(fromWay, toWay, eased(gone, wayMillis))
                    presence = lerp(fromPresence, toPresence, eased(faded, fadeMillis))
                    if (toWay < fromWay) {
                        val share = (fromWay - way) / fromWay / COVERED_AFTER
                        cover = lerp(fromCover, 1f, share.coerceAtMost(1f))
                    }
                    gone >= wayMillis && faded >= fadeMillis
                }
            if (toWay == 0f && !isThere && !follow(++frames)) return false
        } while (!isThere)
        return true
    }

    /** The card may still sink back into its row, but not go elsewhere. */
    private fun follow(frames: Int): Boolean {
        val before = card
        val now = findCard()
        val isBuiltYet = now != null || expected == null
        if (now != null) expected = null
        return when {
            before == null -> false
            now == null -> !isBuiltYet && frames < FRAMES_TO_EXPECT
            else -> (now.center - before.center).getDistance() <= SAME_PLACE
        }.also { if (it && now != null) card = now }
    }
}

/** Slow at both ends. */
private val Ease = Easing { it * it * (3 - 2 * it) }

private fun eased(
    gone: Float,
    whole: Float,
): Float = if (gone >= whole) 1f else Ease.transform(gone / whole)
