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
    private(set) var grid = RowScroll()
    let live: LiveModel

    /// Opens a stream over the lists, which stay as they are until `streamClosed`. nil: a press on a card does nothing.
    @ObservationIgnored var onWatch: ((Lurk.core.model.Stream) -> Void)?
    /// Closes the open stream because the viewer has been away for long. It is followed by `streamClosed`.
    @ObservationIgnored var onLeaveStream: () -> Void = {}
    /// Whether a stream plays or is on its way.
    @ObservationIgnored var isPlaying: () -> Bool = { false }

    /// How often the system put the focus elsewhere since the last wish.
    @ObservationIgnored private var detours = 0
    /// What had the focus on Browse last.
    private var inBrowse = TVSpot.loading
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private var absence = Absence()

    init(live: LiveModel, now: @escaping () -> ContinuousClock.Instant = { .now }) {
        self.live = live
        self.now = now
        live.didShow = { [weak self] in self?.listChanged() }
        live.onWatch = { [weak self] stream in self?.watch(stream) }
    }

    /// The list is loaded and refreshed only while it can be seen.
    var followsList: Bool { place == .browse && !isAway && !isWatching }

    var isMenuOpen: Bool { focused?.isMenu ?? false }

    // MARK: - Focus

    /// Where the focus stands on the page, or comes back to.
    var onPage: TVSpot {
        guard place == .browse else { return .browse }
        return stands(inBrowse) ? inBrowse : home
    }

    /// From the page only the current place of the menu can be reached, so that the menu opens on it. From the menu
    /// only what had the focus on the page can be.
    func canFocus(_ spot: TVSpot) -> Bool {
        guard !isWatching else { return false }
        if case let .menu(place) = spot { return place.isReady && (isMenuOpen || place == self.place) }
        if isMenuOpen { return spot == onPage }
        return spot.isCard || spot == .loading || grid.isAtFirstRow || focused?.isCard != true
    }

    /// The system may put the focus somewhere of its own choice when what had it goes away. That doesn't count while
    /// a wish is open, but the focus isn't fought over for ever.
    func focusMoved(to spot: TVSpot?) {
        if isWishOpen, spot != wish.spot, detours < 5 {
            detours += 1
            return
        }
        isWishOpen = false
        focused = spot
        guard let spot, !spot.isMenu, place == .browse else { return }
        inBrowse = spot
        if case let .card(id) = spot {
            grid.focus(id)
            loadAhead()
        }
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

    func choose(_ filter: ChannelFilter) {
        if filter != live.snapshot.filter { grid.startOver() }
        live.choose(filter)
    }

    func answer(_ message: ListMessage) {
        grid.startOver()
        live.answer(message)
    }

    func open(_ row: StreamRowModel) {
        guard !isOpening else { return }
        live.open(row)
    }

    /// nil where Back is the system's: it closes the app.
    var back: (() -> Void)? {
        let onFirstRow = grid.isAtFirstRow || !onPage.isCard || place != .browse
        switch TVBack.step(.init(watching: isWatching, onFirstRow: onFirstRow, onMenu: isMenuOpen)) {
        case .firstRow:
            return { [self] in
                grid.leapToFirstRow()
                ask(for: home)
            }
        case .toMenu:
            return { [self] in ask(for: .menu(place)) }
        case .closeLayer, .leaveStream, .exit:
            // A stream and what lies over it take Back themselves.
            return nil
        }
    }

    // MARK: - Around the lists

    func openingEnded() {
        isOpening = false
    }

    /// The stream is off the screen. The focus goes back to its card, or to the one in its place.
    func streamClosed() {
        guard isWatching else { return }
        isWatching = false
        ask(for: onPage)
    }

    func wentAway() {
        isAway = true
        absence.began(at: now())
    }

    func cameBack() {
        isAway = false
        guard absence.ended(at: now(), playing: isPlaying()) else { return }
        if isWatching { onLeaveStream() }
        place = .browse
        grid.startOver()
        inBrowse = home
        ask(for: home)
    }

    private func watch(_ stream: Lurk.core.model.Stream) {
        guard let onWatch else { return }
        isWatching = true
        onWatch(stream)
    }

    private func listChanged() {
        grid.update(live.snapshot.rows.map(\.id))
        guard place == .browse, !isMenuOpen, !isWatching else { return }
        if wish.number == 0 || !(focused.map(stands) ?? false) { ask(for: onPage) }
    }

    /// Asks for the next page in good time. One that failed is asked for again with the next press.
    private func loadAhead() {
        guard grid.isNearEnd else { return }
        let failed = live.snapshot.failedMore
        failed.forEach(live.retry)
        if failed.isEmpty { live.nearEnd() }
    }

    private func ask(for spot: TVSpot) {
        wish = Wish(spot: spot, number: wish.number + 1)
        isWishOpen = focused != spot
        detours = 0
    }

    /// Where the focus goes on Browse when it has no place of its own yet.
    private var home: TVSpot {
        switch live.snapshot.page {
        case .loading: .loading
        case .channels: grid.focusedID.map(TVSpot.card) ?? .loading
        default: .answer
        }
    }

    /// Whether Browse has this to focus now.
    private func stands(_ spot: TVSpot) -> Bool {
        switch spot {
        case .liveChannels, .filter: true
        case let .card(id): home.isCard && grid.ids.contains(id)
        case .loading, .answer: home == spot
        case .menu, .browse: false
        }
    }
}
