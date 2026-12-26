import Foundation
import Testing

/// What the tools that install Lurk read, and what its data depends on.
struct BundleTests {
    @Test func bothAppsHaveTheSameIdentity() {
        #expect(Bundle.main.bundleIdentifier == "io.github.kemurixd.lurk")
        #expect(Bundle.main.bundleURL.lastPathComponent == "Lurk.app")
        #expect(Bundle.main.object(forInfoDictionaryKey: "MinimumOSVersion") as? String == "18.0")
    }

    @Test func theFontLicenceComesAlong() {
        #expect(Bundle.main.url(forResource: "OFL", withExtension: "txt") != nil)
    }
}
