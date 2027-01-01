package io.github.kemurixd.lurk.android.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import io.github.kemurixd.lurk.android.common.app.ChatSource
import io.github.kemurixd.lurk.android.common.app.ShownChat
import io.github.kemurixd.lurk.core.model.ChatSettings
import io.github.kemurixd.lurk.feature.chat.ChatConnection
import io.github.kemurixd.lurk.feature.chat.ChatUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.DurationUnit
import kotlin.time.TimeSource

private const val MOST_ROWS = 1_000

/** How often the real chat hands over what came in while it keeps step with a picture. */
private val STEP = 250.milliseconds

/** A chat with made-up people that needs no network. It writes only while it is on screen. */
internal object BusyChat {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val rows = BusyRows()
    private val chat = MutableStateFlow(ChatUiState(connection = ChatConnection.CONNECTED))
    private val running = MutableStateFlow(false)
    private var writing: Job? = null

    val state: StateFlow<ChatUiState> = chat.asStateFlow()
    val isOn: StateFlow<Boolean> = running.asStateFlow()

    var rate = 0
        private set

    fun run(perSecond: Int) {
        rate = perSecond.coerceAtLeast(0)
        running.value = true
        if (writing?.isActive != true) writing = scope.launch { write() }
    }

    fun burst(count: Int) {
        if (count > 0) scope.launch { add(count) }
    }

    fun stop() {
        writing?.cancel()
        running.value = false
        chat.update { it.copy(rows = emptyList()) }
    }

    private suspend fun write() {
        var due = 0.0
        var last = TimeSource.Monotonic.markNow()
        while (true) {
            delay(STEP)
            val passed = last.elapsedNow()
            last = TimeSource.Monotonic.markNow()
            if (chat.subscriptionCount.value == 0) continue
            due += rate * passed.toDouble(DurationUnit.SECONDS)
            val count = due.toInt()
            due -= count
            add(count)
        }
    }

    private fun add(count: Int) {
        if (count == 0) return
        val new = rows.next(count)
        chat.update { it.copy(rows = (it.rows + new).takeLast(MOST_ROWS)) }
    }
}

/** The made-up chat while it is on, and else the [real] one. */
internal class BusyChatSource(
    private val real: ChatSource,
) : ChatSource {
    @Composable
    override fun chat(): ShownChat {
        val isBusy by BusyChat.isOn.collectAsState()
        val made = remember { ShownChat(BusyChat.state, MutableStateFlow(ChatSettings()), onIntent = {}) }
        return if (isBusy) made else real.chat()
    }
}
