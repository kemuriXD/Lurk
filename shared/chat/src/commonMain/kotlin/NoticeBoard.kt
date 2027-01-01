package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.MessageKind
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds

private const val MOST_PAID = 10

/** What stands above the chat. The functions say whether that changed. Whoever shows it looks at the time. */
internal class NoticeBoard(
    private val clock: Clock,
) {
    var standing = StandingNotices()
        private set

    fun apply(
        event: ChatEvent.Notice,
        rules: ItemRules,
    ): Boolean =
        change {
            when (event) {
                is ChatEvent.Pinned -> {
                    copy(pin = Pin(event.id, rules.pinned(event.message), event.by, fromNow(event.lasts)))
                }

                is ChatEvent.PinChanged -> {
                    copy(pin = pin?.let { if (it.id == event.id) it.copy(endsAt = fromNow(event.lasts)) else it })
                }

                is ChatEvent.Unpinned -> {
                    copy(pin = pin?.takeIf { event.id != null && event.id != it.id })
                }

                is ChatEvent.PollChanged -> {
                    copy(poll = event.poll)
                }

                is ChatEvent.PredictionChanged -> {
                    copy(prediction = event.prediction)
                }

                is ChatEvent.TrainChanged -> {
                    copy(train = event.train)
                }
            }
        }

    /** Kick's bigger gifts keep their message above the chat for a while. */
    fun add(items: List<ChatItem>): Boolean {
        val pins = items.filter { it.message.kind == MessageKind.KICKS_GIFT }.mapNotNull(::paidPin)
        return pins.isNotEmpty() && change { copy(paid = (paid + pins).distinctBy { it.id }.takeLast(MOST_PAID)) }
    }

    private fun paidPin(item: ChatItem): Pin? {
        val lasts =
            item.message.tags["gift_pinned_time"]
                ?.toLongOrNull()
                ?.nanoseconds ?: Duration.ZERO
        return if (lasts > Duration.ZERO) Pin(item.message.id, item, endsAt = item.message.sentAt + lasts) else null
    }

    /** What [which] is true for was taken down by a moderator. */
    fun removePaid(which: (ChatItem) -> Boolean): Boolean = change { copy(paid = paid.filterNot { which(it.item) }) }

    /** Builds the messages again after the emotes or the highlights have changed. */
    fun rebuild(rules: ItemRules): Boolean =
        change {
            copy(
                pin = pin?.let { it.copy(item = rules.pinned(it.item.message)) },
                paid = paid.map { it.copy(item = rules.item(it.item.message)) },
            )
        }

    private fun fromNow(lasts: Duration?) = lasts?.let { clock.now() + it }

    private inline fun change(next: StandingNotices.() -> StandingNotices): Boolean {
        val before = standing
        standing = before.next()
        return standing != before
    }
}
