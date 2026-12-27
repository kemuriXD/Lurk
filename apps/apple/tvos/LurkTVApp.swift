import SwiftUI

@main
struct LurkTVApp: App {
    /// Only made here: a second core would share services with the first.
    private let core = Core(tv: true)

    var body: some Scene {
        WindowGroup {
            EmptyPage().lurkTheme()
        }
    }
}
