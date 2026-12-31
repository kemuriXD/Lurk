#if DEBUG
    import LurkShared
    import UIKit

    /// A Spotlight that a test decides about. It answers the focus the way the core does: a channel becomes the big
    /// one after a moment, and a row is on its way until the one above it has the focus.
    @MainActor
    final class SampleSpotlight: SpotlightFeed {
        typealias State = Lurk.feature.browse.SpotlightUiState
        typealias Page = Lurk.feature.browse.LivePage

        private let start: SampleFeed.Start
        private let names = ["Sandbox Worlds", "Just Chatting", "Slow Travel", "Night Drive", "Field Works"]
        private var follower: AsyncStream<State>.Continuation?
        private var isWaiting: Bool
        private var minutes = 0
        private var row = 0
        private var picked = 0
        /// Which row the big channel is from.
        private var pickedRow = 0
        private var picking: Task<Void, Never>?
        private var gone: Set<String> = []
        private var isDown: Bool
        private var hasFirstRow = true
        /// `lateRows`: the last row that has been asked for. And also for `rowsAtTheFocus`: those that are here.
        private var asked = 1
        private var arrived: Set<Int> = [0, 1]

        init(_ start: SampleFeed.Start) {
            self.start = start
            isDown = [.oneDown, .staysDown].contains(start)
            isWaiting = [.loading, .offline, .quiet, .downAtFirst].contains(start)
            hasFirstRow = start != .downAtFirst
            if start == .rowsAtTheFocus { arriveAtTheFocus() }
        }

        /// A minute later: every number is another, or what kept the channels away is over.
        func moveOn() {
            minutes += 1
            isWaiting = false
            show()
        }

        func opened(_ stream: Lurk.core.model.Stream) {
            if start == .leaving { gone.insert(stream.displayName) }
        }

        func follow(_ receive: (State) -> Void) async {
            let (states, continuation) = AsyncStream.makeStream(of: State.self)
            follower = continuation
            receive(state())
            for await state in states { receive(state) }
        }

        func focus(row id: String, channel: String?) {
            row = names.firstIndex { Self.id($0) == id }.map { $0 + 1 } ?? 0
            if start == .lateRows { ask() }
            show()
            picking?.cancel()
            guard let channel else { return }
            let place = row
            picking = Task {
                try? await Task.sleep(for: .milliseconds(300))
                let index = channels(in: place).firstIndex { Lurk.feature.common.getKey($0) == channel }
                guard !Task.isCancelled, let index else { return }
                (pickedRow, picked) = (place, index)
                show()
            }
        }

        func refresh() {
            moveOn()
            guard start == .downAtFirst, !hasFirstRow else { return }
            Task {
                try? await Task.sleep(for: .milliseconds(500))
                hasFirstRow = true
                show()
            }
        }

        func retry(_: Service) {
            isDown = start == .staysDown
            show()
        }

        private func ask() {
            while asked <= row {
                asked += 1
                let next = asked
                Task {
                    try? await Task.sleep(for: .milliseconds(500))
                    arrived.insert(next)
                    show()
                }
            }
        }

        /// `row` is still the one above: the system tells the app about the focus after it has told this.
        private func arriveAtTheFocus() {
            NotificationCenter.default.addObserver(
                forName: UIFocusSystem.didUpdateNotification, object: nil, queue: nil
            ) { [weak self] _ in
                MainActor.assumeIsolated {
                    guard let self else { return }
                    self.arrived.insert(self.row + 1)
                    self.show()
                }
            }
        }

        private func show() {
            follower?.yield(state())
        }

        private func state() -> State {
            guard !isWaiting else {
                let page: Page =
                    switch start {
                    case .offline: Page.Offline.shared
                    case .downAtFirst: Page.NotResponding(platform: nil)
                    case .quiet: Page.Quiet(on: nil, instead: nil)
                    default: Page.Loading.shared
                    }
                return State(picked: nil, rows: [], page: page)
            }
            let rows = ((hasFirstRow ? 0 : 1)...names.count).map { place in
                let isHere =
                    switch start {
                    // Nothing below the first row arrives before the test says so.
                    case .slowRows: place == 0 || minutes > 0
                    case .lateRows, .rowsAtTheFocus: arrived.contains(place)
                    default: place <= row + 1
                    }
                return Lurk.feature.browse.SpotlightRow(
                    id: place == 0 ? "live" : Self.id(names[place - 1]), category: place == 0 ? nil : names[place - 1],
                    streams: isHere ? channels(in: place) : [], loading: !isHere
                )
            }
            let failed: Lurk.core.model.Platform? = isDown ? .KICK : nil
            let from = channels(in: pickedRow)
            return State(
                picked: from[min(picked, from.count - 1)], rows: rows, page: Page.Channels(notResponding: failed)
            )
        }

        /// Twenty in each row, but one alone in the third.
        private func channels(in place: Int) -> [Lurk.core.model.Stream] {
            (0..<(place == 2 ? 1 : 20)).map { index in
                SampleFeed.stream(
                    place * 100 + index, viewers: Int64(9000 - index * 50 + minutes * 700), minutes: minutes,
                    category: place == 0 ? names[index % names.count] : names[place - 1]
                )
            }
            .filter { !gone.contains($0.displayName) && !(isDown && $0.channel.platform == .KICK) }
        }

        private static func id(_ category: String) -> String { "category:\(category.lowercased())" }
    }
#endif
