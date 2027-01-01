package io.github.kemurixd.lurk.emotes

import io.github.kemurixd.lurk.core.common.DispatcherProvider
import io.github.kemurixd.lurk.core.config.RemoteConfig
import io.github.kemurixd.lurk.core.model.Emote
import io.github.kemurixd.lurk.core.model.EmoteImage
import io.github.kemurixd.lurk.core.model.EmoteProvider
import io.github.kemurixd.lurk.core.model.EmoteScope
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.network.NetworkStatus
import io.github.kemurixd.lurk.core.network.createHttpClient
import io.github.kemurixd.lurk.core.storage.CacheStore
import io.github.kemurixd.lurk.core.storage.db.LurkDatabase
import io.github.kemurixd.lurk.core.testing.readModuleFile
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What a service does with a request: answers with [body], or with an error [status]. */
internal class Answer(
    val body: String = "",
    val status: HttpStatusCode = HttpStatusCode.OK,
)

internal class OnOffNetwork : NetworkStatus {
    override val isOnline = MutableStateFlow(true)
    override val isMetered = MutableStateFlow(false)
}

/** An [EmoteLoader] over the real HTTP client and cache, with made-up services on the test's clock. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EmoteLoaderRig(
    private val test: TestScope,
    providers: Set<EmoteProvider> = setOf(EmoteProvider.SEVENTV),
) {
    private val enabled = providers
    private val io = StandardTestDispatcher(test.testScheduler)
    private val dispatchers =
        object : DispatcherProvider {
            override val io = this@EmoteLoaderRig.io
            override val default = this@EmoteLoaderRig.io
            override val main = this@EmoteLoaderRig.io
        }
    val clock =
        object : Clock {
            override fun now(): Instant = START + test.testScheduler.currentTime.milliseconds
        }
    val cache = CacheStore(LurkDatabase(inMemoryDriver()), dispatchers)
    val config =
        MutableStateFlow(
            Json { ignoreUnknownKeys = true }
                .decodeFromString<RemoteConfig>(readModuleFile("../../config/remote.json")),
        )

    val network = OnOffNetwork()

    /** Answers the requests for the channel's own 7TV set; it may take its time. */
    var channelSet: suspend () -> Answer = { Answer(user("New")) }

    /** When each request for the channel's own set came. */
    val asked = mutableListOf<Duration>()

    /** Every other request. */
    val others = mutableListOf<String>()

    private fun emptyAnswer(url: String) =
        when {
            "cached/emotes/global" in url -> "[]"
            "betterttv" in url -> """{"channelEmotes":[],"sharedEmotes":[]}"""
            "frankerfacez" in url -> """{"sets":{},"default_sets":[]}"""
            else -> """{"id":"global","emotes":[]}"""
        }

    private val engine =
        MockEngine(
            MockEngineConfig().apply {
                dispatcher = io
                addHandler { request ->
                    val answer =
                        if (request.url.host == "7tv.io" && "/users/" in request.url.toString()) {
                            asked += test.testScheduler.currentTime.milliseconds
                            channelSet()
                        } else {
                            others += request.url.toString()
                            Answer(emptyAnswer(request.url.toString()))
                        }
                    respond(answer.body, answer.status)
                }
            },
        )
    private val http = createHttpClient(engine, network = network)
    val registry = EmoteRegistry()
    val loader = loader(registry)

    fun loader(into: EmoteRegistry) =
        EmoteLoader(EmoteApi(http), cache, into, config, clock, native = null, network = network)

    /** The names of the channel's own 7TV emotes as chat has them. */
    val names: List<String>
        get() =
            registry.snapshot.value.sources[EmoteKey(EmoteProvider.SEVENTV, EmoteScope.CHANNEL)]
                .orEmpty()
                .map { it.name }

    fun open(
        loader: EmoteLoader = this.loader,
        channel: EmoteChannel = CHANNEL,
    ) {
        test.backgroundScope.launch { loader.load(channel, enabled, this) }
        wait(0.seconds)
    }

    fun wait(time: Duration) {
        test.advanceTimeBy(time)
        test.runCurrent()
    }

    /** Leaves [names] in the cache, as if they had been fetched [age] ago. */
    suspend fun save(
        vararg names: String,
        age: Duration,
    ) {
        val emotes =
            names.map {
                Emote(it, it, EmoteProvider.SEVENTV, EmoteScope.CHANNEL, listOf(EmoteImage(1, "https://e.example/$it")))
            }
        cache.put(KEY, Json.encodeToString(ListSerializer(Emote.serializer()), emotes), clock.now() - age)
    }

    companion object {
        val START: Instant = Instant.parse("2026-11-07T18:00:00Z")
        val CHANNEL = EmoteChannel(Platform.TWITCH, "1000500")
        const val KEY = "emotes:v1:SEVENTV_CHANNEL:twitch:1000500"

        /** 7TV's answer for a channel whose set holds [names]. */
        fun user(vararg names: String): String {
            val emotes =
                names.joinToString(",") {
                    """{"id":"$it","name":"$it","data":{"id":"$it","name":"$it","host":{"url":"//cdn.example/$it",""" +
                        """"files":[{"name":"1x.webp","width":32,"height":32,"format":"WEBP"}]}}}"""
                }
            return """{"id":"u1","emote_set":{"id":"set1","emotes":[$emotes]}}"""
        }
    }
}
