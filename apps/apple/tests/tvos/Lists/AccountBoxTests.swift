import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// The box to sign in at the top of the menu. It can't get the focus yet, so how it looks with it is only drawn.
@MainActor
struct AccountBoxTests {
    /// The line is 5 points thick on the screen and lies outside, and the box keeps its ground.
    @Test func withTheFocusItGetsALineAroundIt() throws {
        let rest = try brightness(isFocused: false)
        let focused = try brightness(isFocused: true)
        #expect(rest.whiteDown(at: 300) == nil)
        let above = try #require(focused.whiteDown(at: 300, in: 0..<60))
        #expect(abs(above.lowerBound - 35) <= 1 && above.upperBound == 40)
        let below = try #require(focused.whiteDown(at: 300, in: 60..<200))
        #expect(below.lowerBound == 136 && abs(below.upperBound - 141) <= 1)
        #expect(!focused.isWhite(at: CGPoint(x: 300, y: 42)))
        #expect(!focused.isWhite(at: CGPoint(x: 300, y: 100)))
    }

    private func brightness(isFocused: Bool) throws -> Brightness {
        let box = AccountBox(isFocused: isFocused).frame(width: 400).padding(40).background(.black)
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
        return try Brightness(picture(of: box, size: CGSize(width: 480, height: 200), scale: 1))
    }
}
