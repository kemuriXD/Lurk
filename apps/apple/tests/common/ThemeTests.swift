import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct ThemeTests {
    @Test func coloursAreTheSignedOffOnes() {
        let dark = Tokens.dark
        #expect(hex(dark.background) == "0E0F11")
        #expect(hex(dark.surfaceLow) == "14161A")
        #expect(hex(dark.surface) == "1A1C20")
        #expect(hex(dark.surfaceHigh) == "26292F")
        #expect(hex(dark.text) == "F4F5F7")
        #expect(hex(dark.textQuiet) == "A0A6B0")
        #expect(hex(dark.accent) == "4FD1DE")
        #expect(hex(dark.onAccent) == "06262B")
        #expect(hex(dark.live) == "FF5252")
        #expect(hex(dark.twitch) == "9146FF")
        #expect(hex(dark.kick) == "53FC18")
        #expect(hex(dark.twitchLogo) == "A970FF")
        #expect(hex(dark.kickLogo) == "53FC18")
    }

    @Test func lightColoursAreThoseOfTheLightFrame() {
        let light = Tokens.light
        #expect(hex(light.background) == "F7F8FA")
        #expect(hex(light.surface) == "FFFFFF")
        #expect(hex(light.text) == "14161A")
        #expect(hex(light.textQuiet) == "5B626D")
        #expect(hex(light.accent) == "0F6B78")
        #expect(hex(light.live) == "FF5252")
        #expect(hex(light.twitchLogo) == "9146FF")
        #expect(hex(light.kickLogo) == "1F9A00")
    }

    @Test(arguments: [Font.Weight.regular, .medium, .semibold, .bold])
    func textIsInGeist(weight: Font.Weight) throws {
        let font = try #require(UIFont(name: Geist.name(weight), size: 100))
        #expect(font.familyName == "Geist")
        #expect(font.fontName == Geist.name(weight))
        // What the styles ask for, so nothing has to add it.
        #expect(abs(font.lineHeight - 130) < 0.5)
    }

    @Test func everyLineHeightIsGeistsOwn() {
        let lines = [Tokens.Text.Phone.page, Tokens.Text.Phone.name, Tokens.Text.TV.page, Tokens.Text.TV.detail]
        #expect(lines.allSatisfy { $0.line == 1.3 })
    }

    @Test func theLaunchScreenHasTheBackground() throws {
        let launch = try #require(UIColor(named: "LaunchBackground", in: .main, compatibleWith: nil))
        #expect(hex(Color(launch)) == hex(Tokens.dark.background))
    }

    private func hex(_ color: Color) -> String {
        let parts = color.resolve(in: EnvironmentValues())
        return [parts.red, parts.green, parts.blue]
            .map { String(format: "%02X", Int(($0 * 255).rounded())) }
            .joined()
    }
}
