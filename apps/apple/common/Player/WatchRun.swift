#if DEBUG
    import AVFoundation
    import LurkShared
    import SwiftUI

    /// Watches one live channel without any controls and logs how it goes, for measurements on a device. Only in debug
    /// builds, and only when the app is started with these in its environment:
    ///
    /// - `LURK_WATCH`: `twitch`, `kick`, or `nothing` for chat alone
    /// - `LURK_SKIP`: how many of the biggest channels to leave out, 0 without it
    /// - `LURK_SECONDS`: how long, 60 without it
    /// - `LURK_CHAT`: how many messages that nobody wrote come each second, or `core` for the stream's own. Without it
    ///   there is no chat.
    /// - `LURK_STILL`: after how many seconds no message comes any more. Their emotes go on moving.
    /// - `LURK_PAUSES`: how often to pause, and `LURK_PAUSED` for how many seconds, 15 without it
    /// - `LURK_SILENT`: no sound
    struct WatchRun: View {
        let core: Core
        private let platform: Lurk.core.model.Platform?
        @State private var chat: ChatModel

        private static let settings = ProcessInfo.processInfo.environment

        /// nil unless the app was started for this.
        init?(core: Core) {
            switch Self.settings["LURK_WATCH"] {
            case "twitch": platform = .TWITCH
            case "kick": platform = .KICK
            case "nothing": platform = nil
            default: return nil
            }
            self.core = core
            let chat =
                Self.settings["LURK_CHAT"] == "core"
                ? ChatModel(feed: CoreChatFeed(chat: core.shared.chat()))
                : ChatModel(feed: SampleChatFeed(), clock: SampleFiles.clock())
            _chat = State(initialValue: chat)
        }

        var body: some View {
            picture.task { await chat.followChoices() }.task {
                if let platform { await run(on: platform) } else { await runChat() }
            }
        }

        private static let hasChat = settings["LURK_CHAT"] != nil
        private static let seconds = settings["LURK_SECONDS"].flatMap(Int.init) ?? 60

        @ViewBuilder private var picture: some View {
            #if os(tvOS)
                ZStack(alignment: .topLeading) {
                    PlayerSurface(player: core.player)
                        .at(chat.choices.pictureBeside ?? CGRect(origin: .zero, size: TVChatPlan.page))
                    if Self.hasChat { TVChatBox(tv: TVChatModel(chat: chat)).task { await followChat() } }
                }
                .ignoresSafeArea()
                .environment(\.colors, Tokens.dark)
            #else
                VStack(spacing: 0) {
                    PlayerSurface(player: core.player).aspectRatio(16 / 9, contentMode: .fit)
                    if Self.hasChat { ChatPage(chat: chat, room: .under(bottom: 34)).task { await followChat() } }
                }
                .ignoresSafeArea(edges: .bottom)
            #endif
        }

        #if os(tvOS)
            /// `LURK_BOX`: what is different about chat, such as "docked,clear".
            private func place() {
                let words = Self.settings["LURK_BOX"]?.split(separator: ",").map(String.init) ?? []
                chat.choose(.frosted(!words.contains("clear")))
                if words.contains("docked") { chat.choose(.docked) }
                if words.contains("over") { [.docked, .dockedOver(true)].forEach(chat.choose) }
                if words.contains("wide") { [.width(.wide), .dockedWidth(.wide)].forEach(chat.choose) }
            }
        #endif

        private func followChat() async {
            #if os(tvOS)
                place()
            #endif
            let following = Task { await chat.follow() }
            await withTaskCancellationHandler {
                if let still = Self.settings["LURK_STILL"].flatMap(Int.init) {
                    try? await Task.sleep(for: .seconds(still))
                    following.cancel()
                }
                await following.value
            } onCancel: {
                following.cancel()
            }
        }

        /// After the first messages have settled.
        private func runChat() async {
            try? await Task.sleep(for: .seconds(5))
            await measure(Self.seconds)
            log("done")
        }

        private func measure(_ seconds: Int) async {
            let meter = FrameMeter()
            let (ticks, draws) = (chat.clock.ticks, chat.clock.draws)
            meter.begin()
            for second in 1...max(1, seconds) {
                try? await Task.sleep(for: .seconds(1))
                if second % 60 == 0 { log("after \(second) s: \(Int(FrameMeter.footprint)) MB") }
            }
            log("frames: \(meter.end())")
            let (ticked, drew) = ((chat.clock.ticks - ticks) / seconds, (chat.clock.draws - draws) / seconds)
            log("emotes: \(ticked) ticks a second, \(drew) of them drew")
        }

        private func run(on platform: Lurk.core.model.Platform) async {
            guard let stream = await channel(on: platform) else { return log("no live channel") }
            let watch = core.shared.watch()
            let asked = ContinuousClock.now
            watch.onIntent(intent: Lurk.feature.player.WatchIntent.Open(stream: stream))
            var views: [String] = []
            let silence = Task {
                while !Task.isCancelled, Self.settings["LURK_SILENT"] != nil {
                    core.player.current?.player.volume = 0
                    try? await Task.sleep(for: .milliseconds(5))
                }
            }
            defer { silence.cancel() }
            let follow = Task {
                for try await state in watch.state.asAsyncSequence() {
                    let view = "\(state.view)\(state.buffering ? " buffering" : "")"
                    guard view != views.last else { continue }
                    views.append(view)
                    log("\(view) after \(ContinuousClock.now - asked)")
                }
            }
            var firstPicture = false
            var nextLine = 10
            let measuring = Task {
                guard Self.hasChat else { return }
                try? await Task.sleep(for: .seconds(20))
                await measure(Self.seconds - 22)
            }
            let pauses = Self.settings["LURK_PAUSES"].flatMap(Int.init) ?? 0
            if pauses > 0 { await pause(pauses, watch) }
            while pauses == 0, ContinuousClock.now - asked < .seconds(Self.seconds) {
                try? await Task.sleep(for: .milliseconds(20))
                if !firstPicture, core.player.current?.layer.isReadyForDisplay == true {
                    firstPicture = true
                    log("first picture after \(ContinuousClock.now - asked)")
                }
                if ContinuousClock.now - asked >= .seconds(nextLine) {
                    log("at \(nextLine) s: \(health())")
                    nextLine += nextLine < 60 ? 10 : 60
                }
            }
            await measuring.value
            log("at the end: \(health()), \(chat.rows.count) messages")
            follow.cancel()
            watch.onIntent(intent: Lurk.feature.player.WatchIntent.Close.shared)
            try? await Task.sleep(for: .seconds(2))
            log("closed, screen kept on: \(UIApplication.shared.isIdleTimerDisabled)")
            log("done")
        }

        /// How far behind live the picture is before each pause, and how far after it.
        private func pause(_ times: Int, _ watch: Lurk.feature.player.WatchViewModel) async {
            let length = Self.settings["LURK_PAUSED"].flatMap(Int.init) ?? 15
            try? await Task.sleep(for: .seconds(25))
            for time in 1...times {
                let before = behind()
                watch.onIntent(intent: Lurk.feature.player.WatchIntent.PlayPause.shared)
                try? await Task.sleep(for: .seconds(length))
                watch.onIntent(intent: Lurk.feature.player.WatchIntent.PlayPause.shared)
                try? await Task.sleep(for: .seconds(3))
                let soon = behind()
                try? await Task.sleep(for: .seconds(17))
                log("pause \(time): behind \(before), 3 s after \(soon), 20 s after \(behind()), \(stalls) stalls")
            }
        }

        private func behind() -> String {
            core.player.current?.dateOnScreen.map { String(format: "%.2f", Date.now.timeIntervalSince($0)) }
                ?? "unknown"
        }

        private var stalls: Int {
            let access = core.player.current?.item.accessLog()?.events ?? []
            return access.map(\.numberOfStalls).reduce(0) { $0 + max(0, $1) }
        }

        private func channel(on platform: Lurk.core.model.Platform) async -> Lurk.core.model.Stream? {
            let list = core.shared.topLive()
            let collector = Task { for try await _ in list.state.asAsyncSequence() {} }
            defer { collector.cancel() }
            let skip = Self.settings["LURK_SKIP"].flatMap(Int.init) ?? 0
            for _ in 0..<60 {
                try? await Task.sleep(for: .milliseconds(500))
                let streams = list.state.value.streams.filter { $0.channel.platform == platform }
                if streams.count > skip { return streams[skip] }
            }
            return nil
        }

        private func health() -> String {
            let delay = core.shared.player.stats.value?.latency.map { "\($0.inWholeMilliseconds) ms" } ?? "unknown"
            guard let item = core.player.current?.item else { return "nothing loaded" }
            let access = item.accessLog()?.events ?? []
            let dropped = access.map(\.numberOfDroppedVideoFrames).reduce(0) { $0 + max(0, $1) }
            let size = "\(Int(item.presentationSize.width))x\(Int(item.presentationSize.height))"
            return "position \(Int(item.currentTime().seconds)) s, delay \(delay), \(size), \(stalls) stalls, "
                + "\(dropped) dropped frames, \(Int(FrameMeter.footprint)) MB"
        }

        private func log(_ line: String) {
            LurkPlayer.systemLog("run: \(line)")
            print("run: \(line)")
            fflush(stdout)
        }
    }
#endif
