import SwiftUI

@main
struct LurkApp: App {
    @UIApplicationDelegateAdaptor(PhoneDelegate.self) private var delegate
    /// Only made here: a second core would share services with the first.
    private let core: Core
    private let phone: PhoneModel

    init() {
        let core = Core(tv: false)
        let live = LiveModel(feed: CoreLiveFeed(list: core.shared.topLive()))
        let watch = WatchModel(feed: CoreWatchFeed(watch: core.shared.watch()), player: core.player)
        let chat = ChatModel(feed: CoreChatFeed(chat: core.shared.chat()))
        self.core = core
        #if DEBUG
            phone = SamplePhone.make(player: core.player) ?? PhoneModel(live: live, watch: watch, chat: chat)
        #else
            phone = PhoneModel(live: live, watch: watch, chat: chat)
        #endif
        BarLetters.use()
    }

    var body: some Scene {
        WindowGroup {
            #if DEBUG
                if let run = WatchRun(core: core) { run } else { page }
            #else
                page
            #endif
        }
    }

    private var page: some View {
        start.lurkTheme()
    }

    @ViewBuilder private var start: some View {
        #if DEBUG
            // Tests make their own pages. This one would load real lists beside them.
            if ProcessInfo.processInfo.environment["XCTestConfigurationFilePath"] != nil {
                EmptyPage()
            } else {
                root
            }
        #else
            root
        #endif
    }

    private var root: some View {
        PhoneRoot(model: phone).onAppear { [delegate] in phone.onTurn = { delegate.allow($0) } }
    }
}
