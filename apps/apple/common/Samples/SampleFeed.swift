#if DEBUG
    import LurkShared

    /// A Browse list that a test decides about.
    @MainActor
    final class SampleFeed: LiveFeed {
        typealias State = Lurk.feature.browse.TopLiveUiState
        typealias Page = Lurk.feature.browse.LivePage

        enum Start: String {
            case channels, loading, offline, quiet, oneDown
            /// Kick fails again each time it is asked.
            case staysDown
            /// The channel that is opened has gone once its stream is closed.
            case leaving
            /// The rows of Spotlight below the first take their time.
            case slowRows
            /// Each of them arrives a while after the one above it had the focus.
            case lateRows
            /// Each of them arrives when the focus reaches it, before the app has been told so.
            case rowsAtTheFocus
            /// Spotlight gets no answer until it asks again, and then its first row comes last.
            case downAtFirst
            /// The first Kick channel is in the second row.
            case kickLater
            /// Every step of the focus takes the app longer than the viewer takes to press again.
            case busy
        }

        private let start: Start
        private(set) var current: State
        private var follower: AsyncStream<State>.Continuation?
        private var filter = Lurk.feature.common.PlatformFilter.ALL
        private var minutes = 0
        private var gone: Set<String> = []
        private var isDown: Bool

        init(_ start: Start) {
            self.start = start
            isDown = [.oneDown, .staysDown].contains(start)
            current = Self.state([], page: Page.Loading.shared)
            switch start {
            case .loading: break
            case .offline: current = Self.state([], page: Page.Offline.shared)
            case .quiet:
                filter = .KICK
                current = Self.state([], filter: .KICK, page: Page.Quiet(on: .KICK, instead: .TWITCH))
            case .channels, .oneDown, .staysDown, .leaving, .slowRows, .lateRows, .rowsAtTheFocus,
                .downAtFirst, .kickLater, .busy:
                current = channels()
            }
        }

        /// A minute later: every number is another, or what kept the list away is over.
        func moveOn() {
            minutes += 1
            show(channels())
        }

        func opened(_ stream: Lurk.core.model.Stream) {
            guard start == .leaving else { return }
            gone.insert(stream.displayName)
            current = channels()
        }

        func follow(_ receive: (State) -> Void) async {
            let (states, continuation) = AsyncStream.makeStream(of: State.self)
            follower = continuation
            receive(current)
            for await state in states { receive(state) }
        }

        func send(_ intent: any Lurk.feature.browse.TopLiveIntent) {
            switch intent.sealedType() {
            case let .selectFilter(select):
                filter = select.value.filter
                show(channels())
            case .retry:
                isDown = start == .staysDown
                show(channels())
            default: break
            }
        }

        private func show(_ state: State) {
            current = state
            follower?.yield(state)
        }

        private func channels() -> State {
            let all = (0..<120).filter { start != .kickLater || $0 > 7 || $0 % 3 != 2 }.map { index in
                Self.stream(index, viewers: Int64(9000 - index * 50 + minutes * 7), minutes: minutes)
            }
            let shown = all.filter { stream in
                let service = stream.channel.platform
                let isMissing = isDown && service == .KICK
                let isChosen = filter == .ALL || (filter == .KICK) == (service == .KICK)
                return isChosen && !isMissing && !gone.contains(stream.displayName)
            }
            let failed: Lurk.core.model.Platform? = isDown ? .KICK : nil
            return Self.state(shown, filter: filter, page: Page.Channels(notResponding: failed))
        }

        private static func state(
            _ streams: [Lurk.core.model.Stream], filter: Lurk.feature.common.PlatformFilter = .ALL, page: Page
        ) -> State {
            State(
                filter: filter, streams: streams, slices: [:], canLoadMore: false, loadingMore: false,
                loadMoreErrors: [:], retrying: [], refreshing: false, page: page
            )
        }

        static func stream(
            _ index: Int, viewers: Int64, minutes: Int, category: String = "Sandbox Worlds"
        ) -> Lurk.core.model.Stream {
            let platform: Lurk.core.model.Platform = index % 3 == 2 ? .KICK : .TWITCH
            return Lurk.core.model.Stream(
                channel: Lurk.core.model.ChannelRef(platform: platform, login: "channel\(index)"), channelId: "",
                displayName: "Channel\(index)", title: "Minute \(minutes)",
                category: Lurk.core.model.Category(
                    platform: platform, id: "0", name: category, boxArtUrl: nil, viewers: nil
                ),
                viewers: viewers, startedAt: nil, thumbnailUrl: nil, avatarUrl: nil, tags: [], language: nil
            )
        }
    }
#endif
