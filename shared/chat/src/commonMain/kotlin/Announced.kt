package io.github.kemurixd.lurk.chat

/** Knows which poll and which prediction those who watch have been told of. */
internal class Announced {
    private var poll: String? = null
    private var prediction: String? = null

    /** The one in [event] without its results when it is new, else null. */
    fun firstWordOf(event: ChatEvent): ChatEvent? =
        when (event) {
            is ChatEvent.PollChanged -> {
                val new = event.poll?.takeIf { it.id != poll }
                poll = event.poll?.id
                new?.let { ChatEvent.PollChanged(it.withoutResults()) }
            }

            is ChatEvent.PredictionChanged -> {
                val new = event.prediction?.takeIf { it.id != prediction }
                prediction = event.prediction?.id
                new?.let { ChatEvent.PredictionChanged(it.withoutResults()) }
            }

            else -> {
                null
            }
        }
}

internal val ChatEvent.hasResults: Boolean get() = this is ChatEvent.PollChanged || this is ChatEvent.PredictionChanged

internal val ChatEvent.isGone: Boolean
    get() = this == ChatEvent.PollChanged(null) || this == ChatEvent.PredictionChanged(null)
