import LurkShared
import Observation

/// The Browse list and what the viewer does with it. Views read `snapshot`, which is copied once for each state.
@MainActor
@Observable
final class LiveModel {
    /// Views are told of a new one once it is in place. SwiftUI on 18 sometimes draws them right then: told
    /// beforehand, as `@Observable` does it, they drew the old list and never heard of the new one.
    private(set) var snapshot: LiveSnapshot {
        get {
            access(keyPath: \.snapshot)
            return current
        }
        set {
            current = newValue
            withMutation(keyPath: \.snapshot) {}
        }
    }
    @ObservationIgnored private var current = LiveSnapshot()
    /// Goes up each time the list is to go back to its top.
    private(set) var returnsToTop = 0
    var isChoosingFilter = false
    /// Set while a finger moves the list.
    @ObservationIgnored var isHeld = false
    var onWatch: (Lurk.core.model.Stream) -> Void = { _ in }
    /// Told the rows of a new list before it is shown.
    @ObservationIgnored var willShow: ([StreamRowModel]) -> Void = { _ in }

    /// Told after a new state has been copied, before anything is drawn from it.
    @ObservationIgnored var didShow: () -> Void = {}

    @ObservationIgnored private let feed: any LiveFeed
    @ObservationIgnored private let patience: Duration
    @ObservationIgnored private let now: () -> ContinuousClock.Instant
    @ObservationIgnored private let copy: (Lurk.feature.browse.TopLiveUiState) -> LiveSnapshot
    @ObservationIgnored private var openedAt: ContinuousClock.Instant?

    /// A second tap this soon after a first one is the same wish.
    private static let again = Duration.milliseconds(700)

    /// `patience` is how long `refresh` waits for a refresh to show before it gives up on seeing one.
    init(
        feed: any LiveFeed, patience: Duration = .seconds(1),
        now: @escaping () -> ContinuousClock.Instant = { .now },
        copy: @escaping (Lurk.feature.browse.TopLiveUiState) -> LiveSnapshot = { LiveSnapshot($0) }
    ) {
        self.feed = feed
        self.patience = patience
        self.now = now
        self.copy = copy
    }

    /// Takes in every state until cancelled. The core loads only meanwhile.
    func follow() async {
        await feed.follow { state in
            let next = copy(state)
            willShow(next.rows)
            snapshot = next
            didShow()
        }
    }

    func open(_ row: StreamRowModel) {
        let time = now()
        if let openedAt, time - openedAt < Self.again { return }
        openedAt = time
        onWatch(row.stream)
    }

    func nearEnd() {
        guard snapshot.canLoadMore, !snapshot.loadingMore else { return }
        feed.send(Lurk.feature.browse.TopLiveIntent.LoadMore.shared)
    }

    func choose(_ filter: ChannelFilter) {
        isChoosingFilter = false
        if filter != snapshot.filter { toTop() }
        feed.send(Lurk.feature.browse.TopLiveIntent.SelectFilter(filter: filter.filter))
    }

    /// Asks for the list again, and returns when the answer is in and the list is let go, or the task is cancelled.
    /// The system's control makes the list jump when it ends under a finger.
    func refresh() async {
        askAgain()
        // An answer that changes nothing may never be seen. After a while, not refreshing is taken as answered.
        let unseen = ContinuousClock.now + patience
        var wasSeen = false
        while !Task.isCancelled {
            // The core is asked, not the copy, which stands still while the list isn't followed.
            if feed.current.refreshing {
                wasSeen = true
            } else if !isHeld, wasSeen || ContinuousClock.now >= unseen {
                return
            }
            try? await Task.sleep(for: .milliseconds(50))
        }
    }

    /// Asks for the list again without waiting for it.
    func askAgain() {
        feed.send(Lurk.feature.browse.TopLiveIntent.Refresh.shared)
    }

    /// Asks the service that failed, or everything again when no single one is to blame.
    func retry() {
        switch snapshot.page {
        case let .channels(failed?), let .notResponding(failed?):
            retry(failed)
        default:
            askAgain()
        }
    }

    /// Asks one service again for the page that failed.
    func retry(_ service: Service) {
        feed.send(Lurk.feature.browse.TopLiveIntent.Retry(platform: service.platform))
    }

    func toTop() {
        returnsToTop += 1
    }
}
