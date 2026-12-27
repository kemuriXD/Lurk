import SwiftUI

@main
struct LurkTVApp: App {
    /// Only made here: a second core would share services with the first.
    private let core = Core(tv: true)

    var body: some Scene {
        WindowGroup {
            #if DEBUG
                if let run = WatchRun(core: core) { run } else { page }
            #else
                page
            #endif
        }
    }

    private var page: some View { EmptyPage().lurkTheme() }
}
