import LurkShared
import Observation
import SwiftUI

/// Where the viewer is in the TV app: the place in the menu, what has the focus, and what a press of Back does.
///
/// The focus itself belongs to the system. `focused` follows it, `wish` says where it is to go, and `canFocus` which
/// controls it may reach. The menu is the system's as well: all that is seen of it here is that nothing on the page has
/// the focus.
@MainActor
@Observable
final class TVModel {
    /// A place for the focus. Each wish counts, also one for the same place as before.
    struct Wish: Equatable {
        var spot: TVSpot
        var number = 0
    }

    private(set) var place = TVPlace.browse
    private(set) var isOpening = true
    private(set) var isAway = false
    /// A stream is on screen, over the lists. It has the focus then.
    private(set) var isWatching = false
    private(set) var focused: TVSpot?
    private(set) var wish = Wish(spot: .loading)
    /// Whether the focus is still on its way to where it was asked to go.
    private(set) var isWishOpen = true
    /// Whether the system's menu is around the pages. Where it would be open at the start, it comes with the first
    /// press that leads into it, and until then a button is drawn in its place.
    var hasMenu: Bool { menu > 0 }
    /// Which one it is. The system opens its menu by itself when it is new and nothing else can have the focus, and
    /// there is no other way to ask for that.
    private(set) var menu: Int
    /// The focus has been off the page for longer than between two presses.
    private(set) var isMenuOpen = false
    /// Nothing on the page can have the focus, which leaves only the menu.
    private var givesAway = false
    let browse: BrowsePage
    let spotlight: SpotlightPage
    private let following = FollowingPage()
    let flight: PreviewFlight
    let places = PlacesOnScreen()

    /// Opens a stream over the pages, which stay as they are until `streamClosed`. nil: a press does nothing.
    @ObservationIgnored var onWatch: ((Lurk.core.model.Stream) -> Void)?
    /// Closes the open stream because the viewer has been away for long. It is followed by `streamClosed`.
    @ObservationIgnored var onLeaveStream: () -> Void = {}
    /// Where the picture of a stream is once it has come out of its card.
    @ObservationIgnored var videoFrame: () -> CGRect = { CGRect(origin: .zero, size: TVWatch.size) }
    /// Whether a stream plays or is on its way.
    @ObservationIgnored var isPlaying: () -> Bool = { false }
    /// The app is off the screen, or back on it.
    @ObservationIgnored var onAway: (Bool) -> Void = { _ in }

    /// How often the system put the focus elsewhere since the last wish.
    @ObservationIgnored private var detours = 0
    /// When a press in a direction moved the focus. nil once the app was told of that press.
    @ObservationIgnored private var movedAt: ContinuousClock.Instant?
    /// What Back does unless the system does it.
    @ObservationIgnored private var backWaits: Task<Void, Never>?
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private var absence = Absence()

    init(
        live: LiveModel, spotlight: any SpotlightFeed, flight: PreviewFlight? = nil,
        hasMenu: Bool = TVModel.startsWithMenu,
        now: @escaping () -> ContinuousClock.Instant = { .now }
    ) {
        self.flight = flight ?? PreviewFlight()
        menu = hasMenu ? 1 : 0
        browse = BrowsePage(live: live)
        self.spotlight = SpotlightPage(feed: spotlight)
        self.now = now
        for page in pages {
            page.didChange = { [weak self, weak page] in
                if let self, self.page === page { pageChanged() }
            }
        }
    }

    func page(of place: TVPlace) -> any TVPage {
        switch place {
        case .spotlight: spotlight
        case .following: following
        case .browse: browse
        }
    }

    private var page: any TVPage { page(of: place) }
    private var pages: [any TVPage] { [spotlight, following, browse] }

    /// The place whose page is loaded and refreshed: the one that can be seen.
    var followed: TVPlace? { isAway || isWatching ? nil : place }

    // MARK: - Focus

    /// Where the focus stands on the page, or comes back to.
    var onPage: TVSpot { page.spot }

    /// From the menu only what had the focus on the page can be reached. While nothing has it, the system doesn't get
    /// to choose either.
    func canFocus(_ spot: TVSpot) -> Bool {
        guard !isWatching, !givesAway else { return false }
        if focused == nil, isWishOpen || isMenuOpen { return spot == (isWishOpen ? wish.spot : onPage) }
        return page.canFocus(spot, from: focused ?? onPage)
    }

    /// The system may put the focus somewhere of its own choice when what had it goes away. That doesn't count while
    /// a wish is open, but the focus isn't fought over for ever.
    func focusMoved(to spot: TVSpot?) {
        if isWishOpen, spot != wish.spot, detours < 5 {
            detours += 1
            return
        }
        let byViewer = !isWishOpen || spot != wish.spot
        isWishOpen = false
        focused = spot
        if spot == .menuButton { return openMenu() }
        guard let spot else { return mayBeInMenu() }
        isMenuOpen = false
        page.focusMoved(to: spot, byViewer: byViewer)
    }

    /// Nothing has the focus, although no stream is open. The system's menu or the choices of the filter may.
    func focusWasLost() {
        if !hasMenu, onPage != .filter { ask(for: onPage) }
    }

    /// Between two quick presses nothing has the focus for a moment.
    private func mayBeInMenu(after moment: Duration = .milliseconds(300)) {
        guard hasMenu, !isWatching else { return }
        Task {
            try? await Task.sleep(for: moment)
            if focused == nil, !isWatching, !isWishOpen { isMenuOpen = true }
        }
    }

    // MARK: - The menu

    /// From tvOS 27 on, an app starts with its menu open. This one starts on its first card.
    nonisolated static var startsWithMenu: Bool {
        if #available(tvOS 27, *) { false } else { true }
    }

    /// Before tvOS 27, the menu around a page swallows presses up.
    private static var helpsUp: Bool { startsWithMenu }

    /// Brings the system's menu. It takes the focus as it comes.
    private func openMenu() {
        menu += 1
        focused = nil
        isMenuOpen = true
        giveAway()
    }

    /// Leaves the system no place for the focus but its menu, until it is there. A slow device needs a second for it.
    private func giveAway() {
        givesAway = true
        let opened = menu
        Task {
            // Should it never come, the page isn't lost.
            try? await Task.sleep(for: .seconds(4))
            if menu == opened { givesAway = false }
        }
    }

    /// Something has the focus, because of a press in a direction or by itself. If it isn't on the page, that is the
    /// menu, and the next press may lead back. The page is told of its own only a little later.
    func focusFound(byPress: Bool = false) {
        if byPress { movedAt = .now }
        givesAway = false
        mayBeInMenu(after: .milliseconds(60))
    }

    /// The button for Back has gone down. The system does nothing with it while something still moves, as after a
    /// stream.
    func backWentDown() {
        guard back == nil, !isWatching, let from = focused else { return }
        backWaits?.cancel()
        backWaits = Task {
            try? await Task.sleep(for: .milliseconds(300))
            if !Task.isCancelled, focused == from, !isWatching, !isWishOpen { openMenu() }
        }
    }

    /// Back was pressed while nothing could hear it, as the choices of the filter close. It counts as soon as the page
    /// has the focus again. However often it was pressed, it opens the menu once.
    func backWasLost() {
        backWaits?.cancel()
        backWaits = Task {
            await focusComes()
            if !Task.isCancelled, focused != nil, !isWatching { openMenu() }
        }
    }

    /// Told of every press in a direction, after the system has done with it. Some lead nowhere that should.
    func pressed(_ way: MoveCommandDirection) {
        // One that moved the focus has done its work, unless the button was held and there was nowhere left to go.
        let hasMoved = movedAt.map { ContinuousClock.now - $0 < .milliseconds(500) } ?? false
        movedAt = nil
        // What the focus is on its way to can already be seen to have it.
        guard !isWatching, !hasMoved, let from = focused ?? (isWishOpen ? wish.spot : nil),
            let instead = instead(of: way, from: from)
        else { return }
        Task {
            try? await Task.sleep(for: .milliseconds(30))
            await focusComes()
            if focused == from, !isWatching { instead() }
        }
    }

    /// Waits for the focus if it is on its way.
    private func focusComes() async {
        for _ in 0..<150 where !Task.isCancelled && (focused == nil || isWishOpen) {
            try? await Task.sleep(for: .milliseconds(20))
        }
    }

    private func instead(of way: MoveCommandDirection, from spot: TVSpot) -> (() -> Void)? {
        switch way {
        case .left where !hasMenu && page.isBesideMenu:
            return openMenu
        case .up where spot == .tryAgain && page.above == .menu:
            // The menu's button is beside it, and not above.
            return openMenu
        case .up where hasMenu && Self.helpsUp:
            switch page.above {
            case let .spot(spot): return { [self] in ask(for: spot) }
            case .menu: return openMenu
            case nil: return nil
            }
        default:
            return nil
        }
    }

    // MARK: - What the viewer does

    func open(_ place: TVPlace) {
        self.place = place
        isMenuOpen = false
        ask(for: onPage)
    }

    /// A press on a channel. While the app still opens, nothing is seen of the pages.
    func open(_ channel: StreamRowModel) {
        guard !isOpening, !isWatching, let onWatch else { return }
        if let focused { page.focusMoved(to: focused, byViewer: true) }
        isWatching = true
        onWatch(channel.stream)
        let card = focused.flatMap { places.frame(of: $0.place(of: channel.id)) }
        flight.open(from: card, picture: channel.picture, channel: channel.id)
    }

    /// nil where Back is the system's: it opens the menu if its button is on the screen, and in there it closes the
    /// app.
    var back: (() -> Void)? {
        switch TVBack.step(.init(watching: isWatching, onMenu: isMenuOpen)) {
        case .toMenu:
            return hasMenu && page.down == 0 ? nil : { [self] in openMenu() }
        case .leaveStream:
            // The stream takes Back itself, as soon as it has the focus.
            return { [self] in onLeaveStream() }
        case .firstRow, .closeLayer, .exit:
            return nil
        }
    }

    // MARK: - Around the pages

    func openingEnded() {
        isOpening = false
    }

    /// The stream is off the screen. The focus goes back to what opened it, or to the card in its place.
    /// `channel` was on last.
    func streamClosed(on channel: String? = nil) {
        guard isWatching else { return }
        isWatching = false
        ask(for: onPage)
        flight.close(to: channel.flatMap { places.frame(of: onPage.place(of: $0)) })
    }

    /// The preview doesn't fly to a card that has gone, or to where it was.
    private func followCard() {
        guard flight.isFlying, !flight.isOpen, let card = flight.card, let channel = flight.channel else { return }
        let now = page.has(onPage) ? places.frame(of: onPage.place(of: channel)) : nil
        // By its middle: with the focus it is lifted.
        if now.map({ abs($0.midX - card.midX) > 2 || abs($0.midY - card.midY) > 2 }) ?? true { flight.lostCard() }
    }

    func wentAway() {
        isAway = true
        absence.began(at: now())
        onAway(true)
    }

    func cameBack() {
        isAway = false
        startOverAfterLong()
        onAway(false)
    }

    /// Before the stream is told that the app is back, so that one from hours ago isn't loaded only to be closed.
    private func startOverAfterLong() {
        guard absence.ended(at: now(), playing: isPlaying()) else { return }
        startOver()
    }

    func startOver() {
        if isWatching { onLeaveStream() }
        flight.forget()
        pages.forEach { $0.startOver() }
        place = .browse
        ask(for: onPage)
    }

    /// The page on screen has something else to show.
    private func pageChanged() {
        guard !isWatching else { return }
        Task {
            // Until the cards are laid out.
            try? await Task.sleep(for: .milliseconds(60))
            followCard()
        }
        guard let spot = isWishOpen ? wish.spot : focused else { return focusWasLost() }
        if !page.has(spot) { ask(for: onPage) }
    }

    private func ask(for spot: TVSpot) {
        wish = Wish(spot: spot, number: wish.number + 1)
        isWishOpen = focused != spot
        detours = 0
    }
}
