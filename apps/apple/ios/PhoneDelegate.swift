import UIKit

/// The lists stay upright; only the video turns sideways. The watching screen changes `orientations` while it shows.
final class PhoneDelegate: NSObject, UIApplicationDelegate {
    var orientations = UIInterfaceOrientationMask.portrait

    func application(_: UIApplication, supportedInterfaceOrientationsFor _: UIWindow?) -> UIInterfaceOrientationMask {
        orientations
    }
}
