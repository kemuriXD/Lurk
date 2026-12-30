import Observation
import SwiftUI
import Testing
import UIKit

@testable import LurkApple

/// A preview's address changes every few minutes, and a row can be given another channel.
@MainActor
struct PictureTests {
    @Observable
    final class Row {
        var channel = "a"
        var address = URL(fileURLWithPath: "/pictures/red.png")
    }

    private struct Host: View {
        let row: Row

        var body: some View {
            Picture(address: row.address, channel: row.channel)
        }
    }

    private let row = Row()

    /// Red at once. The other addresses never arrive.
    private func shown() async throws -> Screen {
        let pictures = Pictures { address in
            guard address.lastPathComponent == "red.png" else { throw URLError(.timedOut) }
            return await plainPicture(width: 40, height: 40, colour: .red)
        }
        let screen = try Screen(Host(row: row).environment(\.pictures, pictures))
        // As long as a busy machine needs.
        await settle(until: { (try? isRed(screen)) == true }, for: 20)
        return screen
    }

    @Test func staysWhileTheNextOneDoesNotArrive() async throws {
        let screen = try await shown()
        defer { screen.close() }
        #expect(try isRed(screen))
        row.address = URL(fileURLWithPath: "/pictures/later.png")
        await settle(for: 0.3)
        #expect(try isRed(screen))
    }

    @Test func isNotShownForAnotherChannel() async throws {
        let screen = try await shown()
        defer { screen.close() }
        row.channel = "b"
        row.address = URL(fileURLWithPath: "/pictures/other.png")
        await settle(until: { (try? isRed(screen)) == false }, for: 20)
        #expect(try !isRed(screen))
    }

    @Test func fadesInWhenItArrives() async throws {
        let pictures = Pictures { _ in
            try? await Task.sleep(for: .milliseconds(300))
            return await plainPicture(width: 40, height: 40, colour: .red)
        }
        let fade = HandMovement(at: 0.5)
        let page = Host(row: row).environment(\.pictures, pictures).environment(\.movement, fade.animation)
        let screen = try Screen(page)
        defer { screen.close() }
        // Neither the ground any more nor the whole picture yet.
        func isHalfThere() -> Bool { (try? (100...180).contains(middle(screen)[0])) ?? false }
        await settle(until: isHalfThere, for: 20)
        #expect(isHalfThere())
        fade.progress = 1
        await settle(until: { (try? isRed(screen)) == true }, for: 20)
        #expect(try isRed(screen))
    }

    private func isRed(_ screen: Screen) throws -> Bool {
        let bytes = try middle(screen)
        return bytes[0] > 180 && bytes[1] < 80 && bytes[2] < 80
    }

    /// The colour in the middle of the screen.
    private func middle(_ screen: Screen) throws -> [UInt8] {
        let image = try #require(screen.image().cgImage)
        let dot = CGRect(x: image.width / 2, y: image.height / 2, width: 1, height: 1)
        let middle = try #require(image.cropping(to: dot))
        var bytes = [UInt8](repeating: 0, count: 4)
        let context = try #require(
            CGContext(
                data: &bytes, width: 1, height: 1, bitsPerComponent: 8, bytesPerRow: 4,
                space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            )
        )
        context.draw(middle, in: CGRect(x: 0, y: 0, width: 1, height: 1))
        return bytes
    }
}
