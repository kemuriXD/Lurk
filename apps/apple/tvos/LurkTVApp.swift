import SwiftUI

@main
struct LurkTVApp: App {
    /// Only made here: a second core would share services with the first.
    private let core: Core
    private let model: TVModel
    private let watch: WatchModel
    private let chat: TVChatModel

    init() {
        let core = Core(tv: true)
        self.core = core
        model = TVModel(
            live: LiveModel(feed: CoreLiveFeed(list: core.shared.topLive())),
            spotlight: CoreSpotlightFeed(spotlight: core.shared.spotlight())
        )
        watch = WatchModel(feed: CoreWatchFeed(watch: core.shared.watch()), player: core.player)
        chat = TVChatModel(chat: ChatModel(feed: CoreChatFeed(chat: core.shared.chat())))
        model.watches(with: watch, chat: chat)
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
        TVRoot(model: model) { TVStream(watch: watch, chat: chat) }
    }
}
