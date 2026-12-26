#if DEBUG
    import AVFoundation
    import LurkShared
    import SwiftUI

    /// Watches one live channel without any controls and logs how it goes, for measurements on a device. Only in debug
    /// builds, and only when the app is started with these in its environment:
    ///
    /// - `LURK_WATCH`: `twitch` or `kick`
    /// - `LURK_SKIP`: how many of the biggest channels to leave out, 0 without it
    /// - `LURK_SECONDS`: how long, 60 without it
    struct WatchRun: View {
        let core: Core
        private let kick: Bool

        private static let settings = ProcessInfo.processInfo.environment

        /// nil unless the app was started for this.
        init?(core: Core) {
            switch Self.settings["LURK_WATCH"] {
            case "twitch": kick = false
            case "kick": kick = true
            default: return nil
            }
            self.core = core
        }

        var body: some View {
            PlayerSurface(player: core.player).ignoresSafeArea().task { await run() }
        }

        private func run() async {
            guard let stream = await channel() else { return log("no live channel") }
            let watch = core.shared.watch()
            let asked = ContinuousClock.now
            watch.onIntent(intent: Lurk.feature.player.WatchIntent.Open(stream: stream))
            var views: [String] = []
            let seconds = Self.settings["LURK_SECONDS"].flatMap(Int.init) ?? 60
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
            while ContinuousClock.now - asked < .seconds(seconds) {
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
            log("at the end: \(health())")
            follow.cancel()
            watch.onIntent(intent: Lurk.feature.player.WatchIntent.Close.shared)
            try? await Task.sleep(for: .seconds(2))
            log("closed, screen kept on: \(UIApplication.shared.isIdleTimerDisabled)")
            log("done")
        }

        private func channel() async -> Lurk.core.model.Stream? {
            let list = core.shared.topLive()
            let collector = Task { for try await _ in list.state.asAsyncSequence() {} }
            defer { collector.cancel() }
            let skip = Self.settings["LURK_SKIP"].flatMap(Int.init) ?? 0
            for _ in 0..<60 {
                try? await Task.sleep(for: .milliseconds(500))
                let streams = list.state.value.streams.filter { ($0.channel.platform == .KICK) == kick }
                if streams.count > skip { return streams[skip] }
            }
            return nil
        }

        private func health() -> String {
            let delay = core.shared.player.stats.value?.latency.map { "\($0.inWholeMilliseconds) ms" } ?? "unknown"
            guard let item = core.player.current?.item else { return "nothing loaded" }
            let access = item.accessLog()?.events ?? []
            let stalls = access.map(\.numberOfStalls).reduce(0) { $0 + max(0, $1) }
            let dropped = access.map(\.numberOfDroppedVideoFrames).reduce(0) { $0 + max(0, $1) }
            let size = "\(Int(item.presentationSize.width))x\(Int(item.presentationSize.height))"
            return "position \(Int(item.currentTime().seconds)) s, delay \(delay), \(size), \(stalls) stalls, "
                + "\(dropped) dropped frames, \(footprint()) MB"
        }

        /// What the system charges the app for. The video decoder runs in another process.
        private func footprint() -> Int {
            var info = task_vm_info_data_t()
            var count = mach_msg_type_number_t(MemoryLayout<task_vm_info_data_t>.size / MemoryLayout<natural_t>.size)
            let result = withUnsafeMutablePointer(to: &info) {
                $0.withMemoryRebound(to: integer_t.self, capacity: Int(count)) {
                    task_info(mach_task_self_, task_flavor_t(TASK_VM_INFO), $0, &count)
                }
            }
            return result == KERN_SUCCESS ? Int(info.phys_footprint / 1_048_576) : -1
        }

        private func log(_ line: String) {
            LurkPlayer.systemLog("run: \(line)")
            print("run: \(line)")
            fflush(stdout)
        }
    }
#endif
