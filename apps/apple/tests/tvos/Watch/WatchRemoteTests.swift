import LurkShared
import Testing

@testable import LurkApple

/// Where the focus is in each view of a stream, and what a press asks for. That the system does as it is told is for
/// the tests that press the remote.
@MainActor
struct WatchRemoteTests {
    private let feed = FakeWatchFeed()
    private let watch: WatchModel
    private let chat = TVChatModel(chat: ChatModel(feed: FakeChatFeed()))
    private let remote: WatchRemote
    private let stream = sampleStream()
    private let others = ["LowTide", "OldMill", "TinLantern", "SaltLamp"].map { sampleStream($0) }

    init() throws {
        watch = WatchModel(feed: feed, player: LurkPlayer(engine: FakeEngine()))
        watch.open(stream)
        remote = WatchRemote(watch: watch, chat: chat, snapshot: try #require(watch.snapshot))
    }

    /// The core says something else, and the focus follows.
    private func show(
        _ view: Watch.WatchView = .PLAYING, controls: Bool = true, behind: Bool = false, switching: Bool = false,
        others: [Lurk.core.model.Stream]? = nil, focusFollows: Bool = true
    ) {
        let isOver = view == .WONT_PLAY || view == .ENDED
        let state = watchState(
            stream, view, controls: controls, live: view == .PLAYING && !behind, backToLive: behind,
            switching: switching, switchTo: others ?? (isOver || switching ? self.others : [])
        )
        feed.push(state)
        remote.show(WatchSnapshot(state, of: stream))
        if focusFollows { settle() }
    }

    /// The system puts the focus where it is wanted.
    private func settle() {
        if let wish = remote.wish { remote.reached(wish) }
    }

    /// The viewer moves the focus. It stays where it is if the system isn't let there.
    private func move(to spot: WatchSpot) {
        if remote.canFocus(spot) { remote.reached(spot) }
        remote.moved()
    }

    /// What was asked since the last time, without the word that somebody is there.
    private func asked() -> [String] {
        defer { seen = feed.asked.count }
        return feed.asked.dropFirst(seen).filter { $0 != "press" }
    }

    private func wait(until done: () -> Bool) async {
        for _ in 0..<200 where !done() { try? await Task.sleep(for: .milliseconds(10)) }
    }

    /// The opening is not what the tests are about.
    private final class Count { var value = 1 }
    private let count = Count()
    private var seen: Int {
        get { count.value }
        nonmutating set { count.value = newValue }
    }

    private func tile(_ index: Int) -> WatchSpot {
        .tile(Lurk.feature.common.getKey(others[index]))
    }

    @Test func theFirstPressOnlyShowsTheControls() {
        show(controls: false)
        #expect(remote.spot == .picture)
        remote.press(.picture)
        #expect(feed.asked.dropFirst() == ["press"])
        show()
        #expect(remote.spot == .playPause)
    }

    @Test func soDoesTheFirstMove() {
        show(controls: false)
        remote.moved()
        #expect(feed.asked.dropFirst() == ["press"])
        show()
        #expect(remote.spot == .playPause)
    }

    /// A swipe and a held button go on asking for moves.
    @Test func theMoveThatShowedTheControlsMovesNothingElse() async {
        show(controls: false)
        remote.moved()
        show()
        for _ in 0..<3 {
            move(to: .switchStream)
            #expect(remote.spot == .playPause)
        }
        await wait(until: { remote.canFocus(.switchStream) })
        move(to: .switchStream)
        #expect(remote.spot == .switchStream)
    }

    @Test func theFocusComesBackToTheButtonLastUsed() {
        show()
        move(to: .switchStream)
        show(controls: false)
        #expect(remote.spot == .picture)
        // It is still drawn that way while it fades.
        #expect(remote.button == .switchStream)
        remote.press(.picture)
        show()
        #expect(remote.spot == .switchStream)
        #expect(asked().isEmpty)
    }

    /// The system's focus may still be on its way from the picture.
    @Test func aSecondQuickPressIsForTheButton() {
        show(controls: false)
        remote.press(.picture)
        let state = watchState(stream)
        remote.show(WatchSnapshot(state, of: stream))
        remote.press(.picture)
        #expect(asked() == ["play or pause"])
    }

    @Test func everyMoveKeepsTheControlsLonger() {
        show()
        remote.moved()
        #expect(feed.asked.last == "press")
    }

    @Test func theRemotesOwnButtonPausesWhileTheControlsAreHidden() {
        show(controls: false)
        remote.playPause()
        #expect(feed.asked.dropFirst() == ["play or pause"])
    }

    /// The system looks for a place of its own when what had the focus goes away.
    @Test func whereTheSystemPutsTheFocusByItselfCountsForNothing() {
        show()
        let state = watchState(stream, switching: true, switchTo: others)
        remote.show(WatchSnapshot(state, of: stream))
        remote.reached(tile(2))
        #expect(remote.spot == tile(0))
        #expect(remote.wish == tile(0))
        remote.reached(nil)
        #expect(remote.wish == tile(0))
        remote.reached(tile(0))
        #expect(remote.wish == nil)
        remote.reached(nil)
        #expect(remote.wish == tile(0))
    }

    @Test func backClosesTheTilesThenHidesTheControlsThenLeaves() {
        show(switching: true)
        remote.back()
        #expect(asked() == ["hide the others"])
        show()
        remote.back()
        #expect(asked() == ["tap"])
        #expect(watch.isOpen)
        show(controls: false)
        remote.back()
        #expect(asked() == ["close"])
        #expect(!watch.isOpen)
    }

    @Test(arguments: [Watch.WatchView.STARTING, .PAUSED, .RECONNECTING, .WONT_PLAY, .ENDED])
    func whereTheControlsCannotHideBackLeaves(view: Watch.WatchView) {
        show(view)
        remote.back()
        #expect(asked() == ["close"])
        #expect(!watch.isOpen)
    }

    /// Whoever pressed Back on a stream that was still starting hasn't seen the controls yet.
    @Test func backJustAsThePictureComesLeaves() {
        show(.STARTING)
        show(focusFollows: false)
        remote.back()
        #expect(asked() == ["close"])
    }

    @Test func backRightAfterTheViewerAskedForTheControlsHidesThem() {
        show(.STARTING)
        show()
        show(controls: false)
        show(focusFollows: false)
        remote.back()
        #expect(asked() == ["tap"])
    }

    @Test func backClosesTheTilesOfAPausedStreamFirst() {
        show(.PAUSED, switching: true)
        remote.back()
        #expect(asked() == ["hide the others"])
        #expect(watch.isOpen)
    }

    @Test func theTilesTakeThePlaceOfTheButtons() {
        show()
        move(to: .switchStream)
        remote.press(.switchStream)
        #expect(asked() == ["show the others"])
        show(switching: true)
        #expect(!remote.canFocus(.playPause))
        #expect(remote.spot == tile(0))
        move(to: tile(1))
        move(to: tile(2))
        remote.press(tile(2))
        #expect(asked() == ["switch to TinLantern"])
    }

    @Test func closedTilesGiveTheFocusBackToTheirButtonAndOpenAtTheFirst() {
        show()
        move(to: .switchStream)
        show(switching: true)
        move(to: tile(1))
        show()
        #expect(remote.spot == .switchStream)
        show(switching: true)
        #expect(remote.spot == tile(0))
    }

    @Test func tilesThatAreStillComingTakeTheFocusWhenTheyAreThere() {
        show(switching: true, others: [])
        #expect(remote.spot == .picture)
        remote.press(.picture)
        remote.moved()
        #expect(asked().isEmpty)
        show(switching: true)
        #expect(remote.spot == tile(0))
        // Nothing had to be shown first, so the next move counts.
        move(to: tile(1))
        #expect(remote.spot == tile(1))
    }

    @Test func aStreamOnItsWayHasNothingToPress() {
        show(.STARTING)
        #expect(remote.spot == .picture)
        #expect(!remote.canFocus(.playPause))
        remote.press(.picture)
        remote.moved()
        #expect(feed.asked.dropFirst().isEmpty)
    }

    @Test func aStreamThatReconnectsCanBeReloaded() {
        show(.RECONNECTING)
        #expect(remote.spot == .answer)
        remote.moved()
        remote.press(.answer)
        #expect(feed.asked.dropFirst() == ["reload"])
    }

    @Test func aStreamThatWontPlayCanBeTriedAgainOrLeftForAnother() {
        show(.WONT_PLAY)
        #expect(remote.spot == .answer)
        remote.press(.answer)
        #expect(asked() == ["try again"])
        // Down leads to the first, wherever it stands under the button.
        #expect((0..<4).filter { remote.canFocus(tile($0)) } == [0])
        move(to: tile(0))
        move(to: tile(1))
        #expect(remote.spot == tile(1))
        move(to: .answer)
        #expect(remote.spot == .answer)
        #expect((0..<4).filter { remote.canFocus(tile($0)) } == [1])
        move(to: tile(1))
        remote.press(tile(1))
        #expect(asked() == ["switch to OldMill"])
    }

    @Test func afterTheEndTheFocusStartsOnTheFirstTile() {
        show(switching: true)
        move(to: tile(1))
        show(.ENDED, others: [])
        #expect(remote.spot == .picture)
        show(.ENDED)
        #expect(remote.spot == tile(0))
        #expect(!remote.canFocus(.answer))
        remote.playPause()
        #expect(asked().isEmpty)
    }

    @Test func aTileThatHasGoneLeavesTheFocusOnTheFirst() {
        show(.ENDED)
        move(to: tile(3))
        show(.ENDED, others: Array(others.prefix(3)))
        #expect(remote.spot == tile(0))
    }
}

/// Back to live, which comes and goes by itself.
extension WatchRemoteTests {
    @Test func backToLiveIsNextToPlayAndLeavesTheFocusOnAButton() {
        show(behind: true)
        move(to: .backToLive)
        #expect(remote.spot == .backToLive)
        remote.press(.backToLive)
        #expect(asked() == ["back to live"])
        show()
        #expect(remote.spot == .playPause)
        #expect(!remote.canFocus(.backToLive))
        show(behind: true)
        #expect(remote.spot == .playPause)
    }

    /// The remote has a button of its own for that, so the focus can be anywhere.
    @Test func aPauseTakesBackToLiveAwayAndLeavesTheFocusOnPlay() {
        show(behind: true)
        move(to: .backToLive)
        show(.PAUSED)
        #expect(remote.spot == .playPause)
        move(to: .switchStream)
        #expect(remote.spot == .switchStream)
    }
}
