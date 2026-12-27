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
        // Where the watching screen takes over from a tap on a stream.
        live.onWatch = { _ in }
        self.core = core
        phone = PhoneModel(live: live)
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
                PhoneRoot(model: phone)
            }
        #else
            PhoneRoot(model: phone)
        #endif
    }
}
