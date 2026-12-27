import Testing
import UIKit

/// A window of its own on the app's screen. Without one SwiftUI makes no views.
@MainActor
func testWindow() throws -> UIWindow {
    let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
    return UIWindow(windowScene: scene)
}
