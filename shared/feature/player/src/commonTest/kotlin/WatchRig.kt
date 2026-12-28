package io.github.kemurixd.lurk.feature.player

import androidx.lifecycle.ViewModelStore
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Stream
import io.github.kemurixd.lurk.feature.testing.FakeStreamingPlatform
import io.github.kemurixd.lurk.feature.testing.testChannel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The watching screen's logic over a real [NowPlaying]; [player] drives the engine. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WatchRig(
    private val test: TestScope,
    store: ViewModelStore,
    controlsStay: () -> Duration = { 3.seconds },
) {
    val player = PlayerRig(test)
    val twitch = FakeStreamingPlatform(Platform.TWITCH)
    val kick = FakeStreamingPlatform(Platform.KICK)

    /** Remembers its last list, like the source an app would give. */
    val others = MutableSharedFlow<List<Stream>>(replay = 1)
    val model =
        WatchViewModel(
            player.nowPlaying,
            listOf(twitch, kick),
            others,
            controlsStay,
            player.dispatchers,
            test.testScheduler.timeSource,
        ).also { store.put("watch", it) }

    val ui: WatchUiState get() = model.state.value
    val start: StartOptions get() = player.lastStart()

    fun send(vararg intents: WatchIntent) {
        intents.forEach(model::onIntent)
        test.runCurrent()
    }

    fun open(stream: Stream = PlayerRig.STREAM) = send(WatchIntent.Open(stream))

    fun watch(stream: Stream = PlayerRig.STREAM) {
        open(stream)
        player.emit(EngineState.Playing)
    }

    /** The viewer pauses and the engine follows. */
    fun pause() {
        send(WatchIntent.PlayPause)
        player.emit(EngineState.Paused)
    }

    fun fail() = player.emit(EngineState.Failed(EngineError.Source))

    fun look(): Job = test.backgroundScope.launch { model.state.collect {} }.also { test.runCurrent() }

    fun offer(vararg streams: Stream) {
        assertTrue(others.tryEmit(streams.toList()))
        test.runCurrent()
    }

    fun offered(): List<String> = ui.switchTo.map { it.channel.login }

    fun answer(live: Stream?) {
        twitch.channel = { Outcome.Success(testChannel(it.platform, it.login, live = live)) }
    }
}
