import SwiftUI

@main
struct LurkApp: App {
    /// Only made here: a second core would share services with the first.
    private let core = Core(tv: false)

    var body: some Scene {
        WindowGroup {
            EmptyPage().lurkTheme()
        }
    }
}
