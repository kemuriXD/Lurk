package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.ChatUser
import io.github.kemurixd.lurk.core.model.Platform
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Chat around a pause by the viewer, with a message every half second and a look every quarter. The picture is 8 s
 * behind, and the player says once a second where it is. Around a change of what it does, it repeats its last date.
 */
class ChatDuringAPauseTest {
    private val stage = HoldingStage()
    private val shown = ArrayList<Pair<Double, Double>>()
    private var now = 0.0
    private var sent = 0
    private var date = 0.0

    private fun at(second: Double) = Instant.fromEpochMilliseconds(1_800_000_000_000) + second.seconds

    private fun report(motion: Motion) = stage.onReport(PictureReport.Shown(at(date), motion), now.seconds)

    /** [behind] is null while the player doesn't say where it is. */
    private fun pass(
        seconds: Double,
        behind: Double? = null,
    ) {
        repeat((seconds * 4).toInt()) { step ->
            now += 0.25
            while (sent * 0.5 <= now - 0.1) {
                val time = sent++ * 0.5
                val user = ChatUser("u", "u", "u")
                val message = ChatMessage("$time", Platform.TWITCH, "c", user, "hi", at(time))
                stage.offer(listOf(ChatEvent.Message(message)), now.seconds)
            }
            if (behind != null && step % 4 == 3) {
                date = now - behind
                report(Motion.MOVING)
            }
            stage.due(now.seconds).forEach { shown += now to (it as ChatEvent.Message).message.id.toDouble() }
        }
    }

    private fun start() {
        date = -8.0
        report(Motion.MOVING)
        pass(20.0, behind = 8.0)
    }

    /** How long each message from [from] on was shown after it was sent. */
    private fun waits(from: Double) = shown.filter { it.first > from }.map { it.first - it.second }

    private fun longestSilence(from: Double) =
        shown.map { it.first }.filter { it >= from }.let { times ->
            (times + now).zipWithNext { a, b -> b - a }.max()
        }

    private fun assertInStep(
        from: Double,
        upTo: Double = 8.5,
    ) {
        val waits = waits(from)
        assertTrue(waits.isNotEmpty() && waits.all { it in 8.0..upTo }, "waits after $from: $waits")
    }

    private fun assertEachOnceInOrder() {
        val times = shown.map { it.second }
        assertEquals(List(times.size) { it * 0.5 }, times)
    }

    @Test
    fun itRunsOnAtItsPace() {
        start()
        // Most of a second after the player last said where it is.
        pass(0.75)
        report(Motion.PAUSED)
        pass(600.0)
        assertInStep(from = 10.0)
        assertTrue(longestSilence(from = 10.0) <= 0.75, "${longestSilence(10.0)}")
        assertEachOnceInOrder()
    }

    /** As on Android: it plays at once, and says where a second later. */
    @Test
    fun playChangesNothingWhenThePictureComesBackToTheSameDistance() {
        start()
        repeat(5) {
            report(Motion.PAUSED)
            pass(1.5)
            report(Motion.MOVING)
            pass(1.0)
            pass(3.0, behind = 8.0)
        }
        assertInStep(from = 10.0)
        assertEachOnceInOrder()
    }

    /** As on Apple TV, which loads the stream again. */
    @Test
    fun theLoadAfterPlayHoldsNothingBack() {
        start()
        report(Motion.PAUSED)
        pass(120.0)
        report(Motion.LOADING)
        pass(4.0)
        report(Motion.MOVING)
        pass(0.5)
        pass(20.0, behind = 8.0)
        assertInStep(from = 10.0)
        assertEachOnceInOrder()
    }

    @Test
    fun aPictureThatComesBackFurtherBehindSlowsChatInsteadOfStoppingIt() {
        start()
        report(Motion.PAUSED)
        pass(15.0)
        report(Motion.LOADING)
        pass(0.25)
        val play = now
        pass(30.0, behind = 10.0)
        assertTrue(longestSilence(from = play - 1) <= 1.25, "${longestSilence(play - 1)}")
        // Two seconds are made up for in four.
        assertTrue(waits(from = play + 6).all { it in 10.0..10.5 }, "${waits(play + 6)}")
        assertEachOnceInOrder()
    }

    @Test
    fun aPictureThatComesBackNearerToLiveTakesChatWithIt() {
        start()
        report(Motion.PAUSED)
        pass(15.0)
        report(Motion.MOVING)
        val play = now
        pass(20.0, behind = 6.0)
        assertTrue(waits(from = play + 1.1).all { it in 6.0..6.5 }, "${waits(play + 1.1)}")
        assertEachOnceInOrder()
    }

    /** The player of Apple TV can be wrong about its date for half a minute after a long pause. */
    @Test
    fun aDateFarBackAfterAPauseIsNotBelieved() {
        start()
        report(Motion.PAUSED)
        pass(40.0)
        report(Motion.MOVING)
        pass(25.0, behind = 48.0)
        pass(20.0, behind = 8.0)
        assertInStep(from = 10.0)
        assertEachOnceInOrder()
    }

    @Test
    fun aDateThatStaysFarBackAfterAPauseNeverSilencesChat() {
        start()
        report(Motion.PAUSED)
        pass(40.0)
        report(Motion.MOVING)
        pass(300.0, behind = 30.0)
        assertTrue(longestSilence(from = 20.0) <= 1.25, "${longestSilence(20.0)}")
        assertTrue(waits(from = now - 60).all { it in 30.0..30.5 })
        assertEachOnceInOrder()
    }

    @Test
    fun aStallRightAfterPlayHoldsChatWithThePicture() {
        start()
        report(Motion.PAUSED)
        pass(15.0)
        report(Motion.MOVING)
        pass(2.0, behind = 8.0)
        report(Motion.LOADING)
        val stall = now
        pass(5.0)
        assertEquals(emptyList(), waits(from = stall + 0.3))
        report(Motion.MOVING)
        pass(20.0, behind = 13.0)
        assertTrue(waits(from = stall + 6).all { it in 13.0..13.5 }, "${waits(stall + 6)}")
        assertEachOnceInOrder()
    }

    @Test
    fun aPauseDuringAStallLetsChatGoOn() {
        start()
        report(Motion.LOADING)
        pass(3.0)
        report(Motion.PAUSED)
        val pause = now
        pass(20.0)
        assertTrue(longestSilence(from = pause) <= 0.75)
        assertEachOnceInOrder()
    }
}
