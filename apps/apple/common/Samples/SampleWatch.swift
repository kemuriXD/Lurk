#if DEBUG
    import Foundation
    import LurkShared

    /// The core's watching screen with streams that no one sends. It answers the viewer as the core does.
    @MainActor
    final class SampleWatch: WatchFeed {
        typealias State = Lurk.feature.player.WatchUiState
        typealias View = Lurk.feature.player.WatchView
        typealias Intent = Lurk.feature.player.WatchIntent

        /// What becomes of the stream that is opened first. Every one after it plays.
        enum Start: String {
            /// It goes on starting.
            case waits
            case plays, breaks, wontPlay, ends
            /// It plays, and the channels to switch to take their time.
            case slowOthers
            /// It plays, and its controls stay until they are sent away.
            case keepsControls
            /// It plays, and has fallen behind live until it is sent there or paused.
            case behind
        }

        private let start: Start
        private(set) var current: State
        private var follower: AsyncStream<State>.Continuation?
        private var stream: Lurk.core.model.Stream?
        private var view = View.STARTING
        private var controls = true
        private var switching = false
        private var others: [Lurk.core.model.Stream] = []
        private var isFirst = true
        private var playsOnReturn = false
        private var isBehind = false
        private var leftAt = ContinuousClock.now
        private var next: Task<Void, Never>?
        private var hiding: Task<Void, Never>?
        private var offering: Task<Void, Never>?

        init() {
            let name = ProcessInfo.processInfo.environment["LURK_STREAM"]
            start = name.flatMap(Start.init) ?? .waits
            current = State(
                stream: nil, view: .STARTING, buffering: false, controls: true, live: false, backToLive: false,
                switching: false, switchTo: []
            )
        }

        func follow(_ receive: (State) -> Void) async {
            let (states, continuation) = AsyncStream.makeStream(of: State.self)
            follower = continuation
            receive(current)
            for await state in states { receive(state) }
        }

        func send(_ intent: Intent) {
            switch intent {
            case let open as Intent.Open: load(open.stream)
            case let other as Intent.SwitchTo: load(other.stream)
            case is Intent.Close: close()
            case is Intent.Tap: tap()
            case is Intent.Press: press()
            case let list as Intent.ShowSwitch: showSwitch(list.on)
            default: play(intent)
            }
        }

        private func play(_ intent: Intent) {
            switch intent {
            case is Intent.PlayPause:
                isBehind = false
                become(view == .PAUSED ? .PLAYING : .PAUSED)
            case is Intent.BackToLive:
                isBehind = false
                become(.PLAYING)
            case is Intent.Reload, is Intent.TryAgain: load(stream)
            case is Intent.AppLeft:
                playsOnReturn = view == .PLAYING
                leftAt = .now
                if playsOnReturn { become(.PAUSED) }
            case is Intent.AppReturned:
                if playsOnReturn, leftAt.duration(to: .now) <= .seconds(30) { become(.PLAYING) }
            default: break
            }
        }

        private func load(_ opened: Lurk.core.model.Stream?) {
            stream = opened
            switching = false
            isBehind = isFirst && start == .behind
            become(.STARTING)
            let then: View =
                switch isFirst ? start : .plays {
                case .waits: .STARTING
                case .plays, .slowOthers, .keepsControls, .behind: .PLAYING
                case .breaks: .RECONNECTING
                case .wontPlay: .WONT_PLAY
                case .ends: .ENDED
                }
            isFirst = false
            next = after(.milliseconds(300)) { $0.become(then) }
        }

        private func close() {
            stream = nil
            become(.STARTING)
        }

        private func become(_ new: View) {
            next?.cancel()
            view = new
            press()
        }

        private var canHide: Bool { view == .PLAYING && !switching }

        private func tap() {
            guard canHide else { return }
            hiding?.cancel()
            controls.toggle()
            show()
        }

        private func press() {
            hiding?.cancel()
            controls = true
            if canHide, start != .keepsControls {
                hiding = after(.seconds(5)) {
                    $0.controls = false
                    $0.show()
                }
            }
            show()
        }

        private func showSwitch(_ isOn: Bool) {
            switching = isOn
            press()
        }

        private func show() {
            let offers = stream != nil && (switching || view == .WONT_PLAY || view == .ENDED)
            if !offers {
                offering?.cancel()
                offering = nil
                others = []
            } else if offering == nil {
                offering = after(.milliseconds(start == .slowOthers ? 2000 : 100)) {
                    $0.others = (1...4).map { SampleFeed.stream(900 + $0, viewers: 5000, minutes: 0) }
                    $0.show()
                }
            }
            current = State(
                stream: stream, view: view, buffering: false, controls: controls || !canHide,
                live: view == .PLAYING && !isBehind, backToLive: view == .PLAYING && isBehind,
                switching: switching, switchTo: others
            )
            follower?.yield(current)
        }

        private func after(_ time: Duration, _ act: @escaping (SampleWatch) -> Void) -> Task<Void, Never> {
            Task { [weak self] in
                try? await Task.sleep(for: time)
                if !Task.isCancelled, let self { act(self) }
            }
        }
    }
#endif
