package io.github.kemurixd.lurk.chat

import io.github.kemurixd.lurk.core.model.ChatMessage
import io.github.kemurixd.lurk.core.model.ChatUser
import io.github.kemurixd.lurk.core.model.Platform
import io.github.kemurixd.lurk.core.model.Prediction
import io.github.kemurixd.lurk.core.model.PredictionOutcome
import io.github.kemurixd.lurk.core.model.PredictionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * Times are seconds since the stream was opened. The service's clock shows [at], and the device only counts what has
 * passed.
 */
class HoldingStageTest {
    private val stage = HoldingStage()

    private fun at(second: Double) = Instant.fromEpochMilliseconds(1_800_000_000_000) + second.seconds

    private fun message(
        id: String,
        sent: Double,
        user: String = "u",
        historical: Boolean = false,
        platform: Platform = Platform.TWITCH,
    ) = ChatEvent.Message(
        ChatMessage(id, platform, "c", ChatUser(user, user, user), "hi", at(sent), historical = historical),
    )

    /** Gives what goes on at once. */
    private fun HoldingStage.come(
        second: Double,
        vararg events: ChatEvent,
    ): List<ChatEvent> = offer(events.toList(), second.seconds)

    private fun HoldingStage.listed(
        end: Double,
        server: Double,
        now: Double = server,
    ) = onReport(PictureReport.Listed(at(end), at(server)), now.seconds)

    private fun HoldingStage.shows(
        date: Double?,
        now: Double,
        motion: Motion = Motion.MOVING,
    ) = onReport(PictureReport.Shown(date?.let(::at), motion), now.seconds)

    private fun HoldingStage.ids(second: Double) =
        due(second.seconds).filterIsInstance<ChatEvent.Message>().map {
            it.message.id
        }

    /** A healthy stream: its newest piece is 0.6 s old when it is listed, and the picture is [behind]. */
    private fun HoldingStage.plays(
        second: Double,
        behind: Double = 8.0,
        datesOff: Double = 0.0,
    ) {
        listed(end = second - 0.6 + datesOff, server = second)
        shows(second - behind + datesOff, now = second)
    }

    @Test
    fun aMessageWaitsUntilThePictureHasReachedIt() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0))
        for (second in 1..7) {
            stage.plays(second.toDouble())
            assertEquals(emptyList(), stage.ids(second.toDouble()))
        }
        stage.plays(8.0)
        assertEquals(listOf("a"), stage.ids(8.0))
        assertEquals(emptyList(), stage.ids(8.1))
    }

    @Test
    fun betweenTwoLooksThePictureIsTakenToMoveOn() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0), message("b", 5.0))
        stage.plays(7.5)
        assertEquals(listOf("a"), stage.ids(8.0))
        // Nobody has said for a while where it is, so it may stand still.
        assertEquals(emptyList(), stage.ids(20.0))
    }

    @Test
    fun aPausedPictureHoldsChatAndAJumpLetsAllOfItGo() {
        stage.plays(0.0)
        stage.shows(-8.0, now = 0.1, Motion.PAUSED)
        for (second in 1..120) stage.come(second + 0.1, message("$second", second.toDouble()))
        assertEquals(emptyList(), stage.ids(121.0))
        stage.plays(122.0)
        assertEquals((1..114).map { "$it" }, stage.ids(122.0))
    }

    @Test
    fun aDateThatFallsFarBackIsNotBelievedForAWhile() {
        stage.plays(0.0)
        val shown = ArrayList<String>()
        for (second in 1..30) {
            stage.come(second - 0.5, message("$second", second - 0.6))
            stage.plays(second.toDouble(), behind = if (second < 10) 8.0 else 54.0)
            shown += stage.ids(second.toDouble())
        }
        assertEquals((1..22).map { "$it" }, shown)
    }

    @Test
    fun aDateThatStaysFarBackIsBelieved() {
        stage.plays(0.0)
        for (second in 1..60) stage.plays(second.toDouble(), behind = if (second < 10) 8.0 else 54.0)
        assertEquals(at(6.0), stage.pictureAt(60.0.seconds))
    }

    @Test
    fun aDeletedMessageNeverAppears() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0), message("b", 0.0))
        // It goes on at once as well, for what is shown already.
        assertEquals(listOf<ChatEvent>(ChatEvent.Removed("a")), stage.come(1.0, ChatEvent.Removed("a")))
        stage.plays(9.0)
        assertEquals(listOf("b"), stage.ids(9.0))
    }

    @Test
    fun aBannedUsersMessagesNeverAppearButOthersDo() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0, user = "bad"), message("b", 0.0))
        stage.come(1.0, ChatEvent.UserCleared("bad"), message("c", 1.0, user = "bad"))
        stage.plays(9.0)
        // What the user wrote after the time-out is over counts again.
        assertEquals(listOf("b", "c"), stage.ids(9.0))
    }

    @Test
    fun aMessageThatComesTwiceIsHeldOnce() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0))
        stage.come(0.2, message("a", 0.0, historical = true))
        stage.plays(9.0)
        assertEquals(listOf("a"), stage.ids(9.0))
    }

    @Test
    fun aDeletionInTheSameBatchAsItsMessageCounts() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0), ChatEvent.Removed("a"))
        stage.plays(9.0)
        assertEquals(emptyList(), stage.ids(9.0))
    }

    @Test
    fun pinsAndRoomChangesGoOnAtOnce() {
        stage.plays(0.0)
        val pinned = ChatEvent.Pinned(message("p", 0.0).message)
        val slow = ChatEvent.RoomState(mapOf("slow" to "5"))
        val out = stage.come(0.1, message("a", 0.0), pinned, slow, ChatEvent.Unpinned(null))
        assertEquals(listOf(pinned, slow, ChatEvent.Unpinned(null)), out)
        assertEquals(emptyList(), stage.ids(0.1))
    }

    /** What is known of a poll goes on at once, but how it stands would give away what comes. */
    @Test
    fun onlyTheResultsOfAPollWaitForThePicture() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0))
        assertEquals(listOf(ChatEvent.PollChanged(poll(null))), stage.come(0.2, ChatEvent.PollChanged(poll(1))))
        assertEquals(emptyList(), stage.come(1.0, ChatEvent.PollChanged(poll(2))))
        stage.plays(7.5)
        assertEquals(emptyList(), stage.due(7.6.seconds))
        stage.plays(8.5)
        assertEquals(listOf(ChatEvent.PollChanged(poll(1))), stage.due(8.5.seconds).filter { it !is ChatEvent.Message })
        stage.plays(9.5)
        assertEquals(listOf(ChatEvent.PollChanged(poll(2))), stage.due(9.5.seconds))
    }

    @Test
    fun aPollIsGoneOnlyAfterItsResultsWereThere() {
        stage.plays(0.0)
        stage.come(0.1, ChatEvent.PollChanged(poll(1)))
        assertEquals(emptyList(), stage.come(0.2, ChatEvent.PollChanged(null)))
        stage.plays(20.0)
        val out = stage.due(20.0.seconds)
        assertEquals(listOf<ChatEvent>(ChatEvent.PollChanged(poll(1)), ChatEvent.PollChanged(null)), out)
        // Nothing to wait for.
        assertEquals(listOf(ChatEvent.PollChanged(null)), stage.come(20.05, ChatEvent.PollChanged(null)))
        // The next one is a new poll.
        assertEquals(1, stage.come(20.1, ChatEvent.PollChanged(poll(1, id = "poll-2"))).size)
    }

    @Test
    fun theBetsOfAPredictionWaitLikeVotes() {
        stage.plays(0.0)
        val open = Prediction("bet", "Will it?", listOf(PredictionOutcome("y", "Yes", 10, 1)), endsAt = null)
        val known = open.copy(state = PredictionState.RESOLVED, winner = "y")
        assertEquals(
            listOf(ChatEvent.PredictionChanged(open.withoutResults())),
            stage.come(0.1, ChatEvent.PredictionChanged(open)),
        )
        assertEquals(emptyList(), stage.come(3.0, ChatEvent.PredictionChanged(known)))
        stage.plays(20.0)
        val out = stage.due(20.0.seconds)
        assertEquals(listOf<ChatEvent>(ChatEvent.PredictionChanged(open), ChatEvent.PredictionChanged(known)), out)
    }

    @Test
    fun historyFromBeforeThePictureShowsAtOnceAndTheRestWaits() {
        stage.plays(0.0)
        stage.come(0.1, message("old", -60.0, historical = true), message("new", -3.0, historical = true))
        assertEquals(listOf("old"), stage.ids(0.1))
        stage.plays(5.0)
        assertEquals(listOf("new"), stage.ids(5.0))
    }

    @Test
    fun historyShowsBeforeThereIsAPicture() {
        stage.come(0.1, message("old", -60.0, historical = true))
        assertEquals(listOf("old"), stage.ids(0.1))
    }

    @Test
    fun withoutDatesAMessageWaitsForTheUsualDelay() {
        stage.come(1.0, message("a", 1.0))
        assertEquals(emptyList(), stage.ids(1.0 + 7.9))
        assertEquals(listOf("a"), stage.ids(1.0 + 8.0))
    }

    @Test
    fun datesThatRunFastArePutBack() {
        for (second in 0..5) stage.plays(second.toDouble(), datesOff = 12.0)
        stage.come(5.1, message("a", 5.0))
        for (second in 6..12) {
            stage.plays(second.toDouble(), datesOff = 12.0)
            assertEquals(emptyList(), stage.ids(second.toDouble()))
        }
        stage.plays(13.0, datesOff = 12.0)
        assertEquals(listOf("a"), stage.ids(13.0))
    }

    @Test
    fun datesThatAreAMinuteOldArePutForward() {
        for (second in 0..5) stage.plays(second.toDouble(), datesOff = -60.0)
        stage.come(5.1, message("a", 5.0))
        stage.plays(12.0, datesOff = -60.0)
        assertEquals(emptyList(), stage.ids(12.0))
        stage.plays(13.0, datesOff = -60.0)
        assertEquals(listOf("a"), stage.ids(13.0))
    }

    @Test
    fun datesThatAreALittleOffArePutRightOnceSeenOften() {
        stage.plays(0.0, datesOff = 1.7)
        stage.plays(2.0, datesOff = 1.7)
        assertEquals(Duration.ZERO, stage.correction)
        stage.plays(4.0, datesOff = 1.7)
        assertEquals((-1.7).seconds, stage.correction)
        // Half a second more or less is only when the player looked.
        stage.plays(6.0, datesOff = 1.3)
        assertEquals((-1.7).seconds, stage.correction)
    }

    @Test
    fun aStreamThatLosesTimeOnItsWayIsPutRightAfterAFewPieces() {
        for (second in 0..20 step 2) stage.plays(second.toDouble())
        for (second in 60..66 step 2) stage.plays(second.toDouble(), datesOff = -38.0)
        assertEquals(Duration.ZERO, stage.correction)
        stage.plays(68.0, datesOff = -38.0)
        assertEquals(38.seconds, stage.correction)
    }

    @Test
    fun onePieceThatComesLateDoesNotMakeTheDatesWrong() {
        for (second in 0..5) stage.plays(second.toDouble())
        assertEquals(Duration.ZERO, stage.correction)
        stage.listed(end = 6.0, server = 20.0)
        assertEquals(Duration.ZERO, stage.correction)
    }

    @Test
    fun aPlaylistSeenBeforeSaysNothingAboutTheDates() {
        stage.plays(0.0)
        for (second in 1..60) stage.listed(end = -0.6, server = second.toDouble())
        assertEquals(Duration.ZERO, stage.correction)
    }

    @Test
    fun nothingIsHeldForLongerThanTheLimitWhileThePictureMoves() {
        stage.plays(0.0, behind = 300.0)
        stage.come(0.1, message("a", 0.0))
        stage.plays(59.0, behind = 300.0)
        assertEquals(emptyList(), stage.ids(59.0))
        stage.plays(60.2, behind = 300.0)
        assertEquals(listOf("a"), stage.ids(60.2))
    }

    @Test
    fun onlySoManyAreHeld() {
        val small = HoldingStage(most = 3)
        small.plays(0.0)
        small.shows(-8.0, now = 0.1, Motion.PAUSED)
        small.come(1.0, *Array(5) { message("$it", 1.0) })
        // The oldest make room, in their order.
        assertEquals(listOf("0", "1"), small.ids(1.0))
    }

    @Test
    fun messagesWithAWholeSecondAreSpreadByWhenTheyCame() {
        stage.plays(0.0)
        // Both say 1.0, as Kick rounds down. They were written at 1.1 and 1.8, and take 0.1 s to come.
        stage.listed(end = 0.5, server = 1.0)
        stage.come(1.2, message("a", 1.0, platform = Platform.KICK))
        stage.come(1.9, message("b", 1.0, platform = Platform.KICK))
        stage.shows(1.3, now = 9.3, Motion.LOADING)
        assertEquals(listOf("a"), stage.ids(9.3))
        stage.shows(1.9, now = 9.9, Motion.LOADING)
        assertEquals(listOf("b"), stage.ids(9.9))
    }

    @Test
    fun aMessageWithoutATimeCountsFromWhenItCame() {
        stage.plays(0.0)
        // What the parsers give when the service sends no time.
        val reward = message("a", 0.0).let { it.copy(it.message.copy(sentAt = Instant.fromEpochMilliseconds(0))) }
        stage.come(0.5, reward)
        stage.plays(8.0)
        assertEquals(emptyList(), stage.ids(8.0))
        stage.plays(9.0)
        assertEquals(listOf("a"), stage.ids(9.0))
    }

    @Test
    fun theDeviceClockIsNeverAsked() {
        assertNull(stage.pictureAt(1.minutes))
        stage.shows(3.0, now = 60.0)
        assertEquals(at(3.5), stage.pictureAt(1.minutes + 500.milliseconds))
    }

    @Test
    fun anythingCanBeDeletedWhileThePictureIsPaused() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0), message("b", 0.0, user = "bad"), message("c", 0.0))
        stage.shows(-7.0, now = 1.0, Motion.PAUSED)
        stage.come(5.0, ChatEvent.Removed("a"), ChatEvent.UserCleared("bad"))
        stage.plays(60.0)
        assertEquals(listOf("c"), stage.ids(60.0))
    }

    @Test
    fun aClearedChatTakesWhatIsHeldWithIt() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0))
        val out = stage.come(1.0, ChatEvent.ChatCleared, message("b", 0.9))
        assertEquals(listOf<ChatEvent>(ChatEvent.ChatCleared), out)
        stage.plays(10.0)
        assertEquals(listOf("b"), stage.ids(10.0))
    }

    /** What the player does while it loads is not its viewer's choice, but chat waits all the same. */
    @Test
    fun aPictureThatLoadsHoldsChat() {
        stage.plays(0.0)
        stage.come(0.1, message("a", 0.0))
        stage.shows(-1.0, now = 7.0, Motion.LOADING)
        assertEquals(emptyList(), stage.ids(30.0))
        stage.shows(0.5, now = 31.0)
        assertEquals(listOf("a"), stage.ids(31.0))
    }

    @Test
    fun chatCanBeToldToRunOnDuringAPause() {
        val runsOn = HoldingStage(stopsWhilePaused = false)
        runsOn.plays(0.0)
        runsOn.shows(-7.0, now = 1.0, Motion.PAUSED)
        runsOn.come(20.0, message("a", 20.0))
        assertEquals(emptyList(), runsOn.ids(27.9))
        assertEquals(listOf("a"), runsOn.ids(28.0))
        // The player goes on where it was, which is no reason to doubt its date.
        runsOn.shows(-7.0, now = 30.0)
        assertEquals(at(-7.0), runsOn.pictureAt(30.seconds))
    }

    @Test
    fun aDateThatGoesAndComesBack() {
        stage.plays(0.0)
        stage.come(0.5, message("a", 0.4))
        stage.shows(null, now = 2.0)
        assertEquals(emptyList(), stage.ids(8.4))
        assertEquals(listOf("a"), stage.ids(8.5))
        stage.come(9.0, message("b", 8.9))
        stage.plays(10.0, behind = 20.0)
        assertEquals(emptyList(), stage.ids(17.5))
        stage.plays(29.0, behind = 20.0)
        assertEquals(listOf("b"), stage.ids(29.0))
    }

    @Test
    fun withoutDatesAPauseHoldsToo() {
        stage.shows(null, now = 0.0)
        stage.come(1.0, message("a", 1.0))
        stage.shows(null, now = 2.0, Motion.PAUSED)
        assertEquals(emptyList(), stage.ids(60.0))
        stage.shows(null, now = 61.0)
        assertEquals(listOf("a"), stage.ids(61.0))
    }

    /** The stream is over or can't be played: chat goes on without it. */
    @Test
    fun withoutAPictureChatGoesOn() {
        stage.plays(0.0)
        stage.come(0.5, message("a", 0.4))
        stage.shows(-7.0, now = 1.0, Motion.LOADING)
        stage.onReport(PictureReport.Gone, 5.seconds)
        assertEquals(listOf("a"), stage.ids(8.5))
        stage.come(20.0, message("b", 20.0))
        assertEquals(listOf("b"), stage.ids(28.0))
    }

    @Test
    fun datesFourMinutesOffAreFoundAtOnce() {
        for (off in listOf(240.0, -240.0)) {
            val stage = HoldingStage()
            stage.plays(0.0, datesOff = off)
            assertEquals((-off).seconds, stage.correction)
            assertEquals(at(-8.0), stage.pictureAt(Duration.ZERO))
        }
    }

    /** The first piece seen can have been there for a while. */
    @Test
    fun aFirstPieceThatIsOldIsForgottenWithTheNext() {
        stage.listed(end = -5.0, server = 0.0)
        stage.listed(end = 0.4, server = 1.0)
        assertEquals(Duration.ZERO, stage.correction)
    }

    /** Twitch's playlists keep the service's time of the first request. */
    @Test
    fun anOldServiceTimeChangesNothing() {
        for (second in 0..20 step 2) stage.listed(end = second - 0.6, server = 0.0, now = second.toDouble())
        assertEquals(Duration.ZERO, stage.correction)
    }

    /** A time that is missing is no time of the service's. */
    @Test
    fun aMessageWithoutATimeSaysNothingAboutTheDates() {
        val reward = message("a", 0.0).let { it.copy(it.message.copy(sentAt = Instant.fromEpochMilliseconds(0))) }
        stage.come(0.1, reward)
        stage.onReport(PictureReport.Listed(at(0.0), serverTime = null), 0.6.seconds)
        assertEquals(Duration.ZERO, stage.correction)
        stage.shows(-8.0, now = 1.0)
        assertEquals(emptyList(), stage.ids(8.0))
        assertEquals(listOf("a"), stage.ids(8.1))
    }

    @Test
    fun theSameSecondNeverShowsBeforeItsTime() {
        stage.plays(0.0)
        // It came late: a second after its own is all that may be added.
        stage.come(4.0, message("a", 1.0, platform = Platform.KICK))
        stage.shows(1.9, now = 9.9, Motion.LOADING)
        assertEquals(emptyList(), stage.ids(9.9))
        stage.shows(2.0, now = 10.0, Motion.LOADING)
        assertEquals(listOf("a"), stage.ids(10.0))
    }

    @Test
    fun chatNeverStandsStillForLongerThanTheLimit() {
        stage.plays(0.0)
        var last = 0.0
        var longest = 0.0
        // Dates that jump about, and none of them right.
        for (second in 1..600) {
            stage.come(second - 0.5, message("$second", second - 0.6))
            stage.shows(second * 7919 % 900 - 2000.0, now = second.toDouble())
            if (stage.ids(second.toDouble()).isNotEmpty()) {
                longest = maxOf(longest, second - last)
                last = second.toDouble()
            }
        }
        assertEquals(true, longest <= 61.0 && last > 590.0, "$longest s, last at $last")
    }
}
