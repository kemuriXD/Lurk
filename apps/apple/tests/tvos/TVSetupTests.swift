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
}
