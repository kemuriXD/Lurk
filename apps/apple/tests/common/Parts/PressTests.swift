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
    }

    private struct Host: View {
        let finger: Finger
        let kind: PressStyle.Kind
        let lessMotion: Bool

        var body: some View {
            Color.white.frame(width: 200, height: 60)
                .modifier(PressLook(isPressed: finger.isDown, kind: kind, lessMotion: lessMotion))
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(.black)
        }
    }

    @Test(arguments: [(PressStyle.Kind.button, 188), (.row, 194)])
    func givesWayUnderAFingerAndComesBack(kind: PressStyle.Kind, width: Int) async throws {
        let (finger, window) = try shown(kind)
        defer { window.isHidden = true }
        #expect(try self.width(window) == 200)
        finger.isDown = true
        await settle(for: 0.3)
        #expect(try abs(self.width(window) - width) <= 1)
        finger.isDown = false
        await settle(for: 0.5)
        #expect(try self.width(window) == 200)
    }

    /// A quick tap is seen as well: it goes all the way down first.
    @Test func aQuickTapGoesAllTheWayDown() async throws {
        let (finger, window) = try shown(.button)
        defer { window.isHidden = true }
        finger.isDown = true
        await settle(for: 0.02)
        finger.isDown = false
        var smallest = 200
        await settle(
            until: {
                smallest = min(smallest, (try? self.width(window)) ?? 200)
                return smallest <= 190
            }, for: 0.4)
        #expect(smallest <= 190)
        await settle(for: 0.5)
        #expect(try width(window) == 200)
    }

    @Test func withLessMotionOnlyTheColourChanges() async throws {
        let (finger, window) = try shown(.button, lessMotion: true)
        defer { window.isHidden = true }
        let before = try brightness(window)
        finger.isDown = true
        await settle(for: 0.3)
        #expect(try width(window) == 200)
        #expect(try brightness(window) < before)
    }

    private func shown(_ kind: PressStyle.Kind, lessMotion: Bool = false) throws -> (Finger, UIWindow) {
        let finger = Finger()
        let window = try testWindow()
        window.frame = CGRect(x: 0, y: 0, width: 300, height: 100)
        let host = UIHostingController(rootView: Host(finger: finger, kind: kind, lessMotion: lessMotion))
        host.safeAreaRegions = []
        window.rootViewController = host
        window.isHidden = false
        window.layoutIfNeeded()
        return (finger, window)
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
