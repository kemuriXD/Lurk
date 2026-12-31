import Observation
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

@MainActor
struct PressTests {
    @Observable
    final class Finger {
        var isDown = false
        var taps = 0

        func letGo() {
            isDown = false
            taps += 1
        }
    }

    private struct Host: View {
        let finger: Finger
        let kind: PressStyle.Kind
        let lessMotion: Bool
        let down: Animation
        let back: Animation

        var body: some View {
            Color.white.frame(width: 200, height: 60)
                .modifier(
                    PressLook(
                        isPressed: finger.isDown, taps: finger.taps, kind: kind, lessMotion: lessMotion, down: down,
                        back: back
                    )
                )
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.black)
        }
    }

    private let finger = Finger()
    private let down = HandMovement()
    private let back = HandMovement()

    @Test(arguments: [(PressStyle.Kind.button, 194, 188), (.row, 197, 194)])
    func givesWayUnderAFingerAndComesBack(kind: PressStyle.Kind, half: Int, width: Int) async throws {
        let window = try shown(kind)
        defer { window.isHidden = true }
        #expect(await gets(200, window))
        finger.isDown = true
        down.progress = 0.5
        #expect(await gets(half, window))
        down.progress = 1
        #expect(await gets(width, window))
        finger.letGo()
        back.progress = 0.5
        #expect(await gets(half, window))
        back.progress = 1
        #expect(await gets(200, window))
    }

    /// A quick tap is seen as well: it goes all the way down first. Even if it is over before anything is drawn.
    @Test(arguments: [false, true])
    func aQuickTapGoesAllTheWayDown(withinOneFrame: Bool) async throws {
        let window = try shown(.button)
        defer { window.isHidden = true }
        #expect(await gets(200, window))
        finger.isDown = true
        if !withinOneFrame {
            down.progress = 0.25
            #expect(await gets(197, window))
        }
        finger.letGo()
        down.progress = 0.5
        #expect(await gets(194, window))
        down.progress = 1
        #expect(await gets(188, window))
        back.progress = 1
        #expect(await gets(200, window))
    }

    /// The tap comes after the finger was seen, and is no second one.
    @Test func onePressGoesDownOnce() async throws {
        let window = try shown(.button)
        defer { window.isHidden = true }
        finger.isDown = true
        down.progress = 1
        back.progress = 1
        #expect(await gets(188, window))
        down.progress = 0.5
        finger.letGo()
        #expect(await gets(200, window))
        await settle(for: 0.3)
        #expect(try width(window) == 200)
    }

    /// A finger that slides off the button is no tap, and the next one counts like any other.
    @Test func aQuickTapIsSeenAfterAPressThatCameToNothing() async throws {
        let window = try shown(.button)
        defer { window.isHidden = true }
        finger.isDown = true
        down.progress = 1
        #expect(await gets(188, window))
        finger.isDown = false
        back.progress = 1
        #expect(await gets(200, window))
        await settle(for: 0.2)
        down.progress = 0.5
        finger.isDown = true
        finger.letGo()
        #expect(await gets(194, window))
        down.progress = 1
        #expect(await gets(200, window))
    }

    @Test func withLessMotionOnlyTheColourChanges() async throws {
        let window = try shown(.button, lessMotion: true)
        defer { window.isHidden = true }
        let before = try brightness(window)
        finger.isDown = true
        down.progress = 1
        await settle(until: { ((try? brightness(window)) ?? before) < before }, for: 20)
        #expect(try brightness(window) < before)
        #expect(try width(window) == 200)
    }

    private func shown(_ kind: PressStyle.Kind, lessMotion: Bool = false) throws -> UIWindow {
        let window = try testWindow()
        window.frame = CGRect(x: 0, y: 0, width: 300, height: 100)
        let page = Host(
            finger: finger, kind: kind, lessMotion: lessMotion, down: down.animation, back: back.animation
        )
        let host = UIHostingController(rootView: page)
        host.safeAreaRegions = []
        window.rootViewController = host
        window.isHidden = false
        window.layoutIfNeeded()
        return window
    }

    /// Whether it is that wide, as soon as it has been drawn. It doesn't move on by itself.
    private func gets(_ width: Int, _ window: UIWindow) async -> Bool {
        func isThere() -> Bool { (try? abs(self.width(window) - width) <= 1) ?? false }
        await settle(until: isThere, for: 20)
        return isThere()
    }

    /// The brightness of each point along the middle.
    private func row(_ window: UIWindow) throws -> [UInt8] {
        let picture = try #require(window.picture(scale: 1).cgImage)
        var bytes = [UInt8](repeating: 0, count: 300)
        let context = try #require(
            CGContext(
                data: &bytes, width: 300, height: 1, bitsPerComponent: 8, bytesPerRow: 300,
                space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue
            )
        )
        context.draw(picture, in: CGRect(x: 0, y: -50, width: 300, height: 100))
        return bytes
    }

    private func width(_ window: UIWindow) throws -> Int { try row(window).filter { $0 > 90 }.count }

    private func brightness(_ window: UIWindow) throws -> UInt8 { try row(window)[150] }
}
