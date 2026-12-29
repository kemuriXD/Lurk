import SnapshotTesting
import Testing
import UIKit

/// Systems draw text a little differently, so the pictures of the pages are recorded and compared on one.
enum PictureSystem {
    static var isThisOne: Bool {
        let version = ProcessInfo.processInfo.operatingSystemVersion
        return version.majorVersion == 27 && version.minorVersion == 2
    }

    /// Set where a run without the pictures must not pass.
    static var isRequired: Bool {
        ProcessInfo.processInfo.environment["LURK_PICTURES"] == "required"
    }
}

struct PictureSystemTests {
    @Test func thePicturesAreNotSkippedWhereTheyAreRequired() {
        #expect(!PictureSystem.isRequired || PictureSystem.isThisOne, "Run these tests on system 27.2")
    }
}

extension UIWindow {
    /// What it shows, with `scale` pixels to a point on every device.
    func picture(scale: CGFloat) -> UIImage {
        let format = UIGraphicsImageRendererFormat()
        format.scale = scale
        format.preferredRange = .standard
        return UIGraphicsImageRenderer(size: bounds.size, format: format).image { _ in
            drawHierarchy(in: bounds, afterScreenUpdates: true)
        }
    }
}

/// The moments of the opening that have a picture, in milliseconds. Every app has the same.
let openingMoments = [112, 304, 496, 656, 864, 960, 1152, 1296]

func openingPicture(_ page: String, _ moment: Int) -> String { String(format: "\(page)-opening-%04d", moment) }

/// A missing picture is written and fails the run. Few pixels may differ: an icon or a badge is only a few
/// thousandths of a page.
@MainActor
func comparePicture(_ picture: UIImage, _ name: String, testName: String, file: StaticString) {
    assertSnapshot(
        of: picture, as: .image(precision: 0.9998, perceptualPrecision: 0.98, scale: picture.scale), named: name,
        file: file, testName: testName.prefix { $0 != "(" }.description
    )
}
