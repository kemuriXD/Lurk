package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.DeviceTime
import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.config.SevenTvConfig
import io.github.kemurixd.lurk.core.config.SevenTvIncident
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** 7TV doesn't answer, or it was [announced] that it has trouble, with a [message] for everybody if there is one. */
data class SevenTvTrouble(
    val announced: Boolean,
    val message: String?,
)

/**
 * Whether 7TV works, for all channels together. After [FAILURES] failures in a row, or when an incident is announced
 * in the remote config, it counts as down: then nobody asks twice or retries on their own, and only one request every
 * 3 to 5 minutes goes out to see whether it is back. Any answer ends that.
 *
 * Without [remote] the built-in values apply.
 */
class SevenTvHealth(
    private val remote: StateFlow<RemoteConfig>? = null,
    private val time: TimeSource = DeviceTime,
) {
    private data class State(
        val failures: Int = 0,
        /** The incident during which it answered after all. */
        val answeredIn: SevenTvIncident? = null,
        val nextProbe: TimeMark? = null,
    )

    private val state = MutableStateFlow(State())

    internal val config: SevenTvConfig get() = remote?.value.sevenTv()

    val isDown: Boolean get() = isDown(config.incident, state.value)

    /** Null while all is well. An announced incident is said for as long as it is announced, also when 7TV answers. */
    val trouble: Flow<SevenTvTrouble?> =
        combine(remote ?: flowOf(null), state) { remote, state ->
            val incident = remote.sevenTv().incident
            when {
                incident.active -> SevenTvTrouble(announced = true, incident.message)
                isDown(incident, state) -> SevenTvTrouble(announced = false, message = null)
                else -> null
            }
        }.distinctUntilChanged()

    private val down: Flow<Boolean> =
        combine(remote ?: flowOf(null), state) { remote, state -> isDown(remote.sevenTv().incident, state) }

    fun worked() {
        state.value = State(answeredIn = config.incident)
    }

    /** Only what the service itself does wrong counts, never the network of this device. */
    fun failed(error: LurkError) {
        val isItsFault = error == LurkError.Timeout || (error is LurkError.Http && error.code >= SERVER_ERRORS)
        if (isItsFault) state.update { it.copy(failures = it.failures + 1) }
    }

    /** Returns false once 7TV isn't down, or true when it is this caller's turn to see whether it is back. */
    internal suspend fun awaitTurn(): Boolean {
        while (isDown) {
            val due = state.updateAndGet { it.copy(nextProbe = it.nextProbe ?: soon()) }.nextProbe ?: continue
            val isBack = withTimeoutOrNull(-due.elapsedNow()) { down.first { !it } } != null
            if (!isBack && takeTurn(due)) return true
        }
        return false
    }

    /** False when somebody else took the turn that was [due]. */
    private fun takeTurn(due: TimeMark): Boolean {
        val now = state.value
        return now.nextProbe == due && state.compareAndSet(now, now.copy(nextProbe = soon()))
    }

    private fun soon(): TimeMark = time.markNow() + PROBE_AFTER + PROBE_SPREAD * Random.nextDouble()

    private fun isDown(
        incident: SevenTvIncident,
        state: State,
    ) = state.failures >= FAILURES || (incident.active && incident != state.answeredIn)

    private fun RemoteConfig?.sevenTv(): SevenTvConfig = this?.emotes?.sevenTv ?: SevenTvConfig()

    private companion object {
        const val FAILURES = 4
        const val SERVER_ERRORS = 500
        val PROBE_AFTER = 3.minutes
        val PROBE_SPREAD = 2.minutes
    }
}
