import Observation
import UIKit

/// Where the viewer is in the phone app, and what happens when they leave it and come back.
@MainActor
@Observable
final class PhoneModel {
    enum Tab {
        case following, browse
    }

    var tab = Tab.browse {
        didSet {
            // The filter's menu belongs to the page it was opened on.
            if tab != oldValue { live.isChoosingFilter = false }
        }
    }
    private(set) var isOpening = true
    private(set) var isAway = false
    let live: LiveModel
    let watch: WatchModel
    let chat: ChatModel
    let turning = Turning()
    let flight: PreviewFlight
    let places = PlacesOnScreen()
    /// The whole screen is sideways, which only a stream makes it.
    var isSideways = false
    /// Told the ways the screen may stand, each time they change.
    @ObservationIgnored var onTurn: (UIInterfaceOrientationMask) -> Void = { _ in }
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private var absence = Absence()

    init(
        live: LiveModel, watch: WatchModel, chat: ChatModel, flight: PreviewFlight? = nil,
        now: @escaping () -> ContinuousClock.Instant = { .now }
    ) {
        self.live = live
        self.watch = watch
        self.chat = chat
        let flight = flight ?? PreviewFlight(length: 0.24)
        self.flight = flight
        self.now = now
        flight.player = watch.player
        live.onWatch = { [turning, places] stream in
            guard !watch.isOpen else { return }
            turning.reset()
            chat.opens()
            watch.open(stream)
            guard let channel = watch.snapshot?.channel else { return }
            flight.open(from: places.frame(of: channel.id), picture: channel.preview, channel: channel.id)
        }
        watch.onClose = { [weak self] in self?.streamClosed() }
    }

    /// The stream on screen: the open one, or the one that is on its way back to the list.
    var shown: WatchSnapshot? { watch.snapshot ?? (flight.isFlying ? watch.left : nil) }

    /// Sideways the list isn't where the preview could go: it still lies there upright.
    private func streamClosed() {
        flight.hasVideo = watch.leftVideo
        flight.close(to: isSideways ? nil : watch.left.flatMap { place(of: $0.channel.id) })
    }

    /// A row that has gone can still lie there for a moment.
    private func place(of channel: String) -> CGRect? {
        live.snapshot.rows.contains { $0.id == channel } ? places.frame(of: channel) : nil
    }

    /// The list has changed. The preview doesn't fly to where its row was.
    func listMoved() {
        guard flight.isFlying, !flight.isOpen, let card = flight.card, let channel = flight.channel else { return }
        let now = place(of: channel)
        if now.map({ abs($0.minY - card.minY) > 1 }) ?? true { flight.lostCard() }
    }

    /// The list is loaded and refreshed only while it can be seen.
    var followsList: Bool { tab == .browse && !isAway && !watch.isOpen }

    /// The core is connected to the chat only while it can be seen.
    var followsChat: Bool { watch.isFollowed && !(isSideways && chat.choices.sideways == .hidden) }

    /// The ways the screen may stand.
    var orientations: UIInterfaceOrientationMask { watch.isOpen ? turning.orientations : .portrait }

    func openingEnded() {
        isOpening = false
    }

    func wentAway() {
        isAway = true
        absence.began(at: now())
        watch.wentAway()
        chat.wentAway()
    }

    func cameBack() {
        isAway = false
        startFreshAfterLong()
        watch.cameBack()
        chat.cameBack()
    }

    /// Before the stream is told that the app is back, so that one from hours ago isn't loaded only to be closed.
    private func startFreshAfterLong() {
        guard absence.ended(at: now(), playing: watch.isPlaying) else { return }
        watch.close()
        flight.forget()
        tab = .browse
        live.isChoosingFilter = false
        live.toTop()
    }
}
