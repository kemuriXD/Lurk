import Foundation
import Testing

struct PhoneIconTests {
    @Test func theAppHasItsIcon() throws {
        let icons = try #require(Bundle.main.object(forInfoDictionaryKey: "CFBundleIcons") as? [String: Any])
        let icon = try #require(icons["CFBundlePrimaryIcon"] as? [String: Any])
        #expect(icon["CFBundleIconName"] as? String == "AppIcon")
    }
}
