import Testing
import UIKit

@testable import LurkApple

@MainActor
struct TVSetupTests {
    @Test func measuresAreDoubled() {
        #expect(Geist.pointsPerUnit == 2)
    }

    /// Without AVKit in the app itself, asking a window for its display manager ends the app.
    @Test func windowsHaveADisplayManager() {
        #expect(UIWindow.instancesRespond(to: NSSelectorFromString("avDisplayManager")))
    }

    @Test func theAppHasItsIconAndTheTopShelfItsPicture() throws {
        let icons = try #require(Bundle.main.object(forInfoDictionaryKey: "CFBundleIcons") as? [String: Any])
        #expect(icons["CFBundlePrimaryIcon"] as? String == "App Icon")
        let shelf = try #require(Bundle.main.object(forInfoDictionaryKey: "TVTopShelfImage") as? [String: Any])
        #expect(shelf["TVTopShelfPrimaryImage"] as? String == "Top Shelf Image")
        #expect(shelf["TVTopShelfPrimaryImageWide"] as? String == "Top Shelf Image Wide")
    }
}
