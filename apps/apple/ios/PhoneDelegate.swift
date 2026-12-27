import UIKit

/// The lists stay upright; only the video turns sideways. The app says which ways the screen may stand.
final class PhoneDelegate: NSObject, UIApplicationDelegate {
    private var orientations = UIInterfaceOrientationMask.portrait

    func application(_: UIApplication, supportedInterfaceOrientationsFor _: UIWindow?) -> UIInterfaceOrientationMask {
        orientations
    }

    /// Turns the screen too, when it stands in none of `ways`.
    func allow(_ ways: UIInterfaceOrientationMask) {
        orientations = ways
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
            for window in scene.windows { window.rootViewController?.setNeedsUpdateOfSupportedInterfaceOrientations() }
            // Where every way is fine the phone leads, and asking could turn the screen away from how it is held.
            guard ways != .allButUpsideDown else { continue }
            scene.requestGeometryUpdate(.iOS(interfaceOrientations: ways)) { _ in }
        }
    }
}
