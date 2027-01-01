package io.github.kemurixd.lurk.chat

import kotlinx.coroutines.CompletableDeferred
import kotlin.time.Duration
import kotlin.time.Instant

/** What reaches the one coroutine that owns a [ChatSession]'s state. */
internal sealed interface SessionInput {
    class Batch(
        val events: List<ChatEvent>,
    ) : SessionInput

    /** The first frame of a connection arrived at [at]. With [fillsGap], a [Missed] follows. */
    class Connected(
        val at: Instant,
        val fillsGap: Boolean,
    ) : SessionInput

    /** The history asked for once connected. Empty when there is none to be had. */
    class Missed(
        val events: List<ChatEvent>,
    ) : SessionInput

    /** The connection dropped; the answer is how long to wait before the next one. */
    class Dropped(
        val retryDelay: CompletableDeferred<Duration>,
    ) : SessionInput

    /** The connection ended without a failure, and the next one comes as soon as it can. */
    data object Reconnecting : SessionInput

    class Picture(
        val report: PictureReport,
    ) : SessionInput

    /** The notices are being asked for. What the chat or the source has said before doesn't count against them. */
    data object AskingForNotices : SessionInput

    class Notices(
        val update: NoticeUpdate,
    ) : SessionInput

    /** The emotes changed; the session reads their current value. */
    data object EmotesChanged : SessionInput

    class Preferences(
        val value: ChatPreferences,
    ) : SessionInput
}
