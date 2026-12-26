import Foundation
import Testing

struct PhoneSetupTests {
    @Test func theScreenTurnsSidewaysButNotUpsideDown() {
        let turns = Bundle.main.object(forInfoDictionaryKey: "UISupportedInterfaceOrientations") as? [String]
        let wanted = ["Portrait", "LandscapeLeft", "LandscapeRight"].map { "UIInterfaceOrientation\($0)" }
        #expect(turns == wanted)
    }
}
