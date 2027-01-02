import Observation
import UIKit

/// Which way up the screen or a hand has the phone.
enum Way {
    case upright, sideways

    /// nil when it lies flat or stands on its head.
    init?(_ orientation: UIDeviceOrientation) {
        switch orientation {
        case .portrait: self = .upright
        case .landscapeLeft, .landscapeRight: self = .sideways
        default: return nil
        }
    }
}

/// Which ways the screen may stand while a stream is watched. It turns with the phone. The full screen button turns it
/// too, and then it stays so until the phone is held that way: a viewer who holds it upright still wants what they
/// pressed.
@MainActor
@Observable
final class Turning {
    private(set) var asked: Way?
    /// Sideways, the end of the phone with the camera is at the right.
    var cameraIsRight = false

    var orientations: UIInterfaceOrientationMask {
        switch asked {
        case .upright: .portrait
        case .sideways: .landscape
        case nil: .allButUpsideDown
        }
    }

    func turn(to way: Way) {
        asked = way
    }

    /// From here on the phone leads again, if it is held the way that was asked for.
    func isHeld(_ way: Way?) {
        if way != nil, way == asked { asked = nil }
    }

    func reset() {
        asked = nil
    }
}
