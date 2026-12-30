#if DEBUG
    import LurkShared
    import SwiftUI

    /// The app with channels that no one has, for the tests that press the remote's buttons. `LURK_SAMPLE` names how
    /// it starts, and the remote's play/pause button moves the lists on. `LURK_STREAM` names what becomes of a stream.
    struct SampleApp: View {
        private let feed: SampleFeed
        private let spotlight: SampleSpotlight
        private let model: TVModel
        private let watch: WatchModel
        private let isBusy: Bool

        /// `player` never has anything to play here.
        init?(player: LurkPlayer) {
            let name = ProcessInfo.processInfo.environment["LURK_SAMPLE"]
            guard let start = name.flatMap(SampleFeed.Start.init) else { return nil }
            let feed = SampleFeed(start)
            let spotlight = SampleSpotlight(start)
            let model = TVModel(live: LiveModel(feed: feed), spotlight: spotlight)
            let watch = WatchModel(feed: SampleWatch(), player: player)
            model.watches(with: watch)
            model.onWatch = {
                feed.opened($0)
                spotlight.opened($0)
                watch.open($0)
            }
            self.feed = feed
            self.spotlight = spotlight
            self.model = model
            self.watch = watch
            isBusy = start == .busy
        }

        var body: some View {
            TVRoot(model: model) {
                TVStream(watch: watch)
            }
            .onPlayPauseCommand {
                feed.moveOn()
                spotlight.moveOn()
            }
            // The next press comes before the step is drawn then.
            .onChange(of: model.focused) { if isBusy, model.focused != nil { Thread.sleep(forTimeInterval: 0.25) } }
        }
    }
#endif
