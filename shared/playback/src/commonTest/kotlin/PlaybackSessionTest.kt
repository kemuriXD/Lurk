package io.github.kemurixd.lurk.playback

import io.github.kemurixd.lurk.core.common.LurkError
import io.github.kemurixd.lurk.core.common.Outcome
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.playback.proxy.Route
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class, ExperimentalAtomicApi::class)
class PlaybackSessionTest {
    private val live = fixture("twitch/media-live.m3u8")
    private val cue = fixture("twitch/media-cue.m3u8")
    private val preroll = fixture("twitch/media-stitched-preroll.m3u8")

    @Test
    fun alwaysRoutesMasterAndEveryRefreshViaProxy() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            val session = stream.session
            repeat(5) {
                assertEquals(Outcome.Success(live), session.fetch(MEDIA))
                delay(2.seconds)
            }
            assertEquals(listOf(MASTER) + List(5) { MEDIA }, rig.routes.urlsVia(via(A)))
            assertEquals(emptyList(), rig.routes.urlsVia(Route.Direct))
            assertEquals(ProxyStatus.Active(A.label), session.proxyStatus.value)
            assertEquals(via(A), session.route.value)
            assertEquals(2.seconds, session.typicalSegment.value)
            session.close()
        }

    @Test
    fun midSessionProxyFailureMovesToNext() =
        runTest {
            val rig = Rig(this)
            var mediaOnA = 0
            rig.script { route, url -> if (route == via(A) && url == MEDIA && ++mediaOnA == 6) Reply.Offline else null }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A, B))
            val session = stream.session
            val statuses = record(session.proxyStatus)
            repeat(5) { assertEquals(Outcome.Success(live), session.fetch(MEDIA)) }
            assertEquals(Outcome.Success(live), session.fetch(MEDIA))
            assertEquals(via(B), session.route.value)
            assertEquals(listOf(MEDIA), rig.routes.urlsVia(via(B)))
            assertEquals(Outcome.Success(live), session.fetch(MEDIA))
            assertEquals(listOf(MEDIA, MEDIA), rig.routes.urlsVia(via(B)))
            assertEquals(listOf(MASTER) + List(6) { MEDIA }, rig.routes.urlsVia(via(A)))
            assertEquals(emptyList(), rig.routes.urlsVia(Route.Direct))
            assertEquals(listOf<ProxyStatus>(ProxyStatus.Active(A.label), ProxyStatus.Active(B.label)), statuses)
            session.close()
        }

    @Test
    fun refusedProxyLoginGoesDirectVisibly() =
        runTest {
            val rig = Rig(this)
            rig.script { route, _ -> if (route != Route.Direct) Reply.Status(407) else null }
            val session = rig.resolve(prefs(ProxyMode.ALWAYS, A)).session
            assertEquals(Route.Direct, session.route.value)
            assertEquals(ProxyStatus.Unavailable, session.proxyStatus.value)
            assertEquals(Outcome.Success(live), session.fetch(MEDIA))
            session.close()
        }

    @Test
    fun allProxiesFailGoesDirectVisibly() =
        runTest {
            // Both fail at resolve.
            val atStart = Rig(this)
            atStart.script { route, _ -> if (route != Route.Direct) Reply.Offline else null }
            val first = atStart.resolve(prefs(ProxyMode.ALWAYS, A, B))
            assertEquals(Route.Direct, first.session.route.value)
            assertEquals(ProxyStatus.Unavailable, first.session.proxyStatus.value)
            assertEquals(7, first.variants.size)
            assertEquals(Outcome.Success(live), first.session.fetch(MEDIA))
            assertEquals(listOf(MASTER, MEDIA), atStart.routes.urlsVia(Route.Direct))
            first.session.close()

            // Both fail mid-session.
            val later = Rig(this)
            var proxiesDown = false
            later.script { route, _ -> if (proxiesDown && route != Route.Direct) Reply.Timeout else null }
            val second = later.resolve(prefs(ProxyMode.ALWAYS, A, B))
            val statuses = record(second.session.proxyStatus)
            assertEquals(Outcome.Success(live), second.session.fetch(MEDIA))
            proxiesDown = true
            assertEquals(Outcome.Success(live), second.session.fetch(MEDIA))
            assertEquals(Route.Direct, second.session.route.value)
            assertEquals(ProxyStatus.Unavailable, second.session.proxyStatus.value)
            assertEquals(Outcome.Success(live), second.session.fetch(MEDIA))
            assertEquals(listOf(MEDIA, MEDIA), later.routes.urlsVia(Route.Direct))
            assertEquals(listOf(MEDIA), later.routes.urlsVia(via(B)))
            assertEquals(listOf<ProxyStatus>(ProxyStatus.Active(A.label), ProxyStatus.Unavailable), statuses)
            assertFalse(ProxyStatus.NotUsed in statuses)
            second.session.close()
        }

    @Test
    fun playlist403ReResolves() =
        runTest {
            val rig = Rig(this)
            var forbidden = 0
            rig.script { route, url ->
                val firstMediaOnA = route == via(A) && url == MEDIA && forbidden++ == 0
                if (firstMediaOnA) Reply.Status(403) else null
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            val session = stream.session
            val events = record(session.events)
            assertEquals(Outcome.Failure(LurkError.Http(403)), session.fetch(MEDIA))
            runCurrent() // the re-resolve runs beside the fetch
            assertEquals(2, rig.source.calls)
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER_2)), events)
            assertEquals(listOf(MASTER, MEDIA, MASTER_2), rig.routes.urlsVia(via(A)))
            assertEquals(via(A), session.route.value)
            assertEquals(ProxyStatus.Active(A.label), session.proxyStatus.value)
            assertEquals(Outcome.Success(live), session.fetch(MEDIA))
            session.close()
        }

    @Test
    fun playlist403ReGrantKeepsTheCodecs() =
        runTest {
            val rig = Rig(this)
            var forbidden = 0
            rig.script { route, url ->
                if (route == via(A) && url == MEDIA && forbidden++ == 0) Reply.Status(403) else null
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A).copy(codecs = CodecSupport(hevc = true)))
            assertEquals(Outcome.Failure(LurkError.Http(403)), stream.session.fetch(MEDIA))
            runCurrent()
            assertEquals(2, rig.source.calls)
            assertEquals(List(2) { CodecSupport(hevc = true) }, rig.source.codecsSeen)
            stream.session.close()
        }

    @Test
    fun repeated403DoesNotLoop() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(PlaybackPrefs())
            val session = stream.session
            val events = record(session.events)
            rig.routes.reply = { _, _ -> Reply.Status(403) }
            repeat(60) {
                assertEquals(Outcome.Failure(LurkError.Http(403)), session.fetch(MEDIA))
                delay(2.seconds)
            }
            val reGrants = rig.source.calls - 1
            assertEquals(4, reGrants, "one re-resolve per 30 s over 2 minutes")
            // The initial master, one request per fetch, and one master per re-resolve: no retry loop.
            assertEquals(1 + 60 + reGrants, rig.routes.requests.size)
            assertEquals(emptyList(), events)
            session.close()
        }

    @Test
    fun kickIsNeverInspectedOrProxied() =
        runTest {
            val rig = Rig(this, FakePlaybackSource(Platform.KICK, AdPolicy.UNTOUCHED))
            rig.routes.media = preroll
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A), channel = KICK)
            val session = stream.session
            val states = record(session.adState)
            repeat(150) {
                val text = assertIs<Outcome.Success<String>>(session.fetch(MEDIA)).value
                assertTrue(text.encodeToByteArray().contentEquals(preroll.encodeToByteArray()))
                delay(2.seconds)
            }
            assertEquals(5.minutes.inWholeMilliseconds, currentTime)
            assertEquals(listOf<AdState>(AdState.None), states)
            assertEquals(ProxyStatus.NotUsed, session.proxyStatus.value)
            assertEquals(Route.Direct, session.route.value)
            assertTrue(rig.routes.requests.all { it.route == Route.Direct })
            assertNull(session.typicalSegment.value)
            session.close()
        }

    /** Made up: two new pieces came in one answer, and Kick dated the last a second too early. */
    private fun kickPlaylist(lastDate: String) =
        "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:6\n#EXT-X-MEDIA-SEQUENCE:500\n" +
            "#EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:28.531Z\n#EXTINF:3.000,live\nhttps://pieces.example/500.ts\n" +
            "#EXT-X-PROGRAM-DATE-TIME:$lastDate\n#EXTINF:2.000,live\nhttps://pieces.example/501.ts\n"

    private val misdated = kickPlaylist("2026-11-07T16:20:30.531Z")
    private val rightlyDated = kickPlaylist("2026-11-07T16:20:31.531Z")

    private fun kickSource() = FakePlaybackSource(Platform.KICK, AdPolicy.UNTOUCHED)

    @Test
    fun kicksDatesAreCorrected() =
        runTest {
            val rig = Rig(this, kickSource())
            rig.routes.media = misdated
            val stream = rig.resolve(PlaybackPrefs(), channel = KICK)
            val session = stream.session

            assertEquals(Outcome.Success(rightlyDated), session.fetch(MEDIA))
            assertEquals(Outcome.Success(rig.routes.master), session.fetch(stream.masterUrl), "a master has no dates")

            // The next answer has the mistake in every date, and only the session knows the one before.
            rig.routes.media = LATER
            assertEquals(Outcome.Success(LATER_RIGHT), session.fetch(MEDIA))
            session.close()
        }

    /** What is known about Twitch's ads has the dates of its playlists, so those have to stay. */
    @Test
    fun twitchsPlaylistsStayLetterForLetter() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(PlaybackPrefs())
            for (text in listOf(misdated, misdated.replace("\n", "\r\n"), live, cue, preroll)) {
                rig.routes.media = text
                assertEquals(Outcome.Success(text), stream.session.fetch(MEDIA))
            }
            assertEquals(Outcome.Success(rig.routes.master), stream.session.fetch(stream.masterUrl))
            stream.session.close()
        }

    @Test
    fun aKickPlaylistDoesNotWaitForAnother() =
        runTest {
            val rig = Rig(this, kickSource())
            val gate = CompletableDeferred<Unit>()
            rig.routes.reply = { _, url ->
                if (url == MEDIA) gate.await()
                Reply.Text(if (url == MASTER) rig.routes.master else misdated)
            }
            val session = rig.resolve(PlaybackPrefs(), channel = KICK).session
            val slow = async { session.fetch(MEDIA) }
            val fast = async { session.fetch(MEDIA_480) }
            runCurrent()

            assertFalse(slow.isCompleted)
            assertTrue(fast.isCompleted, "it does not wait for the slow one")
            gate.complete(Unit)
            assertEquals(List(2) { Outcome.Success(rightlyDated) }, awaitAll(slow, fast))
            session.close()
        }

    /** On real threads, because the test's own dispatcher never runs two of them at once. */
    @Test
    fun kicksDatesAreCorrectedForManyFetchesAtOnce() =
        runTest {
            val rig = Rig(this, kickSource(), Dispatchers.Default)
            val session = rig.resolve(PlaybackPrefs(), channel = KICK).session

            suspend fun fetchAll(text: String): List<Outcome<String>> {
                val asked = AtomicInt(0)
                val allAsked = CompletableDeferred<Unit>()
                // The answers come together, so that they are read at the same time.
                rig.routes.reply = { _, _ ->
                    if (asked.incrementAndFetch() == PARALLEL) allAsked.complete(Unit)
                    allAsked.await()
                    Reply.Text(text)
                }
                return withContext(Dispatchers.Default) {
                    List(PARALLEL) { async { session.fetch("$MEDIA?quality=$it") } }.awaitAll()
                }
            }

            assertEquals(List(PARALLEL) { Outcome.Success(rightlyDated) }, fetchAll(misdated))
            // Only right if every playlist before it was remembered.
            assertEquals(List(PARALLEL) { Outcome.Success(LATER_RIGHT) }, fetchAll(LATER))
            session.close()
        }

    @Test
    fun closeStopsTicker() =
        runTest {
            val rig = Rig(this)
            val scope = CoroutineScope(backgroundScope.coroutineContext + Job(backgroundScope.coroutineContext.job))
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A), scope = scope)
            rig.routes.media = cue
            stream.session.fetch(MEDIA)
            runCurrent()
            assertIs<AdState.Avoided>(stream.adState.value)
            // caller scope -> session job -> tracker job -> ticker: the countdown is running.
            assertEquals(1, scope.activeAt(depth = 3), "the ticker runs while the cue lasts")
            val states = record(stream.adState)

            stream.session.close()
            runCurrent()
            assertEquals(0, scope.activeAt(depth = 3), "the ticker is cancelled")
            assertEquals(0, scope.activeChildren())
            val seen = states.size
            advanceTimeBy(2.minutes)
            assertEquals(seen, states.size, "nothing ticks after close")
            assertEquals(AdState.None, stream.adState.value)
            assertTrue(scope.isActive, "the caller's scope is not cancelled")
        }

    @Test
    fun concurrentProxyFailuresFailOverOnce() =
        runTest {
            val rig = Rig(this)
            val gate = CompletableDeferred<Unit>()
            var down = false
            rig.routes.reply = { route, url ->
                if (down && route == via(A)) {
                    gate.await()
                    Reply.Offline
                } else {
                    Reply.Text(rig.routes.serve(url))
                }
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A, B, C))
            val session = stream.session
            val statuses = record(session.proxyStatus)
            down = true
            val fetches = listOf(MEDIA, MEDIA_480).map { url -> async { session.fetch(url) } }
            runCurrent()
            assertEquals(listOf(MASTER, MEDIA, MEDIA_480), rig.routes.urlsVia(via(A)))
            gate.complete(Unit)
            assertEquals(listOf(Outcome.Success(live), Outcome.Success(live)), fetches.awaitAll())
            assertEquals(via(B), session.route.value)
            assertEquals(setOf(MEDIA, MEDIA_480), rig.routes.urlsVia(via(B)).toSet())
            assertEquals(2, rig.routes.urlsVia(via(B)).size)
            assertEquals(emptyList(), rig.routes.urlsVia(via(C)))
            assertEquals(listOf<ProxyStatus>(ProxyStatus.Active(A.label), ProxyStatus.Active(B.label)), statuses)
            session.close()
        }

    @Test
    fun concurrent403sReResolveOnce() =
        runTest {
            val rig = Rig(this)
            val gate = CompletableDeferred<Unit>()
            rig.routes.reply = { _, url ->
                if (url.startsWith("https://video-weaver.example/")) {
                    gate.await()
                    Reply.Status(403)
                } else {
                    Reply.Text(rig.routes.master)
                }
            }
            val stream = rig.resolve(PlaybackPrefs())
            val events = record(stream.session.events)
            val fetches = listOf(MEDIA, MEDIA_480).map { url -> async { stream.session.fetch(url) } }
            runCurrent()
            gate.complete(Unit)
            fetches.awaitAll().forEach { assertEquals(Outcome.Failure(LurkError.Http(403)), it) }
            runCurrent()
            assertEquals(2, rig.source.calls)
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER_2)), events)
            stream.session.close()
        }

    private fun CoroutineScope.activeChildren(): Int = coroutineContext.job.children.count { it.isActive }

    /** Active jobs [depth] levels below this scope's job. */
    private fun CoroutineScope.activeAt(depth: Int): Int {
        var level = sequenceOf(coroutineContext.job)
        repeat(depth) { level = level.flatMap { it.children } }
        return level.count { it.isActive }
    }

    @Test
    fun reResolveToAdFreeGrantSkipsProxy() =
        runTest {
            val rig = Rig(this)
            rig.source.next = { call ->
                Outcome.Success(
                    if (call == 0) {
                        PlaybackGrant(MASTER)
                    } else {
                        PlaybackGrant(
                            MASTER_2,
                            tokenFlags = TokenFlags(subscriber = true, turbo = false, showAds = true),
                        )
                    },
                )
            }
            var forbidden = 0
            rig.script { route, url ->
                val firstMediaOnA = route == via(A) && url == MEDIA && forbidden++ == 0
                if (firstMediaOnA) Reply.Status(403) else null
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            val session = stream.session
            val events = record(session.events)
            assertEquals(Outcome.Failure(LurkError.Http(403)), session.fetch(MEDIA))
            runCurrent()
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER_2)), events)
            assertEquals(Route.Direct, session.route.value)
            assertEquals(ProxyStatus.SkippedAdFree, session.proxyStatus.value)
            assertEquals(listOf(MASTER_2), rig.routes.urlsVia(Route.Direct))
            session.fetch(MEDIA)
            assertEquals(listOf(MASTER_2, MEDIA), rig.routes.urlsVia(Route.Direct))
            session.close()
        }

    @Test
    fun templateMasterFailureReopensOnNextProxy() =
        runTest {
            val rig = Rig(this)
            var templateDown = false
            rig.script { route, _ -> if (templateDown && route == via(TEMPLATE)) Reply.Offline else null }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, TEMPLATE, B))
            val session = stream.session
            val events = record(session.events)
            assertEquals(via(TEMPLATE), session.route.value)
            session.fetch(stream.masterUrl) // served from the resolve
            templateDown = true
            assertEquals(Outcome.Success(rig.routes.master), session.fetch(stream.masterUrl))
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER)), events)
            assertEquals(via(B), session.route.value)
            assertEquals(ProxyStatus.Active(B.label), session.proxyStatus.value)
            // B carries the source's own master, never the template URL.
            assertEquals(listOf(MASTER), rig.routes.urlsVia(via(B)))
            assertEquals(emptyList(), rig.routes.urlsVia(Route.Direct))
            // A stale request for the old template master afterwards is not sent through B either.
            session.fetch(stream.masterUrl)
            assertEquals(listOf(MASTER), rig.routes.urlsVia(via(B)))
            assertNoGrantHeadersToTemplateHost(rig)
            session.close()
        }

    @Test
    fun templateMasterFailureWithNoProxyLeftGoesDirectVisibly() =
        runTest {
            val rig = Rig(this)
            var templateDown = false
            rig.script { route, _ -> if (templateDown && route == via(TEMPLATE)) Reply.Offline else null }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, TEMPLATE))
            val session = stream.session
            val events = record(session.events)
            session.fetch(stream.masterUrl) // served from the resolve
            templateDown = true
            assertEquals(Outcome.Success(rig.routes.master), session.fetch(stream.masterUrl))
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER)), events)
            assertEquals(Route.Direct, session.route.value)
            assertEquals(ProxyStatus.Unavailable, session.proxyStatus.value)
            assertEquals(listOf(MASTER), rig.routes.urlsVia(Route.Direct))
            assertEquals(
                "1",
                rig.routes.requests
                    .last()
                    .headers["X-Test-Header"],
            )
            assertNoGrantHeadersToTemplateHost(rig)
            session.close()
        }

    @Test
    fun templateRelativeMediaGetsNoGrantHeaders() =
        runTest {
            val rig = Rig(this)
            val relativeMaster = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000,RESOLUTION=1280x720\nv1/720p.m3u8\n"
            rig.routes.reply = { _, url -> Reply.Text(if (url.contains("/v1/")) live else relativeMaster) }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, TEMPLATE))
            val mediaUrl = stream.variants.single().url
            assertTrue(mediaUrl.startsWith("https://lol.example/"), mediaUrl)
            assertEquals(Outcome.Success(live), stream.session.fetch(mediaUrl))
            assertEquals(listOf(mediaUrl), rig.routes.urlsVia(Route.Direct))
            assertNoGrantHeadersToTemplateHost(rig)
            stream.session.close()
        }

    @Test
    fun failedTemplateReopenIsNotRepeatedWithinOneFetch() =
        runTest {
            val rig = Rig(this)
            var down = false
            rig.script { route, url -> if (down && (route == via(TEMPLATE) || url == MASTER)) Reply.Offline else null }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, TEMPLATE))
            stream.session.fetch(stream.masterUrl) // served from the resolve
            down = true
            assertEquals(Outcome.Failure(LurkError.Offline), stream.session.fetch(stream.masterUrl))
            assertEquals(2, rig.routes.urlsVia(via(TEMPLATE)).size, "the resolve and this fetch")
            assertEquals(listOf(MASTER), rig.routes.urlsVia(Route.Direct), "one re-open, not one per round")
            stream.session.close()
        }

    @Test
    fun templateHostRequestsTimeOutAfterFiveSeconds() =
        runTest {
            val rig = Rig(this)
            val relativeMaster = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=1000,RESOLUTION=1280x720\nv1/720p.m3u8\n"
            rig.routes.reply = { _, url -> Reply.Text(if (url.contains("/v1/")) live else relativeMaster) }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, TEMPLATE))
            stream.session.fetch(stream.variants.single().url)
            stream.session.fetch(MEDIA)
            val (toTemplate, elsewhere) = rig.routes.requests.partition { it.url.startsWith("https://lol.example/") }
            assertEquals(listOf<Long?>(5_000L, 5_000L), toTemplate.map { it.timeoutMs }, "master and media")
            assertTrue(elsewhere.single().timeoutMs != 5_000L, "the source's own hosts keep the shared timeout")
            stream.session.close()
        }

    @Test
    fun firstMasterFetchIsServedFromTheResolve() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            assertEquals(Outcome.Success(rig.routes.master), stream.session.fetch(stream.masterUrl))
            assertEquals(listOf(MASTER), rig.routes.urlsVia(via(A)), "no second request for the same master")
            stream.session.fetch(stream.masterUrl)
            assertEquals(listOf(MASTER, MASTER), rig.routes.urlsVia(via(A)), "only once")
            stream.session.close()
        }

    @Test
    fun reResolveSurvivesCancelledFetch() =
        runTest {
            val rig = Rig(this)
            val grantGate = CompletableDeferred<Unit>()
            var forbidden = 0
            rig.script { route, url ->
                if (route == via(A) && url == MEDIA &&
                    forbidden++ == 0
                ) {
                    Reply.Status(403)
                } else {
                    null
                }
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            val session = stream.session
            val events = record(session.events)
            rig.source.onGrant = { grantGate.await() }
            val fetching = launch { session.fetch(MEDIA) }
            runCurrent()
            fetching.cancel()
            grantGate.complete(Unit)
            runCurrent()
            assertEquals(2, rig.source.calls)
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER_2)), events)
            assertEquals(via(A), session.route.value)
            session.close()
        }

    @Test
    fun forbiddenReturnsWithoutWaitingForTheGrant() =
        runTest {
            val rig = Rig(this)
            val grantGate = CompletableDeferred<Unit>()
            var forbidden = 0
            rig.script { route, url ->
                if (route == via(A) && url == MEDIA &&
                    forbidden++ == 0
                ) {
                    Reply.Status(403)
                } else {
                    null
                }
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            val session = stream.session
            val events = record(session.events)
            rig.source.onGrant = { grantGate.await() }
            val fetching = async { session.fetch(MEDIA) }
            runCurrent()
            assertTrue(fetching.isCompleted, "the 403 is not held back by the grant")
            assertEquals(Outcome.Failure(LurkError.Http(403)), fetching.await())
            assertEquals(emptyList(), events)
            grantGate.complete(Unit)
            runCurrent()
            assertEquals(listOf<PlaybackEvent>(PlaybackEvent.Reload(MASTER_2)), events)
            session.close()
        }

    @Test
    fun reResolveSurvivesAThrowingGrant() =
        runTest {
            val rig = Rig(this)
            rig.source.next = { call ->
                check(call == 0) { "grant failed unexpectedly" }
                Outcome.Success(PlaybackGrant(MASTER, headers = FakePlaybackSource.HEADERS))
            }
            var forbidden = 0
            rig.script { route, url ->
                if (route == via(A) && url == MEDIA &&
                    forbidden++ == 0
                ) {
                    Reply.Status(403)
                } else {
                    null
                }
            }
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            val session = stream.session
            val events = record(session.events)
            assertEquals(Outcome.Failure(LurkError.Http(403)), session.fetch(MEDIA))
            runCurrent()
            assertEquals(2, rig.source.calls)
            assertEquals(emptyList(), events)
            assertEquals(via(A), session.route.value)
            assertEquals(ProxyStatus.Active(A.label), session.proxyStatus.value)
            assertEquals(Outcome.Success(live), session.fetch(MEDIA))
            session.close()
        }

    @Test
    fun malformedUrlOnTheDirectRouteIsAFailure() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(PlaybackPrefs())
            assertEquals(
                Outcome.Failure(LurkError.Unexpected),
                stream.session.fetch("https://video-weaver.example:99999/v1/playlist/720p60.m3u8"),
            )
            stream.session.close()
        }

    @Test
    fun resolvedMasterIsOnlyServedShortlyAfterTheResolve() =
        runTest {
            val rig = Rig(this)
            val stream = rig.resolve(prefs(ProxyMode.ALWAYS, A))
            delay(11.seconds)
            assertEquals(Outcome.Success(rig.routes.master), stream.session.fetch(stream.masterUrl))
            assertEquals(listOf(MASTER, MASTER), rig.routes.urlsVia(via(A)), "a late first fetch goes live")
            stream.session.close()
        }

    private fun assertNoGrantHeadersToTemplateHost(rig: Rig) {
        val toTemplate = rig.routes.requests.filter { it.url.startsWith("https://lol.example/") }
        assertTrue(toTemplate.isNotEmpty())
        toTemplate.forEach { assertNull(it.headers["X-Test-Header"], it.url) }
    }

    private companion object {
        val TEMPLATE = ProxyEndpoint.UrlTemplate("https://lol.example/live/{channel}?x=1")
        const val PARALLEL = 500

        /** The piece after those in [kickPlaylist], with the mistake before it still in its date. */
        const val LATER =
            "#EXTM3U\n#EXT-X-MEDIA-SEQUENCE:502\n#EXT-X-PROGRAM-DATE-TIME:2026-11-07T16:20:32.531Z\n" +
                "#EXTINF:2.000,live\nhttps://pieces.example/502.ts\n"
        val LATER_RIGHT = LATER.replace("32.531Z", "33.531Z")
    }
}
