package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.Platform
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What can be chosen about chat in step with the picture. */
internal object ChatTiming {
    /** Whether chat stands still while the viewer has paused. Otherwise it runs on, ahead of the picture. */
    const val STOPS_WHILE_PAUSED = true

    /** Whether the results of a poll wait like messages do. The poll itself doesn't, so that there is time to vote. */
    const val POLL_RESULTS_WAIT = true
}

/**
 * Keeps chat in step with the picture: a message is held until the date on screen has reached its own time. Both come
 * from the service, so the device's clock is never asked. `now` only counts what has passed, on a clock that nobody
 * can set.
 *
 * - While the picture stands still, so does chat. When it jumps, everything up to its new date is due together.
 * - Dates that are wrong are put right by [StreamDates]. Without any, a message waits for [usual].
 * - No message waits for longer than [longest] of moving picture, and no more than [most] are held.
 * - Only messages wait, and the results of polls and predictions. A deletion goes on at once, for what is shown, and
 *   takes what is held with it.
 *
 * Not safe for use from two threads at once.
 */
internal class HoldingStage(
    private val usual: Duration = 8.seconds,
    private val longest: Duration = 60.seconds,
    private val most: Int = 3000,
    private val stopsWhilePaused: Boolean = ChatTiming.STOPS_WHILE_PAUSED,
    private val resultsWait: Boolean = ChatTiming.POLL_RESULTS_WAIT,
) {
    /** [time] is null when neither the message nor anything before it said what time it is. */
    private class Held(
        val event: ChatEvent,
        val time: Instant?,
        val since: Duration,
        val movedBefore: Duration,
    ) {
        val message: ChatMessage? get() = (event as? ChatEvent.Message)?.message
    }

    private class Picture(
        val date: Instant?,
        val motion: Motion,
        val at: Duration,
    )

    private val dates = StreamDates()
    private val held = ArrayDeque<Held>()
    private val ids = HashSet<String>()

    /** The newest poll and prediction that are known to those who watch. */
    private var poll: String? = null
    private var prediction: String? = null
    private var picture: Picture? = null

    /** For how long the picture has moved, up to when [picture] was set. */
    private var moved = Duration.ZERO

    /** Since when the date on screen is further back than it can be. */
    private var fellBack: Duration? = null

    val correction: Duration get() = dates.correction
    val isEmpty: Boolean get() = held.isEmpty()

    fun onReport(
        report: PictureReport,
        now: Duration,
    ) {
        when (report) {
            is PictureReport.Shown -> {
                onPicture(report.date, report.motion, now)
            }

            is PictureReport.Listed -> {
                report.serverTime?.let { dates.onServiceTime(it, now) }
                dates.onListed(report.end, now)
            }

            PictureReport.Gone -> {
                moved = movedBy(now)
                picture = null
                fellBack = null
            }
        }
    }

    /** Takes [events] in and gives those that don't wait. */
    fun offer(
        events: List<ChatEvent>,
        now: Duration,
    ): List<ChatEvent> {
        val atOnce = ArrayList<ChatEvent>()
        for (event in events) {
            when (event) {
                is ChatEvent.Message -> hold(event, now)
                is ChatEvent.Removed -> drop { it.id == event.messageId }
                is ChatEvent.UserCleared -> drop { it.sender?.id == event.userId }
                ChatEvent.ChatCleared -> drop { true }
                else -> Unit
            }
            when {
                event is ChatEvent.Message -> Unit
                event is ChatEvent.PollChanged && resultsWait -> atOnce += listOfNotNull(announced(event, now))
                event is ChatEvent.PredictionChanged && resultsWait -> atOnce += listOfNotNull(announced(event, now))
                else -> atOnce += event
            }
        }
        return atOnce
    }

    /** Holds the votes, and gives the poll without them when it is new. One that is gone goes after its results. */
    private fun announced(
        event: ChatEvent.PollChanged,
        now: Duration,
    ): ChatEvent? {
        val isNew = event.poll != null && event.poll.id != poll
        poll = event.poll?.id
        if (event.poll == null && held.none { it.event is ChatEvent.PollChanged }) return event
        holdResults(event, now)
        return if (isNew) ChatEvent.PollChanged(event.poll.withoutResults()) else null
    }

    private fun announced(
        event: ChatEvent.PredictionChanged,
        now: Duration,
    ): ChatEvent? {
        val isNew = event.prediction != null && event.prediction.id != prediction
        prediction = event.prediction?.id
        if (event.prediction == null && held.none { it.event is ChatEvent.PredictionChanged }) return event
        holdResults(event, now)
        return if (isNew) ChatEvent.PredictionChanged(event.prediction.withoutResults()) else null
    }

    /** They don't say of what time they are, so that is when they came. */
    private fun holdResults(
        event: ChatEvent,
        now: Duration,
    ) {
        held += Held(event, dates.serviceTime(now), now, movedBy(now))
    }

    /** What is to be shown by [now], in the order it came. Everything is given out once. */
    fun due(now: Duration): List<ChatEvent> {
        val result = ArrayList<ChatEvent>()
        val shown = pictureAt(now)
        val movedByNow = movedBy(now)
        val standsStill = picture?.let { !it.runs() } ?: false
        var tooMany = held.size - most
        held.removeAll { item ->
            val isDue =
                when {
                    tooMany-- > 0 -> true
                    shown == null && item.message?.historical == true -> true
                    shown == null || item.time == null -> !standsStill && now - item.since >= usual
                    else -> item.time <= shown || movedByNow - item.movedBefore >= longest
                }
            if (isDue) {
                result += item.event
                item.message?.let { ids -= it.id }
            }
            isDue
        }
        return result
    }

    /** The service's time of what is on screen, with wrong dates put right; null while there is no date. */
    fun pictureAt(now: Duration): Instant? {
        val last = picture ?: return null
        val since =
            when {
                !last.runs() -> Duration.ZERO
                last.motion == Motion.MOVING -> (now - last.at).coerceIn(Duration.ZERO, LONGEST_GUESS)
                else -> now - last.at
            }
        return last.date?.plus(dates.correction + since)
    }

    private fun onPicture(
        date: Instant?,
        motion: Motion,
        now: Duration,
    ) {
        moved = movedBy(now)
        val last = picture
        val goesOn = last?.date?.let { if (last.runs()) it + (now - last.at) else it }
        // A live picture can't go back. After a long pause a player's date can be wrong for half a minute, though.
        val fallsBack =
            date != null && goesOn != null && date < goesOn - FAR_BACK &&
                motion == Motion.MOVING && !(last.motion == Motion.PAUSED && last.runs())
        fellBack = if (fallsBack) fellBack ?: now else null
        val isBelieved = fellBack.let { it == null || now - it >= LONGEST_DOUBT }
        if (isBelieved) fellBack = null
        picture = Picture(if (isBelieved) date else goesOn, motion, now)
    }

    private fun Picture.runs(): Boolean = motion == Motion.MOVING || (motion == Motion.PAUSED && !stopsWhilePaused)

    private fun movedBy(now: Duration): Duration =
        moved + (picture?.takeIf { it.runs() }?.let { now - it.at } ?: Duration.ZERO)

    private fun hold(
        event: ChatEvent.Message,
        now: Duration,
    ) {
        val message = event.message
        if (!ids.add(message.id)) return
        if (!message.historical) dates.onServiceTime(message.sentAt, now)
        held += Held(event, timeOf(event, now), now, movedBy(now))
    }

    /** Kick rounds down to whole seconds. When the message came tells the rest, or a second of chat shows in one go. */
    private fun timeOf(
        event: ChatEvent.Message,
        now: Duration,
    ): Instant? {
        val message = event.message
        val came = dates.serviceTime(now)
        return when {
            message.sentAt == NO_TIME -> came
            message.platform != Platform.KICK || message.historical || came == null -> message.sentAt
            else -> came.coerceIn(message.sentAt, message.sentAt + 1.seconds)
        }
    }

    private fun drop(which: (ChatMessage) -> Boolean) {
        held.removeAll { item ->
            val message = item.message
            (message != null && which(message)).also { if (it) ids -= message!!.id }
        }
    }

    private companion object {
        val FAR_BACK = 10.seconds
        val LONGEST_DOUBT = 40.seconds

        /** The player says once a second where it is. */
        val LONGEST_GUESS = 1500.milliseconds
    }
}
