import SwiftUI

@main
struct LurkTVApp: App {
    /// Only made here: a second core would share services with the first.
    private let core: Core
    private let model: TVModel
    private let watch: WatchModel

    init() {
        let core = Core(tv: true)
        self.core = core
        model = TVModel(
            live: LiveModel(feed: CoreLiveFeed(list: core.shared.topLive())),
            spotlight: CoreSpotlightFeed(spotlight: core.shared.spotlight())
        )
        watch = WatchModel(feed: CoreWatchFeed(watch: core.shared.watch()), player: core.player)
        model.watches(with: watch)
    }

    var body: some Scene {
        WindowGroup {
            page.lurkTheme()
        }
    }

    @ViewBuilder private var page: some View {
        #if DEBUG
            if let run = WatchRun(core: core) {
                run
            } else if let sample = SampleApp(player: core.player) {
                sample
            } else if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil {
                // Tests make their own pages. This one would load real lists beside them.
                EmptyPage()
            } else {
                root
            }
        #else
            root
        #endif
    }

    private var root: some View {
        TVRoot(model: model) { TVStream(watch: watch) }
    }
}
