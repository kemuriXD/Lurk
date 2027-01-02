#if DEBUG
    import LurkShared
    import SwiftUI

    /// The app with channels that no one has, for the tests that press the remote's buttons. `LURK_SAMPLE` names how
    /// it starts, and the remote's play/pause button moves the lists on. `LURK_STREAM` names what becomes of a stream.
    /// `LURK_CHAT` is how many messages come each second.
    /// `LURK_MENUS` is a file that gets one more letter each time the system's menu takes the focus from the page.
    struct SampleApp: View {
        private let feed: SampleFeed
        private let spotlight: SampleSpotlight
        private let model: TVModel
        private let watch: WatchModel
        private let chat: TVChatModel
        private let isBusy: Bool

        /// `player` never has anything to play here.
        init?(player: LurkPlayer) {
            let name = ProcessInfo.processInfo.environment["LURK_SAMPLE"]
            guard let start = name.flatMap(SampleFeed.Start.init) else { return nil }
            let feed = SampleFeed(start)
            let spotlight = SampleSpotlight(start)
            let model = TVModel(live: LiveModel(feed: feed), spotlight: spotlight)
            let watch = WatchModel(feed: SampleWatch(), player: player)
            let chat = TVChatModel(chat: ChatModel(feed: SampleChatFeed(), clock: SampleFiles.clock()))
            model.watches(with: watch, chat: chat)
            model.onWatch = {
                feed.opened($0)
                spotlight.opened($0)
                chat.chat.opens()
                watch.open($0)
            }
            self.feed = feed
            self.spotlight = spotlight
            self.model = model
            self.watch = watch
            self.chat = chat
            isBusy = start == .busy
        }

        var body: some View {
            TVRoot(model: model) {
                TVStream(watch: watch, chat: chat)
            }
            .onPlayPauseCommand {
                feed.moveOn()
                spotlight.moveOn()
            }
            // The next press comes before the step is drawn then.
            .onChange(of: model.focused) { if isBusy, model.focused != nil { Thread.sleep(forTimeInterval: 0.25) } }
            .onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) { news in
                let context = news.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext
                if context?.nextFocusedItem is UICollectionViewCell,
                    !(context?.previouslyFocusedItem is UICollectionViewCell)
                {
                    countMenu()
                }
            }
        }

        private func countMenu() {
            guard let path = ProcessInfo.processInfo.environment["LURK_MENUS"] else { return }
            let before = (try? String(contentsOfFile: path, encoding: .utf8)) ?? ""
            try? (before + "|").write(toFile: path, atomically: true, encoding: .utf8)
        }
    }
#endif
