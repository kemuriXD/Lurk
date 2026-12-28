import LurkShared
import Observation

/// Where the viewer is in the TV app: the place in the menu, what has the focus, and what a press of Back does.
///
/// The focus itself belongs to the system. `focused` follows it, `wish` says where it is to go, and `canFocus` which
/// controls it may reach.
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
    private(set) var isWishOpen = false
    let browse: BrowsePage
    let spotlight: SpotlightPage
    private let following = FollowingPage()

    /// Opens a stream over the pages, which stay as they are until `streamClosed`. nil: a press does nothing.
    @ObservationIgnored var onWatch: ((Lurk.core.model.Stream) -> Void)?
    /// Closes the open stream because the viewer has been away for long. It is followed by `streamClosed`.
    @ObservationIgnored var onLeaveStream: () -> Void = {}
    /// Whether a stream plays or is on its way.
    @ObservationIgnored var isPlaying: () -> Bool = { false }
    /// The app is off the screen, or back on it.
    @ObservationIgnored var onAway: (Bool) -> Void = { _ in }

    /// How often the system put the focus elsewhere since the last wish.
    @ObservationIgnored private var detours = 0
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private var absence = Absence()

    init(
        live: LiveModel, spotlight: any SpotlightFeed, now: @escaping () -> ContinuousClock.Instant = { .now }
    ) {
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
        // The others have no page yet, and can't be opened.
        case .browse, .search, .settings: browse
        }
    }

    private var page: any TVPage { page(of: place) }
    private var pages: [any TVPage] { [spotlight, following, browse] }

    /// The place whose page is loaded and refreshed: the one that can be seen.
    var followed: TVPlace? { isAway || isWatching ? nil : place }

    var isMenuOpen: Bool { focused?.isMenu ?? false }

    // MARK: - Focus

    /// Where the focus stands on the page, or comes back to.
    var onPage: TVSpot { page.spot }

    /// From the page only the current place of the menu can be reached, so that the menu opens on it. From the menu
    /// only what had the focus on the page can be.
    func canFocus(_ spot: TVSpot) -> Bool {
        guard !isWatching else { return false }
        if case let .menu(place) = spot {
            let isWished = isWishOpen && wish.spot == spot
            return place.isReady && (isMenuOpen || isWished || place == self.place && page.isBesideMenu)
        }
        if isMenuOpen { return spot == onPage }
        return page.canFocus(spot, from: focused)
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
        if let spot, !spot.isMenu { page.focusMoved(to: spot, byViewer: byViewer) }
    }

    /// Nothing has the focus, although no stream is open.
    func focusWasLost() {
        ask(for: onPage)
    }

    // MARK: - What the viewer does

    func open(_ place: TVPlace) {
        guard place.isReady else { return }
        self.place = place
        ask(for: onPage)
    }

    /// To the right of the menu is the page, whatever is drawn at the height of the menu's line.
    func leaveMenu() {
        if isMenuOpen { ask(for: onPage) }
    }

    /// A press on a channel. While the app still opens, nothing is seen of the pages.
    func open(_ channel: StreamRowModel) {
        guard !isOpening, !isWatching, let onWatch else { return }
        if let focused { page.focusMoved(to: focused, byViewer: true) }
        isWatching = true
        onWatch(channel.stream)
    }

    /// nil where Back is the system's: it closes the app.
    var back: (() -> Void)? {
        switch TVBack.step(.init(watching: isWatching, onFirstRow: page.isAtFirstRow, onMenu: isMenuOpen)) {
        case .firstRow:
            return { [self] in
                page.toFirstRow()
                ask(for: onPage)
            }
        case .toMenu:
            return { [self] in ask(for: .menu(place)) }
        case .closeLayer, .leaveStream, .exit:
            // A stream and what lies over it take Back themselves.
            return nil
        }
    }

    // MARK: - Around the pages

    func openingEnded() {
        isOpening = false
    }

    /// The stream is off the screen. The focus goes back to what opened it, or to the card in its place.
    func streamClosed() {
        guard isWatching else { return }
        isWatching = false
        ask(for: onPage)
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
        if isWatching { onLeaveStream() }
        pages.forEach { $0.startOver() }
        place = .browse
        ask(for: onPage)
    }

    /// The page on screen has something else to show.
    private func pageChanged() {
        guard !isWatching else { return }
        // On its way from the menu to the page, the focus belongs to the page already.
        let spot = isWishOpen ? wish.spot : focused
        if let spot, spot.isMenu || page.has(spot) { return }
        ask(for: onPage)
    }

    private func ask(for spot: TVSpot) {
        wish = Wish(spot: spot, number: wish.number + 1)
        isWishOpen = focused != spot
        detours = 0
    }
}
